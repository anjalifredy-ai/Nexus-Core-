package dev.nexus.core.bootstrap

data class MinecraftVersion(
    val id: String,
    val type: String,
    val url: String,
    val time: String?,
    val releaseTime: String?
)

data class VersionManifest(
    val latestRelease: String?,
    val latestSnapshot: String?,
    val versions: List<MinecraftVersion>
)

data class DownloadArtifact(
    val path: String,
    val url: String,
    val sha1: String?,
    val size: Long?
)

data class GameVersionMetadata(
    val id: String,
    val mainClass: String,
    val assetIndexUrl: String?,
    val assetsId: String?,
    val assetIndexSha1: String?,
    val assetIndexSize: Long?,
    val javaMajorVersion: Int?,
    val downloads: Map<String, DownloadArtifact>,
    val libraries: List<LibraryDescriptor>,
    val gameArguments: List<VersionArgument> = emptyList(),
    val jvmArguments: List<VersionArgument> = emptyList(),
    val legacyGameArguments: String? = null
)

data class LibraryDescriptor(
    val name: String,
    val downloads: List<DownloadArtifact>,
    val rules: List<LibraryRule>,
    val nativeClassifiers: Map<String, String> = emptyMap(),
    val classifiers: Map<String, DownloadArtifact> = emptyMap(),
    val repositoryUrl: String? = null
)

data class LibraryRule(
    val action: String,
    val osName: String?,
    val osArch: String? = null,
    val osVersion: String? = null,
    val features: Map<String, Boolean> = emptyMap()
)

data class LibraryEnvironment(
    val osName: String,
    val osArch: String,
    val osVersion: String,
    val features: Map<String, Boolean> = emptyMap()
)

data class VersionArgument(val values: List<String>, val rules: List<LibraryRule> = emptyList())
