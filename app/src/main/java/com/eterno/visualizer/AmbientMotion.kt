package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure motion math of the Ambient Studio (no Android types, JVM-testable).
 *
 * Seamless loop rule: every value is a function of the loop phase u in [0,1)
 * built only from periods that divide the loop (integer cycles). At u = 0 and
 * u -> 1 every value is identical, so the encoded loop can be repeated for an
 * hour without a visible seam.
 */
internal object AmbientMotion {
    private const val TAU = 2.0 * PI

    /** Loop phase of a media time. */
    fun phase(timeSeconds: Double, loopSeconds: Int): Double {
        val l = loopSeconds.coerceAtLeast(1).toDouble()
        return ((timeSeconds / l) % 1.0 + 1.0) % 1.0
    }

    /** Whole number of cycles in the loop closest to [speed] cycles per [periodSeconds]. */
    fun cycles(loopSeconds: Int, speed: Float, periodSeconds: Float): Int {
        val raw = loopSeconds * speed.coerceAtLeast(0f) / periodSeconds.coerceAtLeast(.05f)
        return max(1, raw.roundToInt())
    }

    private fun smoothstep(e0: Double, e1: Double, x: Double): Double {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    /**
     * Rotation in degrees of a hanging element.
     * PENDULUM: continuous swing with a small second harmonic (never a pure sine).
     * CHIME: a strike that decays, repeated each cycle; zero at both ends of the cycle.
     * SWAY: gentle lagging motion for ribbons, branches, secondary parts.
     */
    fun swingDegrees(anim: AmbientAnim, u: Double, loopSeconds: Int, amount: Float, speed: Float, phase: Float): Float {
        val a = amount.coerceIn(0f, 2f)
        if (a == 0f) return 0f
        return when (anim) {
            AmbientAnim.PENDULUM -> {
                val k = cycles(loopSeconds, speed, 2.6f)
                val x = TAU * k * u + phase
                (a * 12.0 * (sin(x) + .18 * sin(2 * x + .7))).toFloat()
            }
            AmbientAnim.CHIME -> {
                val k = cycles(loopSeconds, speed, 5f)
                val tau = ((k * u + phase / TAU) % 1.0 + 1.0) % 1.0
                val envelope = exp(-4.0 * tau) * (1 - smoothstep(.82, 1.0, tau))
                (a * 16.0 * envelope * sin(TAU * 4 * tau)).toFloat()
            }
            AmbientAnim.SWAY -> {
                val k = cycles(loopSeconds, speed, 4f)
                val x = TAU * k * u + phase
                (a * 4.0 * (sin(x) + .25 * sin(3 * x + 1.3))).toFloat()
            }
            else -> 0f
        }
    }

    /**
     * Pose of an element at loop phase [u], written into [out] =
     * {rotation degrees, vertical lift (fraction of height), scale multiplier, alpha multiplier}.
     * The single source for preview, export and the frame-plan review tool.
     */
    fun elementPose(e: AmbientElement, u: Double, loopSeconds: Int, out: FloatArray) {
        var angle = e.rotation; var lift = 0f; var scale = 1f; var alpha = 1f
        when (e.anim) {
            AmbientAnim.PENDULUM, AmbientAnim.CHIME, AmbientAnim.SWAY ->
                angle += swingDegrees(e.anim, u, loopSeconds, e.animAmount, e.animSpeed, e.animPhase)
            AmbientAnim.FLOAT -> lift = floatOffset(u, loopSeconds, e.animAmount, e.animSpeed, e.animPhase)
            AmbientAnim.BREATHE -> scale = 1f + .025f * e.animAmount * (breathe(u, loopSeconds, e.animSpeed, e.animPhase) - .5f) * 2f
            AmbientAnim.FLICKER -> alpha = flicker(u, loopSeconds, e.animSpeed, e.animPhase).coerceAtMost(1f)
            AmbientAnim.NONE -> Unit
        }
        out[0] = angle; out[1] = lift; out[2] = scale; out[3] = alpha
    }

    /** Vertical offset (fraction of the design height) for FLOAT. */
    fun floatOffset(u: Double, loopSeconds: Int, amount: Float, speed: Float, phase: Float): Float {
        val k = cycles(loopSeconds, speed, 5f)
        return (amount.coerceIn(0f, 2f) * .008 * sin(TAU * k * u + phase)).toFloat()
    }

    /** 0..1 pulse for BREATHE (scale/light) elements. */
    fun breathe(u: Double, loopSeconds: Int, speed: Float, phase: Float): Float {
        val k = cycles(loopSeconds, speed, 6f)
        return (.5 + .5 * sin(TAU * k * u + phase)).toFloat()
    }

    /** Candle / firelight intensity around 1 (periodic noise from integer harmonics). */
    fun flicker(u: Double, loopSeconds: Int, speed: Float, phase: Float): Float {
        val k = cycles(loopSeconds, speed, 1.2f)
        val x = TAU * k * u + phase
        val n = (sin(x) + .6 * sin(3 * x + 1.1) + .35 * sin(7 * x + 2.3) + .2 * sin(13 * x + .4)) / 2.15
        return (1.0 + .18 * n).toFloat()
    }

    /** Deterministic hash in [0,1). */
    fun hash(a: Int, b: Int, seed: Int = 0): Float {
        var h = a * 374761393 + b * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h ushr 8) and 0xFFFFFF) / 16777216f
    }

    /** Brightness 0..1 of light [index] of [count] in a light set. */
    fun lightLevel(mode: AmbientLightMode, index: Int, count: Int, u: Double, loopSeconds: Int,
                   speed: Float, seed: Int): Float {
        return when (mode) {
            AmbientLightMode.CONSTANT -> 1f
            AmbientLightMode.BREATHE -> {
                val k = cycles(loopSeconds, speed, 5f)
                (.62 + .38 * sin(TAU * k * u + index * .9)).toFloat()
            }
            AmbientLightMode.TWINKLE -> {
                // Smoothly interpolated random levels on a slot grid that wraps with the loop.
                val slots = cycles(loopSeconds, speed, .9f) * 2
                val s = u * slots
                val a = floor(s).toInt()
                val f = smoothstep(0.0, 1.0, s - a)
                val v0 = .3f + .7f * hash(index, a % slots, seed)
                val v1 = .3f + .7f * hash(index, (a + 1) % slots, seed)
                (v0 + (v1 - v0) * f).toFloat()
            }
            AmbientLightMode.ALTERNATE -> {
                val k = cycles(loopSeconds, speed, 3f)
                val group = index % 2
                (.3 + .7 * smoothstep(-.4, .4, sin(TAU * k * u + group * PI))).toFloat()
            }
            AmbientLightMode.WAVE -> {
                val k = cycles(loopSeconds, speed, 4f)
                val n = max(1, count)
                (.3 + .7 * (.5 + .5 * sin(TAU * k * u - TAU * 1.5 * index / n))).toFloat()
            }
        }
    }

    /**
     * Particle state for particle [i] of [layer] at loop phase [u], written into
     * [out] = {x, y, radius, alpha, angle} in design pixels (1600×900).
     * Falling/rising particles wrap off-screen only, so nothing pops in the frame.
     */
    fun particle(layer: AmbientParticleLayer, i: Int, u: Double, loopSeconds: Int, out: FloatArray) {
        val w = AmbientDesign.W; val h = AmbientDesign.H
        val s = layer.seed
        val z = hash(i, 1, s)                 // depth inside the layer
        val f = hash(i, 2, s)                 // size factor
        val offset = hash(i, 3, s)
        val swayPhase = hash(i, 4, s) * TAU
        val depth = layer.depth.scale
        val size = (layer.sizeMin + (layer.sizeMax - layer.sizeMin) * f) * depth * (.7f + .6f * z)
        var alpha = layer.opacity * (.45f + .55f * z) * layer.depth.alpha
        val kind = layer.kind
        val area = layer.area
        val x0 = area[0] * w; val x1 = area[2] * w
        val yTop = area[1] * h; val yBottom = area[3] * h
        when (kind) {
            AmbientParticleKind.STARS, AmbientParticleKind.SPARKLES -> {
                val x = x0 + (x1 - x0) * hash(i, 5, s)
                val y = yTop + (yBottom - yTop) * hash(i, 6, s)
                if (kind == AmbientParticleKind.STARS) {
                    val k = 1 + (hash(i, 7, s) * 3).toInt()
                    alpha *= (.55 + .45 * sin(TAU * k * u + swayPhase)).toFloat()
                } else {
                    val k = cycles(loopSeconds, layer.speed, 4f)
                    val tau = ((u * k + offset) % 1.0)
                    val g = max(0.0, 1 - abs(tau - .5) * 9)
                    alpha *= (g * g).toFloat()
                }
                out[0] = x; out[1] = y; out[2] = size; out[3] = alpha.coerceIn(0f, 1f); out[4] = 0f
                return
            }
            AmbientParticleKind.BOKEH -> {
                val cx = x0 + (x1 - x0) * hash(i, 5, s)
                val cy = yTop + (yBottom - yTop) * hash(i, 6, s)
                val r = 40f * layer.speed
                val a = TAU * (u + offset)
                out[0] = cx + (r * sin(a)).toFloat(); out[1] = cy + (r * .6 * sin(2 * a + swayPhase)).toFloat()
                out[2] = size; out[3] = (alpha * (.6f + .4f * sin(a + swayPhase).toFloat())).coerceIn(0f, 1f); out[4] = 0f
                return
            }
            else -> Unit
        }
        val up = kind == AmbientParticleKind.EMBERS || kind == AmbientParticleKind.GOLD_DUST
        val margin = size * 3 + 20
        val travel = (yBottom - yTop) + 2 * margin
        val baseRate = when (kind) {           // screens per second at speed 1
            AmbientParticleKind.BLIZZARD -> .55f
            AmbientParticleKind.SNOW_WIND -> .22f
            AmbientParticleKind.EMBERS -> .16f
            AmbientParticleKind.GOLD_DUST -> .035f
            else -> .085f
        }
        val rate = layer.speed * baseRate * layer.depth.speed * (.65f + .7f * z)
        val c = max(1, (loopSeconds * rate * h / travel).roundToInt())
        val p = ((u * c + offset) % 1.0 + 1.0) % 1.0
        val wind = layer.wind + if (kind == AmbientParticleKind.SNOW_WIND) .55f
            else if (kind == AmbientParticleKind.BLIZZARD) 1.1f else 0f
        val shift = wind * travel * .7f
        val spawnMin = x0 - max(0f, shift); val spawnMax = x1 - minOf(0f, shift)
        val xs = spawnMin + (spawnMax - spawnMin) * hash(i, 5, s)
        val swayK = 1 + (hash(i, 8, s) * 2).toInt()
        val sway = (layer.turbulence * (10 + 26 * z) *
            (sin(TAU * swayK * c * u + swayPhase) + .4 * sin(TAU * 3 * swayK * c * u + 2 * swayPhase))).toFloat()
        out[0] = xs + shift * p.toFloat() + sway
        out[1] = if (up) (yBottom + margin - travel * p).toFloat() else (yTop - margin + travel * p).toFloat()
        out[2] = size
        if (kind == AmbientParticleKind.EMBERS) {
            // An ember is born bright, cools and fades before leaving its band.
            val life = p.toFloat()
            alpha *= (smoothstep(0.0, .08, p) * (1 - life) * (1 - life)).toFloat() *
                flicker(u, loopSeconds, 1.6f, swayPhase.toFloat())
        } else if (kind == AmbientParticleKind.GOLD_DUST) {
            alpha *= (.35 + .65 * (.5 + .5 * sin(TAU * 2 * c * u + swayPhase))).toFloat()
        }
        out[3] = alpha.coerceIn(0f, 1f)
        out[4] = swayPhase.toFloat()
    }
}

/** Design space shared by preview and export (16:9). */
internal object AmbientDesign { const val W = 1600f; const val H = 900f }

/** Slow camera move over the scene layers (the text stays still). */
internal enum class AmbientCameraMotion(val label: String) {
    NONE("Parada"), PUSH("Aproximação suave"), DRIFT("Deriva lateral"), FLOAT("Flutuar"), ORBIT("Órbita lenta")
}

internal object AmbientCamera {
    /** {scale, dx, dy, rotation°} at loop phase [u] — periodic, so the loop stays seamless. */
    fun pose(motion: AmbientCameraMotion, amount: Float, u: Double, out: FloatArray) {
        val a = amount.coerceIn(0f, 1f); val t = 2 * Math.PI * u
        out[0] = 1f; out[1] = 0f; out[2] = 0f; out[3] = 0f
        when (motion) {
            AmbientCameraMotion.NONE -> Unit
            AmbientCameraMotion.PUSH -> out[0] = 1f + a * .05f * (.5f - .5f * kotlin.math.cos(t)).toFloat()
            AmbientCameraMotion.DRIFT -> { out[0] = 1f + .03f * a; out[1] = (a * 18 * kotlin.math.sin(t)).toFloat() }
            AmbientCameraMotion.FLOAT -> { out[0] = 1f + .025f * a; out[2] = (a * 9 * kotlin.math.sin(t)).toFloat(); out[1] = (a * 5 * kotlin.math.sin(2 * t)).toFloat() }
            AmbientCameraMotion.ORBIT -> { out[0] = 1f + .04f * a; out[1] = (a * 14 * kotlin.math.cos(t)).toFloat()
                out[2] = (a * 8 * kotlin.math.sin(t)).toFloat(); out[3] = (a * .6 * kotlin.math.sin(t)).toFloat() }
        }
    }
}
