package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.sin
import kotlin.math.PI

/**
 * B2.2 — Renders particle effects over the Spectrum preview (Canvas).
 * Integrates with BeatSync to trigger effects on kicks.
 */
internal object SpectrumParticleRenderer {

    /**
     * Draw a particle effect frame at the current time.
     * [effectId] is the effect to draw (e.g., "aurora", "chain_lightning").
     * [timeMs] is playhead position; used for looping effects.
     * [canvasSize] is the preview canvas size.
     * [onKick] true when a kick is detected (for one-shot effects).
     */
    fun drawEffect(
        scope: DrawScope,
        effectId: String,
        timeMs: Long,
        canvasSize: IntSize,
        onKick: Boolean,
        alpha: Float = 1f
    ) {
        if (effectId.isBlank() || effectId == "none") return

        // Placeholder: animated glow circle that pulses on kicks
        // Real implementation: load and draw sprite frames
        val cx = canvasSize.width / 2f
        val cy = canvasSize.height / 2f
        val baseRadius = minOf(canvasSize.width, canvasSize.height) / 4f

        // Pulse on kick or gentle loop
        val phaseMs = if (onKick) 100L else 2000L
        val t = (timeMs % phaseMs).toFloat() / phaseMs
        val pulseScale = if (onKick) {
            // Attack (0-0.3) + decay (0.3-1)
            if (t < 0.3f) 1f + t / 0.3f * 0.3f else 1.3f - t * 0.3f
        } else {
            // Breathing: 0.9 to 1.1
            0.95f + sin(t * PI.toFloat() * 2f) * 0.1f
        }

        val radius = baseRadius * pulseScale
        val color = when (effectId) {
            "chain_lightning", "plasma_ball" -> 0xFF7B68EEu // Purple/magenta for lightning
            "firework_burst", "confetti" -> 0xFFFFD700u // Gold for celebration
            "campfire", "torch" -> 0xFFFF6347u // Red/orange for fire
            "aurora", "fireflies" -> 0xFF87CEEB.toUInt() // Sky blue for weather
            "fountain", "ripples" -> 0xFF4169E1u // Royal blue for water
            else -> 0xFFFFA500u // Orange default
        }

        scope.drawCircle(
            color = Color(color),
            radius = radius,
            center = Offset(cx, cy),
            alpha = alpha * (1f - t * 0.5f) // Fade out
        )
    }
}
