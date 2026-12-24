package com.wavetext.airledbanner.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.AppData
import com.wavetext.airledbanner.core.LedMessage

@Composable
fun PresetsScreen(data: AppData, update: Update, onOpened: () -> Unit) {
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    ScreenColumn {
        if (data.presets.isEmpty()) HelpText(stringResource(R.string.presets_empty))
        data.presets.forEach { preset ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.clickable {
                    update { it.copy(draft = preset.draft, sweep = preset.sweep) }
                    onOpened()
                },
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            preset.name, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = { deleting = preset.id }) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete_named, preset.name))
                        }
                    }
                    val message = remember(preset, data.icons) {
                        LedMessage.of(preset.draft.text, preset.draft.font, data.icons, preset.sweep.letterSpacing)
                    }
                    MessagePreview(
                        message, Color(preset.draft.color), height = 48.dp,
                        description = stringResource(R.string.message_preview, preset.draft.text),
                    )
                }
            }
        }
    }
    data.presets.firstOrNull { it.id == deleting }?.let { preset ->
        ConfirmDelete(
            title = stringResource(R.string.delete_preset_question, preset.name),
            body = null,
            onDismiss = { deleting = null },
        ) { update { d -> d.copy(presets = d.presets.filter { it.id != preset.id }) } }
    }
}
