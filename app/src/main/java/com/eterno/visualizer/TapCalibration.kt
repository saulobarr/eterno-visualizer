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
 * the one that puts the most taps within [HIT_WINDOW_MS] of a kick wins; the result is the
 * median of those taps, with their median absolute deviation as the steadiness. On an
 * even beat a second offset one kick-gap away fits as well: the route's typical delay
 * decides only when it clearly favours one ([PRIOR_MARGIN]); otherwise the answer is
 * [Result.Ambiguous] (use a part with uneven kicks), never a guess a whole beat off.
 * References closer than [MERGE_US] are merged, so a dense roll cannot fit everything.
 * The first [WARMUP_TAPS] taps are dropped while people settle into the groove.
 * Pure; unit tested.
 */
internal object TapCalibration {
    const val WARMUP_TAPS = 2
    const val TARGET_TAPS = 16
    /** Taps (after the warm-up) that must land on a kick: 3 in 4. */
    const val MIN_HITS = 12
    const val HIT_WINDOW_MS = 40
    const val MAX_SPREAD_MS = 18
    const val STEP_MS = 5
    const val MIN_MS = -250
    const val MAX_MS = 350
    const val FIRM_KICK = .5f
    /** The prior picks between two fits only when one is this many times nearer to it. */
    const val PRIOR_MARGIN = 2
    const val MERGE_US = 150_000L

    sealed class Result {
        data class Offset(val ms: Int, val spreadMs: Int, val taps: Int) : Result()
        /** Not enough taps yet. */
        data class NeedMore(val taps: Int) : Result()
        /** The taps do not follow the kicks steadily: try again. */
        data class Unsteady(val spreadMs: Int) : Result()
        /** Two delays one kick-gap apart fit equally (an even beat): use uneven kicks. */
        data class Ambiguous(val firstMs: Int, val secondMs: Int) : Result()
        /** Measured, but beyond what the sync adjustment can apply. */
        data class OutOfRange(val ms: Int) : Result()
        object NoBeats : Result()
    }

    /** Typical delay of a route, used only to break a clear tie between two fits. */
    fun priorMs(route: BeatSyncOutputRoute): Int = when (route) {
        BeatSyncOutputRoute.BLUETOOTH -> 200
        BeatSyncOutputRoute.WIRED, BeatSyncOutputRoute.SPEAKER -> 30
    }

    /**
     * Firm kicks when the track has 8 or more, else the beat grid; a reference within
     * [MERGE_US] of the previous kept one is merged into it (rolls and flams fit any delay).
     */
    fun references(kicksUs: LongArray, strengths: FloatArray, beatGridUs: LongArray): LongArray {
        val firm = kicksUs.filterIndexed { i, _ -> i < strengths.size && strengths[i] >= FIRM_KICK }
        val source = (if (firm.size >= 8) firm.toLongArray() else beatGridUs).sortedArray()
        val out = ArrayList<Long>(source.size)
        for (t in source) if (out.isEmpty() || t - out.last() >= MERGE_US) out += t
        return out.toLongArray()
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
        if (taps.size < MIN_HITS) return Result.NeedMore(taps.size)
        val refs = referencesUs.sortedArray()
        val window = HIT_WINDOW_MS * 1000L
        fun hits(offsetMs: Int): Int = taps.count { t ->
            val heard = t - offsetMs * 1000L
            abs(heard - nearest(refs, heard)) <= window
        }
        // A little wider than the slider, so a delay just past its end reads as out of range.
        val from = MIN_MS - HIT_WINDOW_MS
        val to = MAX_MS + HIT_WINDOW_MS
        val counts = IntArray((to - from) / STEP_MS + 1) { hits(from + it * STEP_MS) }
        val bestCount = counts.max()
        if (bestCount < MIN_HITS) return Result.Unsteady(-1)
        // Plateaus of good fits (within one tap of the best): one per candidate delay.
        val centres = ArrayList<Int>()
        var i = 0
        while (i < counts.size) {
            if (counts[i] >= bestCount - 1) {
                var j = i
                while (j + 1 < counts.size && counts[j + 1] >= bestCount - 1) j++
                centres += from + (i + j) / 2 * STEP_MS
                i = j + 1
            } else i++
        }
        // Three or more equal fits: a steady pulse faster than the slider span.
        if (centres.size > 2) return Result.Ambiguous(centres[0], centres[1])
        val chosen = if (centres.size == 1) centres[0] else {
            val byPrior = centres.sortedBy { abs(it - priorMs) }
            val near = abs(byPrior[0] - priorMs)
            val next = abs(byPrior[1] - priorMs)
            if (next < PRIOR_MARGIN * near.coerceAtLeast(STEP_MS)) return Result.Ambiguous(byPrior[0], byPrior[1])
            byPrior[0]
        }
        fun deltasAround(centreUs: Long): ArrayList<Long> {
            val out = ArrayList<Long>()
            for (t in taps) {
                val ref = nearest(refs, t - centreUs)
                if (abs(t - centreUs - ref) <= window) out += t - ref
            }
            return out
        }
        // Centre the window on the chosen plateau's taps once, then measure.
        val deltas = deltasAround(median(deltasAround(chosen * 1000L)))
        if (deltas.size < MIN_HITS - 1) return Result.Unsteady(-1)
        val median = median(deltas)
        val spreadMs = (median(deltas.map { abs(it - median) }.toMutableList()) / 1000L).toInt()
        if (spreadMs > MAX_SPREAD_MS) return Result.Unsteady(spreadMs)
        val raw = Math.round(median / 1000.0).toInt()
        if (raw < MIN_MS - STEP_MS || raw > MAX_MS + STEP_MS) return Result.OutOfRange(raw)
        return Result.Offset(BeatSyncCalibrationStore.normalized(raw), spreadMs, deltas.size)
    }

    private fun median(values: MutableList<Long>): Long {
        values.sort()
        val n = values.size
        return if (n % 2 == 1) values[n / 2] else (values[n / 2 - 1] + values[n / 2]) / 2
    }
}
