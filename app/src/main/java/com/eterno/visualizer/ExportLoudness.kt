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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/**
 * Integrated loudness after ITU-R BS.1770-4 (K-weighting, 400 ms blocks with 75 % overlap,
 * -70 LUFS absolute gate, -10 LU relative gate) plus the sample peak. Fed interleaved
 * float frames (-1..1); 1 or 2 channels, each weighted 1.
 */
internal class LoudnessMeter(private val rate: Int, private val channels: Int) {
    private val f = KWeighting(rate)
    // Filter state per channel: two biquads, two delays each.
    private val s = Array(channels) { DoubleArray(4) }
    private val sub = (rate / 10).coerceAtLeast(1)   // 100 ms
    private var subSum = 0.0
    private var subCount = 0
    private val subs = ArrayList<Double>()            // mean square (summed over channels) per 100 ms
    var peak = 0f
        private set

    fun add(frames: FloatArray, count: Int) {
        var k = 0
        for (n in 0 until count) {
            var e = 0.0
            for (c in 0 until channels) {
                val x = frames[k++].toDouble()
                val a = abs(x).toFloat()
                if (a > peak) peak = a
                val st = s[c]
                // Stage 1: high shelf (direct form II transposed).
                val y1 = f.b0 * x + st[0]
                st[0] = f.b1 * x - f.a1 * y1 + st[1]
                st[1] = f.b2 * x - f.a2 * y1
                // Stage 2: high pass.
                val y2 = y1 + st[2]
                st[2] = -2.0 * y1 - f.c1 * y2 + st[3]
                st[3] = y1 - f.c2 * y2
                e += y2 * y2
            }
            subSum += e
            if (++subCount == sub) {
                subs += subSum / sub
                subSum = 0.0; subCount = 0
            }
        }
    }

    /** Integrated loudness in LUFS; -inf when nothing passes the gates (silence, < 400 ms). */
    fun integrated(): Double {
        if (subs.size < 4) return Double.NEGATIVE_INFINITY
        val blocks = DoubleArray(subs.size - 3) { (subs[it] + subs[it + 1] + subs[it + 2] + subs[it + 3]) / 4.0 }
        fun lufs(z: Double) = -0.691 + 10.0 * log10(z)
        val abs = blocks.filter { it > 0.0 && lufs(it) > ABS_GATE }
        if (abs.isEmpty()) return Double.NEGATIVE_INFINITY
        val rel = lufs(abs.average()) - 10.0
        val kept = abs.filter { lufs(it) > rel }
        return if (kept.isEmpty()) Double.NEGATIVE_INFINITY else lufs(kept.average())
    }

    companion object { const val ABS_GATE = -70.0 }
}

/** BS.1770 K-weighting coefficients for any sample rate (the pre-filter and the RLB high pass). */
internal class KWeighting(rate: Int) {
    val b0: Double; val b1: Double; val b2: Double; val a1: Double; val a2: Double
    val c1: Double; val c2: Double

    init {
        val fs = rate.toDouble()
        var k = tan(PI * 1681.974450955533 / fs)
        val vh = Math.pow(10.0, 3.999843853973347 / 20.0)
        val vb = Math.pow(vh, 0.4996667741545416)
        var q = 0.7071752369554196
        val a0 = 1.0 + k / q + k * k
        b0 = (vh + vb * k / q + k * k) / a0
        b1 = 2.0 * (k * k - vh) / a0
        b2 = (vh - vb * k / q + k * k) / a0
        a1 = 2.0 * (k * k - 1.0) / a0
        a2 = (1.0 - k / q + k * k) / a0
        k = tan(PI * 38.13547087602444 / fs)
        q = 0.5003270373238773
        val d = 1.0 + k / q + k * k
        c1 = 2.0 * (k * k - 1.0) / d
        c2 = (1.0 - k / q + k * k) / d
    }
}

/**
 * 1.55.0: optional loudness for YouTube. YouTube plays music at about -14 LUFS: a louder
 * master is turned down there, a quieter one stays quiet. With this on, the export measures
 * the exported stretch and sets one gain for it: down to -14 LUFS, or up as far as the
 * peaks allow (they stay at -1 dBFS or lower; nothing is compressed or clipped).
 */
internal object ExportLoudness {
    const val TARGET_LUFS = -14.0
    const val PEAK_CEILING_DB = -1.0
    const val MAX_BOOST_DB = 12.0
    const val MAX_CUT_DB = -20.0
    private const val PREFS = "eterno_export_audio_v1"
    private const val KEY = "loudness_youtube"

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
    }

    /** Gain in dB for a stretch measured at [lufs] with sample peak [peak] (0..1). */
    fun gainDb(lufs: Double, peak: Float): Double {
        if (!lufs.isFinite() || !(peak > 0f)) return 0.0
        val peakDb = 20.0 * log10(peak.toDouble())
        val wanted = (TARGET_LUFS - lufs).coerceIn(MAX_CUT_DB, MAX_BOOST_DB)
        return min(wanted, PEAK_CEILING_DB - peakDb).coerceAtLeast(MAX_CUT_DB)
    }

    fun linear(db: Double): Float = Math.pow(10.0, db / 20.0).toFloat()

    /** Decodes [startUs, endUs) of [uri] and measures it. Returns (LUFS, sample peak). */
    suspend fun measure(context: Context, uri: Uri, startUs: Long, endUs: Long): Pair<Double, Float> {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull { i ->
                extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("Não foi encontrada uma faixa de áudio")
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val dec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            decoder = dec
            dec.configure(format, null, null, 0)
            dec.start()
            val info = MediaCodec.BufferInfo()
            var meter: LoudnessMeter? = null
            var rate = 0; var channels = 0; var float = false
            var buf = FloatArray(0)
            var inputDone = false
            var done = false
            var idle = 0
            while (!done) {
                currentCoroutineContext().ensureActive()
                var progressed = false
                if (!inputDone) {
                    val i = dec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val input = requireNotNull(dec.getInputBuffer(i))
                        val bytes = extractor.readSampleData(input, 0)
                        val pts = extractor.sampleTime
                        if (bytes < 0 || pts >= endUs) {
                            dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(i, 0, bytes, pts.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                        progressed = true
                    }
                }
                val o = dec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    progressed = true
                } else if (o >= 0) {
                    if (meter == null) {
                        val f = dec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        require(channels in 1..2) { "Áudio multicanal não suportado" }
                        float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        meter = LoudnessMeter(rate, channels)
                    }
                    if (info.size > 0) {
                        val src = requireNotNull(dec.getOutputBuffer(o))
                        src.position(info.offset); src.limit(info.offset + info.size)
                        src.order(ByteOrder.LITTLE_ENDIAN)
                        val frameBytes = channels * (if (float) 4 else 2)
                        val frames = src.remaining() / frameBytes
                        // Only the exported stretch counts.
                        val skip = ((startUs - info.presentationTimeUs).coerceAtLeast(0L) * rate / 1_000_000L)
                            .toInt().coerceIn(0, frames)
                        val until = ((endUs - info.presentationTimeUs).coerceAtLeast(0L) * rate / 1_000_000L)
                            .toInt().coerceIn(0, frames)
                        val n = max(0, until - skip)
                        if (n > 0) {
                            if (buf.size < n * channels) buf = FloatArray(n * channels)
                            src.position(info.offset + skip * frameBytes)
                            for (k in 0 until n * channels)
                                buf[k] = if (float) src.float else src.short / 32768f
                            meter.add(buf, n)
                        }
                    }
                    done = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    dec.releaseOutputBuffer(o, false)
                    progressed = true
                }
                idle = if (progressed) 0 else idle + 1
                if (idle > 1500) error("Tempo limite ao medir o áudio")
            }
            val m = meter ?: return Double.NEGATIVE_INFINITY to 0f
            return m.integrated() to m.peak
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            extractor.release()
        }
    }
}
