package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import org.json.JSONObject

/**
 * Spectrum Circular (1.70.0, block 70; deep customization 1.72.0, block 72):
 * grouped controls for the clean AveePlayer-style radial spectrum scene.
 * One bar system only — mirrored bars around a centre disc — after the
 * founder reported the Spectrum tab stacking bars over bars (dense radial
 * bars + inner echo + peak line + four ear layers in Feline Reborn).
 *
 * Block 72 answers his next feedback ("muito grande na tela e com pouco
 * poder de personalização"): the 9:16 default ring is smaller, and size,
 * bar fill (spaced -> fully closed solid ring), colours, behaviour, centre
 * and background are all adjustable, with one-tap presets. New controls
 * live in grouped holders ([SpectrumRingSize], [SpectrumRingBars],
 * [SpectrumRingColors], [SpectrumRingMotion], [SpectrumRingStage]) inside
 * this data class, outside [CoverStageControls] (JVM constructor limit,
 * block 62 lesson), stored as one JSON object whose defaults reproduce the
 * approved 1.71 look — except the smaller 9:16 framing, which is the new
 * template default he asked for (documented in the changelog). Every field
 * is consumed by [SpectrumRingShader] through the renderer, in preview and
 * MP4 alike; all motion is a function of media time + analysed audio.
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
    CUSTOM("Personalizada", "Escolha as cores livres das barras, da ponta e do brilho",
        Color(0xFFFF2E88), Color(0xFF00E5FF), Color(0xFFFFFFFF))
}

/** What lives inside the centre disc. */
enum class SpectrumRingCenter(val label: String, val subtitle: String) {
    DISCO("Disco com nome/logo", "Disco escuro com seu logo e o nome alternando"),
    CAPA("Capa redonda", "A capa da música recortada em círculo no centro"),
    LOGO("Logo próprio", "Seu logo PNG transparente sobre o disco"),
    SS("SS com coroa", "O monograma SS coroado do canal, desenhado no centro"),
    NENHUM("Sem centro", "Só o anel de barras, sem disco no meio")
}

/** Which way the bars grow from the ring. */
enum class SpectrumRingDirection(val label: String, val subtitle: String) {
    FORA("Para fora", "As barras crescem para fora do círculo, o clássico"),
    DENTRO("Para dentro", "As barras crescem para dentro, sobre a borda do disco"),
    AMBOS("Para os dois lados", "Metade para fora, metade para dentro do anel")
}

/** Background behind the ring. */
enum class SpectrumRingBackground(val label: String, val subtitle: String) {
    PROFUNDIDADE("Profundidade", "Fundo escuro com halo, fumaça leve e luz de piso"),
    PRETO("Preto puro", "Preto total atrás das barras, sem halo de fundo"),
    CAPA_DESFOCADA("Capa desfocada", "A capa da música borrada e escurecida atrás do anel")
}

/** Framing: whole template, centre disc and vertical position. */
data class SpectrumRingSize(
    /** Whole ring (disc + bars) scale. */
    val templateScale: Float = 1f,
    /** Centre disc scale, separate from the ring the bars grow from. */
    val centerScale: Float = 1f,
    /** Vertical shift of the whole set, in short-side units. */
    val centerOffsetY: Float = 0f
) {
    fun sanitized() = copy(
        templateScale = templateScale.ringValid(0.4f, 1.5f, 1f),
        centerScale = centerScale.ringValid(0.4f, 1.7f, 1f),
        centerOffsetY = centerOffsetY.ringValid(-0.35f, 0.35f, 0f)
    )
}

/**
 * Bar shape and behaviour. [fill] is the founder's "preencher/juntar as
 * barras": 0 keeps the spaced bars, 1 widens every bar to its whole slot
 * (wedge width growing with radius) and smooths the height between
 * neighbours, so the bars merge into one solid breathing ring with no
 * holes — the AveePlayer filled look.
 */
data class SpectrumRingBars(
    val fill: Float = 0f,
    val roundTips: Boolean = true,
    val direction: SpectrumRingDirection = SpectrumRingDirection.FORA,
    /** How strongly the bands drive the bar height. */
    val sensitivity: Float = 1f,
    /** Rise smoothing: 1 = instant (approved look), lower = softer attack. */
    val attack: Float = 1f,
    /** Fall smoothing: 0 = drops as today, higher = glides down slowly. */
    val fall: Float = 0f,
    val opacity: Float = 1f,
    val glowOpacity: Float = 1f,
    /** Minimum bar height so the ring never disappears (AveePlayer trait). */
    val minHeight: Float = 0.233f
) {
    fun sanitized() = copy(
        fill = fill.ringValid(0f, 1f, 0f),
        sensitivity = sensitivity.ringValid(0.3f, 2.2f, 1f),
        attack = attack.ringValid(0f, 1f, 1f),
        fall = fall.ringValid(0f, 1f, 0f),
        opacity = opacity.ringValid(0.1f, 1f, 1f),
        glowOpacity = glowOpacity.ringValid(0f, 1f, 1f),
        minHeight = minHeight.ringValid(0f, 1f, 0.233f)
    )
}

/** Free colours for the CUSTOM series plus the around-the-circle gradient. */
data class SpectrumRingColors(
    val customTipHex: String = "#FFFFFF",
    val customGlowHex: String = "#00E5FF",
    /** 0 = one bar colour, 1 = full gradient to [gradientHex] around the ring. */
    val gradientAmount: Float = 0f,
    val gradientHex: String = "#7B2FFF"
) {
    fun sanitized() = copy(
        customTipHex = StudioHex.safe(customTipHex, "#FFFFFF"),
        customGlowHex = StudioHex.safe(customGlowHex, "#00E5FF"),
        gradientAmount = gradientAmount.ringValid(0f, 1f, 0f),
        gradientHex = StudioHex.safe(gradientHex, "#7B2FFF")
    )
}

/** Slow ring rotation, deterministic from media time. */
data class SpectrumRingMotion(
    val rotate: Boolean = false,
    /** Signed speed: negative turns the other way. */
    val rotationSpeed: Float = 0.25f
) {
    fun sanitized() = copy(
        rotationSpeed = rotationSpeed.ringValid(-1f, 1f, 0.25f)
    )
}

/** Centre, particles, background and title presentation. */
data class SpectrumRingStage(
    val background: SpectrumRingBackground = SpectrumRingBackground.PROFUNDIDADE,
    val centerOpacity: Float = 1f,
    val particlesOn: Boolean = true,
    val titleScale: Float = 1f
) {
    fun sanitized() = copy(
        centerOpacity = centerOpacity.ringValid(0.15f, 1f, 1f),
        titleScale = titleScale.ringValid(0.6f, 1.6f, 1f)
    )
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
    /** Ring size the bars grow from (the disc has its own scale). */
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
    val customSupportHex: String = "#00E5FF",
    val size: SpectrumRingSize = SpectrumRingSize(),
    val bars: SpectrumRingBars = SpectrumRingBars(),
    val colors: SpectrumRingColors = SpectrumRingColors(),
    val motion: SpectrumRingMotion = SpectrumRingMotion(),
    val stage: SpectrumRingStage = SpectrumRingStage()
) {
    fun resolvedPrimary(): Color =
        if (series == SpectrumRingSeries.CUSTOM)
            StudioHex.color(customPrimaryHex, series.primary) else series.primary

    fun resolvedSupport(): Color =
        if (series == SpectrumRingSeries.CUSTOM)
            StudioHex.color(customSupportHex, series.support) else series.support

    fun resolvedTip(): Color =
        if (series == SpectrumRingSeries.CUSTOM)
            StudioHex.color(colors.customTipHex, Color.White) else series.tip

    /** Glow colour: the support colour, or the free HEX in CUSTOM. */
    fun resolvedGlow(): Color =
        if (series == SpectrumRingSeries.CUSTOM)
            StudioHex.color(colors.customGlowHex, resolvedSupport())
        else resolvedSupport()

    fun resolvedGradient(): Color =
        StudioHex.color(colors.gradientHex, SpectrumRingSeries.MARCA.support)

    fun sanitized() = copy(
        barCount = barCount.coerceIn(32, 256),
        barThickness = barThickness.ringValid(0.10f, 1f, 0.42f),
        barLength = barLength.ringValid(0.4f, 1.8f, 1f),
        circleSize = circleSize.ringValid(0.4f, 1.6f, 1f),
        glow = glow.ringValid(0f, 1.6f, 0.7f),
        particles = particles.ringValid(0f, 1.6f, 0.7f),
        bassPunch = bassPunch.ringValid(0f, 1.8f, 1f),
        customPrimaryHex = StudioHex.safe(customPrimaryHex, "#FF2E88"),
        customSupportHex = StudioHex.safe(customSupportHex, "#00E5FF"),
        size = size.sanitized(),
        bars = bars.sanitized(),
        colors = colors.sanitized(),
        motion = motion.sanitized(),
        stage = stage.sanitized()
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

/**
 * One-tap looks inside the customization panel (block 72), so the founder
 * does not have to build a style from zero. A preset restyles bars, colours
 * and behaviour but keeps his framing (template size/position), centre
 * choice (except the Saulo Songs identity), title switch and free HEX
 * colours — applying one never wipes manual framing adjustments.
 */
enum class SpectrumRingPreset(val label: String, val subtitle: String) {
    AVEE_CLASSICO("Avee Clássico", "Barras brancas e ciano bem juntinhas, leitura espelhada"),
    ANEL_SOLIDO("Anel Sólido", "Barras totalmente fechadas: um anel contínuo que respira"),
    NEON_MARCA("Neon Marca", "Rosa e roxo do canal com gradiente e brilho forte"),
    SAULO_SONGS("Saulo Songs", "Barras brancas, ponta vermelha e disco preto do canal");

    fun applyTo(current: SpectrumRingControls): SpectrumRingControls {
        val base = current.sanitized()
        val styled = when (this) {
            AVEE_CLASSICO -> base.copy(
                series = SpectrumRingSeries.CUSTOM,
                customPrimaryHex = "#FFFFFF", customSupportHex = "#00E5FF",
                barCount = 128, barThickness = 0.55f, barLength = 1.1f,
                glow = 0.8f, particles = 0.5f, bassPunch = 1f,
                mirrored = true, peakDots = false,
                bars = base.bars.copy(fill = 0.55f, roundTips = true,
                    direction = SpectrumRingDirection.FORA,
                    sensitivity = 1.1f, attack = 0.85f, fall = 0.45f),
                colors = base.colors.copy(customTipHex = "#00E5FF",
                    customGlowHex = "#00E5FF", gradientAmount = 0f),
                motion = base.motion.copy(rotate = false)
            )
            ANEL_SOLIDO -> base.copy(
                series = SpectrumRingSeries.MARCA,
                barCount = 192, barThickness = 0.9f, barLength = 1.15f,
                glow = 0.9f, particles = 0.6f, bassPunch = 1.1f,
                mirrored = true, peakDots = false,
                bars = base.bars.copy(fill = 1f, roundTips = false,
                    direction = SpectrumRingDirection.FORA,
                    sensitivity = 1.05f, attack = 0.9f, fall = 0.35f),
                colors = base.colors.copy(gradientAmount = 0.35f,
                    gradientHex = "#7B2FFF"),
                motion = base.motion.copy(rotate = false)
            )
            NEON_MARCA -> base.copy(
                series = SpectrumRingSeries.MARCA,
                barCount = 96, barThickness = 0.5f, barLength = 1.1f,
                glow = 1.3f, particles = 1f, bassPunch = 1.25f,
                mirrored = true, peakDots = false,
                bars = base.bars.copy(fill = 0.35f, roundTips = true,
                    direction = SpectrumRingDirection.FORA,
                    sensitivity = 1.15f, attack = 1f, fall = 0.25f),
                colors = base.colors.copy(gradientAmount = 0.5f,
                    gradientHex = "#7B2FFF"),
                motion = base.motion.copy(rotate = false)
            )
            SAULO_SONGS -> SpectrumRingControls.sauloSongs().copy(
                size = base.size, showTitle = base.showTitle,
                customPrimaryHex = base.customPrimaryHex,
                customSupportHex = base.customSupportHex,
                colors = base.colors.copy(gradientAmount = 0f),
                stage = base.stage
            )
        }
        return styled.sanitized()
    }
}

private fun Float.ringValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/**
 * Pure layout for the ring, shared by renderer and tests: the disc sits a
 * little above centre in 9:16 (clear of the TikTok caption zone, title
 * below it) and dead centre in 16:9. Radius is in short-side units where
 * the frame half-height is 1. Block 72: the 9:16 ring is smaller by
 * default (radius 0.34 + reach 0.21, tips inside the width) because the
 * founder found the 1.71 ring dominating the vertical frame; the 16:9
 * geometry is exactly the approved one.
 */
internal object SpectrumRingLayout {
    fun centerY(portrait: Boolean, offsetY: Float = 0f): Float =
        (if (portrait) 0.10f else 0.04f) + offsetY.coerceIn(-0.35f, 0.35f)

    fun radius(portrait: Boolean, circleSize: Float,
               templateScale: Float = 1f): Float {
        val base = if (portrait) 0.34f else 0.42f
        return (base * circleSize.coerceIn(0.4f, 1.6f) *
            templateScale.coerceIn(0.4f, 1.5f)).coerceIn(0.10f, 0.66f)
    }

    /** Longest bar reach so tips stay inside the short side of the frame. */
    fun maxReach(portrait: Boolean, circleSize: Float,
                 templateScale: Float = 1f): Float {
        val scale = templateScale.coerceIn(0.4f, 1.5f)
        return if (portrait) (0.21f * scale).coerceIn(0.08f, 0.40f)
        else ((0.94f - 0.42f * circleSize.coerceIn(0.4f, 1.6f)) * scale)
            .coerceIn(0.16f, 0.62f)
    }
}

/**
 * JSON for [SpectrumRingControls], kept out of VisualizerProjectStore so
 * its serialize/deserialize methods stay under the JVM method-size limit.
 * Absent object (old projects) reads as the defaults; absent groups inside
 * it (1.70/1.71 projects) read as the group defaults, which reproduce the
 * approved look.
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
            put("size", JSONObject().apply {
                put("templateScale", rc.size.templateScale.toDouble())
                put("centerScale", rc.size.centerScale.toDouble())
                put("centerOffsetY", rc.size.centerOffsetY.toDouble())
            })
            put("bars", JSONObject().apply {
                put("fill", rc.bars.fill.toDouble())
                put("roundTips", rc.bars.roundTips)
                put("direction", rc.bars.direction.name)
                put("sensitivity", rc.bars.sensitivity.toDouble())
                put("attack", rc.bars.attack.toDouble())
                put("fall", rc.bars.fall.toDouble())
                put("opacity", rc.bars.opacity.toDouble())
                put("glowOpacity", rc.bars.glowOpacity.toDouble())
                put("minHeight", rc.bars.minHeight.toDouble())
            })
            put("colors", JSONObject().apply {
                put("customTipHex", rc.colors.customTipHex)
                put("customGlowHex", rc.colors.customGlowHex)
                put("gradientAmount", rc.colors.gradientAmount.toDouble())
                put("gradientHex", rc.colors.gradientHex)
            })
            put("motion", JSONObject().apply {
                put("rotate", rc.motion.rotate)
                put("rotationSpeed", rc.motion.rotationSpeed.toDouble())
            })
            put("stage", JSONObject().apply {
                put("background", rc.stage.background.name)
                put("centerOpacity", rc.stage.centerOpacity.toDouble())
                put("particlesOn", rc.stage.particlesOn)
                put("titleScale", rc.stage.titleScale.toDouble())
            })
        }
    }

    fun read(o: JSONObject?): SpectrumRingControls {
        if (o == null) return SpectrumRingControls()
        val defaults = SpectrumRingControls()
        fun JSONObject?.param(name: String, base: Float) =
            this?.optDouble(name, base.toDouble())?.toFloat() ?: base
        fun <T : Enum<T>> enumOr(raw: String?, values: Array<T>, fallback: T): T =
            values.firstOrNull { it.name == raw } ?: fallback
        val size = o.optJSONObject("size")
        val bars = o.optJSONObject("bars")
        val colors = o.optJSONObject("colors")
        val motion = o.optJSONObject("motion")
        val stage = o.optJSONObject("stage")
        return SpectrumRingControls(
            series = enumOr(o.optString("series", defaults.series.name),
                SpectrumRingSeries.values(), defaults.series),
            centerMode = enumOr(o.optString("centerMode", defaults.centerMode.name),
                SpectrumRingCenter.values(), defaults.centerMode),
            barCount = o.optInt("barCount", defaults.barCount),
            barThickness = o.param("barThickness", defaults.barThickness),
            barLength = o.param("barLength", defaults.barLength),
            circleSize = o.param("circleSize", defaults.circleSize),
            glow = o.param("glow", defaults.glow),
            particles = o.param("particles", defaults.particles),
            bassPunch = o.param("bassPunch", defaults.bassPunch),
            mirrored = o.optBoolean("mirrored", defaults.mirrored),
            peakDots = o.optBoolean("peakDots", defaults.peakDots),
            showTitle = o.optBoolean("showTitle", defaults.showTitle),
            customPrimaryHex = o.optString("customPrimaryHex", defaults.customPrimaryHex),
            customSupportHex = o.optString("customSupportHex", defaults.customSupportHex),
            size = SpectrumRingSize(
                templateScale = size.param("templateScale", defaults.size.templateScale),
                centerScale = size.param("centerScale", defaults.size.centerScale),
                centerOffsetY = size.param("centerOffsetY", defaults.size.centerOffsetY)
            ),
            bars = SpectrumRingBars(
                fill = bars.param("fill", defaults.bars.fill),
                roundTips = bars?.optBoolean("roundTips", defaults.bars.roundTips)
                    ?: defaults.bars.roundTips,
                direction = enumOr(bars?.optString("direction"),
                    SpectrumRingDirection.values(), defaults.bars.direction),
                sensitivity = bars.param("sensitivity", defaults.bars.sensitivity),
                attack = bars.param("attack", defaults.bars.attack),
                fall = bars.param("fall", defaults.bars.fall),
                opacity = bars.param("opacity", defaults.bars.opacity),
                glowOpacity = bars.param("glowOpacity", defaults.bars.glowOpacity),
                minHeight = bars.param("minHeight", defaults.bars.minHeight)
            ),
            colors = SpectrumRingColors(
                customTipHex = colors?.optString("customTipHex",
                    defaults.colors.customTipHex) ?: defaults.colors.customTipHex,
                customGlowHex = colors?.optString("customGlowHex",
                    defaults.colors.customGlowHex) ?: defaults.colors.customGlowHex,
                gradientAmount = colors.param("gradientAmount",
                    defaults.colors.gradientAmount),
                gradientHex = colors?.optString("gradientHex",
                    defaults.colors.gradientHex) ?: defaults.colors.gradientHex
            ),
            motion = SpectrumRingMotion(
                rotate = motion?.optBoolean("rotate", defaults.motion.rotate)
                    ?: defaults.motion.rotate,
                rotationSpeed = motion.param("rotationSpeed",
                    defaults.motion.rotationSpeed)
            ),
            stage = SpectrumRingStage(
                background = enumOr(stage?.optString("background"),
                    SpectrumRingBackground.values(), defaults.stage.background),
                centerOpacity = stage.param("centerOpacity",
                    defaults.stage.centerOpacity),
                particlesOn = stage?.optBoolean("particlesOn",
                    defaults.stage.particlesOn) ?: defaults.stage.particlesOn,
                titleScale = stage.param("titleScale", defaults.stage.titleScale)
            )
        ).sanitized()
    }
}
