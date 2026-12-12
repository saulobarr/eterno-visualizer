package com.eterno.visualizer

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.File
import java.io.Closeable
import kotlin.math.min

/** Only sample metadata lives in RAM; the encoded payload is spooled to disk. */
internal class ExportAudioTrack(
    val format:MediaFormat, val samples:List<ExportAudioSample>,
    private val spoolFile:File
):Closeable {
    private var reader:ExportAudioSpoolReader?=null
    fun data(sample:ExportAudioSample):ByteBuffer {
        val current=reader ?: ExportAudioSpoolReader(spoolFile).also { reader=it }
        return current.data(sample)
    }
    override fun close() {
        runCatching { reader?.close() }
        spoolFile.delete()
    }
}

/**
 * Export audio to MP4. AAC source audio is copied without re-encoding; other supported
 * local audio (including MP3) is decoded and encoded to AAC-LC 16-bit PCM.
 * Media timestamps are shifted to the beginning of the requested export selection.
 */
internal object ExportAudioTrackBuilder {
    /**
     * [gain] (linear, 1.55.0 loudness) and [fadeInUs] / [fadeOutUs] (1.58.0 Lyrics fade,
     * same curve as the picture: [LyricFadeMath.level]) force the transcode path.
     */
    suspend fun prepare(context: Context, uri: Uri, startUs: Long, endUs: Long,
                        bitrate: Int, gain: Float = 1f, fadeInUs: Long = 0L, fadeOutUs: Long = 0L): ExportAudioTrack {
        val extractor = MediaExtractor()
        val spool=ExportAudioSpool(
            File.createTempFile("eterno-aac-",".spool",context.cacheDir))
        try {
            extractor.setDataSource(context, uri, null)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("Não foi encontrada uma faixa de áudio")
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Formato de áudio desconhecido")
            extractor.selectTrack(trackIndex)
            if (mime == MediaFormat.MIMETYPE_AUDIO_AAC && startUs == 0L && gain == 1f && fadeInUs <= 0L && fadeOutUs <= 0L) {
                return copyAac(extractor, format, endUs,spool)
            }
            // The fade out ends where the audio really ends (the window may run past the file).
            val fileUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else Long.MAX_VALUE
            val lengthUs = (minOf(endUs, fileUs) - startUs).coerceAtLeast(0L)
            return transcodeToAac(extractor, format, mime, startUs, endUs, bitrate,spool, gain,
                fadeInUs.coerceAtLeast(0L), if (fileUs == Long.MAX_VALUE && endUs == Long.MAX_VALUE) 0L else fadeOutUs.coerceAtLeast(0L), lengthUs)
        } catch(error:Throwable) {
            spool.discard()
            throw error
        } finally {
            extractor.release()
        }
    }

    private suspend fun copyAac(extractor: MediaExtractor, format: MediaFormat,
                                endUs: Long,spool:ExportAudioSpool): ExportAudioTrack {
        val samples = ArrayList<ExportAudioSample>()
        val scratch = ByteBuffer.allocateDirect(512 * 1024)
        val rate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
            format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        } else 0
        val primingUs = if (AacPriming.ENABLED) AacPriming.declaredDelayUs(format, rate) else 0L
        val limitUs = if (endUs > Long.MAX_VALUE - primingUs) Long.MAX_VALUE else endUs + primingUs
        var firstPtsUs: Long? = null
        while (true) {
            currentCoroutineContext().ensureActive()
            val rawPts = extractor.sampleTime
            if (rawPts == -1L || rawPts >= limitUs) break
            scratch.clear()
            val size = extractor.readSampleData(scratch, 0)
            if (size <= 0) break
            val firstPts = firstPtsUs ?: rawPts.also { firstPtsUs = it }
            val pts = if (AacPriming.ENABLED) {
                AacPriming.compensate(rawPts, primingUs, firstPts)
            } else {
                rawPts
            }
            if (pts != null) {
                val bytes = ByteArray(size)
                scratch.position(0)
                scratch.get(bytes)
                samples += spool.append(bytes, pts,
                    extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC)
                if (samples.size > 150_000) error("Áudio muito longo para exportar")
            }
            extractor.advance()
        }
        require(samples.isNotEmpty()) { "Nenhuma amostra de áudio para exportar" }
        return ExportAudioTrack(format, samples,spool.finish())
    }

    private suspend fun transcodeToAac(extractor: MediaExtractor, inputFormat: MediaFormat,
                                       mime: String, startUs: Long, endUs: Long,
                                       bitrate: Int,spool:ExportAudioSpool, gain: Float = 1f,
                                       fadeInUs: Long = 0L, fadeOutUs: Long = 0L, lengthUs: Long = 0L): ExportAudioTrack {
        val shaped = gain != 1f || fadeInUs > 0L || fadeOutUs > 0L
        val fading = fadeInUs > 0L || fadeOutUs > 0L
        val decoder = MediaCodec.createDecoderByType(mime)
        var encoder: MediaCodec? = null
        var encoderFormat: MediaFormat? = null
        var rate = 0
        var channels = 0
        var encoding = AudioFormat.ENCODING_PCM_16BIT
        val outputSamples = ArrayList<ExportAudioSample>()
        val inInfo = MediaCodec.BufferInfo()
        val encodedInfo = MediaCodec.BufferInfo()
        var decoderDone = false
        var inputDone = false
        var encoderDone = false
        var encoderEosQueued = false
        var lastSampleFrame = 0L
        var primingUs = 0L
        var firstEncodedPtsUs: Long? = null
        var decoderOutputFormat = inputFormat
        try {
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()
            // Decoder output sample rate can differ from the container rate (e.g. HE-AAC).
            fun configureEncoder(output: MediaFormat) {
                if (encoder != null) return
                rate = output.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = output.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                require(channels in 1..2 && rate in 8000..96000) {
                    "Áudio multicanal ou taxa não suportada nesta versão"
                }
                encoding = if (output.containsKey(MediaFormat.KEY_PCM_ENCODING))
                    output.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                require(encoding == AudioFormat.ENCODING_PCM_FLOAT || encoding == AudioFormat.ENCODING_PCM_16BIT) {
                    "Formato PCM não suportado: $encoding"
                }
                val desired = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels)
                desired.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
                desired.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                desired.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
                    configure(desired, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    start()
                }
                primingUs = if (AacPriming.ENABLED)
                    AacPriming.delayUs(encoder?.outputFormat, rate) else 0L
            }
            // Drain AAC output frequently while feeding decoder to avoid codec deadlocks.
            fun drainAac(waitUs: Long = 0L) {
                val enc = encoder ?: return
                while (true) {
                    val index = enc.dequeueOutputBuffer(encodedInfo, waitUs)
                    when {
                        index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            encoderFormat = enc.outputFormat
                            if (AacPriming.ENABLED) {
                                primingUs = AacPriming.delayUs(encoderFormat, rate)
                            }
                        }
                        index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                        index >= 0 -> {
                            if (encodedInfo.size > 0 && encodedInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                val data = enc.getOutputBuffer(index) ?: error("Buffer AAC ausente")
                                data.position(encodedInfo.offset)
                                data.limit(encodedInfo.offset + encodedInfo.size)
                                // The encoder's first output is priming silence: shift it
                                // out so the first audible sample lands on video time 0.
                                val firstPts = firstEncodedPtsUs ?: encodedInfo.presentationTimeUs.also {
                                    firstEncodedPtsUs = it
                                }
                                val pts = if (AacPriming.ENABLED) {
                                    AacPriming.compensate(encodedInfo.presentationTimeUs, primingUs, firstPts)
                                } else {
                                    encodedInfo.presentationTimeUs
                                }
                                if (pts != null) {
                                    val bytes = ByteArray(encodedInfo.size)
                                    data.get(bytes)
                                    outputSamples += spool.append(bytes, pts,
                                        encodedInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                                }
                            }
                            encoderDone = encodedInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            enc.releaseOutputBuffer(index, false)
                            if (encoderDone) return
                        }
                        else -> return
                    }
                }
            }
            var idle = 0
            while (!decoderDone) {
                currentCoroutineContext().ensureActive()
                var progressed = false
                if (!inputDone) {
                    val i = decoder.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = decoder.getInputBuffer(i) ?: error("Entrada PCM ausente")
                        buf.clear()
                        val bytes = extractor.readSampleData(buf, 0)
                        val pts = extractor.sampleTime
                        if (bytes < 0 || pts >= endUs) {
                            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(i, 0, bytes, pts.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                        progressed = true
                    }
                }
                when (val i = decoder.dequeueOutputBuffer(inInfo, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        decoderOutputFormat = decoder.outputFormat
                        configureEncoder(decoderOutputFormat)
                        progressed = true
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (i >= 0) {
                        configureEncoder(decoderOutputFormat)
                        if (inInfo.size > 0) {
                            val src = decoder.getOutputBuffer(i) ?: error("Saída PCM ausente")
                            src.position(inInfo.offset)
                            src.limit(inInfo.offset + inInfo.size)
                            src.order(ByteOrder.LITTLE_ENDIAN)
                            val bytesPerInput = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val frameBytes = channels * bytesPerInput
                            val availableFrames = src.remaining() / frameBytes
                            val alignedStart = (startUs - inInfo.presentationTimeUs).coerceAtLeast(0L)
                            val alignedEnd = (endUs - inInfo.presentationTimeUs).coerceAtLeast(0L)
                            val skip = (alignedStart * rate / 1_000_000L).toInt().coerceIn(0, availableFrames)
                            val until = (alignedEnd * rate / 1_000_000L).toInt().coerceIn(0, availableFrames)
                            val frames = (until - skip).coerceAtLeast(0)
                            src.position(inInfo.offset + skip * frameBytes)
                            var left = frames
                            val enc = requireNotNull(encoder)
                            while (left > 0) {
                                currentCoroutineContext().ensureActive()
                                drainAac()
                                val j = enc.dequeueInputBuffer(10_000)
                                if (j < 0) continue
                                val dst = enc.getInputBuffer(j) ?: error("AAC input ausente")
                                dst.clear()
                                val take = min(left, dst.remaining() / (channels * 2))
                                require(take > 0) { "Buffer AAC insuficiente" }
                                if (encoding == AudioFormat.ENCODING_PCM_16BIT && shaped) {
                                    dst.order(ByteOrder.LITTLE_ENDIAN)
                                    for (f in 0 until take) {
                                        val g = if (!fading) gain else gain * LyricFadeMath.level(
                                            (lastSampleFrame + f) * 1_000_000L / rate, lengthUs, fadeInUs, fadeOutUs)
                                        repeat(channels) {
                                            val value = (src.short * g).coerceIn(-32768f, 32767f)
                                            dst.putShort(value.toInt().toShort())
                                        }
                                    }
                                } else if (encoding == AudioFormat.ENCODING_PCM_16BIT) {
                                    val byteCount = take * channels * 2
                                    val copy = src.duplicate().apply { limit(src.position() + byteCount) }
                                    dst.put(copy)
                                    src.position(src.position() + byteCount)
                                } else {
                                    dst.order(ByteOrder.LITTLE_ENDIAN)
                                    for (f in 0 until take) {
                                        val g = if (!fading) gain else gain * LyricFadeMath.level(
                                            (lastSampleFrame + f) * 1_000_000L / rate, lengthUs, fadeInUs, fadeOutUs)
                                        repeat(channels) {
                                            val value = (src.float * g).coerceIn(-1f, 1f)
                                            dst.putShort((value * 32767f).toInt().toShort())
                                        }
                                    }
                                }
                                val pts = lastSampleFrame * 1_000_000L / rate
                                enc.queueInputBuffer(j, 0, take * channels * 2, pts, 0)
                                lastSampleFrame += take
                                left -= take
                            }
                        }
                        decoderDone = inInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        decoder.releaseOutputBuffer(i, false)
                        progressed = true
                    }
                }
                drainAac()
                idle = if (progressed) 0 else idle + 1
                if (idle > 1500) error("Tempo limite na conversão de áudio")
            }
            val enc = requireNotNull(encoder) { "Falha ao iniciar AAC" }
            while (!encoderEosQueued) {
                currentCoroutineContext().ensureActive()
                drainAac()
                val j = enc.dequeueInputBuffer(10_000)
                if (j >= 0) {
                    enc.queueInputBuffer(j, 0, 0, lastSampleFrame * 1_000_000L / rate,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    encoderEosQueued = true
                }
            }
            var remaining = 300
            while (!encoderDone && remaining-- > 0) {
                currentCoroutineContext().ensureActive()
                drainAac(10_000)
            }
            check(encoderDone) { "Codificador AAC não finalizou" }
            return ExportAudioTrack(
                requireNotNull(encoderFormat) { "Formato AAC indisponível" },
                outputSamples,spool.finish())
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encoder?.stop() }
            runCatching { encoder?.release() }
        }
    }
}

/**
 * AAC encoders delay their output: the first ~2048 samples they emit are
 * silence (priming). MediaMuxer writes no edit list, so players play that
 * silence and the whole track lands late. Measured on the Redmi exports of
 * 14/11: 46.4 ms of leading silence = exactly 2048 samples at 44.1 kHz.
 * We move every encoded frame back by the delay and drop the frames that
 * would start before zero.
 */
internal object AacPriming {
    /** Kill switch: false restores the 0.6.5.1 behaviour. */
    const val ENABLED = true
    /** AAC-LC encoder delay of the Android encoders (Codec2 and OMX). */
    const val DEFAULT_DELAY_SAMPLES = 2048

    fun delayUs(format: MediaFormat?, rate: Int): Long {
        if (rate <= 0) return 0L
        val samples = runCatching {
            if (format != null && format.containsKey("encoder-delay"))
                format.getInteger("encoder-delay") else DEFAULT_DELAY_SAMPLES
        }.getOrDefault(DEFAULT_DELAY_SAMPLES)
        return delayUsForSamples(samples.coerceIn(0, 8192), rate)
    }

    /** Returns the priming delay only when explicitly declared in container/track metadata. */
    fun declaredDelayUs(format: MediaFormat?, rate: Int): Long {
        if (rate <= 0 || format == null) return 0L
        val samples = runCatching {
            if (format.containsKey("encoder-delay")) format.getInteger("encoder-delay") else 0
        }.getOrDefault(0)
        return delayUsForSamples(samples.coerceIn(0, 8192), rate)
    }

    fun delayUsForSamples(samples: Int, rate: Int): Long =
        if (rate <= 0) 0L else samples * 1_000_000L / rate

    /**
     * Adjusts an AAC sample timestamp to remove priming silence without double-shifting
     * codecs/extractors that already emit negative priming timestamps.
     */
    fun compensate(ptsUs: Long, delayUs: Long, firstSamplePtsUs: Long): Long? =
        if (firstSamplePtsUs < 0L) shift(ptsUs, 0L) else shift(ptsUs, delayUs)

    /** New timestamp for an encoded frame, or null when it is pure priming. */
    fun shift(ptsUs: Long, delayUs: Long): Long? {
        val shifted = ptsUs - delayUs
        // 2 ms of slack: encoder timestamps are rounded, frames are ~21-23 ms apart.
        return if (shifted < -2_000L) null else shifted.coerceAtLeast(0L)
    }
}
