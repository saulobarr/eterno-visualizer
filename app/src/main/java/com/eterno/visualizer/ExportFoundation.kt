package com.eterno.visualizer

/** First export milestone: immutable plan and exact frame timestamps, no MP4 encoding yet. */
enum class ExportSize(val label: String, val width: Int, val height: Int) {
    PORTRAIT_720("720p vertical", 720, 1280),
    PORTRAIT_1080("1080p vertical", 1080, 1920),
    SQUARE_1080("1080p quadrado", 1080, 1080)
}

internal data class ExportPlan(
    val size: ExportSize = ExportSize.PORTRAIT_1080,
    val fps: Int = 30,
    val durationUs: Long
) {
    init {
        require(fps == 24 || fps == 30 || fps == 60)
        require(durationUs >= 0L)
        require(durationUs <= 24L * 60 * 60 * 1_000_000L)
    }

    val frameCount: Long get() = (durationUs * fps + 999_999L) / 1_000_000L

    /** Derived from the frame number rather than successive floating point additions. */
    fun timeUs(frameIndex: Long): Long {
        require(frameIndex >= 0L && frameIndex < frameCount)
        return frameIndex * 1_000_000L / fps
    }

    val estimatedSeconds: Float get() = durationUs / 1_000_000f
}

/**
 * Future export host uses exactly the same offline BeatSyncTimeline as preview.
 * It never polls the live player or relies on wall-clock frame times.
 */
internal class ExportAudioSampler(
    private val timeline: BeatSyncTimeline,
    private val sensitivity: Float = 1f,
    private val strictness: Float = .70f,
    private val offsetMs: Int = 0
) {
    fun sampleFrame(plan: ExportPlan, frameIndex: Long, out: BeatSyncFrame) {
        val songTimeUs = (plan.timeUs(frameIndex) - offsetMs * 1000L).coerceAtLeast(0L)
        out.mediaTimeUs = songTimeUs
        timeline.sample(songTimeUs, sensitivity, out, strictness)
    }
}
