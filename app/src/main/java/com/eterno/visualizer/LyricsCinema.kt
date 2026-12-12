package com.eterno.visualizer

import org.json.JSONObject
import kotlin.math.PI

/** 1.66.0: when the cinema bars (letterbox) show. Stored by name; new entries at the end. */
enum class LyricCinemaBars(val label: String, val hint: String) {
    OFF("Desligadas", "Sem faixas"),
    ALWAYS("Sempre", "Faixas pretas em cima e embaixo o vídeo todo, como no cinema"),
    CHORUS("No refrão", "As faixas entram deslizando quando começa o refrão e saem quando ele termina"),
    KICK("Pulsam no kick", "As faixas ficam finas e fecham um pouco a cada kick"),
}

/** 1.66.0: cinema bars plus light rays and a lens flare over the Lyrics scene. */
data class LyricCinema(
    val bars: LyricCinemaBars = LyricCinemaBars.OFF,
    /** Each bar's height, fraction of the frame height. */
    val barSize: Float = .12f,
    val barColor: Int = 0xFF000000.toInt(),
    /** Slide in / out time of the chorus bars, seconds. */
    val slideSec: Float = .6f,
    /** Light rays from the light source, 0..1. */
    val rays: Float = 0f,
    /** Lens flare at the light source, 0..1. */
    val flare: Float = 0f,
    /** Light source, 0..1 of the frame (y down; may sit a little outside). */
    val lightX: Float = .5f,
    val lightY: Float = .05f,
    val lightColor: Int = 0xFFFFD49A.toInt(),
    /** How much the light brightens on each kick, 0..1. */
    val beat: Float = .5f,
) {
    val hasBars: Boolean get() = bars != LyricCinemaBars.OFF && barSize > 0f
    val hasLight: Boolean get() = rays > 0f || flare > 0f
    val active: Boolean get() = hasBars || hasLight

    fun sanitized() = copy(barSize = f(barSize, .12f).coerceIn(MIN_BAR, MAX_BAR), barColor = barColor or (0xFF shl 24),
        slideSec = f(slideSec, .6f).coerceIn(.1f, 2f), rays = f(rays, 0f).coerceIn(0f, 1f), flare = f(flare, 0f).coerceIn(0f, 1f),
        lightX = f(lightX, .5f).coerceIn(-.2f, 1.2f), lightY = f(lightY, .05f).coerceIn(-.2f, 1.2f),
        lightColor = lightColor or (0xFF shl 24), beat = f(beat, .5f).coerceIn(0f, 1f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("bars", bars.name); put("size", barSize.toDouble()); put("barC", barColor); put("slide", slideSec.toDouble())
        put("rays", rays.toDouble()); put("flare", flare.toDouble()); put("lx", lightX.toDouble()); put("ly", lightY.toDouble())
        put("lightC", lightColor); put("beat", beat.toDouble())
    }

    /** Where the light comes from, for the panel. */
    enum class LightSpot(val label: String, val x: Float, val y: Float) {
        TOP("Em cima", .5f, .05f),
        TOP_LEFT("Canto esquerdo", .1f, .06f),
        TOP_RIGHT("Canto direito", .9f, .06f),
        CENTER("Atrás da letra", .5f, .45f),
    }

    companion object {
        const val MIN_BAR = .03f
        const val MAX_BAR = .2f
        private fun f(v: Float, d: Float) = if (v.isFinite()) v else d

        fun fromJson(j: JSONObject?): LyricCinema {
            if (j == null) return LyricCinema()
            val d = LyricCinema()
            fun g(k: String, v: Float) = j.optDouble(k, v.toDouble()).toFloat()
            return LyricCinema(LyricCinemaBars.values().firstOrNull { it.name == j.optString("bars") } ?: d.bars,
                g("size", d.barSize), j.optInt("barC", d.barColor), g("slide", d.slideSec), g("rays", d.rays),
                g("flare", d.flare), g("lx", d.lightX), g("ly", d.lightY), j.optInt("lightC", d.lightColor),
                g("beat", d.beat)).sanitized()
        }
    }
}

/** Pure maths of the cinema pass: same inputs in the preview and the export. */
internal object LyricCinemaMath {
    /** Kick strength the light and the pulsing bars react to. */
    const val KICK_THRESHOLD = .55f
    /** Pulsing bars rest at this share of [LyricCinema.barSize] and close to full on a kick. */
    const val KICK_REST = .55f

    /**
     * Chorus runs as (start, end) pairs in ms: consecutive timed chorus lines form one run,
     * from the first line's start to the last line's end.
     */
    fun chorusSpans(track: LyricsTrack): LongArray {
        val timed = track.lines.filter { it.timed }.sortedBy { it.startMs }
        val out = ArrayList<Long>()
        var i = 0
        while (i < timed.size) {
            if (track.roleOf(timed[i]) != LyricRole.CHORUS) { i++; continue }
            val s = timed[i].startMs
            var e = timed[i].endMs
            i++
            while (i < timed.size && track.roleOf(timed[i]) == LyricRole.CHORUS) { e = maxOf(e, timed[i].endMs); i++ }
            out += s; out += e
        }
        return out.toLongArray()
    }

    /**
     * Bar height on each side at [timeMs], fraction of the frame height. The chorus bars
     * finish sliding in as the chorus starts and start leaving as it ends.
     */
    fun barHeight(c: LyricCinema, timeMs: Long, spans: LongArray, kick: Float): Float {
        if (!c.hasBars) return 0f
        val amount = when (c.bars) {
            LyricCinemaBars.OFF -> 0f
            LyricCinemaBars.ALWAYS -> 1f
            LyricCinemaBars.KICK -> KICK_REST + (1f - KICK_REST) * kick.coerceIn(0f, 1f)
            LyricCinemaBars.CHORUS -> {
                val slide = (c.slideSec * 1000f).coerceAtLeast(1f)
                var best = 0f
                var k = 0
                while (k + 1 < spans.size) {
                    val inT = ((timeMs - (spans[k] - slide)) / slide).coerceIn(0f, 1f)
                    val outT = ((spans[k + 1] + slide - timeMs) / slide).coerceIn(0f, 1f)
                    best = maxOf(best, smooth(minOf(inT, outT)))
                    k += 2
                }
                best
            }
        }
        return c.barSize * amount
    }

    /** Slow ray rotation phases (radians, wrapped on the CPU so the shader never sees big numbers). */
    fun phases(timeMs: Long, out: FloatArray) {
        val t = timeMs / 1000.0
        out[0] = ((t * .6) % (2 * PI)).toFloat()
        out[1] = ((t * .4) % (2 * PI)).toFloat()
        out[2] = ((t * .9) % (2 * PI)).toFloat()
    }

    private fun smooth(x: Float) = x * x * (3f - 2f * x)
}
