package dev.nexus.core.bootstrap

import java.io.File

data class ResolvedLibrary(
    val coordinate: String,
    val artifact: DownloadArtifact
)

/**
 * Applies Mojang's ordered library rules and resolves regular Maven artifacts.
 * Native classifiers are exposed separately because desktop native binaries
 * are not automatically compatible with Android's Bionic runtime.
 */
class LibraryResolver(
    private val gameDirectory: File,
    private val downloader: SafeDownloader = SafeDownloader(File(gameDirectory, "libraries"))
) {
    fun resolve(
        metadata: GameVersionMetadata,
        environment: LibraryEnvironment
    ): List<ResolvedLibrary> {
        return metadata.libraries
            .asSequence()
            .filter { isAllowed(it.rules, environment) }
            .mapNotNull { library ->
                val artifact = library.downloads.firstOrNull()
                    ?: fallbackMavenArtifact(library)
                artifact?.let { ResolvedLibrary(library.name, it) }
            }
            .distinctBy { it.artifact.path }
            .toList()
    }

    fun install(
        metadata: GameVersionMetadata,
        environment: LibraryEnvironment,
        onProgress: (completed: Int, total: Int, coordinate: String) -> Unit = { _, _, _ -> }
    ): List<File> {
        val resolved = resolve(metadata, environment)
        return resolved.mapIndexed { index, library ->
            val file = downloader.download(library.artifact)
            onProgress(index + 1, resolved.size, library.coordinate)
            file
        }
    }

    /**
     * Returns a declared native classifier only when the caller explicitly
     * requests one. This does not imply that the binary can run on Android.
     */
    fun resolveNativeClassifier(
        library: LibraryDescriptor,
        osName: String,
        architecture: String
    ): DownloadArtifact? {
        val classifierTemplate = library.nativeClassifiers[osName] ?: return null
        val archToken = if (architecture.contains("64")) "64" else "32"
        val classifier = classifierTemplate.replace("${'$'}{arch}", archToken)
        return library.classifiers[classifier]
    }

    private fun isAllowed(rules: List<LibraryRule>, environment: LibraryEnvironment): Boolean {
        if (rules.isEmpty()) return true
        var allowed = false
        for (rule in rules) {
            if (!matches(rule, environment)) continue
            allowed = when (rule.action) {
                "allow" -> true
                "disallow" -> false
                else -> allowed
            }
        }
        return allowed
    }

    private fun matches(rule: LibraryRule, environment: LibraryEnvironment): Boolean {
        if (rule.osName != null && rule.osName != environment.osName) return false
        if (rule.osArch != null && !regexMatches(rule.osArch, environment.osArch)) return false
        if (rule.osVersion != null && !regexMatches(rule.osVersion, environment.osVersion)) return false
        return rule.features.all { (name, expected) ->
            environment.features[name] == expected
        }
    }

    private fun regexMatches(pattern: String, value: String): Boolean =
        runCatching { Regex(pattern).containsMatchIn(value) }.getOrDefault(false)

    private fun fallbackMavenArtifact(library: LibraryDescriptor): DownloadArtifact? {
        val coordinate = library.name.split(':')
        if (coordinate.size !in 3..4) return null
        val group = coordinate[0]
        val artifact = coordinate[1]
        val version = coordinate[2]
        val classifier = coordinate.getOrNull(3)
        val safeGroup = group.split('.').all { it.matches(Regex("[A-Za-z0-9_-]+")) }
        val safeArtifact = artifact.matches(Regex("[A-Za-z0-9_.+-]+"))
        val safeVersion = version.matches(Regex("[A-Za-z0-9_.+-]+"))
        val safeClassifier = classifier == null || classifier.matches(Regex("[A-Za-z0-9_.+-]+"))
        if (!safeGroup || !safeArtifact || !safeVersion || !safeClassifier) return null

        val relativePath = buildString {
            append(group.replace('.', '/'))
            append('/')
            append(artifact)
            append('/')
            append(version)
            append('/')
            append(artifact)
            append('-')
            append(version)
            if (!classifier.isNullOrBlank()) {
                append('-')
                append(classifier)
            }
            append(".jar")
        }
        val base = library.repositoryUrl ?: "https://libraries.minecraft.net/"
        val normalizedBase = if (base.endsWith('/')) base else "$base/"
        val parsedBase = runCatching { java.net.URI(normalizedBase) }.getOrNull()
        if (parsedBase?.scheme != "https" || parsedBase.host.isNullOrBlank() ||
            parsedBase.rawQuery != null || parsedBase.rawFragment != null
        ) return null
        return DownloadArtifact(
            path = relativePath,
            url = normalizedBase + relativePath,
            sha1 = null,
            size = null
        )
    }
}
