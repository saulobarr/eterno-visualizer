package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import kotlin.math.exp

/**
 * Block 76 (1.76.0-personalizacao-completa): the personalization the
 * Player Preto / Barras do Baile panel always had — colour grade,
 * background dimming, particles, bass reaction — as grouped holders
 * that work in EVERY template, because they run in the shared
 * composite pass (COMPOSITE_FS) after the scene, in preview and MP4
 * alike, deterministically from media time.
 *
 * Neutral defaults reproduce the approved picture exactly: an old
 * project (no templateFx object) opens as saved, and a fresh
 * template also starts neutral here — the richness is in the
 * controls being present and functional, not in changing the look
 * the founder approved. Controls whose machinery already existed as
 * flat settings (glow, vignette, grain, lens, chromatic, shockwave,
 * lens rain, kick strength) keep living in those fields; the panel
 * edits them directly so there is one value, never two.
 */

/** "Cor da imagem" for every template: brightness/contrast/saturation. */
data class TemplateFxColor(
    val brightness: Float = 1f,
    val contrast: Float = 1f,
    val saturation: Float = 1f
) {
    fun sanitized() = copy(
        brightness = brightness.fxValid(0.5f, 1.5f, 1f),
        contrast = contrast.fxValid(0.5f, 1.6f, 1f),
        saturation = saturation.fxValid(0f, 2f, 1f)
    )
}

/** Background treatment shared by every scene. */
data class TemplateFxBackground(
    /** Crushes the dark parts of the scene toward black (0 = off). */
    val dim: Float = 0f,
    /** 1.77.0: softens the whole picture toward its blurred glow. */
    val blur: Float = 0f,
    /** 1.77.0: mirrored halves (0 off, 1 full mirror). */
    val mirror: Float = 0f,
    /** 1.77.0: kaleidoscope wedges on the whole picture. */
    val kaleido: Float = 0f,
    /** 1.77.0: swirl / liquid distortion of the background. */
    val swirl: Float = 0f,
    /** 1.77.0: water ripple distortion. */
    val ripple: Float = 0f
) {
    fun sanitized() = copy(
        dim = dim.fxValid(0f, 1f, 0f), blur = blur.fxValid(0f, 1f, 0f),
        mirror = mirror.fxValid(0f, 1f, 0f), kaleido = kaleido.fxValid(0f, 1f, 0f),
        swirl = swirl.fxValid(0f, 1f, 0f), ripple = ripple.fxValid(0f, 1f, 0f))
}

/** 1.77.0 centre/cover equivalent for every scene (composite). */
data class TemplateFxCenter(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    /** Rounded-corner mask of the whole picture (0 = square). */
    val corner: Float = 0f,
    /** Neon ring around the centre (0 = off). */
    val ring: Float = 0f,
    val ringSize: Float = 1f,
    val ringSpin: Float = 0f
) {
    fun sanitized() = copy(
        scale = scale.fxValid(0.6f, 1.6f, 1f),
        offsetX = offsetX.fxValid(-0.4f, 0.4f, 0f),
        offsetY = offsetY.fxValid(-0.4f, 0.4f, 0f),
        corner = corner.fxValid(0f, 1f, 0f),
        ring = ring.fxValid(0f, 1.5f, 0f),
        ringSize = ringSize.fxValid(0.4f, 1.8f, 1f),
        ringSpin = ringSpin.fxValid(-2f, 2f, 0f))
}

/** 1.77.0 beat colour / vignette / drop director equivalents. */
data class TemplateFxBeat(
    val vignetteBeat: Float = 0f,
    val beatColor: Float = 0f,
    val tint: Float = 0f,
    val dropPunch: Float = 0f,
    val glitchSlice: Float = 0f,
    val sheen: Float = 0f
) {
    fun sanitized() = copy(
        vignetteBeat = vignetteBeat.fxValid(0f, 1.5f, 0f),
        beatColor = beatColor.fxValid(0f, 1.5f, 0f),
        tint = tint.fxValid(0f, 1f, 0f),
        dropPunch = dropPunch.fxValid(0f, 1.5f, 0f),
        glitchSlice = glitchSlice.fxValid(0f, 1f, 0f),
        sheen = sheen.fxValid(0f, 1f, 0f))
}

/** 1.77.0 Efeitos 2.0 equivalents drawn over any scene. */
data class TemplateFxStage(
    val grid: Float = 0f,
    val aurora: Float = 0f,
    val tunnel: Float = 0f,
    val rays: Float = 0f,
    val bokeh: Float = 0f,
    val waveLine: Float = 0f,
    val speed: Float = 1f
) {
    fun sanitized() = copy(
        grid = grid.fxValid(0f, 1f, 0f), aurora = aurora.fxValid(0f, 1f, 0f),
        tunnel = tunnel.fxValid(0f, 1f, 0f), rays = rays.fxValid(0f, 1f, 0f),
        bokeh = bokeh.fxValid(0f, 1f, 0f), waveLine = waveLine.fxValid(0f, 1f, 0f),
        speed = speed.fxValid(0.2f, 3f, 1f))
}

/** 1.77.0 cinema camera / VHS / entrance equivalents. */
data class TemplateFxScreen(
    val dolly: Float = 0f,
    val drift: Float = 0f,
    val letterbox: Float = 0f,
    val scanlines: Float = 0f,
    val tracking: Float = 0f,
    val jitter: Float = 0f,
    val tapeNoise: Float = 0f,
    val crt: Float = 0f,
    val duotone: Float = 0f,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
    val hookZoom: Float = 0f
) {
    fun sanitized() = copy(
        dolly = dolly.fxValid(0f, 1f, 0f), drift = drift.fxValid(0f, 1f, 0f),
        letterbox = letterbox.fxValid(0f, 1f, 0f),
        scanlines = scanlines.fxValid(0f, 1f, 0f),
        tracking = tracking.fxValid(0f, 1f, 0f),
        jitter = jitter.fxValid(0f, 1f, 0f),
        tapeNoise = tapeNoise.fxValid(0f, 1f, 0f),
        crt = crt.fxValid(0f, 1f, 0f), duotone = duotone.fxValid(0f, 1f, 0f),
        fadeInSec = fadeInSec.fxValid(0f, 4f, 0f),
        fadeOutSec = fadeOutSec.fxValid(0f, 4f, 0f),
        hookZoom = hookZoom.fxValid(0f, 1f, 0f))
}

/**
 * Procedural sparkle particles drawn in the composite over any
 * scene (the scene's own particles keep their own controls).
 * Amount 0 = off, the neutral default.
 */
data class TemplateFxParticles(
    val amount: Float = 0f,
    val size: Float = 1f,
    val speed: Float = 1f,
    /** 1.77.0 style: 0 poeira, 1 faíscas, 2 brasas, 3 neve, 4 purpurina. */
    val style: Int = 0,
    /** 1.77.0 colour: 0 destaque, 1 branco, 2 apoio. */
    val colorMode: Int = 0
) {
    fun sanitized() = copy(
        amount = amount.fxValid(0f, 1f, 0f),
        size = size.fxValid(0.4f, 2.5f, 1f),
        speed = speed.fxValid(0.2f, 3f, 1f),
        style = style.coerceIn(0, 4), colorMode = colorMode.coerceIn(0, 2)
    )
}

/** Bass reaction that belongs to the whole frame, any scene. */
data class TemplateFxReaction(
    /** Zoom pulse on each kick (0 = off, no flash, only scale). */
    val pulseZoom: Float = 0f
) {
    fun sanitized() = copy(pulseZoom = pulseZoom.fxValid(0f, 1.5f, 0f))
}

data class TemplateFxCustom(
    val color: TemplateFxColor = TemplateFxColor(),
    val background: TemplateFxBackground = TemplateFxBackground(),
    val particles: TemplateFxParticles = TemplateFxParticles(),
    val reaction: TemplateFxReaction = TemplateFxReaction(),
    val center: TemplateFxCenter = TemplateFxCenter(),
    val beat: TemplateFxBeat = TemplateFxBeat(),
    val stage: TemplateFxStage = TemplateFxStage(),
    val screen: TemplateFxScreen = TemplateFxScreen()
) {
    fun sanitized() = copy(
        color = color.sanitized(),
        background = background.sanitized(),
        particles = particles.sanitized(),
        reaction = reaction.sanitized(),
        center = center.sanitized(), beat = beat.sanitized(),
        stage = stage.sanitized(), screen = screen.sanitized()
    )

    val isNeutral: Boolean get() = sanitized() == TemplateFxCustom()
}

private fun Float.fxValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/** Pure logic shared by the renderer, the panel and the tests. */
internal object TemplateFxLogic {

    /**
     * Kick envelope for the frame pulse: from the timestamped kick
     * age only, so preview and the frame-by-frame MP4 agree.
     */
    fun pulseEnvelope(kickAgeMs: Float, kickStrength: Float): Float {
        if (!kickAgeMs.isFinite() || kickAgeMs < 0f || kickAgeMs > 600f)
            return 0f
        val s = if (kickStrength.isFinite())
            kickStrength.coerceIn(0f, 1.5f) else 0f
        return (s * exp(-kickAgeMs / 140f)).coerceIn(0f, 1.5f)
    }

    /** 1.77.0 entrance/exit fade from media time only (1 = fully shown). */
    fun entranceFade(fx: TemplateFxCustom, mediaSec: Float, durationSec: Float): Float {
        val sc = fx.sanitized().screen
        var v = 1f
        if (sc.fadeInSec > 0.001f) v = minOf(v, (mediaSec / sc.fadeInSec).coerceIn(0f, 1f))
        if (sc.fadeOutSec > 0.001f && durationSec > sc.fadeOutSec + 0.5f)
            v = minOf(v, ((durationSec - mediaSec) / sc.fadeOutSec).coerceIn(0f, 1f))
        return v
    }

    /** Extra composite zoom from the pulse control (0 = no zoom). */
    fun pulseZoomAmount(fx: TemplateFxCustom, kickAgeMs: Float,
                        kickStrength: Float): Float =
        fx.sanitized().reaction.pulseZoom * 0.055f *
            pulseEnvelope(kickAgeMs, kickStrength)

    /**
     * The accent/support pair of whichever family is on screen, for
     * the moldura, the margin gradient and the particles. Reads the
     * same fields the family panel edits, so changing the accent
     * colour there recolours these too.
     */
    fun accentColor(settings: VisualizerSettings): Color = when {
        settings.isKaleidoPlayer ->
            settings.kaleidoPlayer.sanitized().resolvedAccent()
        settings.isSpectrumRing ->
            settings.spectrumRing.sanitized().resolvedPrimary()
        settings.isParedao -> settings.paredao.sanitized().resolvedPrimary()
        settings.isSignatureStage ->
            settings.signatureStage.sanitized().resolvedPrimary()
        settings.isCoverStage && settings.cover.playerOn ->
            StudioHex.color(settings.cover.playerAccentHex, Color.White)
        settings.isCoverStage ->
            StudioHex.color(settings.cover.extrasColorHex, Color.White)
        else -> settings.artPalette().middle
    }

    fun supportColor(settings: VisualizerSettings): Color = when {
        settings.isKaleidoPlayer ->
            settings.kaleidoPlayer.sanitized().resolvedSupport()
        settings.isSpectrumRing ->
            settings.spectrumRing.sanitized().resolvedSupport()
        settings.isParedao -> settings.paredao.sanitized().resolvedSupport()
        settings.isSignatureStage ->
            settings.signatureStage.sanitized().resolvedSupport()
        settings.isCoverStage ->
            StudioHex.color(settings.cover.ringColorHex, Color.White)
        else -> settings.artPalette().bottom
    }
}

/** JSON for [TemplateFxCustom]; absent object = neutral (old project). */
internal object TemplateFxJson {
    fun write(fx: TemplateFxCustom): JSONObject {
        val f = fx.sanitized()
        return JSONObject().apply {
            put("color", JSONObject().apply {
                put("brightness", f.color.brightness.toDouble())
                put("contrast", f.color.contrast.toDouble())
                put("saturation", f.color.saturation.toDouble())
            })
            put("background", JSONObject().apply {
                put("dim", f.background.dim.toDouble())
                put("blur", f.background.blur.toDouble())
                put("mirror", f.background.mirror.toDouble())
                put("kaleido", f.background.kaleido.toDouble())
                put("swirl", f.background.swirl.toDouble())
                put("ripple", f.background.ripple.toDouble())
            })
            put("center", JSONObject().apply {
                put("scale", f.center.scale.toDouble()); put("offsetX", f.center.offsetX.toDouble())
                put("offsetY", f.center.offsetY.toDouble()); put("corner", f.center.corner.toDouble())
                put("ring", f.center.ring.toDouble()); put("ringSize", f.center.ringSize.toDouble())
                put("ringSpin", f.center.ringSpin.toDouble())
            })
            put("beat", JSONObject().apply {
                put("vignetteBeat", f.beat.vignetteBeat.toDouble()); put("beatColor", f.beat.beatColor.toDouble())
                put("tint", f.beat.tint.toDouble()); put("dropPunch", f.beat.dropPunch.toDouble())
                put("glitchSlice", f.beat.glitchSlice.toDouble()); put("sheen", f.beat.sheen.toDouble())
            })
            put("stage", JSONObject().apply {
                put("grid", f.stage.grid.toDouble()); put("aurora", f.stage.aurora.toDouble())
                put("tunnel", f.stage.tunnel.toDouble()); put("rays", f.stage.rays.toDouble())
                put("bokeh", f.stage.bokeh.toDouble()); put("waveLine", f.stage.waveLine.toDouble())
                put("speed", f.stage.speed.toDouble())
            })
            put("screen", JSONObject().apply {
                put("dolly", f.screen.dolly.toDouble()); put("drift", f.screen.drift.toDouble())
                put("letterbox", f.screen.letterbox.toDouble()); put("scanlines", f.screen.scanlines.toDouble())
                put("tracking", f.screen.tracking.toDouble()); put("jitter", f.screen.jitter.toDouble())
                put("tapeNoise", f.screen.tapeNoise.toDouble()); put("crt", f.screen.crt.toDouble())
                put("duotone", f.screen.duotone.toDouble()); put("fadeInSec", f.screen.fadeInSec.toDouble())
                put("fadeOutSec", f.screen.fadeOutSec.toDouble()); put("hookZoom", f.screen.hookZoom.toDouble())
            })
            put("particles", JSONObject().apply {
                put("amount", f.particles.amount.toDouble())
                put("size", f.particles.size.toDouble())
                put("speed", f.particles.speed.toDouble())
                put("style", f.particles.style); put("colorMode", f.particles.colorMode)
            })
            put("reaction", JSONObject().apply {
                put("pulseZoom", f.reaction.pulseZoom.toDouble())
            })
        }
    }

    fun read(o: JSONObject?): TemplateFxCustom {
        if (o == null) return TemplateFxCustom()
        val d = TemplateFxCustom()
        val color = o.optJSONObject("color")
        val background = o.optJSONObject("background")
        val particles = o.optJSONObject("particles")
        val reaction = o.optJSONObject("reaction")
        val center = o.optJSONObject("center"); val beat = o.optJSONObject("beat")
        val stage = o.optJSONObject("stage"); val screen = o.optJSONObject("screen")
        fun num(obj: JSONObject?, name: String, fallback: Float): Float =
            obj?.optDouble(name, fallback.toDouble())?.toFloat() ?: fallback
        return TemplateFxCustom(
            color = TemplateFxColor(
                brightness = num(color, "brightness", d.color.brightness),
                contrast = num(color, "contrast", d.color.contrast),
                saturation = num(color, "saturation", d.color.saturation)
            ),
            background = TemplateFxBackground(
                dim = num(background, "dim", d.background.dim),
                blur = num(background, "blur", 0f), mirror = num(background, "mirror", 0f),
                kaleido = num(background, "kaleido", 0f), swirl = num(background, "swirl", 0f),
                ripple = num(background, "ripple", 0f)
            ),
            center = TemplateFxCenter(
                scale = num(center, "scale", 1f), offsetX = num(center, "offsetX", 0f),
                offsetY = num(center, "offsetY", 0f), corner = num(center, "corner", 0f),
                ring = num(center, "ring", 0f), ringSize = num(center, "ringSize", 1f),
                ringSpin = num(center, "ringSpin", 0f)),
            beat = TemplateFxBeat(
                vignetteBeat = num(beat, "vignetteBeat", 0f), beatColor = num(beat, "beatColor", 0f),
                tint = num(beat, "tint", 0f), dropPunch = num(beat, "dropPunch", 0f),
                glitchSlice = num(beat, "glitchSlice", 0f), sheen = num(beat, "sheen", 0f)),
            stage = TemplateFxStage(
                grid = num(stage, "grid", 0f), aurora = num(stage, "aurora", 0f),
                tunnel = num(stage, "tunnel", 0f), rays = num(stage, "rays", 0f),
                bokeh = num(stage, "bokeh", 0f), waveLine = num(stage, "waveLine", 0f),
                speed = num(stage, "speed", 1f)),
            screen = TemplateFxScreen(
                dolly = num(screen, "dolly", 0f), drift = num(screen, "drift", 0f),
                letterbox = num(screen, "letterbox", 0f), scanlines = num(screen, "scanlines", 0f),
                tracking = num(screen, "tracking", 0f), jitter = num(screen, "jitter", 0f),
                tapeNoise = num(screen, "tapeNoise", 0f), crt = num(screen, "crt", 0f),
                duotone = num(screen, "duotone", 0f), fadeInSec = num(screen, "fadeInSec", 0f),
                fadeOutSec = num(screen, "fadeOutSec", 0f), hookZoom = num(screen, "hookZoom", 0f)),
            particles = TemplateFxParticles(
                amount = num(particles, "amount", d.particles.amount),
                size = num(particles, "size", d.particles.size),
                speed = num(particles, "speed", d.particles.speed),
                style = particles?.optInt("style", 0) ?: 0,
                colorMode = particles?.optInt("colorMode", 0) ?: 0
            ),
            reaction = TemplateFxReaction(
                pulseZoom = num(reaction, "pulseZoom", d.reaction.pulseZoom)
            )
        ).sanitized()
    }
}
