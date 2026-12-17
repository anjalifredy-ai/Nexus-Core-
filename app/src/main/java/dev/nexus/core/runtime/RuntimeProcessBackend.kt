package dev.nexus.core.runtime

import dev.nexus.core.bootstrap.LaunchCommand
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Starts an already-installed Android-compatible Java runtime directly.
 * This does not provide a JRE or make desktop natives Android-compatible.
 */
class RuntimeProcessBackend {
    fun start(
        command: LaunchCommand,
        runtimeLibraryDirectories: List<File>,
        onOutput: (String) -> Unit = {},
        onExit: (Int) -> Unit = {}
    ): RunningRuntimeProcess {
        val builder = prepare(command, runtimeLibraryDirectories)
        val process = builder.start()
        val outputThread = Thread({
            try {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line -> runCatching { onOutput(line) } }
                }
            } catch (_: IOException) {
                // Stream closure is expected when the process exits.
            }
        }, "nexus-runtime-output").apply {
            isDaemon = true
            start()
        }
        val completionThread = Thread({
            val exitCode = runCatching { process.waitFor() }.getOrDefault(-1)
            runCatching { onExit(exitCode) }
        }, "nexus-runtime-exit").apply {
            isDaemon = true
            start()
        }
        return RunningRuntimeProcess(process, outputThread, completionThread)
    }

    internal fun prepare(
        command: LaunchCommand,
        runtimeLibraryDirectories: List<File>
    ): ProcessBuilder {
        val executable = File(command.executable).canonicalFile
        require(executable.isFile && executable.canExecute()) {
            "Java runtime executable is missing or not executable"
        }
        val workingDirectory = File(command.workingDirectory).canonicalFile
        require(workingDirectory.isDirectory) { "Game working directory is missing" }

        val libraryPaths = runtimeLibraryDirectories.map { directory ->
            val canonical = directory.canonicalFile
            require(canonical.isDirectory) { "Runtime library directory is missing: $canonical" }
            canonical.absolutePath
        }
        val builder = ProcessBuilder(command.asArgumentVector())
            .directory(workingDirectory)
            .redirectErrorStream(true)

        val environment = builder.environment()
        if (libraryPaths.isNotEmpty()) {
            val existing = environment["LD_LIBRARY_PATH"].orEmpty()
            environment["LD_LIBRARY_PATH"] = (libraryPaths + existing.split(File.pathSeparator)
                .filter(String::isNotBlank)).distinct().joinToString(File.pathSeparator)
        }
        environment["JAVA_HOME"] = executable.parentFile?.parentFile?.absolutePath.orEmpty()
        environment["HOME"] = workingDirectory.absolutePath
        environment["TMPDIR"] = File(workingDirectory, "tmp").apply { mkdirs() }.absolutePath
        return builder
    }
}

class RunningRuntimeProcess internal constructor(
    private val process: Process,
    private val outputThread: Thread,
    private val completionThread: Thread
) {
    fun isAlive(): Boolean = process.isAlive

    /** Android's Process API does not expose pid() consistently; use reflection when available. */
    fun processId(): Long = runCatching {
        (Process::class.java.getMethod("pid").invoke(process) as? Number)?.toLong() ?: -1L
    }.getOrDefault(-1L)

    fun terminate(timeout: Long = 2, unit: TimeUnit = TimeUnit.SECONDS): Boolean {
        if (!process.isAlive) return true
        process.destroy()
        if (process.waitFor(timeout, unit)) return true
        process.destroyForcibly()
        process.waitFor(timeout, unit)
        outputThread.join(250)
        completionThread.join(250)
        return !process.isAlive
    }
}
