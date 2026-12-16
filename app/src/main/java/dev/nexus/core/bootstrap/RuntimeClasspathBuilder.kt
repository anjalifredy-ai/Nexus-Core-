package dev.nexus.core.bootstrap

import java.io.File

/**
 * Builds the JVM classpath from installed Mojang artifacts.
 *
 * Only regular JAR artifacts are included. Native classifier archives are
 * intentionally excluded: desktop natives are not Android-compatible.
 */
class RuntimeClasspathBuilder {
    fun build(installed: InstalledGameVersion): List<File> {
        val clientJar = installed.client.clientJar.canonicalFile
        require(clientJar.isFile && clientJar.extension.equals("jar", ignoreCase = true)) {
            "Installed Minecraft client JAR is missing or invalid"
        }

        val result = LinkedHashMap<String, File>()
        result[clientJar.path] = clientJar

        installed.libraryFiles.forEach { candidate ->
            val library = candidate.canonicalFile
            require(library.isFile) { "Installed library is missing: ${candidate.name}" }
            require(library.extension.equals("jar", ignoreCase = true)) {
                "Non-JAR file cannot be added to the JVM classpath: ${candidate.name}"
            }
            result.putIfAbsent(library.path, library)
        }
        return result.values.toList()
    }

    fun asClasspath(files: List<File>): String {
        require(files.isNotEmpty()) { "Minecraft classpath is empty" }
        return files.joinToString(File.pathSeparator) { it.absolutePath }
    }
}
