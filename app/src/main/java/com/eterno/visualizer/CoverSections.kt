package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Song sections for the Cover Stage (1.6.0): calm parts and heavy parts (drops),
 * found once from the whole analysed track. Because the analysis is offline, a
 * boundary can be placed exactly on the drop (even looking ahead), and every value
 * read from the map is a pure function of the media time.
 */
enum class CoverTransitionStyle(val label: String, val subtitle: String) {
    OFF("Nenhuma", "Sem transição entre os trechos"),
    FLASH("Clarão", "Um clarão branco que explode no drop e se apaga"),
    DIP("Piscar no preto", "A tela apaga um instante antes do drop e volta com tudo"),
    ZOOM("Zoom borrado", "Um soco de zoom com borrão radial no drop"),
    GLITCH("Glitch", "A imagem quebra em blocos e cores por um instante")
}

enum class CoverTransitionWhen(val label: String) {
    DROPS("Só nos drops"),
    ALL("Em toda troca de trecho")
}

/**
 * Sorted section boundaries ([boundariesUs]) and whether each section is heavy.
 * Section i spans boundariesUs[i-1]..boundariesUs[i] (section 0 starts at the
 * track start), so [heavy] has one more entry than [boundariesUs].
 */
internal class SectionMap(val boundariesUs: LongArray, val heavy: BooleanArray) {
    init { require(heavy.size == boundariesUs.size + 1) }

    /** Number of calm-to-heavy changes (drops). */
    val drops: Int get() = (1 until heavy.size).count { heavy[it] && !heavy[it - 1] }

    /**
     * 1 in a heavy section, 0 in a calm one. A drop lands at once (120 ms rise);
     * leaving a drop eases out over 1.2 s, so the picture calms down naturally.
     */
    fun heaviness(timeUs: Long): Float {
        val i = MusicEventBus.floor(boundariesUs, timeUs) + 1
        val now = if (heavy[i]) 1f else 0f
        if (i == 0) return now
        val before = if (heavy[i - 1]) 1f else 0f
        if (now == before) return now
        val age = (timeUs - boundariesUs[i - 1]) / 1_000_000f
        val k = smooth(age / if (now > before) RISE_SEC else FALL_SEC)
        return before + (now - before) * k
    }

    /**
     * Transition envelope (0..1) of [style] around the nearest selected boundary.
     * The shapes start a little before the boundary, which the offline map allows.
     */
    fun transition(timeUs: Long, style: CoverTransitionStyle, on: CoverTransitionWhen): Float {
        if (style == CoverTransitionStyle.OFF || boundariesUs.isEmpty()) return 0f
        var best = 0f
        val i = MusicEventBus.floor(boundariesUs, timeUs + LEAD_US)
        // The two boundaries around the time can both still be fading.
        for (j in max(0, i - 1)..min(boundariesUs.lastIndex, i + 1)) {
            if (j < 0) continue
            val drop = heavy[j + 1] && !heavy[j]
            if (on == CoverTransitionWhen.DROPS && !drop) continue
            val a = (timeUs - boundariesUs[j]) / 1_000_000f
            best = max(best, shape(style, a))
        }
        return best
    }

    companion object {
        val NONE = SectionMap(LongArray(0), booleanArrayOf(true))
        const val RISE_SEC = .12f
        const val FALL_SEC = 1.2f
        private const val LEAD_US = 200_000L
        /** Sections shorter than this are folded into their neighbours. */
        const val MIN_SECTION_US = 6_000_000L
        /** A flat track (no real calm part) has no sections. */
        const val MIN_CONTRAST = .10f

        /** Envelope of one transition [a] seconds after its boundary. */
        fun shape(style: CoverTransitionStyle, a: Float): Float = when (style) {
            CoverTransitionStyle.OFF -> 0f
            CoverTransitionStyle.FLASH ->
                if (a < -.04f) 0f else if (a < 0f) smooth((a + .04f) / .04f) else exp(-a / .28f)
            CoverTransitionStyle.DIP ->
                if (a < -.18f) 0f else if (a < 0f) smooth((a + .18f) / .18f) else exp(-a / .10f)
            CoverTransitionStyle.ZOOM ->
                if (a < -.03f) 0f else if (a < 0f) smooth((a + .03f) / .03f) else exp(-a / .32f)
            CoverTransitionStyle.GLITCH ->
                if (a < -.10f || a > .45f) 0f
                else smooth((a + .10f) / .10f) * (1f - smooth((a - .15f) / .30f))
        }

        /**
         * Finds the sections of [timeline]: smoothed intensity, adaptive hysteresis,
         * short sections folded away, each boundary moved onto the sharpest change
         * near it and then onto the nearest tracked beat.
         */
        fun from(timeline: BeatSyncTimeline): SectionMap {
            val times = timeline.timesUs
            val src = if (timeline.intensity.isNotEmpty()) timeline.intensity else timeline.bass
            val n = times.size
            if (n < 8) return NONE
            val smooth = movingAverage(times, src, 1_500_000L)
            val sorted = smooth.copyOf().also { it.sort() }
            val p10 = sorted[(n * .10f).toInt()]
            val p90 = sorted[(n * .90f).toInt().coerceIn(0, n - 1)]
            if (p90 - p10 < MIN_CONTRAST) return NONE
            // Thresholds inside the track's own range: works for quiet and loud masters alike.
            val lo = p10 + .40f * (p90 - p10)
            val hi = p10 + .62f * (p90 - p10)
            // Hysteresis: heavy above hi, calm below lo, otherwise keep the state.
            val state = BooleanArray(n)
            var s = smooth[0] >= (lo + hi) / 2f
            for (i in 0 until n) {
                if (smooth[i] >= hi) s = true else if (smooth[i] <= lo) s = false
                state[i] = s
            }
            // Runs, then fold short ones until every section is long enough.
            val starts = ArrayList<Int>()
            val heavy = ArrayList<Boolean>()
            for (i in 0 until n) if (i == 0 || state[i] != state[i - 1]) { starts += i; heavy += state[i] }
            var changed = true
            while (changed && starts.size > 1) {
                changed = false
                var shortest = -1
                var shortestLen = Long.MAX_VALUE
                for (k in starts.indices) {
                    val end = if (k + 1 < starts.size) times[starts[k + 1]] else times[n - 1]
                    val len = end - times[starts[k]]
                    if (len < MIN_SECTION_US && len < shortestLen) { shortest = k; shortestLen = len }
                }
                if (shortest >= 0) {
                    // Flip it into its neighbours and merge equal runs.
                    heavy[shortest] = !heavy[shortest]
                    var k = 1
                    while (k < starts.size) {
                        if (heavy[k] == heavy[k - 1]) { starts.removeAt(k); heavy.removeAt(k) } else k++
                    }
                    changed = true
                }
            }
            if (starts.size <= 1) return SectionMap(LongArray(0), booleanArrayOf(heavy.firstOrNull() ?: true))
            val grid = timeline.rhythm.beatGridUs
            val bounds = LongArray(starts.size - 1) { k ->
                val toHeavy = heavy[k + 1]
                val sharp = sharpestChange(times, src, starts[k + 1], toHeavy)
                snapToGrid(grid, sharp)
            }
            // Keep them strictly increasing even after snapping.
            for (k in 1 until bounds.size) if (bounds[k] <= bounds[k - 1]) bounds[k] = bounds[k - 1] + 1
            return SectionMap(bounds, heavy.toBooleanArray())
        }

        /** Centred moving average over a [windowUs] time window (two pointers). */
        internal fun movingAverage(times: LongArray, v: FloatArray, windowUs: Long): FloatArray {
            val n = times.size
            val out = FloatArray(n)
            var a = 0; var b = 0
            var sum = 0.0
            val half = windowUs / 2
            for (i in 0 until n) {
                while (b < n && times[b] <= times[i] + half) { sum += v[b]; b++ }
                while (a < b && times[a] < times[i] - half) { sum -= v[a]; a++ }
                out[i] = (sum / max(1, b - a)).toFloat()
            }
            return out
        }

        /**
         * Around frame [near] (±1.5 s), the frame where the intensity rises (or
         * falls) the most over ±150 ms: where the drop really hits.
         */
        private fun sharpestChange(times: LongArray, v: FloatArray, near: Int, rise: Boolean): Long {
            val t0 = times[near]
            var best = near
            var bestScore = -Float.MAX_VALUE
            var lo = near
            while (lo > 0 && times[lo] > t0 - 1_500_000L) lo--
            var hi = near
            while (hi < times.lastIndex && times[hi] < t0 + 1_500_000L) hi++
            var back = lo
            var ahead = lo
            for (i in lo..hi) {
                while (back < i && times[back] < times[i] - 150_000L) back++
                while (ahead < times.lastIndex && times[ahead] < times[i] + 150_000L) ahead++
                val d = v[ahead] - v[back]
                val score = if (rise) d else -d
                if (score > bestScore) { bestScore = score; best = i }
            }
            return times[best]
        }

        /** The nearest tracked beat within 250 ms, or [t] itself. */
        private fun snapToGrid(grid: LongArray, t: Long): Long {
            if (grid.isEmpty()) return t
            val i = MusicEventBus.floor(grid, t)
            var best = t
            var bestD = 250_001L
            for (j in i..i + 1) {
                if (j < 0 || j > grid.lastIndex) continue
                val d = kotlin.math.abs(grid[j] - t)
                if (d < bestD) { bestD = d; best = grid[j] }
            }
            return best
        }

        private fun smooth(x: Float): Float {
            val k = x.coerceIn(0f, 1f)
            return k * k * (3f - 2f * k)
        }
    }
}

/** What the sections do to the Cover Stage at one media time. */
internal object CoverSectionFx {
    /** out: effect level (0..1), flash, dip, zoom punch, glitch (each 0..1). */
    const val SIZE = 5

    fun evaluate(c: CoverStageControls, map: SectionMap, timeUs: Long, out: FloatArray) {
        out.fill(0f, 0, SIZE)
        out[0] = 1f
        if (!c.sectionsEnabled) return
        out[0] = c.sectionCalm + (1f - c.sectionCalm) * map.heaviness(timeUs)
        val tr = map.transition(timeUs, c.transitionStyle, c.transitionWhen) * c.transitionStrength
        when (c.transitionStyle) {
            CoverTransitionStyle.OFF -> Unit
            CoverTransitionStyle.FLASH -> out[1] = tr
            CoverTransitionStyle.DIP -> out[2] = tr
            CoverTransitionStyle.ZOOM -> out[3] = tr
            CoverTransitionStyle.GLITCH -> out[4] = tr
        }
    }
}
