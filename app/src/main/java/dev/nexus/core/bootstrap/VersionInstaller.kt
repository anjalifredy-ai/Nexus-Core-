package dev.nexus.core.bootstrap

import java.io.File

/**
 * Installs Mojang metadata-driven game files. This is bootstrap preparation,
 * not a claim that the Android game runtime is already available.
 */
class VersionInstaller(
    private val client: MojangManifestClient,
    private val gameDirectory: File
) {
    fun installClient(version: MinecraftVersion): InstalledClient {
        require(version.id.matches(Regex("[A-Za-z0-9._-]{1,128}")) && version.id != "." && version.id != "..") {
            "Invalid Minecraft version id"
        }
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

    fun installBootstrap(
        version: MinecraftVersion,
        libraryEnvironment: LibraryEnvironment,
        onAssetProgress: (AssetInstallProgress) -> Unit = {},
        onLibraryProgress: (completed: Int, total: Int, coordinate: String) -> Unit = { _, _, _ -> }
    ): InstalledGameVersion {
        val installedClient = installClient(version)
        val assets = AssetInstaller(gameDirectory).install(
            installedClient.metadata,
            onAssetProgress
        )
        val libraries = LibraryResolver(gameDirectory).install(
            installedClient.metadata,
            libraryEnvironment,
            onLibraryProgress
        )
        return InstalledGameVersion(installedClient, assets, libraries)
    }
}

data class InstalledClient(val metadata: GameVersionMetadata, val clientJar: File)

data class InstalledGameVersion(
    val client: InstalledClient,
    val assets: InstalledAssets,
    val libraryFiles: List<File> = emptyList()
)
