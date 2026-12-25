package com.wavetext.airledbanner

import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.test.core.app.ApplicationProvider
import com.wavetext.airledbanner.core.DisplayMode
import com.wavetext.airledbanner.core.Draft
import com.wavetext.airledbanner.core.ExitGesture
import com.wavetext.airledbanner.core.LedColors
import com.wavetext.airledbanner.core.LedMessage
import com.wavetext.airledbanner.core.MatrixFont
import com.wavetext.airledbanner.core.OrientationLock
import com.wavetext.airledbanner.core.ProjectionConfig
import com.wavetext.airledbanner.core.SweepSettings
import com.wavetext.airledbanner.core.SweepState
import com.wavetext.airledbanner.projection.BannerDrawer
import com.wavetext.airledbanner.projection.ProjectionActivity
import com.wavetext.airledbanner.projection.SliceDrawer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
class ProjectionActivityTest {
    private val context = ApplicationProvider.getApplicationContext<WaveTextApp>()
    private val sensors = context.getSystemService(SensorManager::class.java)

    private fun launch(
        sweep: SweepSettings = SweepSettings(),
        mode: DisplayMode = DisplayMode.AIR_WAVE,
        sensorType: Int? = Sensor.TYPE_LINEAR_ACCELERATION,
    ): ActivityController<ProjectionActivity> {
        sensorType?.let { shadowOf(sensors).addSensor(ShadowSensor.newInstance(it)) }
        val config = ProjectionConfig(Draft("HI", mode = mode), sweep, emptyList())
        return Robolectric.buildActivity(ProjectionActivity::class.java, ProjectionActivity.intent(context, config))
    }

    private val ActivityController<ProjectionActivity>.keepsScreenOn
        get() = get().window.attributes.flags and FLAG_KEEP_SCREEN_ON != 0

    @Test fun takesAndReleasesBrightnessWakeAndSensor() {
        val c = launch().create().start().resume()
        repeat(2) { // leaving and returning must behave the same every time
            assertEquals(1f, c.get().window.attributes.screenBrightness)
            assertTrue(c.keepsScreenOn)
            assertTrue(shadowOf(sensors).listeners.isNotEmpty())
            c.pause()
            assertEquals(-1f, c.get().window.attributes.screenBrightness)
            assertFalse(c.keepsScreenOn)
            assertTrue(shadowOf(sensors).listeners.isEmpty())
            c.resume()
        }
        c.pause().stop().destroy()
    }

    @Test fun fallsBackToRawAccelerometer() {
        val c = launch(sensorType = Sensor.TYPE_ACCELEROMETER).create().start().resume()
        assertFalse(c.get().isFinishing)
        assertTrue(shadowOf(sensors).listeners.isNotEmpty())
        c.pause()
    }

    @Test fun closesWithoutAnyMotionSensorButBannerStillRuns() {
        assertTrue(launch(sensorType = null).create().get().isFinishing)
        assertFalse(launch(mode = DisplayMode.BANNER, sensorType = null).create().get().isFinishing)
    }

    @Test fun locksOrientation() {
        fun orientation(lock: OrientationLock) =
            launch(SweepSettings(orientation = lock)).create().get().requestedOrientation
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LOCKED, orientation(OrientationLock.CURRENT))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, orientation(OrientationLock.PORTRAIT))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE, orientation(OrientationLock.LANDSCAPE))
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, orientation(OrientationLock.UNLOCKED))
    }

    private fun ProjectionActivity.touch(action: Int, downTime: Long, at: Long) {
        val event = MotionEvent.obtain(downTime, at, action, 50f, 50f, 0)
        dispatchTouchEvent(event)
        event.recycle()
    }

    @Test fun singleTapStaysDoubleTapExits() {
        val activity = launch().create().start().resume().get()
        activity.touch(MotionEvent.ACTION_DOWN, 1000, 1000)
        activity.touch(MotionEvent.ACTION_UP, 1000, 1030)
        assertFalse(activity.isFinishing)
        activity.touch(MotionEvent.ACTION_DOWN, 1150, 1150)
        activity.touch(MotionEvent.ACTION_UP, 1150, 1180)
        assertTrue(activity.isFinishing)
    }

    @Test fun longPressExitsOnlyWhenChosen() {
        for (gesture in ExitGesture.entries) {
            val activity = launch(SweepSettings(exitGesture = gesture)).create().start().resume().get()
            val now = android.os.SystemClock.uptimeMillis()
            activity.touch(MotionEvent.ACTION_DOWN, now, now)
            ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            assertEquals(gesture == ExitGesture.LONG_PRESS, activity.isFinishing)
        }
    }

    private fun Bitmap.litColumns() = (0 until width).filter { x ->
        (0 until height).any { getPixel(x, it) != Color.BLACK }
    }

    @Test fun sliceIsThinCentredAndOtherwisePureBlack() {
        val message = LedMessage.of("H", MatrixFont.ROWS_8, emptyList(), 1)
        for (px in 1..3) {
            val state = SweepState()
            val drawer = SliceDrawer(message, LedColors.RED, SweepSettings(columnWidthPx = px), state, 16000f)
            drawer.resize(301, 640, 8_333_333)
            val bitmap = Bitmap.createBitmap(301, 640, Bitmap.Config.ARGB_8888)
            drawer.draw(Canvas(bitmap), 0)
            assertTrue(bitmap.litColumns().isEmpty())
            state.publish(1, 1, 1, 0.5f, 0f, 0.45f)
            drawer.draw(Canvas(bitmap), 1)
            val lit = bitmap.litColumns()
            assertEquals(px, lit.size)
            assertEquals(150.0, lit.average(), 1.0)
            assertEquals(LedColors.RED, (0 until 640).map { bitmap.getPixel(lit[0], it) }.first { it != Color.BLACK })
        }
    }

    @Test fun bannerScrollsLeftAndLoops() {
        val message = LedMessage.of("I", MatrixFont.ROWS_8, emptyList(), 1)
        val drawer = BannerDrawer(message, LedColors.WHITE, 10f)
        drawer.resize(400, 80, 8_333_333)
        val seen = (0..80).map { step ->
            val bitmap = Bitmap.createBitmap(400, 80, Bitmap.Config.ARGB_8888)
            drawer.draw(Canvas(bitmap), 1 + step * 100_000_000L)
            bitmap.litColumns().minOrNull()
        }
        val firstPass = seen.drop(1).takeWhile { it != 0 && it != null }.map { it!! }
        assertTrue(firstPass.size > 20)
        assertEquals(firstPass.sortedDescending(), firstPass)
        assertTrue("reappears on the right", seen.drop(firstPass.size + 1).any { it != null && it > 300 })
    }
}
