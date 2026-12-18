package dev.nexus.core.engine

import android.content.Context
import android.os.Handler
import android.os.Looper
import dev.nexus.core.runtime.AndroidRuntimeInstaller
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Owns Android-side runtime preparation. Game execution remains delegated to
 * the upstream Android JVM bridge; Android's app JVM cannot load desktop LWJGL.
 */
class EngineController(context: Context, private val listener: EngineListener) : AutoCloseable {
    private val appContext = context.applicationContext
    private val runtimeDir = File(appContext.filesDir, "runtime")
    private val gameDir = File(appContext.getExternalFilesDir(null), "minecraft")
    private val worker: ExecutorService = Executors.newSingleThreadExecutor { task ->
        Thread(task, "Nexus-Runtime-Installer").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var status = EngineStatus()
    @Volatile private var runtimeInstallInProgress = false

    fun initialize() {
        publish(EnginePhase.INITIALIZING, "Preparing engine directories",
            "Android ABIs: ${android.os.Build.SUPPORTED_ABIS.joinToString()}")
        runCatching {
            check(runtimeDir.mkdirs() || runtimeDir.isDirectory) { "Cannot create runtime directory" }
            check(gameDir.mkdirs() || gameDir.isDirectory) { "Cannot create game directory" }
            publish(EnginePhase.READY, "Nexus Core is ready",
                "Runtime installer ready · Graphics backend: Android OpenGL ES")
        }.onFailure {
            publish(EnginePhase.FAILED, "Engine initialization failed", it.message ?: "Unknown error")
        }
    }

    /**
     * Downloads, verifies and installs the signed ARM64 JRE off the UI thread.
     * Call with Java 17, 21 or 25 according to the selected Minecraft version.
     */
    fun installJavaRuntime(javaMajor: Int, onComplete: (Result<AndroidRuntimeInstaller.InstalledRuntime>) -> Unit = {}) {
        check(!runtimeInstallInProgress) { "A Java runtime installation is already running" }
        runtimeInstallInProgress = true
        publish(EnginePhase.INSTALLING_RUNTIME, "Installing Java $javaMajor runtime",
            "Downloading and verifying signed ARM64 runtime archives")
        worker.execute {
            val result = runCatching {
                AndroidRuntimeInstaller.fromAssets(appContext).install(javaMajor)
            }
            runtimeInstallInProgress = false
            result.fold(
                onSuccess = { runtime ->
                    publishOnMain(EnginePhase.READY, "Java ${runtime.javaMajor} runtime installed",
                        "Runtime: ${runtime.home.absolutePath}")
                },
                onFailure = { error ->
                    publishOnMain(EnginePhase.FAILED, "Java runtime installation failed",
                        error.message ?: error.javaClass.simpleName)
                }
            )
            mainHandler.post { onComplete(result) }
        }
    }

    fun runtimeDirectory(): File = runtimeDir
    fun gameDirectory(): File = gameDir
    fun currentStatus(): EngineStatus = status

    private fun publishOnMain(phase: EnginePhase, message: String, detail: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) publish(phase, message, detail)
        else mainHandler.post { publish(phase, message, detail) }
    }

    private fun publish(phase: EnginePhase, message: String, detail: String) {
        val next = EngineStatus(phase, message, detail)
        status = next
        listener.onStatusChanged(next)
    }

    override fun close() {
        worker.shutdownNow()
    }
}
