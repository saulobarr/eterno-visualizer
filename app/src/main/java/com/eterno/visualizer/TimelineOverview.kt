package com.eterno.visualizer

/**
 * Phase 3 editor timeline: a compact picture of the whole track — energy per
 * slice plus the detected kicks — drawn under the preview so the creator sees
 * where the hits are and can jump straight to them.
 */
internal class TimelineOverview(
    val levels: FloatArray,          // 0..1 per slice
    val kickPositions: FloatArray,   // 0..1 of the duration
    val kickStrengths: FloatArray,
    val durationUs: Long,
) {
    companion object {
        const val SLICES = 160
        const val MIN_KICK = .35f

        fun from(timesUs: LongArray, energy: FloatArray, kickTimesUs: LongArray,
                 kickStrengths: FloatArray, durationUs: Long, slices: Int = SLICES): TimelineOverview {
            val dur = durationUs.coerceAtLeast(1L)
            val levels = FloatArray(slices)
            val n = minOf(timesUs.size, energy.size)
            for (i in 0 until n) {
                val s = ((timesUs[i].toDouble() / dur) * slices).toInt().coerceIn(0, slices - 1)
                val v = energy[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                if (v > levels[s]) levels[s] = v
            }
            val pos = ArrayList<Float>(); val str = ArrayList<Float>()
            for (k in kickTimesUs.indices) {
                val st = kickStrengths.getOrElse(k) { 0f }
                if (st < MIN_KICK || kickTimesUs[k] < 0 || kickTimesUs[k] > dur) continue
                pos.add((kickTimesUs[k].toDouble() / dur).toFloat()); str.add(st.coerceIn(0f, 1f))
            }
            return TimelineOverview(levels, pos.toFloatArray(), str.toFloatArray(), dur)
        }

        fun from(t: BeatSyncTimeline): TimelineOverview = from(t.timesUs,
            if (t.intensity.size == t.timesUs.size) t.intensity else t.bass,
            t.kickTimesUs, t.kickStrengths, t.durationUs)
    }

    /** The next kick after [fraction] (0..1), for "jump to next kick"; null at the end. */
    fun nextKick(fraction: Float): Float? = kickPositions.firstOrNull { it > fraction + 1e-4f }
}
