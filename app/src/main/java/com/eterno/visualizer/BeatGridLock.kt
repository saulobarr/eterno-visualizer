package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.min

/**
 * 1.46.0 "Travar na grade" (optional, off by default): kicks a hair off the beat grid
 * snap onto it, so a loose or swung performance pulses like a machine.
 *
 * Positions are the beats and their [SUBDIVISIONS] (16ths). The tracked grid itself may
 * sit a few ms off the real kicks, so it is first slid by the median offset of the firm
 * kicks near it ([FIRM]); a lock never makes the picture systematically early or late.
 * A kick within [MAX_SNAP_US] (and 3/8 of a 16th) of a position moves there;
 * fills and hits farther away stay where they were played. Two kicks landing on the
 * same position become one, with the larger strength. Kicks outside the grid's span
 * are untouched. Applied to the detected kicks before the hand edits, the same way in
 * the preview and the export (prévia = MP4). Pure; unit tested.
 */
internal object BeatGridLock {
    const val SUBDIVISIONS = 4
    const val MAX_SNAP_US = 30_000L
    const val FIRM = .5f

    fun apply(timesUs: LongArray, strengths: FloatArray, beatGridUs: LongArray): Pair<LongArray, FloatArray> {
        if (beatGridUs.size < 8 || timesUs.isEmpty()) return timesUs to strengths
        val positions = LongArray((beatGridUs.size - 1) * SUBDIVISIONS + 1) { j ->
            val b = j / SUBDIVISIONS
            val f = j % SUBDIVISIONS
            if (f == 0) beatGridUs[b] else beatGridUs[b] + (beatGridUs[b + 1] - beatGridUs[b]) * f / SUBDIVISIONS
        }
        val gaps = LongArray(beatGridUs.size - 1) { beatGridUs[it + 1] - beatGridUs[it] }.also { it.sort() }
        val tolerance = min(MAX_SNAP_US, gaps[gaps.size / 2] / SUBDIVISIONS / 8 * 3)
        fun nearest(t: Long): Long {
            var lo = 0
            var hi = positions.size - 1
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (positions[mid] < t) lo = mid + 1 else hi = mid }
            var best = positions[lo]
            if (lo > 0 && abs(positions[lo - 1] - t) < abs(best - t)) best = positions[lo - 1]
            return best
        }
        val first = beatGridUs.first() - tolerance
        val last = beatGridUs.last() + tolerance
        // Slide the grid onto the firm kicks (median offset of those within tolerance).
        val offsets = ArrayList<Long>()
        for (i in timesUs.indices) if (strengths.getOrElse(i) { 0f } >= FIRM && timesUs[i] in first..last) {
            val d = timesUs[i] - nearest(timesUs[i])
            if (abs(d) <= tolerance) offsets += d
        }
        offsets.sort()
        val slide = if (offsets.size >= 8) offsets[offsets.size / 2] else 0L
        val moved = LongArray(timesUs.size) { i ->
            val t = timesUs[i]
            if (t !in first..last) t else {
                val p = nearest(t - slide) + slide
                if (abs(p - t) <= tolerance) p else t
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
