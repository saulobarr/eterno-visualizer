package com.eterno.visualizer

import kotlin.math.abs

/** Native render passes. BACKGROUND and CAMERA remain fixed at the ends of the pipeline. */
enum class LayerId(val label: String, val description: String) {
    BACKGROUND("Cenário", "Fundo procedural"),
    SPECTRUM("Espectro", "Barras, ondas e anéis"),
    PARTICLES("Partículas", "Pontos e brilhos"),
    TITLE("Título", "Texto central"),
    CAMERA("Câmera", "Shake e impacto da cena")
}

enum class AudioRoute(val label: String) {
    NONE("Sem reação"), BASS("Grave"), KICK("Kick"), BOTH("Grave + kick"),
    SNARE("Caixa"), HI_HAT("Chimbal"), DROP("Drop")
}

enum class EffectKind(val label: String, val description: String) {
    HALO("Halo", "Anéis luminosos com reação ao kick"),
    SHAPE("Forma", "Geometria fluida que dança com a música"),
    RANDOMDISPLACEMENT("Deslocamento aleatório", "Movimento suave independente por barra e partícula, sincronizado ao áudio"),
    BLUREFFECT("Desfoque", "Desfoque gaussiano com intensidade editável"),
    RGBSPLITEFFECT("Separação RGB", "Deslocamento cromático nos graves"),
    MOTIONBLUREFFECT("Rastro", "Desfoque direcional determinístico"),
    MIRROREFFECT("Espelho", "Reflexo horizontal ou vertical"),
    COLORCORRECTION("Cor", "Brilho, contraste e saturação"),
    TWIRLEFFECT("Torção", "Distorção espiral"),
    LIQUIFYEFFECT("Liquify", "Deslocamento fluido da imagem"),
    KALEIDOSCOPE("Caleidoscópio", "Reflexos radiais repetidos"),
    ZOOMBLUREFFECT("Zoom blur", "Desfoque radial a partir de um centro"),
    PIXELEFFECT("Pixel", "Mosaico e pixelização"),
    EDGEEFFECT("Contornos", "Detecção de bordas iluminadas"),
    GODRAYSEFFECT("Raios de luz", "Luz radial de regiões brilhantes"),
    SPHERIFY("Esfera", "Distorção esférica"),
    CURVEEFFECT("Curvatura", "Ondulação geométrica"),
    BULGEPINCHEFFECT("Bulge / Pinch", "Ampliação ou compressão radial")
}

/** Values are normalized to the viewport: offsets -1..1, scale and rotation in degrees. */
data class LayerPose(
    val x: Float = 0f, val y: Float = 0f,
    val scale: Float = 1f, val rotation: Float = 0f,
    val opacity: Float = 1f
) {
    fun sanitized() = copy(
        x = x.coerceIn(-1f, 1f), y = y.coerceIn(-1f, 1f),
        scale = scale.coerceIn(.2f, 3f), rotation = rotation.coerceIn(-180f, 180f),
        opacity = opacity.coerceIn(0f, 1f)
    )
}

data class LayerKeyframe(val timeMs: Long, val pose: LayerPose)

data class LayerConfig(
    val id: LayerId,
    val visible: Boolean = true,
    val locked: Boolean = false,
    val opacity: Float = 1f,
    val audioRoute: AudioRoute = AudioRoute.BOTH,
    val reactivity: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val softMask: Float = 0f,
    val keyframes: List<LayerKeyframe> = emptyList()
) {
    fun basePose() = LayerPose(x, y, scale, rotation, opacity).sanitized()
    fun sanitized(): LayerConfig = copy(
        opacity = opacity.coerceIn(0f, 1f),
        reactivity = reactivity.coerceIn(0f, 2f),
        x = x.coerceIn(-1f, 1f), y = y.coerceIn(-1f, 1f),
        scale = scale.coerceIn(.2f, 3f), rotation = rotation.coerceIn(-180f, 180f),
        softMask = softMask.coerceIn(0f, 1f),
        keyframes = keyframes.filter { it.timeMs in 0..86_400_000L }
            .sortedBy { it.timeMs }.distinctBy { it.timeMs }.take(96)
            .map { it.copy(pose = it.pose.sanitized()) }
    )

    /** Stateless interpolation: seek/export can evaluate any time in any order. */
    fun poseAt(timeMs: Long): LayerPose {
        val frames = keyframes
        if (frames.isEmpty() || timeMs <= 0L) return basePose()
        var before = LayerKeyframe(0L, basePose())
        for (frame in frames) {
            if (frame.timeMs > timeMs) {
                val interval = (frame.timeMs - before.timeMs).coerceAtLeast(1L)
                val t = ((timeMs - before.timeMs).toFloat() / interval).coerceIn(0f, 1f)
                fun mix(a: Float, b: Float) = a + (b - a) * t
                return LayerPose(
                    mix(before.pose.x, frame.pose.x), mix(before.pose.y, frame.pose.y),
                    mix(before.pose.scale, frame.pose.scale),
                    mix(before.pose.rotation, frame.pose.rotation),
                    mix(before.pose.opacity, frame.pose.opacity)
                ).sanitized()
            }
            before = frame
        }
        return before.pose
    }

    fun at(timeMs: Long): LayerConfig {
        val pose = poseAt(timeMs)
        return copy(x = pose.x, y = pose.y, scale = pose.scale,
            rotation = pose.rotation, opacity = pose.opacity)
    }

    fun keyframeAt(timeMs: Long): LayerConfig {
        val time = timeMs.coerceIn(0L, 86_400_000L)
        if (keyframes.any { it.timeMs == time }) return this
        val frames = (keyframes + LayerKeyframe(time, poseAt(time)))
            .sortedBy { it.timeMs }.takeLast(96)
        return copy(keyframes = frames)
    }

    /** Update a keyframe close to playhead, otherwise update the base pose. */
    fun editPoseNear(timeMs: Long, edit: (LayerPose) -> LayerPose): LayerConfig {
        val index = keyframes.indexOfFirst { abs(it.timeMs - timeMs) <= 120L }
        if (index >= 0) {
            val mutable = keyframes.toMutableList()
            mutable[index] = mutable[index].copy(pose = edit(mutable[index].pose).sanitized())
            return copy(keyframes = mutable)
        }
        val p = edit(basePose()).sanitized()
        return copy(x = p.x, y = p.y, scale = p.scale, rotation = p.rotation, opacity = p.opacity)
    }

    fun withoutKeyframe(timeMs: Long): LayerConfig = copy(keyframes = keyframes.filterNot { it.timeMs == timeMs })
}

enum class NativeElementKind(val displayName: String, val description: String) {
    COMPOSITION("Composição", "Grupo de elementos independentes"),
    TEXT("Texto", "Texto personalizável com animação"),
    BARS("Barras", "Espectro ligado ao BeatSync"),
    PARTICLES("Partículas", "Pontos, brilhos e movimento"),
    IMAGE("Imagem", "Camada de imagem selecionada pelo usuário"),
    AUDIOPROVIDER("Provedor de áudio", "Fonte de dados de frequências"),
    APPLOGO("Logo", "Logo e marca do projeto"),
    STATTEXT("Informações", "Título, duração e tempo da faixa"),
    DUMMYELEMENT("Elemento auxiliar", "Elemento invisível para composição"),
    FOV("Perspectiva", "Transformação de campo de visão"),
    BOX3D("3DBOX", "Cubo com profundidade e rotação")
}

data class StudioElement(
    val key: String,
    val kind: NativeElementKind,
    val name: String = kind.displayName,
    val config: LayerConfig = LayerConfig(LayerId.PARTICLES),
    val content: String = "",
    val imageUri: String = ""
)

data class EffectLayer(
    val key: String,
    val kind: EffectKind,
    val name: String = kind.label,
    val config: LayerConfig = LayerConfig(LayerId.PARTICLES, audioRoute = AudioRoute.KICK),
    val tint: Float = 0f
)

/** Stable IDs for old projects; custom effect passes can be ordered between base and camera. */
data class CompositionProject(
    val layers: List<LayerConfig> = defaults(),
    val effects: List<EffectLayer> = emptyList(),
    val drawOrder: List<String> = listOf("SPECTRUM", "PARTICLES", "TITLE"),
    val elements: List<StudioElement> = emptyList()
) {
    fun layer(id: LayerId): LayerConfig = layers.firstOrNull { it.id == id }
        ?: defaults().first { it.id == id }

    fun withLayer(updated: LayerConfig): CompositionProject = copy(
        layers = LayerId.values().map { if (it == updated.id) updated.sanitized() else layer(it) }
    )

    fun withEffect(updated: EffectLayer) = copy(effects = effects.map { if (it.key == updated.key) updated.copy(config = updated.config.sanitized()) else it })

    fun withElement(updated: StudioElement): CompositionProject = copy(
        elements = elements.map {
            if (it.key == updated.key) updated.copy(config = updated.config.sanitized()) else it
        }
    )

    fun addElement(kind: NativeElementKind): CompositionProject {
        if (elements.size >= 32) return this
        var number = 1
        while (elements.any { it.key == "el$number" }) number++
        val key = "el$number"
        val config = LayerConfig(LayerId.PARTICLES,
            audioRoute = if (kind == NativeElementKind.AUDIOPROVIDER) AudioRoute.NONE else AudioRoute.BOTH,
            reactivity = .65f, opacity = .85f)
        return copy(elements = elements + StudioElement(key, kind, config = config),
            drawOrder = orderedVisualKeys() + key)
    }

    fun removeElement(key: String): CompositionProject = copy(
        elements = elements.filterNot { it.key == key },
        drawOrder = drawOrder.filterNot { it == key }
    )

    fun addEffect(kind: EffectKind): CompositionProject {
        if (effects.size >= 32) return this
        var number = 1
        while (effects.any { it.key == "fx$number" }) number++
        val key = "fx$number"
        val newEffect = EffectLayer(key, kind, "${kind.label} $number", LayerConfig(
            LayerId.PARTICLES, audioRoute = if (kind == EffectKind.HALO) AudioRoute.KICK else AudioRoute.BOTH,
            reactivity = .75f, opacity = .65f
        ))
        return copy(effects = effects + newEffect, drawOrder = orderedVisualKeys() + key)
    }

    fun removeEffect(key: String) = copy(effects = effects.filterNot { it.key == key },
        drawOrder = drawOrder.filterNot { it == key })

    fun orderedVisualKeys(): List<String> {
        val allowed = listOf("SPECTRUM", "PARTICLES", "TITLE") + effects.map { it.key } + elements.map { it.key }
        return drawOrder.filter { it in allowed }.distinct() + allowed.filterNot { it in drawOrder }
    }

    /** Order in bottom-to-top drawing. Only visual passes are movable. */
    fun shift(key: String, direction: Int): CompositionProject {
        val order = orderedVisualKeys().toMutableList()
        val from = order.indexOf(key)
        val to = from + direction
        if (from < 0 || to !in order.indices) return this
        val temp = order[from]; order[from] = order[to]; order[to] = temp
        return copy(drawOrder = order)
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

internal data class LayerAudio(val bass: Float, val kick: Float) {
    val total: Float get() = (bass * .45f + kick).coerceIn(0f, 2f)
}

internal object CompositionAudio {
    fun sample(layer: LayerConfig, bass: Float, kick: Float,
               snare: Float = 0f, hat: Float = 0f, drop: Float = 0f): LayerAudio {
        if (!layer.visible) return LayerAudio(0f, 0f)
        val gain = layer.reactivity.coerceIn(0f, 2f)
        val b = bass.coerceIn(0f, 1f) * gain
        val k = kick.coerceIn(0f, 1f) * gain
        return when (layer.audioRoute) {
            AudioRoute.NONE -> LayerAudio(0f, 0f)
            AudioRoute.BASS -> LayerAudio(b, 0f)
            AudioRoute.KICK -> LayerAudio(0f, k)
            AudioRoute.BOTH -> LayerAudio(b, k)
            AudioRoute.SNARE -> LayerAudio(0f, snare.coerceIn(0f,1f)*gain)
            AudioRoute.HI_HAT -> LayerAudio(0f, hat.coerceIn(0f,1f)*gain)
            AudioRoute.DROP -> LayerAudio(0f, drop.coerceIn(0f,1f)*gain)
        }
    }
}
