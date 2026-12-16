package dev.nexus.core.graphics

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.KeyEvent
import android.view.View
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import android.opengl.GLES20

data class PointerSnapshot(val x: Float, val y: Float, val action: Int, val pointerId: Int)

class NexusGlView(context: Context) : GLSurfaceView(context), View.OnTouchListener {
    private val pointer = AtomicReference(PointerSnapshot(0f, 0f, MotionEvent.ACTION_CANCEL, -1))

    init {
        setEGLContextClientVersion(2)
        setRenderer(CoreRenderer())
        renderMode = RENDERMODE_CONTINUOUSLY
        setOnTouchListener(this)
        isFocusableInTouchMode = true
    }

    override fun onTouch(view: View?, event: MotionEvent): Boolean {
        pointer.set(PointerSnapshot(event.x, event.y, event.actionMasked, event.getPointerId(event.actionIndex.coerceAtMost(event.pointerCount - 1))))
        return true
    }

    fun latestPointer(): PointerSnapshot = pointer.get()

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean = super.onKeyDown(keyCode, event)
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean = super.onKeyUp(keyCode, event)

    private class CoreRenderer : Renderer {
        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES20.glClearColor(0.025f, 0.035f, 0.065f, 1f)
            GLES20.glDisable(GLES20.GL_DITHER)
        }
        override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
            GLES20.glViewport(0, 0, width, height)
        }
        override fun onDrawFrame(gl: GL10?) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        }
    }
}
