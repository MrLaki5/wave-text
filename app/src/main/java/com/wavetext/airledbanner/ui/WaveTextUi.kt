package com.wavetext.airledbanner.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.wavetext.airledbanner.R
import com.wavetext.airledbanner.core.AppData

typealias Update = ((AppData) -> AppData) -> Unit

private enum class Tab(@param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    MESSAGE(R.string.tab_message, R.drawable.ic_message),
    ICONS(R.string.tab_icons, R.drawable.ic_grid),
    PRESETS(R.string.tab_presets, R.drawable.ic_presets),
    TUNE(R.string.tab_tune, R.drawable.ic_tune),
}

@Composable
fun WaveTextUi(data: AppData, refreshHz: Float, update: Update, onStart: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.MESSAGE) }
    val saved = rememberSaveableStateHolder()
    WaveTextTheme(Color(data.draft.color)) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.entries.forEach {
                        NavigationBarItem(
                            selected = tab == it,
                            onClick = { tab = it },
                            icon = { Icon(painterResource(it.icon), contentDescription = null) },
                            label = { Text(stringResource(it.label)) },
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                saved.SaveableStateProvider(tab) {
                    when (tab) {
                        Tab.MESSAGE -> MessageScreen(data, refreshHz, update, onStart)
                        Tab.ICONS -> IconsScreen(data, update)
                        Tab.PRESETS -> PresetsScreen(data, update, onOpened = { tab = Tab.MESSAGE })
                        Tab.TUNE -> TuneScreen(data.sweep) { change -> update { it.copy(sweep = change(it.sweep)) } }
                    }
                }
            }
        }
    }
}

/** The chosen LED color doubles as the app's accent. */
@Composable
private fun WaveTextTheme(led: Color, content: @Composable () -> Unit) {
    // Deep colors are lightened until they read well as text on the dark background.
    var accent = led
    while (accent.luminance() < 0.25f) accent = lerp(accent, Color.White, 0.15f)
    val background = Color(0xFF0B0B0D)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            onPrimary = Color.Black,
            secondary = accent,
            secondaryContainer = lerp(background, accent, 0.28f),
            onSecondaryContainer = Color.White,
            background = background,
            onBackground = Color(0xFFEDEDF0),
            surface = background,
            onSurface = Color(0xFFEDEDF0),
            onSurfaceVariant = Color(0xFFB4B4BC),
            surfaceContainer = Color(0xFF141417),
            surfaceContainerHigh = Color(0xFF1C1C20),
            surfaceContainerHighest = Color(0xFF26262B),
            surfaceVariant = Color(0xFF26262B),
            outline = Color(0xFF6E6E78),
            outlineVariant = Color(0xFF34343A),
        ),
        content = content,
    )
}
