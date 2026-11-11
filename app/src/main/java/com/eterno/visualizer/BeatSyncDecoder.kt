package com.eterno.visualizer

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.ByteOrder

/** Decode a selected local file into mono PCM and analyze it off the playback thread. */
internal object BeatSyncDecoder {
    suspend fun analyze(context: Context, uri: Uri, onProgress: (Float) -> Unit): BeatSyncTimeline {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var track = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    track = i
                    trackFormat = f
                    break
                }
            }
            require(track >= 0) { "Nenhuma faixa de áudio decodificável" }
            val format = requireNotNull(trackFormat)
            val mime = requireNotNull(format.getString(MediaFormat.KEY_MIME))
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            extractor.selectTrack(track)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var outputFormat = format
            var analyzer: BeatSyncAnalyzer? = null
            var totalOutputBuffers = 0
            var firstPts = 0L
            val decodeBuffer = FloatArray(16384)
            while (!outputDone) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val index = decoder.dequeueInputBuffer(10_000L)
                    if (index >= 0) {
                        val input = decoder.getInputBuffer(index) ?: error("Buffer de entrada indisponível")
                        input.clear()
                        val bytes = extractor.readSampleData(input, 0)
                        if (bytes < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(index, 0, bytes, extractor.sampleTime.coerceAtLeast(0L), 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, 10_000L)
                when (outIndex) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> outputFormat = decoder.outputFormat
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (outIndex >= 0) {
                        if (info.size > 0) {
                            val buffer = decoder.getOutputBuffer(outIndex) ?: error("Buffer PCM indisponível")
                            buffer.position(info.offset)
                            buffer.limit(info.offset + info.size)
                            buffer.order(ByteOrder.LITTLE_ENDIAN)
                            val rate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            val channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            val pcmEncoding = if (outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING))
                                outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                            require(pcmEncoding == AudioFormat.ENCODING_PCM_16BIT || pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                "PCM não suportado: $pcmEncoding"
                            }
                            if (analyzer == null) {
                                firstPts = info.presentationTimeUs.coerceAtLeast(0L)
                                analyzer = BeatSyncAnalyzer(rate, firstPts)
                            }
                            val bytesPerValue = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                            val sampleFrames = buffer.remaining() / (bytesPerValue * channels)
                            var offset = 0
                            while (offset < sampleFrames) {
                                val count = minOf(decodeBuffer.size, sampleFrames - offset)
                                for (i in 0 until count) {
                                    var sum = 0f
                                    repeat(channels) {
                                        val sample = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT)
                                            buffer.float else buffer.short / 32768f
                                        sum += sample
                                    }
                                    decodeBuffer[i] = sum / channels
                                }
                                analyzer.accept(decodeBuffer, count)
                                offset += count
                            }
                            totalOutputBuffers++
                            if (totalOutputBuffers % 16 == 0 && durationUs > 0L) {
                                onProgress((info.presentationTimeUs.toDouble() / durationUs).toFloat().coerceIn(0f, 1f))
                            }
                        }
                        outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        decoder.releaseOutputBuffer(outIndex, false)
                    }
                }
            }
            onProgress(1f)
            return requireNotNull(analyzer) { "Não foi possível decodificar amostras PCM" }.finish()
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}
