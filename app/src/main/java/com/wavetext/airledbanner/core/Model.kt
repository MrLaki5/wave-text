package com.wavetext.airledbanner.core

import kotlinx.serialization.Serializable

enum class MatrixFont(val rows: Int, val resource: String) {
    ROWS_8(8, "/fonts/led8.txt"),
    ROWS_12(12, "/fonts/led12.txt"),
}

enum class DisplayMode { AIR_WAVE, BANNER }

enum class ReturnMode { BLANK, BIDIRECTIONAL }

enum class OrientationLock { CURRENT, PORTRAIT, LANDSCAPE, UNLOCKED }

enum class ColumnPosition { LEFT, CENTER, RIGHT }

enum class ExitGesture { DOUBLE_TAP, LONG_PRESS }

/** A square pixel icon. Each entry of [columns] is one column, bit 0 being the top pixel. */
@Serializable
data class LedIcon(val name: String, val size: Int, val columns: List<Int>) {
    val token: String get() = ":$name:"

    fun isLit(x: Int, y: Int): Boolean = columns[x] shr y and 1 == 1

    fun with(x: Int, y: Int, lit: Boolean): LedIcon {
        val bit = 1 shl y
        return copy(columns = columns.mapIndexed { i, c -> if (i != x) c else if (lit) c or bit else c and bit.inv() })
    }

    companion object {
        val NAME = Regex("[a-z0-9_]{1,16}")

        fun blank(size: Int) = LedIcon("", size, List(size) { 0 })

        /** Builds an icon from rows of text in which `#` is a lit pixel. */
        fun of(name: String, vararg rows: String) = LedIcon(
            name,
            rows.size,
            List(rows.size) { x -> rows.foldIndexed(0) { y, acc, row -> if (row[x] == '#') acc or (1 shl y) else acc } },
        )

        val STARTERS = listOf(
            of("heart", ".##..##.", "########", "########", "########", ".######.", "..####..", "...##...", "........"),
            of("smile", "..####..", ".#....#.", "#.#..#.#", "#......#", "#.#..#.#", "#..##..#", ".#....#.", "..####.."),
            of("star", "...##...", "...##...", "########", ".######.", "..####..", ".######.", ".##..##.", "#......#"),
            of("arrow", "....#...", "....##..", "#######.", "########", "#######.", "....##..", "....#...", "........"),
        )
    }
}

@Serializable
data class Draft(
    val text: String = "HELLO",
    val color: Int = LedColors.RED,
    val font: MatrixFont = MatrixFont.ROWS_8,
    val mode: DisplayMode = DisplayMode.AIR_WAVE,
)

@Serializable
data class SweepSettings(
    /** Acceleration in m/s² that starts a sweep. */
    val threshold: Float = 6f,
    /** Expected swing length; only seeds the detector, which then learns the real swing. */
    val swingMeters: Float = 0.45f,
    val columnWidthPx: Int = 3,
    /** Blank matrix columns between characters. */
    val letterSpacing: Int = 1,
    val columnPosition: ColumnPosition = ColumnPosition.CENTER,
    val returnMode: ReturnMode = ReturnMode.BLANK,
    val orientation: OrientationLock = OrientationLock.CURRENT,
    val exitGesture: ExitGesture = ExitGesture.DOUBLE_TAP,
    /** Banner scroll speed in matrix columns per second. */
    val bannerSpeed: Float = 18f,
)

@Serializable
data class Preset(val id: Long, val name: String, val draft: Draft, val sweep: SweepSettings)

@Serializable
data class AppData(
    val draft: Draft = Draft(),
    val sweep: SweepSettings = SweepSettings(),
    val icons: List<LedIcon> = LedIcon.STARTERS,
    val presets: List<Preset> = emptyList(),
)

/** Everything projection needs, passed as JSON so it never waits on storage. */
@Serializable
data class ProjectionConfig(val draft: Draft, val sweep: SweepSettings, val icons: List<LedIcon>)

object LedColors {
    const val RED = 0xFFFF1A1A.toInt()
    const val AMBER = 0xFFFFA000.toInt()
    const val GREEN = 0xFF39FF14.toInt()
    const val CYAN = 0xFF00F0FF.toInt()
    const val BLUE = 0xFF1F6BFF.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
}
