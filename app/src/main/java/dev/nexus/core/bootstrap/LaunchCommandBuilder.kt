package dev.nexus.core.bootstrap

import java.io.File

/**
 * Converts a prepared launch plan into a process-ready argument vector.
 *
 * Arguments remain separate strings: callers must pass this list directly to
 * a process API and must never concatenate it into a shell command.
 */
data class LaunchCommand(
    val executable: String,
    val arguments: List<String>,
    val workingDirectory: String
) {
    fun asArgumentVector(): List<String> = listOf(executable) + arguments
}

class LaunchCommandBuilder {
    fun build(
        plan: LaunchPlan,
        javaExecutable: File,
        workingDirectory: File
    ): LaunchCommand {
        require(javaExecutable.isFile) { "Java runtime executable is missing" }
        require(workingDirectory.isDirectory) { "Minecraft working directory is missing" }
        require(plan.javaMajorVersion > 0) { "Invalid Java major version" }
        require(plan.libraries.isNotEmpty()) { "Minecraft classpath is empty" }

        val classpathFiles = plan.libraries.map { path ->
            File(path).canonicalFile.also { file ->
                require(file.isFile && file.extension.equals("jar", ignoreCase = true)) {
                    "Invalid classpath JAR: $path"
                }
            }
        }
        val classpath = classpathFiles.distinctBy(File::getPath)
            .joinToString(File.pathSeparator) { it.absolutePath }

        val jvm = plan.jvmArguments.toMutableList()
        require(jvm.none { it.contains('\u0000') }) { "NUL byte in JVM argument" }
        require(plan.gameArguments.none { it.contains('\u0000') }) { "NUL byte in game argument" }

        if (jvm.none { it.startsWith("-Xmx") }) {
            jvm.add("-Xmx${plan.maxHeapMb}M")
        }

        val classpathSwitch = jvm.indexOfFirst {
            it == "-cp" || it == "-classpath" || it == "--class-path"
        }
        if (classpathSwitch >= 0) {
            require(classpathSwitch + 1 < jvm.size && jvm[classpathSwitch + 1].isNotBlank()) {
                "JVM classpath switch has no value"
            }
        } else {
            jvm.add("-cp")
            jvm.add(classpath)
        }

        val arguments = buildList {
            addAll(jvm)
            add(plan.mainClass)
            addAll(plan.gameArguments)
        }
        return LaunchCommand(
            executable = javaExecutable.canonicalPath,
            arguments = arguments,
            workingDirectory = workingDirectory.canonicalPath
        )
    }
}
