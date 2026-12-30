package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/**
 * Spectrum Circular (1.70.0, block 70): grouped controls for the clean
 * AveePlayer-style radial spectrum scene. One bar system only — thin
 * mirrored bars with rounded tips around a centre disc — after the founder
 * reported the Spectrum tab stacking bars over bars (dense radial bars +
 * inner echo + peak line + four ear layers in Feline Reborn).
 *
 * Kept in its own data class, outside [CoverStageControls] (JVM constructor
 * limit, block 62 lesson), stored as one JSON object with defaults so old
 * projects open unchanged. Every field is consumed by [SpectrumRingShader]
 * through the renderer, in preview and MP4 alike; all motion is a function
 * of media time + analysed audio, never of frame count.
 */

/** Colour series: bar body, bar tip and halo in one tap. */
enum class SpectrumRingSeries(
    val label: String,
    val subtitle: String,
    /** Main bar colour (base -> body). */
    val primary: Color,
    /** Support colour (halo, ring, background depth). */
    val support: Color,
    /** Colour of the last stretch of each bar (the tip). */
    val tip: Color
) {
    SAULO("Saulo Songs", "Barras brancas com ponta vermelha, disco preto",
        Color(0xFFFFFFFF), Color(0xFFFF2236), Color(0xFFFF2236)),
    MARCA("Marca Saulo Songs", "Rosa neon e roxo, a identidade do canal",
        Color(0xFFFF2E88), Color(0xFF7B2FFF), Color(0xFFFFE3F1)),
    HARDTEKK("Hardtekk", "Vermelho e laranja brasa, para o hardtekkk pesado",
        Color(0xFFFF1E1E), Color(0xFFFF6A00), Color(0xFFFFD9BF)),
    FUNK("Funk", "Ciano e verde-água, para funk brasileiro",
        Color(0xFF00E5FF), Color(0xFF00FFB2), Color(0xFFE6FBFF)),
    SLOWED("Slowed", "Roxo e magenta suave, para slowed/reverb",
        Color(0xFF8A3FFC), Color(0xFFFF4FD8), Color(0xFFF3E8FF)),
    CUSTOM("Personalizada", "Escolha duas cores livres para as barras",
        Color(0xFFFF2E88), Color(0xFF00E5FF), Color(0xFFFFFFFF))
}

/** What lives inside the centre disc. */
enum class SpectrumRingCenter(val label: String, val subtitle: String) {
    DISCO("Disco com nome/logo", "Disco escuro com seu logo e o nome alternando"),
    CAPA("Capa redonda", "A capa da música recortada em círculo no centro"),
    LOGO("Logo próprio", "Seu logo PNG transparente sobre o disco")
}

data class SpectrumRingControls(
    val series: SpectrumRingSeries = SpectrumRingSeries.MARCA,
    val centerMode: SpectrumRingCenter = SpectrumRingCenter.CAPA,
    /** Bars around the disc (mirrored halves share the same bands). */
    val barCount: Int = 72,
    /** Bar width as a fraction of its slot: thin and spaced by default. */
    val barThickness: Float = 0.42f,
    /** How far the bars reach on a loud band. */
    val barLength: Float = 1f,
    /** Centre disc size (the bars follow it). */
    val circleSize: Float = 1f,
    /** Controlled halo around bars and ring. */
    val glow: Float = 0.7f,
    /** Discreet rising dust particles. */
    val particles: Float = 0.7f,
    /** Bass punch: disc breathing + bar boost on the kick, no flash. */
    val bassPunch: Float = 1f,
    /** Mirror left/right (classic AveePlayer reading) or full circle. */
    val mirrored: Boolean = true,
    /** Small held-peak dots above the bars (off: one clean system). */
    val peakDots: Boolean = false,
    /** Song title/artist under the ring. */
    val showTitle: Boolean = true,
    val customPrimaryHex: String = "#FF2E88",
    val customSupportHex: String = "#00E5FF"
) {
    fun resolvedPrimary(): Color =
        if (series == SpectrumRingSeries.CUSTOM)
            StudioHex.color(customPrimaryHex, series.primary) else series.primary

    fun resolvedSupport(): Color =
        if (series == SpectrumRingSeries.CUSTOM)
            StudioHex.color(customSupportHex, series.support) else series.support

    fun resolvedTip(): Color =
        if (series == SpectrumRingSeries.CUSTOM) Color.White else series.tip

    fun sanitized() = copy(
        barCount = barCount.coerceIn(32, 128),
        barThickness = barThickness.ringValid(0.15f, 0.85f, 0.42f),
        barLength = barLength.ringValid(0.4f, 1.8f, 1f),
        circleSize = circleSize.ringValid(0.55f, 1.45f, 1f),
        glow = glow.ringValid(0f, 1.6f, 0.7f),
        particles = particles.ringValid(0f, 1.6f, 0.7f),
        bassPunch = bassPunch.ringValid(0f, 1.8f, 1f),
        customPrimaryHex = StudioHex.safe(customPrimaryHex, "#FF2E88"),
        customSupportHex = StudioHex.safe(customSupportHex, "#00E5FF")
    )

    companion object {
        /** Saulo Songs identity: white bars, red tips, black disc. */
        fun sauloSongs() = SpectrumRingControls(
            series = SpectrumRingSeries.SAULO,
            centerMode = SpectrumRingCenter.DISCO,
            barCount = 72, barThickness = 0.40f, barLength = 1.05f,
            circleSize = 1f, glow = 0.65f, particles = 0.55f,
            bassPunch = 1.15f, mirrored = true, peakDots = false,
            showTitle = true
        )

        /** Generic Spectrum Circular: brand colours, cover in the disc. */
        fun circular() = SpectrumRingControls()
    }
}

private fun Float.ringValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/**
 * Pure layout for the ring, shared by renderer and tests: the disc sits a
 * little above centre in 9:16 (clear of the TikTok caption zone, title
 * below it) and dead centre in 16:9. Radius is in short-side units where
 * the frame half-height is 1.
 */
internal object SpectrumRingLayout {
    fun centerY(portrait: Boolean): Float = if (portrait) 0.10f else 0.04f

    fun radius(portrait: Boolean, circleSize: Float): Float {
        val base = if (portrait) 0.46f else 0.42f
        return (base * circleSize.coerceIn(0.55f, 1.45f)).coerceIn(0.20f, 0.62f)
    }

    /** Longest bar reach so tips stay inside the short side of the frame. */
    fun maxReach(portrait: Boolean, circleSize: Float): Float =
        (0.94f - radius(portrait, circleSize)).coerceIn(0.18f, 0.62f)
}

/**
 * JSON for [SpectrumRingControls], kept out of VisualizerProjectStore so
 * its serialize/deserialize methods stay under the JVM method-size limit.
 * Absent object (old projects) reads as the defaults.
 */
internal object SpectrumRingJson {
    fun write(controls: SpectrumRingControls): JSONObject {
        val rc = controls.sanitized()
        return JSONObject().apply {
            put("series", rc.series.name)
            put("centerMode", rc.centerMode.name)
            put("barCount", rc.barCount)
            put("barThickness", rc.barThickness.toDouble())
            put("barLength", rc.barLength.toDouble())
            put("circleSize", rc.circleSize.toDouble())
            put("glow", rc.glow.toDouble())
            put("particles", rc.particles.toDouble())
            put("bassPunch", rc.bassPunch.toDouble())
            put("mirrored", rc.mirrored)
            put("peakDots", rc.peakDots)
            put("showTitle", rc.showTitle)
            put("customPrimaryHex", rc.customPrimaryHex)
            put("customSupportHex", rc.customSupportHex)
        }
    }

    fun read(o: JSONObject?): SpectrumRingControls {
        if (o == null) return SpectrumRingControls()
        val defaults = SpectrumRingControls()
        fun param(name: String, base: Float) = o.optDouble(name, base.toDouble()).toFloat()
        fun <T : Enum<T>> enumOr(raw: String, values: Array<T>, fallback: T): T =
            values.firstOrNull { it.name == raw } ?: fallback
        return SpectrumRingControls(
            series = enumOr(o.optString("series", defaults.series.name),
                SpectrumRingSeries.values(), defaults.series),
            centerMode = enumOr(o.optString("centerMode", defaults.centerMode.name),
                SpectrumRingCenter.values(), defaults.centerMode),
            barCount = o.optInt("barCount", defaults.barCount),
            barThickness = param("barThickness", defaults.barThickness),
            barLength = param("barLength", defaults.barLength),
            circleSize = param("circleSize", defaults.circleSize),
            glow = param("glow", defaults.glow),
            particles = param("particles", defaults.particles),
            bassPunch = param("bassPunch", defaults.bassPunch),
            mirrored = o.optBoolean("mirrored", defaults.mirrored),
            peakDots = o.optBoolean("peakDots", defaults.peakDots),
            showTitle = o.optBoolean("showTitle", defaults.showTitle),
            customPrimaryHex = o.optString("customPrimaryHex", defaults.customPrimaryHex),
            customSupportHex = o.optString("customSupportHex", defaults.customSupportHex)
        ).sanitized()
    }
}
