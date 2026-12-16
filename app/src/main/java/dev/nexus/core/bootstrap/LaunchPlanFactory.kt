package dev.nexus.core.bootstrap

import java.io.File

/**
 * Produces the launch description after Mojang files have been installed.
 * A platform runtime backend must still execute this plan.
 */
class LaunchPlanFactory(
    private val argumentResolver: LaunchArgumentResolver = LaunchArgumentResolver(),
    private val classpathBuilder: RuntimeClasspathBuilder = RuntimeClasspathBuilder()
) {
    fun create(
        installed: InstalledGameVersion,
        gameDirectory: File,
        environment: LibraryEnvironment,
        placeholders: Map<String, String>,
        maxHeapMb: Int
    ): LaunchPlan {
        val metadata = installed.client.metadata
        val classpath = classpathBuilder.build(installed)
        val assetsDirectory = installed.assets.indexFile.parentFile?.parentFile
            ?: error("Cannot determine Minecraft assets directory")
        require(assetsDirectory.isDirectory) { "Minecraft assets directory is missing" }

        return LaunchPlan(
            versionId = metadata.id,
            mainClass = metadata.mainClass,
            gameDirectory = gameDirectory.canonicalPath,
            assetsDirectory = assetsDirectory.canonicalPath,
            libraries = classpath.map { it.absolutePath },
            javaMajorVersion = metadata.javaMajorVersion ?: 8,
            maxHeapMb = maxHeapMb.coerceAtLeast(256),
            gameArguments = argumentResolver.resolveGameArguments(
                metadata, environment, placeholders
            ),
            jvmArguments = argumentResolver.resolveJvmArguments(
                metadata, environment, placeholders
            )
        )
    }
}
