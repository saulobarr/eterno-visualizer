package com.eterno.visualizer

/** 5.3 / stage 1: stable, extensible IDs. Layers render in this fixed order for now. */
enum class LayerId(val label: String, val description: String) {
    BACKGROUND("Cenário", "Fundo e material procedural"),
    SPECTRUM("Espectro", "Anel, ondas ou barras"),
    PARTICLES("Partículas", "Pontos, brilhos e detalhes"),
    TITLE("Título", "Identidade no centro"),
    CAMERA("Câmera", "Shake e movimento de impacto")
}

enum class AudioRoute(val label: String) {
    NONE("Sem reação"), BASS("Grave"), KICK("Kick"), BOTH("Grave + kick")
}

data class LayerConfig(
    val id: LayerId,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    val audioRoute: AudioRoute = AudioRoute.BOTH,
    val reactivity: Float = 1f
) {
    fun sanitized(): LayerConfig = copy(
        opacity = opacity.coerceIn(0f, 1f),
        reactivity = reactivity.coerceIn(0f, 2f)
    )
}

/** The 5.2 presets map to five named passes; arbitrary custom layers come later. */
data class CompositionProject(val layers: List<LayerConfig> = defaults()) {
    fun layer(id: LayerId): LayerConfig = layers.firstOrNull { it.id == id }
        ?: defaults().first { it.id == id }

    fun withLayer(updated: LayerConfig): CompositionProject {
        val map = LayerId.values().associateWith { layer(it) }.toMutableMap()
        map[updated.id] = updated.sanitized()
        return CompositionProject(LayerId.values().map { map.getValue(it) })
    }

    companion object {
        fun defaults(): List<LayerConfig> = listOf(
            LayerConfig(LayerId.BACKGROUND, audioRoute = AudioRoute.BOTH),
            LayerConfig(LayerId.SPECTRUM, audioRoute = AudioRoute.BOTH, reactivity = .7f),
            LayerConfig(LayerId.PARTICLES, audioRoute = AudioRoute.BASS, reactivity = .55f),
            LayerConfig(LayerId.TITLE, audioRoute = AudioRoute.KICK, reactivity = .35f),
            LayerConfig(LayerId.CAMERA, audioRoute = AudioRoute.KICK)
        )
    }
}

/** Pure calculation shared by the preview and future offline export renderer. */
internal data class LayerAudio(val bass: Float, val kick: Float) {
    val total: Float get() = (bass * .45f + kick).coerceIn(0f, 2f)
}

internal object CompositionAudio {
    fun sample(layer: LayerConfig, bass: Float, kick: Float): LayerAudio {
        if (!layer.visible) return LayerAudio(0f, 0f)
        val gain = layer.reactivity.coerceIn(0f, 2f)
        val b = bass.coerceIn(0f, 1f) * gain
        val k = kick.coerceIn(0f, 1f) * gain
        return when (layer.audioRoute) {
            AudioRoute.NONE -> LayerAudio(0f, 0f)
            AudioRoute.BASS -> LayerAudio(b, 0f)
            AudioRoute.KICK -> LayerAudio(0f, k)
            AudioRoute.BOTH -> LayerAudio(b, k)
        }
    }
}
