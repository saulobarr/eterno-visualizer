package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp

/** One editor's cut on a kick (1.41.0). */
enum class CoverEditKind { ZOOM, WHIP, RAMP, INVERT, MIRROR, JOLT }

/** Automatic beat edit styles (1.41.0): which cuts the editor may use. */
enum class CoverEditStyle(val label: String, val subtitle: String, val kinds: List<CoverEditKind>) {
    OFF("Desligado", "Sem cortes automáticos", emptyList()),
    TIKTOK("Edit TikTok", "Tudo junto: zoom-soco, chicote, rampa, flash invertido, espelho e tranco",
        CoverEditKind.values().toList()),
    SMOOTH("Suave", "Zoom-soco e rampa de velocidade, sem cortes secos",
        listOf(CoverEditKind.ZOOM, CoverEditKind.RAMP)),
    HARD("Pesado", "Chicote, flash invertido, espelho e tranco, para phonk e trap",
        listOf(CoverEditKind.WHIP, CoverEditKind.INVERT, CoverEditKind.MIRROR, CoverEditKind.JOLT)),
    CLEAN("Limpo", "Só o zoom-soco, discreto e elegante", listOf(CoverEditKind.ZOOM)),
}

/** Automatic edit settings (grouped: CoverStageControls is at the JVM constructor limit). */
data class CoverEditFx(
    val style: CoverEditStyle = CoverEditStyle.OFF,
    /** Strength of every cut, 0..1. */
    val amount: Float = .7f,
    /** 0 = only once a bar, 1 = every kick (heavy parts; calm parts get half). */
    val density: Float = .6f,
    /** Cut only in the heavy parts (drops). */
    val onlyDrops: Boolean = false,
) {
    val on: Boolean get() = style != CoverEditStyle.OFF && amount > .001f

    fun sanitized() = copy(
        amount = if (amount.isFinite()) amount.coerceIn(0f, 1f) else .7f,
        density = if (density.isFinite()) density.coerceIn(0f, 1f) else .6f,
    )
}

/** The cuts of one track for one setting, sorted by time; built once, never per frame. */
internal class CoverEditPlan(val timesUs: LongArray, val kinds: Array<CoverEditKind>, val gains: FloatArray,
                             val dirs: FloatArray) {
    val size: Int get() = timesUs.size

    companion object {
        val EMPTY = CoverEditPlan(LongArray(0), emptyArray(), FloatArray(0), FloatArray(0))
    }
}

internal object CoverEdit {
    /** Two cuts never come closer than this. */
    const val MIN_GAP_US = 180_000L
    /** Kicks weaker than this are not cut. */
    const val MIN_STRENGTH = .30f
    /** Eight outputs, then eight scratch slots for the cut that is still settling. */
    const val STATE_SIZE = 16
    private const val PREV = 8
    const val SHAKE_X = 0      // UV
    const val SHAKE_Y = 1      // UV
    const val ROLL = 2         // rad
    const val ZOOM = 3         // multiplier >= 1
    const val VEL_X = 4        // UV smear
    const val INVERT = 5       // 0..1
    const val MIRROR = 6       // 0 or 1
    const val PUNCH = 7        // radial blur amount

    private fun hash(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777216f
    }

    /**
     * Picks the kicks to cut and a different cut for each (never the same twice in a row).
     * Heavy parts cut at the chosen density; calm parts at half of it, or not at all with
     * [CoverEditFx.onlyDrops].
     */
    fun plan(fx: CoverEditFx, bus: MusicEventBus, sections: SectionMap): CoverEditPlan {
        if (!fx.on) return CoverEditPlan.EMPTY
        val kinds = fx.style.kinds
        val every = every(fx.density)
        val times = ArrayList<Long>()
        val picked = ArrayList<CoverEditKind>()
        val gains = ArrayList<Float>()
        val dirs = ArrayList<Float>()
        var lastUs = Long.MIN_VALUE / 2
        var lastKind: CoverEditKind? = null
        var counter = 0
        for (i in 0 until bus.count(MusicEventKind.KICK)) {
            val s = bus.strengthOf(MusicEventKind.KICK, i)
            if (s < MIN_STRENGTH) continue
            val t = bus.timeOf(MusicEventKind.KICK, i)
            if (t - lastUs < MIN_GAP_US) continue
            val heavy = sections.heaviness(t) > .5f
            if (!heavy && fx.onlyDrops) continue
            val step = if (heavy) every else every * 2
            counter++
            if ((counter - 1) % step != 0) continue
            var k = kinds[(hash(i) * kinds.size).toInt().coerceIn(0, kinds.size - 1)]
            if (k == lastKind && kinds.size > 1) k = kinds[(kinds.indexOf(k) + 1) % kinds.size]
            times += t; picked += k
            gains += (.55f + .45f * s.coerceIn(0f, 1f)) * (if (heavy) 1f else .7f)
            dirs += if (hash(i + 7919) < .5f) -1f else 1f
            lastUs = t; lastKind = k
        }
        return CoverEditPlan(times.toLongArray(), picked.toTypedArray(), gains.toFloatArray(), dirs.toFloatArray())
    }

    /** Heavy-part step of the density slider: cut every 1, 2, 4 or 8 kicks (calm parts double it). */
    fun every(density: Float): Int = when {
        density > .80f -> 1
        density > .55f -> 2
        density > .25f -> 4
        else -> 8
    }

    /**
     * Camera of the cut on screen at [timeUs]; neutral (zoom 1) when none. The zoom and the
     * punch never drop below what the previous cut still holds, so a new cut never snaps back.
     */
    fun evaluate(fx: CoverEditFx, plan: CoverEditPlan, timeUs: Long, out: FloatArray) {
        out.fill(0f)
        out[ZOOM] = 1f
        out[PREV + ZOOM] = 1f
        if (!fx.on || plan.size == 0) return
        val i = MusicEventBus.floor(plan.timesUs, timeUs)
        if (i < 0) return
        cut(fx, plan, i, timeUs, out, 0)
        if (i > 0) {
            cut(fx, plan, i - 1, timeUs, out, PREV)
            out[ZOOM] = maxOf(out[ZOOM], out[PREV + ZOOM])
            out[PUNCH] = maxOf(out[PUNCH], out[PREV + PUNCH])
        }
    }

    private fun cut(fx: CoverEditFx, plan: CoverEditPlan, i: Int, timeUs: Long, out: FloatArray, o: Int) {
        val age = (timeUs - plan.timesUs[i]) / 1_000_000f
        if (age > 1.2f) return
        val g = plan.gains[i] * fx.amount
        val dir = plan.dirs[i]
        when (plan.kinds[i]) {
            CoverEditKind.ZOOM -> {
                val e = exp(-age * 7f)
                out[o + ZOOM] = 1f + .13f * g * e
                out[o + PUNCH] = .10f * g * e
            }
            CoverEditKind.WHIP -> {
                // A fast sideways slide that settles back, smeared along the move.
                val e = exp(-age * 9f)
                out[o + SHAKE_X] = dir * .065f * g * e
                out[o + VEL_X] = dir * .035f * g * e
                // The smear reaches half the velocity on each side: the zoom covers it too.
                out[o + ZOOM] = 1f + 2.4f * abs(out[o + SHAKE_X]) + abs(out[o + VEL_X]) + .03f * g * e
            }
            CoverEditKind.RAMP -> {
                // Speed ramp: a quick push in, then a slow settle.
                val rise = (age / .12f).coerceIn(0f, 1f)
                val r = rise * rise * (3f - 2f * rise) * exp(-(age - .12f).coerceAtLeast(0f) * 2.4f)
                out[o + ZOOM] = 1f + .20f * g * r
                out[o + PUNCH] = .06f * g * r * (1f - rise * .5f)
            }
            CoverEditKind.INVERT -> {
                // Two frames of inverted picture, then a soft punch.
                out[o + INVERT] = if (age < .09f) (.85f * g).coerceAtMost(1f) else 0f
                out[o + ZOOM] = 1f + .05f * g * exp(-age * 8f)
            }
            CoverEditKind.MIRROR -> {
                // A hard cut to the mirrored frame for about half a beat.
                out[o + MIRROR] = if (age < .42f) 1f else 0f
                out[o + ZOOM] = 1f + .04f * g * exp(-age * 6f)
            }
            CoverEditKind.JOLT -> {
                val e = exp(-age * 14f)
                val w = cos(age * 62f)
                out[o + SHAKE_X] = dir * .022f * g * e * w
                out[o + SHAKE_Y] = .016f * g * e * cos(age * 51f + 1f)
                out[o + ROLL] = dir * .035f * g * e * w
                out[o + ZOOM] = 1f + 2.4f * (abs(out[o + SHAKE_X]) + abs(out[o + SHAKE_Y])) + .05f * g * e
            }
        }
    }
}
