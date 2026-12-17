package org.decodethefuture.osada.game.render

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay

/** The GL surface: OpenGL ES 3 with 4× multisampling where the phone offers it. */
@SuppressLint("ViewConstructor")
class GameView(context: Context, val renderer: GameRenderer) : GLSurfaceView(context) {
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(MsaaChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    /** Renders at most ~720 px wide and lets the compositor scale up: crisp enough, far cheaper on big screens. */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        val scale = minOf(1f, 720f / w)
        holder.setFixedSize((w * scale).toInt(), (h * scale).toInt())
    }

    private class MsaaChooser : EGLConfigChooser {
        private val es3Bit = 0x40

        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val withMsaa = intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                EGL10.EGL_SAMPLE_BUFFERS, 1, EGL10.EGL_SAMPLES, 4, EGL10.EGL_NONE,
            )
            val plain = intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_RENDERABLE_TYPE, es3Bit, EGL10.EGL_NONE,
            )
            val fallback = intArrayOf(
                EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_RENDERABLE_TYPE, es3Bit, EGL10.EGL_NONE,
            )
            for (attrs in listOf(withMsaa, plain, fallback)) {
                val n = IntArray(1)
                val configs = arrayOfNulls<EGLConfig>(1)
                if (egl.eglChooseConfig(display, attrs, configs, 1, n) && n[0] > 0) return configs[0]!!
            }
            error("No OpenGL ES 3 config")
        }
    }
}
