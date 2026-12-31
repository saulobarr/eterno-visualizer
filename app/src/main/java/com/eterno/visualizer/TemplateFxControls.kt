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
    val dim: Float = 0f
) {
    fun sanitized() = copy(dim = dim.fxValid(0f, 1f, 0f))
}

/**
 * Procedural sparkle particles drawn in the composite over any
 * scene (the scene's own particles keep their own controls).
 * Amount 0 = off, the neutral default.
 */
data class TemplateFxParticles(
    val amount: Float = 0f,
    val size: Float = 1f,
    val speed: Float = 1f
) {
    fun sanitized() = copy(
        amount = amount.fxValid(0f, 1f, 0f),
        size = size.fxValid(0.4f, 2.5f, 1f),
        speed = speed.fxValid(0.2f, 3f, 1f)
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
    val reaction: TemplateFxReaction = TemplateFxReaction()
) {
    fun sanitized() = copy(
        color = color.sanitized(),
        background = background.sanitized(),
        particles = particles.sanitized(),
        reaction = reaction.sanitized()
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
            })
            put("particles", JSONObject().apply {
                put("amount", f.particles.amount.toDouble())
                put("size", f.particles.size.toDouble())
                put("speed", f.particles.speed.toDouble())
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
        fun num(obj: JSONObject?, name: String, fallback: Float): Float =
            obj?.optDouble(name, fallback.toDouble())?.toFloat() ?: fallback
        return TemplateFxCustom(
            color = TemplateFxColor(
                brightness = num(color, "brightness", d.color.brightness),
                contrast = num(color, "contrast", d.color.contrast),
                saturation = num(color, "saturation", d.color.saturation)
            ),
            background = TemplateFxBackground(
                dim = num(background, "dim", d.background.dim)
            ),
            particles = TemplateFxParticles(
                amount = num(particles, "amount", d.particles.amount),
                size = num(particles, "size", d.particles.size),
                speed = num(particles, "speed", d.particles.speed)
            ),
            reaction = TemplateFxReaction(
                pulseZoom = num(reaction, "pulseZoom", d.reaction.pulseZoom)
            )
        ).sanitized()
    }
}
