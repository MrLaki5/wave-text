package com.wavetext.airledbanner.core

import java.text.Normalizer

/** A proportional bitmap font. Glyphs are arrays of columns, bit 0 being the top row. */
class LedFont private constructor(val rows: Int, private val glyphs: Map<Int, IntArray>) {

    /** Falls back to the unaccented letter, then to an outlined box. */
    fun glyph(codePoint: Int): IntArray = glyphs[codePoint] ?: unaccented(codePoint) ?: missing

    fun supports(codePoint: Int): Boolean = codePoint in glyphs || unaccented(codePoint) != null

    private fun unaccented(codePoint: Int): IntArray? {
        val base = Normalizer.normalize(String(Character.toChars(codePoint)), Normalizer.Form.NFD).codePointAt(0)
        return glyphs[base]
    }

    private val missing = run {
        val top = rows / 8
        val height = rows - 2 * top
        val side = ((1 shl height) - 1) shl top
        val caps = (1 shl top) or (1 shl (top + height - 1))
        intArrayOf(side, caps, caps, side)
    }

    companion object {
        private val cache = arrayOfNulls<LedFont>(MatrixFont.entries.size)

        @Synchronized
        fun of(font: MatrixFont): LedFont = cache[font.ordinal] ?: load(font).also { cache[font.ordinal] = it }

        private fun load(font: MatrixFont): LedFont {
            val stream = checkNotNull(LedFont::class.java.getResourceAsStream(font.resource)) { font.resource }
            val glyphs = HashMap<Int, IntArray>()
            stream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val space = line.indexOf(' ')
                    if (space < 0) continue // the rows= header
                    glyphs[line.substring(0, space).toInt(16)] =
                        line.substring(space + 1).split(',').map { it.toInt(16) }.toIntArray()
                }
            }
            return LedFont(font.rows, glyphs)
        }
    }
}
