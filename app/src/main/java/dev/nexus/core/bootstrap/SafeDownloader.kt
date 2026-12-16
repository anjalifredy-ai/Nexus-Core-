package dev.nexus.core.bootstrap

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Streaming downloader with HTTPS-only redirects, path containment,
 * bounded transfers, temporary files and optional Mojang SHA-1 verification.
 */
class SafeDownloader(private val root: File) {
    fun download(artifact: DownloadArtifact, maxBytes: Long = DEFAULT_MAX_BYTES): File {
        require(maxBytes > 0) { "Download size limit must be positive" }
        require(artifact.size == null || artifact.size >= 0) { "Invalid artifact size" }
        artifact.sha1?.let {
            require(it.matches(Regex("[a-fA-F0-9]{40}"))) { "Invalid SHA-1 value" }
        }
        require(artifact.path.isNotBlank()) { "Empty artifact path" }

        val canonicalRoot = root.canonicalFile
        check(canonicalRoot.mkdirs() || canonicalRoot.isDirectory) {
            "Cannot create download root"
        }
        val destination = File(canonicalRoot, artifact.path).canonicalFile
        require(destination.path.startsWith(canonicalRoot.path + File.separator)) {
            "Artifact path escapes download directory"
        }
        destination.parentFile?.let { parent ->
            check(parent.mkdirs() || parent.isDirectory) { "Cannot create download directory" }
        }

        val temporary = File(destination.parentFile, destination.name + ".part")
        var connection: HttpURLConnection? = null
        try {
            connection = openFinalConnection(artifact.url)
            val responseCode = connection.responseCode
            check(responseCode in 200..299) { "Download failed: HTTP $responseCode" }

            val expected = artifact.size
            if (expected != null) require(expected <= maxBytes) { "Artifact exceeds size limit" }
            val declaredLength = connection.getHeaderFieldLong("Content-Length", -1L)
            if (declaredLength > maxBytes) error("Download exceeds size limit")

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

            if (expected != null) {
                check(received == expected) { "Size mismatch: expected $expected, got $received" }
            }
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
            connection?.disconnect()
        }
    }

    private fun openFinalConnection(initialUrl: String): HttpURLConnection {
        var currentUrl = HttpsRedirectPolicy.validate(initialUrl)
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = try {
                connection.responseCode
            } catch (error: Throwable) {
                connection.disconnect()
                throw error
            }

            if (code !in REDIRECT_CODES) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            check(redirectCount < MAX_REDIRECTS) { "Too many download redirects" }
            require(!location.isNullOrBlank()) { "Redirect response has no Location header" }
            currentUrl = HttpsRedirectPolicy.resolve(currentUrl, location)
        }
        error("Too many download redirects")
    }

    private companion object {
        const val DEFAULT_MAX_BYTES = 512L * 1024L * 1024L
        const val MAX_REDIRECTS = 5
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 30_000
        const val USER_AGENT = "NexusCore/0.2 (Android)"
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
