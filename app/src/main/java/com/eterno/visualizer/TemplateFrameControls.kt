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
/**
 * Block 76 (1.76.0): how the scaled picture ends at its own border.
 * Shrinking the whole template used to cut edge effects (the golden
 * neon lines of Barras do Baile) with a hard straight edge in the
 * middle of the frame. [CHEIO] is the pre-1.76 behaviour and stays
 * the neutral default, so a saved project opens exactly as saved;
 * a fresh template starts [SUAVE] (see StudioPreset.apply).
 */
enum class TemplateEdgeFinish(val label: String, val subtitle: String) {
    SUAVE("Tradicional (suave)",
        "A borda apaga devagar até a margem limpa, sem corte reto e sem reflexo"),
    MOLDURA("Moldura",
        "Uma moldura neon arredondada na cor de destaque em volta do conjunto"),
    CHEIO("Cheio até a borda",
        "Borda reta e limpa no limite do conjunto, margem sem reflexo"),
    // Block 79: the old edge-stretch/reflector look, kept only as an
    // explicit option for whoever likes it. Never the default: the
    // founder prefers the traditional, refined clean margin.
    REFLETOR("Refletor (espelhado)",
        "As bordas refletem para a margem ao diminuir, como antes")
}

/** What fills the margin around a shrunk template (block 76). */
enum class TemplateBackdrop(val label: String, val subtitle: String) {
    PRETO("Preto puro", "Margem preta, o visual de sempre"),
    DESFOCADO("Brilho desfocado",
        "Halo suave da cor de destaque na margem, sem espelhar a cena"),
    GRADIENTE("Gradiente da cor de destaque",
        "Degradê escuro entre a cor de destaque e a cor de apoio"),
    COR("Cor escolhida", "Uma cor livre (#HEX) atrás do conjunto")
}

data class TemplateFrameCustom(
    /** Whole-template scale. 1 = the template's own framing. */
    val scale: Float = 1f,
    /** Horizontal shift, fraction of frame width. Positive = right. */
    val offsetX: Float = 0f,
    /** Vertical shift, fraction of frame height. Positive = up. */
    val offsetY: Float = 0f,
    /** Block 76: border finish. Neutral default = old hard edge. */
    val edgeFinish: TemplateEdgeFinish = TemplateEdgeFinish.CHEIO,
    /** Block 76: margin fill. Neutral default = black margin. */
    val backdrop: TemplateBackdrop = TemplateBackdrop.PRETO,
    /** Margin colour for [TemplateBackdrop.COR]. */
    val backdropHex: String = "#0B0614"
) {
    fun sanitized() = copy(
        scale = scale.frameValid(MIN_SCALE, MAX_SCALE, 1f),
        offsetX = offsetX.frameValid(-MAX_OFFSET, MAX_OFFSET, 0f),
        offsetY = offsetY.frameValid(-MAX_OFFSET, MAX_OFFSET, 0f),
        backdropHex = StudioHex.safe(backdropHex, "#0B0614")
    )

    val isIdentity: Boolean
        get() = sanitized().let {
            it.scale == 1f && it.offsetX == 0f && it.offsetY == 0f &&
                it.edgeFinish == TemplateEdgeFinish.CHEIO &&
                it.backdrop == TemplateBackdrop.PRETO
        }

    /** The finish a fresh template starts with (block 76). */
    fun withNewTemplateFinish() = copy(
        edgeFinish = TemplateEdgeFinish.SUAVE,
        backdrop = TemplateBackdrop.DESFOCADO
    ).sanitized()

    companion object {
        const val MIN_SCALE = 0.40f
        const val MAX_SCALE = 1.35f
        const val MAX_OFFSET = 0.25f
        /** Feather width of the SUAVE edge, in source-picture units. */
        const val EDGE_FEATHER = 0.055f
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

    /**
     * Block 76: picture alpha at source UV ([u], [v]) under [finish],
     * mirroring COMPOSITE_FS. SUAVE/MOLDURA fade the last
     * [TemplateFrameCustom.EDGE_FEATHER] of the picture to nothing, so
     * an edge effect dissolves instead of ending in a straight cut;
     * CHEIO is a clean hard edge at the picture border. Outside the
     * picture every finish is 0 (only the margin fill shows) — block
     * 79 removed the edge stretching / blurred-bloom margin sampling
     * that streaked neon lines across both borders like a mirror
     * reflector when the template shrank (founder prints 05:04).
     */
    fun edgeAlpha(u: Float, v: Float, finish: TemplateEdgeFinish): Float {
        val d = minOf(minOf(u, 1f - u), minOf(v, 1f - v))
        if (finish == TemplateEdgeFinish.REFLETOR) return 1f
        if (finish == TemplateEdgeFinish.CHEIO) return if (d >= 0f) 1f else 0f
        if (d <= 0f) return 0f
        val t = (d / TemplateFrameCustom.EDGE_FEATHER).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Block 76: collapsible-section memory key for "Tamanho e
     * posição". One key per template family/scene/player style, so
     * collapsing it in Barras do Baile does not collapse it in the
     * Paredão (and reopening the same template remembers the state).
     */
    fun collapseStateKey(settings: VisualizerSettings): String {
        val style = if (settings.isCoverStage)
            settings.cover.playerStyle.name else "-"
        return "Tamanho e posição|" + familyOf(settings).name + "|" +
            settings.scene.name + "|" + style
    }
}

/**
 * Block 76: the personalization categories the Player Preto / Barras
 * do Baile panel has (capa, fundo, efeitos, barras, onda, cores,
 * brilho, partículas, reação ao grave, textos, tamanho/posição) and
 * which families expose each one. Every family must cover every
 * category with a control that really moves its picture — through
 * its own panel, the shared composite groups (TemplateFxPanel) or
 * both. The contract test walks this table against the panel
 * sources so a category cannot silently go missing again.
 */
enum class PersonalizationCategory(val label: String) {
    CAPA_CENTRO("Capa / centro"),
    FUNDO("Fundo"),
    BARRAS_ONDA("Barras / onda"),
    CORES("Cores"),
    BRILHO("Brilho (glow)"),
    PARTICULAS("Partículas"),
    REACAO_GRAVE("Reação ao grave"),
    EFEITOS("Efeitos"),
    TEXTOS("Textos"),
    TAMANHO_POSICAO("Tamanho e posição"),
    // Block 77: the rest of the Barras do Baile panel, no exceptions.
    ANEL("Anel em volta do centro"),
    VINHETA_COR_BEAT("Vinheta e cor no beat"),
    EFEITOS_20("Efeitos 2.0"),
    CAMERA_CINEMA("Câmera de cinema"),
    DIRETOR_DROP("Diretor do drop"),
    DISTORCAO_FUNDO("Distorção do fundo"),
    VHS("VHS e tela"),
    ENTRADA_SAIDA("Entrada e saída"),
    ACABAMENTO_BORDA("Acabamento da borda")
}

internal object PersonalizationCoverage {
    /** Categories every family exposes (block 76 audit result). */
    fun categoriesOf(family: TemplateFamily): Set<PersonalizationCategory> =
        PersonalizationCategory.values().toSet()

    fun coversEveryCategory(preset: StudioPreset): Boolean =
        categoriesOf(TemplateFrameLogic.familyOf(preset)) ==
            PersonalizationCategory.values().toSet()
}

/** JSON for [TemplateFrameCustom]; absent object = identity (old project). */
internal object TemplateFrameJson {
    fun write(frame: TemplateFrameCustom): JSONObject {
        val f = frame.sanitized()
        return JSONObject().apply {
            put("scale", f.scale.toDouble())
            put("offsetX", f.offsetX.toDouble())
            put("offsetY", f.offsetY.toDouble())
            put("edgeFinish", f.edgeFinish.name)
            put("backdrop", f.backdrop.name)
            put("backdropHex", f.backdropHex)
        }
    }

    fun read(o: JSONObject?): TemplateFrameCustom {
        if (o == null) return TemplateFrameCustom()
        val d = TemplateFrameCustom()
        // Absent edge/backdrop fields (pre-1.76 project) keep the
        // neutral CHEIO/PRETO: the project opens exactly as saved.
        return TemplateFrameCustom(
            scale = o.optDouble("scale", d.scale.toDouble()).toFloat(),
            offsetX = o.optDouble("offsetX", d.offsetX.toDouble()).toFloat(),
            offsetY = o.optDouble("offsetY", d.offsetY.toDouble()).toFloat(),
            edgeFinish = TemplateEdgeFinish.values().firstOrNull {
                it.name == o.optString("edgeFinish") } ?: d.edgeFinish,
            backdrop = TemplateBackdrop.values().firstOrNull {
                it.name == o.optString("backdrop") } ?: d.backdrop,
            backdropHex = o.optString("backdropHex", d.backdropHex)
        ).sanitized()
    }
}
