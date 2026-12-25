package com.wavetext.airledbanner.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.AppData
import com.wavetext.airledbanner.core.LedIcon
import com.wavetext.airledbanner.data.AppJson
import kotlinx.serialization.Serializable

/** @property original name of the icon being edited, or null for a new one. */
@Serializable
private data class Editing(val original: String?, val icon: LedIcon)

private val EditingSaver = Saver<Editing?, String>(
    save = { AppJson.encodeToString(it) },
    restore = { AppJson.decodeFromString<Editing?>(it) },
)

@Composable
fun IconsScreen(data: AppData, update: Update) {
    var editing by rememberSaveable(stateSaver = EditingSaver) { mutableStateOf(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    editing?.let { current ->
        BackHandler { editing = null }
        IconEditor(
            icon = current.icon,
            title = if (current.original == null) stringResource(R.string.new_icon, current.icon.size)
            else stringResource(R.string.edit_icon),
            nameTaken = data.icons.any { it.name == current.icon.name && it.name != current.original },
            onChange = { editing = current.copy(icon = it) },
            onCancel = { editing = null },
            onSave = {
                update { it.withIcon(current.original, current.icon) }
                editing = null
            },
        )
        return
    }

    ScreenColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(8, 12).forEach { size ->
                Button(onClick = { editing = Editing(null, LedIcon.blank(size)) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.new_icon, size), maxLines = 1)
                }
            }
        }
        if (data.icons.isEmpty()) HelpText(stringResource(R.string.icons_empty))
        data.icons.forEach { icon ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.clickable { editing = Editing(icon.name, icon) },
            ) {
                Row(
                    Modifier.fillMaxWidth().height(72.dp).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    IconPreview(icon, MaterialTheme.colorScheme.primary, Modifier.padding(vertical = 12.dp))
                    Text(icon.token, Modifier.weight(1f))
                    IconButton(onClick = { deleting = icon.name }) {
                        Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete_named, icon.name))
                    }
                }
            }
        }
    }

    deleting?.let { name ->
        val token = ":$name:"
        val used = token in data.draft.text || data.presets.any { token in it.draft.text }
        ConfirmDelete(
            title = stringResource(R.string.delete_icon_question, token),
            body = if (used) stringResource(R.string.delete_icon_in_use) else null,
            onDismiss = { deleting = null },
        ) { update { d -> d.copy(icons = d.icons.filter { it.name != name }) } }
    }
}

/** Adds or replaces an icon; a rename carries over to every message that uses it. */
internal fun AppData.withIcon(original: String?, icon: LedIcon): AppData {
    if (original == null) return copy(icons = icons + icon)
    fun String.renamed() = replace(":$original:", icon.token)
    return copy(
        icons = icons.map { if (it.name == original) icon else it },
        draft = draft.copy(text = draft.text.renamed()),
        presets = presets.map { it.copy(draft = it.draft.copy(text = it.draft.text.renamed())) },
    )
}

@Composable
private fun IconEditor(
    icon: LedIcon,
    title: String,
    nameTaken: Boolean,
    onChange: (LedIcon) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    ScreenColumn {
        Text(title, style = MaterialTheme.typography.titleLarge)
        PixelGrid(icon, onChange)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { onChange(icon.copy(columns = icon.columns.map { 0 })) }, Modifier.weight(1f)) {
                Text(stringResource(R.string.clear))
            }
            val full = (1 shl icon.size) - 1
            OutlinedButton(onClick = { onChange(icon.copy(columns = icon.columns.map { it xor full })) }, Modifier.weight(1f)) {
                Text(stringResource(R.string.invert))
            }
        }
        OutlinedTextField(
            value = icon.name,
            onValueChange = { typed ->
                val name = typed.lowercase().replace(' ', '_').filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }
                onChange(icon.copy(name = name.take(16)))
            },
            label = { Text(stringResource(R.string.icon_name)) },
            supportingText = {
                Text(stringResource(if (nameTaken) R.string.icon_name_taken else R.string.icon_name_help))
            },
            isError = nameTaken,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, Modifier.weight(1f)) { Text(stringResource(R.string.cancel)) }
            Button(
                onClick = onSave,
                enabled = LedIcon.NAME.matches(icon.name) && !nameTaken && icon.columns.any { it != 0 },
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.save)) }
        }
    }
}

/** Tap flips a pixel; dragging paints on with whatever the first pixel became. */
@Composable
private fun PixelGrid(icon: LedIcon, onChange: (LedIcon) -> Unit) {
    val current by rememberUpdatedState(icon)
    val change by rememberUpdatedState(onChange)
    val lit = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.icon_grid, icon.size)
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(Color.Black, MaterialTheme.shapes.medium)
            .testTag("grid")
            .semantics { contentDescription = description }
            .pointerInput(icon.size) {
                fun cell(at: Offset): Pair<Int, Int>? {
                    val x = (at.x / size.width * icon.size).toInt()
                    val y = (at.y / size.height * icon.size).toInt()
                    val inside = at.x >= 0 && at.y >= 0 && x < icon.size && y < icon.size
                    return if (inside) x to y else null
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val (x, y) = cell(down.position) ?: return@awaitEachGesture
                    // Tracked locally because several moves can arrive before recomposition.
                    var painted = current
                    val paint = !painted.isLit(x, y)
                    painted = painted.with(x, y, paint)
                    change(painted)
                    while (true) {
                        val pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!pointer.pressed) break
                        pointer.consume()
                        val (px, py) = cell(pointer.position) ?: continue
                        if (painted.isLit(px, py) != paint) {
                            painted = painted.with(px, py, paint)
                            change(painted)
                        }
                    }
                }
            },
    ) {
        val pitch = size.width / icon.size
        val inset = pitch * 0.06f
        for (x in 0 until icon.size) for (y in 0 until icon.size) {
            drawRoundRect(
                color = if (icon.isLit(x, y)) lit else Color(0xFF1D1D21),
                topLeft = Offset(x * pitch + inset, y * pitch + inset),
                size = Size(pitch - 2 * inset, pitch - 2 * inset),
                cornerRadius = CornerRadius(pitch * 0.15f),
            )
        }
    }
}
