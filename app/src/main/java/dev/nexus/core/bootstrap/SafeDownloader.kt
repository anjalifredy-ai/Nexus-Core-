package dev.nexus.core.bootstrap

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Streaming downloader with path containment, bounded transfer size,
 * temporary files and optional SHA-1 verification from Mojang metadata.
 */
class SafeDownloader(private val root: File) {
    fun download(artifact: DownloadArtifact, maxBytes: Long = 512L * 1024L * 1024L): File {
        require(artifact.url.startsWith("https://")) { "Only HTTPS downloads are allowed" }
        require(artifact.path.isNotBlank()) { "Empty artifact path" }

        val destination = File(root, artifact.path).canonicalFile
        val canonicalRoot = root.canonicalFile
        require(destination.path.startsWith(canonicalRoot.path + File.separator)) {
            "Artifact path escapes download directory"
        }
        destination.parentFile?.let { parent ->
            check(parent.mkdirs() || parent.isDirectory) { "Cannot create download directory" }
        }

        val temporary = File(destination.parentFile, destination.name + ".part")
        val connection = (URL(artifact.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "NexusCore/0.2 (Android)")
        }
        try {
            check(connection.url.protocol.equals("https", ignoreCase = true)) { "HTTPS is required after redirects" }
            check(connection.responseCode in 200..299) { "Download failed: HTTP ${connection.responseCode}" }
            val expected = artifact.size
            if (expected != null) require(expected <= maxBytes) { "Artifact exceeds size limit" }
            val digest = MessageDigest.getInstance("SHA-1")
            var received = 0L
            connection.inputStream.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        check(received <= maxBytes) { "Download exceeds size limit" }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                    output.fd.sync()
                }
            }
            if (expected != null) check(received == expected) { "Size mismatch: expected $expected, got $received" }
            artifact.sha1?.let { expectedHash ->
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                check(actual.equals(expectedHash, ignoreCase = true)) { "SHA-1 verification failed" }
            }
            if (destination.exists()) check(destination.delete()) { "Cannot replace existing artifact" }
            check(temporary.renameTo(destination)) { "Cannot finalize downloaded artifact" }
            return destination
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }
}
