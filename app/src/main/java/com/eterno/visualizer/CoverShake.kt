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
enum class CoverShakeStyle(val label: String, val subtitle: String, val depth3d: Boolean) {
    PUNCH("Soco", "Um tranco seco numa direção, volta com uma leve sobra e zoom de impacto"),
    RUMBLE("Tremor", "Vibração grave e densa, como um subwoofer sacudindo a câmera"),
    WHIP("Chicote", "Puxão lateral rápido que balança de volta, alternando os lados"),
    TWIST("Giro", "Torção rápida da imagem, alternando o sentido a cada batida"),
    BOUNCE("Quique", "A imagem cai e quica como uma bola, cada quique menor"),
    GLITCH("Glitch", "Saltos travados de posição com separação RGB, estilo vídeo corrompido"),
    // 1.22.0: shakes with depth (they tilt the cover in 3D and split the layers).
    SLAM("Pancada 3D", "A capa vem para cima da câmera, inclina para frente e volta com mola", true),
    SWING("Porta 3D", "A capa gira no eixo como uma porta batendo, alternando os lados", true),
    PARALLAX("Paralaxe", "Fundo e capa se movem em profundidades diferentes, como câmera real", true),
    QUAKE("Terremoto", "Tremor pesado e lento de baixo para cima, com a capa balançando em 3D", true),
    DOLLY("Dolly zoom", "Empurrão de câmera: a capa cresce e o fundo recua, sem tremer", true),
    SPIRAL("Espiral", "A imagem faz um pequeno giro em espiral que se fecha, com inclinação 3D", true),
    // 1.33.0
    HEADBANG("Headbang 3D", "A capa acena para frente na batida, como uma cabeça no show", true),
    JELLY("Gelatina 3D", "Balança mole em 3D, inclinando para os lados e para frente até parar", true),
    IMPACT("Impacto", "Pancada que vem com tudo para a câmera e volta, separando fundo e capa", true);

    constructor(label: String, subtitle: String) : this(label, subtitle, false)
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

        /**
         * Block 84: the shake follows the SAME source the creator picked in
         * "Reação ao beat". Before, it always used the detected kicks, so with
         * "Som direto" (the default, and "Tudo" band) the lines/visualizers
         * reacted to the sound itself while the shake waited for the kick
         * list — on some tracks the two disagreed and the shake looked late
         * or random. DIRECT takes the attacks of the direct signal (the
         * chosen band: Kick/Grave/Médio/Tudo); MIXED merges both, deduped so
         * one hit never shakes twice; EVENTS keeps the detected kicks.
         * Grid triggers (beat/downbeat/backbeat) stay on the tracked grid in
         * every mode, and without a direct signal everything falls back to
         * the detected events.
         */
        fun buildForMode(bus: MusicEventBus, signal: PunchSignal?, cIn: CoverStageControls): CoverShakeHits {
            // One shared hit list for shake, particles and the stage kick clock:
            // built even when the shake itself is off (evaluate still zeroes it).
            val c = if (cIn.shakeTrigger == CoverShakeTrigger.OFF)
                cIn.copy(shakeTrigger = CoverShakeTrigger.KICK) else cIn
            val events = build(bus, c.shakeTrigger, c.shakeThreshold, c.shakeEvery)
            val grid = c.shakeTrigger == CoverShakeTrigger.BEAT ||
                c.shakeTrigger == CoverShakeTrigger.DOWNBEAT ||
                c.shakeTrigger == CoverShakeTrigger.BACKBEAT
            if (grid || c.reactMode == CoverReactMode.EVENTS ||
                signal == null || !signal.available) return events
            // Snare trigger listens to the mid band; kick triggers to the chosen band.
            val band = if (c.shakeTrigger == CoverShakeTrigger.SNARE) PunchBand.MID else CoverReact.band(c)
            val gate = .45f * (1f - c.beatSensitivity.coerceIn(0f, 1f))
            // Block 88: native live in the lab uses the upgraded
            // multi-band adaptive analyzer; every other path (official
            // app included) keeps the block-85 flux detector untouched.
            val nativeLab = AveeSyncTest.enabled &&
                c.player3d.custom.syncLabMode == SyncLabMode.NATIVE_LIVE
            val (times, gains) = if (nativeLab)
                signal.attackHitsNative(band, c.reactHit, gate)
            else signal.attackHits(band, c.reactHit, gate)
            val floor = if (c.shakeTrigger == CoverShakeTrigger.STRONG_KICK)
                strongKickFloor(c.shakeThreshold) else 0f
            val directTimes = ArrayList<Long>()
            val directGains = ArrayList<Float>()
            for (i in times.indices) {
                if (gains[i] < floor) continue
                directTimes += times[i]
                directGains += (.40f + .60f * gains[i]).coerceIn(0f, 1f)
            }
            val n = c.shakeEvery.coerceIn(1, 8)
            val direct = CoverShakeHits(
                LongArray(directTimes.size) { directTimes[it] },
                FloatArray(directGains.size) { directGains[it] })
                .let { h ->
                    if (n == 1) h else {
                        val kept = h.timesUs.indices.filter { it % n == 0 }
                        CoverShakeHits(LongArray(kept.size) { h.timesUs[kept[it]] },
                            FloatArray(kept.size) { h.gains[kept[it]] })
                    }
                }
            if (c.reactMode != CoverReactMode.MIXED) return when {
                direct.size > 0 -> direct
                // Teste Sync Avee modes: detected kicks must never leak
                // back in as a fallback (block 88 keeps them in the
                // timeline only for the native live mode).
                AveeSyncTest.enabled &&
                    c.player3d.custom.syncLabMode != SyncLabMode.NATIVE_LIVE -> direct
                else -> events
            }
            return merge(events, direct)
        }

        /**
         * MIXED: union of both sources; hits closer than 70 ms are one hit.
         * Block 85: the DIRECT hit's time wins the merge — it is the audible
         * attack itself, while a detected kick nearby may sit early or late
         * and must never pull the shake off the sound. Detected kicks only
         * add hits the direct signal did not see.
         */
        fun merge(a: CoverShakeHits, b: CoverShakeHits): CoverShakeHits {
            if (a.size == 0) return b
            if (b.size == 0) return a
            val times = ArrayList<Long>()
            val gains = ArrayList<Float>()
            val fromDirect = ArrayList<Boolean>()
            var i = 0; var j = 0
            while (i < a.size || j < b.size) {
                val takeA = j >= b.size || (i < a.size && a.timesUs[i] <= b.timesUs[j])
                val t = if (takeA) a.timesUs[i] else b.timesUs[j]
                val g = if (takeA) a.gains[i] else b.gains[j]
                if (takeA) i++ else j++
                val last = times.lastOrNull()
                if (last != null && t - last < 70_000L) {
                    if (g > gains[gains.lastIndex]) gains[gains.lastIndex] = g
                    if (!takeA && !fromDirect[fromDirect.lastIndex]) {
                        times[times.lastIndex] = t
                        fromDirect[fromDirect.lastIndex] = true
                    }
                } else { times += t; gains += g; fromDirect += !takeA }
            }
            return CoverShakeHits(LongArray(times.size) { times[it] },
                FloatArray(gains.size) { gains[it] })
        }

        /** Recent hits as particle bursts (age sec, strength, seed), newest first. */
        fun bursts(hits: CoverShakeHits, timeUs: Long, age: FloatArray,
                   strength: FloatArray, seed: FloatArray): Int {
            var i = MusicEventBus.floor(hits.timesUs, timeUs)
            var n = 0
            while (i >= 0 && n < age.size) {
                val a = (timeUs - hits.timesUs[i]) / 1_000_000f
                if (a > 2.5f) break
                age[n] = a; strength[n] = hits.gains[i]
                seed[n] = ((i * 2654435761L) % 1000) / 1000f
                n++; i--
            }
            return n
        }

        /** Age (ms) and gain of the latest hit at [timeUs], or -1 when none yet. */
        fun latest(hits: CoverShakeHits, timeUs: Long): Pair<Float, Float> {
            val i = MusicEventBus.floor(hits.timesUs, timeUs)
            if (i < 0) return -1f to 0f
            return (timeUs - hits.timesUs[i]) / 1000f to hits.gains[i]
        }
    }
}

internal object CoverShake {
    /**
     * out: x, y (frame-height units), roll (rad), zoom (fraction), velocity x, y, RGB split,
     * then (1.22.0) cover yaw, pitch (rad) and layer parallax (0..~1.6).
     */
    const val SIZE = 10
    /** Values one unit hit writes: x, y, roll, zoom, yaw, pitch, parallax. */
    const val HIT = 7
    /** How many recent hits may still be ringing at once. */
    const val OVERLAP = 3
    private const val FRAME_SEC = 1f / 30f

    fun frequencyHz(c: CoverStageControls) = 3f + 15f * c.shakeFrequency
    fun decaySec(c: CoverStageControls) = .06f + .54f * c.shakeDecay
    /** Peak travel in frame-height units. */
    fun travel(c: CoverStageControls) = .055f * c.shakeStrength
    fun maxRoll(c: CoverStageControls) = (7f * PI.toFloat() / 180f) * c.shakeRotation * c.shakeStrength
    fun maxZoom(c: CoverStageControls) = .09f * c.shakeStrength
    /** Peak 3D tilt of the cover (rad), scaled by "Profundidade 3D". */
    fun maxTilt(c: CoverStageControls) = .42f * c.shakeStrength * c.shakeDepth

    /** Seconds after which a hit no longer moves anything (< 0.3%). */
    fun tailSec(c: CoverStageControls) = decaySec(c) * when (c.shakeStyle) {
        CoverShakeStyle.RUMBLE -> 7.5f
        CoverShakeStyle.QUAKE -> 8f
        CoverShakeStyle.JELLY -> 7f
        else -> 6f
    }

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
    /**
     * Teste Sync / AveePlayer way: no hit list at all. Displacement is a pure
     * function of the same continuous drive that moves the lines/bars at
     * this media time: attack raises it instantly, the envelope release
     * brings it back. Sustained bass vibrates; silence rests.
     */
    fun evaluateContinuous(c: CoverStageControls, drive: Float, timeUs: Long, out: FloatArray) {
        out.fill(0f, 0, SIZE)
        if (c.shakeTrigger == CoverShakeTrigger.OFF || c.shakeStrength <= 0f) return
        val amp = drive.coerceIn(0f, 1.2f)
        if (amp <= .001f) return
        val t = timeUs / 1_000_000f
        val phase = 2f * PI.toFloat() * frequencyHz(c) * t
        val x = soft(amp * sin(phase))
        val y = soft(amp * cos(phase * 1.13f + .7f))
        out[0] = x * travel(c)
        out[1] = y * travel(c)
        out[2] = soft(amp * sin(phase * .77f)) * maxRoll(c)
        out[3] = amp * maxZoom(c)
        out[6] = if (c.shakeStyle == CoverShakeStyle.GLITCH)
            (sqrt(out[0] * out[0] + out[1] * out[1]) * .35f).coerceAtMost(.012f) else 0f
        out[7] = soft(amp * sin(phase * .91f + 1.1f)) * maxTilt(c)
        out[8] = soft(amp * cos(phase * 1.07f)) * maxTilt(c)
        out[9] = amp.coerceIn(0f, 1f) * c.shakeDepth
    }

    /**
     * Sync lab (Teste Sync): three comparable shakes on the same stretch.
     * AVEE_PURE is the continuous tremble of the first test build (founder:
     * "parece que não tem shake, fica só tremendo"). AVEE_PUNCH keeps the
     * Avee envelope for lines/bars and adds a real punch: hits are attack
     * flux of that same envelope (first frame of the rise, no kick list,
     * no grid, no prediction), evaluated with the normal hit spring.
     * ETERNO_PUNCH mixes both: punch plus a share of continuous tremble.
     */
    fun evaluateLab(c: CoverStageControls, mode: SyncLabMode, hits: CoverShakeHits,
                    drive: Float, timeUs: Long, out: FloatArray,
                    scratch: FloatArray = FloatArray(SCRATCH)) {
        when (mode) {
            SyncLabMode.AVEE_PURE -> evaluateContinuous(c, drive, timeUs, out)
            SyncLabMode.AVEE_PUNCH, SyncLabMode.NATIVE_LIVE ->
                evaluate(c, hits, timeUs, out, scratch)
            SyncLabMode.ETERNO_PUNCH -> {
                evaluate(c, hits, timeUs, out, scratch)
                val cont = FloatArray(SIZE)
                evaluateContinuous(c, drive, timeUs, cont)
                for (i in 0 until SIZE) out[i] += cont[i] * .35f
            }
        }
    }

    fun evaluate(c: CoverStageControls, hits: CoverShakeHits, timeUs: Long, out: FloatArray,
                 scratch: FloatArray = FloatArray(SCRATCH)) {
        out.fill(0f, 0, SIZE)
        if (c.shakeTrigger == CoverShakeTrigger.OFF || c.shakeStrength <= 0f || hits.size == 0) return
        sum(c, hits, timeUs, out, 0, scratch, full = true)
        // Velocity since the previous video frame, for the camera's motion smear.
        sum(c, hits, timeUs - (FRAME_SEC * 1_000_000f).toLong(), scratch, HIT, scratch, full = false)
        out[4] = out[0] - scratch[HIT]
        out[5] = out[1] - scratch[HIT + 1]
        // The glitch stays crisp (no smear) and splits the colour channels while it jumps.
        if (c.shakeStyle == CoverShakeStyle.GLITCH) {
            out[4] = 0f; out[5] = 0f
            out[6] = (sqrt(out[0] * out[0] + out[1] * out[1]) * .35f).coerceAtMost(.012f)
        }
    }

    const val SCRATCH = HIT + 4

    private fun sum(c: CoverStageControls, hits: CoverShakeHits, timeUs: Long, out: FloatArray, at: Int,
                    sample: FloatArray, full: Boolean) {
        val tail = tailSec(c)
        var i = MusicEventBus.floor(hits.timesUs, timeUs)
        var used = 0
        var x = 0f; var y = 0f; var r = 0f; var z = 0f
        var yaw = 0f; var pitch = 0f; var par = 0f
        while (i >= 0 && used < OVERLAP) {
            val age = (timeUs - hits.timesUs[i]) / 1_000_000f
            if (age > tail) break
            hit(c, age, i, sample)
            // Block 84: the newest hit owns the shake. Older hits still
            // ringing (long decay, fast beats) are damped hard, so their
            // leftover motion never reads as a shake on the wrong beat.
            val g = hits.gains[i] * when (used) { 0 -> 1f; 1 -> .30f; else -> .12f }
            x += sample[0] * g; y += sample[1] * g; r += sample[2] * g; z += sample[3] * g
            yaw += sample[4] * g; pitch += sample[5] * g; par = max(par, sample[6] * g)
            i--; used++
        }
        // Overlapping hits never add up past the chosen strength.
        out[at] = soft(x) * travel(c)
        out[at + 1] = soft(y) * travel(c)
        out[at + 2] = soft(r) * maxRoll(c)
        out[at + 3] = soft(z).coerceAtLeast(-.5f) * maxZoom(c)
        if (full) {
            out[7] = soft(yaw) * maxTilt(c)
            out[8] = soft(pitch) * maxTilt(c)
            out[9] = par.coerceIn(0f, 1.6f) * c.shakeDepth
        }
    }

    /**
     * One unit hit [age] seconds after it landed: x, y, roll, zoom, yaw, pitch (each
     * about -1..1) and parallax (0..~1.6). The flat styles get their depth from their
     * own motion: the cover leans the way it is pushed.
     */
    fun hit(c: CoverStageControls, age: Float, index: Int, out: FloatArray) {
        out.fill(0f, 0, HIT)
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
            CoverShakeStyle.SLAM -> {
                val spring = cos(tau * .40f * f * age)
                out[0] = .15f * side * a * spring
                out[1] = -.30f * a * spring
                out[2] = side * .20f * a * spring
                out[3] = 1.30f * a * spring
                out[5] = -a * spring
                out[6] = 1.3f * a
            }
            CoverShakeStyle.SWING -> {
                val swing = cos(tau * .5f * f * age)
                out[0] = .30f * side * a * swing
                out[2] = -side * .15f * a * swing
                out[3] = .15f * a
                out[4] = side * a * swing
                out[6] = .8f * a
            }
            CoverShakeStyle.PARALLAX -> {
                val theta = hash(index, 19) * tau
                val spring = cos(tau * .35f * f * age)
                out[0] = cos(theta) * a * spring
                out[1] = sin(theta) * .7f * a * spring
                out[3] = .20f * a
                out[4] = .45f * cos(theta) * a * spring
                out[5] = -.45f * sin(theta) * a * spring
                out[6] = 1.6f * a
            }
            CoverShakeStyle.QUAKE -> {
                val aq = (1f - exp(-age / .02f)) * exp(-age / (d * 1.3f))
                val p = hash(index, 23) * tau
                val lf = .35f * f
                out[0] = aq * .45f * sin(tau * lf * 1.3f * age + p)
                out[1] = aq * (sin(tau * lf * age + p) + .5f * sin(tau * lf * 2.2f * age + 1.9f * p)) / 1.5f
                out[2] = aq * .45f * sin(tau * lf * .8f * age + 2.4f * p)
                out[3] = .15f * aq
                out[4] = aq * .5f * sin(tau * lf * .9f * age + .7f * p)
                out[5] = aq * .7f * sin(tau * lf * 1.1f * age + 1.3f * p)
                out[6] = .9f * aq
            }
            CoverShakeStyle.DOLLY -> {
                // Smooth push in and ease back (no spring): the picture travels in depth.
                val rise = 1f - exp(-age / .06f)
                val back = exp(-age / (d * 1.4f))
                val k = rise * back
                out[3] = 1.4f * k
                out[5] = -.25f * k
                out[6] = 1.6f * k
            }
            CoverShakeStyle.SPIRAL -> {
                val turn = tau * .5f * f * age * side
                out[0] = a * cos(turn)
                out[1] = a * sin(turn)
                out[2] = side * .6f * a
                out[3] = .30f * a
                out[4] = .6f * a * sin(turn)
                out[5] = -.6f * a * cos(turn)
                out[6] = .9f * a
            }
            // 1.33.0: written just below.
            CoverShakeStyle.HEADBANG, CoverShakeStyle.JELLY, CoverShakeStyle.IMPACT -> Unit
        }
        when (c.shakeStyle) {
            CoverShakeStyle.HEADBANG -> {
                // A fast nod down and a slower return with a small rebound.
                val nod = (1f - exp(-age / .012f)) * exp(-age / (d * .9f)) * cos(tau * .30f * f * age)
                out[1] = -.35f * nod
                out[3] = .30f * nod
                out[5] = -1.0f * nod
                out[4] = .12f * side * nod
                out[6] = .8f * abs(nod)
            }
            CoverShakeStyle.JELLY -> {
                val aj = (1f - exp(-age / .01f)) * exp(-age / (d * 1.15f))
                out[4] = side * aj * sin(tau * .65f * f * age + .4f)
                out[5] = aj * .75f * sin(tau * .85f * f * age + 1.2f)
                out[2] = side * .20f * aj * sin(tau * .65f * f * age)
                out[3] = .15f * aj * cos(tau * .85f * f * age)
                out[0] = .25f * side * aj * sin(tau * .65f * f * age + .4f)
                out[6] = .7f * aj
            }
            CoverShakeStyle.IMPACT -> {
                // Square of the envelope: a hard, short hit towards the lens.
                val ai = a * a
                val theta = hash(index, 29) * tau
                val jitter = cos(tau * .9f * f * age)
                out[0] = .30f * cos(theta) * a * jitter
                out[1] = .30f * sin(theta) * a * jitter
                out[3] = 2.0f * ai
                out[5] = -.40f * ai
                out[6] = 1.6f * a
            }
            else -> Unit
        }
        if (!c.shakeStyle.depth3d) {
            // Flat styles: with "Profundidade 3D" up, the cover leans with the push.
            out[4] = .9f * out[0]
            out[5] = -.9f * out[1]
            out[6] = .7f * abs(a)
        }
    }

    /** Soft limiter: exact up to ±.8, then eases into ±1 (overlapping hits never stack up). */
    /**
     * 1.33.0: constant extra zoom of the background against the parallax of a deep shake
     * (the background slides and pulls back against the cover). 1 when the shake doesn't
     * move the background through depth.
     */
    fun bgGuard(c: CoverStageControls, aspect: Float): Float {
        if (c.shakeTrigger == CoverShakeTrigger.OFF || c.shakeDepth <= 0f) return 1f
        val par = 1.6f * c.shakeDepth
        val asp = aspect.coerceIn(.3f, 3f)
        val (travel, deficit) = when (c.shakeTarget) {
            CoverShakeTarget.CAMERA -> travel(c) * .5f * par to maxZoom(c) * 2f * .35f * par
            CoverShakeTarget.COVER -> travel(c) * .35f * par to 0f
            CoverShakeTarget.BACKGROUND -> return 1f
        }
        return 1f + 2f * max(travel / asp, travel) * 1.1f + deficit.coerceAtMost(.5f)
    }

    /** Soft limit at [limit]: linear up to 80%, then eased so a peak never sticks at the edge. */
    fun softLimit(v: Float, limit: Float): Float = if (limit <= 0f) 0f else soft(v / limit) * limit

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
