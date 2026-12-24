package com.wavetext.airledbanner

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.IdlingPolicies
import com.wavetext.airledbanner.core.AppData
import com.wavetext.airledbanner.core.DisplayMode
import com.wavetext.airledbanner.core.LedColors
import com.wavetext.airledbanner.core.LedIcon
import com.wavetext.airledbanner.core.MatrixFont
import com.wavetext.airledbanner.core.ReturnMode
import com.wavetext.airledbanner.core.SweepSettings
import com.wavetext.airledbanner.ui.WaveTextUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class UiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var data by mutableStateOf(AppData())
    private var started = 0

    @Before fun show() {
        IdlingPolicies.setMasterPolicyTimeout(10, TimeUnit.SECONDS)
        rule.setContent { WaveTextUi(data, 120f, { change -> data = change(data) }, { started++ }) }
    }

    /** Saves images when the SCREENSHOTS environment variable names a directory. */
    private fun shot(name: String) {
        val dir = System.getenv("SCREENSHOTS") ?: return
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(dir).mkdirs()
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun composesAndStarts() {
        shot("message")
        rule.onNodeWithText("HELLO").performTextReplacement("YO ")
        rule.onNodeWithContentDescription("Insert icon heart").performClick()
        assertEquals("YO :heart:", data.draft.text)
        rule.onNodeWithContentDescription("Electric blue").performClick()
        assertEquals(LedColors.BLUE, data.draft.color)
        rule.onNodeWithText("12 rows").performScrollTo().performClick()
        assertEquals(MatrixFont.ROWS_12, data.draft.font)
        shot("message_blue")
        rule.onNodeWithText("LED Banner").performClick()
        assertEquals(DisplayMode.BANNER, data.draft.mode)
        rule.onNodeWithText("Start LED Banner").performScrollTo().performClick()
        assertEquals(1, started)
    }

    @Test fun warnsWhenTooLongAndBlocksBlank() {
        rule.onNodeWithText("HELLO").performTextReplacement("A MUCH LONGER MESSAGE")
        rule.onNodeWithText("Too long for one swing", substring = true).assertIsDisplayed()
        shot("too_long")
        rule.onNodeWithText("A MUCH LONGER MESSAGE").performTextReplacement(" ")
        rule.onNodeWithText("Start Air Wave").performScrollTo().assertIsNotEnabled()
    }

    @Test fun drawsAndSavesAnIcon() {
        rule.onNodeWithText("Icons").performClick()
        shot("icons")
        rule.onNodeWithText("New 12×12 icon").performClick()
        rule.onNodeWithTag("grid").performTouchInput {
            fun cell(x: Int, y: Int) = Offset((x + 0.5f) * width / 12, (y + 0.5f) * height / 12)
            down(cell(0, 0))
            for (i in 1..11) moveTo(cell(i, i))
            up()
        }
        rule.onNodeWithText("Name").performTextReplacement("My Line!")
        shot("icon_editor")
        rule.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals(LedIcon("my_line", 12, List(12) { 1 shl it }), data.icons.last())
        rule.onNodeWithContentDescription("Delete my_line").performScrollTo().performClick()
        rule.onNodeWithText("Delete").performClick()
        assertTrue(data.icons.none { it.name == "my_line" })
    }

    // On wider windows a stock Material dialog holding a text field never goes idle under Robolectric.
    @Config(qualifiers = "w320dp-h470dp-mdpi")
    @Test fun savesOpensAndDeletesPresets() {
        data = data.copy(sweep = SweepSettings(returnMode = ReturnMode.BIDIRECTIONAL))
        rule.onNodeWithText("Save as preset").performScrollTo().performClick()
        rule.onNodeWithText("Save").performClick()
        data = data.copy(draft = data.draft.copy(text = "OTHER"), sweep = SweepSettings())
        rule.onNodeWithText("Presets").performClick()
        shot("presets")
        rule.onNodeWithText("HELLO").performClick()
        assertEquals("HELLO", data.draft.text)
        assertEquals(ReturnMode.BIDIRECTIONAL, data.sweep.returnMode)
        rule.onNodeWithText("Presets").performClick()
        rule.onNodeWithContentDescription("Delete HELLO").performClick()
        rule.onNodeWithText("Delete").performClick()
        assertTrue(data.presets.isEmpty())
    }

    @Test fun tunes() {
        rule.onNodeWithText("Tune").performClick()
        shot("tune")
        rule.onNodeWithText("1 px").performScrollTo().performClick()
        assertEquals(1, data.sweep.columnWidthPx)
        rule.onNodeWithText("Long-press").performScrollTo().performClick()
        shot("tune_bottom")
        rule.onNodeWithText("Reset to defaults").performScrollTo().performClick()
        assertEquals(SweepSettings(), data.sweep)
    }
}
