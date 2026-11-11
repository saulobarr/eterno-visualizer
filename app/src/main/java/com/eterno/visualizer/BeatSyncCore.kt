package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Audio analysis code without Android dependencies. The timebase is MEDIA TIME, in microseconds.
 * Alpha: mono PCM, 2048-point FFT, 512-sample hop, four onset bands.
 * These heuristics are a starting point, not a trained kick classifier.
 */
internal data class BeatSyncTimeline(
    val timesUs: LongArray,
    val bass: FloatArray,
    val kickTimesUs: LongArray,
    val kickStrengths: FloatArray,
    val sampleRate: Int,
    val durationUs: Long
) {
    init {
        require(timesUs.size == bass.size)
        require(kickTimesUs.size == kickStrengths.size)
    }

    fun sample(mediaTimeUs: Long, sensitivity: Float, out: BeatSyncFrame) {
        out.bass = 0f
        out.kick = 0f
        out.kickAgeMs = -1f
        if (timesUs.isNotEmpty()) {
            val idx = floorIndex(timesUs, mediaTimeUs)
            if (idx >= 0) {
                val next = min(idx + 1, timesUs.lastIndex)
                val a = timesUs[idx]
                val b = timesUs[next]
                val t = if (b <= a) 0f else ((mediaTimeUs - a).toDouble() / (b - a)).toFloat().coerceIn(0f, 1f)
                out.bass = (bass[idx] + (bass[next] - bass[idx]) * t).coerceIn(0f, 1f)
            }
        }
        if (kickTimesUs.isEmpty()) return
        var index = floorIndex(kickTimesUs, mediaTimeUs)
        var inspected = 0
        while (index >= 0 && inspected < 5) {
            val ageUs = mediaTimeUs - kickTimesUs[index]
            if (ageUs > 600_000L) break
            val threshold = (1.30f - sensitivity.coerceIn(0.5f, 2f) * 0.34f).coerceIn(.48f, 1.20f)
            val strength = kickStrengths[index]
            if (strength >= threshold * .35f) {
                val elapsedMs = ageUs / 1000f
                val envelope = strength * exp((-elapsedMs / 125f).toDouble()).toFloat()
                if (envelope > out.kick) {
                    out.kick = envelope.coerceIn(0f, 1f)
                    out.kickAgeMs = elapsedMs
                }
            }
            index--
            inspected++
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
    var kick: Float = 0f
    var kickAgeMs: Float = -1f
}

internal class BeatSyncAnalyzer(private val sampleRate: Int, private val initialTimeUs: Long = 0L) {
    private val size = 2048
    private val hop = 512
    private val ring = FloatArray(size)
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val hann = FloatArray(size) { i -> (0.5 - 0.5 * cos(2.0 * PI * i / (size - 1))).toFloat() }
    private val fft = BeatSyncFft(size)
    private var totalSamples = 0L
    private val times = ArrayList<Long>()
    private val bassDb = ArrayList<Float>()
    private val scores = ArrayList<Float>()
    private var previousLow = -95f
    private var previousPunch = -95f
    private var previousClick = -95f

    init { require(sampleRate in 8000..192000) }

    fun accept(samples: FloatArray, count: Int = samples.size) {
        for (i in 0 until count) {
            ring[(totalSamples % size).toInt()] = samples[i].coerceIn(-1f, 1f)
            totalSamples++
            if (totalSamples >= size && (totalSamples - size) % hop == 0L) analyzeFrame()
        }
    }

    private fun analyzeFrame() {
        val start = (totalSamples % size).toInt()
        for (i in 0 until size) {
            re[i] = ring[(start + i) % size] * hann[i]
            im[i] = 0f
        }
        fft.transform(re, im)
        val low = bandDb(30f, 120f)
        val punch = bandDb(120f, 300f)
        val click = bandDb(2500f, 6000f)
        val nLow = ((low - previousLow).coerceAtLeast(0f) / 7f).coerceAtMost(1.8f)
        val nPunch = ((punch - previousPunch).coerceAtLeast(0f) / 7f).coerceAtMost(1.8f)
        val nClick = ((click - previousClick).coerceAtLeast(0f) / 7f).coerceAtMost(1.8f)
        val novelty = if (nLow + nPunch > .22f) (.62f * nLow + .30f * nPunch + .08f * nClick) else 0f
        val centerSample = totalSamples - size / 2
        times.add(initialTimeUs + centerSample * 1_000_000L / sampleRate)
        bassDb.add(low)
        scores.add(novelty)
        previousLow = low
        previousPunch = punch
        previousClick = click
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
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + scores[i]
        val kickTimes = ArrayList<Long>()
        val strengths = ArrayList<Float>()
        var lastAccepted = Long.MIN_VALUE / 2
        val localFrames = max(3, sampleRate / hop / 2)
        for (i in 2 until n - 2) {
            val score = scores[i]
            if (score < .18f) continue
            if (score < scores[i - 1] || score <= scores[i + 1] || score < scores[i - 2] || score < scores[i + 2]) continue
            val low = max(0, i - localFrames)
            val high = min(n, i + localFrames + 1)
            val neighborhood = ((prefix[high] - prefix[low] - score) / max(1, high - low - 1)).toFloat()
            val threshold = max(.18f, neighborhood * 1.7f + .10f)
            if (score <= threshold) continue
            val moment = timestamps[i].coerceAtLeast(0L)
            // A decaying kick may create a late novelty peak. Compare against
            // recent past only, never against future energy of a legitimate attack.
            if (moment - lastAccepted in 85_000L..450_000L) {
                var earlierPeak = bassDb[i]
                for (j in max(0, i - localFrames)..max(0, i - 3)) {
                    earlierPeak = max(earlierPeak, bassDb[j])
                }
                if (bassDb[i] < earlierPeak - 14f && score < .75f) continue
            }
            val confidence = ((score - threshold) / .52f + .37f).coerceIn(.20f, 1f)
            if (moment - lastAccepted < 85_000L) {
                if (strengths.isNotEmpty() && confidence > strengths.last()) {
                    kickTimes[kickTimes.lastIndex] = moment
                    strengths[strengths.lastIndex] = confidence
                    lastAccepted = moment
                }
                continue
            }
            kickTimes.add(moment)
            strengths.add(confidence)
            lastAccepted = moment
        }
        return BeatSyncTimeline(
            timestamps, bassLevels,
            LongArray(kickTimes.size) { kickTimes[it] },
            FloatArray(strengths.size) { strengths[it] },
            sampleRate,
            max(0L, totalSamples * 1_000_000L / sampleRate)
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
