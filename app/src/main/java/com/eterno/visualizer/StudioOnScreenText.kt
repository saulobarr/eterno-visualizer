package com.eterno.visualizer

import kotlin.math.max
import kotlin.math.min

enum class TimerStyle(val label: String) {
    ELAPSED("1:23"), REMAINING("−2:10"), PROGRESS("1:23 / 3:40")
}

enum class SongCardMode(val label: String) {
    INTRO("Só na entrada"), INTRO_OUTRO("Entrada e final"), ALWAYS("Sempre")
}

/** Pure timing/labels for the on-screen texts, shared by preview and export. */
internal object StudioOnScreenText {
    const val ENTER_MS = 650L
    const val HOLD_MS = 3_600L
    const val EXIT_MS = 700L
    const val OUTRO_MS = ENTER_MS + HOLD_MS + EXIT_MS

    fun clock(ms: Long): String {
        val sec = ms.coerceAtLeast(0L) / 1000L
        return "${sec / 60L}:${(sec % 60L).toString().padStart(2, '0')}"
    }

    fun timerLabel(style: TimerStyle, mediaMs: Long, durationMs: Long): String = when {
        style == TimerStyle.REMAINING && durationMs > 0L ->
            "−" + clock(((durationMs - mediaMs).coerceAtLeast(0L) + 999L) / 1000L * 1000L)
        style == TimerStyle.PROGRESS && durationMs > 0L ->
            clock(mediaMs) + " / " + clock(durationMs)
        else -> clock(mediaMs)
    }

    /**
     * Visibility 0..1 of the song card and its slide progress (0 = settled).
     * Enter: ease-out slide + fade; exit: fade with a slight drift.
     */
    fun cardState(mode: SongCardMode, mediaMs: Long, durationMs: Long): Pair<Float, Float> {
        if (mode == SongCardMode.ALWAYS) return enter(mediaMs)
        val intro = window(mediaMs)
        if (mode == SongCardMode.INTRO || durationMs <= OUTRO_MS * 2) return intro
        val outro = window(mediaMs - (durationMs - OUTRO_MS))
        return if (outro.first > intro.first) outro else intro
    }

    private fun enter(t: Long): Pair<Float, Float> {
        if (t < 0L) return 0f to 1f
        val k = min(1f, t / ENTER_MS.toFloat())
        val e = 1f - (1f - k) * (1f - k) * (1f - k)
        return e to (1f - e)
    }

    private fun window(t: Long): Pair<Float, Float> {
        if (t < 0L || t > OUTRO_MS) return 0f to 0f
        if (t < ENTER_MS) return enter(t)
        val exitStart = ENTER_MS + HOLD_MS
        if (t < exitStart) return 1f to 0f
        val k = (t - exitStart) / EXIT_MS.toFloat()
        return max(0f, 1f - k * k) to -k * .35f
    }
}
