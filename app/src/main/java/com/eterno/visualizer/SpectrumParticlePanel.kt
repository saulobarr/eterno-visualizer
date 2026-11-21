package com.eterno.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors

/**
 * B2.2 — Spectrum particle effects panel (aba 5 "Partículas & Efeitos").
 * Integrates pixelfx effects with beat sync and real-time preview.
 */
@Composable
internal fun SpectrumParticlePanel(
    currentEffect: SpectrumParticleEffect,
    onEffectChange: (SpectrumParticleEffect) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
    ) {
        Text(
            "Partículas & Efeitos",
            color = EternoColors.Text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            "Escolha um efeito visual para o fundo",
            color = EternoColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // Categories
        listOf(
            "Nenhum" to listOf(SpectrumParticleEffect.NONE),
            "Tempo" to listOf(
                SpectrumParticleEffect.AURORA,
                SpectrumParticleEffect.FIREFLIES,
                SpectrumParticleEffect.CHERRY_BLOSSOMS,
                SpectrumParticleEffect.CLOUDS
            ),
            "Raio" to listOf(
                SpectrumParticleEffect.CHAIN_LIGHTNING,
                SpectrumParticleEffect.PLASMA_BALL
            ),
            "Fogo" to listOf(
                SpectrumParticleEffect.CAMPFIRE,
                SpectrumParticleEffect.TORCH
            ),
            "Água" to listOf(
                SpectrumParticleEffect.FOUNTAIN,
                SpectrumParticleEffect.RIPPLES
            ),
            "Celebração" to listOf(
                SpectrumParticleEffect.FIREWORK_BURST,
                SpectrumParticleEffect.CONFETTI
            )
        ).forEach { (categoryLabel, effects) ->
            Text(
                categoryLabel.uppercase(),
                color = EternoColors.Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .padding(vertical = 10.dp, horizontal = 0.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                effects.forEach { effect ->
                    EternoChip(
                        label = effect.label,
                        selected = currentEffect == effect,
                        onClick = { onEffectChange(effect) }
                    )
                }
                Spacer(Modifier.width(0.dp)) // Padding final
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "Dica: Efeitos sincronizados com o beat (⚡ Raio, 🎆 Celebração) disparam nos kicks detectados. Tempo e Fogo são ambientes contínuos.",
            color = EternoColors.Muted,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
