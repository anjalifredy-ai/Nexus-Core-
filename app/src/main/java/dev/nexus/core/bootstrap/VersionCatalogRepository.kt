package dev.nexus.core.bootstrap

import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors

/** Async boundary between Android UI and Mojang bootstrap operations. */
class VersionCatalogRepository(gameDirectory: File) {
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Nexus-Bootstrap").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val client = MojangManifestClient()
    private val installer = VersionInstaller(client, gameDirectory)

    fun loadVersions(callback: (Result<VersionManifest>) -> Unit) {
        worker.execute {
            val result = runCatching { client.fetchManifest() }
            main.post { callback(result) }
        }
    }

    fun installClient(version: MinecraftVersion, callback: (Result<InstalledClient>) -> Unit) {
        worker.execute {
            val result = runCatching { installer.installClient(version) }
            main.post { callback(result) }
        }
    }

    fun installGameFiles(
        version: MinecraftVersion,
        onProgress: (String) -> Unit,
        callback: (Result<InstalledGameVersion>) -> Unit
    ) {
        worker.execute {
            val result = runCatching {
                val installed = installer.installClientAndAssets(version) { progress ->
                    main.post {
                        onProgress("Downloading game assets: ${progress.completed}/${progress.total}")
                    }
                }
                installed
            }
            main.post { callback(result) }
        }
    }

    fun close() {
        worker.shutdownNow()
    }
}
