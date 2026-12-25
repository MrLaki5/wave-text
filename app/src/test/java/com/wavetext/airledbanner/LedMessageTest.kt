package com.wavetext.airledbanner

import com.wavetext.airledbanner.core.LedFont
import com.wavetext.airledbanner.core.LedIcon
import com.wavetext.airledbanner.core.LedMessage
import com.wavetext.airledbanner.core.MatrixFont
import com.wavetext.airledbanner.core.SweepBudget
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LedMessageTest {
    private fun render(message: LedMessage) = (0 until message.rows).map { y ->
        message.columns.joinToString("") { if (it shr y and 1 == 1) "#" else "." }
    }

    @Test fun rendersTopRowFirst() {
        val rows = render(LedMessage.of("L", MatrixFont.ROWS_8, emptyList(), 1))
        assertEquals("#...", rows.first { '#' in it })
        assertEquals("####", rows.last { '#' in it })
    }

    @Test fun everyAsciiGlyphFitsItsMatrixAndIsDistinct() {
        for (font in MatrixFont.entries) {
            val seen = HashMap<List<Int>, Int>()
            for (c in 0x21..0x7E) {
                assertTrue(LedFont.of(font).supports(c))
                val glyph = LedFont.of(font).glyph(c)
                assertTrue(glyph.all { it ushr font.rows == 0 })
                assertEquals("$font ${c.toChar()}", null, seen.put(glyph.toList(), c)?.toChar())
            }
        }
    }

    @Test fun insertsIconsInline() {
        val heart = LedIcon.STARTERS.first { it.name == "heart" }
        val message = LedMessage.of(":heart:", MatrixFont.ROWS_8, listOf(heart), 1)
        assertArrayEquals(heart.columns.toIntArray(), message.columns)
        assertEquals(3, LedMessage.of("I:heart:U", MatrixFont.ROWS_8, listOf(heart), 1).symbolCount)
    }

    @Test fun unknownTokensAndColonsStayText() {
        assertEquals(6, LedMessage.of(":nope:", MatrixFont.ROWS_8, emptyList(), 1).symbolCount)
        val heart = LedIcon.STARTERS.first { it.name == "heart" }
        assertEquals(6, LedMessage.of("10:30:heart:", MatrixFont.ROWS_8, listOf(heart), 1).symbolCount)
        assertEquals(setOf("30", "heart"), LedMessage.iconNames("10:30:heart:"))
    }

    @Test fun tallIconGrowsMatrixAndCentresText() {
        val icon = LedIcon("big", 12, List(12) { 0xFFF })
        val plain = LedMessage.of("A", MatrixFont.ROWS_8, emptyList(), 1).columns
        val mixed = LedMessage.of("A:big:", MatrixFont.ROWS_8, listOf(icon), 1)
        assertEquals(12, mixed.rows)
        assertEquals(plain.map { it shl 2 }, mixed.columns.take(plain.size))
    }

    @Test fun flagsUnsupportedCharacters() {
        assertTrue(LedMessage.of("\uD83D\uDE00", MatrixFont.ROWS_8, emptyList(), 1).hasUnsupported)
        assertFalse(LedMessage.of("Čćžšđ Ж é", MatrixFont.ROWS_12, emptyList(), 1).hasUnsupported)
    }

    @Test fun emptyAndSpacesAreBlank() {
        assertTrue(LedMessage.of("", MatrixFont.ROWS_8, emptyList(), 1).isBlank)
        assertTrue(LedMessage.of("  ", MatrixFont.ROWS_12, emptyList(), 1).isBlank)
    }

    @Test fun budgetAt120HzMatchesReference() {
        assertTrue(SweepBudget.characters(120f, MatrixFont.ROWS_8, 1) in 5..7)
    }

    @Test fun iconPixelsToggle() {
        val icon = LedIcon.blank(8).with(3, 5, true)
        assertTrue(icon.isLit(3, 5))
        assertEquals(LedIcon.blank(8), icon.with(3, 5, false))
    }
}
