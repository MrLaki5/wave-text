package com.wavetext.airledbanner

import androidx.datastore.core.CorruptionException
import com.wavetext.airledbanner.core.AppData
import com.wavetext.airledbanner.core.Draft
import com.wavetext.airledbanner.core.LedIcon
import com.wavetext.airledbanner.core.Preset
import com.wavetext.airledbanner.core.ReturnMode
import com.wavetext.airledbanner.core.SweepSettings
import com.wavetext.airledbanner.data.AppDataSerializer
import com.wavetext.airledbanner.projection.HighPass
import com.wavetext.airledbanner.ui.withIcon
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AppDataTest {
    private val sample = AppData(
        draft = Draft(text = "Hi :heart:"),
        presets = listOf(Preset(1, "p", Draft("a:heart:b"), SweepSettings(returnMode = ReturnMode.BIDIRECTIONAL))),
    )

    @Test fun survivesStorage() = runBlocking {
        val out = ByteArrayOutputStream()
        AppDataSerializer.writeTo(sample, out)
        assertEquals(sample, AppDataSerializer.readFrom(out.toByteArray().inputStream()))
    }

    @Test fun reportsCorruptionSoItCanBeReplaced() {
        assertThrows(CorruptionException::class.java) {
            runBlocking { AppDataSerializer.readFrom("{nope".byteInputStream()) }
        }
    }

    @Test fun toleratesFieldsFromOtherVersions() = runBlocking {
        val json = """{"draft":{"text":"X","font":"ROWS_99","later":1}}"""
        assertEquals(AppData(draft = Draft(text = "X")), AppDataSerializer.readFrom(json.byteInputStream()))
    }

    @Test fun renamingAnIconUpdatesMessages() {
        val heart = sample.icons.first { it.name == "heart" }
        val renamed = sample.withIcon("heart", heart.copy(name = "love"))
        assertEquals("Hi :love:", renamed.draft.text)
        assertEquals("a:love:b", renamed.presets.single().draft.text)
        assertEquals(sample.icons.size, renamed.icons.size)
        assertEquals(sample.icons.size + 1, sample.withIcon(null, LedIcon.blank(8).copy(name = "n")).icons.size)
    }

    @Test fun highPassRemovesGravityAndKeepsWaves() {
        val filter = HighPass()
        var peak = 0f
        for (i in 1..2000) { // 5 s at 400 Hz, waving at 1.67 Hz on top of tilted gravity
            val t = i / 400.0
            val out = filter.filter((t * 1e9).toLong(), (4.9 + 10 * sin(2 * PI * 1.67 * t)).toFloat())
            if (t > 3) peak = maxOf(peak, abs(out))
        }
        assertTrue("$peak", peak in 9f..11f)
    }
}
