package dev.nexus.core.bootstrap

import java.io.File

/**
 * Installs a version's client JAR and asset objects.
 * Library resolution and a compatible ARM64 Java runtime are separate stages.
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

    fun installClientAndAssets(
        version: MinecraftVersion,
        onAssetProgress: (AssetInstallProgress) -> Unit = {}
    ): InstalledGameVersion {
        val installedClient = installClient(version)
        val assets = AssetInstaller(gameDirectory).install(
            installedClient.metadata,
            onAssetProgress
        )
        return InstalledGameVersion(installedClient, assets)
    }
}

data class InstalledClient(val metadata: GameVersionMetadata, val clientJar: File)

data class InstalledGameVersion(
    val client: InstalledClient,
    val assets: InstalledAssets
)
