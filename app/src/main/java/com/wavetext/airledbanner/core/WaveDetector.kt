package com.wavetext.airledbanner.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Turns acceleration along the wave axis into sweep progress.
 *
 * Acceleration peaks where the hand turns around and crosses zero at mid-swing, so its sign alone
 * does not mark the end of a swing. Acceleration is therefore integrated to velocity, whose sign
 * change is the reversal, and again to distance. Progress is distance over the learned swing
 * length, which keeps columns evenly spaced in the air however the speed varies.
 *
 * Call [onSample] from one thread only. Results are published through [state].
 */
class WaveDetector(private val threshold: Float, swingMeters: Float) {
    enum class Phase { IDLE, FORWARD, RETURN }

    val state = SweepState()

    var phase = Phase.IDLE
        private set

    private val quietLevel = (threshold * 0.25f).coerceIn(0.4f, 1f)

    // Forward and return are learned separately since sensor bias affects them in opposite ways.
    private var forwardSwing = swingMeters
    private var returnSwing = swingMeters

    private var lastNanos = 0L
    private var velocity = 0f
    private var distance = 0f
    private var peakSpeed = 0f
    private var minPeakSpeed = MIN_PEAK_SPEED
    private var firstSweep = false
    private var quietNanos = 0L
    private var sweepNanos = 0L
    private var sweepId = 0

    /** @param acceleration m/s², positive towards the right edge of the display. */
    fun onSample(nanos: Long, acceleration: Float) {
        val elapsed = nanos - lastNanos
        lastNanos = nanos
        if (elapsed <= 0 || elapsed > MAX_GAP_NANOS) {
            toIdle(nanos)
            return
        }
        val dt = elapsed / 1e9f

        quietNanos = if (abs(acceleration) < quietLevel) quietNanos + elapsed else 0L
        // The leak stops sensor bias from accumulating and re-centres velocity while waving. It would
        // also end a sweep early, so it is weak on the first one, which starts from a known standstill.
        val leak = when {
            phase == Phase.IDLE -> IDLE_LEAK_SECONDS
            firstSweep -> FIRST_SWEEP_LEAK_SECONDS
            else -> SWEEP_LEAK_SECONDS
        }
        velocity += acceleration * dt - velocity * min(1f, dt / leak)

        if (quietNanos >= QUIET_NANOS) {
            toIdle(nanos)
            return
        }

        if (phase == Phase.IDLE) {
            // Requiring matching signs ignores the braking spike of a gentle move.
            if (abs(acceleration) >= threshold && acceleration * velocity > 0f) {
                minPeakSpeed = MIN_PEAK_SPEED
                begin(if (acceleration > 0f) Phase.FORWARD else Phase.RETURN)
                firstSweep = true
            } else {
                return
            }
        }

        sweepNanos += elapsed
        val speed = if (phase == Phase.FORWARD) velocity else -velocity
        if (speed <= 0f) {
            learnSwing()
            minPeakSpeed = max(MIN_PEAK_SPEED, peakSpeed * REBOUND_RATIO)
            firstSweep = false
            begin(if (phase == Phase.FORWARD) Phase.RETURN else Phase.FORWARD)
        } else if (sweepNanos > MAX_SWEEP_NANOS) {
            toIdle(nanos)
            return
        } else {
            distance += speed * dt
            peakSpeed = max(peakSpeed, speed)
        }
        publish(nanos)
    }

    private fun begin(next: Phase) {
        phase = next
        distance = 0f
        peakSpeed = 0f
        sweepNanos = 0L
        sweepId++
    }

    private fun learnSwing() {
        if (distance < MIN_SWING_METERS) return
        if (phase == Phase.FORWARD) {
            forwardSwing += (distance - forwardSwing) * LEARN_RATE
        } else {
            returnSwing += (distance - returnSwing) * LEARN_RATE
        }
    }

    private fun toIdle(nanos: Long) {
        velocity = 0f
        if (phase == Phase.IDLE) return
        phase = Phase.IDLE
        publish(nanos)
    }

    private fun publish(nanos: Long) {
        val swing = if (phase == Phase.RETURN) returnSwing else forwardSwing
        state.publish(
            nanos = nanos,
            sweepId = sweepId,
            direction = when {
                phase == Phase.IDLE || peakSpeed < minPeakSpeed -> 0
                phase == Phase.FORWARD -> 1
                else -> -1
            },
            progress = distance / swing,
            progressPerSecond = abs(velocity) / swing,
            swingMeters = swing,
        )
    }

    private companion object {
        const val MAX_GAP_NANOS = 200_000_000L
        const val QUIET_NANOS = 200_000_000L
        const val MAX_SWEEP_NANOS = 1_200_000_000L
        const val IDLE_LEAK_SECONDS = 0.3f
        const val FIRST_SWEEP_LEAK_SECONDS = 5f
        const val SWEEP_LEAK_SECONDS = 1.6f
        const val MIN_SWING_METERS = 0.12f
        const val LEARN_RATE = 0.6f

        /** Slower than this is a tremor, not a swing. */
        const val MIN_PEAK_SPEED = 0.3f

        /** A reversal slower than this share of the previous peak is the rebound of a hand stopping. */
        const val REBOUND_RATIO = 0.35f
    }
}

/** Lock-free hand-off (a seqlock) from the single sensor thread to the frame callback. */
class SweepState {
    class Snapshot {
        var nanos = 0L
        var sweepId = 0

        /** 1 forward, -1 return, 0 dark. */
        var direction = 0
        var progress = 0f
        var progressPerSecond = 0f
        var swingMeters = 1f

        /** Progress expected at [atNanos], limited so that a stalled sensor cannot run away. */
        fun progressAt(atNanos: Long): Float {
            val ahead = (atNanos - nanos).coerceIn(0L, MAX_LOOKAHEAD_NANOS)
            return progress + progressPerSecond * (ahead / 1e9f)
        }
    }

    @Volatile private var sequence = 0
    @Volatile private var nanos = 0L
    @Volatile private var sweepId = 0
    @Volatile private var direction = 0
    @Volatile private var progress = 0f
    @Volatile private var progressPerSecond = 0f
    @Volatile private var swingMeters = 1f

    @Suppress("NON_ATOMIC_OPERATION_ON_VOLATILE") // single writer
    internal fun publish(
        nanos: Long,
        sweepId: Int,
        direction: Int,
        progress: Float,
        progressPerSecond: Float,
        swingMeters: Float,
    ) {
        sequence++
        this.nanos = nanos
        this.sweepId = sweepId
        this.direction = direction
        this.progress = progress
        this.progressPerSecond = progressPerSecond
        this.swingMeters = swingMeters
        sequence++
    }

    fun read(into: Snapshot) {
        while (true) {
            val before = sequence
            into.nanos = nanos
            into.sweepId = sweepId
            into.direction = direction
            into.progress = progress
            into.progressPerSecond = progressPerSecond
            into.swingMeters = swingMeters
            if (before and 1 == 0 && before == sequence) return
        }
    }

    private companion object {
        const val MAX_LOOKAHEAD_NANOS = 60_000_000L
    }
}
