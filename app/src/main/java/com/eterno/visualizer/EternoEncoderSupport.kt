package com.eterno.visualizer

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build

/**
 * Query the DEVICE before offering a resolution/fps/codec.
 * Android devices vary widely: UI presets do not imply codec support.
 */
internal object EternoEncoderSupport {
    fun supportedRateModes(codec:ExportCodec,width:Int,height:Int,fps:Int):List<ExportRateMode> {
        val info=find(codec,width,height,fps) ?: return emptyList()
        val caps=runCatching {
            info.getCapabilitiesForType(codec.mime).encoderCapabilities
        }.getOrNull() ?: return emptyList()
        return ExportRateMode.values().filter { caps.isBitrateModeSupported(it.androidCode) }
    }

    fun find(codec: ExportCodec, size: ExportSize, fps: Int,
             bitrateMbps: Int? = null): MediaCodecInfo? =
        find(codec, size.width, size.height, fps, bitrateMbps)

    fun find(codec: ExportCodec, width: Int, height: Int, fps: Int,
             bitrateMbps: Int? = null): MediaCodecInfo? {
        if (!codec.allowedOnAndroid(Build.VERSION.SDK_INT, false) ||
            EternoCustomDimensions.problem(width, height) != null) return null
        val infos = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.toList()
        }.getOrDefault(emptyList())
        // Prefer vendor hardware where available; software encoders can stall
        // badly at high resolutions, especially on low-memory Android phones.
        return infos.asSequence().filter { it.isEncoder }
            .filter { info ->
                info.supportedTypes.any { it.equals(codec.mime, ignoreCase = true) }
            }
            .sortedBy { info ->
                if (info.name.startsWith("omx.google", true) ||
                    info.name.startsWith("c2.android", true)) 1 else 0
            }
            .firstOrNull { info ->
                runCatching {
                    val caps = info.getCapabilitiesForType(codec.mime)
                    val video = caps.videoCapabilities
                    val supportedDimensions = video != null &&
                        video.areSizeAndRateSupported(
                            width, height, fps.toDouble())
                    val surface = caps.colorFormats.any {
                        it == MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
                    }
                    val bitrateSupported = bitrateMbps == null ||
                        video.bitrateRange.contains(bitrateMbps * 1_000_000)
                    supportedDimensions && surface && bitrateSupported
                }.getOrDefault(false)
            }
    }
}
