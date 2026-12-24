package com.wavetext.airledbanner.projection

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.wavetext.airledbanner.core.ColumnPosition
import com.wavetext.airledbanner.core.ColumnSequencer
import com.wavetext.airledbanner.core.LedMessage
import com.wavetext.airledbanner.core.SweepSettings
import com.wavetext.airledbanner.core.SweepState

/** Draws one frame. [draw] runs on every display refresh and must not allocate. */
interface FrameDrawer {
    /** @param periodNanos time between frames. */
    fun resize(width: Int, height: Int, periodNanos: Long)
    fun draw(canvas: Canvas, frameNanos: Long)
}

/** Air Wave: a single thin column of the message, chosen by where the hand is in its swing. */
class SliceDrawer(
    private val message: LedMessage,
    color: Int,
    private val settings: SweepSettings,
    private val state: SweepState,
    private val pixelsPerMeter: Float,
) : FrameDrawer {
    private val paint = Paint().apply {
        this.color = color
        isAntiAlias = false
    }
    private val snapshot = SweepState.Snapshot()
    private val tops = FloatArray(message.rows)
    private var dotHeight = 0f
    private var left = 0f
    private var latencyNanos = 0L
    private var sequencer: ColumnSequencer? = null

    override fun resize(width: Int, height: Int, periodNanos: Long) {
        val margin = height * MARGIN
        val pitch = (height - 2 * margin) / message.rows
        dotHeight = pitch * DOT_FILL
        for (row in tops.indices) tops[row] = margin + row * pitch
        left = when (settings.columnPosition) {
            ColumnPosition.LEFT -> margin
            ColumnPosition.CENTER -> (width - settings.columnWidthPx) / 2f
            ColumnPosition.RIGHT -> width - margin - settings.columnWidthPx
        }.toInt().toFloat()
        latencyNanos = LATENCY_FRAMES * periodNanos
        sequencer = ColumnSequencer(message.columns.size, settings.returnMode, pitch / pixelsPerMeter)
    }

    override fun draw(canvas: Canvas, frameNanos: Long) {
        canvas.drawColor(Color.BLACK)
        val sequencer = sequencer ?: return
        state.read(snapshot)
        // Aim for where the hand will be once this frame is actually lit.
        val progress = snapshot.progressAt(frameNanos + latencyNanos)
        val column = sequencer.next(snapshot.sweepId, snapshot.direction, progress, snapshot.swingMeters)
        if (column < 0) return
        val bits = message.columns[column]
        for (row in tops.indices) {
            if (bits shr row and 1 == 1) {
                canvas.drawRect(left, tops[row], left + settings.columnWidthPx, tops[row] + dotHeight, paint)
            }
        }
    }

    private companion object {
        const val MARGIN = 0.04f
        const val DOT_FILL = 0.88f
        const val LATENCY_FRAMES = 2L
    }
}

/** Classic banner: round dots scrolling right to left. */
class BannerDrawer(
    private val message: LedMessage,
    color: Int,
    private val columnsPerSecond: Float,
) : FrameDrawer {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeCap = Paint.Cap.ROUND
    }

    /** x,y pairs ordered by column; [firstDot] gives each column's offset into it. */
    private val dots = FloatArray(2 * message.columns.sumOf { Integer.bitCount(it) })
    private val firstDot = IntArray(message.columns.size + 1)
    private var width = 0
    private var pitch = 1f
    private var startNanos = 0L

    override fun resize(width: Int, height: Int, periodNanos: Long) {
        this.width = width
        pitch = height * 0.86f / message.rows
        val top = (height - pitch * message.rows) / 2
        paint.strokeWidth = pitch * 0.82f
        var n = 0
        message.columns.forEachIndexed { x, bits ->
            firstDot[x] = n
            for (row in 0 until message.rows) if (bits shr row and 1 == 1) {
                dots[n++] = (x + 0.5f) * pitch
                dots[n++] = top + (row + 0.5f) * pitch
            }
        }
        firstDot[message.columns.size] = n
    }

    override fun draw(canvas: Canvas, frameNanos: Long) {
        canvas.drawColor(Color.BLACK)
        if (startNanos == 0L) startNanos = frameNanos
        val size = message.columns.size
        val loopColumns = width / pitch + size
        val travelled = (frameNanos - startNanos) / 1e9 * columnsPerSecond % loopColumns
        val offset = width - travelled.toFloat() * pitch

        val from = (-offset / pitch).toInt().coerceIn(0, size)
        val to = ((width - offset) / pitch + 1).toInt().coerceIn(from, size)
        val start = firstDot[from]
        val count = firstDot[to] - start
        if (count == 0) return
        canvas.translate(offset, 0f)
        canvas.drawPoints(dots, start, count, paint)
    }
}
