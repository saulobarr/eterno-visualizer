package com.eterno.visualizer

import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Block 27 (1.27.0): the song's musical key, estimated once per analysis.
 *
 * A 12-bin chroma is summed over the whole song from the analyser's own 2048-point
 * FFT (no extra transform), then correlated with the Krumhansl-Kessler major and
 * minor key profiles rotated to the 12 roots. The best of the 24 wins when it is
 * clearly ahead; otherwise the key is unknown (-1) and the tag shows only the BPM.
 *
 * Key index: 0..11 = C..B major, 12..23 = C..B minor.
 */
internal class ChromaAccumulator(sampleRate: Int, fftSize: Int) {
    val chroma = DoubleArray(12)
    private val first: Int
    private val pitch: IntArray

    init {
        // 110 Hz .. 4.2 kHz: below, one FFT bin (~21.5 Hz at 44.1 kHz) spans several
        // semitones; above, harmonics and cymbals blur the pitch classes.
        val k0 = maxOf(1, (110.0 * fftSize / sampleRate).toInt())
        val k1 = minOf(fftSize / 2 - 1, (4200.0 * fftSize / sampleRate).toInt())
        first = k0
        pitch = IntArray(maxOf(0, k1 - k0 + 1)) { i ->
            val f = (k0 + i).toDouble() * sampleRate / fftSize
            // MIDI note: 69 = A4 (440 Hz); pitch class 0 = C.
            Math.floorMod((69.0 + 12.0 * ln(f / 440.0) / ln(2.0)).roundToInt(), 12)
        }
    }

    /** Adds one frame from the FFT output (real and imaginary parts, in place). */
    fun add(re: FloatArray, im: FloatArray) {
        var total = 0.0
        for (i in pitch.indices) {
            val k = first + i
            total += sqrt((re[k] * re[k] + im[k] * im[k]).toDouble())
        }
        if (total <= 1e-9) return
        // Each frame counts by its shape, not its loudness, so a loud drop does not
        // outvote the rest of the song; near-silent frames are skipped above.
        for (i in pitch.indices) {
            val k = first + i
            chroma[pitch[i]] += sqrt((re[k] * re[k] + im[k] * im[k]).toDouble()) / total
        }
    }
}

internal object MusicalKey {
    const val UNKNOWN = -1

    private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    /** Smallest correlation lead of the best key over the runner-up to report it. */
    const val MIN_LEAD = .015

    private val SHARP = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val FLAT = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    private val SOLFEGE = arrayOf("Dó", "Dó#", "Ré", "Ré#", "Mi", "Fá", "Fá#", "Sol", "Sol#", "Lá", "Lá#", "Si")

    /** Best key for [chroma] (12 sums, C first), or [UNKNOWN] when it is not clear. */
    fun detect(chroma: DoubleArray): Int {
        if (chroma.size != 12 || chroma.sum() <= 1e-9) return UNKNOWN
        var best = UNKNOWN
        var bestR = -2.0
        var second = -2.0
        for (key in 0 until 24) {
            val profile = if (key < 12) MAJOR else MINOR
            val r = correlation(chroma, profile, key % 12)
            if (r > bestR) { second = bestR; bestR = r; best = key }
            else if (r > second) second = r
        }
        return if (bestR > 0.0 && bestR - second >= MIN_LEAD) best else UNKNOWN
    }

    /** Pearson correlation of [x] with [profile] rotated so its tonic sits on [root]. */
    private fun correlation(x: DoubleArray, profile: DoubleArray, root: Int): Double {
        val mx = x.average()
        val mp = profile.average()
        var num = 0.0
        var dx = 0.0
        var dp = 0.0
        for (i in 0 until 12) {
            val a = x[i] - mx
            val b = profile[Math.floorMod(i - root, 12)] - mp
            num += a * b; dx += a * a; dp += b * b
        }
        return if (dx <= 0.0 || dp <= 0.0) 0.0 else num / sqrt(dx * dp)
    }

    /** Name in the chosen notation, or "" for [UNKNOWN]. */
    fun name(key: Int, notation: KeyNotation): String {
        if (key !in 0 until 24) return ""
        val root = key % 12
        val minor = key >= 12
        return when (notation) {
            // Minor keys read better with sharps (F#m); major keys with flats (Bb, Eb).
            KeyNotation.LETTERS -> if (minor) SHARP[root] + "m" else FLAT[root]
            KeyNotation.SOLFEGE -> SOLFEGE[root] + if (minor) " menor" else " maior"
            KeyNotation.CAMELOT -> camelot(key)
        }
    }

    /**
     * Camelot wheel code used by DJs: C major = 8B, A minor = 8A, and each fifth up
     * (+7 semitones) is one step on the wheel.
     */
    fun camelot(key: Int): String {
        if (key !in 0 until 24) return ""
        val root = key % 12
        return if (key < 12) "${Math.floorMod(7 * root + 7, 12) + 1}B"
        else "${Math.floorMod(7 * root + 4, 12) + 1}A"
    }
}

/** How the key tag spells the key. */
enum class KeyNotation(val label: String) {
    LETTERS("Letras (Am)"), SOLFEGE("Dó Ré Mi"), CAMELOT("Camelot (8A)")
}
