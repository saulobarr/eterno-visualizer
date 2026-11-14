package com.eterno.visualizer

/**
 * Editable, isolated visual components for the Crimson preset.
 *
 * Kept outside the low-level GPU renderer so future templates can reuse
 * equivalent components without copying rendering logic.
 *
 * Values are normalized so old v3 projects safely load the default scene.
 * Each field is applied to BOTH the live and offline shader.
 */
data class CrimsonControls(
    val ringLevel: Float = 1f,
    val outerBarsLevel: Float = 1f,
    val outerBarsWidth: Float = 1f,
    val ribbonLevel: Float = 1f,
    val particleLevel: Float = 1f,
    val atmosphereLevel: Float = 1f,
    val logoScale: Float = 1f,
    val kickRippleLevel: Float = 1f,
    // Feline: size of the second logo (name art) and random camera drift.
    val secondLogoScale: Float = 1f,
    val motionLevel: Float = 1f
) {
    fun sanitized() = copy(
        ringLevel = ringLevel.valid(0f, 1.6f, 1f),
        outerBarsLevel = outerBarsLevel.valid(0f, 2f, 1f),
        outerBarsWidth = outerBarsWidth.valid(.4f, 2f, 1f),
        ribbonLevel = ribbonLevel.valid(0f, 2f, 1f),
        particleLevel = particleLevel.valid(0f, 2f, 1f),
        atmosphereLevel = atmosphereLevel.valid(0f, 2f, 1f),
        logoScale = logoScale.valid(.4f, 1.7f, 1f),
        kickRippleLevel = kickRippleLevel.valid(0f, 2f, 1f),
        secondLogoScale = secondLogoScale.valid(.4f, 1.7f, 1f),
        motionLevel = motionLevel.valid(0f, 2f, 1f)
    )
}

private fun Float.valid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback
