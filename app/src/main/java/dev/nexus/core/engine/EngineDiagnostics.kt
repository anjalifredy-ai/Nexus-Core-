package dev.nexus.core.engine

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import dev.nexus.core.runtime.DeviceProfile
import java.util.concurrent.atomic.AtomicReference

data class GraphicsInfo(
    val vendor: String,
    val renderer: String,
    val version: String,
    val maxTextureSize: Int
)

class EngineDiagnostics(context: Context) {
    val deviceProfile: DeviceProfile = DeviceProfile.detect(context)
    private val graphics = AtomicReference<GraphicsInfo?>(null)

    fun recordGraphicsContext() {
        graphics.set(
            GraphicsInfo(
                vendor = GLES20.glGetString(GLES20.GL_VENDOR).orEmpty(),
                renderer = GLES20.glGetString(GLES20.GL_RENDERER).orEmpty(),
                version = GLES20.glGetString(GLES20.GL_VERSION).orEmpty(),
                maxTextureSize = IntArray(1).also {
                    GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, it, 0)
                }[0]
            )
        )
    }

    fun graphicsInfo(): GraphicsInfo? = graphics.get()
}
