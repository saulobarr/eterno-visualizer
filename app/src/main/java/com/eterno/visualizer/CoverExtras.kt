package com.eterno.visualizer

/**
 * Efeitos 2.0 (1.18.0): pure rules of the new background, cover and front effects,
 * shared by the renderer and the JVM tests. Every value is a function of the controls,
 * the media time and the analysed reaction, so preview and MP4 match.
 */
internal object CoverExtras {
    /** Effect clock (s): media time scaled by the speed slider (0.3x..1.7x). */
    fun time(c: CoverStageControls, mediaSec: Float): Float =
        mediaSec.coerceAtLeast(0f) * (.30f + 1.40f * c.extrasSpeed.coerceIn(0f, 1f))

    /** Kick drive of the new effects: the stage reaction scaled by "Reação ao som". */
    fun kick(c: CoverStageControls, react: Float): Float =
        (react.coerceIn(0f, 1.4f) * c.extrasReact.coerceIn(0f, 1f) * 1.4f).coerceIn(0f, 1.4f)

    /** Bass drive (0..1) for the outline's waves and the aurora's breath. */
    fun bass(c: CoverStageControls, bass: Float): Float =
        (bass.coerceIn(0f, 1f) * (.4f + .6f * c.extrasReact.coerceIn(0f, 1f))).coerceIn(0f, 1f)

    fun backgroundOn(c: CoverStageControls) = c.fxGrid > 0f || c.fxFloaters > 0f || c.fxAurora > 0f ||
        c.waveLine > 0f || c.stageFx.on

    /**
     * True when no pass reads the blurred cover this frame: an opaque Prévia 30s or
     * Cápsula card over black, or a black / deep-colour background without the glass
     * card (which frosts the blur behind itself).
     */
    fun blurUnused(c: CoverStageControls): Boolean {
        val glass = c.playerOn && c.playerStyle == CoverPlayerStyle.GLASS
        return (c.playerOn && c.playerBackdrop && !glass) || (c.bgMode != CoverBgMode.PHOTO && !glass)
    }
    /** 1.32.0: the creator's image or video is set for the background. */
    fun mediaOn(c: CoverStageControls) = c.bgMediaEnabled && c.bgMediaUri.isNotBlank()
    fun frontOn(c: CoverStageControls) = c.fxRays > 0f || c.fxBokeh > 0f

    /**
     * Shorts black backdrop: the stage pass runs over black only when something there
     * can be seen (the new background effects, dust, light leaks, grain, the logo, the
     * VHS look). Otherwise a plain clear, as before 1.18.0.
     */
    fun stageOnBlack(c: CoverStageControls): Boolean = backgroundOn(c) || mediaOn(c) ||
        c.fxDust > 0f || c.fxLightLeak > 0f || c.fxGrain > 0f || c.logoEnabled ||
        c.vhsScanlines > 0f || c.vhsNoise > 0f || c.vhsTape > 0f ||
        // 1.47.0: every screen effect and the ring round the Shorts card show on black too.
        screenFxOn(c) || c.beatVignette > 0f || (c.playerOn && c.ringStyle != CoverRingStyle.OFF && c.ringAmount > 0f)

    /**
     * 1.47.0: the screen (VHS) effects that the stage shader applies to the frame. With the
     * Shorts card on they also run over the card, in a pass of their own after it. The beat
     * vignette is a background vignette: it stays in the stage pass, under the card.
     */
    fun screenFxOn(c: CoverStageControls): Boolean =
        c.vhsScanlines > 0f || c.vhsNoise > 0f || c.vhsTape > 0f || c.vhsWarp > 0f || c.vhsBars > 0f ||
        c.vhsTracking > 0f || c.vhsJitter > 0f || c.vhsChroma > 0f || c.fxLens > 0f || c.fxCrt > 0f || c.fxHalftone > 0f ||
        c.fxBloom > 0f || c.fxDuotone > 0f || c.beatColor > 0f || c.fxMosaic > 0f

    /** rgb + w (1 = the cover tint), like [CoverParticles.color]. */
    fun color(c: CoverStageControls, out: FloatArray) {
        val rgb = StudioHex.color(c.extrasColorHex, androidx.compose.ui.graphics.Color(0xFF8FB8FF))
        CoverParticles.color(c.extrasColor, floatArrayOf(rgb.red, rgb.green, rgb.blue), out)
    }
}
