package com.wavetext.airledbanner.core

import java.text.Normalizer
import kotlin.math.max

/** A message flattened to matrix columns; bit 0 of each column is the top row. */
class LedMessage(
    val rows: Int,
    val columns: IntArray,
    /** Characters plus icons. */
    val symbolCount: Int,
    val hasUnsupported: Boolean,
) {
    val isBlank: Boolean = columns.all { it == 0 }

    companion object {
        const val MAX_TEXT_LENGTH = 80
        private val ICON_TOKEN = Regex(":(${LedIcon.NAME.pattern}):")

        /** Names that [text] references as `:name:`, whether or not such icons exist. */
        fun iconNames(text: String): Set<String> = buildSet {
            var at = 0
            while (true) {
                val match = ICON_TOKEN.find(text, at) ?: break
                add(match.groupValues[1])
                at = match.range.last // a closing colon may also open the next token
            }
        }

        fun of(text: String, font: MatrixFont, icons: List<LedIcon>, spacing: Int): LedMessage {
            val ledFont = LedFont.of(font)
            val byName = icons.associateBy { it.name }
            val source = Normalizer.normalize(text, Normalizer.Form.NFC)
            val symbols = ArrayList<Pair<IntArray, Int>>() // columns to height
            var unsupported = false

            var i = 0
            while (i < source.length) {
                val icon = ICON_TOKEN.matchAt(source, i)?.let { byName[it.groupValues[1]] }
                if (icon != null) {
                    symbols += icon.columns.toIntArray() to icon.size
                    i += icon.token.length
                    continue
                }
                val codePoint = source.codePointAt(i)
                i += Character.charCount(codePoint)
                if (isInvisible(codePoint)) continue
                val printable = if (Character.isWhitespace(codePoint)) ' '.code else codePoint
                if (!ledFont.supports(printable)) unsupported = true
                symbols += ledFont.glyph(printable) to ledFont.rows
            }

            // A 12-pixel icon next to 8-row text needs the taller matrix; shorter symbols are centred.
            val rows = max(font.rows, symbols.maxOfOrNull { it.second } ?: 0)
            val columns = ArrayList<Int>()
            symbols.forEachIndexed { index, (glyph, height) ->
                if (index > 0) repeat(spacing) { columns += 0 }
                glyph.forEach { columns += it shl (rows - height) / 2 }
            }
            return LedMessage(rows, columns.toIntArray(), symbols.size, unsupported)
        }

        private fun isInvisible(codePoint: Int) = when (Character.getType(codePoint).toByte()) {
            Character.FORMAT, Character.NON_SPACING_MARK, Character.ENCLOSING_MARK -> true
            else -> false
        }
    }
}

/** How much text one swing can hold at a given refresh rate. */
object SweepBudget {
    private const val SWING_SECONDS = 0.3f

    /** The start and end of a swing are too slow to carry text. */
    private const val USABLE = 0.8f

    fun columns(refreshHz: Float): Int = (refreshHz * SWING_SECONDS * USABLE).toInt()

    fun characters(refreshHz: Float, font: MatrixFont, spacing: Int): Int {
        val glyphWidth = if (font == MatrixFont.ROWS_8) 4 else 5
        return columns(refreshHz) / (glyphWidth + spacing)
    }
}
