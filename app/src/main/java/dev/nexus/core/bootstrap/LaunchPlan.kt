package dev.nexus.core.bootstrap

/**
 * Validated launch description produced after version files are installed.
 * A native runtime backend will consume this plan; it is not itself a launcher.
 */
data class LaunchPlan(
    val versionId: String,
    val mainClass: String,
    val gameDirectory: String,
    val assetsDirectory: String,
    val libraries: List<String>,
    val javaMajorVersion: Int,
    val maxHeapMb: Int,
    val gameArguments: List<String>,
    val jvmArguments: List<String>
) {
    init {
        require(versionId.isNotBlank())
        require(mainClass.isNotBlank())
        require(maxHeapMb >= 256)
        require(libraries.all { it.isNotBlank() })
    }
}
