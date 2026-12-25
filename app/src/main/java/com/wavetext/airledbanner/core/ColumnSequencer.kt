package com.wavetext.airledbanner.core

/**
 * Picks the message column to light in each frame.
 *
 * Sweep progress sets the target column, but at most one new column is taken per frame: mid-swing
 * the hand can cross several column widths between frames, and skipping any would garble a letter.
 * The lag is made up as the hand slows. Text too long for the swing loses its end, not its middle.
 *
 * @param pitchMeters physical height of one matrix row, used to keep short text from being stretched.
 */
class ColumnSequencer(
    private val columnCount: Int,
    private val returnMode: ReturnMode,
    private val pitchMeters: Float,
) {
    private var sweepId = -1
    private var step = -1

    /** @return the column index to light, or -1 for a dark frame. */
    fun next(sweepId: Int, direction: Int, progress: Float, swingMeters: Float): Int {
        if (direction == 0 || columnCount == 0) return -1
        if (direction < 0 && returnMode == ReturnMode.BLANK) return -1
        if (sweepId != this.sweepId) {
            this.sweepId = sweepId
            step = -1
        }
        val span = (columnCount * pitchMeters / swingMeters).coerceAtMost(MAX_SPAN)
        val position = (progress - (1f - span) / 2f) / span
        if (position < 0f && step < 0) return -1

        val target = (position * columnCount).toInt()
        if (step == columnCount - 1 && target >= columnCount) return -1
        if (target > step) step++
        return if (direction > 0) step else columnCount - 1 - step
    }

    private companion object {
        const val MAX_SPAN = 0.9f
    }
}
