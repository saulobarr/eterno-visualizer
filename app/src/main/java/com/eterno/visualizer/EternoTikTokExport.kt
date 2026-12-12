package com.eterno.visualizer

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Helpers for the one-tap TikTok export: where the drop is and what to call the file. */
internal object EternoTikTokExport {
    const val DEFAULT_CLIP_MS = 15_000L
    /** Start a little before the drop so the build-up lands on screen. */
    const val LEAD_IN_MS = 1_500L

    /** A jump smaller than this (in 0..1 intensity) is not treated as a drop. */
    const val MIN_DROP_JUMP = .08

    /**
     * Finds the drop — the moment the music jumps up in intensity — and returns a
     * [clipMs] clip that starts [LEAD_IN_MS] before it, so the hit lands right
     * after the video opens. The drop is snapped to the nearest kick when there is
     * one close by. Without a clear jump, falls back to the most energetic window.
     * Works on the analyzer's per-frame intensity (0..1). Returns start..end in ms,
     * or null when the track is unknown.
     */
    fun findDrop(timesUs: LongArray, energy: FloatArray, durationMs: Long,
                 clipMs: Long = DEFAULT_CLIP_MS,
                 kickTimesUs: LongArray = LongArray(0)): LongRange? {
        if (timesUs.isEmpty() || energy.size != timesUs.size || durationMs <= 0L) return null
        if (durationMs <= clipMs) return 0L..durationMs
        val n = timesUs.size
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + energy[i].coerceIn(0f, 1f)
        fun indexAt(us: Long): Int {
            var lo = 0; var hi = n
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (timesUs[mid] < us) lo = mid + 1 else hi = mid }
            return lo.coerceIn(0, n)
        }
        fun mean(fromUs: Long, toUs: Long): Double {
            val a = indexAt(max(0L, fromUs)); val b = min(n, max(a + 1, indexAt(toUs)))
            return (prefix[b] - prefix[a]) / max(1, b - a)
        }
        val durationUs = durationMs * 1000L
        val clipUs = clipMs * 1000L
        val leadUs = LEAD_IN_MS * 1000L

        // 1) The drop: biggest rise from the previous 2.5 s to the next 2 s,
        //    weighted by how strong the following 8 s stay.
        var bestDropUs = -1L
        var bestScore = Double.NEGATIVE_INFINITY
        var t = 2_000_000L
        val lastDropUs = durationUs - 2_000_000L
        while (t <= lastDropUs) {
            val jump = mean(t, t + 2_000_000L) - mean(t - 2_500_000L, t)
            if (jump >= MIN_DROP_JUMP) {
                val score = 2.0 * jump + .8 * mean(t, t + 8_000_000L)
                if (score > bestScore + 1e-9) { bestScore = score; bestDropUs = t }
            }
            t += 100_000L
        }
        if (bestDropUs >= 0L) {
            // Intensity reacts in ~60 ms; the kick is the real hit. Snap to it.
            val kick = kickTimesUs.filter { abs(it - bestDropUs) <= 300_000L }
                .minByOrNull { abs(it - bestDropUs) }
            val dropUs = kick ?: bestDropUs
            val startUs = (dropUs - leadUs).coerceIn(0L, durationUs - clipUs)
            return (startUs / 1000L)..(startUs / 1000L + clipMs)
        }

        // 2) No clear drop: the loudest window.
        var bestStartUs = 0L
        var bestMean = Double.NEGATIVE_INFINITY
        var s0 = 0L
        while (s0 <= durationUs - clipUs) {
            val m = mean(s0, s0 + clipUs)
            if (m > bestMean + 1e-9) { bestMean = m; bestStartUs = s0 }
            s0 += 250_000L
        }
        return (bestStartUs / 1000L)..(bestStartUs / 1000L + clipMs)
    }

    const val MAX_MOMENTS = 5

    /**
     * 1.54.0: the [count] best moments for separate Shorts, as clips like [findDrop]'s, in
     * time order and never overlapping: the strongest drops first (same score as
     * [findDrop]), then the loudest windows left. Fewer when the track is too short.
     */
    fun findMoments(timesUs: LongArray, energy: FloatArray, durationMs: Long, count: Int,
                    clipMs: Long = DEFAULT_CLIP_MS,
                    kickTimesUs: LongArray = LongArray(0)): List<LongRange> {
        val want = count.coerceIn(1, MAX_MOMENTS)
        if (timesUs.isEmpty() || energy.size != timesUs.size || durationMs <= 0L) return emptyList()
        if (durationMs <= clipMs) return listOf(0L..durationMs)
        val n = timesUs.size
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + energy[i].coerceIn(0f, 1f)
        fun indexAt(us: Long): Int {
            var lo = 0; var hi = n
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (timesUs[mid] < us) lo = mid + 1 else hi = mid }
            return lo.coerceIn(0, n)
        }
        fun mean(fromUs: Long, toUs: Long): Double {
            val a = indexAt(max(0L, fromUs)); val b = min(n, max(a + 1, indexAt(toUs)))
            return (prefix[b] - prefix[a]) / max(1, b - a)
        }
        val durationUs = durationMs * 1000L
        val clipUs = clipMs * 1000L
        val leadUs = LEAD_IN_MS * 1000L
        val picked = ArrayList<Long>()   // clip starts, us
        fun free(startUs: Long) = picked.none { abs(it - startUs) < clipUs }
        // 1) Drops, strongest first.
        val drops = ArrayList<Pair<Double, Long>>()
        var t = 2_000_000L
        while (t <= durationUs - 2_000_000L) {
            val jump = mean(t, t + 2_000_000L) - mean(t - 2_500_000L, t)
            if (jump >= MIN_DROP_JUMP) drops += (2.0 * jump + .8 * mean(t, t + 8_000_000L)) to t
            t += 100_000L
        }
        drops.sortWith(compareByDescending<Pair<Double, Long>> { it.first }.thenBy { it.second })
        for ((_, dropAt) in drops) {
            if (picked.size >= want) break
            val kick = kickTimesUs.filter { abs(it - dropAt) <= 300_000L }.minByOrNull { abs(it - dropAt) }
            val start = ((kick ?: dropAt) - leadUs).coerceIn(0L, durationUs - clipUs)
            if (free(start)) picked += start
        }
        // 2) The loudest windows left.
        if (picked.size < want) {
            val windows = ArrayList<Pair<Double, Long>>()
            var s0 = 0L
            while (s0 <= durationUs - clipUs) { windows += mean(s0, s0 + clipUs) to s0; s0 += 250_000L }
            windows.sortWith(compareByDescending<Pair<Double, Long>> { it.first }.thenBy { it.second })
            for ((_, s) in windows) {
                if (picked.size >= want) break
                if (free(s)) picked += s
            }
        }
        return picked.sorted().map { (it / 1000L)..(it / 1000L + clipMs) }
    }

    fun findMoments(timeline: BeatSyncTimeline?, durationMs: Long, count: Int, clipMs: Long): List<LongRange> {
        timeline ?: return emptyList()
        val energy = if (timeline.intensity.size == timeline.timesUs.size) timeline.intensity
            else timeline.bass
        return findMoments(timeline.timesUs, energy, durationMs, count, clipMs, timeline.kickTimesUs)
            .map { alignToBar(it, timeline.rhythm.beatGridUs, durationMs, clipMs) }
    }

    fun findDrop(timeline: BeatSyncTimeline?, durationMs: Long, clipMs: Long): LongRange? {
        timeline ?: return null
        val energy = if (timeline.intensity.size == timeline.timesUs.size) timeline.intensity
            else timeline.bass
        val raw = findDrop(timeline.timesUs, energy, durationMs, clipMs, timeline.kickTimesUs)
            ?: return null
        return alignToBar(raw, timeline.rhythm.beatGridUs, durationMs, clipMs)
    }

    /**
     * Export 2.0: start the clip exactly one bar (4 beats) before the drop, on a
     * beat of the tracked grid, so the video opens on the pulse and the drop lands
     * on a downbeat. Falls back to [clip] when there is no grid near the drop.
     */
    fun alignToBar(clip: LongRange, gridUs: LongArray, durationMs: Long, clipMs: Long): LongRange {
        if (gridUs.size < 8 || durationMs <= clipMs) return clip
        val dropUs = (clip.first + LEAD_IN_MS) * 1000L
        var j = -1
        var bestDistance = Long.MAX_VALUE
        for (k in gridUs.indices) {
            val d = abs(gridUs[k] - dropUs)
            if (d < bestDistance) { bestDistance = d; j = k }
        }
        if (j < 4 || bestDistance > 150_000L) return clip
        val maxStartUs = (durationMs - clipMs) * 1000L
        val startUs = gridUs[j - 4].coerceIn(0L, maxStartUs)
        return (startUs / 1000L)..(startUs / 1000L + clipMs)
    }

    /** "Eterno_PhonkPulse_Minha_Musica_20261114_2130" — safe on every file system. */
    fun autoFileName(templateLabel: String, musicName: String, now: Date = Date()): String {
        fun clean(raw: String, limit: Int): String {
            // Drop the extension and download copies such as "(1)" or "- Copia".
            val base = raw.substringBeforeLast('.')
                .replace(Regex("\\s*[\\(\\[]\\d+[\\)\\]]"), " ")
                .replace(Regex("(?i)\\s*-?\\s*(c[oó]pia|copy)\\b"), " ")
            val ascii = Normalizer.normalize(base, Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
            // Whole words only: never "…_slo".
            val words = ascii.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }
            val out = StringBuilder()
            for (word in words) {
                val extra = if (out.isEmpty()) word.length else word.length + 1
                if (out.length + extra > limit) { if (out.isEmpty()) out.append(word.take(limit)); break }
                if (out.isNotEmpty()) out.append('_')
                out.append(word)
            }
            return out.toString()
        }
        val template = clean(templateLabel, 20).replace("_", "")
        val music = clean(musicName, 40)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(now)
        return listOf("Eterno", template, music, stamp).filter { it.isNotBlank() }.joinToString("_")
    }
}
