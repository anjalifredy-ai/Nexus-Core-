package dev.nexus.core.runtime

import dev.nexus.core.bootstrap.LaunchCommand
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeProcessBackendTest {
    @Test
    fun preparesDirectArgumentVectorAndRuntimeEnvironment() {
        val root = Files.createTempDirectory("nexus-process").toFile()
        val runtime = File(root, "jre").apply { mkdirs() }
        val bin = File(runtime, "bin").apply { mkdirs() }
        val java = File(bin, "java").apply {
            writeText("runtime placeholder")
            setExecutable(true)
        }
        val libraries = File(runtime, "lib").apply { mkdirs() }
        val game = File(root, "game").apply { mkdirs() }
        val temp = File(game, "tmp")
        val command = LaunchCommand(
            executable = java.absolutePath,
            arguments = listOf("-Xmx512M", "example.Main", "--username", "Alex Smith"),
            workingDirectory = game.absolutePath
        )

        val builder = RuntimeProcessBackend().prepare(command, listOf(libraries))

        assertEquals(
            listOf(java.canonicalPath, "-Xmx512M", "example.Main", "--username", "Alex Smith"),
            builder.command()
        )
        assertEquals(game.canonicalFile, builder.directory().canonicalFile)
        assertEquals(runtime.canonicalPath, builder.environment()["JAVA_HOME"])
        assertEquals(libraries.canonicalPath, builder.environment()["LD_LIBRARY_PATH"])
        assertEquals(game.canonicalPath, builder.environment()["HOME"])
        assertTrue(temp.isDirectory)
        assertTrue(builder.redirectErrorStream())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonExecutableRuntime() {
        val root = Files.createTempDirectory("nexus-process-invalid").toFile()
        val java = File(root, "java").apply { writeText("not executable") }
        val game = File(root, "game").apply { mkdirs() }
        RuntimeProcessBackend().prepare(
            LaunchCommand(java.absolutePath, listOf("example.Main"), game.absolutePath),
            emptyList()
        )
    }
}
