package com.eterno.visualizer

import androidx.compose.ui.graphics.Color

data class VisualizerSettings(
    val barCount: Int = 96,
    val sensitivity: Float = 1.10f,
    val palette: SpectrumPalette = SpectrumPalette.ETERNAL,
    // Custom art colors are separate from curated preset palettes.
    val colorMode: StudioColorMode = StudioColorMode.PRESET,
    val customColorTop: String = "#EBDBFF",
    val customColorMiddle: String = "#AB82FF",
    val customColorBottom: String = "#59D8FF",
    val style: SpectrumStyle = SpectrumStyle.CIRCULAR,
    val radius: Float = 0.44f,
    val thickness: Float = 0.65f,
    val bassStrength: Float = 0.60f,
    val glowStrength: Float = 0.52f,
    val attack: Float = 0.78f,
    val release: Float = 0.36f,
    val floorLevel: Float = 0.12f,
    val shakeStrength: Float = 0.12f,
    val shakeMode: ShakeMode = ShakeMode.CLASSIC,
    val scene: StudioScene = StudioScene.CLASSIC,
    val zoomStrength: Float = 0.30f,
    val chromaticStrength: Float = 0f,
    val trailStrength: Float = 0.22f,
    val flashStrength: Float = 0f,
    val vignetteStrength: Float = 0.34f,
    val particlesEnabled: Boolean = true,
    val particleCount: Int = 30,
    val quality: RenderQuality = RenderQuality.BALANCED,
    val gpuPreviewEnabled: Boolean = false,
    val showPerformanceHud: Boolean = true,
    val beatSyncEnabled: Boolean = true,
    val beatSyncSensitivity: Float = 1f,
    val beatSyncImpact: Float = 1f,
    val spectrumPunch: Float = .85f,
    val beatSyncOffsetMs: Int = 0,
    val sceneSpeed: Float = 1f,
    val fluidStrength: Float = .55f,
    val shakeFrequency: Float = 9f,
    val shakeDecayMs: Float = 140f,
    val shakeRotation: Float = .55f,
    val beatSyncStrictness: Float = .70f,
    val centerText: String = "ETERNO",
    val centerTextEnabled: Boolean = true,
    // Optional image stays as a persisted document URI: no hidden asset copies.
    val centerLogoUri: String = "",
    val profileNameImageUri: String = "",
    // Complete imported v10 scene, retained for future per-element rendering.
    // App-private path; never load from arbitrary external file paths.
    val referenceScenePath: String = "",
    val referenceSceneEditsPath: String = "",
    // Off by default while individual Avee effects are still being implemented.
    val nativeVizPreviewEnabled: Boolean = false,
    // Choose a composition to isolate. 0 is the final Avee canvas.
    val nativeVizPreviewComposition: Int = 0,
    // Temporary, reversible renderer-only diagnostic; original scene is untouched.
    val nativeVizDebugMode: Int = 0,
    val logoPeriodSeconds: Float = 6f,
    val showTimecode: Boolean = true,
    // Individual controls for the source-inspired scene, not hardcoded values.
    val crimson: CrimsonControls = CrimsonControls(),
    val composition: CompositionProject = CompositionProject(),
    val exportSize: ExportSize = ExportSize.PORTRAIT_1080,
    val exportFps: Int = 30,
    val templateId: String = "",
    val templateTransition: StudioTransitionKind = StudioTransitionKind.GLITCH,
    val templateTransitionDurationMs: Int = 850,
    val templateTransitionEasing: StudioTransitionEasing = StudioTransitionEasing.SMOOTH
)

enum class ShakeMode(val label: String, val subtitle: String) {
    CLASSIC("Clássico", "Treme somente o espectro"),
    IMPACT("Impacto", "Move a composição inteira"),
    CHAOS("Terremoto", "Movimento, rotação e zoom no kick")
}

enum class StudioScene {
    CLASSIC, CHROME_PULSE, FLAME_REACTOR, TIDAL_FLOW, AURORA_DREAM, PRISM_ORB, AURA, CRIMSON, REFERENCE
}

enum class SpectrumStyle(val label: String, val subtitle: String) {
    LINEAR("Barras", "Linha vertical"),
    MIRROR("Espelho", "Simetria esquerda e direita"),
    CIRCULAR("Radial", "Barras que saem do círculo"),
    RING("Anel", "Frequências dos dois lados"),
    WAVE("Onda", "Contorno fluido"),
    ORBIT("Órbita", "Pontos de energia")
}

enum class SpectrumPalette(
    val label: String,
    val top: Color,
    val middle: Color,
    val bottom: Color
) {
    ETERNAL("Eterno", Color(0xFFEBDBFF), Color(0xFFAB82FF), Color(0xFF59D8FF)),
    OCEAN("Oceano", Color(0xFFBDF7FF), Color(0xFF44C7F8), Color(0xFF466CFF)),
    SUNSET("Crepúsculo", Color(0xFFFFDEAE), Color(0xFFFF829D), Color(0xFFAB78FF)),
    EMERALD("Esmeralda", Color(0xFFD5FFEA), Color(0xFF48E2B4), Color(0xFF3DABA4)),
    EMBER("Brasa", Color(0xFFFFD9BF), Color(0xFFFF8175), Color(0xFFFF3B67)),
    MONO("Prata", Color(0xFFFFFFFF), Color(0xFFBEC8D9), Color(0xFF7789A3)),
    LIME("Volt", Color(0xFFE9FFAC), Color(0xFFB0FF69), Color(0xFF53CF9E)),
    FIRE("Chama", Color(0xFFFFE0A7), Color(0xFFFF8B48), Color(0xFFEC4AA8)),
    ABYSS("Mar profundo", Color(0xFFB1F7FF), Color(0xFF44BEEA), Color(0xFF3443AF)),
    COSMIC("Aurora", Color(0xFFC5FDF8), Color(0xFF81AAFF), Color(0xFFCD78EC)),
    PEARL("Prisma", Color(0xFFEBF8FF), Color(0xFF8ED9F9), Color(0xFFF0B7FF))
}

enum class RenderQuality(val label: String) {
    ECO("Econômico"), BALANCED("Equilibrado"), HIGH("Máximo")
}

enum class StudioPreset(val label: String, val subtitle: String) {
    NEBULA_PULSE("Nebula Pulse", "Poeira espacial, anéis múltiplos e kicks luminosos"),
    NEON_GRID("Neon Grid", "Grade em perspectiva, glitch e barras independentes"),
    LIQUID_AURA("Liquid Aura", "Movimento líquido, ondas e distorção orgânica"),
    KALEIDO_BLOOM("Kaleido Bloom", "Geometria caleidoscópica e reflexos prismáticos"),
    CINEMATIC_EQ("Cinematic EQ", "Tipografia elegante, luz suave e equalização cinematográfica"),
    NIGHTDRIVE("Nightdrive", "Neon limpo e espacial"),
    IMPACT("Impact", "Graves fortes e movimento"),
    SILK("Silk", "Ondas suaves e elegantes"),
    MINIMAL("Minimal", "Simples, preciso e discreto"),
    CHROME_PULSE("Chrome Pulse", "Metal líquido, partículas e kick cinematográfico"),
    FLAME_REACTOR("Flame Reactor", "Chamas fluidas e ondas de calor"),
    TIDAL_FLOW("Tidal Flow", "Água luminosa e ondas orgânicas"),
    AURORA_DREAM("Aurora Dream", "Faixas boreais, estrelas e movimento suave"),
    PRISM_ORB("Prism Orb", "Núcleo iridescente e reflexos cromáticos"),
    AURA("Aura · Signature", "Núcleo vivo, anel orgânico e ecos do kick"),
    CRIMSON("Crimson · Avee Flow", "Legado; projetos antigos permanecem acessíveis"),
    AVEE_REFERENCE("Avee · Reference", "Seis anéis, barras e curvas do arquivo .viz");

    /**
     * A template is a whole coherent composition, not a background swapped behind
     * the previous template's bars, title and custom effects. Saved projects are
     * untouched until the user explicitly applies a template.
     */
    fun curatedFor(current: VisualizerSettings): VisualizerSettings {
        val fresh = apply()
        val clean = CompositionProject()
        val premium = this in listOf(NEBULA_PULSE, NEON_GRID, LIQUID_AURA,
            KALEIDO_BLOOM, CINEMATIC_EQ)
        fun noTitle(project: CompositionProject) = project.withLayer(
            project.layer(LayerId.TITLE).copy(visible = false))
        fun subduedSpectrum(project: CompositionProject, opacity: Float) = project.withLayer(
            project.layer(LayerId.SPECTRUM).copy(opacity = opacity,
                audioRoute = AudioRoute.KICK, reactivity = .55f))
        val composition = when (this) {
            NEBULA_PULSE, NEON_GRID, LIQUID_AURA, KALEIDO_BLOOM, CINEMATIC_EQ ->
                premiumComposition(current)
            NIGHTDRIVE, IMPACT, SILK -> clean // preserve the familiar original looks
            MINIMAL -> noTitle(clean).withLayer(clean.layer(LayerId.PARTICLES).copy(visible = false))
            CHROME_PULSE -> noTitle(clean).withLayer(clean.layer(LayerId.PARTICLES).copy(opacity = .45f))
            FLAME_REACTOR -> noTitle(clean).withLayer(clean.layer(LayerId.SPECTRUM).copy(visible = false))
            TIDAL_FLOW -> subduedSpectrum(noTitle(clean), .28f)
            AURORA_DREAM -> subduedSpectrum(noTitle(clean), .22f)
                .withLayer(clean.layer(LayerId.PARTICLES).copy(opacity = .42f))
            PRISM_ORB -> subduedSpectrum(noTitle(clean), .18f)
            AURA -> noTitle(clean).withLayer(clean.layer(LayerId.PARTICLES).copy(visible = false))
            CRIMSON, AVEE_REFERENCE -> clean // Native shaders own their particles.
        }
        return fresh.copy(
            quality = current.quality,
            beatSyncEnabled = current.beatSyncEnabled,
            beatSyncSensitivity = current.beatSyncSensitivity,
            beatSyncStrictness = current.beatSyncStrictness,
            beatSyncOffsetMs = current.beatSyncOffsetMs,
            beatSyncImpact = current.beatSyncImpact,
            spectrumPunch = current.spectrumPunch,
            centerText = if (this == CRIMSON || this == AVEE_REFERENCE) fresh.centerText else current.centerText,
            centerLogoUri = if (premium) current.centerLogoUri else fresh.centerLogoUri,
            centerTextEnabled = premium || this == NIGHTDRIVE || this == IMPACT || this == SILK ||
                this == CRIMSON || this == AVEE_REFERENCE,
            templateTransition = when(this) {
                NEBULA_PULSE -> StudioTransitionKind.PARTICLE_REFORM
                NEON_GRID -> StudioTransitionKind.GLITCH
                LIQUID_AURA -> StudioTransitionKind.LIQUIFY
                KALEIDO_BLOOM -> StudioTransitionKind.TWIRL
                CINEMATIC_EQ -> StudioTransitionKind.MASK_WIPE
                else -> fresh.templateTransition
            },
            composition = composition,
            exportSize = current.exportSize,
            exportFps = current.exportFps
        )
    }

    /** A real ordered composition rather than five re-skinned central circles. */
    private fun premiumComposition(current: VisualizerSettings): CompositionProject {
        val theme = this
        val post = when(theme) {
            NEBULA_PULSE -> listOf(EffectKind.GODRAYSEFFECT,
                EffectKind.RGBSPLITEFFECT,EffectKind.ZOOMBLUREFFECT)
            NEON_GRID -> listOf(EffectKind.EDGEEFFECT,
                EffectKind.PIXELEFFECT,EffectKind.RGBSPLITEFFECT)
            LIQUID_AURA -> listOf(EffectKind.LIQUIFYEFFECT,
                EffectKind.BULGEPINCHEFFECT,EffectKind.MOTIONBLUREFFECT)
            KALEIDO_BLOOM -> listOf(EffectKind.KALEIDOSCOPE,
                EffectKind.TWIRLEFFECT,EffectKind.SPHERIFY)
            else -> listOf(EffectKind.COLORCORRECTION,
                EffectKind.GODRAYSEFFECT,EffectKind.BLUREFFECT)
        }
        var project = CompositionProject()
        val intro = listOf(
            LayerKeyframe(0L,LayerPose(scale=.83f,opacity=0f)),
            LayerKeyframe(850L,LayerPose(scale=1f,opacity=1f)))
        project = project.withLayer(project.layer(LayerId.TITLE).copy(visible=false))
        // Two native waveform shapes plus independent double bars and orbiting spheres.
        for(kind in listOf(NativeElementKind.IMAGE,NativeElementKind.BARS,
                NativeElementKind.PARTICLES,NativeElementKind.APPLOGO,
                NativeElementKind.TEXT,NativeElementKind.STATTEXT))
            project=project.addElement(kind)
        val image=project.elements.first { it.kind==NativeElementKind.IMAGE }
        project=project.withElement(image.copy(config=image.config.copy(opacity=.55f,
            audioRoute=AudioRoute.BOTH),imageUri=""))
        for(kind in listOf(NativeElementKind.BARS,NativeElementKind.PARTICLES,
                NativeElementKind.APPLOGO,NativeElementKind.TEXT,NativeElementKind.STATTEXT)) {
            val item=project.elements.first { it.kind==kind }
            val visible = kind != NativeElementKind.APPLOGO || current.centerLogoUri.isNotBlank()
            val opacity = if(kind == NativeElementKind.STATTEXT) .4f else .85f
            project=project.withElement(item.copy(
                config=item.config.copy(visible=visible,opacity=opacity,
                    keyframes=if(kind == NativeElementKind.BARS ||
                        kind == NativeElementKind.PARTICLES) intro else emptyList()),
                content=if(kind == NativeElementKind.TEXT) current.centerText else item.content))
        }
        project=project.addEffect(EffectKind.RANDOMDISPLACEMENT)
        for(effect in post)project=project.addEffect(effect)
        val elements=project.elements
        val background=elements.first { it.kind==NativeElementKind.IMAGE }.key
        val bars=elements.first { it.kind==NativeElementKind.BARS }.key
        val orbs=elements.first { it.kind==NativeElementKind.PARTICLES }.key
        val logo=elements.first { it.kind==NativeElementKind.APPLOGO }.key
        val text=elements.first { it.kind==NativeElementKind.TEXT }.key
        val stat=elements.first { it.kind==NativeElementKind.STATTEXT }.key
        return project.copy(drawOrder=listOf(background,"SPECTRUM",bars,orbs,
            "PARTICLES",logo,text,stat,"TITLE") + project.effects.map { it.key })
    }

    fun apply(): VisualizerSettings = when (this) {
        NEBULA_PULSE -> VisualizerSettings(
            templateId = "NEBULA_PULSE", scene = StudioScene.AURORA_DREAM,
            gpuPreviewEnabled = true, showPerformanceHud = false,
            palette = SpectrumPalette.COSMIC, style = SpectrumStyle.RING,
            barCount = 112, glowStrength = .76f, radius = .36f,
            particlesEnabled = true, particleCount = 64,
            beatSyncImpact = 1.25f, shakeStrength = .24f
        )
        NEON_GRID -> VisualizerSettings(
            templateId = "NEON_GRID", scene = StudioScene.AURORA_DREAM,
            gpuPreviewEnabled = true, showPerformanceHud = false,
            palette = SpectrumPalette.OCEAN, style = SpectrumStyle.MIRROR,
            barCount = 96, glowStrength = .52f, radius = .34f,
            particlesEnabled = true, particleCount = 45,
            beatSyncImpact = 1.16f, chromaticStrength = .08f
        )
        LIQUID_AURA -> VisualizerSettings(
            templateId = "LIQUID_AURA", scene = StudioScene.AURORA_DREAM,
            gpuPreviewEnabled = true, showPerformanceHud = false,
            palette = SpectrumPalette.PEARL, style = SpectrumStyle.WAVE,
            barCount = 128, glowStrength = .63f, radius = .40f,
            fluidStrength = .91f, sceneSpeed = .83f, particleCount = 50
        )
        KALEIDO_BLOOM -> VisualizerSettings(
            templateId = "KALEIDO_BLOOM", scene = StudioScene.AURORA_DREAM,
            gpuPreviewEnabled = true, showPerformanceHud = false,
            palette = SpectrumPalette.COSMIC, style = SpectrumStyle.CIRCULAR,
            barCount = 128, glowStrength = .71f, radius = .38f,
            chromaticStrength = .12f, particleCount = 70
        )
        CINEMATIC_EQ -> VisualizerSettings(
            templateId = "CINEMATIC_EQ", scene = StudioScene.AURORA_DREAM,
            gpuPreviewEnabled = true, showPerformanceHud = false,
            palette = SpectrumPalette.MONO, style = SpectrumStyle.LINEAR,
            barCount = 88, glowStrength = .25f, radius = .43f,
            chromaticStrength = .02f, particlesEnabled = true, particleCount = 25,
            vignetteStrength = .55f
        )
        NIGHTDRIVE -> VisualizerSettings()
        IMPACT -> VisualizerSettings(
            barCount = 128, style = SpectrumStyle.CIRCULAR,
            palette = SpectrumPalette.EMBER, sensitivity = 1.35f,
            bassStrength = 0.90f, shakeStrength = 0.36f,
            zoomStrength = 0.60f, glowStrength = 0.72f,
            chromaticStrength = 0.20f, trailStrength = 0.34f,
            flashStrength = 0.12f, particleCount = 46
        )
        SILK -> VisualizerSettings(
            barCount = 128, style = SpectrumStyle.WAVE,
            palette = SpectrumPalette.OCEAN, attack = 0.38f,
            release = 0.22f, glowStrength = 0.68f,
            bassStrength = 0.24f, shakeStrength = 0f,
            zoomStrength = 0.12f, particleCount = 22
        )
        CHROME_PULSE -> VisualizerSettings(
            scene = StudioScene.CHROME_PULSE,
            palette = SpectrumPalette.MONO,
            style = SpectrumStyle.RING,
            barCount = 96,
            gpuPreviewEnabled = true,
            showPerformanceHud = false,
            bassStrength = 0.82f,
            shakeStrength = 2.15f,
            shakeMode = ShakeMode.CHAOS,
            zoomStrength = 0.70f,
            glowStrength = 0.78f,
            chromaticStrength = 0.05f,
            vignetteStrength = 0.46f,
            flashStrength = 0.20f,
            particlesEnabled = true,
            particleCount = 48,
            beatSyncImpact = 1.35f
        )
        FLAME_REACTOR -> VisualizerSettings(
            scene = StudioScene.FLAME_REACTOR, gpuPreviewEnabled = true,
            palette = SpectrumPalette.FIRE, style = SpectrumStyle.WAVE, barCount = 80,
            shakeStrength = 1.55f, shakeMode = ShakeMode.IMPACT, beatSyncImpact = 1.2f,
            glowStrength = .76f, bassStrength = .72f, zoomStrength = .38f,
            particleCount = 38, flashStrength = .12f, fluidStrength = .82f,
            showPerformanceHud = false
        )
        TIDAL_FLOW -> VisualizerSettings(
            scene = StudioScene.TIDAL_FLOW, gpuPreviewEnabled = true,
            palette = SpectrumPalette.ABYSS, style = SpectrumStyle.WAVE,
            barCount = 72, thickness = .42f, glowStrength = .65f,
            fluidStrength = .85f, sceneSpeed = .72f, bassStrength = .58f,
            shakeStrength = .7f, shakeMode = ShakeMode.IMPACT,
            zoomStrength = .22f, particleCount = 34, showPerformanceHud = false
        )
        AURORA_DREAM -> VisualizerSettings(
            scene = StudioScene.AURORA_DREAM, gpuPreviewEnabled = true,
            palette = SpectrumPalette.COSMIC, style = SpectrumStyle.ORBIT,
            barCount = 64, thickness = .28f, fluidStrength = .63f,
            sceneSpeed = .65f, glowStrength = .66f, bassStrength = .48f,
            shakeStrength = .42f, shakeMode = ShakeMode.IMPACT,
            particlesEnabled = true, particleCount = 55, showPerformanceHud = false
        )
        PRISM_ORB -> VisualizerSettings(
            scene = StudioScene.PRISM_ORB, gpuPreviewEnabled = true,
            palette = SpectrumPalette.PEARL, style = SpectrumStyle.RING,
            barCount = 88, radius = .39f, thickness = .30f,
            fluidStrength = .74f, sceneSpeed = .8f,
            glowStrength = .8f, bassStrength = .62f,
            chromaticStrength = .12f, shakeStrength = 1.0f,
            shakeMode = ShakeMode.IMPACT, zoomStrength = .48f,
            showPerformanceHud = false
        )
        AURA -> VisualizerSettings(
            scene = StudioScene.AURA, gpuPreviewEnabled = true,
            palette = SpectrumPalette.ETERNAL, style = SpectrumStyle.RING,
            barCount = 96, radius = .39f, thickness = .34f,
            fluidStrength = .78f, sceneSpeed = .82f,
            glowStrength = .72f, bassStrength = .68f,
            beatSyncImpact = 1.15f, spectrumPunch = 1.0f,
            shakeStrength = .24f, shakeMode = ShakeMode.IMPACT,
            zoomStrength = .23f, flashStrength = 0f,
            particlesEnabled = false, showPerformanceHud = false,
            centerTextEnabled = false
        )
        CRIMSON -> VisualizerSettings(
            scene = StudioScene.CRIMSON, gpuPreviewEnabled = true,
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#FFE6E6", customColorMiddle = "#FF384B",
            customColorBottom = "#680C19",
            style = SpectrumStyle.WAVE, radius = .39f, thickness = .38f,
            barCount = 64, fluidStrength = .74f, sceneSpeed = .95f,
            glowStrength = .73f, bassStrength = .72f,
            beatSyncImpact = 1.15f, spectrumPunch = 1.0f,
            shakeStrength = .15f, shakeMode = ShakeMode.IMPACT,
            particlesEnabled = true, particleCount = 60, showPerformanceHud = false,
            centerText = "SAULO SONGS", centerTextEnabled = true,
            logoPeriodSeconds = 6f, showTimecode = true
        )
        AVEE_REFERENCE -> VisualizerSettings(
            scene = StudioScene.REFERENCE, gpuPreviewEnabled = true,
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#FFE0E1", customColorMiddle = "#FF454E",
            customColorBottom = "#52060B",
            style = SpectrumStyle.WAVE, radius = .39f, thickness = .41f,
            barCount = 96, fluidStrength = .80f, sceneSpeed = .92f,
            glowStrength = .64f, bassStrength = .77f,
            beatSyncImpact = 1.17f, spectrumPunch = 1.06f,
            shakeStrength = .09f, shakeMode = ShakeMode.IMPACT,
            zoomStrength = .08f, chromaticStrength = 0f,
            particlesEnabled = true, particleCount = 72,
            showPerformanceHud = false, centerText = "SAULO SONGS",
            centerTextEnabled = true, logoPeriodSeconds = 6f, showTimecode = true
        )
        MINIMAL -> VisualizerSettings(
            barCount = 64, style = SpectrumStyle.RING,
            palette = SpectrumPalette.MONO, glowStrength = 0.12f,
            bassStrength = 0.18f, shakeStrength = 0f,
            zoomStrength = 0f, particlesEnabled = false,
            vignetteStrength = 0.12f, trailStrength = 0f
        )
    }
}
