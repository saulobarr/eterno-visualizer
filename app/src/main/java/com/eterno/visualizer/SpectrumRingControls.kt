package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin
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
 *
 * Block 73 (1.73.0): the founder approved the solid white ring with red
 * tips (circle size 83% in his screenshot) and asked for it as the DEFAULT
 * of the Spectrum Circular and Saulo Songs templates — like the .viz bars,
 * which read solid — plus the .viz centre treatment studied in depth in
 * saulobarr/Vizu-Pro: normally TWO centre images with a constant
 * transition, beat shake/pulse/glow on logos and texts. The solid default
 * and the two-logo centre live in the template factories
 * ([SpectrumRingControls.circular] / [SpectrumRingControls.sauloSongs])
 * and the one-tap presets only: the grouped-holder defaults stay neutral,
 * so a saved project opens exactly as saved. The solid ring is smooth
 * with 80 bars (angular smoothstep interpolation in the shader), no need
 * for 200+; the count control still goes to 256 for whoever wants it.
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

/** How the two centre images hand over to each other (block 73). */
enum class SpectrumRingTransitionStyle(val label: String, val subtitle: String) {
    CROSSFADE("Suave", "Uma imagem some enquanto a outra aparece"),
    ZOOM("Zoom", "A que sai cresce e some, a que entra vem de longe"),
    GIRO("Giro", "As imagens giram trocando de lugar no centro"),
    FLIP("Virada", "A imagem vira como uma carta e mostra a outra")
}

/** What the second centre image is (block 73). */
enum class SpectrumRingSecondImage(val label: String, val subtitle: String) {
    LOGO2("Segunda logo", "Outra imagem sua alternando com a logo principal"),
    CAPA("Capa da música", "A capa alternando com a logo principal no disco"),
    NOME("Nome do canal", "O nome escrito alternando com a logo principal")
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

/** Slow ring rotation and bass/drop shake, deterministic from media time. */
data class SpectrumRingMotion(
    val rotate: Boolean = false,
    /** Signed speed: negative turns the other way. */
    val rotationSpeed: Float = 0.25f,
    /**
     * Shake on the bass/drop (block 73, the .viz BeatCamShake rebuilt
     * moderate): 0 = still (old projects), the templates start ~0.5.
     */
    val shake: Float = 0f
) {
    fun sanitized() = copy(
        rotationSpeed = rotationSpeed.ringValid(-1f, 1f, 0.25f),
        shake = shake.ringValid(0f, 2f, 0f)
    )
}

/**
 * Two centre images with a constant transition (block 73), the .viz
 * "center hero logos" structure rebuilt original: main logo alternating
 * with a second logo/cover/name, plus beat pulse and glow on the images.
 * Defaults are neutral (off) so old projects open unchanged; the template
 * factories turn it on.
 */
data class SpectrumRingCenterFx(
    val twoLogos: Boolean = false,
    val secondSource: SpectrumRingSecondImage = SpectrumRingSecondImage.CAPA,
    val transitionOn: Boolean = true,
    /** 1 = each image holds ~6 s; higher swaps faster. */
    val transitionSpeed: Float = 1f,
    val transitionStyle: SpectrumRingTransitionStyle =
        SpectrumRingTransitionStyle.CROSSFADE,
    /** Logo size pulse on the beat/kick. */
    val logoPulse: Float = 0f,
    /** Halo around the centre images. */
    val logoGlow: Float = 0f
) {
    fun sanitized() = copy(
        transitionSpeed = transitionSpeed.ringValid(0.25f, 2.5f, 1f),
        logoPulse = logoPulse.ringValid(0f, 1.5f, 0f),
        logoGlow = logoGlow.ringValid(0f, 1.5f, 0f)
    )
}

/** Title effects (block 73): beat pulse, glow and a light shake. */
data class SpectrumRingTitleFx(
    val pulse: Float = 0f,
    val glow: Float = 0f,
    val shake: Float = 0f
) {
    fun sanitized() = copy(
        pulse = pulse.ringValid(0f, 1.5f, 0f),
        glow = glow.ringValid(0f, 1.5f, 0f),
        shake = shake.ringValid(0f, 1.5f, 0f)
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
    val stage: SpectrumRingStage = SpectrumRingStage(),
    val centerFx: SpectrumRingCenterFx = SpectrumRingCenterFx(),
    val titleFx: SpectrumRingTitleFx = SpectrumRingTitleFx()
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
        stage = stage.sanitized(),
        centerFx = centerFx.sanitized(),
        titleFx = titleFx.sanitized()
    )

    companion object {
        /**
         * Saulo Songs identity (block 73 default): SOLID white ring with
         * red tips like the founder's approved screenshot, black disc with
         * two images alternating. 80 bars close smooth thanks to the
         * shader's angular interpolation — no 200+ needed.
         */
        fun sauloSongs() = SpectrumRingControls(
            series = SpectrumRingSeries.SAULO,
            centerMode = SpectrumRingCenter.DISCO,
            barCount = 80, barThickness = 0.9f, barLength = 1.05f,
            circleSize = 1f, glow = 0.65f, particles = 0.55f,
            bassPunch = 1.15f, mirrored = true, peakDots = false,
            showTitle = true,
            bars = SpectrumRingBars(fill = 1f, roundTips = false,
                attack = 0.9f, fall = 0.35f),
            motion = SpectrumRingMotion(shake = 0.55f),
            centerFx = SpectrumRingCenterFx(twoLogos = true,
                secondSource = SpectrumRingSecondImage.CAPA,
                transitionStyle = SpectrumRingTransitionStyle.ZOOM,
                logoPulse = 0.7f, logoGlow = 0.55f),
            titleFx = SpectrumRingTitleFx(pulse = 0.6f, glow = 0.5f,
                shake = 0.4f)
        )

        /**
         * Generic Spectrum Circular (block 73 default): solid brand ring,
         * disc with the main logo alternating with the cover.
         */
        fun circular() = SpectrumRingControls(
            series = SpectrumRingSeries.MARCA,
            centerMode = SpectrumRingCenter.DISCO,
            barCount = 80, barThickness = 0.9f, barLength = 1.05f,
            glow = 0.8f, particles = 0.6f, bassPunch = 1.1f,
            bars = SpectrumRingBars(fill = 1f, roundTips = false,
                attack = 0.9f, fall = 0.35f),
            motion = SpectrumRingMotion(shake = 0.45f),
            centerFx = SpectrumRingCenterFx(twoLogos = true,
                secondSource = SpectrumRingSecondImage.CAPA,
                transitionStyle = SpectrumRingTransitionStyle.CROSSFADE,
                logoPulse = 0.6f, logoGlow = 0.5f),
            titleFx = SpectrumRingTitleFx(pulse = 0.5f, glow = 0.45f,
                shake = 0.35f)
        )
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
    AVEE_CLASSICO("Avee Clássico", "Barras brancas e ciano bem juntinhas, duas logos no centro"),
    ANEL_SOLIDO("Anel Sólido", "Anel contínuo que respira, leve: 80 barras já fecham liso"),
    NEON_MARCA("Neon Marca", "Rosa e roxo do canal com gradiente, brilho e giro das logos"),
    SAULO_SONGS("Saulo Songs", "Anel sólido branco, ponta vermelha e duas logos no disco preto");

    fun applyTo(current: SpectrumRingControls): SpectrumRingControls {
        val base = current.sanitized()
        val styled = when (this) {
            AVEE_CLASSICO -> base.copy(
                series = SpectrumRingSeries.CUSTOM,
                customPrimaryHex = "#FFFFFF", customSupportHex = "#00E5FF",
                centerMode = presetCenter(base),
                barCount = 96, barThickness = 0.55f, barLength = 1.1f,
                glow = 0.8f, particles = 0.5f, bassPunch = 1f,
                mirrored = true, peakDots = false,
                bars = base.bars.copy(fill = 0.55f, roundTips = true,
                    direction = SpectrumRingDirection.FORA,
                    sensitivity = 1.1f, attack = 0.85f, fall = 0.45f),
                colors = base.colors.copy(customTipHex = "#00E5FF",
                    customGlowHex = "#00E5FF", gradientAmount = 0f),
                motion = base.motion.copy(rotate = false, shake = 0.4f),
                centerFx = presetCenterFx(base,
                    SpectrumRingTransitionStyle.CROSSFADE, 0.5f, 0.4f),
                titleFx = SpectrumRingTitleFx(0.5f, 0.4f, 0.3f)
            )
            ANEL_SOLIDO -> base.copy(
                series = SpectrumRingSeries.MARCA,
                centerMode = presetCenter(base),
                // 80 bars + angular interpolation = smooth solid ring,
                // light on the phone (block 73); 200+ is not needed.
                barCount = 80, barThickness = 0.9f, barLength = 1.15f,
                glow = 0.9f, particles = 0.6f, bassPunch = 1.1f,
                mirrored = true, peakDots = false,
                bars = base.bars.copy(fill = 1f, roundTips = false,
                    direction = SpectrumRingDirection.FORA,
                    sensitivity = 1.05f, attack = 0.9f, fall = 0.35f),
                colors = base.colors.copy(gradientAmount = 0.35f,
                    gradientHex = "#7B2FFF"),
                motion = base.motion.copy(rotate = false, shake = 0.5f),
                centerFx = presetCenterFx(base,
                    SpectrumRingTransitionStyle.ZOOM, 0.65f, 0.5f),
                titleFx = SpectrumRingTitleFx(0.55f, 0.45f, 0.35f)
            )
            NEON_MARCA -> base.copy(
                series = SpectrumRingSeries.MARCA,
                centerMode = presetCenter(base),
                barCount = 80, barThickness = 0.7f, barLength = 1.1f,
                glow = 1.3f, particles = 1f, bassPunch = 1.25f,
                mirrored = true, peakDots = false,
                bars = base.bars.copy(fill = 0.85f, roundTips = false,
                    direction = SpectrumRingDirection.FORA,
                    sensitivity = 1.15f, attack = 1f, fall = 0.25f),
                colors = base.colors.copy(gradientAmount = 0.5f,
                    gradientHex = "#7B2FFF"),
                motion = base.motion.copy(rotate = false, shake = 0.6f),
                centerFx = presetCenterFx(base,
                    SpectrumRingTransitionStyle.GIRO, 0.7f, 0.65f),
                titleFx = SpectrumRingTitleFx(0.6f, 0.6f, 0.4f)
            )
            SAULO_SONGS -> SpectrumRingControls.sauloSongs().copy(
                size = base.size, showTitle = base.showTitle,
                customPrimaryHex = base.customPrimaryHex,
                customSupportHex = base.customSupportHex,
                colors = base.colors.copy(gradientAmount = 0f),
                stage = base.stage,
                // Keep his second-image choice and transition pace.
                centerFx = SpectrumRingControls.sauloSongs().centerFx.copy(
                    secondSource = base.centerFx.secondSource,
                    transitionOn = base.centerFx.transitionOn,
                    transitionSpeed = base.centerFx.transitionSpeed)
            )
        }
        return styled.sanitized()
    }

    /** Two logos need the disc: keep SS/none, otherwise open the disc. */
    private fun presetCenter(base: SpectrumRingControls) =
        if (base.centerMode == SpectrumRingCenter.SS ||
            base.centerMode == SpectrumRingCenter.NENHUM) base.centerMode
        else SpectrumRingCenter.DISCO

    /** Preset transition style/pulse/glow, keeping his second image. */
    private fun presetCenterFx(base: SpectrumRingControls,
                               style: SpectrumRingTransitionStyle,
                               pulse: Float, glow: Float) =
        base.centerFx.copy(twoLogos = true, transitionStyle = style,
            logoPulse = pulse, logoGlow = glow)
}

/**
 * Pure media-time logic for block 73 (two-logo transition, shake, pulse),
 * shared by renderer and tests. Everything is a function of media time +
 * analysed audio, so preview and MP4 land on the same frame. No flash:
 * shake is a moderate offset driven by the kick envelope, which decays.
 */
internal object SpectrumRingFx {
    /**
     * 0 = main image holding, 1 = second image holding. Each image holds
     * ~6 s / speed, handing over during the last 30% of its turn with a
     * smoothstep ease — the constant transition of the .viz centres.
     */
    fun transitionMix(mediaMs: Long, speed: Float, on: Boolean): Float {
        if (!on) return 0f
        val period = 6f / speed.coerceIn(0.25f, 2.5f)
        val cycle = period * 2f
        val t = ((mediaMs.coerceAtLeast(0L) / 1000f) % cycle)
        fun ease(local: Float): Float {
            val x = ((local - 0.7f) / 0.3f).coerceIn(0f, 1f)
            return x * x * (3f - 2f * x)
        }
        return if (t < period) ease(t / period)
        else 1f - ease((t - period) / period)
    }

    /**
     * Shake offset in short-side units. Amplitude follows the kick
     * envelope (bass/drop hits move, quiet parts rest); direction jitters
     * on incommensurate sines of media time. Moderate by design: at the
     * template default 0.55 and a full kick it is ~0.9% of the frame.
     */
    fun shakeOffset(mediaMs: Long, kickEnvelope: Float,
                    strength: Float): Pair<Float, Float> {
        val amp = 0.014f * strength.coerceIn(0f, 2f) *
            kickEnvelope.coerceIn(0f, 1.2f)
        if (amp <= 0f) return 0f to 0f
        val t = mediaMs.coerceAtLeast(0L) / 1000f
        val x = (sin(t * 47.3f) + 0.6f * sin(t * 31.7f + 1.3f)) / 1.6f * amp
        val y = (cos(t * 43.1f + 0.7f) + 0.6f * sin(t * 29.3f)) / 1.6f * amp
        return x to y
    }

    fun logoPulseScale(kickEnvelope: Float, beat: Float, amount: Float) =
        1f + amount.coerceIn(0f, 1.5f) *
            (0.045f * kickEnvelope.coerceIn(0f, 1.2f) +
                0.02f * beat.coerceIn(0f, 1f))

    fun titlePulseScale(kickEnvelope: Float, beat: Float, amount: Float) =
        1f + amount.coerceIn(0f, 1.5f) *
            (0.05f * kickEnvelope.coerceIn(0f, 1.2f) +
                0.025f * beat.coerceIn(0f, 1f))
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
                put("shake", rc.motion.shake.toDouble())
            })
            put("centerFx", JSONObject().apply {
                put("twoLogos", rc.centerFx.twoLogos)
                put("secondSource", rc.centerFx.secondSource.name)
                put("transitionOn", rc.centerFx.transitionOn)
                put("transitionSpeed", rc.centerFx.transitionSpeed.toDouble())
                put("transitionStyle", rc.centerFx.transitionStyle.name)
                put("logoPulse", rc.centerFx.logoPulse.toDouble())
                put("logoGlow", rc.centerFx.logoGlow.toDouble())
            })
            put("titleFx", JSONObject().apply {
                put("pulse", rc.titleFx.pulse.toDouble())
                put("glow", rc.titleFx.glow.toDouble())
                put("shake", rc.titleFx.shake.toDouble())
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
        val centerFx = o.optJSONObject("centerFx")
        val titleFx = o.optJSONObject("titleFx")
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
                    defaults.motion.rotationSpeed),
                shake = motion.param("shake", defaults.motion.shake)
            ),
            centerFx = SpectrumRingCenterFx(
                twoLogos = centerFx?.optBoolean("twoLogos",
                    defaults.centerFx.twoLogos) ?: defaults.centerFx.twoLogos,
                secondSource = enumOr(centerFx?.optString("secondSource"),
                    SpectrumRingSecondImage.values(),
                    defaults.centerFx.secondSource),
                transitionOn = centerFx?.optBoolean("transitionOn",
                    defaults.centerFx.transitionOn)
                    ?: defaults.centerFx.transitionOn,
                transitionSpeed = centerFx.param("transitionSpeed",
                    defaults.centerFx.transitionSpeed),
                transitionStyle = enumOr(
                    centerFx?.optString("transitionStyle"),
                    SpectrumRingTransitionStyle.values(),
                    defaults.centerFx.transitionStyle),
                logoPulse = centerFx.param("logoPulse",
                    defaults.centerFx.logoPulse),
                logoGlow = centerFx.param("logoGlow",
                    defaults.centerFx.logoGlow)
            ),
            titleFx = SpectrumRingTitleFx(
                pulse = titleFx.param("pulse", defaults.titleFx.pulse),
                glow = titleFx.param("glow", defaults.titleFx.glow),
                shake = titleFx.param("shake", defaults.titleFx.shake)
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
