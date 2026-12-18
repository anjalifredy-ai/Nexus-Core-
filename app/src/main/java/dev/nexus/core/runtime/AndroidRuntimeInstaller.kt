package dev.nexus.core.runtime

import android.content.Context
import android.system.Os
import dev.nexus.core.bootstrap.HttpsRedirectPolicy
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.Signature
import java.security.cert.CertificateFactory
import java.util.Base64

/**
 * Installs the signed ARM64 Java runtimes published by MojoLauncher.
 *
 * The version endpoint is a signature bundle. Both archives are verified
 * against the pinned MojoLauncher certificate before extraction.
 */
class AndroidRuntimeInstaller(
    private val runtimeRoot: File,
    private val cacheRoot: File,
    private val certificateFile: File,
    private val baseUrl: String = RUNTIME_BASE_URL
) {
    data class InstalledRuntime(
        val name: String,
        val javaMajor: Int,
        val home: File,
        val javaExecutable: File,
        val vmLibrary: File,
        val signatureBundle: String
    )

    fun install(javaMajor: Int): InstalledRuntime {
        val runtime = runtimes[javaMajor]
            ?: throw IllegalArgumentException("Unsupported Java runtime: $javaMajor")
        require("arm64-v8a" in android.os.Build.SUPPORTED_ABIS) {
            "Nexus runtime installer currently supports ARM64 devices only"
        }
        check(certificateFile.isFile) { "Pinned runtime verification certificate is missing" }
        check(runtimeRoot.mkdirs() || runtimeRoot.isDirectory) { "Cannot create runtime directory" }
        check(cacheRoot.mkdirs() || cacheRoot.isDirectory) { "Cannot create runtime cache" }

        val bundle = readText("$baseUrl${runtime.path}/version", MAX_MANIFEST_BYTES).trim()
        val signatures = decodeSignatureBundle(bundle)
        val platformFile = "bin-arm64.tar.xz"
        val required = listOf("universal.tar.xz", platformFile)
        check(required.all(signatures::containsKey)) { "Runtime signature bundle is incomplete" }

        val universal = File.createTempFile("nexus-jre-universal-", ".tar.xz", cacheRoot)
        val platform = File.createTempFile("nexus-jre-arm64-", ".tar.xz", cacheRoot)
        val staging = File(runtimeRoot, ".${runtime.name}.staging")
        val destination = File(runtimeRoot, runtime.name)
        val backup = File(runtimeRoot, ".${runtime.name}.previous")
        try {
            downloadAndVerify("$baseUrl${runtime.path}/universal.tar.xz", universal, signatures.getValue("universal.tar.xz"))
            downloadAndVerify("$baseUrl${runtime.path}/$platformFile", platform, signatures.getValue(platformFile))

            deleteTree(staging)
            check(staging.mkdirs()) { "Cannot create runtime staging directory" }
            FileInputStream(universal).use { extractTarXz(it, staging) }
            FileInputStream(platform).use { extractTarXz(it, staging) }

            val release = File(staging, "release")
            check(release.isFile) { "Runtime archive has no release metadata" }
            val releaseText = release.readText()
            val actualMajor = parseJavaMajor(releaseText)
            check(actualMajor == javaMajor) {
                "Runtime version mismatch: expected $javaMajor, found $actualMajor"
            }
            val java = File(staging, "bin/java")
            check(java.isFile) { "Runtime archive has no bin/java" }
            check(java.setExecutable(true, false) || java.canExecute()) {
                "Cannot mark runtime java executable"
            }
            val vm = staging.walkTopDown().firstOrNull {
                it.isFile && it.name == "libjvm.so"
            } ?: error("Runtime archive has no libjvm.so")

            File(staging, "nexus_runtime_signature").writeText(bundle)
            deleteTree(backup)
            if (destination.exists()) {
                check(destination.renameTo(backup)) { "Cannot back up previous runtime" }
            }
            if (!staging.renameTo(destination)) {
                if (backup.exists()) backup.renameTo(destination)
                error("Cannot activate newly installed runtime")
            }
            deleteTree(backup)

            val installedVm = File(destination, vm.relativeTo(staging).path)
            return InstalledRuntime(runtime.name, javaMajor, destination, File(destination, "bin/java"), installedVm, bundle)
        } finally {
            universal.delete()
            platform.delete()
            deleteTree(staging)
        }
    }

    private fun downloadAndVerify(url: String, output: File, signatureBytes: ByteArray) {
        val connection = openHttps(url)
        try {
            check(connection.responseCode in 200..299) { "Runtime download failed: HTTP ${connection.responseCode}" }
            val declared = connection.getHeaderFieldLong("Content-Length", -1L)
            check(declared <= MAX_ARCHIVE_BYTES) { "Runtime archive exceeds size limit" }
            val verifier = Signature.getInstance("SHA256withRSA")
            val certificate = FileInputStream(certificateFile).use {
                CertificateFactory.getInstance("X.509").generateCertificate(it)
            }
            verifier.initVerify(certificate.publicKey)
            var count = 0L
            connection.inputStream.use { input ->
                FileOutputStream(output).use { target ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        count += read
                        check(count <= MAX_ARCHIVE_BYTES) { "Runtime archive exceeds size limit" }
                        verifier.update(buffer, 0, read)
                        target.write(buffer, 0, read)
                    }
                    target.fd.sync()
                }
            }
            check(verifier.verify(signatureBytes)) { "Runtime signature verification failed" }
        } catch (error: Throwable) {
            output.delete()
            throw error
        } finally {
            connection.disconnect()
        }
    }

    private fun readText(url: String, maxBytes: Int): String {
        val connection = openHttps(url)
        try {
            check(connection.responseCode in 200..299) { "Runtime metadata request failed: HTTP ${connection.responseCode}" }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    check(output.size() + count <= maxBytes) { "Runtime metadata is too large" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }

    private fun openHttps(initialUrl: String): HttpURLConnection {
        var current = HttpsRedirectPolicy.validate(initialUrl)
        repeat(MAX_REDIRECTS + 1) { redirect ->
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NexusCore/0.2 (Android)")
            }
            val code = connection.responseCode
            if (code !in REDIRECT_CODES) return connection
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            check(redirect < MAX_REDIRECTS && !location.isNullOrBlank()) { "Invalid runtime redirect" }
            current = HttpsRedirectPolicy.resolve(current, location)
        }
        error("Too many runtime redirects")
    }

    private fun decodeSignatureBundle(bundle: String): Map<String, ByteArray> =
        bundle.lineSequence().mapNotNull { line ->
            val split = line.trim().split(':', limit = 2)
            if (split.size != 2 || split[0].isBlank()) return@mapNotNull null
            val decoded = runCatching { Base64.getMimeDecoder().decode(split[1]) }.getOrNull()
                ?: return@mapNotNull null
            if (decoded.size != RSA_4096_SIGNATURE_BYTES) return@mapNotNull null
            split[0] to decoded
        }.toMap()

    private fun extractTarXz(input: FileInputStream, destination: File) {
        TarArchiveInputStream(XZCompressorInputStream(input)).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val output = File(destination, entry.name).canonicalFile
                check(output.path.startsWith(destination.canonicalPath + File.separator)) {
                    "Runtime archive contains an unsafe path"
                }
                if (entry.isDirectory) {
                    check(output.mkdirs() || output.isDirectory) { "Cannot create runtime directory" }
                } else if (entry.isSymbolicLink) {
                    val target = File(output.parentFile, entry.linkName).canonicalFile
                    check(target.path.startsWith(destination.canonicalPath + File.separator)) {
                        "Runtime archive contains an unsafe symbolic link"
                    }
                    output.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
                    if (output.exists()) output.delete()
                    Os.symlink(entry.linkName, output.absolutePath)
                } else {
                    check(entry.isFile) { "Unsupported runtime archive entry: ${entry.name}" }
                    output.parentFile?.let { check(it.mkdirs() || it.isDirectory) }
                    FileOutputStream(output).use { out ->
                        val buffer = ByteArray(64 * 1024)
                        var remaining = entry.size
                        while (remaining > 0) {
                            val read = tar.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                            check(read > 0) { "Truncated runtime archive entry: \${entry.name}" }
                            out.write(buffer, 0, read)
                            remaining -= read
                        }
                        out.fd.sync()
                    }
                    if (entry.mode and 0b001001001 != 0) output.setExecutable(true, false)
                }
            }
        }
    }

    private fun parseJavaMajor(release: String): Int {
        val value = Regex("JAVA_VERSION=\\\"([^\\\"]+)\\\"").find(release)?.groupValues?.get(1)
            ?: error("Runtime release metadata is missing JAVA_VERSION")
        val parts = value.split('.')
        return if (parts.first() == "1") parts.getOrNull(1)?.toIntOrNull()
            ?: error("Invalid Java version: $value")
        else parts.first().takeWhile(Char::isDigit).toIntOrNull()
            ?: error("Invalid Java version: $value")
    }

    private fun deleteTree(file: File) {
        if (!file.exists()) return
        if (file.isDirectory) file.listFiles()?.forEach(::deleteTree)
        check(file.delete()) { "Cannot remove runtime path: $file" }
    }

    companion object {
        fun fromAssets(context: Context): AndroidRuntimeInstaller {
            val cache = File(context.cacheDir, "nexus-runtime")
            check(cache.mkdirs() || cache.isDirectory) { "Cannot create runtime cache" }
            val certificate = File(cache, "mojolauncher-cert.pem")
            if (!certificate.isFile) {
                context.assets.open("cert.pem").use { input ->
                    FileOutputStream(certificate).use { output -> input.copyTo(output) }
                }
            }
            return AndroidRuntimeInstaller(
                File(context.filesDir, "runtime"),
                cache,
                certificate
            )
        }

        const val RUNTIME_BASE_URL = "https://mojolauncher.github.io/jre-download/"
        private const val MAX_MANIFEST_BYTES = 256 * 1024
        private const val MAX_ARCHIVE_BYTES = 768L * 1024L * 1024L
        private const val MAX_REDIRECTS = 5
        private const val RSA_4096_SIGNATURE_BYTES = 512
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private val runtimes = mapOf(
            17 to RuntimeSpec("Internal-17", "components/jre-new"),
            21 to RuntimeSpec("Internal-21", "components/jre-21"),
            25 to RuntimeSpec("Internal-25", "components/jre-25")
        )
    }

    private data class RuntimeSpec(val name: String, val path: String)
}
