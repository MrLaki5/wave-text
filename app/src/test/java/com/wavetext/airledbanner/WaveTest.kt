package com.wavetext.airledbanner

import com.wavetext.airledbanner.core.ColumnSequencer
import com.wavetext.airledbanner.core.ReturnMode
import com.wavetext.airledbanner.core.SweepState
import com.wavetext.airledbanner.core.WaveDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Simulates a hand swinging sinusoidally, a sensor at 400 Hz and a display. */
class WaveTest {
    private class Lit(val seconds: Double, val column: Int, val handX: Double, val movingRight: Boolean)

    private val rest = 0.5

    private fun simulate(
        swings: Int,
        columns: Int = 24,
        mode: ReturnMode = ReturnMode.BLANK,
        swingSeconds: Double = 0.3,
        meters: Double = 0.45,
        seedMeters: Float = 0.45f,
        hz: Int = 120,
        bias: Double = 0.0,
        noise: Double = 0.0,
        startRight: Boolean = false,
    ): List<Lit> {
        val w = PI / swingSeconds
        val sign = if (startRight) -1 else 1
        val end = rest + swings * swingSeconds
        fun moving(t: Double) = t > rest && t < end
        fun x(t: Double) = sign * meters / 2 * (1 - cos(w * (t.coerceIn(rest, end) - rest)))
        fun v(t: Double) = if (moving(t)) sign * meters / 2 * w * sin(w * (t - rest)) else 0.0
        fun a(t: Double) = if (moving(t)) sign * meters / 2 * w * w * cos(w * (t - rest)) else 0.0

        val random = Random(7)
        val detector = WaveDetector(6f, seedMeters)
        val sequencer = ColumnSequencer(columns, mode, 0.017f)
        val snapshot = SweepState.Snapshot()
        val lit = ArrayList<Lit>()
        var sample = 0
        for (frame in 0..((end + 1) * hz).toInt()) {
            val t = frame.toDouble() / hz
            while (sample / 400.0 <= t) {
                val st = sample++ / 400.0
                detector.onSample((st * 1e9).toLong() + 1, (a(st) + bias + noise * random.nextGaussian()).toFloat())
            }
            detector.state.read(snapshot)
            val column = sequencer.next(
                snapshot.sweepId, snapshot.direction, snapshot.progressAt((t * 1e9).toLong()), snapshot.swingMeters,
            )
            if (column >= 0) lit += Lit(t, column, x(t), v(t) > 0)
        }
        return lit
    }

    private fun swingOf(l: Lit, swingSeconds: Double = 0.3) = ((l.seconds - rest) / swingSeconds).toInt()

    @Test fun staysDarkAtRest() {
        assertTrue(simulate(swings = 0, bias = 0.3, noise = 0.3).isEmpty())
    }

    @Test fun firstSwingShowsWholeMessage() {
        val lit = simulate(swings = 1)
        assertEquals((0 until 24).toList(), lit.map { it.column }.distinct())
        assertTrue(lit.all { it.movingRight })
    }

    @Test fun blankOnReturnLightsOnlyRightwardSwings() {
        val lit = simulate(swings = 8, noise = 0.3, bias = 0.2)
        val bySwing = lit.groupBy { swingOf(it) }
        assertEquals(setOf(0, 2, 4, 6), bySwing.keys)
        bySwing.values.forEach { assertEquals((0 until 24).toList(), it.map(Lit::column).distinct()) }
    }

    @Test fun bidirectionalReadsLeftToRightInSpaceBothWays() {
        val bySwing = simulate(swings = 8, mode = ReturnMode.BIDIRECTIONAL).groupBy { swingOf(it) }
        assertEquals((0..7).toSet(), bySwing.keys)
        for ((swing, lit) in bySwing) {
            assertEquals("swing $swing", 24, lit.map { it.column }.distinct().size)
            val inSpace = lit.sortedBy { it.handX }.map { it.column }
            assertEquals("swing $swing", inSpace.sorted(), inSpace)
        }
    }

    @Test fun longWavingWithSensorBiasStaysInStep() {
        for (bias in listOf(-0.4, 0.4)) {
            val lit = simulate(swings = 30, mode = ReturnMode.BIDIRECTIONAL, bias = bias, noise = 0.3)
            // Swing 30 is after the hand stops, where this much bias may still flicker briefly.
            for ((swing, l) in lit.groupBy { swingOf(it) }.filterKeys { it < 30 }) {
                assertTrue("bias $bias, swing $swing", l.map { it.column }.distinct().size >= 22)
                assertTrue("bias $bias, swing $swing", l.all { it.movingRight == (swing % 2 == 0) })
            }
        }
    }

    @Test fun firstWaveToTheLeftIsBlankThenForwardLights() {
        val lit = simulate(swings = 4, startRight = true)
        assertEquals(setOf(1, 3), lit.map { swingOf(it) }.toSet())
    }

    @Test fun learnsSwingThatDiffersFromSetting() {
        for (seed in listOf(0.25f, 0.8f)) {
            val last = simulate(swings = 9, seedMeters = seed).filter { swingOf(it) == 8 }
            assertEquals((0 until 24).toList(), last.map { it.column }.distinct())
            // Centred: the message is not crammed into one end of the swing.
            assertEquals(0.225, last.map { it.handX }.average(), 0.05)
        }
    }

    @Test fun shortTextIsNotStretched() {
        val lit = simulate(swings = 1, columns = 8)
        val width = lit.last().handX - lit.first().handX
        assertTrue("$width", width in 0.1..0.2)
    }

    @Test fun worksAcrossSpeedsAndRefreshRates() {
        for (hz in listOf(90, 120, 144)) for (seconds in listOf(0.25, 0.3, 0.4)) {
            val fits = (hz * seconds * 0.75).toInt()
            val lit = simulate(swings = 6, columns = fits, hz = hz, swingSeconds = seconds, noise = 0.3)
            for (s in listOf(2, 4)) {
                val seen = lit.filter { swingOf(it, seconds) == s }.map { it.column }.distinct()
                assertEquals("$hz Hz, $seconds s, swing $s", (0 until fits).toList(), seen)
            }
        }
    }

    @Test fun bitmapColumnsAreNeverSkipped() {
        val lit = simulate(swings = 1, columns = 60, hz = 60)
        lit.zipWithNext { a, b -> assertTrue(abs(b.column - a.column) <= 1) }
    }

    @Test fun gentleMovementDoesNotTrigger() {
        assertTrue(simulate(swings = 4, swingSeconds = 0.9).isEmpty())
    }

    @Test fun snapshotsAreNeverTorn() {
        val state = SweepState()
        val writer = Thread {
            for (i in 1..300_000) state.publish(i.toLong(), i, i, i.toFloat(), i.toFloat(), i.toFloat())
        }
        writer.start()
        val s = SweepState.Snapshot()
        while (writer.isAlive) {
            state.read(s)
            if (s.sweepId == 0) continue
            assertEquals(s.nanos, s.sweepId.toLong())
            assertEquals(s.sweepId, s.direction)
            assertEquals(s.sweepId.toFloat(), s.swingMeters)
        }
        writer.join()
    }
}
