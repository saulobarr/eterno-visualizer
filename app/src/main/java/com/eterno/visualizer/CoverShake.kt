package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Cover Stage beat shake (1.4.0): the camera, the square or the background jolts on
 * the beats the creator picks, never at random times. Every hit is an analysed
 * event of the track (kick, snare or tracked grid beat), and every sample is a pure
 * function of the media time, so the preview and the MP4 shake identically.
 */
enum class CoverShakeTrigger(val label: String) {
    OFF("Desligado"),
    KICK("Todo kick"),
    STRONG_KICK("Só kicks fortes"),
    SNARE("Caixa / palma"),
    BEAT("Todo tempo"),
    DOWNBEAT("1º tempo do compasso"),
    BACKBEAT("Tempos 2 e 4")
}

/** How one hit moves the picture. */
enum class CoverShakeStyle(val label: String, val subtitle: String) {
    PUNCH("Soco", "Um tranco seco numa direção, volta com uma leve sobra e zoom de impacto"),
    RUMBLE("Tremor", "Vibração grave e densa, como um subwoofer sacudindo a câmera"),
    WHIP("Chicote", "Puxão lateral rápido que balança de volta, alternando os lados"),
    TWIST("Giro", "Torção rápida da imagem, alternando o sentido a cada batida"),
    BOUNCE("Quique", "A imagem cai e quica como uma bola, cada quique menor"),
    GLITCH("Glitch", "Saltos travados de posição com separação RGB, estilo vídeo corrompido")
}

/** What the shake moves. */
enum class CoverShakeTarget(val label: String) {
    CAMERA("Câmera inteira"),
    COVER("Só a capa"),
    BACKGROUND("Só o fundo")
}

/**
 * The hits of one track for one trigger choice, sorted by time. Built once when
 * the analysis or the trigger settings change, never per frame.
 */
internal class CoverShakeHits(val timesUs: LongArray, val gains: FloatArray) {
    init { require(timesUs.size == gains.size) }

    val size: Int get() = timesUs.size

    companion object {
        val EMPTY = CoverShakeHits(LongArray(0), FloatArray(0))

        /** Kick strength needed by [CoverShakeTrigger.STRONG_KICK] for a [threshold] (0..1). */
        fun strongKickFloor(threshold: Float): Float = .25f + .60f * threshold.coerceIn(0f, 1f)

        fun build(bus: MusicEventBus, trigger: CoverShakeTrigger, threshold: Float, every: Int): CoverShakeHits {
            val times = ArrayList<Long>()
            val gains = ArrayList<Float>()
            fun take(kind: MusicEventKind, keep: (index: Int, strength: Float) -> Boolean, gain: (Float) -> Float) {
                for (i in 0 until bus.count(kind)) {
                    val s = bus.strengthOf(kind, i)
                    if (keep(i, s)) { times += bus.timeOf(kind, i); gains += gain(s).coerceIn(0f, 1f) }
                }
            }
            // A grid beat carries the section energy (.35..1): quiet parts shake less.
            val kickGain = { s: Float -> .40f + .60f * s.coerceIn(0f, 1f) }
            val gridGain = { s: Float -> s }
            when (trigger) {
                CoverShakeTrigger.OFF -> return EMPTY
                CoverShakeTrigger.KICK -> take(MusicEventKind.KICK, { _, _ -> true }, kickGain)
                CoverShakeTrigger.STRONG_KICK -> {
                    val floor = strongKickFloor(threshold)
                    take(MusicEventKind.KICK, { _, s -> s >= floor }, kickGain)
                }
                CoverShakeTrigger.SNARE -> take(MusicEventKind.SNARE, { _, _ -> true }, gridGain)
                CoverShakeTrigger.BEAT -> take(MusicEventKind.BEAT, { _, _ -> true }, gridGain)
                // Bars assume 4/4 from the first tracked beat, like MusicEventBus.DOWNBEAT.
                CoverShakeTrigger.DOWNBEAT -> take(MusicEventKind.BEAT, { i, _ -> i % 4 == 0 }, gridGain)
                CoverShakeTrigger.BACKBEAT -> take(MusicEventKind.BEAT, { i, _ -> i % 2 == 1 }, gridGain)
            }
            val n = every.coerceIn(1, 8)
            val kept = times.indices.filter { it % n == 0 }
            return CoverShakeHits(LongArray(kept.size) { times[kept[it]] },
                FloatArray(kept.size) { gains[kept[it]] })
        }
    }
}

internal object CoverShake {
    /** out: x, y (frame-height units), roll (rad), zoom (fraction), velocity x, y, RGB split. */
    const val SIZE = 7
    /** How many recent hits may still be ringing at once. */
    const val OVERLAP = 3
    private const val FRAME_SEC = 1f / 30f

    fun frequencyHz(c: CoverStageControls) = 3f + 15f * c.shakeFrequency
    fun decaySec(c: CoverStageControls) = .06f + .54f * c.shakeDecay
    /** Peak travel in frame-height units. */
    fun travel(c: CoverStageControls) = .055f * c.shakeStrength
    fun maxRoll(c: CoverStageControls) = (7f * PI.toFloat() / 180f) * c.shakeRotation * c.shakeStrength
    fun maxZoom(c: CoverStageControls) = .09f * c.shakeStrength

    /** Seconds after which a hit no longer moves anything (< 0.3%). */
    fun tailSec(c: CoverStageControls) = decaySec(c) * (if (c.shakeStyle == CoverShakeStyle.RUMBLE) 7.5f else 6f)

    /**
     * Fixed camera overscan while the camera shake is on, so a jolt never shows the
     * frame edge. Constant (not following the shake) so the picture never pumps.
     */
    fun overscan(c: CoverStageControls, aspect: Float): Float {
        if (c.shakeTrigger == CoverShakeTrigger.OFF || c.shakeTarget != CoverShakeTarget.CAMERA) return 1f
        val a = aspect.coerceIn(.3f, 3f)
        // Each axis needs its own margin: x travel is divided by the aspect in UV.
        val shiftUv = max(travel(c) / a, travel(c)) * 1.15f
        val roll = maxRoll(c) * 1.1f
        return 1f + 2f * shiftUv + roll * (a + 1f / a) * .5f
    }

    /**
     * Sum of the recent hits at [timeUs]; zeros when the shake is off. [scratch] holds
     * at least [SCRATCH] floats owned by the caller (no shared state between renderers).
     */
    fun evaluate(c: CoverStageControls, hits: CoverShakeHits, timeUs: Long, out: FloatArray,
                 scratch: FloatArray = FloatArray(SCRATCH)) {
        out.fill(0f, 0, SIZE)
        if (c.shakeTrigger == CoverShakeTrigger.OFF || c.shakeStrength <= 0f || hits.size == 0) return
        sum(c, hits, timeUs, out, 0, scratch)
        // Velocity since the previous video frame, for the camera's motion smear.
        sum(c, hits, timeUs - (FRAME_SEC * 1_000_000f).toLong(), scratch, 4, scratch)
        out[4] = out[0] - scratch[4]
        out[5] = out[1] - scratch[5]
        // The glitch stays crisp (no smear) and splits the colour channels while it jumps.
        if (c.shakeStyle == CoverShakeStyle.GLITCH) {
            out[4] = 0f; out[5] = 0f
            out[6] = (sqrt(out[0] * out[0] + out[1] * out[1]) * .35f).coerceAtMost(.012f)
        }
    }

    const val SCRATCH = 8

    private fun sum(c: CoverStageControls, hits: CoverShakeHits, timeUs: Long, out: FloatArray, at: Int,
                    sample: FloatArray) {
        val tail = tailSec(c)
        var i = MusicEventBus.floor(hits.timesUs, timeUs)
        var used = 0
        var x = 0f; var y = 0f; var r = 0f; var z = 0f
        while (i >= 0 && used < OVERLAP) {
            val age = (timeUs - hits.timesUs[i]) / 1_000_000f
            if (age > tail) break
            hit(c, age, i, sample)
            val g = hits.gains[i]
            x += sample[0] * g; y += sample[1] * g; r += sample[2] * g; z += sample[3] * g
            i--; used++
        }
        // Overlapping hits never add up past the chosen strength.
        out[at] = soft(x) * travel(c)
        out[at + 1] = soft(y) * travel(c)
        out[at + 2] = soft(r) * maxRoll(c)
        out[at + 3] = soft(z).coerceAtLeast(-.5f) * maxZoom(c)
    }

    /** One unit hit [age] seconds after it landed: x, y, roll, zoom, each about -1..1. */
    fun hit(c: CoverStageControls, age: Float, index: Int, out: FloatArray) {
        out.fill(0f, 0, 4)
        if (age < 0f) return
        val f = frequencyHz(c)
        val d = decaySec(c)
        // 5 ms attack: no one-frame pop at 60 fps, still a hard hit at 30.
        val a = (1f - exp(-age / .005f)) * exp(-age / d)
        val side = if (index % 2 == 0) 1f else -1f
        val tau = 2f * PI.toFloat()
        when (c.shakeStyle) {
            CoverShakeStyle.PUNCH -> {
                val theta = hash(index, 3) * tau
                val spring = cos(tau * .45f * f * age)
                out[0] = cos(theta) * a * spring
                out[1] = sin(theta) * a * spring
                out[2] = side * .35f * a * spring
                out[3] = a
            }
            CoverShakeStyle.RUMBLE -> {
                val ar = (1f - exp(-age / .005f)) * exp(-age / (d * 1.25f))
                val p = hash(index, 5) * tau
                out[0] = ar * (sin(tau * f * age + p) + .6f * sin(tau * 1.73f * f * age + 2.1f * p) +
                    .35f * sin(tau * 2.91f * f * age + 3.3f * p)) / 1.95f
                out[1] = ar * (sin(tau * 1.13f * f * age + 1.7f * p) + .6f * sin(tau * 2.07f * f * age + p) +
                    .35f * sin(tau * 3.31f * f * age + .4f * p)) / 1.95f
                out[2] = ar * .30f * sin(tau * .77f * f * age + p)
                out[3] = ar * .18f
            }
            CoverShakeStyle.WHIP -> {
                val swing = cos(tau * .5f * f * age)
                out[0] = side * a * swing
                out[1] = .12f * a * sin(tau * f * age)
                out[2] = -side * .55f * a * swing
                out[3] = .25f * a
            }
            CoverShakeStyle.TWIST -> {
                val swing = cos(tau * .6f * f * age)
                out[0] = .10f * side * a * swing
                out[1] = 0f
                out[2] = side * a * swing
                out[3] = .40f * a
            }
            CoverShakeStyle.BOUNCE -> {
                val hop = abs(cos(tau * .5f * f * age))
                out[0] = 0f
                out[1] = -a * hop
                out[2] = side * .15f * a * hop
                out[3] = .30f * a * hop
            }
            CoverShakeStyle.GLITCH -> {
                // Held jumps: a new position f·1.5 times a second, some steps snap home.
                val step = floor(age * f * 1.5f).toInt()
                val on = hash(index * 31 + step, 7) > .30f || step == 0
                val held = exp(-(step / (f * 1.5f)) / d)
                if (on) {
                    out[0] = (hash(index * 31 + step, 11) * 2f - 1f) * held
                    out[1] = (hash(index * 31 + step, 13) * 2f - 1f) * .6f * held
                    out[3] = hash(index * 31 + step, 17) * .5f * held
                }
                out[2] = 0f
            }
        }
    }

    /** Soft limiter: exact up to ±.8, then eases into ±1 (overlapping hits never stack up). */
    internal fun soft(v: Float): Float {
        val m = abs(v)
        if (m <= .8f) return v
        val eased = .8f + .2f * tanh((m - .8f) / .2f)
        return if (v < 0f) -eased else eased
    }

    /** Deterministic 0..1 per (index, salt). */
    private fun hash(index: Int, salt: Int): Float {
        var h = index * 0x27d4eb2d + salt * 0x165667b1
        h = (h xor (h ushr 15)) * 0x2c1b3c6d
        h = (h xor (h ushr 12)) * 0x297a2d39
        h = h xor (h ushr 15)
        return (h ushr 8) / 16777216f
    }
}
