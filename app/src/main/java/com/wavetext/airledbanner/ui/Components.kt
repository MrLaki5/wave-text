package com.wavetext.airledbanner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.LedIcon
import com.wavetext.airledbanner.core.LedMessage

private val UnlitDot = Color(0xFF1D1D21)

/** A scrolling column for a whole screen, kept to a readable width on tablets. */
@Composable
fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            content = content,
        )
    }
}

@Composable
fun Labeled(label: String, help: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        content()
        if (help != null) HelpText(help)
    }
}

@Composable
fun HelpText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                icon = {},
            ) { Text(label, maxLines = 1) }
        }
    }
}

private fun DrawScope.dots(columns: Int, rows: Int, pitch: Float, color: Color, isLit: (Int, Int) -> Boolean) {
    for (x in 0 until columns) for (y in 0 until rows) {
        drawCircle(
            color = if (isLit(x, y)) color else UnlitDot,
            radius = pitch * 0.4f,
            center = Offset((x + 0.5f) * pitch, (y + 0.5f) * pitch),
        )
    }
}

/** The message as a dot matrix, filling the width and scrolling when longer. */
@Composable
fun MessagePreview(message: LedMessage, color: Color, height: Dp, description: String) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .semantics { contentDescription = description },
    ) {
        val pitch = height / message.rows
        // Whole matrix columns only, with the text centred when it is short.
        val visible = (maxWidth / pitch).toInt()
        val columns = maxOf(visible, message.columns.size + 2)
        val start = (columns - message.columns.size) / 2
        Canvas(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(vertical = pitch)
                .height(height)
                .width(max(maxWidth, pitch * columns)),
        ) {
            dots(columns, message.rows, size.height / message.rows, color) { x, y ->
                message.columns.getOrElse(x - start) { 0 } shr y and 1 == 1
            }
        }
    }
}

@Composable
fun IconPreview(icon: LedIcon, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxHeight().aspectRatio(1f)) {
        dots(icon.size, icon.size, size.width / icon.size, color, icon::isLit)
    }
}

@Composable
fun ConfirmDelete(title: String, body: String?, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = body?.let { { Text(it) } },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
