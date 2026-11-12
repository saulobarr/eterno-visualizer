package com.eterno.visualizer

/** First export milestone: immutable plan and exact frame timestamps, no MP4 encoding yet. */
enum class ExportLayout(val label: String) {
    PORTRAIT("Vertical 9:16"), SQUARE("Quadrado 1:1"), LANDSCAPE("Horizontal 16:9")
}

enum class ExportSize(
    val label: String, val width: Int, val height: Int,
    val layout: ExportLayout = ExportLayout.PORTRAIT
) {
    PORTRAIT_480("480p", 480, 854),
    PORTRAIT_720("720p", 720, 1280),
    PORTRAIT_1080("1080p", 1080, 1920),
    PORTRAIT_1440("2K", 1440, 2560),
    PORTRAIT_2160("4K UHD", 2160, 3840),
    SQUARE_720("720p", 720, 720, ExportLayout.SQUARE),
    SQUARE_1080("1080p", 1080, 1080, ExportLayout.SQUARE),
    SQUARE_1440("1440p", 1440, 1440, ExportLayout.SQUARE),
    LANDSCAPE_720("720p", 1280, 720, ExportLayout.LANDSCAPE),
    LANDSCAPE_1080("1080p", 1920, 1080, ExportLayout.LANDSCAPE),
    LANDSCAPE_1440("2K", 2560, 1440, ExportLayout.LANDSCAPE),
    LANDSCAPE_2160("4K UHD", 3840, 2160, ExportLayout.LANDSCAPE)
}

internal data class ExportPlan(
    val size: ExportSize = ExportSize.PORTRAIT_1080,
    val fps: Int = 30,
    val durationUs: Long,
    val startUs: Long = 0L,
    val outputWidth: Int = size.width,
    val outputHeight: Int = size.height
) {
    init {
        require(fps == 24 || fps == 30 || fps == 60)
        require(startUs >= 0L)
        require(EternoCustomDimensions.problem(outputWidth,outputHeight) == null)
        require(durationUs >= 0L)
        require(durationUs <= 24L * 60 * 60 * 1_000_000L)
    }

    val frameCount: Long get() = (durationUs * fps + 999_999L) / 1_000_000L

    /** Derived from the frame number rather than successive floating point additions. */
    fun timeUs(frameIndex: Long): Long {
        require(frameIndex >= 0L && frameIndex < frameCount)
        return startUs + frameIndex * 1_000_000L / fps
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
    /** Export host gets the exact same spectrum as the preview at a requested media time. */
    private val deterministic = DeterministicRenderSampler(timeline)

    fun sampleFrame(plan: ExportPlan, frameIndex: Long,
                    out: BeatSyncFrame, spectrum: FloatArray) {
        deterministic.sampleExport(plan, frameIndex,
            sensitivity, strictness, offsetMs, out, spectrum)
    }

    fun sampleFrame(plan: ExportPlan, frameIndex: Long, out: BeatSyncFrame) {
        val songTimeUs = MusicTimebase.adjustedUs(plan.timeUs(frameIndex), offsetMs)
        out.mediaTimeUs = songTimeUs
        timeline.sample(songTimeUs, sensitivity, out, strictness)
    }
}
