package dev.nexus.core.engine

import android.content.Context
import java.io.File

/**
 * Owns the Android-side engine lifecycle. The desktop JVM/native game runtime
 * is deliberately a separate backend: Android's app JVM cannot load desktop
 * LWJGL natives directly.
 */
class EngineController(context: Context, private val listener: EngineListener) {
    private val appContext = context.applicationContext
    private val runtimeDir: File = File(appContext.filesDir, "runtime")
    private val gameDir: File = File(appContext.getExternalFilesDir(null), "minecraft")

    @Volatile private var status = EngineStatus()

    fun initialize() {
        publish(EnginePhase.INITIALIZING, "Preparing engine directories", "Android ARM64: ${android.os.Build.SUPPORTED_ABIS.joinToString()}")
        runCatching {
            check(runtimeDir.mkdirs() || runtimeDir.isDirectory) { "Cannot create runtime directory" }
            check(gameDir.mkdirs() || gameDir.isDirectory) { "Cannot create game directory" }
            publish(EnginePhase.READY, "Nexus Core is ready", "Graphics backend: Android OpenGL ES")
        }.onFailure {
            publish(EnginePhase.FAILED, "Engine initialization failed", it.message ?: "Unknown error")
        }
    }

    fun runtimeDirectory(): File = runtimeDir
    fun gameDirectory(): File = gameDir
    fun currentStatus(): EngineStatus = status

    private fun publish(phase: EnginePhase, message: String, detail: String) {
        val next = EngineStatus(phase, message, detail)
        status = next
        listener.onStatusChanged(next)
    }
}
