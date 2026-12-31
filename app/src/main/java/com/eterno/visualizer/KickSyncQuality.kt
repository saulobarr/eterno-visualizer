package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.min

/**
 * How much to trust the detected kicks of a track, in one line for the editor:
 * the share of firm kicks that sit on the beat/half-beat grid. A high share means
 * the detector and the rhythm agree; a low one warns the creator before posting
 * instead of leaving them to guess a delay. Pure function of the timeline.
 */
internal object KickSyncQuality {
    const val FIRM = .5f
    const val TOLERANCE_US = 35_000L

    data class Report(val bpm: Float, val firmKicks: Int, val onGridShare: Float) {
        val label: String get() = when {
            firmKicks < 8 -> "poucos kicks firmes para julgar"
            onGridShare >= .75f -> "grade forte"
            onGridShare >= .55f -> "grade média"
            else -> "grade fraca — confira os kicks"
        }
    }

    fun of(timeline: BeatSyncTimeline): Report {
        val grid = timeline.rhythm.beatGridUs
        var firm = 0
        var onGrid = 0
        if (grid.size >= 2) {
            val positions = LongArray(grid.size * 2 - 1) { j ->
                if (j % 2 == 0) grid[j / 2] else (grid[j / 2] + grid[j / 2 + 1]) / 2
            }
            for (k in timeline.kickTimesUs.indices) {
                if (timeline.kickStrengths.getOrElse(k) { 0f } < FIRM) continue
                val t = timeline.kickTimesUs[k]
                if (t < grid.first() - TOLERANCE_US || t > grid.last() + TOLERANCE_US) continue
                firm++
                var lo = 0
                var hi = positions.size - 1
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (positions[mid] < t) lo = mid + 1 else hi = mid
                }
                var best = abs(positions[lo] - t)
                if (lo > 0) best = min(best, abs(positions[lo - 1] - t))
                if (best <= TOLERANCE_US) onGrid++
            }
        }
        return Report(timeline.rhythm.bpm, firm,
            if (firm == 0) 0f else onGrid.toFloat() / firm)
    }
}
