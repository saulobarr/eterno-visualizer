package com.eterno.visualizer

import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/** Helpers for the one-tap TikTok export: where the drop is and what to call the file. */
internal object EternoTikTokExport {
    const val DEFAULT_CLIP_MS = 15_000L
    /** Start a little before the drop so the build-up lands on screen. */
    const val LEAD_IN_MS = 1_500L

    /**
     * Picks the [clipMs] window with the most energy, preferring windows that open
     * on a jump in intensity (the drop). Works on the analyzer's per-frame
     * intensity (0..1); falls back to bass when the cache predates intensity.
     * Returns start/end in ms, or null when the track is unknown.
     */
    fun findDrop(timesUs: LongArray, energy: FloatArray, durationMs: Long,
                 clipMs: Long = DEFAULT_CLIP_MS): LongRange? {
        if (timesUs.isEmpty() || energy.size != timesUs.size || durationMs <= 0L) return null
        if (durationMs <= clipMs) return 0L..durationMs
        val n = timesUs.size
        // Prefix sums for O(1) window means.
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + energy[i].coerceIn(0f, 1f)
        fun indexAt(us: Long): Int {
            var lo = 0; var hi = n
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (timesUs[mid] < us) lo = mid + 1 else hi = mid }
            return lo.coerceIn(0, n)
        }
        fun mean(fromUs: Long, toUs: Long): Double {
            val a = indexAt(fromUs); val b = max(a + 1, indexAt(toUs))
            return (prefix[min(b, n)] - prefix[a]) / max(1, min(b, n) - a)
        }
        val clipUs = clipMs * 1000L
        val lastStartUs = durationMs * 1000L - clipUs
        val stepUs = 250_000L
        var bestScore = Double.NEGATIVE_INFINITY
        var bestDropUs = 0L
        var t = LEAD_IN_MS * 1000L
        while (t - LEAD_IN_MS * 1000L <= lastStartUs) {
            val before = mean(max(0L, t - 2_000_000L), t)
            val after = mean(t, t + 2_000_000L)
            val body = mean(t, t + clipUs - LEAD_IN_MS * 1000L)
            val score = body + 1.2 * max(0.0, after - before)
            if (score > bestScore + 1e-9) { bestScore = score; bestDropUs = t }
            t += stepUs
        }
        val startMs = max(0L, bestDropUs / 1000L - LEAD_IN_MS)
        val endMs = min(durationMs, startMs + clipMs)
        return startMs..endMs
    }

    fun findDrop(timeline: BeatSyncTimeline?, durationMs: Long, clipMs: Long): LongRange? {
        timeline ?: return null
        val energy = if (timeline.intensity.size == timeline.timesUs.size) timeline.intensity
            else timeline.bass
        return findDrop(timeline.timesUs, energy, durationMs, clipMs)
    }

    /** "Eterno_PhonkPulse_Minha_Musica_20261114_2130" — safe on every file system. */
    fun autoFileName(templateLabel: String, musicName: String, now: Date = Date()): String {
        fun clean(raw: String, limit: Int): String {
            val ascii = Normalizer.normalize(raw.substringBeforeLast('.'), Normalizer.Form.NFD)
                .replace(Regex("\\p{M}+"), "")
            return ascii.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').take(limit).trim('_')
        }
        val template = clean(templateLabel, 20).replace("_", "")
        val music = clean(musicName, 32)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(now)
        return listOf("Eterno", template, music, stamp).filter { it.isNotBlank() }.joinToString("_")
    }
}
