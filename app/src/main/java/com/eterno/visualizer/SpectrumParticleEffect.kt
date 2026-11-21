package com.eterno.visualizer

/**
 * B2.2 — Spectrum particle effects from pixelfx.
 * Each effect is a category + name, drawable asset, and sync config.
 */
enum class SpectrumParticleEffect(
    val id: String,
    val label: String,
    val category: String,
    val drawableId: Int,
    val looping: Boolean = true,
    val syncToKick: Boolean = false,
    val intensity: Float = 1f
) {
    // Weather — ambient, looping
    AURORA("aurora", "Aurora Boreal", "weather", 0, looping = true, syncToKick = false),
    FIREFLIES("fireflies", "Vaga-lumes", "weather", 0, looping = true, syncToKick = false),
    CHERRY_BLOSSOMS("cherry-blossoms", "Pétalas de Flor", "weather", 0, looping = true, syncToKick = false),
    CLOUDS("clouds", "Nuvens", "weather", 0, looping = true, syncToKick = false),

    // Lightning — kick-sync
    CHAIN_LIGHTNING("chain-lightning", "Raio em Corrente", "lightning", 0, looping = false, syncToKick = true, 0.9f),
    PLASMA_BALL("plasma-ball", "Esfera de Plasma", "lightning", 0, looping = true, syncToKick = false, 0.8f),

    // Particles — kick-sync
    FIREWORK_BURST("firework-burst", "Fogo de Artifício", "explosions", 0, looping = false, syncToKick = true, 1f),
    CONFETTI("confetti", "Confete", "ui", 0, looping = false, syncToKick = true, 0.7f),

    // Water — ambient
    FOUNTAIN("fountain", "Fonte", "water", 0, looping = true, syncToKick = false),
    RIPPLES("ripples", "Ondulações", "water", 0, looping = true, syncToKick = false),

    // Fire — ambient/kick
    CAMPFIRE("campfire", "Fogueira", "fire", 0, looping = true, syncToKick = false, 0.6f),
    TORCH("torch", "Tocha", "fire", 0, looping = true, syncToKick = false, 0.5f),

    // None
    NONE("none", "Nenhum", "none", 0, looping = false, syncToKick = false, 0f);

    companion object {
        fun byId(id: String): SpectrumParticleEffect? = values().firstOrNull { it.id == id }
    }
}
