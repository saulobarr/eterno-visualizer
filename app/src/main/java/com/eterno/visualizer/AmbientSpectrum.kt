package com.eterno.visualizer

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Music bars that react to the playlist. The audio is analysed once (offline, deterministic)
 * into a spectrum timeline at the video frame rate; preview and export read the same data,
 * so the bars in the MP4 match the preview.
 */
internal class AmbientSpectrumTimeline(val bands: Int, val frames: Int, private val data: ByteArray) {
    init { require(data.size == bands * frames) }
    /** Levels 0..1 of video frame [frame] into [out] (zeros outside the timeline). */
    fun levels(frame: Long, out: FloatArray) {
        if (frame < 0 || frame >= frames) { out.fill(0f); return }
        val base = (frame * bands).toInt()
        for (b in 0 until min(bands, out.size)) out[b] = (data[base + b].toInt() and 255) / 255f
    }

    fun write(f: File) = DataOutputStream(f.outputStream().buffered()).use { o ->
        o.writeInt(MAGIC); o.writeInt(bands); o.writeInt(frames); o.write(data) }

    companion object {
        private const val MAGIC = 0x45535031 // "ESP1"
        fun read(f: File): AmbientSpectrumTimeline? = runCatching {
            DataInputStream(f.inputStream().buffered()).use { i ->
                require(i.readInt() == MAGIC)
                val b = i.readInt(); val n = i.readInt()
                require(b in 1..256 && n in 0..20_000_000)
                val d = ByteArray(b * n); i.readFully(d); AmbientSpectrumTimeline(b, n, d)
            }
        }.getOrNull()
    }
}

/**
 * Streaming analyser: feed 44.1 kHz mono samples, get one row of [bands] levels per
 * video frame (Hann window of 2048, hop = rate / fps). Log-spaced bands 40 Hz–12 kHz,
 * dB scale, fast attack / smooth release like a player visualizer.
 */
internal class AmbientSpectrumAnalyzer(private val rate: Int = 44_100, private val fps: Int = 30, val bands: Int = 48) {
    private val n = 2048
    private val hop = rate.toDouble() / fps
    private val ring = FloatArray(n)
    private var write = 0
    private var filled = 0L
    private var nextFrameAt = hop
    private val re = FloatArray(n); private val im = FloatArray(n)
    private val window = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / (n - 1))).toFloat() }
    private val edges = IntArray(bands + 1).also { e ->
        val lo = 40.0; val hi = min(12_000.0, rate / 2.0 - 1)
        for (i in 0..bands) e[i] = (lo * (hi / lo).pow(i.toDouble() / bands) * n / rate).toInt().coerceIn(1, n / 2 - 1)
        for (i in 1..bands) if (e[i] <= e[i - 1]) e[i] = min(n / 2 - 1, e[i - 1] + 1)
    }
    private val tilt = FloatArray(bands) { b ->
        val centre = (edges[b] + edges[b + 1]) * .5f * rate / n
        (3f * (ln(centre / 1000f) / ln(2f))).coerceIn(-4f, 12f)
    }
    private val smooth = FloatArray(bands)
    private val rows = java.io.ByteArrayOutputStream()
    val frameCount: Int get() = rows.size() / bands

    fun feed(samples: FloatArray, count: Int) {
        for (k in 0 until count) {
            ring[write] = samples[k]; write = (write + 1) % n; filled++
            if (filled >= nextFrameAt) { emitFrame(); nextFrameAt += hop }
        }
    }

    /** Pads silence frames until [frames] rows exist (keeps the timeline as long as the video). */
    fun padTo(frames: Int) { while (frameCount < frames) { for (b in 0 until bands) smooth[b] *= .8f; writeRow() } }

    fun finish(): AmbientSpectrumTimeline = AmbientSpectrumTimeline(bands, frameCount, rows.toByteArray())

    private fun emitFrame() {
        for (i in 0 until n) { re[i] = ring[(write + i) % n] * window[i]; im[i] = 0f }
        AmbientFft.transform(re, im)
        for (b in 0 until bands) {
            var peak = 0f
            for (k in edges[b] until max(edges[b] + 1, edges[b + 1])) { val m = re[k] * re[k] + im[k] * im[k]; if (m > peak) peak = m }
            // magnitude → dB, mapped from about -60 dB (silence) to 0 dB (loud)
            // +3 dB per octave above 1 kHz (and less below): music energy falls with frequency,
            // without this tilt the right half of the bars would sit nearly flat.
            val db = 10f * log10(peak / (n * n / 16f) + 1e-12f) + tilt[b]
            val v = ((db + 60f) / 60f).coerceIn(0f, 1f)
            smooth[b] = if (v > smooth[b]) v else smooth[b] * .82f + v * .18f
        }
        writeRow()
    }

    private fun writeRow() { for (b in 0 until bands) rows.write((smooth[b] * 255f + .5f).toInt().coerceIn(0, 255)) }
}

/** In-place iterative radix-2 FFT (size must be a power of two). */
internal object AmbientFft {
    fun transform(re: FloatArray, im: FloatArray) {
        val n = re.size
        require(n == im.size && n > 0 && (n and (n - 1)) == 0)
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val ar = re[i + k]; val ai = im[i + k]
                    val br = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val bi = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k] = ar + br; im[i + k] = ai + bi
                    re[i + k + len / 2] = ar - br; im[i + k + len / 2] = ai - bi
                    val ncr = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

internal enum class AmbientBarsStyle(val label: String) {
    BARS("Barras"), MIRROR("Espelhadas"), ROUND("Arredondadas"), DOTS("Pontos"), LINE("Linha")
}

/** Geometry of the music bars, pure (unit-tested): rectangle of bar [i] in design pixels. */
internal object AmbientBarsLayout {
    /** Resamples [levels] (48 bands) to [count] bars, symmetric when [mirrored]. */
    fun resample(levels: FloatArray, count: Int, out: FloatArray, sensitivity: Float = 1f) {
        val n = levels.size
        for (i in 0 until count) {
            val pos = if (n <= 1) 0f else i.toFloat() / max(1, count - 1) * (n - 1) * .82f // top bands are mostly silent
            val a = pos.toInt().coerceIn(0, n - 1); val b = min(a + 1, n - 1); val f = pos - a
            val v = if (n == 0) 0f else levels[a] + (levels[b] - levels[a]) * f
            out[i] = (v * sensitivity).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) * .6f + it * .4f }
        }
    }

    /** x of bar [i] and its width, for [count] bars across [x0]..[x1] with a gap ratio. */
    fun slot(i: Int, count: Int, x0: Float, x1: Float, gap: Float = .35f): Pair<Float, Float> {
        val w = (x1 - x0) / max(1, count)
        return (x0 + i * w + w * gap / 2f) to (w * (1f - gap))
    }

    /** Spreads [half] levels (low → high) symmetrically over [n] bars: lows in the centre. */
    fun mirror(src: FloatArray, half: Int, n: Int, out: FloatArray) {
        val centre = (n - 1) / 2f
        for (i in 0 until n) out[i] = src[kotlin.math.abs(i - centre).toInt().coerceIn(0, half - 1)]
    }

    fun dbToUnit(db: Float): Float = ((db + 60f) / 60f).coerceIn(0f, 1f)
}

/** Where the bars get their motion: the real music, or a seamless automatic pattern. */
internal enum class AmbientBarsSource(val label: String) { AUDIO("Música (ao vivo)"), AUTO("Automático") }

/**
 * Automatic bars (no audio): travelling waves plus a soft beat, all with an integer number
 * of cycles per loop, so the loop closes without a seam and the export reuses it.
 */
internal object AmbientBarsAuto {
    const val BANDS = 48

    /** Levels of the [BANDS] bands at loop phase [u] (0..1). */
    fun levels(u: Double, loopSeconds: Int, speed: Float, energy: Float, beat: Float, bpm: Int, seed: Int, out: FloatArray) {
        val loop = loopSeconds.coerceAtLeast(1)
        val c1 = max(1, kotlin.math.round(speed * loop * .35).toInt())
        val c2 = max(1, kotlin.math.round(speed * loop * .6).toInt())
        val c3 = max(1, kotlin.math.round(speed * loop * 1.1).toInt())
        // Beats per loop rounded to an integer: the tempo may differ slightly from [bpm].
        val beats = max(1, kotlin.math.round(loop * bpm.coerceIn(40, 200) / 60.0).toInt())
        val bp = (u * beats) % 1.0
        val pulse = kotlin.math.exp(-bp * 7.0)
        val s = (seed % 1000) * .1234
        for (b in 0 until min(BANDS, out.size)) {
            val x = b / (BANDS - 1.0)
            val env = .55 + .45 * (1 - x).pow(1.3)
            val w = .47 + .22 * sin(2 * PI * (c1 * u + x * 1.3 + s)) +
                .16 * sin(2 * PI * (c2 * u - x * 2.1 + s * 1.7)) +
                .1 * sin(2 * PI * (c3 * u + x * 4.7 + s * 2.3 + sin(7.1 * b + s) * .15))
            val kick = beat * pulse * (1 - x).pow(2.0) * .55
            out[b] = ((env * w * energy + kick) * 1.05).toFloat().coerceIn(0f, 1f)
        }
    }
}
