package dev.nexus.core

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import dev.nexus.core.engine.EngineController
import dev.nexus.core.engine.EngineListener
import dev.nexus.core.engine.EngineStatus
import dev.nexus.core.graphics.NexusGlView

class MainActivity : Activity(), EngineListener {
    private lateinit var glView: NexusGlView
    private lateinit var statusText: TextView
    private lateinit var detailText: TextView
    private lateinit var engine: EngineController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 12, 24)
        window.navigationBarColor = android.graphics.Color.rgb(7, 12, 24)

        glView = NexusGlView(this)
        statusText = TextView(this).apply {
            text = "NEXUS CORE  •  ANDROID RUNTIME"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        detailText = TextView(this).apply {
            text = "Starting engine…"
            textSize = 12f
            setTextColor(0xFF9FB2D0.toInt())
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 20)
            setBackgroundColor(0xD9101B30.toInt())
            addView(statusText)
            addView(detailText)
        }
        val root = FrameLayout(this).apply {
            addView(glView, FrameLayout.LayoutParams(-1, -1))
            addView(panel, FrameLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))
        }
        setContentView(root)

        engine = EngineController(this, this)
        engine.initialize()
    }

    override fun onStatusChanged(status: EngineStatus) {
        runOnUiThread {
            statusText.text = "NEXUS CORE  •  ${status.phase}"
            detailText.text = "${status.message}\n${status.detail}"
        }
    }

    override fun onResume() { super.onResume(); if (::glView.isInitialized) glView.onResume() }
    override fun onPause() { if (::glView.isInitialized) glView.onPause(); super.onPause() }
    override fun onDestroy() {
        if (::engine.isInitialized) engine.close()
        super.onDestroy()
    }
}
