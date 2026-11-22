package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
internal fun SpectrumParticleOverlay(
    effect: SpectrumParticleEffect,
    positionMs: Long,
    beatSync: BeatSyncBridge,
    modifier: Modifier = Modifier,
) {
    if (effect == SpectrumParticleEffect.NONE) return
    val kick = beatSync.impactAt(positionMs * 1000L)
    Canvas(modifier) {
        SpectrumParticleRenderer.drawEffect(this, effect, positionMs, kick)
    }
}
