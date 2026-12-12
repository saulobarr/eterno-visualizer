package com.eterno.visualizer

import kotlin.math.abs

/**
 * 1.45.0: measure the listener's audio delay by tapping along with the kicks.
 *
 * Each tap carries the player position at the moment the finger touched the screen (the
 * touch event's own timestamp, so the UI thread's delay does not count) without the
 * display lead or any offset. On a route that plays late (Bluetooth: often 150-300 ms) a
 * kick is heard after the player reports it, so the taps land late against the analysed
 * kicks by that delay. Positive = the picture waits, the "Ajuste de sincronia" convention.
 * Preview only: the MP4 never reads it.
 *
 * The delay can be longer than half the gap between kicks, so a tap is not simply paired
 * with its nearest kick. Every offset of the slider range is tried in [STEP_MS] steps and
 * the one that puts the most taps within [HIT_WINDOW_MS] of a kick wins (when two fit
 * equally, as on a perfectly even beat, the one nearest the route's typical delay); the
 * result is the median of those taps, with their median absolute deviation as the
 * steadiness. The first [WARMUP_TAPS] taps are dropped while people settle into the groove.
 * Pure; unit tested.
 */
internal object TapCalibration {
    const val WARMUP_TAPS = 2
    const val MIN_TAPS = 8
    const val TARGET_TAPS = 16
    const val HIT_WINDOW_MS = 40
    const val MAX_SPREAD_MS = 30
    const val STEP_MS = 5
    const val MIN_MS = -250
    const val MAX_MS = 350
    const val FIRM_KICK = .5f

    sealed class Result {
        data class Offset(val ms: Int, val spreadMs: Int, val taps: Int) : Result()
        /** Not enough taps yet. */
        data class NeedMore(val taps: Int) : Result()
        /** The taps do not follow the kicks steadily: try again. */
        data class Unsteady(val spreadMs: Int) : Result()
        object NoBeats : Result()
    }

    /** Typical delay of a route, used only to break a tie between two equally good fits. */
    fun priorMs(route: BeatSyncOutputRoute): Int = when (route) {
        BeatSyncOutputRoute.BLUETOOTH -> 200
        BeatSyncOutputRoute.WIRED, BeatSyncOutputRoute.SPEAKER -> 30
    }

    /** Firm kicks when the track has 8 or more, else the beat grid. */
    fun references(kicksUs: LongArray, strengths: FloatArray, beatGridUs: LongArray): LongArray {
        val firm = kicksUs.filterIndexed { i, _ -> i < strengths.size && strengths[i] >= FIRM_KICK }
        return (if (firm.size >= 8) firm.toLongArray() else beatGridUs).sortedArray()
    }

    private fun nearest(sorted: LongArray, t: Long): Long {
        var lo = 0
        var hi = sorted.size - 1
        while (lo < hi) { val mid = (lo + hi) ushr 1; if (sorted[mid] < t) lo = mid + 1 else hi = mid }
        var best = sorted[lo]
        if (lo > 0 && abs(sorted[lo - 1] - t) < abs(best - t)) best = sorted[lo - 1]
        return best
    }

    fun estimate(tapsUs: LongArray, referencesUs: LongArray, priorMs: Int): Result {
        if (referencesUs.size < 2) return Result.NoBeats
        val taps = if (tapsUs.size > WARMUP_TAPS) tapsUs.copyOfRange(WARMUP_TAPS, tapsUs.size) else LongArray(0)
        if (taps.size < MIN_TAPS) return Result.NeedMore(taps.size)
        val refs = referencesUs.sortedArray()
        val window = HIT_WINDOW_MS * 1000L
        fun hits(offsetMs: Int): Int = taps.count { t ->
            val heard = t - offsetMs * 1000L
            abs(heard - nearest(refs, heard)) <= window
        }
        var bestCount = 0
        val counts = IntArray((MAX_MS - MIN_MS) / STEP_MS + 1) { hits(MIN_MS + it * STEP_MS) }
        for (c in counts) bestCount = maxOf(bestCount, c)
        if (bestCount < MIN_TAPS) return Result.Unsteady(-1)
        // Within one tap of the best fit counts as a tie (one missed tap must not decide).
        var chosen = MIN_MS
        var chosenDistance = Int.MAX_VALUE
        for (i in counts.indices) if (counts[i] >= bestCount - 1) {
            val ms = MIN_MS + i * STEP_MS
            if (abs(ms - priorMs) < chosenDistance) { chosen = ms; chosenDistance = abs(ms - priorMs) }
        }
        fun deltasAround(centreUs: Long): ArrayList<Long> {
            val out = ArrayList<Long>()
            for (t in taps) {
                val ref = nearest(refs, t - centreUs)
                if (abs(t - centreUs - ref) <= window) out += t - ref
            }
            return out
        }
        // The tie rule may pick the edge of the plateau of good fits: centre the window
        // on those taps' median once, then measure.
        val deltas = deltasAround(median(deltasAround(chosen * 1000L)))
        if (deltas.size < MIN_TAPS) return Result.Unsteady(-1)
        val median = median(deltas)
        val spreadMs = (median(deltas.map { abs(it - median) }.toMutableList()) / 1000L).toInt()
        if (spreadMs > MAX_SPREAD_MS) return Result.Unsteady(spreadMs)
        val ms = BeatSyncCalibrationStore.normalized(Math.round(median / 1000.0).toInt())
        return Result.Offset(ms, spreadMs, deltas.size)
    }

    private fun median(values: MutableList<Long>): Long {
        values.sort()
        val n = values.size
        return if (n % 2 == 1) values[n / 2] else (values[n / 2 - 1] + values[n / 2]) / 2
    }
}
