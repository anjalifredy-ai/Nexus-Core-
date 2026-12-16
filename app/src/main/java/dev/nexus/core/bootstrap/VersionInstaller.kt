package dev.nexus.core.bootstrap

import java.io.File

/**
 * Resolves metadata and downloads the client JAR with integrity verification.
 * Full asset/libraries rule resolution is intentionally kept separate so it
 * can be added without ever treating metadata as executable code.
 */
class VersionInstaller(
    private val client: MojangManifestClient,
    private val gameDirectory: File
) {
    fun installClient(version: MinecraftVersion): InstalledClient {
        val metadata = client.fetchVersionMetadata(version)
        val clientArtifact = metadata.downloads["client"]
            ?: error("Version ${version.id} does not publish a client artifact")
        val target = SafeDownloader(File(gameDirectory, "versions/${version.id}"))
            .download(clientArtifact)
        return InstalledClient(metadata, target)
    }
}

data class InstalledClient(val metadata: GameVersionMetadata, val clientJar: File)
