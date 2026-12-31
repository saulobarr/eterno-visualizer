package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Audio analysis code without Android dependencies. The timebase is MEDIA TIME, in microseconds.
 * v3: mono PCM, 2048-point FFT, 512-sample hop, four onset bands.
 * v5 (Analisador 3.0): kicks are picked by [KickPicker] — a floor against hiss,
 *    a real level rise, sustained bass notes without a punch transient are not
 *    kicks, and strength follows the hit's actual level so identical hits get
 *    identical strengths.
 *  - kick strength follows the hit's level against the track's loud kicks, so a
 *    small bump in a calm passage no longer counts as a strong kick;
 *  - a per-frame section INTENSITY (fast attack, slow release) lets visuals
 *    calm down gradually after a drop instead of stopping abruptly;
 *  - the 64-band spectrum is in decibels against track-wide levels, with an
 *    instant attack and ~130 ms release, like a player visualizer (Avee).
 * v10 (Analisador 3.1, slowed + reverb phonk): onset novelty is the rise over the
 *    loudest of the previous 23-58 ms (a rippling 808 no longer fakes onsets), an
 *    808 returning after a gap counts as a hit, and kicks off a clear beat grid
 *    react softer ([KickPicker.emphasizeGrid]).
 */
internal data class BeatSyncTimeline(
    val timesUs: LongArray,
    val bass: FloatArray,
    val kickTimesUs: LongArray,
    val kickStrengths: FloatArray,
    val sampleRate: Int,
    val durationUs: Long,
    val spectrum: ByteArray = ByteArray(0),
    val rhythm: BeatSyncRhythm = BeatSyncRhythm(),
    /** 0..1 musical intensity per frame; empty for timelines from older caches. */
    val intensity: FloatArray = FloatArray(0),
    /** Avee-style ears provider: 48 linear bins 52.5-500 Hz per frame (8-bit). */
    val lowSpectrum: ByteArray = ByteArray(0),
    /** Continuous beat 0..1 per frame (every onset, ~123 ms release), like Avee's Beat. */
    val beat: FloatArray = FloatArray(0),
    /** Analisador 3.2 direct signal: [PunchTracker.BANDS] linear 8-bit levels per frame. */
    val punch: ByteArray = ByteArray(0),
    /** 1.27.0: musical key (0..11 major, 12..23 minor from C), [MusicalKey.UNKNOWN] when unclear. */
    val key: Int = MusicalKey.UNKNOWN
) {
    init {
        require(timesUs.size == bass.size)
        require(intensity.isEmpty() || intensity.size == timesUs.size)
        require(lowSpectrum.isEmpty() || lowSpectrum.size == timesUs.size * LOW_FRAME)
        require(beat.isEmpty() || beat.size == timesUs.size)
        require(punch.isEmpty() || punch.size == timesUs.size * PunchTracker.BANDS)
        require(kickTimesUs.size == kickStrengths.size)
        require(spectrum.isEmpty() || spectrum.size == timesUs.size * 64)
    }

    fun sample(mediaTimeUs: Long, sensitivity: Float, out: BeatSyncFrame, strictness: Float = .70f) {
        out.bass = 0f
        out.intensity = 0f
        out.beat = 0f
        out.kick = 0f
        out.kickAgeMs = -1f
        out.confidence = 0f
        out.recentKickCount = 0
        out.snare = BeatSyncRhythmDetector.envelope(rhythm.snareTimesUs,mediaTimeUs,115f)
        out.hat = BeatSyncRhythmDetector.envelope(rhythm.hatTimesUs,mediaTimeUs,75f)
        out.drop = BeatSyncRhythmDetector.envelope(rhythm.dropTimesUs,mediaTimeUs,900f)
        out.beatPhase = BeatSyncRhythmDetector.beatPhase(
            rhythm.beatGridUs,mediaTimeUs,rhythm.bpm)
        out.bpm = rhythm.bpm
        if (timesUs.isNotEmpty()) {
            val idx = floorIndex(timesUs, mediaTimeUs)
            if (idx >= 0) {
                val next = min(idx + 1, timesUs.lastIndex)
                val a = timesUs[idx]
                val b = timesUs[next]
                val t = if (b <= a) 0f else ((mediaTimeUs - a).toDouble() / (b - a)).toFloat().coerceIn(0f, 1f)
                out.bass = (bass[idx] + (bass[next] - bass[idx]) * t).coerceIn(0f, 1f)
                out.intensity = if (intensity.isEmpty()) out.bass else
                    (intensity[idx] + (intensity[next] - intensity[idx]) * t).coerceIn(0f, 1f)
                out.beat = if (beat.isEmpty()) out.bass * .5f else
                    (beat[idx] + (beat[next] - beat[idx]) * t).coerceIn(0f, 1f)
            }
        }
        if (kickTimesUs.isEmpty()) return
        collectRecentKicks(mediaTimeUs, sensitivity, strictness, out)
        var index = floorIndex(kickTimesUs, mediaTimeUs)
        var inspected = 0
        while (index >= 0 && inspected < 5) {
            val ageUs = mediaTimeUs - kickTimesUs[index]
            if (ageUs > 600_000L) break
            // Strictness sets a soft floor; above it a kick reacts in proportion to
            // its strength (a hit ~9 dB softer still moves the picture about 60%).
            val strength = kickStrengths[index]
            val weight = BeatSyncLevels.kickWeight(strength, sensitivity, strictness)
            if (weight > 0f) {
                val elapsedMs = ageUs / 1000f
                val envelope = BeatSyncLevels.kickLift(strength) * weight *
                    exp((-elapsedMs / 125f).toDouble()).toFloat()
                if (envelope > out.kick) {
                    out.kick = envelope.coerceIn(0f, 1f)
                    out.kickAgeMs = elapsedMs
                    out.confidence = strength
                }
            }
            index--
            inspected++
        }
    }

    /**
     * The last few kicks that passed the strictness floor, newest first, so a motion
     * that lasts longer than one kick (the organic ears) can blend overlapping hits
     * instead of jumping to the newest one. Pure function of media time.
     */
    private fun collectRecentKicks(mediaTimeUs: Long, sensitivity: Float, strictness: Float, out: BeatSyncFrame) {
        var index = floorIndex(kickTimesUs, mediaTimeUs)
        var n = 0
        while (index >= 0 && n < BeatSyncFrame.RECENT_KICKS) {
            val ageUs = mediaTimeUs - kickTimesUs[index]
            if (ageUs > BeatSyncFrame.RECENT_WINDOW_US) break
            val strength = kickStrengths[index]
            val weight = BeatSyncLevels.kickWeight(strength, sensitivity, strictness)
            if (weight > 0f) {
                out.recentKickAgesMs[n] = ageUs / 1000f
                out.recentKickStrengths[n] = (BeatSyncLevels.kickLift(strength) * weight).coerceIn(0f, 1f)
                n++
            }
            index--
        }
        out.recentKickCount = n
    }

    /** Interpolated Avee bars: LOW_LAYERS rows of LOW_BINS. False for old caches. */
    fun sampleLow(mediaTimeUs: Long, out: FloatArray): Boolean {
        require(out.size >= LOW_FRAME)
        if (lowSpectrum.isEmpty() || timesUs.isEmpty()) {
            java.util.Arrays.fill(out, 0f)
            return false
        }
        val i = floorIndex(timesUs, mediaTimeUs).coerceIn(0, timesUs.lastIndex)
        val j = min(i + 1, timesUs.lastIndex)
        val width = timesUs[j] - timesUs[i]
        val mix = if (width <= 0L) 0f
            else ((mediaTimeUs - timesUs[i]).toDouble() / width).toFloat().coerceIn(0f, 1f)
        for (k in 0 until LOW_FRAME) {
            val a = (lowSpectrum[i * LOW_FRAME + k].toInt() and 0xff) * (1f / 255f)
            val b = (lowSpectrum[j * LOW_FRAME + k].toInt() and 0xff) * (1f / 255f)
            out[k] = a + (b - a) * mix
        }
        return true
    }

    /** Interpolate precomputed 64-band FFT from the same media clock as kick events. */
    fun sampleSpectrum(mediaTimeUs: Long, out: FloatArray) {
        require(out.size >= 64)
        if (spectrum.isEmpty() || timesUs.isEmpty()) {
            java.util.Arrays.fill(out, 0f)
            return
        }
        val i = floorIndex(timesUs, mediaTimeUs).coerceIn(0, timesUs.lastIndex)
        val j = min(i + 1, timesUs.lastIndex)
        val width = timesUs[j] - timesUs[i]
        val mix = if (width <= 0L) 0f
            else ((mediaTimeUs - timesUs[i]).toDouble() / width).toFloat().coerceIn(0f, 1f)
        val startA = i * 64
        val startB = j * 64
        for (k in 0 until 64) {
            val a = (spectrum[startA + k].toInt() and 0xff) * (1f / 255f)
            val b = (spectrum[startB + k].toInt() and 0xff) * (1f / 255f)
            out[k] = a + (b - a) * mix
        }
    }

    private fun floorIndex(values: LongArray, target: Long): Int {
        var lo = 0
        var hi = values.size - 1
        var result = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (values[mid] <= target) { result = mid; lo = mid + 1 } else hi = mid - 1
        }
        return result
    }
}

internal class BeatSyncFrame {
    var bass: Float = 0f
    /** Section loudness/drive, slow release: calm after a drop, not a hard stop. */
    var intensity: Float = 0f
    /** Continuous beat (Avee "Beat"): drives the constant phonk shake and zoom. */
    var beat: Float = 0f
    var kick: Float = 0f
    var kickAgeMs: Float = -1f
    var confidence: Float = 0f
    var mediaTimeUs: Long = 0L
    var snare: Float = 0f
    var hat: Float = 0f
    var drop: Float = 0f
    var beatPhase: Float = 0f
    var bpm: Float = 0f
    /** Newest first; only the first [recentKickCount] entries are valid. */
    val recentKickAgesMs = FloatArray(RECENT_KICKS)
    val recentKickStrengths = FloatArray(RECENT_KICKS)
    var recentKickCount: Int = 0

    companion object {
        const val RECENT_KICKS = 4
        // Long enough that an ear has fully settled (< 1%) before its kick leaves the list.
        const val RECENT_WINDOW_US = 1_600_000L
    }
}

internal class BeatSyncAnalyzer(private val sampleRate: Int, private val initialTimeUs: Long = 0L) {
    private val size = 2048
    private val hop = 512
    private val ring = FloatArray(size)
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val hann = FloatArray(size) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / (size - 1))).toFloat() }
    private val fft = BeatSyncFft(size)
    private val chroma = ChromaAccumulator(sampleRate, size)
    private var totalSamples = 0L
    private val times = ArrayList<Long>()
    private val bassDb = ArrayList<Float>()
    private val scores = ArrayList<Float>()
    private val sharpScores = ArrayList<Float>()
    private val snareNovelty = RhythmFloatBuffer()
    private val hatNovelty = RhythmFloatBuffer()
    private var previousSnare = -95f
    private var previousHat = -95f
    private val bandAmplitudes = ArrayList<FloatArray>()
    // Continuous beat: spectral flux 15-8000 Hz.
    private val beatFlux = ArrayList<Float>()
    private val beatLevelDb = ArrayList<Float>()
    private var previousLog: FloatArray? = null
    // Avee bars providers (copied from the reference template): box-decimated
    // low signal, four capture windows (100/131/151/200 ms) zero-padded to 2048.
    private val decimation = max(1, (sampleRate / 5512.5).roundToInt())
    private val lowRate = sampleRate.toFloat() / decimation
    private val lowRing = FloatArray(LOW_RING)
    private var lowAccum = 0f
    private var lowAccumCount = 0
    private var lowTotal = 0L
    private val lowRe = FloatArray(LOW_RING)
    private val lowIm = FloatArray(LOW_RING)
    private val lowFft = BeatSyncFft(LOW_RING)
    private val lowWindows = IntArray(LOW_LAYERS) { (LOW_CAPTURE_MS[it] / 1000f * lowRate).roundToInt().coerceIn(64, LOW_RING) }
    private val lowHanns = Array(LOW_LAYERS) { l ->
        val n = lowWindows[l]
        FloatArray(n) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / (n - 1))).toFloat() }
    }
    private val lowFrames = ArrayList<FloatArray>()
    private val lowTimes = ArrayList<Long>()
    private val punchDb = ArrayList<Float>()
    private val clickDb = ArrayList<Float>()
    private val midDb = ArrayList<Float>()
    // Analisador 3.2: time-domain band envelopes, sampled at each frame centre.
    private val punchTracker = PunchTracker(sampleRate)
    private val punchFrames = ArrayList<FloatArray>()
    // Analisador 3.4: fine kick-band envelope, moves each kick to its attack.
    private val onset = KickOnsetEnvelope(sampleRate, initialTimeUs)

    init { require(sampleRate in 8000..192000) }

    /** Feeds [frames] of silence (a PTS gap in the decoded stream). */
    fun acceptSilence(frames: Long) {
        if (frames <= 0L) return
        val zeros = FloatArray(4096)
        var left = frames
        while (left > 0L) {
            val n = minOf(left, zeros.size.toLong()).toInt()
            accept(zeros, n)
            left -= n
        }
    }

    fun accept(samples: FloatArray, count: Int = samples.size) {
        for (i in 0 until count) {
            val sample = samples[i].coerceIn(-1f, 1f)
            ring[(totalSamples % size).toInt()] = sample
            punchTracker.accept(sample)
            onset.accept(sample)
            totalSamples++
            if (totalSamples >= size && (totalSamples - size) % hop == 0L) analyzeFrame()
            lowAccum += sample
            if (++lowAccumCount == decimation) {
                lowRing[(lowTotal % LOW_RING).toInt()] = lowAccum / decimation
                lowAccum = 0f
                lowAccumCount = 0
                lowTotal++
                if (lowTotal % LOW_STEP == 0L) analyzeLow()
            }
        }
    }

    private fun analyzeFrame() {
        val start = (totalSamples % size).toInt()
        for (i in 0 until size) {
            re[i] = ring[(start + i) % size] * hann[i]
            im[i] = 0f
        }
        fft.transform(re, im)
        chroma.add(re, im)
        // A compact 64 x 8-bit timelined spectrogram replaces the delayed
        // android.media.audiofx.Visualizer input when offline analysis is ready.
        bandAmplitudes.add(computeBands())
        computeBeatFlux()
        val low = bandDb(30f, 120f)
        val punch = bandDb(120f, 300f)
        val click = bandDb(2500f, 6000f)
        val snareBand = bandDb(600f, 2500f)
        val hatBand = bandDb(4500f, 11500f)
        // The previous per-hop novelty (v5), kept as the attack-sharpness test for a
        // punchless onset: a slow swell or two bass notes beating rise over many hops.
        val sharp = if (bassDb.isEmpty()) 0f else {
            val sL = ((low - bassDb.last()).coerceAtLeast(0f) / 7f).coerceAtMost(1.8f)
            val sP = ((punch - punchDb.last()).coerceAtLeast(0f) / 7f).coerceAtMost(1.8f)
            val sC = ((click - clickDb.last()).coerceAtLeast(0f) / 7f).coerceAtMost(1.8f)
            if (sL + sP > .22f && (sP >= .30f || (sL >= .42f && sC >= .25f))) .62f * sL + .30f * sP + .08f * sC else 0f
        }
        val nLow = (lagRise(bassDb, low) / 7f).coerceAtMost(1.8f)
        val nPunch = (lagRise(punchDb, punch) / 7f).coerceAtMost(1.8f)
        val nClick = (lagRise(clickDb, click) / 7f).coerceAtMost(1.8f)
        val novelty = if (times.isNotEmpty() && nLow + nPunch > .22f &&
            (nPunch >= .30f || (nLow >= .42f && nClick >= .25f))) (.62f * nLow + .30f * nPunch + .08f * nClick) else 0f
        val centerSample = totalSamples - size / 2
        times.add(initialTimeUs + centerSample * 1_000_000L / sampleRate)
        punchFrames.add(FloatArray(PunchTracker.BANDS).also { punchTracker.frame(centerSample, hop / 2, it) })
        bassDb.add(low)
        punchDb.add(punch)
        clickDb.add(click)
        midDb.add(snareBand)
        scores.add(novelty)
        sharpScores.add(sharp)
        snareNovelty.add(((snareBand-previousSnare).coerceAtLeast(0f)/7f).coerceAtMost(3f))
        hatNovelty.add(((hatBand-previousHat).coerceAtLeast(0f)/7f).coerceAtMost(3f))
        previousSnare=snareBand
        previousHat=hatBand
    }

    /**
     * Rise of [current] over the loudest of the frames 2..5 hops back (~23-58 ms).
     * Slowed + reverb phonk: a distorted 808 makes the low band ripple ~20 times a
     * second, and a per-hop difference turned every ripple into a fake onset. The max
     * over a full ripple cycle ignores it; skipping the previous hop lets a slowed,
     * stretched attack (spread over two or three hops) count in full.
     */
    private fun lagRise(history: ArrayList<Float>, current: Float): Float {
        val n = history.size
        if (n == 0) return 0f
        var ref = -200f
        // history ends at the previous hop (i-1): look at i-5..i-2 (just i-1 at the start).
        val last = if (n >= 2) n - 2 else n - 1
        for (k in max(0, n - 5)..last) ref = max(ref, history[k])
        return (current - ref).coerceAtLeast(0f)
    }

    /** Spectral flux of 15-8000 Hz (bass weighted x2) and level, for the continuous beat. */
    private fun computeBeatFlux() {
        val k0 = max(1, (15f * size / sampleRate).toInt())
        val k1 = min(size / 2 - 1, (8000f * size / sampleRate).toInt())
        val kBass = (200f * size / sampleRate).toInt()
        val count = k1 - k0 + 1
        val current = FloatArray(count)
        var energy = 0.0
        for (k in k0..k1) {
            val mag = sqrt(re[k] * re[k] + im[k] * im[k]) / size
            energy += mag.toDouble() * mag
            current[k - k0] = ln(1f + mag * 1000f)
        }
        val prev = previousLog
        var flux = 0f
        if (prev != null && prev.size == count) {
            for (k in 0 until count) {
                val d = current[k] - prev[k]
                if (d > 0f) flux += d * if (k + k0 < kBass) 2f else 1f
            }
        }
        previousLog = current
        beatFlux.add(flux)
        beatLevelDb.add((10.0 * kotlin.math.log10(energy / count + 1e-12)).toFloat())
    }

    /**
     * One frame of the four Avee audio providers: each window ends now (no layer
     * lags the others; the longer windows are simply smoother), 96 bins linear
     * 52.5-276 Hz (the half circle that the mirror shows).
     */
    private fun analyzeLow() {
        val out = FloatArray(LOW_FRAME)
        for (l in 0 until LOW_LAYERS) {
            val n = lowWindows[l]
            val hann = lowHanns[l]
            java.util.Arrays.fill(lowRe, 0f)
            java.util.Arrays.fill(lowIm, 0f)
            for (i in 0 until n) {
                val idx = lowTotal - n + i
                lowRe[i] = if (idx < 0) 0f else lowRing[(idx % LOW_RING).toInt()] * hann[i]
            }
            lowFft.transform(lowRe, lowIm)
            for (b in 0 until LOW_BINS) {
                val hz = LOW_FROM_HZ + (LOW_TO_HZ - LOW_FROM_HZ) * b / (LOW_BINS - 1)
                val pos = hz * LOW_RING / lowRate
                val k = pos.toInt().coerceIn(0, LOW_RING / 2 - 2)
                val f = (pos - k).coerceIn(0f, 1f)
                val m0 = sqrt(lowRe[k] * lowRe[k] + lowIm[k] * lowIm[k])
                val m1 = sqrt(lowRe[k + 1] * lowRe[k + 1] + lowIm[k + 1] * lowIm[k + 1])
                out[l * LOW_BINS + b] = (m0 + (m1 - m0) * f) / n
            }
        }
        lowFrames.add(out)
        lowTimes.add(initialTimeUs + lowTotal * decimation * 1_000_000L / sampleRate)
    }

    /** Raw peak amplitude of 64 log-spaced bands (35 Hz - 15 kHz). */
    private fun computeBands(): FloatArray {
        val out = FloatArray(64)
        val nyquist = sampleRate * .5
        val lowHz = 35.0
        val highHz = min(15000.0, nyquist * .94)
        for (b in 0 until 64) {
            val f0 = lowHz * (highHz / lowHz).pow(b / 64.0)
            val f1 = lowHz * (highHz / lowHz).pow((b + 1) / 64.0)
            val k0 = max(1, (f0 * size / sampleRate).toInt())
            val k1 = min(size / 2 - 1, max(k0, (f1 * size / sampleRate).toInt()))
            var maxPower = 0.0
            for (k in k0..k1) {
                val power = re[k].toDouble() * re[k] + im[k].toDouble() * im[k]
                if (power > maxPower) maxPower = power
            }
            out[b] = (sqrt(maxPower) / size).toFloat()
        }
        return out
    }

    private fun bandDb(fromHz: Float, toHz: Float): Float {
        val start = max(1, (fromHz * size / sampleRate).toInt())
        val end = min(size / 2 - 1, max(start, (toHz * size / sampleRate).toInt()))
        var sum = 0.0
        for (k in start..end) {
            val r = re[k].toDouble()
            val i = im[k].toDouble()
            sum += r * r + i * i
        }
        val avg = sum / (end - start + 1) / (size.toDouble() * size)
        return (10.0 / ln(10.0) * ln(1e-12 + avg)).toFloat()
    }

    fun finish(): BeatSyncTimeline {
        val n = times.size
        val timestamps = LongArray(n) { times[it] }
        val bassLevels = FloatArray(n)
        if (n > 0) {
            val sorted = FloatArray(n) { bassDb[it] }.also { it.sort() }
            val lo = sorted[(n * .10f).toInt().coerceIn(0, n - 1)]
            val hi = sorted[(n * .93f).toInt().coerceIn(0, n - 1)]
            // If the track is a steady bassline, its percentiles are almost identical.
            // Fall back to a local 24-dB dynamic window instead of showing zero energy.
            val floor = if (hi - lo < 9f) hi - 24f else lo
            val range = (hi - floor).coerceAtLeast(9f)
            for (i in 0 until n) {
                bassLevels[i] = ((bassDb[i] - floor) / range).coerceIn(0f, 1f)
            }
        }
        // Absolute loudness of the low end (kick + bass body), 0..1 per track.
        val loudness = BeatSyncLevels.loudness(bassDb, punchDb)
        val framed = KickPicker.pick(timestamps, scores, bassDb, punchDb, midDb,
            sampleRate.toFloat() / hop, sharpScores, clickDb, onset::attackDb)
        val refined = onset.refine(framed.timesUs)
        // Priming samples before media zero are not musical hits.
        val kept = refined.indices.filter { refined[it] >= 0L }
        val picked = KickPicker.Result(
            LongArray(kept.size) { refined[kept[it]] },
            FloatArray(kept.size) { framed.strengths[kept[it]] },
            framed.bassNotesUs.filter { it >= 0L }.toLongArray())
        val rhythm = BeatSyncRhythmDetector.analyze(timestamps, snareNovelty.toArray(),
            hatNovelty.toArray(), picked.timesUs, bassLevels, scores.toFloatArray())
        val emphasized = KickPicker.emphasizeGrid(picked.timesUs, picked.strengths, rhythm.beatGridUs)
        val kickTimes = ArrayList<Long>()
        val strengths = ArrayList<Float>()
        for (k in picked.timesUs.indices) if (emphasized[k] >= KickPicker.MIN_STRENGTH) {
            kickTimes.add(picked.timesUs[k])
            strengths.add(emphasized[k])
        }
        val hopSeconds = hop.toFloat() / sampleRate
        val spectrogram = BeatSyncLevels.spectrogram(bandAmplitudes, hopSeconds)
        val intensity = BeatSyncLevels.intensity(timestamps, loudness,
            kickTimes, strengths, hopSeconds)
        val beat = BeatSyncLevels.beat(beatFlux, beatLevelDb, hopSeconds)
        val lowSpectrum = BeatSyncLevels.lowSpectrogram(lowFrames, lowTimes, timestamps,
            LOW_STEP.toFloat() * decimation / sampleRate)
        return BeatSyncTimeline(
            timestamps, bassLevels,
            LongArray(kickTimes.size) { kickTimes[it] },
            FloatArray(strengths.size) { strengths[it] },
            sampleRate,
            max(0L, initialTimeUs + totalSamples * 1_000_000L / sampleRate),
            spectrogram,
            rhythm,
            intensity, lowSpectrum, beat, AudioPunchLevels.encode(punchFrames),
            MusicalKey.detect(chroma.chroma)
        )
    }
}

/** In-place radix-2 FFT; no allocations inside transform(). */
internal class BeatSyncFft(private val n: Int) {
    init { require(n >= 2 && n and (n - 1) == 0) }
    fun transform(re: FloatArray, im: FloatArray) {
        require(re.size == n && im.size == n)
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val r = re[i]; re[i] = re[j]; re[j] = r
                val v = im[i]; im[i] = im[j]; im[j] = v
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wr = cos(angle).toFloat()
            val wi = sin(angle).toFloat()
            for (start in 0 until n step len) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until len / 2) {
                    val a = start + k
                    val b = a + len / 2
                    val tr = cr * re[b] - ci * im[b]
                    val ti = cr * im[b] + ci * re[b]
                    re[b] = re[a] - tr
                    im[b] = im[a] - ti
                    re[a] += tr
                    im[a] += ti
                    val nextR = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nextR
                }
            }
            len = len shl 1
        }
    }
}

/** Track-relative levels shared by the analyzer; pure functions, unit tested. */
internal object BeatSyncLevels {
    /** Soft floor for kicks: 0 below, 1 above, smooth ±0.06 around it. Default floor 0.31. */
    fun kickFloor(sensitivity: Float, strictness: Float): Float =
        (.10f + strictness.coerceIn(0f, 1f) * .30f -
            (sensitivity.coerceIn(.5f, 2f) - 1f) * .20f).coerceIn(.05f, .60f)

    fun kickWeight(strength: Float, sensitivity: Float, strictness: Float): Float {
        val floor = kickFloor(sensitivity, strictness)
        return smooth01((strength - (floor - .06f)) / .12f)
    }

    /** Perceptual lift: a half-strength kick shows at ~60%, a full one at 100%. */
    fun kickLift(strength: Float): Float = strength.coerceIn(0f, 1f).pow(.75f)

    fun smooth01(x: Float): Float {
        val t = x.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun percentile(values: FloatArray, q: Float): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.copyOf().also { it.sort() }
        return sorted[(sorted.size * q).toInt().coerceIn(0, sorted.size - 1)]
    }

    /**
     * Combined 30-300 Hz level in a fixed 24 dB window below the track's loud
     * level (95th percentile). A fixed window, not a percentile floor: in songs
     * with long near-silent parts a percentile floor made soft kicks look loud.
     */
    fun loudness(lowDb: List<Float>, punchDb: List<Float>): FloatArray {
        val n = lowDb.size
        val combined = FloatArray(n) { i ->
            val a = 10.0.pow(lowDb[i] / 10.0) + 10.0.pow(punchDb[i] / 10.0)
            (10.0 * kotlin.math.log10(a + 1e-12)).toFloat()
        }
        if (n == 0) return combined
        val hi = percentile(combined, .95f)
        return FloatArray(n) { ((combined[it] - (hi - 24f)) / 24f).coerceIn(0f, 1f) }
    }

    /**
     * Section intensity: loudness plus recent kick activity, with a fast
     * attack (~60 ms) and slow release (~1.4 s) so effects ease out.
     */
    fun intensity(times: LongArray, loudness: FloatArray, kickTimes: List<Long>,
                  strengths: List<Float>, hopSeconds: Float): FloatArray {
        val n = times.size
        val out = FloatArray(n)
        var k = 0
        var activity = 0f
        var lastUs = if (n > 0) times[0] else 0L
        var level = 0f
        val attack = 1f - exp(-hopSeconds / .06f)
        val release = 1f - exp(-hopSeconds / 1.4f)
        for (i in 0 until n) {
            val dt = (times[i] - lastUs).coerceAtLeast(0L) / 1_000_000f
            lastUs = times[i]
            activity *= exp(-dt / .45f)
            while (k < kickTimes.size && kickTimes[k] <= times[i]) {
                activity += strengths[k]
                k++
            }
            val target = (.55f * loudness[i] + .45f * activity.coerceAtMost(1.25f) / 1.25f)
                .coerceIn(0f, 1f)
            level += (target - level) * if (target > level) attack else release
            out[i] = level
        }
        return out
    }

    /**
     * 64 bands in dB against track-wide levels, instant attack and ~130 ms
     * release: bars jump with the hit and fall smoothly, like Avee.
     */
    fun spectrogram(frames: List<FloatArray>, hopSeconds: Float): ByteArray {
        val n = frames.size
        val out = ByteArray(n * 64)
        if (n == 0) return out
        val stride = max(1, n / 2000)
        val sample = ArrayList<Float>()
        var i = 0
        while (i < n) {
            for (b in 0 until 64) sample.add(db(frames[i][b]))
            i += stride
        }
        val all = FloatArray(sample.size) { sample[it] }
        val ceil = max(percentile(all, .997f), -60f)
        var floor = max(percentile(all, .25f), ceil - 60f)
        if (ceil - floor < 30f) floor = ceil - 30f
        val range = ceil - floor
        val decay = exp(-hopSeconds / .13f)
        val held = FloatArray(64)
        for (f in 0 until n) {
            for (b in 0 until 64) {
                val v = ((db(frames[f][b]) - floor) / range).coerceIn(0f, 1f).pow(1.15f)
                held[b] = max(v, held[b] * decay)
                out[f * 64 + b] = (held[b] * 255f).toInt().coerceIn(0, 255).toByte()
            }
        }
        return out
    }

    /**
     * Avee's continuous Beat: spectral flux normalised to the track (97th
     * percentile), weighted by level, instant attack and ~123 ms release, plus
     * a small level floor so the picture never freezes while music plays.
     */
    fun beat(flux: List<Float>, levelDb: List<Float>, hopSeconds: Float): FloatArray {
        val n = flux.size
        val out = FloatArray(n)
        if (n == 0) return out
        val positive = flux.filter { it > 0f }.toFloatArray()
        val p = if (positive.isEmpty()) 1f else percentile(positive, .97f).coerceAtLeast(1e-6f)
        val levels = levelDb.toFloatArray()
        val hi = percentile(levels, .95f)
        val release = exp(-hopSeconds / .123f)
        var y = 0f
        for (i in 0 until n) {
            val level = ((levels[i] - (hi - 24f)) / 24f).coerceIn(0f, 1f)
            val raw = (flux[i] / p).coerceIn(0f, 1.2f).pow(1.3f) * sqrt(level) + .10f * level
            y = max(raw, y * release)
            out[i] = y.coerceAtMost(1f)
        }
        return out
    }

    /**
     * Avee bars (copied template): tilt +5.4 dB/oct with the lowest ~45 Hz faded
     * out (the V at the top), linear amplitude against the track's loud level so
     * silence is a bare circle, light smoothing across bars and over time.
     * Output per frame: LOW_LAYERS rows of LOW_BINS.
     */
    fun lowSpectrogram(frames: List<FloatArray>, frameTimes: List<Long>,
                       targetTimes: LongArray, stepSeconds: Float): ByteArray {
        val n = targetTimes.size
        val out = ByteArray(n * LOW_FRAME)
        if (frames.isEmpty() || n == 0) return out
        val tilt = FloatArray(LOW_BINS) { b ->
            val hz = LOW_FROM_HZ + (LOW_TO_HZ - LOW_FROM_HZ) * b / (LOW_BINS - 1)
            (hz / LOW_FROM_HZ).pow(.9f) * ((hz - LOW_FROM_HZ) / 45f).coerceIn(0f, 1f)
        }
        val stride = max(1, frames.size / 3000)
        val sample = ArrayList<Float>()
        var s = 0
        while (s < frames.size) {
            for (l in 0 until LOW_LAYERS) for (b in 0 until LOW_BINS) sample.add(frames[s][l * LOW_BINS + b] * tilt[b])
            s += stride
        }
        val ceil = percentile(sample.toFloatArray(), .997f).coerceAtLeast(1e-9f)
        val sigma = 1.4f
        val kernel = FloatArray(9) { exp(-.5f * ((it - 4) / sigma).pow(2)) }
        val kSum = kernel.sum()
        val follow = 1f - .25f.pow(stepSeconds / .0333f)
        val smooth = FloatArray(LOW_FRAME)
        val raw = FloatArray(LOW_BINS)
        val shaped = Array(frames.size) { FloatArray(LOW_FRAME) }
        for (f in frames.indices) {
            for (l in 0 until LOW_LAYERS) {
                val o = l * LOW_BINS
                for (b in 0 until LOW_BINS) raw[b] = (frames[f][o + b] * tilt[b] / ceil).coerceIn(0f, 1f).pow(1.15f)
                for (b in 0 until LOW_BINS) {
                    var acc = 0f
                    for (k in 0 until 9) acc += raw[(b + k - 4).coerceIn(0, LOW_BINS - 1)] * kernel[k]
                    val v = acc / kSum
                    smooth[o + b] = if (f == 0) v else smooth[o + b] + (v - smooth[o + b]) * follow
                }
            }
            smooth.copyInto(shaped[f])
        }
        var f = 0
        for (i in 0 until n) {
            while (f + 1 < frameTimes.size && frameTimes[f + 1] <= targetTimes[i]) f++
            for (b in 0 until LOW_FRAME)
                out[i * LOW_FRAME + b] = (shaped[f][b] * 255f).toInt().coerceIn(0, 255).toByte()
        }
        return out
    }

    private fun db(amplitude: Float): Float =
        (20.0 * kotlin.math.log10(amplitude.toDouble() + 1e-7)).toFloat()
}

/** Avee bars: four providers (capture 100/131/151/200 ms), 96 bars 52.5-276 Hz each. */
internal const val LOW_BINS = 96
internal const val LOW_LAYERS = 4
internal const val LOW_FRAME = LOW_BINS * LOW_LAYERS
internal const val LOW_FROM_HZ = 52.5f
internal const val LOW_TO_HZ = 276f
internal const val LOW_RING = 2048
internal const val LOW_STEP = 128
internal val LOW_CAPTURE_MS = floatArrayOf(100f, 131f, 151f, 200f)

/**
 * Analisador 3.0 kick picker. Pure function of the per-frame features so it can be
 * tested on synthetic material. Rules, in order:
 *  1. adaptive novelty peak (local neighbourhood threshold, as before);
 *  2. absolute floor: the hit must reach [ABS_FLOOR_DB] (hiss and room noise don't);
 *  3. real rise: the low end must jump at least [MIN_RISE_DB] over the 25-60 ms before;
 *  4. a sustained low note (mean level 80-260 ms later within [SUSTAIN_DB]) with no punch
 *     transient (120-300 Hz far below 30-120 Hz) is a bass/808 note, not a kick; a
 *     punchless onset also needs a clear attack, novelty >= [NO_PUNCH_MIN_SCORE]
 *     (slow swells and two bass notes beating don't have one);
 *     an 808 kick keeps its punch transient and still counts once;
 *  5. a snare or clap (120-300 Hz body above the sub and a noisy 600-2500 Hz burst
 *     within [SNARE_MID_DB] of the hit) is not a kick;
 *  6. strength = the hit's peak level against the track's loud kicks (90th percentile),
 *     [DB_PER_UNIT] dB per unit, so a hit ~9 dB softer reads about half as strong;
 *  7. (1.16.0) a tonal hit — the low end keeps sounding and there is no beater click
 *     (2.5-6 kHz rise under [CLICK_RISE_DB]) — on a track whose kicks normally click
 *     (median click rise >= [CLICK_NORM_DB]) is an 808 note: it keeps [TONAL_WEIGHT] of
 *     its strength. Measured on four slowed phonk tracks: clicking kicks rise 8-17 dB
 *     (median), the tonal 3-15 % of hits about 0-2 dB, mostly 0.1-0.5 s after a kick.
 */
internal object KickPicker {
    const val ABS_FLOOR_DB = -60f
    const val MIN_RISE_DB = 3f
    const val MIN_PUNCH_RISE_DB = 5f
    const val SUSTAIN_DB = 4f
    const val NO_PUNCH_DB = -12f
    const val NO_PUNCH_MIN_SCORE = .45f
    /**
     * (1.44.0) A hit whose 120-300 Hz band jumps this much is a kick even when a held pad
     * or bass keeps the sub far louder: a bass note does not start with a punch that
     * clear. Before, a soft kick under a pad read as punchless and was dropped.
     */
    const val PUNCH_ATTACK_DB = 12f
    /**
     * ...and the punch must still be audible next to the sub, within this many dB. Measured
     * on synthetic material: soft kicks under a 55 Hz pad sit at -12..-18 dB, a 55 Hz bass
     * note's window leakage and hats over a held sub at -24..-28 dB.
     */
    const val PUNCH_ATTACK_LEVEL_DB = -21f
    /** Fine-envelope jump that proves a new hit inside a louder kick's tail (1.44.0). */
    const val FRESH_ATTACK_DB = 9f
    const val SNARE_PUNCH_DB = 3f
    const val SNARE_MID_DB = -32f
    const val DB_PER_UNIT = 18f
    const val MIN_STRENGTH = .06f
    /**
     * An 808 that comes back after a gap is a hit even without a 120-300 Hz punch
     * (slowed tracks pitch the punch down out of that band): the sub must jump at least
     * [BIG_SUB_RISE_DB] over the loudest of the previous 23-58 ms, and the 60-150 ms
     * before must be a real gap, [GAP_DB] under the hit. A bass note right after a
     * kick (its tail still sounding) or a legato note change is not.
     */
    const val BIG_SUB_RISE_DB = 12f
    const val GAP_DB = 24f
    /** Off-grid kicks keep this share of their strength when the beat grid is clear. */
    const val OFF_GRID_WEIGHT = .6f
    const val GRID_TOLERANCE_US = 45_000L
    const val CLICK_RISE_DB = 3f
    const val CLICK_NORM_DB = 6f
    const val TONAL_WEIGHT = .5f

    /** Below this many dB under the loud kicks the strength falls more slowly (1.44.0). */
    const val SOFT_KNEE_DB = -12f
    /** ...and reaches [MIN_STRENGTH] here: a ghost kick 24 dB down still moves the picture. */
    const val SOFT_FLOOR_DB = -30f

    /**
     * Strength of a hit [db] dB from the loud kicks: [DB_PER_UNIT] dB per unit down to the
     * knee, then a gentler line to [MIN_STRENGTH] at [SOFT_FLOOR_DB]. Before 1.44.0 a hit
     * 17 dB down already fell under the floor, so ghost kicks and soft fills were lost.
     */
    fun strengthOf(db: Float): Float {
        if (db >= SOFT_KNEE_DB) return (1f + db / DB_PER_UNIT).coerceAtMost(1f)
        val knee = 1f + SOFT_KNEE_DB / DB_PER_UNIT
        val t = (db - SOFT_KNEE_DB) / (SOFT_FLOOR_DB - SOFT_KNEE_DB)
        return knee + (MIN_STRENGTH - knee) * t
    }

    const val LOCAL_WINDOW_US = 6_000_000L
    const val LOCAL_SPAN_DB = 9f

    private fun localReference(times: List<Long>, peaks: List<Float>, k: Int): Float {
        val t = times[k]
        val window = ArrayList<Float>()
        var a = k
        while (a > 0 && t - times[a - 1] <= LOCAL_WINDOW_US) a--
        var b = k
        while (b + 1 < times.size && times[b + 1] - t <= LOCAL_WINDOW_US) b++
        for (j in a..b) window.add(peaks[j])
        window.sort()
        return window[((window.size - 1) * .9f).roundToInt()]
    }

    class Result(val timesUs: LongArray, val strengths: FloatArray, val bassNotesUs: LongArray)

    private fun returnsAfterGap(i: Int, lowPeak: Float, lowDb: List<Float>, subRise: FloatArray,
                                f60: Int, f150: Int): Boolean {
        if (i - f150 < 0) return false // no history at the very start: not enough evidence
        var rise = 0f
        for (k in i..min(subRise.size - 1, i + 2)) rise = max(rise, subRise[k])
        if (rise < BIG_SUB_RISE_DB) return false
        var power = 0.0
        for (k in i - f150..i - f60) power += 10.0.pow(lowDb[k] / 10.0)
        val gap = (10.0 * log10(power / (f150 - f60 + 1) + 1e-12)).toFloat()
        return lowPeak - gap >= GAP_DB
    }

    /**
     * Beat-grid emphasis. Slowed + reverb phonk leaves extra low-end bumps between the
     * beats (reverb swells, 808 ripples); reacting to all of them at full strength makes
     * the shake feel random. When the tracked grid clearly holds the kicks (at least
     * [MIN_ON_GRID] of the firm ones sit on a beat or half-beat, [GRID_MARGIN] above chance),
     * kicks off that grid keep [OFF_GRID_WEIGHT] of their strength. A weak stray bump
     * then falls under the default floor; a real off-beat hit still moves the picture.
     * Without a clear grid nothing changes. Pure function, unit tested.
     */
    fun emphasizeGrid(kicks: LongArray, strengths: FloatArray, beats: LongArray): FloatArray {
        val out = strengths.copyOf()
        if (kicks.size < 16 || beats.size < 8) return out
        val positions = LongArray(beats.size * 2 - 1) { j ->
            if (j % 2 == 0) beats[j / 2] else (beats[j / 2] + beats[j / 2 + 1]) / 2
        }
        fun onGrid(t: Long): Boolean {
            var lo = 0
            var hi = positions.size - 1
            while (lo < hi) { val mid = (lo + hi) ushr 1; if (positions[mid] < t) lo = mid + 1 else hi = mid }
            var best = kotlin.math.abs(positions[lo] - t)
            if (lo > 0) best = min(best, kotlin.math.abs(positions[lo - 1] - t))
            return best <= GRID_TOLERANCE_US
        }
        var firm = 0
        var firmOn = 0
        for (k in kicks.indices) if (strengths[k] >= .5f && kicks[k] in beats.first()..beats.last()) {
            firm++
            if (onGrid(kicks[k])) firmOn++
        }
        if (firm < 12) return out
        val gaps = LongArray(beats.size - 1) { beats[it + 1] - beats[it] }.also { it.sort() }
        val halfBeat = gaps[gaps.size / 2] / 2.0
        val chance = (2.0 * GRID_TOLERANCE_US / halfBeat).coerceAtMost(1.0)
        val share = firmOn.toDouble() / firm
        if (share < max(MIN_ON_GRID, chance + GRID_MARGIN)) return out
        for (k in kicks.indices) {
            val t = kicks[k]
            if (t < beats.first() - GRID_TOLERANCE_US || t > beats.last() + GRID_TOLERANCE_US) continue
            if (!onGrid(t)) out[k] = strengths[k] * OFF_GRID_WEIGHT
        }
        return out
    }

    const val MIN_ON_GRID = .50
    /** The firm kicks must beat chance (a random time near a grid position) by this much. */
    const val GRID_MARGIN = .30

    /** Click-band (2.5-6 kHz) rise at frame [i]: peak of i..i+2 over the mean power of i-5..i-2. */
    private fun clickRise(clickDb: List<Float>?, i: Int, n: Int): Float {
        if (clickDb == null || clickDb.size < n) return 99f
        var before = 0.0
        var count = 0
        for (k in max(0, i - 5)..max(0, i - 2)) { before += 10.0.pow(clickDb[k] / 10.0); count++ }
        var now = -200f
        for (k in i..min(n - 1, i + 2)) now = max(now, clickDb[k])
        return now - (10.0 * log10(before / max(1, count) + 1e-12)).toFloat()
    }

    fun pick(times: LongArray, scores: List<Float>, lowDb: List<Float>, punchDb: List<Float>,
             midDb: List<Float>, framesPerSecond: Float, sharp: List<Float>? = null,
             clickDb: List<Float>? = null, attackDb: ((Long) -> Float)? = null): Result {
        val n = times.size
        val combined = FloatArray(n) { i ->
            (10.0 * log10(10.0.pow(lowDb[i] / 10.0) + 10.0.pow(punchDb[i] / 10.0) + 1e-12)).toFloat()
        }
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + scores[i]
        val localFrames = max(3, (framesPerSecond / 2f).toInt())
        val f80 = max(1, (.08f * framesPerSecond).roundToInt())
        val f260 = max(f80, (.26f * framesPerSecond).roundToInt())
        val f60 = max(1, (.06f * framesPerSecond).roundToInt())
        val f150 = max(f60 + 1, (.15f * framesPerSecond).roundToInt())
        val candTimes = ArrayList<Long>()
        val candPeaks = ArrayList<Float>()
        val candClick = ArrayList<Float>()    // click rise in dB (rule 7)
        val candTonal = ArrayList<Boolean>()  // low end still sounding 80-260 ms later
        val bassNotes = ArrayList<Long>()
        // Sub-bass rise against the loudest of frames i-5..i-2, the same lag as the novelty.
        val subRise = FloatArray(n) { i ->
            if (i < 2) 0f else {
                var ref = -200f
                for (k in max(0, i - 5)..i - 2) ref = max(ref, lowDb[k])
                (lowDb[i] - ref).coerceAtLeast(0f)
            }
        }
        var lastAccepted = Long.MIN_VALUE / 2
        for (i in 2 until n - 2) {
            val score = scores[i]
            if (score < .23f) continue
            // Earliest frame of a plateau: the attack starts there, not where the
            // novelty curve finally stops rising a hop or two later.
            if (score < scores[i - 1] || score < scores[i + 1] || score < scores[i - 2] || score < scores[i + 2]) continue
            val low = max(0, i - localFrames)
            val high = min(n, i + localFrames + 1)
            val neighborhood = ((prefix[high] - prefix[low] - score) / max(1, high - low - 1)).toFloat()
            if (score <= max(.23f, neighborhood * 1.9f + .14f)) continue
            var peak = -200f
            for (k in max(0, i - 1)..min(n - 1, i + 3)) peak = max(peak, combined[k])
            if (peak < ABS_FLOOR_DB) continue
            var before = 0.0
            var count = 0
            for (k in max(0, i - 5)..max(0, i - 2)) { before += 10.0.pow(combined[k] / 10.0); count++ }
            val rise = peak - (10.0 * log10(before / max(1, count) + 1e-12)).toFloat()
            // Dense phonk: a long 808 keeps the sub-bass up, so the kick barely rises
            // in the combined band; its punch (120-300 Hz) still jumps. Accept either.
            var punchBefore = 0.0
            for (k in max(0, i - 5)..max(0, i - 2)) punchBefore += 10.0.pow(punchDb[k] / 10.0)
            var punchNow = -200f
            for (k in i..min(n - 1, i + 2)) punchNow = max(punchNow, punchDb[k])
            val punchRise = punchNow - (10.0 * log10(punchBefore / max(1, count) + 1e-12)).toFloat()
            if (rise < MIN_RISE_DB && punchRise < MIN_PUNCH_RISE_DB) continue
            // Mean power, not the minimum: beating between two bass notes dips for a
            // few milliseconds and must not look like a kick that died away.
            var tail = 0.0
            var tailCount = 0
            for (k in min(n - 1, i + f80)..min(n - 1, i + f260)) { tail += 10.0.pow(combined[k] / 10.0); tailCount++ }
            val after = (10.0 * log10(tail / max(1, tailCount) + 1e-12)).toFloat()
            var punchPeak = -200f
            var lowPeak = -200f
            for (k in i..min(n - 1, i + 2)) punchPeak = max(punchPeak, punchDb[k])
            for (k in i..min(n - 1, i + 3)) lowPeak = max(lowPeak, lowDb[k])
            var midPeak = -200f
            for (k in i..min(n - 1, i + 2)) midPeak = max(midPeak, midDb[k])
            val moment = times[i].coerceAtLeast(0L)
            // Snare/clap: body above the sub and a noisy mid burst. Not a kick.
            if (punchPeak - lowPeak > SNARE_PUNCH_DB && midPeak - peak > SNARE_MID_DB) continue
            // Snare/cowbell over a held 808: the sub is already loud, so the old
            // body-above-sub test misses it. A real kick makes the low band itself
            // jump; a snare mostly jumps in punch+mid while the low band barely moves.
            var lowBefore = 0.0
            for (k in max(0, i - 5)..max(0, i - 2)) lowBefore += 10.0.pow(lowDb[k] / 10.0)
            val lowRise = lowPeak - (10.0 * log10(lowBefore / max(1, count) + 1e-12)).toFloat()
            if (midPeak - peak > -14f && punchPeak - lowPeak > -4f &&
                lowRise < 5f && punchRise > lowRise + 7f) continue
            // Attack sharpness for a punchless onset: the per-hop sub rise when known.
            var attack = score
            if (sharp != null) { attack = 0f; for (k in max(0, i - 1)..min(n - 1, i + 1)) attack = max(attack, sharp[k]) }
            val punchAttack = punchRise >= PUNCH_ATTACK_DB && punchPeak - lowPeak >= PUNCH_ATTACK_LEVEL_DB
            if (punchPeak - lowPeak < NO_PUNCH_DB && !punchAttack &&
                (peak - after < SUSTAIN_DB || attack < NO_PUNCH_MIN_SCORE) &&
                !returnsAfterGap(i, lowPeak, lowDb, subRise, f60, f150)) {
                bassNotes.add(moment)
                continue
            }
            // A decaying kick may leave a weaker second peak: drop it, keep strong doubles.
            if (candPeaks.isNotEmpty() && moment - lastAccepted < 170_000L) {
                val previous = candPeaks.last()
                if (moment - lastAccepted < 85_000L) {
                    // Same hit seen again a few hops later: keep the EARLIEST attack
                    // time (moving to the stronger later frame made kicks land late),
                    // but let the strength/click reflect the whole hit.
                    if (peak > previous) {
                        candPeaks[candPeaks.lastIndex] = peak
                        candClick[candClick.lastIndex] = max(candClick.last(), clickRise(clickDb, i, n))
                        candTonal[candTonal.lastIndex] = peak - after < SUSTAIN_DB
                    }
                    continue
                }
                // ...unless the fine envelope shows a fresh attack there (1.44.0): a soft
                // 16th right after an accent is a hit, a decay ripple has no attack.
                if (peak < previous - 6f && (attackDb == null || attackDb(moment) < FRESH_ATTACK_DB)) continue
            }
            candTimes.add(moment)
            candPeaks.add(peak)
            candClick.add(clickRise(clickDb, i, n))
            candTonal.add(peak - after < SUSTAIN_DB)
            lastAccepted = moment
        }
        // Rule 7: only where clicking kicks are the norm, so an all-808 track is untouched.
        val clickNorm = if (clickDb == null || candClick.isEmpty()) false
            else candClick.sorted()[candClick.size / 2] >= CLICK_NORM_DB
        val reference = if (candPeaks.isEmpty()) 0f else
            candPeaks.sorted()[((candPeaks.size - 1) * .9f).roundToInt()]
        val keptTimes = ArrayList<Long>()
        val keptStrengths = ArrayList<Float>()
        for (k in candTimes.indices) {
            // Section-adaptive: measured against the loud kicks of the surrounding
            // ±LOCAL_WINDOW_US, never more than LOCAL_SPAN_DB below the track's loud
            // kicks. A calm verse still pulses; it just pulses a bit less than the drop.
            val local = localReference(candTimes, candPeaks, k)
            val ref = max(local, reference - LOCAL_SPAN_DB)
            val strength = strengthOf(candPeaks[k] - ref) *
                (1f - .25f * ((reference - ref) / LOCAL_SPAN_DB).coerceIn(0f, 1f))
            if (strength < MIN_STRENGTH) continue
            // Rule 7 softens, never removes: a weak tonal hit stays at the floor.
            val tonal = clickNorm && candTonal[k] && candClick[k] < CLICK_RISE_DB
            val weighted = if (tonal) (strength * TONAL_WEIGHT).coerceAtLeast(MIN_STRENGTH) else strength
            keptTimes.add(candTimes[k])
            keptStrengths.add(weighted)
        }
        return Result(LongArray(keptTimes.size) { keptTimes[it] },
            FloatArray(keptStrengths.size) { keptStrengths[it] },
            LongArray(bassNotes.size) { bassNotes[it] })
    }
}
