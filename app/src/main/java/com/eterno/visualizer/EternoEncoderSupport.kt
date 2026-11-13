package com.eterno.visualizer

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

/** How well an encoder declares support for a requested frame size and rate. */
internal enum class EncoderFit {
    /** The encoder declares this exact width × height at this FPS. */
    EXACT,
    /**
     * The size fits the encoder's ranges, but only rotated (portrait 4K on
     * encoders that only describe 3840×2160) or without a declared FPS for it.
     * Many MediaTek/Qualcomm encoders accept these anyway; export tries them
     * and falls back to the next encoder if configure() refuses.
     */
    LIKELY,
    NONE
}

/** Encoder visible in the export screen. */
internal data class EternoEncoderEntry(
    val name: String,
    val hardware: Boolean,
    val fit: EncoderFit
) {
    val label: String get() = name + if (hardware) " · HW" else " · SW"
}

/**
 * Query the DEVICE before offering a resolution/fps/codec.
 * Android devices vary widely: UI presets do not imply codec support.
 *
 * Earlier versions demanded an exact declared size + FPS + bitrate and
 * disabled export otherwise. On MediaTek phones that hid 4K (declared only
 * landscape) and every HIGH/MAX preset (bitrate above the declared range).
 * Now bitrate is clamped to the encoder's range and rotated sizes are tried.
 */
internal object EternoEncoderSupport {
    /**
     * Preferred order for known encoder names. Vendor hardware first, then
     * Codec2 software, then the legacy OMX aliases of the same software codecs.
     */
    private val preferredOrder = listOf(
        "c2.mtk.avc.encoder", "OMX.MTK.VIDEO.ENCODER.AVC",
        "c2.mtk.hevc.encoder", "OMX.MTK.VIDEO.ENCODER.HEVC",
        "c2.android.avc.encoder", "OMX.google.h264.encoder",
        "c2.android.hevc.encoder",
        "c2.android.mpeg4.encoder", "OMX.google.mpeg4.encoder",
        "c2.android.h263.encoder", "OMX.google.h263.encoder"
    )

    private val allInfos: List<MediaCodecInfo> by lazy {
        runCatching {
            // ALL_CODECS also lists OMX.* aliases that REGULAR_CODECS may hide.
            MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.toList()
        }.getOrDefault(emptyList())
    }

    fun isSoftware(info: MediaCodecInfo): Boolean {
        if (Build.VERSION.SDK_INT >= 29) return info.isSoftwareOnly
        val n = info.name.lowercase()
        return n.startsWith("omx.google.") || n.startsWith("c2.android.")
    }

    private fun rank(info: MediaCodecInfo): Int {
        val known = preferredOrder.indexOfFirst { it.equals(info.name, ignoreCase = true) }
        val base = if (isSoftware(info)) 1000 else 0
        return base + if (known >= 0) known else 500
    }

    /** All encoders on this device for the codec, best first. */
    fun encodersFor(codec: ExportCodec): List<MediaCodecInfo> =
        allInfos.asSequence()
            .filter { it.isEncoder }
            .filter { info -> info.supportedTypes.any { it.equals(codec.mime, true) } }
            .distinctBy { it.name.lowercase() }
            .sortedBy(::rank)
            .toList()

    fun fit(info: MediaCodecInfo, codec: ExportCodec, width: Int, height: Int, fps: Int): EncoderFit =
        runCatching {
            val video = info.getCapabilitiesForType(codec.mime).videoCapabilities
                ?: return EncoderFit.NONE
            when {
                video.areSizeAndRateSupported(width, height, fps.toDouble()) -> EncoderFit.EXACT
                video.areSizeAndRateSupported(height, width, fps.toDouble()) -> EncoderFit.LIKELY
                video.isSizeSupported(width, height) || video.isSizeSupported(height, width) ->
                    EncoderFit.LIKELY
                else -> EncoderFit.NONE
            }
        }.getOrDefault(EncoderFit.NONE)

    fun entries(codec: ExportCodec, width: Int, height: Int, fps: Int): List<EternoEncoderEntry> =
        encodersFor(codec).map {
            EternoEncoderEntry(it.name, !isSoftware(it), fit(it, codec, width, height, fps))
        }

    /**
     * Encoders to try, in order. A manually chosen encoder is always tried
     * first, even if it does not declare the size: the creator asked for it.
     */
    fun candidates(codec: ExportCodec, width: Int, height: Int, fps: Int,
                   preferredName: String? = null): List<MediaCodecInfo> {
        if (!codec.allowedOnAndroid(Build.VERSION.SDK_INT, false) ||
            EternoCustomDimensions.problem(width, height) != null) return emptyList()
        val all = encodersFor(codec)
        val chosen = preferredName?.let { name -> all.firstOrNull { it.name.equals(name, true) } }
        val exact = all.filter { fit(it, codec, width, height, fps) == EncoderFit.EXACT }
        val likely = all.filter { fit(it, codec, width, height, fps) == EncoderFit.LIKELY }
        return (listOfNotNull(chosen) + exact + likely).distinctBy { it.name.lowercase() }
    }

    /** Kept for existing callers; bitrate no longer disqualifies an encoder. */
    fun find(codec: ExportCodec, size: ExportSize, fps: Int,
             bitrateMbps: Int? = null): MediaCodecInfo? =
        find(codec, size.width, size.height, fps, bitrateMbps)

    @Suppress("UNUSED_PARAMETER")
    fun find(codec: ExportCodec, width: Int, height: Int, fps: Int,
             bitrateMbps: Int? = null, preferredName: String? = null): MediaCodecInfo? =
        candidates(codec, width, height, fps, preferredName).firstOrNull()

    /** Requested bitrate limited to what this encoder declares. */
    fun clampBitrate(info: MediaCodecInfo, codec: ExportCodec, bitsPerSecond: Int): Int =
        runCatching {
            val range = info.getCapabilitiesForType(codec.mime).videoCapabilities.bitrateRange
            bitsPerSecond.coerceIn(range.lower, range.upper)
        }.getOrDefault(bitsPerSecond)

    fun supportedRateModes(codec: ExportCodec, width: Int, height: Int, fps: Int,
                           preferredName: String? = null): List<ExportRateMode> {
        val info = find(codec, width, height, fps, null, preferredName) ?: return emptyList()
        val caps = runCatching {
            info.getCapabilitiesForType(codec.mime).encoderCapabilities
        }.getOrNull() ?: return emptyList()
        return ExportRateMode.values().filter { caps.isBitrateModeSupported(it.androidCode) }
    }

    /**
     * Largest even size with the requested aspect ratio that some encoder of
     * this codec accepts. Used to offer "adjust to W×H" for H.263/MPEG-4,
     * whose encoders are usually limited to 176×144 or 352×288.
     */
    fun suggestSize(codec: ExportCodec, width: Int, height: Int, fps: Int): Pair<Int, Int>? {
        val encoders = encodersFor(codec)
        if (encoders.isEmpty()) return null
        fun ok(w: Int, h: Int) = EternoCustomDimensions.problem(w, h) == null &&
            encoders.any { fit(it, codec, w, h, fps) != EncoderFit.NONE }
        var scale = 1.0
        while (scale > 0.02) {
            val w = (width * scale / 16).toInt() * 16
            val h = (height * scale / 16).toInt() * 16
            if (w >= EternoCustomDimensions.MIN_SIDE && h >= EternoCustomDimensions.MIN_SIDE && ok(w, h))
                return w to h
            scale -= 0.02
        }
        // Fixed-size codecs (H.263): offer the largest declared frame, rotated
        // to match the requested orientation when possible.
        for (info in encoders) {
            val video = runCatching {
                info.getCapabilitiesForType(codec.mime).videoCapabilities
            }.getOrNull() ?: continue
            val w = video.supportedWidths.upper - video.supportedWidths.upper % 2
            val h = video.supportedHeights.upper - video.supportedHeights.upper % 2
            val portrait = height > width
            val (a, b) = if (portrait == (h > w)) w to h else h to w
            if (ok(a, b)) return a to b
            if (ok(w, h)) return w to h
        }
        return null
    }

    /** Best declaration among all encoders of this codec. */
    fun bestFit(codec: ExportCodec, width: Int, height: Int, fps: Int): EncoderFit {
        if (EternoCustomDimensions.problem(width, height) != null) return EncoderFit.NONE
        var best = EncoderFit.NONE
        for (info in encodersFor(codec)) {
            when (fit(info, codec, width, height, fps)) {
                EncoderFit.EXACT -> return EncoderFit.EXACT
                EncoderFit.LIKELY -> best = EncoderFit.LIKELY
                EncoderFit.NONE -> Unit
            }
        }
        return best
    }

    /**
     * Combinations close to the requested one that this device declares
     * exactly: same size at 30 FPS, the same size rotated, then smaller
     * standard sizes. Odd scaled sizes (1424×2528) are only a last resort for
     * fixed-size legacy codecs.
     */
    fun alternatives(codec: ExportCodec, width: Int, height: Int, fps: Int): List<ExportAlternative> {
        val out = mutableListOf<ExportAlternative>()
        fun add(alt: ExportAlternative) {
            if (out.none { it.width == alt.width && it.height == alt.height && it.fps == alt.fps } &&
                !(alt.width == width && alt.height == height && alt.fps == fps) &&
                bestFit(codec, alt.width, alt.height, alt.fps) == EncoderFit.EXACT) out += alt
        }
        val standard = ExportSize.values().firstOrNull { it.width == width && it.height == height }
        if (fps > 30) add(ExportAlternative("Mesmo tamanho a 30 FPS", standard, width, height, 30))
        val rotated = ExportSize.values().firstOrNull { it.width == height && it.height == width }
        if (width != height) {
            val name = if (width > height) "Vertical" else "Horizontal"
            add(ExportAlternative("$name $height × $width", rotated, height, width, fps))
        }
        val layout = standard?.layout ?: when {
            width == height -> ExportLayout.SQUARE
            width > height -> ExportLayout.LANDSCAPE
            else -> ExportLayout.PORTRAIT
        }
        ExportSize.values().filter { it.layout == layout && it.width * it.height < width * height }
            .sortedByDescending { it.width * it.height }
            .forEach { add(ExportAlternative("${it.label} ${it.width} × ${it.height}", it,
                it.width, it.height, fps)) }
        if (out.isEmpty()) suggestSize(codec, width, height, fps)?.let { (w, h) ->
            add(ExportAlternative("Ajustar para $w × $h", null, w, h, fps))
        }
        return out.take(3)
    }
}

/** A concrete combination offered when the current one is not supported. */
internal data class ExportAlternative(
    val label: String, val size: ExportSize?, val width: Int, val height: Int, val fps: Int
)
