package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Analisador 3.4 (1.44.0): the kick moment to the millisecond.
 *
 * The picker works on 2048-sample FFT frames 512 samples apart (11.6 ms at 44.1 kHz), so
 * a kick lands somewhere inside a hop and a punchless 808 can drift ±17 ms. This keeps a
 * fine energy envelope of the kick band (30-250 Hz) and its punch (110-500 Hz) in [BLOCK_MS] blocks while the track
 * is analysed, then moves each picked kick to its real attack: the block boundary where
 * the energy of the next [SIDE_MS] most exceeds the energy of the previous [SIDE_MS]. Two
 * equal windows put the peak of that ratio exactly on a step, whatever the level, and a
 * 10 ms window averages out the ripple of a 50 Hz note. A kick only moves within
 * [SEARCH_BEFORE_US] earlier or [SEARCH_AFTER_US] later (a soft hit under a pad can be
 * framed late, never much early), and only when the attack is clear ([MIN_JUMP_DB]); otherwise the frame
 * time stays. Pure and offline: the result is the same on every run (prévia = MP4).
 */
internal class KickOnsetEnvelope(private val sampleRate: Int, private val initialTimeUs: Long = 0L) {
    private val block = max(1, (sampleRate * BLOCK_MS / 1000f).roundToInt())
    private val lowCut = Biquad.highPass(30f, sampleRate)
    private val lowTop = Biquad.lowPass(250f, sampleRate)
    private val punchCut = Biquad.highPass(110f, sampleRate)
    private val punchCut2 = Biquad.highPass(110f, sampleRate)
    private val punchTop = Biquad.lowPass(500f, sampleRate)
    // Block energies in centi-dB, in fixed chunks: 4 bytes per millisecond (14 MB for a
    // one-hour mix), never copied while growing.
    private val low = ArrayList<ShortArray>()
    private val punch = ArrayList<ShortArray>()
    private var blocks = 0
    private var lowSum = 0.0
    private var punchSum = 0.0
    private var inBlock = 0

    fun accept(sample: Float) {
        val y = lowTop.step(lowCut.step(sample))
        val p = punchTop.step(punchCut2.step(punchCut.step(sample)))
        lowSum += (y * y).toDouble()
        punchSum += (p * p).toDouble()
        if (++inBlock == block) {
            if (blocks and CHUNK_MASK == 0) { low.add(ShortArray(CHUNK)); punch.add(ShortArray(CHUNK)) }
            low[blocks ushr CHUNK_BITS][blocks and CHUNK_MASK] = centiDb(lowSum / block)
            punch[blocks ushr CHUNK_BITS][blocks and CHUNK_MASK] = centiDb(punchSum / block)
            blocks++
            lowSum = 0.0
            punchSum = 0.0
            inBlock = 0
        }
    }

    private fun centiDb(energy: Double): Short =
        (1000.0 * log10(energy + FLOOR)).roundToInt().coerceIn(-32000, 32000).toShort()

    private fun energy(e: ArrayList<ShortArray>, b: Int): Double =
        exp(e[b ushr CHUNK_BITS][b and CHUNK_MASK] * LN10_PER_CENTI_DB)

    /**
     * Time of block boundary [b] as an attack time: an attack inside block b makes b the
     * best boundary, so the block centre is the unbiased estimate (measured on
     * KickPrecisionTest: mean error under 1 ms, so no filter delay is taken out).
     */
    private fun boundaryUs(b: Int): Long =
        initialTimeUs + (b.toLong() * block + block / 2) * 1_000_000L / sampleRate - FILTER_DELAY_US

    private fun boundaryOf(timeUs: Long): Int =
        ((timeUs - initialTimeUs + FILTER_DELAY_US) * sampleRate / (1_000_000L * block)).toInt()

    /**
     * Energy jump (dB) of the [side] blocks from [b] over the [side] blocks before it, the
     * larger of the kick band and its 110-500 Hz punch. A kick starts high (its pitch sweeps
     * down, its beater clicks), so the punch band marks the attack even under a held 808 or
     * pad, where two low notes beating swell later and would win in the low band alone.
     */
    fun jumpDb(b: Int, side: Int): Float {
        // Avee-style immediacy, original implementation: a short punch window marks
        // the beater attack before the low band has finished swelling, while the
        // 10 ms windows keep a 50 Hz ripple from faking an onset. The short window
        // pays a small penalty because its ratio is naturally noisier.
        val short = max(MIN_SIDE, side / 2)
        return max(max(jump(low, b, side), jump(punch, b, side)),
            jump(punch, b, short) - SHORT_WINDOW_PENALTY_DB)
    }

    private fun jump(e: ArrayList<ShortArray>, b: Int, side: Int): Float {
        // Near the start or end of the track the windows shrink (at least MIN_SIDE blocks).
        val n = min(side, min(b, blocks - b))
        if (n < MIN_SIDE) return 0f
        var before = 0.0
        var after = 0.0
        for (k in b - n until b) before += energy(e, k)
        for (k in b until b + n) after += energy(e, k)
        return (10.0 * log10((after + FLOOR) / (before + FLOOR))).toFloat()
    }

    /** Largest attack jump (dB) in the search window of a hit framed at [timeUs]; 0 when none. */
    fun attackDb(timeUs: Long): Float {
        val side = max(1, (SIDE_MS / BLOCK_MS).roundToInt())
        var best = 0f
        for (b in max(MIN_SIDE, boundaryOf(timeUs - SEARCH_BEFORE_US))..min(blocks - MIN_SIDE, boundaryOf(timeUs + SEARCH_AFTER_US)))
            best = max(best, jumpDb(b, side))
        return best
    }

    /**
     * Each kick moved to its attack. The order of [timesUs] is kept: a kick never moves to
     * or past its neighbour's refined moment (less than [MIN_GAP_US] apart it stays).
     */
    fun refine(timesUs: LongArray): LongArray {
        val side = max(1, (SIDE_MS / BLOCK_MS).roundToInt())
        val out = timesUs.copyOf()
        for (k in timesUs.indices) {
            val t = timesUs[k]
            val from = max(MIN_SIDE, boundaryOf(t - SEARCH_BEFORE_US))
            val to = min(blocks - MIN_SIDE, boundaryOf(t + SEARCH_AFTER_US))
            var best = -1
            var bestScore = -Float.MAX_VALUE
            val scores = FloatArray(max(0, to - from + 1)) { -Float.MAX_VALUE }
            for (b in from..to) {
                val jump = jumpDb(b, side)
                if (jump < MIN_JUMP_DB) continue
                // Asymmetric prior: the framed peak is usually AFTER the attack, so
                // an earlier boundary is barely penalised and a later one is not
                // allowed to win just by being nearer the late frame.
                val deltaMs = (boundaryUs(b) - t) / 1000f
                val penalty = if (deltaMs < 0f) -deltaMs * EARLY_DB_PER_MS
                    else deltaMs * LATE_DB_PER_MS
                val score = jump - penalty
                scores[b - from] = score
                if (score > bestScore) { bestScore = score; best = b }
            }
            if (best < 0) continue
            // Earliest boundary that is essentially as good as the best: the start
            // of the attack, not the middle of its swell.
            for (b in from..best) {
                if (scores[b - from] >= bestScore - NEAR_BEST_DB) { best = b; break }
            }
            val moved = boundaryUs(best)
            val previous = if (k > 0) out[k - 1] else Long.MIN_VALUE / 2
            val next = if (k + 1 < timesUs.size) timesUs[k + 1] else Long.MAX_VALUE / 2
            if (moved - previous >= MIN_GAP_US && next - moved >= MIN_GAP_US) out[k] = moved
        }
        return out
    }

    companion object {
        const val BLOCK_MS = 1f
        const val SIDE_MS = 10f
        const val SEARCH_BEFORE_US = 90_000L
        const val SEARCH_AFTER_US = 20_000L
        const val MIN_JUMP_DB = 3f
        const val EARLY_DB_PER_MS = .015f
        const val LATE_DB_PER_MS = .12f
        const val NEAR_BEST_DB = .35f
        const val SHORT_WINDOW_PENALTY_DB = 1f
        const val MIN_GAP_US = 30_000L
        /**
         * Filter delay taken out of each attack. The two bands delay by under 1 ms and the
         * half-block centre already lands the measured mean within ±1 ms: zero.
         */
        const val FILTER_DELAY_US = 0L
        private const val MIN_SIDE = 3
        private const val CHUNK_BITS = 16
        private const val CHUNK = 1 shl CHUNK_BITS
        private const val CHUNK_MASK = CHUNK - 1
        private const val LN10_PER_CENTI_DB = 2.302585092994046 / 1000.0
        private const val FLOOR = 1e-11
    }
}
