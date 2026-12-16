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
                add(MinecraftVersion(
                    id = item.getString("id"),
                    type = item.optString("type", "unknown"),
                    url = item.getString("url"),
                    time = item.optString("time").takeIf(String::isNotBlank),
                    releaseTime = item.optString("releaseTime").takeIf(String::isNotBlank)
                ))
            }
        }
        return VersionManifest(
            latestRelease = latest?.optString("release")?.takeIf(String::isNotBlank),
            latestSnapshot = latest?.optString("snapshot")?.takeIf(String::isNotBlank),
            versions = versions
        )
    }

    fun fetchVersionMetadata(version: MinecraftVersion): GameVersionMetadata {
        val metadataUrl = HttpsRedirectPolicy.validate(version.url)
        val root = JSONObject(readText(metadataUrl, MAX_MANIFEST_BYTES))
        val downloadsJson = root.optJSONObject("downloads")
        val clientDownloads = buildMap {
            downloadsJson?.keys()?.forEach { key ->
                val item = downloadsJson.optJSONObject(key) ?: return@forEach
                put(key, item.toArtifact(key))
            }
        }
        val libraries = buildList {
            val array = root.optJSONArray("libraries") ?: return@buildList
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val libraryDownloads = item.optJSONObject("downloads")
                val artifacts = libraryDownloads?.optJSONObject("artifact")
                    ?.let { listOf(it.toArtifact(it.optString("path"))) }
                    ?: emptyList()
                val classifiers = buildMap {
                    val classifierJson = libraryDownloads?.optJSONObject("classifiers")
                        ?: return@buildMap
                    val keys = classifierJson.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val artifact = classifierJson.optJSONObject(key) ?: continue
                        put(key, artifact.toArtifact(artifact.optString("path")))
                    }
                }
                val natives = buildMap {
                    val nativeJson = item.optJSONObject("natives") ?: return@buildMap
                    val keys = nativeJson.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val value = nativeJson.optString(key)
                        if (value.isNotBlank()) put(key, value)
                    }
                }
                val rules = buildList {
                    val ruleArray = item.optJSONArray("rules") ?: return@buildList
                    for (index in 0 until ruleArray.length()) {
                        val rule = ruleArray.getJSONObject(index)
                        val os = rule.optJSONObject("os")
                        val featuresJson = rule.optJSONObject("features")
                        val features = buildMap {
                            if (featuresJson != null) {
                                val keys = featuresJson.keys()
                                while (keys.hasNext()) {
                                    val key = keys.next()
                                    put(key, featuresJson.optBoolean(key))
                                }
                            }
                        }
                        add(LibraryRule(
                            action = rule.optString("action", "disallow"),
                            osName = os?.optString("name")?.takeIf(String::isNotBlank),
                            osArch = os?.optString("arch")?.takeIf(String::isNotBlank),
                            osVersion = os?.optString("version")?.takeIf(String::isNotBlank),
                            features = features
                        ))
                    }
                }
                add(LibraryDescriptor(
                    name = item.getString("name"),
                    downloads = artifacts,
                    rules = rules,
                    nativeClassifiers = natives,
                    classifiers = classifiers,
                    repositoryUrl = item.optString("url").takeIf(String::isNotBlank)
                ))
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
            downloads = clientDownloads,
            libraries = libraries,
            gameArguments = parseArguments(root.optJSONObject("arguments")?.optJSONArray("game")),
            jvmArguments = parseArguments(root.optJSONObject("arguments")?.optJSONArray("jvm")),
            legacyGameArguments = root.optString("minecraftArguments").takeIf(String::isNotBlank)
        )
    }

    private fun parseArguments(array: org.json.JSONArray?): List<VersionArgument> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                when (val entry = array.get(index)) {
                    is String -> add(VersionArgument(listOf(entry)))
                    is org.json.JSONObject -> {
                        val rules = buildList {
                            val ruleArray = entry.optJSONArray("rules") ?: return@buildList
                            for (ruleIndex in 0 until ruleArray.length()) {
                                val rule = ruleArray.getJSONObject(ruleIndex)
                                val os = rule.optJSONObject("os")
                                val featuresJson = rule.optJSONObject("features")
                                val features = buildMap {
                                    if (featuresJson != null) {
                                        val keys = featuresJson.keys()
                                        while (keys.hasNext()) {
                                            val key = keys.next()
                                            put(key, featuresJson.optBoolean(key))
                                        }
                                    }
                                }
                                add(LibraryRule(
                                    action = rule.optString("action", "disallow"),
                                    osName = os?.optString("name")?.takeIf(String::isNotBlank),
                                    osArch = os?.optString("arch")?.takeIf(String::isNotBlank),
                                    osVersion = os?.optString("version")?.takeIf(String::isNotBlank),
                                    features = features
                                ))
                            }
                        }
                        val value = entry.opt("value")
                        val values = when (value) {
                            is String -> listOf(value)
                            is org.json.JSONArray -> buildList {
                                for (i in 0 until value.length()) {
                                    if (value.get(i) is String) add(value.getString(i))
                                }
                            }
                            else -> emptyList()
                        }
                        if (values.isNotEmpty()) add(VersionArgument(values, rules))
                    }
                }
            }
        }
    }

    private fun JSONObject.toArtifact(path: String): DownloadArtifact = DownloadArtifact(
        path = path,
        url = getString("url"),
        sha1 = optString("sha1").takeIf(String::isNotBlank),
        size = optLong("size").takeIf { it > 0L }
    )

    private fun readText(address: String, maxBytes: Int): String {
        var currentUrl = HttpsRedirectPolicy.validate(address)
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NexusCore/0.2 (Android)")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val responseCode = connection.responseCode
                if (responseCode in REDIRECT_CODES) {
                    val location = connection.getHeaderField("Location")
                    check(redirectCount < MAX_REDIRECTS) { "Too many metadata redirects" }
                    require(!location.isNullOrBlank()) { "Metadata redirect has no Location header" }
                    currentUrl = HttpsRedirectPolicy.resolve(currentUrl, location)
                    return@repeat
                }

                check(responseCode in 200..299) {
                    "HTTP $responseCode for metadata endpoint"
                }
                val declaredLength = connection.getHeaderFieldLong("Content-Length", -1L)
                check(declaredLength <= maxBytes) { "Metadata response exceeds size limit" }
                val bytes = connection.inputStream.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= maxBytes) { "Metadata response exceeds size limit" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                return bytes.toString(Charsets.UTF_8)
            } finally {
                connection.disconnect()
            }
        }
        error("Unable to fetch metadata after redirects")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
