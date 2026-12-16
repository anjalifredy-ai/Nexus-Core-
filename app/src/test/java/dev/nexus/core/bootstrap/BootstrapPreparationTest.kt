package dev.nexus.core.bootstrap

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootstrapPreparationTest {
    private val environment = LibraryEnvironment(
        osName = "linux",
        osArch = "aarch64",
        osVersion = "6.0",
        features = mapOf("is_demo_user" to false)
    )

    @Test
    fun acceptsSecureAbsoluteAndRelativeRedirects() {
        assertEquals(
            "https://cdn.example.com/game.jar",
            HttpsRedirectPolicy.resolve("https://launcher.example.com/file", "https://cdn.example.com/game.jar")
        )
        assertEquals(
            "https://launcher.example.com/releases/game.jar",
            HttpsRedirectPolicy.resolve("https://launcher.example.com/releases/", "game.jar")
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsHttpRedirectDowngrade() {
        HttpsRedirectPolicy.resolve("https://launcher.example.com/file", "http://cdn.example.com/file")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCredentialedDownloadUrls() {
        HttpsRedirectPolicy.validate("https://user:pass@example.com/file")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonHttpsInitialUrls() {
        HttpsRedirectPolicy.validate("http://example.com/file")
    }

    @Test
    fun resolvesModernArgumentsAndAppliesOrderedRules() {
        val metadata = metadata(
            gameArguments = listOf(
                VersionArgument(listOf("--username", "${'$'}{auth_player_name}")),
                VersionArgument(
                    listOf("--demo"),
                    listOf(LibraryRule("allow", osName = "linux"))
                ),
                VersionArgument(
                    listOf("--blocked"),
                    listOf(LibraryRule("disallow", osName = "linux"))
                )
            )
        )

        val result = LaunchArgumentResolver().resolveGameArguments(
            metadata, environment, mapOf("auth_player_name" to "Alex")
        )

        assertEquals(listOf("--username", "Alex", "--demo"), result)
    }

    @Test
    fun tokenizesLegacyArgumentsWithoutBreakingQuotedValues() {
        val metadata = metadata(legacyGameArguments = "--username \"Alex Smith\" --width 854")
        val result = LaunchArgumentResolver().resolveGameArguments(
            metadata, environment, emptyMap()
        )
        assertEquals(listOf("--username", "Alex Smith", "--width", "854"), result)
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsMissingLaunchPlaceholders() {
        LaunchArgumentResolver().resolveGameArguments(
            metadata(gameArguments = listOf(VersionArgument(listOf("--user", "${'$'}{unknown}")))),
            environment,
            emptyMap()
        )
    }

    @Test
    fun resolvesMavenFallbackAndRejectsUnsafeCoordinates() {
        val resolver = LibraryResolver(Files.createTempDirectory("nexus-libs").toFile())
        val valid = LibraryDescriptor(
            name = "org.example:sample-lib:1.2.3",
            downloads = emptyList(),
            rules = emptyList()
        )
        val unsafe = valid.copy(name = "org.example:../escape:1.2.3")

        val resolved = resolver.resolve(metadata(libraries = listOf(valid, unsafe)), environment)

        assertEquals(1, resolved.size)
        assertEquals("https://libraries.minecraft.net/org/example/sample-lib/1.2.3/sample-lib-1.2.3.jar", resolved.single().artifact.url)
        assertFalse(resolved.single().artifact.path.contains(".."))
    }

    @Test
    fun buildsClasspathAndLaunchPlanFromInstalledFiles() {
        val root = Files.createTempDirectory("nexus-plan").toFile()
        val clientJar = File(root, "versions/test/test.jar").apply {
            parentFile.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val libraryJar = File(root, "libraries/sample.jar").apply {
            parentFile.mkdirs()
            writeBytes(byteArrayOf(4, 5, 6))
        }
        val indexFile = File(root, "assets/indexes/test.json").apply {
            parentFile.mkdirs()
            writeText("{}")
        }
        val metadata = metadata(
            gameArguments = listOf(VersionArgument(listOf("--gameDir", "${'$'}{game_directory}")))
        )
        val installed = InstalledGameVersion(
            InstalledClient(metadata, clientJar),
            InstalledAssets(indexFile, objectCount = 0, downloadedCount = 0),
            listOf(libraryJar, libraryJar)
        )

        val plan = LaunchPlanFactory().create(
            installed,
            File(root, "game"),
            environment,
            mapOf("game_directory" to File(root, "game").absolutePath),
            maxHeapMb = 1024
        )

        assertEquals(2, plan.libraries.size)
        assertEquals(17, plan.javaMajorVersion)
        assertEquals(1024, plan.maxHeapMb)
        assertEquals(File(root, "assets").canonicalPath, plan.assetsDirectory)
        assertEquals(File(root, "game").canonicalPath, plan.gameDirectory)
        assertEquals(listOf("--gameDir", File(root, "game").absolutePath), plan.gameArguments)
        assertTrue(plan.libraries.first().endsWith("test.jar"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonJarClasspathEntries() {
        val root = Files.createTempDirectory("nexus-classpath").toFile()
        val client = File(root, "client.jar").apply { writeText("jar") }
        val native = File(root, "libnative.so").apply { writeText("native") }
        val installed = InstalledGameVersion(
            InstalledClient(metadata(), client),
            InstalledAssets(File(root, "assets/index.json"), 0, 0),
            listOf(native)
        )
        RuntimeClasspathBuilder().build(installed)
    }

    private fun metadata(
        gameArguments: List<VersionArgument> = emptyList(),
        libraries: List<LibraryDescriptor> = emptyList(),
        legacyGameArguments: String? = null
    ) = GameVersionMetadata(
        id = "test",
        mainClass = "net.minecraft.client.main.Main",
        assetIndexUrl = null,
        assetsId = "test",
        assetIndexSha1 = null,
        assetIndexSize = null,
        javaMajorVersion = 17,
        downloads = emptyMap(),
        libraries = libraries,
        gameArguments = gameArguments,
        legacyGameArguments = legacyGameArguments
    )
}
