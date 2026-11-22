package com.eterno.visualizer

import kotlin.math.max
import kotlin.math.min

/** E2/novo: as partes que o ouvido identifica numa música de clipe. */
internal enum class SongSection(val label: String) {
    INTRO("Intro"),
    GROOVE("Base"),
    BUILD("Build"),
    DROP("Drop"),
    BREAK("Quebra"),
    OUTRO("Final")
}

internal data class SongSectionSpan(val kind: SongSection, val startUs: Long, val endUs: Long) {
    val durationUs: Long get() = (endUs - startUs).coerceAtLeast(0L)
}

/**
 * Song map: reads the analyzer's per-frame intensity (the same one the visuals use) and
 * groups the song into bars, then decides what each bar is doing.
 *
 * It is bar-based on purpose — a drop rarely starts mid-bar — and pure Kotlin so it can be
 * tested without audio and run off the UI thread. Nothing here touches the renderer: the
 * map is a reading of the analysis the app already has, so it can never disagree with the
 * preview or the MP4.
 */
internal object SongStructure {
    /** A section shorter than this many bars is folded into its neighbour. */
    const val MIN_BARS = 2
    private const val MAX_BARS = 1024
    private const val MIN_TRACK_US = 4_000_000L  // under 4 s the map is the whole clip
    private const val EDGE_FRACTION = 0.08f       // first/last 8% of bars are Intro/Outro
    private const val RISE_THRESHOLD = 0.03f      // slope that counts as "growing"

    fun from(t: BeatSyncTimeline): List<SongSectionSpan> {
        val energy = if (t.intensity.size == t.timesUs.size) t.intensity else t.bass
        return detect(t.timesUs, energy, t.kickTimesUs, t.rhythm.beatGridUs, t.durationUs)
    }

    /** Four beats per bar from the detected grid; falls back to 32 equal bars. */
    fun barLengthUs(beatGridUs: LongArray, durationUs: Long): Long {
        if (beatGridUs.size >= 2) {
            val span = beatGridUs.last() - beatGridUs.first()
            if (span > 0) {
                val period = span / (beatGridUs.size - 1)
                if (period > 0) return period * 4
            }
        }
        return (durationUs / 32).coerceAtLeast(1L)
    }

    fun detect(
        timesUs: LongArray,
        intensity: FloatArray,
        kickTimesUs: LongArray,
        beatGridUs: LongArray,
        durationUs: Long
    ): List<SongSectionSpan> {
        val dur = if (durationUs > 0L) durationUs else (timesUs.lastOrNull() ?: 0L)
        if (timesUs.isEmpty() || dur <= 0L) return emptyList()
        // A clip this short has no structure to find; splitting it into 32 fake bars
        // would only produce noise that looks like a real map.
        if (dur < MIN_TRACK_US) {
            val mean = intensity.take(min(intensity.size, timesUs.size))
                .filter { it.isFinite() }.average().takeIf { !it.isNaN() }?.toFloat() ?: 0f
            return listOf(SongSectionSpan(
                if (mean < .35f) SongSection.INTRO else SongSection.GROOVE, 0L, dur))
        }

        val nominalBar = barLengthUs(beatGridUs, dur)
        val bars = ((dur + nominalBar - 1) / nominalBar).toInt().coerceIn(1, MAX_BARS)
        val barUs = if (bars < MAX_BARS) nominalBar else (dur + bars - 1) / bars

        // Mean intensity and kick density per bar.
        val sum = FloatArray(bars)
        val frames = IntArray(bars)
        val n = min(timesUs.size, intensity.size)
        for (i in 0 until n) {
            val b = (timesUs[i] / barUs).toInt().coerceIn(0, bars - 1)
            val v = intensity[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            sum[b] += v
            frames[b]++
        }
        val kicks = FloatArray(bars)
        for (k in kickTimesUs) {
            if (k < 0L) continue
            val b = (k / barUs).toInt()
            if (b in 0 until bars) kicks[b] += 1f
        }
        val raw = FloatArray(bars) { b ->
            val energy = if (frames[b] > 0) sum[b] / frames[b] else Float.NaN
            if (energy.isNaN()) Float.NaN else .8f * energy + .2f * (kicks[b] / 4f).coerceIn(0f, 1f)
        }
        // Empty bars (silence past the last analysed frame) inherit from the left.
        var carry = 0f
        for (b in 0 until bars) {
            if (raw[b].isNaN()) raw[b] = carry else carry = raw[b]
        }
        // Smooth so a single loud bar cannot become its own section.
        val score = FloatArray(bars) { b ->
            val a = raw[max(0, b - 1)]
            val c = raw[min(bars - 1, b + 1)]
            (a + 2f * raw[b] + c) / 4f
        }

        val sorted = score.copyOf().also { it.sort() }
        val low = percentile(sorted, .25f)
        val high = max(percentile(sorted, .85f), low + .12f)

        val edgeBars = max(1, (bars * EDGE_FRACTION).toInt())
        val kinds = MutableList(bars) { b ->
            val s = score[b]
            when {
                s >= high -> SongSection.DROP
                s <= low -> when {
                    b < edgeBars -> SongSection.INTRO
                    b >= bars - edgeBars -> SongSection.OUTRO
                    else -> SongSection.BREAK
                }
                else -> {
                    val before = mean(score, b - 2, b)
                    val after = mean(score, b + 1, b + 3)
                    val grows = after - before > RISE_THRESHOLD
                    val dropAhead = (b + 1..min(bars - 1, b + 4)).any { score[it] >= high }
                    if (grows && dropAhead) SongSection.BUILD else SongSection.GROOVE
                }
            }
        }
        foldShortRuns(kinds)

        val out = ArrayList<SongSectionSpan>()
        var start = 0
        while (start < bars) {
            var end = start + 1
            while (end < bars && kinds[end] == kinds[start]) end++
            val startUs = start * barUs
            val endUs = min(dur, end * barUs)
            if (out.isEmpty() || out.last().kind != kinds[start]) {
                out.add(SongSectionSpan(kinds[start], startUs, endUs))
            } else {
                out[out.lastIndex] = out.last().copy(endUs = endUs)
            }
            start = end
        }
        if (out.isNotEmpty()) out[out.lastIndex] = out.last().copy(endUs = dur)
        return out
    }

    /** Runs shorter than [MIN_BARS] adopt the neighbour's kind, left first. */
    private fun foldShortRuns(kinds: MutableList<SongSection>) {
        while (kinds.size > MIN_BARS) {
            var i = 0
            var touched = false
            while (i < kinds.size) {
                var j = i
                while (j < kinds.size && kinds[j] == kinds[i]) j++
                if (j - i < MIN_BARS) {
                    val inherit = when {
                        i > 0 -> kinds[i - 1]
                        j < kinds.size -> kinds[j]
                        else -> kinds[i]
                    }
                    if (inherit != kinds[i]) {
                        for (t in i until j) kinds[t] = inherit
                        touched = true
                    }
                }
                i = j
            }
            if (!touched) return
        }
    }

    private fun mean(values: FloatArray, from: Int, to: Int): Float {
        var total = 0f
        var count = 0
        for (i in max(0, from)..min(values.lastIndex, to)) {
            total += values[i]
            count++
        }
        return if (count == 0) 0f else total / count
    }

    private fun percentile(sorted: FloatArray, q: Float): Float {
        if (sorted.isEmpty()) return 0f
        val idx = (q * (sorted.size - 1)).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}
