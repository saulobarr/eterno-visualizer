package com.eterno.visualizer

/** Stage 3: one media-time coordinate system shared by preview and future export hosts.
 * Every function here is stateless, so seek and nonsequential frame evaluation are safe.
 */
internal object MusicTimebase {
    fun adjustedUs(positionUs: Long, offsetMs: Int): Long =
        (positionUs.coerceAtLeast(0L) - offsetMs.toLong() * 1_000L).coerceAtLeast(0L)
}

/** Soft attack / release made from the media timeline, never the previous draw call. */
internal object SpectrumTimeEnvelope {
    fun blend(current: FloatArray, earlier20ms: FloatArray, earlier45ms: FloatArray) {
        for (i in 0 until 64) {
            current[i] = maxOf(current[i], earlier20ms[i] * .56f, earlier45ms[i] * .24f)
                .coerceIn(0f, 1f)
        }
    }
}

/** This sampler intentionally does not touch ExoPlayer, Compose, GL or wall-clock time. */
internal class DeterministicRenderSampler(private val timeline: BeatSyncTimeline) {
    // Reused per sampler instance; a sampler belongs to exactly one rendering thread.
    private val history20 = FloatArray(64)
    private val history45 = FloatArray(64)
    fun sampleAt(
        positionUs: Long, sensitivity: Float, strictness: Float, offsetMs: Int,
        beat: BeatSyncFrame, spectrum: FloatArray
    ) {
        val timeUs = MusicTimebase.adjustedUs(positionUs, offsetMs)
        beat.mediaTimeUs = timeUs
        timeline.sample(timeUs, sensitivity, beat, strictness)
        timeline.sampleSpectrum(timeUs, spectrum)
        timeline.sampleSpectrum((timeUs - 20_000L).coerceAtLeast(0L), history20)
        timeline.sampleSpectrum((timeUs - 45_000L).coerceAtLeast(0L), history45)
        SpectrumTimeEnvelope.blend(spectrum, history20, history45)
    }

    fun sampleExport(
        plan: ExportPlan, frameIndex: Long, sensitivity: Float,
        strictness: Float, offsetMs: Int, beat: BeatSyncFrame, spectrum: FloatArray
    ) = sampleAt(plan.timeUs(frameIndex), sensitivity, strictness, offsetMs, beat, spectrum)
}
