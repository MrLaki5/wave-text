package com.wavetext.airledbanner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.AppData
import com.wavetext.airledbanner.core.DisplayMode
import com.wavetext.airledbanner.core.Draft
import com.wavetext.airledbanner.core.ExitGesture
import com.wavetext.airledbanner.core.LedColors
import com.wavetext.airledbanner.core.LedIcon
import com.wavetext.airledbanner.core.LedMessage
import com.wavetext.airledbanner.core.MatrixFont
import com.wavetext.airledbanner.core.Preset
import com.wavetext.airledbanner.core.SweepBudget
import kotlin.math.roundToInt

@Composable
fun MessageScreen(data: AppData, refreshHz: Float, update: Update, onStart: () -> Unit) {
    val draft = data.draft
    val airWave = draft.mode == DisplayMode.AIR_WAVE
    val message = remember(draft.text, draft.font, data.icons, data.sweep.letterSpacing) {
        LedMessage.of(draft.text, draft.font, data.icons, data.sweep.letterSpacing)
    }
    var naming by rememberSaveable { mutableStateOf(false) }
    fun edit(change: (Draft) -> Draft) = update { it.copy(draft = change(it.draft)) }

    ScreenColumn {
        MessagePreview(
            message, Color(draft.color), height = 112.dp,
            description = stringResource(R.string.message_preview, draft.text),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MessageField(draft.text, data.icons) { text -> edit { it.copy(text = text) } }
            if (airWave) {
                val fits = message.columns.size <= SweepBudget.columns(refreshHz)
                HelpText(
                    stringResource(
                        if (fits) R.string.fit_ok else R.string.fit_too_long,
                        SweepBudget.characters(refreshHz, draft.font, data.sweep.letterSpacing),
                        refreshHz.roundToInt(),
                    ),
                    color = MaterialTheme.colorScheme.run { if (fits) onSurfaceVariant else error },
                )
            }
            if (message.hasUnsupported) {
                HelpText(stringResource(R.string.unsupported_characters), MaterialTheme.colorScheme.error)
            }
        }
        Labeled(stringResource(R.string.color)) {
            ColorPicker(draft.color) { color -> edit { it.copy(color = color) } }
        }
        Labeled(stringResource(R.string.mode)) {
            Choice(
                listOf(
                    DisplayMode.AIR_WAVE to stringResource(R.string.mode_air_wave),
                    DisplayMode.BANNER to stringResource(R.string.mode_banner),
                ),
                draft.mode,
            ) { mode -> edit { it.copy(mode = mode) } }
        }
        Labeled(stringResource(R.string.font_height)) {
            Choice(
                MatrixFont.entries.map { it to stringResource(R.string.rows_count, it.rows) },
                draft.font,
            ) { font -> edit { it.copy(font = font) } }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onStart, enabled = !message.isBlank, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(if (airWave) R.string.start_air_wave else R.string.start_banner))
            }
            OutlinedButton(
                onClick = { naming = true },
                enabled = !message.isBlank,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.save_preset)) }
            val exit = stringResource(
                if (data.sweep.exitGesture == ExitGesture.DOUBLE_TAP) R.string.hint_exit_double_tap
                else R.string.hint_exit_long_press,
            )
            HelpText(if (airWave) stringResource(R.string.hint_air_wave) + " " + exit else exit)
            if (airWave) HelpText(stringResource(R.string.flash_warning))
        }
    }

    if (naming) {
        NamePresetDialog(draft.text, onDismiss = { naming = false }) { name ->
            update {
                val id = (it.presets.maxOfOrNull(Preset::id) ?: 0) + 1
                it.copy(presets = listOf(Preset(id, name, it.draft, it.sweep)) + it.presets)
            }
        }
    }
}

@Composable
private fun MessageField(text: String, icons: List<LedIcon>, onChange: (String) -> Unit) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    // The text can also change from outside, for example when a preset is opened.
    if (field.text != text) field = TextFieldValue(text, TextRange(text.length))

    fun set(next: TextFieldValue) {
        if (next.text.length > LedMessage.MAX_TEXT_LENGTH && next.text.length > field.text.length) return
        val changed = next.text != field.text
        field = next
        if (changed) onChange(next.text)
    }
    OutlinedTextField(
        value = field,
        onValueChange = ::set,
        label = { Text(stringResource(R.string.message_label)) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (icons.isNotEmpty()) {
        val insert = stringResource(R.string.insert_icon)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            icons.forEach { icon ->
                OutlinedButton(
                    onClick = {
                        val at = field.selection
                        set(
                            TextFieldValue(
                                field.text.replaceRange(at.min, at.max, icon.token),
                                TextRange(at.min + icon.token.length),
                            ),
                        )
                    },
                    modifier = Modifier.height(48.dp).semantics { contentDescription = "$insert ${icon.name}" },
                ) { IconPreview(icon, MaterialTheme.colorScheme.primary, Modifier.padding(vertical = 2.dp)) }
            }
        }
    }
}

@Composable
private fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(false) }
    val classics = listOf(
        LedColors.RED to R.string.color_red,
        LedColors.AMBER to R.string.color_amber,
        LedColors.GREEN to R.string.color_green,
        LedColors.CYAN to R.string.color_cyan,
        LedColors.BLUE to R.string.color_blue,
        LedColors.WHITE to R.string.color_white,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        classics.forEach { (color, name) ->
            Swatch(Brush.linearGradient(listOf(Color(color), Color(color))), stringResource(name), color == selected) {
                onSelect(color)
            }
        }
        val rainbow = remember { Brush.sweepGradient((0..6).map { Color.hsv(it * 60f % 360f, 1f, 1f) }) }
        Swatch(rainbow, stringResource(R.string.color_custom), classics.none { it.first == selected }) { custom = true }
    }
    if (custom) CustomColorDialog(selected, onDismiss = { custom = false }, onSelect)
}

@Composable
private fun Swatch(fill: Brush, name: String, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.onSurface else Color.Transparent
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .border(2.dp, ring, CircleShape)
            .padding(6.dp)
            .background(fill, CircleShape),
    )
}

@Composable
private fun CustomColorDialog(initial: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    val hsv = remember { FloatArray(3).also { android.graphics.Color.colorToHSV(initial, it) } }
    var hue by rememberSaveable { mutableFloatStateOf(hsv[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(hsv[1]) }
    // Always full value: a dimmer color would only make the light trail fainter.
    val color = Color.hsv(hue.coerceIn(0f, 360f), saturation, 1f)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.color_custom)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.fillMaxWidth().height(48.dp).background(color, MaterialTheme.shapes.medium))
                val hueLabel = stringResource(R.string.hue)
                val saturationLabel = stringResource(R.string.saturation)
                Labeled(hueLabel) {
                    Slider(hue, { hue = it }, Modifier.semantics { contentDescription = hueLabel }, valueRange = 0f..360f)
                }
                Labeled(saturationLabel) {
                    Slider(saturation, { saturation = it }, Modifier.semantics { contentDescription = saturationLabel })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSelect(color.toArgb()); onDismiss() }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun NamePresetDialog(suggestion: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(suggestion.take(40)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_preset)) },
        text = {
            OutlinedTextField(
                name, { name = it.take(40) },
                label = { Text(stringResource(R.string.preset_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()); onDismiss() }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
