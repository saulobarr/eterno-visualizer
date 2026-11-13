package com.eterno.visualizer

import kotlin.math.roundToInt

/** Export quality is an encoder choice, not a GPU render-resolution shortcut. */
enum class ExportQuality(val label: String, val factor: Float) {
    COMPACT("Compacto", .65f),
    BALANCED("Equilibrado", 1f),
    HIGH("Alta qualidade", 1.55f),
    MAX("Máxima", 2.15f)
}

enum class ExportCodec(
    val label: String, val mime: String, val container: String = "mp4",
    val minMuxerApi: Int = 26, val supportsAac: Boolean = true
) {
    AVC("H.264 · compatível", "video/avc"),
    HEVC("H.265 · HEVC", "video/hevc"),
    AV1("AV1 · aparelhos compatíveis", "video/av01", minMuxerApi = 34),
    VP9("VP9 · WebM sem áudio", "video/x-vnd.on2.vp9",
        container = "webm", supportsAac = false),
    /** Legacy MP4 video. Device encoders are usually limited to small frames
     *  (often 176×144 or 352×288); the dialog shows the real limit. */
    MPEG4("MPEG-4 Part 2 · legado", "video/mp4v-es"),
    H263("H.263 · legado", "video/3gpp");

    val extension: String get() = ".$container"
    fun allowedOnAndroid(sdk: Int, audio: Boolean): Boolean =
        sdk >= minMuxerApi && (!audio || supportsAac)
}

enum class ExportRateMode(val label:String,val androidCode:Int) {
    CQ("Qualidade constante",0), VBR("Bitrate variável",1), CBR("Bitrate constante",2)
}

internal object EternoBitratePlanner {
    /**
     * AVC reference rates: 1080p/30 ~12 Mbps; 2K/30 ~21 Mbps; UHD/30 ~48.
     * Encoder control remains device-dependent. HEVC receives ~75% of AVC
     * at equivalent nominal quality; no guarantee of visually equal output.
     */
    fun recommend(size: ExportSize, fps: Int, quality: ExportQuality,
                  codec: ExportCodec): Int {
        return recommend(size.width, size.height, fps, quality, codec)
    }

    fun recommend(width: Int, height: Int, fps: Int, quality: ExportQuality,
                  codec: ExportCodec): Int {
        val pixels = width.toDouble() * height
        val resolutionFactor = pixels / (1080.0 * 1920.0)
        val frameFactor = fps.toDouble() / 30.0
        val codecFactor = if (codec == ExportCodec.HEVC) .75 else 1.0
        val mbps = 12.0 * resolutionFactor * frameFactor *
            quality.factor.toDouble() * codecFactor
        return mbps.roundToInt().coerceIn(2, 90)
    }

    fun estimatedMiBPerMinute(mbps: Int): Int =
        (mbps * 60.0 / 8.0 / 1.048576).roundToInt()
}
