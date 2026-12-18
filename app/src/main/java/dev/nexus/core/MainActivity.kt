package dev.nexus.core

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.nexus.core.bootstrap.MinecraftVersion
import dev.nexus.core.bootstrap.VersionCatalogRepository
import dev.nexus.core.engine.EngineController
import dev.nexus.core.engine.EngineListener
import dev.nexus.core.engine.EngineStatus

class MainActivity : Activity(), EngineListener {
    private lateinit var engine: EngineController
    private lateinit var catalog: VersionCatalogRepository
    private lateinit var statusText: TextView
    private lateinit var detailText: TextView
    private lateinit var selectedText: TextView
    private lateinit var installButton: Button
    private lateinit var versionsColumn: LinearLayout
    private var versions: List<MinecraftVersion> = emptyList()
    private var selectedVersion: MinecraftVersion? = null
    private var installing = false
    private var showSnapshots = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(7, 12, 24)
        window.navigationBarColor = Color.rgb(7, 12, 24)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LOW_PROFILE

        engine = EngineController(this, this)
        catalog = VersionCatalogRepository(engine.gameDirectory())
        engine.initialize()
        buildScreen()
        loadVersions()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(18, 12, 18, 10)
            setBackgroundColor(Color.rgb(7, 12, 24))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val brand = TextView(this).apply {
            text = "NEXUS CORE"
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val subtitle = TextView(this).apply {
            text = "   JAVA EDITION  •  ARM64"
            textSize = 11f
            setTextColor(Color.rgb(105, 164, 255))
        }
        header.addView(brand)
        header.addView(subtitle)
        root.addView(header)

        statusText = TextView(this).apply {
            text = "CONNECTING TO MOJANG"
            textSize = 11f
            setTextColor(Color.rgb(142, 166, 202))
            setPadding(0, 5, 0, 10)
        }
        root.addView(statusText)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f)
        }
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -1, 1.05f)
            setPadding(0, 0, 10, 0)
        }
        val listTitle = TextView(this).apply {
            text = "GAME VERSIONS"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 4, 0, 8)
        }
        left.addView(listTitle)
        versionsColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(versionsColumn)
        }
        left.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val right = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -1, 0.95f)
            background = rounded(Color.rgb(15, 27, 48), 16)
            setPadding(16, 14, 16, 14)
        }
        val detailTitle = TextView(this).apply {
            text = "SELECTED VERSION"
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(105, 164, 255))
        }
        selectedText = TextView(this).apply {
            text = "Choose a version"
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(0, 12, 0, 6)
        }
        detailText = TextView(this).apply {
            text = "Select a Minecraft release from the list."
            textSize = 12f
            setTextColor(Color.rgb(166, 185, 214))
        }
        installButton = Button(this).apply {
            text = "DOWNLOAD GAME"
            isEnabled = false
            setOnClickListener { downloadSelectedVersion() }
        }
        val snapshotsButton = Button(this).apply {
            text = "SHOW SNAPSHOTS"
            setOnClickListener {
                showSnapshots = !showSnapshots
                text = if (showSnapshots) "SHOW RELEASES" else "SHOW SNAPSHOTS"
                renderVersions()
            }
        }
        val launchInfo = TextView(this).apply {
            text = "GAME LAUNCH
The Android JVM / renderer bridge is still being integrated. Downloaded files are not yet a playable game."
            textSize = 11f
            setTextColor(Color.rgb(255, 190, 105))
            setPadding(0, 18, 0, 0)
        }
        right.addView(detailTitle)
        right.addView(selectedText)
        right.addView(detailText)
        right.addView(installButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 18 })
        right.addView(snapshotsButton, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
        right.addView(launchInfo)

        content.addView(left)
        content.addView(right)
        root.addView(content)
        setContentView(root)
    }

    private fun loadVersions() {
        statusText.text = "LOADING MOJANG VERSION MANIFEST…"
        catalog.loadVersions { result ->
            result.onSuccess { manifest ->
                versions = manifest.versions
                val latest = versions.firstOrNull { it.id == manifest.latestRelease }
                selectedVersion = latest ?: versions.firstOrNull { it.type == "release" }
                statusText.text = "${versions.size} VERSIONS AVAILABLE  •  LATEST: ${manifest.latestRelease ?: "UNKNOWN"}"
                renderVersions()
                updateSelection()
            }.onFailure {
                statusText.text = "VERSION LIST FAILED: ${it.message ?: "NETWORK ERROR"}"
            }
        }
    }

    private fun renderVersions() {
        versionsColumn.removeAllViews()
        val visible = versions.filter { it.type == "release" || (showSnapshots && it.type == "snapshot") }
            .take(120)
        visible.forEach { version ->
            val row = TextView(this).apply {
                text = "${version.id}     ${version.type.uppercase()}"
                textSize = 12f
                setTextColor(if (version.id == selectedVersion?.id) Color.WHITE else Color.rgb(173, 190, 216))
                setPadding(12, 11, 8, 11)
                background = rounded(
                    if (version.id == selectedVersion?.id) Color.rgb(30, 75, 135) else Color.rgb(13, 23, 40),
                    9
                )
                setOnClickListener {
                    selectedVersion = version
                    renderVersions()
                    updateSelection()
                }
            }
            val params = LinearLayout.LayoutParams(-1, -2)
            params.bottomMargin = 5
            versionsColumn.addView(row, params)
        }
    }

    private fun updateSelection() {
        val version = selectedVersion
        selectedText.text = version?.id ?: "No version"
        detailText.text = version?.let {
            "Channel: ${it.type.uppercase()}\nReleased: ${it.releaseTime ?: "Unknown"}\n\nThe client JAR and asset files will be downloaded from Mojang."
        } ?: "Choose a version from the list."
        installButton.isEnabled = version != null && !installing
    }

    private fun downloadSelectedVersion() {
        val version = selectedVersion ?: return
        if (installing) return
        installing = true
        installButton.isEnabled = false
        installButton.text = "DOWNLOADING…"
        statusText.text = "DOWNLOADING MINECRAFT ${version.id}"
        catalog.installGameFiles(version, { progress ->
            statusText.text = progress.uppercase()
        }) { result ->
            result.onSuccess { installed ->
                statusText.text = "CLIENT + ASSETS INSTALLED  •  ${installed.assets.objectCount} ASSETS"
                detailText.text = "Minecraft ${version.id} files downloaded. Preparing compatible Java runtime…"
                val javaMajor = installed.client.metadata.javaMajorVersion ?: 17
                if (javaMajor !in setOf(17, 21, 25)) {
                    finishInstall("This version requires Java $javaMajor. The current Android runtime installer supports Java 17, 21 and 25.")
                } else {
                    runCatching {
                        engine.installJavaRuntime(javaMajor) { runtimeResult ->
                            runtimeResult.onSuccess { runtime ->
                                finishInstall("Game files and Java ${runtime.javaMajor} installed. Launch bridge is the remaining integration.")
                            }.onFailure { error ->
                                finishInstall("Game files installed, but Java runtime failed: ${error.message}")
                            }
                        }
                    }.onFailure { error ->
                        finishInstall("Runtime installation could not start: ${error.message}")
                    }
                }
            }.onFailure {
                finishInstall("Download failed: ${it.message ?: it.javaClass.simpleName}")
            }
        }
    }

    private fun finishInstall(message: String) {
        installing = false
        installButton.text = "DOWNLOAD GAME"
        installButton.isEnabled = selectedVersion != null
        detailText.text = message
        statusText.text = message.uppercase()
    }

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius * resources.displayMetrics.density
        }

    override fun onStatusChanged(status: EngineStatus) {
        runOnUiThread {
            if (::statusText.isInitialized && !installing) {
                statusText.text = "${status.phase}: ${status.message}".uppercase()
            }
        }
    }

    override fun onDestroy() {
        if (::catalog.isInitialized) catalog.close()
        if (::engine.isInitialized) engine.close()
        super.onDestroy()
    }
}
