package com.wavetext.airledbanner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.ColumnPosition
import com.wavetext.airledbanner.core.ExitGesture
import com.wavetext.airledbanner.core.OrientationLock
import com.wavetext.airledbanner.core.ReturnMode
import com.wavetext.airledbanner.core.SweepSettings

@Composable
fun TuneScreen(sweep: SweepSettings, edit: ((SweepSettings) -> SweepSettings) -> Unit) {
    ScreenColumn {
        Heading(stringResource(R.string.tune_wave))
        LabeledSlider(
            stringResource(R.string.sensitivity, sweep.threshold), stringResource(R.string.sensitivity_help),
            sweep.threshold, 2f..20f,
        ) { v -> edit { it.copy(threshold = v) } }
        LabeledSlider(
            stringResource(R.string.swing, sweep.swingMeters * 100), stringResource(R.string.swing_help),
            sweep.swingMeters, 0.2f..1f,
        ) { v -> edit { it.copy(swingMeters = v) } }
        Labeled(stringResource(R.string.return_swing)) {
            Choice(
                listOf(
                    ReturnMode.BLANK to stringResource(R.string.return_blank),
                    ReturnMode.BIDIRECTIONAL to stringResource(R.string.return_both),
                ),
                sweep.returnMode,
            ) { v -> edit { it.copy(returnMode = v) } }
        }

        Heading(stringResource(R.string.tune_light))
        Labeled(stringResource(R.string.column_width), stringResource(R.string.column_width_help)) {
            Choice((1..3).map { it to stringResource(R.string.pixels_count, it) }, sweep.columnWidthPx) { v ->
                edit { it.copy(columnWidthPx = v) }
            }
        }
        Labeled(stringResource(R.string.letter_spacing)) {
            Choice((1..4).map { it to it.toString() }, sweep.letterSpacing) { v -> edit { it.copy(letterSpacing = v) } }
        }
        Labeled(stringResource(R.string.column_position)) {
            Choice(
                listOf(
                    ColumnPosition.LEFT to stringResource(R.string.position_left),
                    ColumnPosition.CENTER to stringResource(R.string.position_center),
                    ColumnPosition.RIGHT to stringResource(R.string.position_right),
                ),
                sweep.columnPosition,
            ) { v -> edit { it.copy(columnPosition = v) } }
        }

        Heading(stringResource(R.string.tune_projection))
        Labeled(stringResource(R.string.orientation)) {
            Choice(
                listOf(
                    OrientationLock.CURRENT to stringResource(R.string.orientation_current),
                    OrientationLock.PORTRAIT to stringResource(R.string.orientation_portrait),
                    OrientationLock.LANDSCAPE to stringResource(R.string.orientation_landscape),
                    OrientationLock.UNLOCKED to stringResource(R.string.orientation_unlocked),
                ),
                sweep.orientation,
            ) { v -> edit { it.copy(orientation = v) } }
        }
        Labeled(stringResource(R.string.exit_gesture)) {
            Choice(
                listOf(
                    ExitGesture.DOUBLE_TAP to stringResource(R.string.exit_double_tap),
                    ExitGesture.LONG_PRESS to stringResource(R.string.exit_long_press),
                ),
                sweep.exitGesture,
            ) { v -> edit { it.copy(exitGesture = v) } }
        }
        LabeledSlider(stringResource(R.string.banner_speed), null, sweep.bannerSpeed, 5f..50f) { v ->
            edit { it.copy(bannerSpeed = v) }
        }
        OutlinedButton(onClick = { edit { SweepSettings() } }) { Text(stringResource(R.string.reset_settings)) }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

@Composable
private fun LabeledSlider(
    label: String,
    help: String?,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) = Labeled(label, help) {
    Slider(value, onChange, Modifier.semantics { contentDescription = label }, valueRange = range)
}
