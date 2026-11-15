package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max

/**
 * Musical event bus (Fase 1.1, Parte IV camada C; ideas 11, 12, 188, 601).
 *
 * One list of timestamped events built once from the analysis timeline. Ears,
 * bottom element, camera, glow and particles all read the SAME events, each
 * with its own [Response]. Every value is a pure function of the media time:
 * no state between frames, so preview at 30 or 60 FPS and the MP4 export
 * produce exactly the same motion (idea 17).
 */
internal enum class MusicEventKind { KICK, SNARE, HAT, DROP, BEAT, DOWNBEAT }

internal class MusicEventBus private constructor(
    private val times: Array<LongArray>,
    private val strengths: Array<FloatArray>,
    private val confidences: Array<FloatArray>,
    val bpm: Float,
    private val beatGrid: LongArray,
    private val timeline: BeatSyncTimeline?
) {
    /**
     * Attack/release shape of one event, in milliseconds.
     * [overshoot] > 0 adds a damped spring bounce on the way back (organic
     * recovery); [bounceHz] sets its frequency.
     */
    data class Response(
        val attackMs: Float = 8f,
        val releaseMs: Float = 220f,
        val overshoot: Float = 0f,
        val bounceHz: Float = 3.5f,
        /** Events weaker than this are ignored by this consumer. */
        val minStrength: Float = 0f
    ) {
        init {
            require(attackMs >= 0f && releaseMs > 0f)
            require(overshoot in 0f..1f)
        }
        /** Window after which an event no longer contributes (< 0.1%). */
        val tailUs: Long get() = ((attackMs + releaseMs * 7f) * 1000f).toLong()

        /** Value of a single unit event [ageMs] after it happened. */
        fun shape(ageMs: Float): Float {
            if (ageMs < 0f) return 0f
            val rise = if (attackMs <= 0f) 1f else (1f - exp(-ageMs / (attackMs / 3f)))
            val decay = exp(-ageMs / releaseMs)
            if (overshoot <= 0f) return rise * decay
            // Damped spring: settles back to 0 through a negative swing whose depth
            // grows with overshoot (0.5 -> about half the peak, damped by release).
            val wobble = cos(2.0 * PI * bounceHz * ageMs / 1000.0).toFloat()
            return rise * decay * (1f - 1.5f * overshoot * (1f - wobble))
        }
    }

    fun count(kind: MusicEventKind): Int = times[kind.ordinal].size
    fun timeOf(kind: MusicEventKind, index: Int): Long = times[kind.ordinal][index]
    fun strengthOf(kind: MusicEventKind, index: Int): Float = strengths[kind.ordinal][index]
    fun confidenceOf(kind: MusicEventKind, index: Int): Float = confidences[kind.ordinal][index]

    /** Index of the last event of [kind] at or before [timeUs], or -1. */
    fun lastIndex(kind: MusicEventKind, timeUs: Long): Int = floor(times[kind.ordinal], timeUs)

    /** Milliseconds since the last event of [kind] (>= [minStrength]), or -1. */
    fun ageMs(kind: MusicEventKind, timeUs: Long, minStrength: Float = 0f): Float {
        val t = times[kind.ordinal]
        val s = strengths[kind.ordinal]
        var i = floor(t, timeUs)
        while (i >= 0) {
            if (s[i] >= minStrength) return (timeUs - t[i]) / 1000f
            i--
        }
        return -1f
    }

    /**
     * Combined response of all recent events of [kind] at [timeUs], 0..1.
     * Overlapping events merge as 1 - prod(1 - x): two kicks on the same frame
     * do not double the impact (Parte VI: "eventos simultâneos não duplicam").
     * With overshoot the result can dip slightly below 0 on the recovery.
     */
    fun envelope(kind: MusicEventKind, timeUs: Long, response: Response): Float {
        val t = times[kind.ordinal]
        val s = strengths[kind.ordinal]
        var i = floor(t, timeUs)
        val oldest = timeUs - response.tailUs
        var keep = 1f
        var negative = 0f
        while (i >= 0 && t[i] >= oldest) {
            val strength = s[i]
            if (strength >= response.minStrength) {
                val v = strength.coerceIn(0f, 1f) * response.shape((timeUs - t[i]) / 1000f)
                if (v >= 0f) keep *= (1f - v.coerceAtMost(1f)) else negative = minOf(negative, v)
            }
            i--
        }
        val positive = 1f - keep
        return if (positive > 0.001f) positive else negative
    }

    /** Beat phase 0..1 (0 = on the beat), continuous between grid beats (idea 601). */
    fun beatPhase(timeUs: Long): Float {
        val grid = beatGrid
        if (grid.size < 2) {
            if (bpm <= 0f || grid.isEmpty() || timeUs < grid[0]) return 0f
            val period = 60_000_000.0 / bpm
            return (((timeUs - grid[0]) % period) / period).toFloat()
        }
        val i = floor(grid, timeUs)
        if (i < 0) return 0f
        val a = grid[i]
        val b = if (i + 1 < grid.size) grid[i + 1] else a + (grid[i] - grid[i - 1])
        if (b <= a) return 0f
        return ((timeUs - a).toFloat() / (b - a)).coerceIn(0f, 0.9999f)
    }

    /** Section energy 0..1 (slow), for rest vs. drop decisions. */
    fun energy(timeUs: Long): Float {
        val tl = timeline ?: return 0f
        val src = if (tl.intensity.isNotEmpty()) tl.intensity else tl.bass
        if (tl.timesUs.isEmpty()) return 0f
        val i = floor(tl.timesUs, timeUs).coerceIn(0, tl.timesUs.lastIndex)
        return src[i].coerceIn(0f, 1f)
    }

    /** True in silence or near-silence: consumers should rest cleanly (idea 10). */
    fun isSilent(timeUs: Long, threshold: Float = 0.06f): Boolean = energy(timeUs) < threshold

    companion object {
        /** Kicks below this strength are dropped from the bus as noise. */
        const val MIN_KICK = 0.12f

        fun from(timeline: BeatSyncTimeline): MusicEventBus {
            val r = timeline.rhythm
            val k = MusicEventKind.values()
            val times = arrayOfNulls<LongArray>(k.size)
            val strengths = arrayOfNulls<FloatArray>(k.size)
            val conf = arrayOfNulls<FloatArray>(k.size)

            // Kicks: strength from the analyzer; confidence = how far above the noise floor.
            val keep = timeline.kickStrengths.indices.filter { timeline.kickStrengths[it] >= MIN_KICK }
            times[MusicEventKind.KICK.ordinal] = LongArray(keep.size) { timeline.kickTimesUs[keep[it]] }
            strengths[MusicEventKind.KICK.ordinal] = FloatArray(keep.size) { timeline.kickStrengths[keep[it]] }
            conf[MusicEventKind.KICK.ordinal] = FloatArray(keep.size) {
                ((timeline.kickStrengths[keep[it]] - MIN_KICK) / (1f - MIN_KICK)).coerceIn(0f, 1f)
            }

            fun fill(kind: MusicEventKind, src: LongArray, strength: (Long) -> Float, confidence: Float) {
                times[kind.ordinal] = src.copyOf()
                strengths[kind.ordinal] = FloatArray(src.size) { strength(src[it]) }
                conf[kind.ordinal] = FloatArray(src.size) { confidence }
            }
            fun energyAt(t: Long): Float {
                if (timeline.timesUs.isEmpty()) return 0.6f
                val i = floor(timeline.timesUs, t).coerceIn(0, timeline.timesUs.lastIndex)
                val src = if (timeline.intensity.isNotEmpty()) timeline.intensity else timeline.bass
                return (0.35f + 0.65f * src[i]).coerceIn(0f, 1f)
            }
            fill(MusicEventKind.SNARE, r.snareTimesUs, ::energyAt, 0.6f)
            fill(MusicEventKind.HAT, r.hatTimesUs, { energyAt(it) * 0.6f }, 0.5f)
            fill(MusicEventKind.DROP, r.dropTimesUs, { 1f }, 0.7f)
            fill(MusicEventKind.BEAT, r.beatGridUs, ::energyAt, if (r.bpm > 0f) 0.7f else 0f)
            // Downbeats: every 4th grid beat, assuming 4/4 (phonk/trap/funk).
            val down = LongArray((r.beatGridUs.size + 3) / 4) { r.beatGridUs[it * 4] }
            fill(MusicEventKind.DOWNBEAT, down, ::energyAt, if (r.bpm > 0f) 0.4f else 0f)

            @Suppress("UNCHECKED_CAST")
            return MusicEventBus(times as Array<LongArray>, strengths as Array<FloatArray>,
                conf as Array<FloatArray>, r.bpm, r.beatGridUs, timeline)
        }

        /** Bus for tests and for tracks still being analysed. */
        fun empty(): MusicEventBus = MusicEventBus(
            Array(MusicEventKind.values().size) { LongArray(0) },
            Array(MusicEventKind.values().size) { FloatArray(0) },
            Array(MusicEventKind.values().size) { FloatArray(0) },
            0f, LongArray(0), null)

        internal fun floor(values: LongArray, t: Long): Int {
            var lo = 0
            var hi = values.lastIndex
            var found = -1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                if (values[mid] <= t) { found = mid; lo = mid + 1 } else hi = mid - 1
            }
            return found
        }
    }
}

/** Deterministic seeded noise in [-1, 1] for "natural motion noise" (idea 31, 395). */
internal object SeededNoise {
    fun value(seed: Int, x: Double): Float {
        val i = kotlin.math.floor(x).toLong()
        val f = x - i
        val u = f * f * (3 - 2 * f)
        return (lerp(hash(seed, i), hash(seed, i + 1), u)).toFloat()
    }

    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t

    private fun hash(seed: Int, i: Long): Double {
        var h = i * 0x9E3779B97F4A7C15uL.toLong() + seed * 0x632BE59BD9B4E019uL.toLong()
        h = (h xor (h ushr 30)) * -0x40a7b892e31b1a47L
        h = (h xor (h ushr 27)) * -0x6b2fb644ecceee15L
        h = h xor (h ushr 31)
        return ((h ushr 11).toDouble() / (1L shl 53).toDouble()) * 2.0 - 1.0
    }

    /** Smooth multi-octave noise, about [-1, 1]. */
    fun fbm(seed: Int, x: Double, octaves: Int = 3): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1.0
        var norm = 0f
        repeat(octaves) { o ->
            sum += amp * value(seed + o * 101, x * freq)
            norm += amp
            amp *= 0.5f
            freq *= 2.0
        }
        return sum / max(norm, 1e-6f)
    }
}
