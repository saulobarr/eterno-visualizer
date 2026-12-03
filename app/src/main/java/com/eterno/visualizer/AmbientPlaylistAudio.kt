package com.eterno.visualizer

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteOrder

/**
 * Builds the export audio of an Ambient playlist: every track decoded in turn,
 * converted to 44.1 kHz stereo, trimmed, gained, faded and encoded to one AAC
 * track spooled on disk. Streaming: only a few codec buffers live in memory,
 * whatever the playlist length.
 */
internal object AmbientPlaylistAudio {
    const val RATE = 44_100
    private const val CHANNELS = 2

    /**
     * Real duration in microseconds (0 when unknown). Metadata durations are estimates and
     * are badly wrong for VBR MP3 without a Xing header (a 1 h file reported as ~40 min cut
     * the founder's export). We walk the compressed samples to the last timestamp instead:
     * no decoding, a second or two even for long files. Falls back to metadata.
     */
    fun durationUs(context: Context, uri: String): Long {
        val scanned = runCatching {
            val ex = MediaExtractor()
            try {
                ex.setDataSource(context, Uri.parse(uri), null)
                val ti = (0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                val fmt = ex.getTrackFormat(ti); ex.selectTrack(ti)
                val rate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44_100
                var last = 0L; var prev = 0L; var frame = 0L
                while (true) {
                    val t = ex.sampleTime; if (t < 0) break
                    if (t > last) { frame = t - prev; prev = t; last = t }
                    if (!ex.advance()) break
                }
                last + frame.coerceIn(0L, 1_000_000L * 1152 / rate.coerceAtLeast(8000) * 4)
            } finally { ex.release() }
        }.getOrDefault(0L)
        if (scanned > 0) return scanned
        return runCatching {
            val r = MediaMetadataRetriever()
            try { r.setDataSource(context, Uri.parse(uri))
                (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
            } finally { r.release() }
        }.getOrDefault(0L)
    }

    /** Spectrum timeline of the playlist (what the music bars show), cached in memory and on disk. */
    suspend fun spectrum(context: Context, tracks: List<AmbientTrack>, gapMs: Int, progress: (Int) -> Unit = {}): AmbientSpectrumTimeline {
        val key = AmbientSpectrumCache.key(tracks, gapMs)
        AmbientSpectrumCache.get(context, key)?.let { return it }
        val analyzer = AmbientSpectrumAnalyzer()
        var mono = FloatArray(8192)
        val total = AmbientPlaylistPlan.totalUs(tracks, gapMs).coerceAtLeast(1L)
        var done = 0L; var reported = 0L
        tracks.forEachIndexed { index, track ->
            decodeTrack(context, track) { pcm, frames ->
                if (mono.size < frames) mono = FloatArray(frames)
                for (k in 0 until frames) mono[k] = (pcm[k * 2] + pcm[k * 2 + 1]) * .5f
                analyzer.feed(mono, frames)
                done += frames.toLong() * 1_000_000L / RATE
                if (done - reported >= 2_000_000L) { reported = done; progress((done * 100 / total).toInt().coerceIn(0, 99)) }
            }
            if (index < tracks.lastIndex && gapMs > 0) {
                val gap = FloatArray(gapMs * RATE / 1000); analyzer.feed(gap, gap.size)
            }
        }
        analyzer.padTo(AmbientBetaExport.framesFor(total).toInt())
        return analyzer.finish().also { AmbientSpectrumCache.put(context, key, it); progress(100) }
    }

    suspend fun build(context: Context, tracks: List<AmbientTrack>, gapMs: Int, bitrate: Int,
                      progress: (Int) -> Unit): ExportAudioTrack {
        require(tracks.isNotEmpty()) { "Playlist vazia" }
        val spool = ExportAudioSpool(File.createTempFile("ambient-mix-", ".spool", context.cacheDir))
        val samples = ArrayList<ExportAudioSample>()
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, RATE, CHANNELS).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32768)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var outFormat: MediaFormat? = null
        val info = MediaCodec.BufferInfo()
        var written = 0L                       // output frames handed to the encoder
        var primingUs = 0L
        var firstPts: Long? = null
        var encoderDone = false
        val total = AmbientPlaylistPlan.totalUs(tracks, gapMs).coerceAtLeast(1L)
        fun drain(wait: Long) {
            while (true) {
                val i = encoder.dequeueOutputBuffer(info, wait)
                when {
                    i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outFormat = encoder.outputFormat
                        if (AacPriming.ENABLED) primingUs = AacPriming.delayUs(outFormat, RATE)
                    }
                    i == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                    i >= 0 -> {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val data = encoder.getOutputBuffer(i) ?: error("Buffer AAC ausente")
                            data.position(info.offset); data.limit(info.offset + info.size)
                            val first = firstPts ?: info.presentationTimeUs.also { firstPts = it }
                            val pts = if (AacPriming.ENABLED) AacPriming.compensate(info.presentationTimeUs, primingUs, first)
                                else info.presentationTimeUs
                            if (pts != null) {
                                val bytes = ByteArray(info.size); data.get(bytes)
                                samples += spool.append(bytes, pts, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                            }
                        }
                        encoderDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        encoder.releaseOutputBuffer(i, false)
                        if (encoderDone) return
                    }
                    else -> return
                }
            }
        }
        /** Queues interleaved stereo floats (gain already applied) as 16-bit PCM. */
        suspend fun feed(pcm: FloatArray, frames: Int) {
            var offset = 0
            while (offset < frames) {
                currentCoroutineContext().ensureActive()
                val idx = encoder.dequeueInputBuffer(10_000)
                if (idx < 0) { drain(0); continue }
                val buf = encoder.getInputBuffer(idx) ?: error("Entrada AAC ausente")
                buf.clear(); buf.order(ByteOrder.LITTLE_ENDIAN)
                val n = minOf(frames - offset, buf.capacity() / (CHANNELS * 2))
                val sb = buf.asShortBuffer()
                for (k in 0 until n * CHANNELS) {
                    val v = (pcm[(offset * CHANNELS) + k] * 32767f).coerceIn(-32768f, 32767f)
                    sb.put(v.toInt().toShort())
                }
                encoder.queueInputBuffer(idx, 0, n * CHANNELS * 2, written * 1_000_000L / RATE, 0)
                written += n; offset += n
                drain(0)
            }
        }
        try {
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()
            val silence = FloatArray(4096 * CHANNELS)
            tracks.forEachIndexed { index, track ->
                decodeTrack(context, track) { pcm, frames -> feed(pcm, frames) }
                if (index < tracks.lastIndex && gapMs > 0) {
                    var left = gapMs.toLong() * RATE / 1000
                    while (left > 0) { val n = minOf(left, 4096L).toInt(); feed(silence, n); left -= n }
                }
                progress(((written * 1_000_000L / RATE) * 100 / total).toInt().coerceIn(0, 99))
            }
            // End of stream.
            while (true) {
                val idx = encoder.dequeueInputBuffer(10_000)
                if (idx >= 0) { encoder.queueInputBuffer(idx, 0, 0, written * 1_000_000L / RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM); break }
                drain(0)
            }
            var idle = 0
            while (!encoderDone) { currentCoroutineContext().ensureActive(); drain(10_000); check(++idle < 3000) { "Encoder AAC não finalizou" } }
            check(samples.isNotEmpty()) { "Playlist sem áudio decodificável" }
            progress(100)
            return ExportAudioTrack(outFormat ?: encoder.outputFormat, samples, spool.finish())
        } catch (t: Throwable) {
            spool.discard(); throw t
        } finally {
            runCatching { encoder.stop() }; encoder.release()
        }
    }

    /** Decodes [track]'s trimmed range and emits 44.1 kHz stereo floats with gain applied. */
    internal suspend fun decodeTrack(context: Context, track: AmbientTrack,
                                    emit: suspend (FloatArray, Int) -> Unit) {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, Uri.parse(track.uri), null)
            val ti = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("\"${track.title}\": arquivo sem áudio")
            val inFormat = extractor.getTrackFormat(ti)
            extractor.selectTrack(ti)
            if (track.startUs > 0) extractor.seekTo(track.startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            // No explicit trim end: read to the real end of file (metadata durations can be short).
            val endUs = if (track.endUs > 0) track.effectiveEndUs else Long.MAX_VALUE
            val decoder = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!)
            val info = MediaCodec.BufferInfo()
            var rate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var resampler = AmbientResampler(rate, RATE)
            var stereo = FloatArray(8192)
            var outFrames = 0L                 // output frames emitted for this track (gain clock)
            var inputDone = false; var done = false
            try {
                decoder.configure(inFormat, null, null, 0); decoder.start()
                while (!done) {
                    currentCoroutineContext().ensureActive()
                    if (!inputDone) {
                        val i = decoder.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buf = decoder.getInputBuffer(i)!!; buf.clear()
                            val n = extractor.readSampleData(buf, 0); val pts = extractor.sampleTime
                            if (n < 0 || pts >= endUs) { decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                            else { decoder.queueInputBuffer(i, 0, n, pts, 0); extractor.advance() }
                        }
                    }
                    val o = decoder.dequeueOutputBuffer(info, 10_000)
                    when {
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val f = decoder.outputFormat
                            rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                            require(channels in 1..8) { "Canais de áudio não suportados" }
                            resampler = AmbientResampler(rate, RATE)
                        }
                        o >= 0 -> {
                            val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            if (info.size > 0) {
                                val buf = decoder.getOutputBuffer(o)!!
                                buf.position(info.offset); buf.limit(info.offset + info.size); buf.order(ByteOrder.LITTLE_ENDIAN)
                                val bytesPerSample = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                                val frames = info.size / (bytesPerSample * channels)
                                // Skip decoded frames before the trim start (seek lands on a sync point).
                                val ptsUs = info.presentationTimeUs
                                val skip = if (ptsUs < track.startUs) ((track.startUs - ptsUs) * rate / 1_000_000L).toInt().coerceIn(0, frames) else 0
                                val keep = if (ptsUs >= endUs) 0 else {
                                    val untilEnd = if (endUs == Long.MAX_VALUE) Long.MAX_VALUE else (endUs - ptsUs) * rate / 1_000_000L
                                    (minOf(frames.toLong(), untilEnd) - skip).toInt().coerceAtLeast(0)
                                }
                                if (stereo.size < keep * 2) stereo = FloatArray(keep * 2)
                                val fb = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) buf.asFloatBuffer() else null
                                val sb = if (fb == null) buf.asShortBuffer() else null
                                for (k in 0 until keep) {
                                    val base = (skip + k) * channels
                                    fun s(c: Int): Float = if (fb != null) fb.get(base + c) else sb!!.get(base + c) / 32768f
                                    val l = s(0); val r = if (channels > 1) s(1) else l
                                    stereo[k * 2] = l; stereo[k * 2 + 1] = r
                                }
                                val n = resampler.process(stereo, keep)
                                val out = resampler.output
                                for (k in 0 until n) {
                                    val g = AmbientGain.at(track, (outFrames + k) * 1_000_000L / RATE)
                                    out[k * 2] *= g; out[k * 2 + 1] *= g
                                }
                                outFrames += n
                                if (n > 0) emit(out, n)
                            }
                            decoder.releaseOutputBuffer(o, false)
                            if (eos) done = true
                        }
                    }
                }
            } finally { runCatching { decoder.stop() }; decoder.release() }
        } finally { extractor.release() }
    }
}

/**
 * Low-resolution waveform for navigation. Instead of decoding a whole (possibly
 * hour-long) file, it seeks to [buckets] evenly spaced points and measures the
 * peak of one decoded buffer at each. Memory is O(buckets).
 */
internal object AmbientWaveform {
    private val cache = object : LinkedHashMap<String, FloatArray>(16, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?) = size > 24
    }

    suspend fun peaks(context: Context, uri: String, buckets: Int = 600): FloatArray {
        synchronized(cache) { cache[uri]?.let { return it } }
        val out = FloatArray(buckets)
        val ex = MediaExtractor()
        try {
            ex.setDataSource(context, Uri.parse(uri), null)
            val ti = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return out
            val fmt = ex.getTrackFormat(ti); ex.selectTrack(ti)
            val dur = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else AmbientPlaylistAudio.durationUs(context, uri)
            if (dur <= 0) return out
            val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            val info = MediaCodec.BufferInfo()
            try {
                dec.configure(fmt, null, null, 0); dec.start()
                var encoding = AudioFormat.ENCODING_PCM_16BIT
                for (b in 0 until buckets) {
                    currentCoroutineContext().ensureActive()
                    ex.seekTo(dur * b / buckets, MediaExtractor.SEEK_TO_CLOSEST_SYNC); dec.flush()
                    var got = false; var tries = 0
                    while (!got && tries++ < 40) {
                        val i = dec.dequeueInputBuffer(5_000)
                        if (i >= 0) { val buf = dec.getInputBuffer(i)!!; buf.clear()
                            val n = ex.readSampleData(buf, 0)
                            if (n < 0) dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            else { dec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() } }
                        val o = dec.dequeueOutputBuffer(info, 5_000)
                        if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                            val f = dec.outputFormat
                            encoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) f.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                        } else if (o >= 0) {
                            if (info.size > 0) {
                                val buf = dec.getOutputBuffer(o)!!; buf.position(info.offset); buf.limit(info.offset + info.size); buf.order(ByteOrder.LITTLE_ENDIAN)
                                var peak = 0f
                                if (encoding == AudioFormat.ENCODING_PCM_FLOAT) { val fb = buf.asFloatBuffer(); while (fb.hasRemaining()) peak = maxOf(peak, kotlin.math.abs(fb.get())) }
                                else { val sb = buf.asShortBuffer(); while (sb.hasRemaining()) peak = maxOf(peak, kotlin.math.abs(sb.get() / 32768f)) }
                                out[b] = peak.coerceIn(0f, 1f); got = true
                            }
                            dec.releaseOutputBuffer(o, false)
                        }
                    }
                }
            } finally { runCatching { dec.stop() }; dec.release() }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
        } finally { ex.release() }
        synchronized(cache) { cache[uri] = out }
        return out
    }
}

/** Spectrum timelines by playlist content (files, trims, gains, gap): memory + disk. */
internal object AmbientSpectrumCache {
    private val memory = object : LinkedHashMap<String, AmbientSpectrumTimeline>(4, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, AmbientSpectrumTimeline>?) = size > 2
    }
    fun key(tracks: List<AmbientTrack>, gapMs: Int): String {
        val raw = tracks.joinToString("|") { "${it.uri}#${it.startUs}-${it.endUs}-${it.volume}-${it.fadeInMs}-${it.fadeOutMs}" } + "|gap=$gapMs|v2"
        return java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }
    private fun file(context: Context, key: String) = File(File(context.cacheDir, "ambient_spectrum").apply { mkdirs() }, "$key.bin")
    @Synchronized fun get(context: Context, key: String): AmbientSpectrumTimeline? =
        memory[key] ?: AmbientSpectrumTimeline.read(file(context, key))?.also { memory[key] = it }
    @Synchronized fun put(context: Context, key: String, t: AmbientSpectrumTimeline) {
        memory[key] = t; runCatching { t.write(file(context, key)) }
    }
}
