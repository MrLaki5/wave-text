package com.wavetext.airledbanner.projection

import android.view.Display

/** The fastest mode at the current resolution; changing resolution would blank the display. */
fun Display.fastestMode(): Display.Mode {
    val current = mode
    return supportedModes
        .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
        .maxByOrNull { it.refreshRate } ?: current
}
