package com.wavetext.airledbanner.projection

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import java.util.concurrent.CountDownLatch

/**
 * Draws a frame on every display refresh from its own thread, so UI work cannot delay it.
 * Frames are submitted even while dark: letting the display idle would drop its refresh rate just
 * as the next swing starts.
 */
@SuppressLint("ViewConstructor")
class ProjectionView(
    context: Context,
    private val drawer: FrameDrawer,
    private val refreshHz: Float,
) : SurfaceView(context), SurfaceHolder.Callback {
    private var loop: Loop? = null

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        loop?.stop()
        requestFrameRate(holder.surface)
        loop = Loop(holder.surface, width, height).also { it.start() }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        // The surface becomes invalid on return, so wait for the frame in progress.
        loop?.stop()
        loop = null
    }

    private fun requestFrameRate(surface: Surface) {
        if (Build.VERSION.SDK_INT >= 31) {
            surface.setFrameRate(refreshHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT, Surface.CHANGE_FRAME_RATE_ALWAYS)
        } else if (Build.VERSION.SDK_INT >= 30) {
            surface.setFrameRate(refreshHz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
        }
    }

    private inner class Loop(
        private val surface: Surface,
        private val width: Int,
        private val height: Int,
    ) : Choreographer.FrameCallback {
        private val thread = HandlerThread("wave-render", Process.THREAD_PRIORITY_URGENT_DISPLAY)
        private lateinit var handler: Handler
        private var running = true
        private var frames = 0
        private var firstNanos = 0L
        private var lastNanos = 0L

        fun start() {
            thread.start()
            handler = Handler(thread.looper)
            handler.post {
                drawer.resize(width, height, (1e9 / refreshHz).toLong())
                Choreographer.getInstance().postFrameCallback(this)
            }
        }

        fun stop() {
            val stopped = CountDownLatch(1)
            handler.post {
                running = false
                Choreographer.getInstance().removeFrameCallback(this)
                logPacing()
                stopped.countDown()
            }
            stopped.await()
            thread.quitSafely()
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!running || !surface.isValid) return
            Choreographer.getInstance().postFrameCallback(this)
            if (firstNanos == 0L) firstNanos = frameTimeNanos else frames++
            lastNanos = frameTimeNanos
            val canvas = try {
                surface.lockHardwareCanvas()
            } catch (_: IllegalStateException) {
                return // the surface was released under us; surfaceDestroyed follows
            }
            try {
                drawer.draw(canvas, frameTimeNanos)
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
        }

        private fun logPacing() {
            if (frames == 0) return
            val hz = frames * 1e9 / (lastNanos - firstNanos)
            Log.i("WaveText", "Frame pacing: %.1f Hz of %.0f Hz".format(hz, refreshHz))
        }
    }
}
