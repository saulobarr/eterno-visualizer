package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.min

/**
 * 1.46.0 "Travar na grade" (optional, off by default): kicks a hair off the beat grid
 * snap onto it, so a loose or swung performance pulses like a machine.
 *
 * Positions are the beats and their [SUBDIVISIONS] (16ths), each beat with its own gap.
 * The tracked grid may sit a few ms off the real kicks, and by a different amount in
 * different parts of the track, so around each kick it is slid by the median offset of
 * the firm kicks ([FIRM]) within [LOCAL_BEATS] beats (at least [MIN_LOCAL] of them, else
 * no slide): a lock does not make a section early or late. A kick within min([MAX_SNAP_US],
 * 3/8 of the local 16th) of a position moves there; fills and hits farther away stay where
 * they were played. A position outside 0..[durationUs] is never used. Two kicks landing on
 * the same position become one, with the larger strength. Kicks outside the grid's span
 * are untouched. Applied the same way in the preview and the export (prévia = MP4).
 * Pure; unit tested.
 */
internal object BeatGridLock {
    const val SUBDIVISIONS = 4
    const val MAX_SNAP_US = 30_000L
    /** Offsets this far from the unslid grid still count for the slide. */
    const val MAX_SLIDE_US = 45_000L
    const val FIRM = .5f
    const val LOCAL_BEATS = 8
    const val MIN_LOCAL = 4

    fun apply(timesUs: LongArray, strengths: FloatArray, beatGridUs: LongArray,
              durationUs: Long = Long.MAX_VALUE): Pair<LongArray, FloatArray> {
        if (beatGridUs.size < 8 || timesUs.isEmpty()) return timesUs to strengths
        val beats = beatGridUs.size
        val positions = LongArray((beats - 1) * SUBDIVISIONS + 1) { j ->
            val b = j / SUBDIVISIONS
            val f = j % SUBDIVISIONS
            if (f == 0) beatGridUs[b] else beatGridUs[b] + (beatGridUs[b + 1] - beatGridUs[b]) * f / SUBDIVISIONS
        }
        fun gapAt(j: Int): Long {
            val b = min(j / SUBDIVISIONS, beats - 2)
            return beatGridUs[b + 1] - beatGridUs[b]
        }
        fun toleranceAt(j: Int): Long = min(MAX_SNAP_US, gapAt(j) * 3 / (8 * SUBDIVISIONS))
        fun nearestIndex(t: Long): Int {
            var lo = 0
            var hi = positions.size - 1
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (positions[mid] < t) lo = mid + 1 else hi = mid }
            return if (lo > 0 && abs(positions[lo - 1] - t) < abs(positions[lo] - t)) lo - 1 else lo
        }
        val first = beatGridUs.first() - MAX_SNAP_US
        val last = beatGridUs.last() + MAX_SNAP_US
        // Firm kicks' offsets from the unslid grid, in time order.
        val firmT = ArrayList<Long>()
        val firmD = ArrayList<Long>()
        for (i in timesUs.indices) if (strengths.getOrElse(i) { 0f } >= FIRM && timesUs[i] in first..last) {
            val j = nearestIndex(timesUs[i])
            val d = timesUs[i] - positions[j]
            if (abs(d) <= min(MAX_SLIDE_US, gapAt(j) / (2 * SUBDIVISIONS))) { firmT += timesUs[i]; firmD += d }
        }
        val window = LongArray(beats - 1) { beatGridUs[it + 1] - beatGridUs[it] }.also { it.sort() }[(beats - 1) / 2] * LOCAL_BEATS
        fun slideAt(t: Long): Long {
            var lo = 0
            var hi = firmT.size
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (firmT[mid] < t - window) lo = mid + 1 else hi = mid }
            val local = ArrayList<Long>()
            var k = lo
            while (k < firmT.size && firmT[k] <= t + window) { local += firmD[k]; k++ }
            if (local.size < MIN_LOCAL) return 0L
            local.sort()
            return local[local.size / 2]
        }
        val moved = LongArray(timesUs.size) { i ->
            val t = timesUs[i]
            if (t !in first..last) t else {
                val slide = slideAt(t)
                val j = nearestIndex(t - slide)
                val p = positions[j] + slide
                if (abs(p - t) <= toleranceAt(j) && p >= 0L && p <= durationUs) p else t
            }
        }
        val order = moved.indices.sortedBy { moved[it] }
        val outT = ArrayList<Long>(timesUs.size)
        val outS = ArrayList<Float>(timesUs.size)
        for (i in order) {
            val s = strengths.getOrElse(i) { 0f }
            if (outT.isNotEmpty() && outT.last() == moved[i]) { outS[outS.lastIndex] = maxOf(outS.last(), s); continue }
            outT += moved[i]
            outS += s
        }
        return LongArray(outT.size) { outT[it] } to FloatArray(outS.size) { outS[it] }
    }
}
