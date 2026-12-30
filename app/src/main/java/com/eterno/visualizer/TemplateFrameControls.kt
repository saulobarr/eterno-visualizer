package com.eterno.visualizer

import org.json.JSONObject

/**
 * Block 75 (1.75.0-personalizacao-geral): the whole-template framing every
 * template shares — "Tamanho geral do template" plus horizontal/vertical
 * position — applied once in the shared composite pass, so it works in
 * every scene (Cover Stage players, Paredão, Turbo, Laser, Spectrum
 * Circular, Player Caleidoscópio, Feline and the classic spectrum alike)
 * with the exact same picture in preview and MP4.
 *
 * Why the composite: each scene shader owns its foreground, but they all
 * land in the same scene target before the composite. Scaling there moves
 * cover, title, bars, wave and ring together — nothing is cut by the
 * frame edge or the TikTok zones — without rewriting eight shaders or
 * changing any approved default picture. 100% + centred is the identity,
 * so an old project (no templateFrame object in its JSON) opens exactly
 * as saved. Element sizes that already existed (card size, circle size,
 * cover size) keep working underneath as fine adjustments.
 */
data class TemplateFrameCustom(
    /** Whole-template scale. 1 = the template's own framing. */
    val scale: Float = 1f,
    /** Horizontal shift, fraction of frame width. Positive = right. */
    val offsetX: Float = 0f,
    /** Vertical shift, fraction of frame height. Positive = up. */
    val offsetY: Float = 0f
) {
    fun sanitized() = copy(
        scale = scale.frameValid(MIN_SCALE, MAX_SCALE, 1f),
        offsetX = offsetX.frameValid(-MAX_OFFSET, MAX_OFFSET, 0f),
        offsetY = offsetY.frameValid(-MAX_OFFSET, MAX_OFFSET, 0f)
    )

    val isIdentity: Boolean
        get() = sanitized().let {
            it.scale == 1f && it.offsetX == 0f && it.offsetY == 0f
        }

    companion object {
        const val MIN_SCALE = 0.40f
        const val MAX_SCALE = 1.35f
        const val MAX_OFFSET = 0.25f
    }
}

private fun Float.frameValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/** Which family a preset belongs to, for the customization audit. */
enum class TemplateFamily(val label: String) {
    COVER_PLAYER("Player sobre a capa (Cover Stage)"),
    COVER_STAGE("Capa e efeitos (Cover Stage)"),
    SPEAKER_WALL("Paredão de Som"),
    SIGNATURE("Palco de assinatura (Turbo/Laser)"),
    SPECTRUM_RING("Spectrum Circular"),
    KALEIDO("Player Caleidoscópio"),
    SPECTRUM("Spectrum clássico/Feline")
}

/**
 * Pure mapping shared by the panel and the contract tests: every preset
 * exposes the whole-template size (composite), and each family names the
 * bars/wave and accent controls that really move its picture, so the
 * quick group at the top of Personalizar never shows an inert slider.
 */
internal object TemplateFrameLogic {

    fun familyOf(preset: StudioPreset): TemplateFamily = familyOf(preset.apply())

    fun familyOf(settings: VisualizerSettings): TemplateFamily = when {
        settings.isKaleidoPlayer -> TemplateFamily.KALEIDO
        settings.isSpectrumRing -> TemplateFamily.SPECTRUM_RING
        settings.isParedao -> TemplateFamily.SPEAKER_WALL
        settings.isSignatureStage -> TemplateFamily.SIGNATURE
        settings.isCoverStage && settings.cover.playerOn ->
            TemplateFamily.COVER_PLAYER
        settings.isCoverStage -> TemplateFamily.COVER_STAGE
        else -> TemplateFamily.SPECTRUM
    }

    /** Every scene goes through the composite, so every preset has it. */
    fun hasWholeTemplateSize(preset: StudioPreset): Boolean =
        preset.apply().scene != StudioScene.LYRICS

    /**
     * Source UV the composite samples for output [uv] under [frame]:
     * mirrors COMPOSITE_FS (aspect-corrected centred space, offset in
     * frame fractions, positive offsetY = picture moves up). Outside
     * 0..1 the shader paints black instead of stretching the edge.
     */
    fun sourceUv(u: Float, v: Float, frame: TemplateFrameCustom,
                 aspect: Float): Pair<Float, Float> {
        val f = frame.sanitized()
        val a = aspect.coerceAtLeast(0.1f)
        val qx = ((u - 0.5f) * a - f.offsetX * a) / f.scale
        val qy = ((v - 0.5f) - f.offsetY) / f.scale
        return (qx / a + 0.5f) to (qy + 0.5f)
    }

    /** True when the whole scaled picture fits inside the frame. */
    fun fitsInside(frame: TemplateFrameCustom): Boolean {
        val f = frame.sanitized()
        return f.scale + 2f * kotlin.math.abs(f.offsetX) <= 1f &&
            f.scale + 2f * kotlin.math.abs(f.offsetY) <= 1f
    }
}

/** JSON for [TemplateFrameCustom]; absent object = identity (old project). */
internal object TemplateFrameJson {
    fun write(frame: TemplateFrameCustom): JSONObject {
        val f = frame.sanitized()
        return JSONObject().apply {
            put("scale", f.scale.toDouble())
            put("offsetX", f.offsetX.toDouble())
            put("offsetY", f.offsetY.toDouble())
        }
    }

    fun read(o: JSONObject?): TemplateFrameCustom {
        if (o == null) return TemplateFrameCustom()
        val d = TemplateFrameCustom()
        return TemplateFrameCustom(
            scale = o.optDouble("scale", d.scale.toDouble()).toFloat(),
            offsetX = o.optDouble("offsetX", d.offsetX.toDouble()).toFloat(),
            offsetY = o.optDouble("offsetY", d.offsetY.toDouble()).toFloat()
        ).sanitized()
    }
}
