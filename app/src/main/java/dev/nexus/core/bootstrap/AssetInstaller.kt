package dev.nexus.core.bootstrap

import org.json.JSONObject
import java.io.File
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

data class AssetInstallProgress(val completed: Int, val total: Int, val currentHash: String)

data class InstalledAssets(
    val indexFile: File,
    val objectCount: Int,
    val downloadedCount: Int
)

/**
 * Installs the Mojang asset index and content-addressed asset objects.
 * Existing objects are reused only when their file size matches the index.
 */
class AssetInstaller(
    private val gameDirectory: File,
    private val downloaderFactory: (File) -> SafeDownloader = ::SafeDownloader,
    private val parallelism: Int = 4
) {
    fun install(
        metadata: GameVersionMetadata,
        onProgress: (AssetInstallProgress) -> Unit = {}
    ): InstalledAssets {
        val indexUrl = metadata.assetIndexUrl ?: error("Version has no asset index URL")
        val indexId = metadata.assetsId ?: error("Version has no asset index id")
        require(indexId.matches(Regex("[A-Za-z0-9._-]{1,128}"))) { "Invalid asset index id" }

        val assetsDirectory = File(gameDirectory, "assets")
        val indexArtifact = DownloadArtifact(
            path = "indexes/$indexId.json",
            url = indexUrl,
            sha1 = metadata.assetIndexSha1,
            size = metadata.assetIndexSize
        )
        val indexFile = downloaderFactory(assetsDirectory).download(indexArtifact, 32L * 1024L * 1024L)
        val objects = parseAssetIndex(indexFile)
        val total = objects.size
        if (total == 0) return InstalledAssets(indexFile, 0, 0)

        val pool = Executors.newFixedThreadPool(parallelism.coerceIn(1, 8))
        val completion = ExecutorCompletionService<Pair<String, Boolean>>(pool)
        val completed = AtomicInteger(0)
        var downloaded = 0
        try {
            objects.forEach { (hash, size) ->
                completion.submit(java.util.concurrent.Callable<Pair<String, Boolean>> {
                    val relativePath = "${hash.substring(0, 2)}/$hash"
                    val target = File(File(assetsDirectory, "objects"), relativePath)
                    if (target.isFile && target.length() == size && sha1(target) == hash) {
                        hash to false
                    } else {
                        val artifact = DownloadArtifact(
                            path = relativePath,
                            url = "https://resources.download.minecraft.net/${hash.substring(0, 2)}/$hash",
                            sha1 = hash,
                            size = size
                        )
                        downloaderFactory(File(assetsDirectory, "objects"))
                            .download(artifact, maxOf(size, 1L))
                        hash to true
                    }
                })
            }
            repeat(total) {
                val (hash, wasDownloaded) = completion.take().get()
                if (wasDownloaded) downloaded++
                onProgress(AssetInstallProgress(completed.incrementAndGet(), total, hash))
            }
        } catch (error: Throwable) {
            pool.shutdownNow()
            throw (error.cause ?: error)
        } finally {
            pool.shutdown()
        }
        return InstalledAssets(indexFile, total, downloaded)
    }

    private fun sha1(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-1")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parseAssetIndex(file: File): Map<String, Long> {
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val objects = root.getJSONObject("objects")
        val result = LinkedHashMap<String, Long>(objects.length())
        val keys = objects.keys()
        while (keys.hasNext()) {
            val logicalName = keys.next()
            val entry = objects.getJSONObject(logicalName)
            val hash = entry.getString("hash").lowercase()
            require(hash.matches(Regex("[a-f0-9]{40}"))) { "Invalid asset hash for $logicalName" }
            val size = entry.getLong("size")
            require(size >= 0L) { "Invalid asset size for $logicalName" }
            val previousSize = result[hash]
            require(previousSize == null || previousSize == size) {
                "Conflicting sizes for asset hash $hash"
            }
            result[hash] = size
        }
        return result
    }
}
