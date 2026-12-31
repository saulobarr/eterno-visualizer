package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import kotlin.math.exp

/**
 * Paredão de Som (1.65.0, etapa 1/MVP): grouped controls for the signature
 * speaker-wall scene. Kept in its own data class, outside
 * [CoverStageControls] (which is at the JVM constructor limit — the
 * VerifyError lesson of block 62), and stored as one JSON object with
 * defaults, so old projects open unchanged.
 *
 * Every field is consumed by [ParedaoShader] through the renderer, in the
 * preview and in the MP4 alike. Musical decisions (kick envelope, drop
 * opening) are resolved in Kotlin from the analysed media time; the shader
 * only draws.
 */

/** Colour series: one tap recolours LEDs, halo, SS, beams and floor. */
enum class ParedaoSeries(
    val label: String,
    val subtitle: String,
    /** Main neon. */
    val primary: Color,
    /** Support neon (the diagonal gradient runs primary -> support). */
    val support: Color
) {
    MARCA("Marca Saulo Songs", "Rosa neon e roxo, a identidade do canal",
        Color(0xFFFF2E88), Color(0xFF7B2FFF)),
    HARDTEKK("Hardtekk", "Vermelho e laranja brasa, para o hardtekkk pesado",
        Color(0xFFFF1E1E), Color(0xFFFF6A00)),
    SLOWED("Slowed", "Roxo e magenta suave, para slowed/reverb",
        Color(0xFF8A3FFC), Color(0xFFFF4FD8)),
    FUNK("Funk", "Ciano e verde-água, para funk brasileiro",
        Color(0xFF00E5FF), Color(0xFF00FFB2)),
    CUSTOM("Personalizada", "Escolha duas cores livres para o paredão",
        Color(0xFFFF2E88), Color(0xFF00E5FF))
}

/** What lives in the centre module of the wall. */
enum class ParedaoCenterMode(val label: String, val subtitle: String) {
    SS("SS com coroa", "Só o monograma coroado, assinatura do canal"),
    CAPA("Capa", "A capa da música no módulo central"),
    SS_CAPA("SS + capa", "Capa no centro e o SS coroando acima dela"),
    LOGO("Logo próprio", "Seu logo PNG transparente no módulo central")
}

data class ParedaoControls(
    val series: ParedaoSeries = ParedaoSeries.MARCA,
    val centerMode: ParedaoCenterMode = ParedaoCenterMode.SS,
    /** Cone/wall push on the kick. 1 = approved MVP look, 0 = still cones. */
    val conePush: Float = 1f,
    /** LED strips, beams and halo intensity ("luz de baile"). */
    val ledIntensity: Float = 1f,
    /** The wall halves slide open on the drop. */
    val dropOpen: Boolean = true,
    /** How far the wall opens on the drop. */
    val dropOpenStrength: Float = 1f,
    /**
     * Etapa 2 (1.67.0): section choreography master (intro/verse/build/drop/
     * break, kick echoes, LED chase). 1 = etapa 2 look, 0 = back to the
     * approved MVP behaviour. Old projects get 1: same series/centre/push,
     * the wall just dances by section now.
     */
    val choreography: Float = 1f,
    /** Virtual camera: dolly, parallax, subtle roll and kick punch. */
    val camera: Float = 1f,
    /** Layered fog/smoke density. */
    val smoke: Float = 1f,
    /** Rising embers density. */
    val embers: Float = 1f,
    /**
     * Spatial supersampling (1.5x) on export only, and only in the Máximo
     * quality: the scene renders bigger and the composite downsamples into
     * the encoder surface. Preview never pays for it. Capped by output size
     * and the driver's max texture (see ParedaoQuality.ssaaFactor).
     */
    val maxQualitySsaa: Boolean = true,
    /** 1.69.0: allow hiding the bottom song title/artist cleanly. */
    val showTitle: Boolean = true,
    /** 1.69.0: custom neon pair used when [series] is [ParedaoSeries.CUSTOM]. */
    val customPrimaryHex: String = "#FF2E88",
    val customSupportHex: String = "#00E5FF",
    /** 1.69.0: optical refraction shockwave ring on strong kicks and drops. */
    val shockwave: Float = 0.55f,
    /** 1.69.0: elastic pre-drop suction/tape-stop tension in the last 400 ms before a drop. */
    val preDropSuction: Float = 0.65f,
    /** 1.69.0: refractive raindrops running down the camera glass, jumping on kicks. */
    val lensRain: Float = 0f,
    /** 1.76.0: centre module (SS/capa/logo) size, like the cover size of the player templates. */
    val centerSize: Float = 1f,
    /** 1.76.0: centre module vertical shift, fraction of frame height. */
    val centerY: Float = 0f,
    /** 1.76.0: song title/artist size under the wall. */
    val titleSize: Float = 1f
) {
    fun resolvedPrimary(): Color =
        if (series == ParedaoSeries.CUSTOM) StudioHex.color(customPrimaryHex, series.primary)
        else series.primary

    fun resolvedSupport(): Color =
        if (series == ParedaoSeries.CUSTOM) StudioHex.color(customSupportHex, series.support)
        else series.support

    fun sanitized() = copy(
        conePush = conePush.paredaoValid(0f, 2f, 1f),
        ledIntensity = ledIntensity.paredaoValid(0f, 2f, 1f),
        dropOpenStrength = dropOpenStrength.paredaoValid(0f, 1.5f, 1f),
        choreography = choreography.paredaoValid(0f, 1.5f, 1f),
        camera = camera.paredaoValid(0f, 1.5f, 1f),
        smoke = smoke.paredaoValid(0f, 2f, 1f),
        embers = embers.paredaoValid(0f, 2f, 1f),
        customPrimaryHex = StudioHex.safe(customPrimaryHex, "#FF2E88"),
        customSupportHex = StudioHex.safe(customSupportHex, "#00E5FF"),
        shockwave = shockwave.paredaoValid(0f, 1.5f, 0.55f),
        preDropSuction = preDropSuction.paredaoValid(0f, 1.5f, 0.65f),
        lensRain = lensRain.paredaoValid(0f, 1.5f, 0f),
        centerSize = centerSize.paredaoValid(0.5f, 1.6f, 1f),
        centerY = centerY.paredaoValid(-0.25f, 0.25f, 0f),
        titleSize = titleSize.paredaoValid(0.6f, 1.6f, 1f)
    )
}

private fun Float.paredaoValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/** Pure media-time choreography for the MVP, tested on the JVM. */
internal object ParedaoFrameLogic {
    /**
     * Kick envelope from the timestamped kick age only (no frame history):
     * fast attack, ~180 ms elastic decay with a small rebound, so preview
     * and the frame-by-frame export agree at any media time.
     */
    fun kickEnvelope(kickAgeMs: Float, strength: Float): Float {
        if (!kickAgeMs.isFinite() || kickAgeMs < 0f || kickAgeMs > 700f) return 0f
        val s = if (strength.isFinite()) strength.coerceIn(0f, 1.5f) else 0f
        val decay = exp(-kickAgeMs / 150f)
        val reboundAge = (kickAgeMs - 230f) / 75f
        val rebound = 0.22f * exp(-reboundAge * reboundAge)
        return (s * (decay - rebound)).coerceIn(0f, 1.5f)
    }

    /**
     * Wall opening 0..~1.2 from the analysed drop envelope. Disabled (or a
     * zero strength) means the wall never opens; the rest of the
     * choreography is untouched.
     */
    fun openAmount(drop: Float, controls: ParedaoControls): Float {
        val c = controls.sanitized()
        if (!c.dropOpen || c.dropOpenStrength <= 0f) return 0f
        val d = if (drop.isFinite()) drop.coerceIn(0f, 1f) else 0f
        val eased = d * d * (3f - 2f * d)
        return (eased * c.dropOpenStrength).coerceIn(0f, 1.2f)
    }

    /** Speaker grid per format: the same scene, reframed. */
    fun gridColumns(aspect: Float): Int = if (aspect < 1f) 4 else 7
    fun gridRows(aspect: Float): Int = if (aspect < 1f) 6 else 4
}
