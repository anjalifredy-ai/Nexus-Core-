package dev.nexus.core.bootstrap

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads Mojang's public version manifest. Downloads are bounded by timeouts
 * and parsed as data; this class never executes downloaded content.
 */
class MojangManifestClient {
    companion object {
        const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 20_000
        private const val MAX_MANIFEST_BYTES = 8 * 1024 * 1024
    }

    fun fetchManifest(): VersionManifest {
        val json = JSONObject(readText(MANIFEST_URL, MAX_MANIFEST_BYTES))
        val latest = json.optJSONObject("latest")
        val versions = buildList {
            val array = json.getJSONArray("versions")
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(
                    MinecraftVersion(
                        id = item.getString("id"),
                        type = item.optString("type", "unknown"),
                        url = item.getString("url"),
                        time = item.optString("time").takeIf(String::isNotBlank),
                        releaseTime = item.optString("releaseTime").takeIf(String::isNotBlank)
                    )
                )
            }
        }
        return VersionManifest(
            latestRelease = latest?.optString("release")?.takeIf(String::isNotBlank),
            latestSnapshot = latest?.optString("snapshot")?.takeIf(String::isNotBlank),
            versions = versions
        )
    }

    fun fetchVersionMetadata(version: MinecraftVersion): GameVersionMetadata {
        val root = JSONObject(readText(version.url, MAX_MANIFEST_BYTES))
        val downloadsJson = root.optJSONObject("downloads")
        val downloads = buildMap {
            downloadsJson?.keys()?.forEach { key ->
                val item = downloadsJson.optJSONObject(key) ?: return@forEach
                put(key, DownloadArtifact(
                    path = key,
                    url = item.getString("url"),
                    sha1 = item.optString("sha1").takeIf(String::isNotBlank),
                    size = item.optLong("size").takeIf { it > 0L }
                ))
            }
        }
        val libraries = buildList {
            val array = root.optJSONArray("libraries") ?: return@buildList
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val downloads = item.optJSONObject("downloads")
                val artifact = downloads?.optJSONObject("artifact")
                val artifactList = if (artifact == null) emptyList() else listOf(
                    DownloadArtifact(
                        path = artifact.optString("path"),
                        url = artifact.getString("url"),
                        sha1 = artifact.optString("sha1").takeIf(String::isNotBlank),
                        size = artifact.optLong("size").takeIf { it > 0L }
                    )
                )
                val rules = buildList {
                    val ruleArray = item.optJSONArray("rules") ?: return@buildList
                    for (ruleIndex in 0 until ruleArray.length()) {
                        val rule = ruleArray.getJSONObject(ruleIndex)
                        add(LibraryRule(
                            action = rule.optString("action", "disallow"),
                            osName = rule.optJSONObject("os")?.optString("name")?.takeIf(String::isNotBlank)
                        ))
                    }
                }
                add(LibraryDescriptor(item.getString("name"), artifactList, rules))
            }
        }
        val assetIndex = root.optJSONObject("assetIndex")
        return GameVersionMetadata(
            id = root.getString("id"),
            mainClass = root.getString("mainClass"),
            assetIndexUrl = assetIndex?.optString("url")?.takeIf(String::isNotBlank),
            assetsId = root.optString("assets").takeIf(String::isNotBlank),
            assetIndexSha1 = assetIndex?.optString("sha1")?.takeIf(String::isNotBlank),
            assetIndexSize = assetIndex?.optLong("size")?.takeIf { it > 0L },
            javaMajorVersion = root.optJSONObject("javaVersion")?.optInt("majorVersion")?.takeIf { it > 0 },
            downloads = downloads,
            libraries = libraries
        )
    }

    private fun readText(address: String, maxBytes: Int): String {
        require(address.startsWith("https://")) { "Only HTTPS metadata endpoints are allowed" }
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            setRequestProperty("User-Agent", "NexusCore/0.2 (Android)")
            instanceFollowRedirects = true
        }
        try {
            check(connection.responseCode in 200..299) { "HTTP ${connection.responseCode} for $address" }
            val bytes = connection.inputStream.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= maxBytes) { "Response exceeds size limit" }
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            return bytes.toString(Charsets.UTF_8)
        } finally {
            connection.disconnect()
        }
    }
}
