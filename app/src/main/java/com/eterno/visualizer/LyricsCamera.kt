package com.eterno.visualizer

import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * 1.62.0: a virtual camera over the whole Lyrics frame (background, particles, logo and
 * text move together). Every amount is 0..1; all zero = no camera and no extra pass.
 */
data class LyricCamera(
    /** Zoom punch on each kick. */
    val punch: Float = 0f,
    /** Shake on the strong kicks. */
    val shake: Float = 0f,
    /** A tilt that snaps in and settles when the song changes part (verse → chorus…). */
    val tilt: Float = 0f,
    /** Slow handheld float, always on. */
    val drift: Float = 0f,
    /** Minimum kick strength the punch reacts to. */
    val threshold: Float = .55f,
) {
    val active: Boolean get() = punch > 0f || shake > 0f || tilt > 0f || drift > 0f

    fun sanitized() = copy(punch = c01(punch), shake = c01(shake), tilt = c01(tilt), drift = c01(drift),
        threshold = if (threshold.isFinite()) threshold.coerceIn(0f, .95f) else .55f)

    fun toJson(): JSONObject = JSONObject().apply {
        put("punch", punch.toDouble()); put("shake", shake.toDouble()); put("tilt", tilt.toDouble())
        put("drift", drift.toDouble()); put("thr", threshold.toDouble())
    }

    /** Ready-made cameras for the panel. */
    enum class Preset(val label: String, val camera: LyricCamera) {
        OFF("Parada", LyricCamera()),
        SOFT("Suave", LyricCamera(punch = .35f, drift = .5f)),
        CLIP("Clipe", LyricCamera(punch = .6f, shake = .3f, tilt = .5f, drift = .35f)),
        HEAVY("Pesada", LyricCamera(punch = 1f, shake = .8f, tilt = .8f, drift = .2f, threshold = .5f)),
        FLOAT("Flutuando", LyricCamera(tilt = .35f, drift = 1f)),
    }

    companion object {
        private fun c01(v: Float) = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f

        fun fromJson(j: JSONObject?): LyricCamera {
            if (j == null) return LyricCamera()
            fun f(k: String, v: Float) = j.optDouble(k, v.toDouble()).toFloat()
            return LyricCamera(f("punch", 0f), f("shake", 0f), f("tilt", 0f), f("drift", 0f), f("thr", .55f)).sanitized()
        }
    }
}

/** Camera state at one media time. Pure maths: preview and export call it with the same inputs. */
internal object LyricCameraMath {
    const val ZOOM = 0  // >= 1
    const val ROT = 1   // radians
    const val X = 2     // frame-height units
    const val Y = 3
    const val SIZE = 4

    const val MAX_PUNCH = .085f
    const val MAX_SHAKE = .014f
    const val MAX_ROLL = .05f
    const val DRIFT_SHIFT = .009f
    const val DRIFT_ROT = .007f
    /** Kick strength that counts as "strong" for the shake. */
    const val STRONG = .75f
    /** How long a part change keeps tilting, seconds. */
    const val TILT_SEC = 1.8f

    /** Start times (ms) of each line whose part differs from the previous timed line's. */
    fun partCues(track: LyricsTrack): LongArray {
        val timed = track.lines.filter { it.timed }.sortedBy { it.startMs }
        val out = ArrayList<Long>()
        for (i in 1 until timed.size) if (track.roleOf(timed[i]) != track.roleOf(timed[i - 1])) out += timed[i].startMs
        return out.toLongArray()
    }

    /**
     * [kick]: envelope of the kicks over the camera threshold; [strong]: envelope of the
     * strong kicks; [cues] from [partCues]; [aspect] = width / height.
     */
    fun compute(cam: LyricCamera, timeMs: Long, kick: Float, strong: Float, cues: LongArray, aspect: Float, out: FloatArray) {
        out.fill(0f); out[ZOOM] = 1f
        if (!cam.active) return
        val t = timeMs / 1000.0
        var zoom = 1f + MAX_PUNCH * cam.punch * kick.coerceIn(0f, 1f)
        // Shake: two incommensurate sines per axis, bounded by the amplitude; all under 12 Hz,
        // so a 30 fps MP4 shows the same tremor as the 60 fps preview (no slow aliasing).
        val amp = MAX_SHAKE * cam.shake * strong.coerceIn(0f, 1f)
        var x = amp * ((sin(t * 61.0) + .6 * sin(t * 75.0 + 1.3)) / 1.6).toFloat()
        var y = amp * ((sin(t * 53.0 + 2.1) + .6 * sin(t * 69.0 + .4)) / 1.6).toFloat()
        var rot = 0f
        // Part change: snap to a tilt, then settle with a damped swing; alternates sides.
        if (cam.tilt > 0f && cues.isNotEmpty()) {
            val i = MusicEventBus.floor(cues, timeMs)
            if (i >= 0) {
                val u = (timeMs - cues[i]) / 1000f
                if (u < TILT_SEC) {
                    val side = if (i % 2 == 0) 1f else -1f
                    rot += side * MAX_ROLL * cam.tilt * exp(-3f * u) * cos(5.5f * u)
                    zoom *= 1f + .05f * cam.tilt * exp(-4f * u)
                }
            }
        }
        if (cam.drift > 0f) {
            x += DRIFT_SHIFT * cam.drift * ((sin(t * .37) + .5 * sin(t * .91 + 1.0)) / 1.5).toFloat()
            y += DRIFT_SHIFT * cam.drift * ((sin(t * .29 + 2.0) + .5 * sin(t * .73 + .5)) / 1.5).toFloat()
            rot += DRIFT_ROT * cam.drift * sin(t * .23 + 4.0).toFloat()
        }
        out[ZOOM] = zoom * guard(cam, aspect)
        out[ROT] = rot
        out[X] = x
        out[Y] = y
    }

    /**
     * Constant extra zoom so the largest tilt and shift these settings can reach never
     * show the frame's edge (no mirrored or stretched borders). Constant, so the framing
     * does not breathe with the shake.
     */
    fun guard(cam: LyricCamera, aspect: Float): Float {
        if (!cam.active) return 1f
        val rot = MAX_ROLL * cam.tilt + DRIFT_ROT * cam.drift
        val shift = MAX_SHAKE * cam.shake + DRIFT_SHIFT * cam.drift
        val a = aspect.coerceIn(.2f, 5f)
        val c = cos(rot); val s = abs(sin(rot))
        val hx = a / 2f + shift; val hy = .5f + shift
        return max(1f, max((c * hx + s * hy) / (a / 2f), (s * hx + c * hy) / .5f))
    }
}
