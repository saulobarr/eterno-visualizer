package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Analisador 3.2 — direct signal ("som direto").
 *
 * The kick list answers "when"; this answers "how much, right now". Four bands are
 * band-filtered in the time domain at the full sample rate and followed by a peak
 * envelope (instant attack), so an attack is never smeared by an FFT window. Each
 * analysis frame stores the loudest envelope within ±half a hop of its centre.
 * Values are linear amplitude against the track's own loud level (like a
 * spectrum bar), so a kick over a held 808 still stands out.
 */
enum class PunchBand(val label: String, val subtitle: String) {
    KICK("Kick", "40–120 Hz: o golpe do bumbo"),
    BASS("Grave", "30–250 Hz: kick e 808 juntos"),
    MID("Médio", "250 Hz–2,5 kHz: caixa, vocal, synth"),
    FULL("Tudo", "O volume da música inteira")
}

/** RBJ biquad, direct form I. One per filter stage; no allocation per sample. */
internal class Biquad private constructor(
    private val b0: Float, private val b1: Float, private val b2: Float,
    private val a1: Float, private val a2: Float
) {
    private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f

    fun step(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    companion object {
        private const val Q = 0.70710677f

        fun lowPass(hz: Float, rate: Int): Biquad {
            val w = 2.0 * PI * hz / rate
            val alpha = sin(w) / (2.0 * Q)
            val c = cos(w)
            val a0 = 1.0 + alpha
            return Biquad(((1 - c) / 2 / a0).toFloat(), ((1 - c) / a0).toFloat(), ((1 - c) / 2 / a0).toFloat(),
                (-2 * c / a0).toFloat(), ((1 - alpha) / a0).toFloat())
        }

        fun highPass(hz: Float, rate: Int): Biquad {
            val w = 2.0 * PI * hz / rate
            val alpha = sin(w) / (2.0 * Q)
            val c = cos(w)
            val a0 = 1.0 + alpha
            return Biquad(((1 + c) / 2 / a0).toFloat(), (-(1 + c) / a0).toFloat(), ((1 + c) / 2 / a0).toFloat(),
                (-2 * c / a0).toFloat(), ((1 - alpha) / a0).toFloat())
        }
    }
}

/**
 * Per-sample band envelopes for [BeatSyncAnalyzer]. Call [accept] for every sample
 * and [frame] when an analysis frame is centred [lagSamples] behind the newest one.
 */
internal class PunchTracker(private val sampleRate: Int) {
    private val stages: Array<Array<Biquad>> = arrayOf(
        // Kick: 4th-order low-pass at 120 Hz over a 35 Hz rumble cut.
        arrayOf(Biquad.highPass(35f, sampleRate), Biquad.lowPass(120f, sampleRate), Biquad.lowPass(120f, sampleRate)),
        arrayOf(Biquad.highPass(30f, sampleRate), Biquad.lowPass(250f, sampleRate), Biquad.lowPass(250f, sampleRate)),
        arrayOf(Biquad.highPass(250f, sampleRate), Biquad.highPass(250f, sampleRate), Biquad.lowPass(2500f, sampleRate)),
        arrayOf(Biquad.highPass(30f, sampleRate))
    )
    /** Envelope release per band: long enough to ride over one cycle of the band's lowest note. */
    private val decay = floatArrayOf(.045f, .045f, .020f, .020f).map { exp(-1.0 / (it * sampleRate)).toFloat() }.toFloatArray()
    private val env = FloatArray(BANDS)
    private val ring = Array(BANDS) { FloatArray(RING) }
    private var count = 0L

    fun accept(sample: Float) {
        val slot = (count % RING).toInt()
        for (b in 0 until BANDS) {
            var y = sample
            for (s in stages[b]) y = s.step(y)
            val a = abs(y)
            env[b] = if (a > env[b]) a else env[b] * decay[b]
            ring[b][slot] = env[b]
        }
        count++
    }

    /** Loudest envelope of each band within ±[halfWidth] samples of [centre] (absolute sample index). */
    fun frame(centre: Long, halfWidth: Int, out: FloatArray) {
        val from = max(0L, max(centre - halfWidth, count - RING))
        val to = min(count - 1, centre + halfWidth)
        for (b in 0 until BANDS) {
            var m = 0f
            var i = from
            while (i <= to) { m = max(m, ring[b][(i % RING).toInt()]); i++ }
            out[b] = m
        }
    }

    companion object {
        const val BANDS = 4
        const val RING = 4096
    }
}

internal object AudioPunchLevels {
    /**
     * 8-bit linear levels, frame-major ([frame * BANDS + band]). Each band is scaled
     * to its own 99.5th percentile of the music (silence excluded), so a quiet master
     * still reaches the top and one clipped peak does not flatten everything else.
     */
    fun encode(frames: List<FloatArray>): ByteArray {
        val n = frames.size
        val bands = PunchTracker.BANDS
        val out = ByteArray(n * bands)
        if (n == 0) return out
        for (b in 0 until bands) {
            val stride = max(1, n / 4000)
            val sample = ArrayList<Float>()
            var i = 0
            var peak = 0f
            while (i < n) { peak = max(peak, frames[i][b]); i += stride }
            i = 0
            // Ignore near-silence (intro, gaps) so it does not drag the percentile down.
            while (i < n) { val v = frames[i][b]; if (v > peak * .01f) sample.add(v); i += stride }
            if (sample.isEmpty()) continue
            sample.sort()
            val ceil = sample[((sample.size - 1) * .995f).toInt()].coerceAtLeast(1e-6f)
            for (f in 0 until n) out[f * bands + b] = ((frames[f][b] / ceil).coerceIn(0f, 1f) * 255f + .5f).toInt().toByte()
        }
        return out
    }
}

/**
 * The direct signal at any media time, for the renderer. Pure function of the
 * analysed timeline and the time asked: preview and MP4 read the same value.
 *
 * Two readings of each band are blended by [level]'s `hit` amount:
 *  - level: the band's loudness as it is, like a spectrum bar (a held 808 stays up);
 *  - hit: the rise over the loudest of the 2..5 frames before (~23-58 ms), so every
 *    new attack jumps out even over a held bass note, and the 808's own ripple
 *    (about one cycle in that span) does not.
 * Then a peak hold with instant attack and the chosen release.
 */
internal class PunchSignal(private val timesUs: LongArray, punch: ByteArray) {
    private val n = timesUs.size
    private val values = Array(PunchTracker.BANDS) { b ->
        FloatArray(n) { f -> (punch[f * PunchTracker.BANDS + b].toInt() and 0xff) / 255f }
    }
    private val hits = Array(PunchTracker.BANDS) { b -> hitCurve(values[b]) }

    val available: Boolean get() = n > 1

    fun level(band: PunchBand, timeUs: Long, releaseSec: Float, hit: Float): Float {
        if (n < 2) return 0f
        val v = values[band.ordinal]
        val h = hits[band.ordinal]
        val k = hit.coerceIn(0f, 1f)
        val rel = releaseSec.coerceIn(.02f, 2f)
        val idx = floorIndex(timeUs)
        if (idx < 0) return 0f
        fun shaped(i: Int) = v[i] + (h[i] - v[i]) * k
        var out = 0f
        // Rising edge between two frames follows the attack at once (no frame of lag).
        if (idx + 1 < n) {
            val a = timesUs[idx]; val b = timesUs[idx + 1]
            val t = if (b > a) ((timeUs - a).toFloat() / (b - a)).coerceIn(0f, 1f) else 0f
            val s0 = shaped(idx); val s1 = shaped(idx + 1)
            if (s1 > s0) out = s0 + (s1 - s0) * t
        }
        val horizonUs = (rel * 5f * 1_000_000f).toLong()
        var i = idx
        var steps = 0
        while (i >= 0 && steps < MAX_STEPS) {
            val age = timeUs - timesUs[i]
            if (age > horizonUs) break
            val held = shaped(i) * exp(-(age / 1_000_000f) / rel)
            if (held > out) out = held
            i--; steps++
        }
        return out.coerceIn(0f, 1f)
    }

    /**
     * Block 85: discrete attacks of the direct signal, for consumers that need
     * one exact moment per hit (the shake). No beat guessing: a hit is a real
     * rise of the sound that already arrived, timed at the first frame of
     * that rise — never snapped to a grid, predicted or shifted.
     *
     * Block 84 timed hits off the shaped LEVEL. That broke after a drop
     * (founder video, Foretoken Slowed): once kick + held 808 saturate the
     * band, the level never falls back under the gate, so every ripple of
     * the sustained bass was a "rising edge" and the shake retriggered at
     * the refractory limit (~130 ms, twice the beat), half of them between
     * beats. Measured on that video: ~63 shake hits in the drop against
     * ~35 real beats, while the continuous lines stayed right.
     *
     * Now the evidence is attack FLUX — how fast the envelope rises frame
     * to frame — peak-picked with prominence, like the bars themselves
     * react. A held 808 has level but no flux, so it cannot retrigger;
     * only a new transient can. For the FULL ("Tudo") band every band's
     * flux gets an equal voice (each scaled to its own typical attack),
     * because in phonk/funk the beat transient often lives in the cowbell
     * (mid) while the bass band is saturated. Two attacks closer than the
     * refractory keep the dominant one at its own real time.
     * Returns (timesUs, gains 0..1), sorted.
     */
    fun attackHits(band: PunchBand, hit: Float, gate: Float): Pair<LongArray, FloatArray> {
        if (n < 2) return LongArray(0) to FloatArray(0)
        val (flux, rawFlux) = attackFlux(band)
        // Symmetric 3-frame smoothing: tames one-frame ripple, shifts nothing.
        val s = FloatArray(n)
        for (i in 0 until n) {
            val a = if (i > 0) flux[i - 1] else flux[i]
            val b = if (i + 1 < n) flux[i + 1] else flux[i]
            s[i] = .25f * a + .5f * flux[i] + .25f * b
        }
        val k = hit.coerceIn(0f, 1f)
        val g = gate.coerceIn(.02f, .9f)
        val factor = 1.2f - .6f * k
        val floor = (.16f + g * .75f) * factor
        val prominence = (.12f + g * .5f) * factor
        val window = 16 // ~186 ms each side at the 11.6 ms hop
        val candIdx = ArrayList<Int>()
        val candVal = ArrayList<Float>()
        for (i in 0 until n) {
            val peak = s[i]
            if (peak < floor) continue
            var localMax = true
            for (j in max(0, i - 2)..min(n - 1, i + 2)) if (s[j] > peak) { localMax = false; break }
            if (!localMax) continue
            var leftMin = peak
            for (j in max(0, i - window)..i) leftMin = min(leftMin, s[j])
            var rightMin = peak
            for (j in i..min(n - 1, i + window)) rightMin = min(rightMin, s[j])
            if (peak - max(leftMin, rightMin) < prominence) continue
            // Absolute rise floor: pure ripple of a held note, scaled up by
            // its own percentile, must not read as an attack.
            var raw = 0f
            for (j in max(0, i - 1)..min(n - 1, i + 1)) raw = max(raw, rawFlux[j])
            if (raw < .015f + g * .05f) continue
            candIdx += i; candVal += peak
        }
        // Dominant attack wins inside the refractory, at its own real time.
        val order = candIdx.indices.sortedByDescending { candVal[it] }
        val kept = ArrayList<Int>()
        for (o in order) {
            val i = candIdx[o]
            var clear = true
            for (j in kept) if (abs(timesUs[i] - timesUs[j]) < REFRACTORY_US) { clear = false; break }
            if (clear) kept += i
        }
        kept.sort()
        val times = LongArray(kept.size)
        val gains = FloatArray(kept.size)
        for ((idx, peak) in kept.withIndex()) {
            // Time = first frame of the rise, not the flux peak after it.
            var start = peak
            while (start > 0 && peak - start < 3 && s[start - 1] > .35f * s[peak]) start--
            times[idx] = timesUs[start]
            gains[idx] = (.35f + .65f * s[peak]).coerceIn(0f, 1f)
        }
        return times to gains
    }

    /**
     * Block 88: native live analyzer, upgraded in the Teste Sync lab from
     * studying the founder's ten tracks (phonk/funk/slowed/hardtekk).
     * What those tracks taught, generally — no per-track tuning:
     *  - the sub/kick bands carry 50–90% of the energy and saturate
     *    (bass over half scale 18–59% of the time), so level alone and
     *    equal-voice max-flux retrigger on 808 ripple and hats;
     *  - the beat transient often lives in the mid (cowbell) while the
     *    bass is saturated, and some tracks have no real kick at all;
     *  - slowed attacks rise over several frames, not one;
     *  - energy jumps at transitions/drops, so a fixed floor is wrong
     *    in both directions (misses the quiet intro, doubles the drop).
     * So: weighted multi-band evidence (kick/bass lead, mid corroborates
     * or carries, full only whispers so hats alone never shake),
     * multi-scale rise (1 and 3 frames), a local adaptive threshold
     * from the surrounding ±0.75 s, saturation/hat suppression, and the
     * dominant attack inside 140 ms at its own real time. Still no
     * grid, prediction or shifting: first frame of the rise.
     */
    fun attackHitsNative(band: PunchBand, hit: Float, gate: Float): Pair<LongArray, FloatArray> {
        if (n < 2) return LongArray(0) to FloatArray(0)
        val bands = PunchBand.values()
        // Per-band multi-scale flux, scaled to each band's typical attack.
        val flux = Array(PunchTracker.BANDS) { b ->
            val (scaled, _) = attackFlux(bands[b])
            val v = values[b]
            val rise3 = FloatArray(n)
            var count = 0
            for (i in 0 until n) {
                rise3[i] = (v[i] - v[max(0, i - 3)]).coerceAtLeast(0f)
                if (rise3[i] > 0f) count++
            }
            val positive = FloatArray(count); count = 0
            for (x in rise3) if (x > 0f) positive[count++] = x
            positive.sort()
            val scale3 = if (positive.isEmpty()) 1f
                else positive[((positive.size - 1) * .97f).toInt()].coerceAtLeast(.12f)
            FloatArray(n) { max(scaled[it], .85f * rise3[it] / scale3) }
        }
        val rawFlux = Array(PunchTracker.BANDS) { b -> attackFlux(bands[b]).second }
        val w = when (band) {
            PunchBand.FULL -> floatArrayOf(.38f, .27f, .27f, .08f)
            PunchBand.KICK -> floatArrayOf(.70f, .30f, 0f, 0f)
            PunchBand.BASS -> floatArrayOf(.40f, .60f, 0f, 0f)
            PunchBand.MID -> floatArrayOf(0f, 0f, .75f, .25f)
        }
        val score = FloatArray(n)
        val rawScore = FloatArray(n)
        for (i in 0 until n) {
            var s = 0f; var r = 0f; var corroborating = 0
            for (b in 0 until PunchTracker.BANDS) {
                s += w[b] * flux[b][i]; r += w[b] * rawFlux[b][i]
                if (flux[b][i] > .35f) corroborating++
            }
            if (corroborating > 1) s *= 1f + .08f * (corroborating - 1)
            score[i] = s; rawScore[i] = r
        }
        val s = FloatArray(n)
        for (i in 0 until n) {
            val a = if (i > 0) score[i - 1] else score[i]
            val b = if (i + 1 < n) score[i + 1] else score[i]
            s[i] = .25f * a + .5f * score[i] + .25f * b
        }
        val k = hit.coerceIn(0f, 1f)
        val g = gate.coerceIn(.02f, .9f)
        val factor = 1.2f - .6f * k
        val window = 16
        val localWin = 64 // ~0.75 s each side at the 11.6 ms hop
        val candIdx = ArrayList<Int>()
        val candVal = ArrayList<Float>()
        val candFloor = ArrayList<Float>()
        val sample = FloatArray(2 * localWin / 4 + 1)
        for (i in 0 until n) {
            val peak = s[i]
            if (peak < .06f) continue
            var localMax = true
            for (j in max(0, i - 2)..min(n - 1, i + 2)) if (s[j] > peak) { localMax = false; break }
            if (!localMax) continue
            // Local adaptive floor: quiet intro lowers it, saturated
            // drop raises it, from the track's own recent evidence.
            var m = 0
            var j = max(0, i - localWin)
            while (j <= min(n - 1, i + localWin) && m < sample.size) { sample[m++] = s[j]; j += 4 }
            val sorted = sample.copyOf(m).also { it.sort() }
            val median = sorted[m / 2]
            val p75 = sorted[(m * 3) / 4]
            // Calibrated on the ten tracks: lower than this and hats/
            // subdivisions flood in, higher and real kicks drop out.
            val floor = max((.08f + g * .28f) * factor,
                median + ((.08f + g * .20f) * factor) + .35f * (p75 - median))
            if (peak < floor) continue
            var leftMin = peak
            for (q in max(0, i - window)..i) leftMin = min(leftMin, s[q])
            var rightMin = peak
            for (q in i..min(n - 1, i + window)) rightMin = min(rightMin, s[q])
            if (peak - max(leftMin, rightMin) < (.06f + g * .20f) * factor &&
                peak < floor * 1.8f) continue
            var raw = 0f
            for (q in max(0, i - 1)..min(n - 1, i + 1)) raw = max(raw, rawScore[q])
            if (raw < .008f + g * .03f) continue
            // Saturated held bass: level pinned high, only ripple flux
            // and no mid transient — that is the 808 breathing, no hit.
            val bassLevel = max(values[PunchBand.KICK.ordinal][i],
                values[PunchBand.BASS.ordinal][i])
            if (bassLevel > .88f && flux[PunchBand.MID.ordinal][i] < .25f &&
                flux[PunchBand.KICK.ordinal][i] < .45f && peak < floor * 1.35f) continue
            // Hats alone (full-band spike, nothing underneath) never shake.
            if (band == PunchBand.FULL &&
                flux[PunchBand.KICK.ordinal][i] < .20f &&
                flux[PunchBand.BASS.ordinal][i] < .20f &&
                flux[PunchBand.MID.ordinal][i] < .20f) continue
            candIdx += i; candVal += peak; candFloor += floor
        }
        val order = candIdx.indices.sortedByDescending { candVal[it] }
        val kept = ArrayList<Int>()
        for (o in order) {
            val i = candIdx[o]
            var clear = true
            for (j in kept) if (abs(timesUs[i] - timesUs[j]) < NATIVE_REFRACTORY_US) { clear = false; break }
            if (clear) kept += o
        }
        kept.sortBy { candIdx[it] }
        val times = LongArray(kept.size)
        val gains = FloatArray(kept.size)
        for ((idx, o) in kept.withIndex()) {
            val peak = candIdx[o]
            var start = peak
            while (start > 0 && peak - start < 3 && s[start - 1] > .35f * s[peak]) start--
            times[idx] = timesUs[start]
            gains[idx] = (.35f + .65f * min(1f, candVal[o] / (candFloor[o] * 2f))).coerceIn(0f, 1f)
        }
        return times to gains
    }

    /**
     * Per-frame attack flux of [band], scaled so a typical strong attack is
     * ~1. FULL takes the strongest band flux per frame (each band scaled to
     * its own 97th-percentile rise first), so a transient in any band counts
     * and a saturated band cannot drown it out.
     */
    private fun attackFlux(band: PunchBand): Pair<FloatArray, FloatArray> {
        fun bandFlux(b: Int): Pair<FloatArray, FloatArray> {
            val v = values[b]
            val d = FloatArray(n)
            var count = 0
            for (i in 1 until n) {
                d[i] = (v[i] - v[i - 1]).coerceAtLeast(0f)
                if (d[i] > 0f) count++
            }
            if (count == 0) return d to d
            val positive = FloatArray(count)
            count = 0
            for (x in d) if (x > 0f) positive[count++] = x
            positive.sort()
            // Floor: a band with only ripple must not scale that ripple
            // up to attack size; a real attack rises at least this fast.
            val scale = positive[((positive.size - 1) * .97f).toInt()].coerceAtLeast(.08f)
            val scaled = FloatArray(n) { d[it] / scale }
            return scaled to d
        }
        if (band != PunchBand.FULL) return bandFlux(band.ordinal)
        val out = FloatArray(n)
        val raw = FloatArray(n)
        for (b in 0 until PunchTracker.BANDS) {
            val (f, r) = bandFlux(b)
            for (i in 0 until n) {
                if (f[i] > out[i]) out[i] = f[i]
                if (r[i] > raw[i]) raw[i] = r[i]
            }
        }
        return out to raw
    }

    private fun floorIndex(t: Long): Int {
        var lo = 0; var hi = n - 1; var r = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (timesUs[mid] <= t) { r = mid; lo = mid + 1 } else hi = mid - 1 }
        return r
    }

    companion object {
        /** Bounds the work per call (~2.9 s of frames at the 11.6 ms hop). */
        const val MAX_STEPS = 256
        /** Rises below this share of a typical hit are ripple, not attacks. */
        const val HIT_GATE = .06f
        /**
         * Block 85: minimum gap between two direct-signal shake hits. 150 ms
         * keeps the dominant attack when kick + 808/cowbell land together,
         * instead of shaking twice per beat; the kept hit stays at its own
         * real attack time (no grid, no prediction).
         */
        const val REFRACTORY_US = 150_000L
        /** Block 88 native lab: genuine fast doubles survive, ripple does not. */
        const val NATIVE_REFRACTORY_US = 140_000L

        /** Rise over frames i-5..i-2, scaled to the band's 97th-percentile rise. */
        fun hitCurve(v: FloatArray): FloatArray {
            val rise = FloatArray(v.size)
            for (i in v.indices) {
                val last = if (i >= 2) i - 2 else i - 1
                var ref = 0f
                for (k in max(0, i - 5)..last) ref = max(ref, v[k])
                rise[i] = (v[i] - ref).coerceAtLeast(0f)
            }
            // Primitive array: no boxing when this runs on the render thread at first use.
            var count = 0
            for (r in rise) if (r > 0f) count++
            val positive = FloatArray(count)
            count = 0
            for (r in rise) if (r > 0f) positive[count++] = r
            positive.sort()
            val p = if (positive.isEmpty()) 1f else positive[((positive.size - 1) * .97f).toInt()].coerceAtLeast(1e-3f)
            return FloatArray(v.size) { ((rise[it] / p - HIT_GATE) / (1f - HIT_GATE)).coerceIn(0f, 1f) }
        }
    }
}
