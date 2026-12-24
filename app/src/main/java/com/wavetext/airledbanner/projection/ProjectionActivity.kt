package com.wavetext.airledbanner.projection

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.DisplayMode
import com.wavetext.airledbanner.core.ExitGesture
import com.wavetext.airledbanner.core.LedMessage
import com.wavetext.airledbanner.core.OrientationLock
import com.wavetext.airledbanner.core.ProjectionConfig
import com.wavetext.airledbanner.core.WaveDetector
import com.wavetext.airledbanner.data.AppJson
import kotlinx.serialization.SerializationException

/** Fullscreen projection, for both Air Wave and the banner. */
class ProjectionActivity : ComponentActivity() {
    private var motion: MotionSource? = null
    private lateinit var gestures: GestureDetector
    private var previousBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE

    /** Turning by 180° changes the wave axis without a configuration change. */
    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayChanged(displayId: Int) = updateRotation()
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = try {
            intent.getStringExtra(EXTRA_CONFIG)?.let { AppJson.decodeFromString<ProjectionConfig>(it) }
        } catch (_: SerializationException) {
            null
        }
        if (config == null) return finish()
        val (draft, sweep, icons) = config
        val airWave = draft.mode == DisplayMode.AIR_WAVE

        requestedOrientation = when {
            !airWave -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            sweep.orientation == OrientationLock.CURRENT -> ActivityInfo.SCREEN_ORIENTATION_LOCKED
            sweep.orientation == OrientationLock.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            sweep.orientation == OrientationLock.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        val message = LedMessage.of(draft.text, draft.font, icons, sweep.letterSpacing)
        val mode = currentDisplay().fastestMode()
        window.attributes = window.attributes.apply {
            preferredDisplayModeId = mode.modeId
            layoutInDisplayCutoutMode = when {
                Build.VERSION.SDK_INT >= 30 -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                Build.VERSION.SDK_INT >= 28 -> WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                else -> return@apply
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val drawer = if (airWave) {
            val detector = WaveDetector(sweep.threshold, sweep.swingMeters)
            val source = MotionSource(this, detector)
            if (!source.isAvailable) {
                Toast.makeText(this, R.string.no_motion_sensor, Toast.LENGTH_LONG).show()
                return finish()
            }
            motion = source
            // Some devices report a nonsensical ydpi; the density bucket is then the better guess.
            val metrics = resources.displayMetrics
            val dpi = metrics.ydpi.takeIf { it / metrics.densityDpi in 0.6f..1.7f } ?: metrics.densityDpi.toFloat()
            SliceDrawer(message, draft.color, sweep, detector.state, dpi / METERS_PER_INCH)
        } else {
            BannerDrawer(message, draft.color, sweep.bannerSpeed)
        }
        setContentView(ProjectionView(this, drawer, mode.refreshRate).apply {
            contentDescription = draft.text
        })

        val exitOnDoubleTap = sweep.exitGesture == ExitGesture.DOUBLE_TAP
        gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (exitOnDoubleTap) finish()
                return exitOnDoubleTap
            }

            override fun onLongPress(e: MotionEvent) {
                if (!exitOnDoubleTap) finish()
            }
        })
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        (::gestures.isInitialized && gestures.onTouchEvent(event)) || super.dispatchTouchEvent(event)

    override fun onResume() {
        super.onResume()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            previousBrightness = screenBrightness
            screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
        }
        hideSystemBars()
        updateRotation()
        getSystemService(DisplayManager::class.java)
            .registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        motion?.start()
    }

    override fun onPause() {
        motion?.stop()
        getSystemService(DisplayManager::class.java).unregisterDisplayListener(displayListener)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = previousBrightness }
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun updateRotation() {
        motion?.rotation = currentDisplay().rotation
    }

    private fun currentDisplay(): Display = ContextCompat.getDisplayOrDefault(this)

    companion object {
        private const val EXTRA_CONFIG = "config"
        private const val METERS_PER_INCH = 0.0254f

        fun intent(context: Context, config: ProjectionConfig): Intent =
            Intent(context, ProjectionActivity::class.java)
                .putExtra(EXTRA_CONFIG, AppJson.encodeToString(config))
    }
}
