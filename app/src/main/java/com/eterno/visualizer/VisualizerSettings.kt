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
    val cameraPreset: CameraShakePreset = CameraShakePreset.PHONK,
    // Item 526: flash on strong kicks; 0 = off (default). Photosensitivity warning on enable.
    val beatFlash: Float = 0f,
    // Item 528: inverted high-contrast frame on the hardest kicks (off by default).
    val impactFrames: Boolean = false,
    // Item 534: GPU spark bursts on kicks (off by default).
    val sparkEmitter: SparkEmitter = SparkEmitter.OFF,
    val sparkDensity: Float = 1f,
    // Item 540: per-effect on/off, solo and amount.
    val effectStack: EffectStack = EffectStack(),
    // Etapa 1: keyframes of global parameters, keyed by AnimatableParam.id.
    val automation: Map<String, List<ParamKey>> = emptyMap(),
    /** B2.1: hand edits over the detected kicks ([KickEdits.encode]). */
    val kickEdits: String = "",
    /** B2.2: spectrum particle effect (pixelfx). */
    // Lyrics Studio etapa 1.
    val lyrics: LyricsTrack = LyricsTrack(),
    val scene: StudioScene = StudioScene.CLASSIC,
    val zoomStrength: Float = 0.30f,
    val chromaticStrength: Float = 0f,
    val trailStrength: Float = 0.22f,
    val flashStrength: Float = 0f,
    val vignetteStrength: Float = 0.34f,
    val lensBarrel: Float = 0f,
    val filmGrain: Float = 0f,
    val posterize: Float = 0f,
    /** 1.69.0: optical refraction shockwave ring on kicks in the shared composite pass (0 = off). */
    val postShockwave: Float = 0f,
    /** 1.69.0: refractive raindrops on the camera lens in the shared composite pass (0 = off). */
    val postLensRain: Float = 0f,
    val particlesEnabled: Boolean = true,
    val particleCount: Int = 30,
    val quality: RenderQuality = RenderQuality.BALANCED,
    val gpuPreviewEnabled: Boolean = false,
    val showPerformanceHud: Boolean = true,
    /**
     * Obsolete since 1.16.0: the analysis is always used when ready, in preview and MP4.
     * Kept (always true) only so old project files still parse; nothing reads it to decide.
     */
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
    /** 1.46.0: kicks a hair off the beat grid snap onto it (preview and export). */
    val beatGridLock: Boolean = false,
    val centerText: String = "ETERNO",
    val centerTextEnabled: Boolean = true,
    // Identity is split: the logo image and the name/text can be turned off
    // separately. With both on they alternate in the same slot.
    val centerLogoEnabled: Boolean = true,
    val centerNameTextEnabled: Boolean = true,
    // Optional image stays as a persisted document URI: no hidden asset copies.
    val centerLogoUri: String = "",
    val profileNameImageUri: String = "",
    // Full-screen photo behind the Feline scene (persisted document URI).
    val backgroundImageUri: String = "",
    // Background photo: false = whole image, unchanged (default); true = mirrored halves.
    val backgroundMirrored: Boolean = false,
    // P0 (0.9.9.1): Feline ears motion. Classic stays the default until approved on the Redmi.
    val felineEarStyle: FelineEarStyle = FelineEarStyle.CLASSIC,
    // Feline Reborn · Rodada A: same 64 bands, three readings of them.
    val rebornShape: RebornShape = RebornShape.BARS,
    // Held peak line above the bars (uses the 131 ms history row).
    val rebornPeakHold: Boolean = true,
    // Spectrum collapses into the disc on an analyzed drop (MusicEventBus).
    val rebornDropCollapse: Boolean = true,
    // Feline Reborn · Rodada B: background, floor reflection and slow dolly.
    val rebornBackground: RebornBackground = RebornBackground.ATMOS,
    val rebornFloorReflection: Boolean = false,
    /** 0 = still camera, 1 = widest dolly. */
    val rebornDolly: Float = 0f,
    // Feline Reborn · Rodada D: effects over the composed frame (0 = off).
    val rebornDistortion: Float = 0f,
    val rebornGlitch: Float = 0f,
    val rebornEmbers: Float = 0f,
    // Nova-style layer (same FX pass): six-fold mirror, light sweep and tape lines.
    val rebornMirror: Float = 0f,
    val rebornSweep: Float = 0f,
    val rebornScan: Float = 0f,
    // Feline Reborn · Rodada C: living palette — a fourth stop on the peaks and
    // a slow hue drift. Both at zero leave the approved palette untouched.
    val rebornAccent: RebornAccent = RebornAccent.MAGENTA,
    val rebornAccentMix: Float = 0f,
    val rebornHueDrift: Float = 0f,
    // Rodada C: automatic shot list for long takes (cuts in media time).
    val rebornSequence: Boolean = false,
    val rebornSequenceSeconds: Float = 8f,
    // Cinema Engine (0.9.30.0): filmic ACES roll-off, anamorphic flare, sub-bass shake & cinemascope bars.
    val cinemaMode: CinemaMode = CinemaMode.OFF,
    val cinemaFlare: Float = 0f,
    val cinemaBars: Boolean = false,
    // Eterno Studio 1.0 Revolution: SDF & domain-warped generative worlds + XY Energy/Chaos macros.
    val generativeWorld: GenerativeWorld = GenerativeWorld.VOID_SINGULARITY,
    val worldEnergy: Float = 1f,
    val worldChaos: Float = 0.65f,
    /** Cover Stage (1.1.0): the YouTube cover templates. */
    val cover: CoverStageControls = CoverStageControls(),
    // Rodada C: when a track is imported into a project, its analysis chooses
    // the template. Off by default: nothing changes until the creator asks.
    val autoPresetOnImport: Boolean = false,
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
    // .viz "Alpha" blend: write coverage (not coverage²) to the alpha channel, so
    // nested compositions do not darken at every level. Off = previous behaviour.
    val vizAlphaFix: Boolean = true,
    // Skip TrackPosition-animated full-screen black intro curtains in imported .viz scenes.
    val vizSkipIntroCurtain: Boolean = true,
    val logoPeriodSeconds: Float = 6f,
    val showTimecode: Boolean = true,
    val timerStyle: TimerStyle = TimerStyle.ELAPSED,
    /** 0.9.22.0: effect on the timer under the spectrum (CLASSIC = approved look). */
    val timerFx: TimerFx = TimerFx.CLASSIC,
    /** 0.9.22.0: thin song-progress bar under the timer. */
    val timerProgress: Boolean = false,
    /** Song title card (name + artist) with an animated entrance. */
    val songCardEnabled: Boolean = false,
    val songTitle: String = "",
    val songArtist: String = "",
    val songCardMode: SongCardMode = SongCardMode.INTRO,
    // Individual controls for the source-inspired scene, not hardcoded values.
    val crimson: CrimsonControls = CrimsonControls(),
    /** Paredão de Som (1.65.0): grouped controls, outside CoverStageControls. */
    val paredao: ParedaoControls = ParedaoControls(),
    /** 1.69.0: grouped controls for Turbo Dash & Laser Cage stages. */
    val signatureStage: SignatureStageControls = SignatureStageControls(),
    /** Spectrum Circular (1.70.0): grouped controls for the clean radial bars. */
    val spectrumRing: SpectrumRingControls = SpectrumRingControls(),
    /** Player Caleidoscópio (1.74.0): grouped controls for the glass card. */
    val kaleidoPlayer: KaleidoPlayerControls = KaleidoPlayerControls(),
    /** 1.75.0: whole-template size/position, applied in the composite. */
    val templateFrame: TemplateFrameCustom = TemplateFrameCustom(),
    /** 1.76.0: colour grade/background/particles/pulse for every template. */
    val templateFx: TemplateFxCustom = TemplateFxCustom(),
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

/** Item 529: camera presets for the GPU templates (Feline, Phonk Pulse). */
enum class CameraShakePreset(val label: String, val subtitle: String,
                             val amp: Float, val rotation: Float, val smooth: Float, val zoom: Float) {
    PHONK("Phonk", "Golpes fortes, giro e zoom no kick", 1.0f, .6f, 0f, 1.0f),
    CINEMATIC("Cinemático", "Balanço suave e lento, sem trancos", .75f, .45f, 1f, .65f),
    SUBTLE("Sutil", "Movimento leve, para músicas calmas", .40f, .15f, .6f, .45f),
    OFF("Desligado", "Câmera parada; só os bars reagem", 0f, 0f, 0f, 0f)
}

/** Feline Reborn · Rodada A: how the 64 mirrored bands are drawn. */
enum class RebornShape(val label: String, val subtitle: String) {
    BARS("Barras", "As 64 bandas espelhadas do Reborn"),
    WAVE("Onda", "Contorno contínuo, sem degraus entre bandas"),
    DOTS("Pontos", "Nós de energia no topo de cada banda")
}

/** Feline Reborn · Rodada C: the extra color stop mixed over the palette. */
enum class RebornAccent(val label: String, val subtitle: String, val color: Color) {
    MAGENTA("Magenta", "Rosa quente nos picos", Color(0xFFFF3FA4)),
    GOLD("Ouro", "Âmbar nos picos", Color(0xFFFFC24B)),
    CYAN("Ciano", "Azul-gelo nos picos", Color(0xFF4BE8FF)),
    BLOOD("Sangue", "Vermelho profundo no grave", Color(0xFFFF3344)),
    SILVER("Prata", "Branco frio, quase neutro", Color(0xFFE8F1FF))
}

/** Feline Reborn · Rodada B: what lives behind the spectrum. */
enum class RebornBackground(val label: String, val subtitle: String) {
    ATMOS("Atmosfera", "Fumaça e feixes do Feline"),
    GRID("Grade", "Piso em perspectiva e túnel de anéis"),
    STARS("Estrelas", "Campo de estrelas em paralaxe")
}

enum class StudioScene {
    CLASSIC, CHROME_PULSE, FLAME_REACTOR, TIDAL_FLOW, AURORA_DREAM, PRISM_ORB, AURA, CRIMSON, REFERENCE,
    FELINE, PHONK_PULSE,
    /** Feline Reborn (item 636): the Feline pipeline with a dense radial spectrum. */
    FELINE_REBORN,
    /** Eterno Cyber Reactor: dual counter-rotating rings, 3D core, and volumetric kick rays. */
    CYBER_REACTOR,
    /** Eterno Studio 1.0: SDF raymarched & domain-warped generative worlds (4-band audio reactive). */
    GENERATIVE_WORLD,
    /** Cover Stage (1.1.0): the song cover, sharp in the centre over itself enlarged and blurred. */
    COVER_STAGE,
    /** Paredão de Som (1.65.0): procedural speaker wall, crowned SS centre. */
    PAREDAO,
    /** 1.69.0: automotive night-run tachometer cluster, redline rev-limiter & OLED centre. */
    TURBO_DASH,
    /** 1.69.0: dark baile arena truss, P3 LED matrix jumbotron, moving-head lasers & cold sparks. */
    LASER_CAGE,
    /** Spectrum Circular (1.70.0): one clean mirrored bar ring around a disc. */
    SPECTRUM_RING,
    /** Player Caleidoscópio (1.74.0): glass player card over a cover kaleidoscope. */
    KALEIDO_PLAYER,
    /** Lyrics Studio project: background + animated text only (no spectrum). */
    LYRICS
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
    ECO("Econômico"), BALANCED("Equilibrado"), HIGH("Máximo");

    /**
     * The Reborn effects layer runs full-res; in ECO it renders at 1/this size and the
     * post pass upscales it. Four times fewer pixels on the heaviest optional pass.
     */
    val fxDivisor: Int get() = if (this == ECO) 2 else 1
}

enum class StudioPreset(val label: String, val subtitle: String) {
    PHONK_PULSE("Phonk Pulse", "Espectro líquido, halo de luz e impacto de edit no beat"),
    FELINE("Feline · Avee Style", "Orelhas reativas, chuva, fumaça e dois logos alternando"),
    FELINE_REBORN("Feline Reborn", "Espectro radial espelhado, orelhas, raios, ondas de choque e granulado"),
    COVER_SPOTLIGHT("Capa em Destaque · YouTube", "A capa nítida no centro sobre ela mesma, ampliada e desfocada"),
    COVER_VITRINE("Vitrine Eterna · YouTube", "Capa em 3D sobre piso de vidro, reflexo, ecos no kick e espectro na cor da capa"),
    COVER_NEON_SIDE("Neon Lateral · YouTube", "Capa à esquerda, nome grande ao lado, linha de onda e piso neon na cor da capa"),
    COVER_HORIZON("Horizonte · YouTube", "Sem capa: nome grande sobre o horizonte, aurora, grade e a linha de onda"),
    COVER_LIQUID("Contorno Líquido · YouTube", "Capa sobre ela mesma desfocada, contorno líquido, raios de luz e bokeh"),
    SHORT_PREVIEW("Shorts · Prévia 30s", "Fundo preto, capa pequena e a forma de onda da música correndo"),
    SHORT_GLASS("Shorts · Player de vidro", "Cartão de vidro sobre o fundo girando, glitch e RGB no golpe"),
    SHORT_CAPSULE("Shorts · Cápsula de ondas", "Pílula neon com fita de linhas ondulando e botões de player"),
    SHORT_POSTER("Shorts · Pôster neon", "Capa no alto, nome embaixo, linha de onda e piso neon na cor da capa"),
    SHORT_AURORA("Shorts · Aurora de vidro", "Player de vidro sobre uma aurora, contorno líquido e bokeh"),
    SHORT_HORIZON("Shorts · Horizonte", "Sem capa: nome grande no meio, linha de onda, aurora e grade"),
    // Templates 3.0 (1.53.0).
    COVER_MIX("Mix ao vivo · YouTube", "Lasers, lista de faixas, aviso Agora tocando e botão Inscreva-se"),
    COVER_HYPER("Hiperespaço · YouTube", "Capa voando entre estrelas que aceleram no kick e saltam no drop"),
    SHORT_LASERS("Shorts · Festa de lasers", "Cápsula neon sobre lasers, anel em volta, soco do escuro e Ative o som"),
    SHORT_TUNNEL("Shorts · Túnel neon", "Player de vidro num túnel neon, linhas de fita, batida e pergunta"),
    // Player Preto (1.61.0): the founder's black-and-red reference, Shorts and long.
    SHORT_BLACK_PLAYER("Shorts · Player Preto", "Preto e vermelho: capa pequena, onda correndo e pulso no grave"),
    COVER_BLACK_PLAYER("Player Preto · YouTube", "Preto e vermelho: capa pequena, onda correndo e pulso no grave"),
    // Paredão de Som (1.65.0, etapa 1/MVP): assinatura do canal, YouTube e Shorts.
    PAREDAO("Paredão de Som · YouTube", "Parede de caixas de baile, SS coroado no centro e o grave empurrando"),
    SHORT_PAREDAO("Shorts · Paredão de Som", "O paredão em 9:16: SS coroado, LEDs no hat e abertura no drop"),
    // 1.69.0 — Evolução: novos templates de assinatura (YouTube, Shorts e Spectrum).
    TURBO_REDLINE("Painel Turbo · YouTube", "Cluster esportivo noturno, corte de giro RPM no grave e display OLED"),
    SHORT_TURBO_REDLINE("Shorts · Painel Turbo", "Conta-giros em 9:16, shift-light no kick e túnel acelerando no drop"),
    LASER_CAGE("Gaiola de Lasers · YouTube", "Palco de baile com telão LED P3, moving heads e faíscas frias no kick"),
    SHORT_LASER_CAGE("Shorts · Gaiola de Lasers", "Palco 9:16 com telão LED P3, leques de laser no hat e cold sparks"),
    COVER_BRUTAL_OLED("Player Brutalista · YouTube", "Fundo OLED puro, estética hardware em âmbar, osciloscópio e BPM/tom"),
    SHORT_BRUTAL_OLED("Shorts · Player Brutalista", "Player OLED minimalista 9:16 em âmbar técnico, gancho e loop perfeito"),
    // Shorts neon (1.71.0): originals grown from the black player, channel identity.
    SHORT_COROA_NEON("Shorts · Coroa Neon", "Moldura neon rosa e roxo pulsando no grave em volta da capa"),
    SHORT_CAPA_ORBITA("Shorts · Capa em Órbita", "Capa grande com espectro circular discreto girando no grave"),
    SHORT_BARRAS_BAILE("Shorts · Barras do Baile", "Barras neon nas bordas dançando com o grave da música"),
    SAULO_SONGS("Saulo Songs · Spectrum", "Anel sólido branco com ponta vermelha e duas logos no disco escuro"),
    SPECTRUM_RING("Spectrum Circular · YouTube", "Anel sólido espelhado com duas logos no centro, estilo AveePlayer"),
    SHORT_SPECTRUM_RING("Shorts · Spectrum Circular", "Anel sólido em 9:16, duas logos no centro e tremida no grave"),
    // Player Caleidoscópio (1.74.0): glass card over the cover kaleidoscope.
    KALEIDO_PLAYER("Player Caleidoscópio · YouTube", "Cartão de vidro sobre a capa espelhada, NOW PLAYING e onda viva"),
    SHORT_KALEIDO_PLAYER("Shorts · Player Caleidoscópio", "Cartão de vidro em 9:16 sobre o caleidoscópio da capa"),
    CYBER_REACTOR("Cyber Reactor", "Anel duplo em contra-rotação, núcleo 3D e raios volumétricos"),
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
    /** Shorts player templates (1.13.0): Cover Stage with a player card, plus signature stages. */
    val isShort: Boolean get() = this == SHORT_PREVIEW || this == SHORT_GLASS || this == SHORT_CAPSULE ||
        this == SHORT_POSTER || this == SHORT_AURORA || this == SHORT_HORIZON ||
        this == SHORT_LASERS || this == SHORT_TUNNEL || this == SHORT_BLACK_PLAYER ||
        this == SHORT_PAREDAO || this == SHORT_TURBO_REDLINE || this == SHORT_LASER_CAGE ||
        this == SHORT_BRUTAL_OLED || this == SHORT_COROA_NEON ||
        this == SHORT_CAPA_ORBITA || this == SHORT_BARRAS_BAILE ||
        this == SHORT_KALEIDO_PLAYER
    /** Long YouTube templates built on the Cover Stage or signature stages (16:9). */
    val isCoverLong: Boolean get() = this == COVER_SPOTLIGHT || this == COVER_VITRINE ||
        this == COVER_NEON_SIDE || this == COVER_HORIZON || this == COVER_LIQUID ||
        this == COVER_MIX || this == COVER_HYPER || this == COVER_BLACK_PLAYER ||
        this == PAREDAO || this == TURBO_REDLINE || this == LASER_CAGE ||
        this == COVER_BRUTAL_OLED || this == KALEIDO_PLAYER

    fun curatedFor(current: VisualizerSettings): VisualizerSettings {
        val fresh = apply()
        val clean = CompositionProject()
        val keepsIdentity = this == FELINE || this == PHONK_PULSE || this == FELINE_REBORN ||
            this == CYBER_REACTOR || this == SAULO_SONGS || this == SPECTRUM_RING ||
            this == SHORT_SPECTRUM_RING || isCoverLong || isShort ||
            this == PAREDAO || this == SHORT_PAREDAO
        fun noTitle(project: CompositionProject) = project.withLayer(
            project.layer(LayerId.TITLE).copy(visible = false))
        fun subduedSpectrum(project: CompositionProject, opacity: Float) = project.withLayer(
            project.layer(LayerId.SPECTRUM).copy(opacity = opacity,
                audioRoute = AudioRoute.KICK, reactivity = .55f))
        val composition = when (this) {
            FELINE, PHONK_PULSE, FELINE_REBORN, CYBER_REACTOR, SAULO_SONGS,
            PAREDAO, SHORT_PAREDAO, TURBO_REDLINE, SHORT_TURBO_REDLINE,
            LASER_CAGE, SHORT_LASER_CAGE, SPECTRUM_RING, SHORT_SPECTRUM_RING,
            KALEIDO_PLAYER, SHORT_KALEIDO_PLAYER -> clean // The shaders own spectrum, rain, fog and identity.
            COVER_SPOTLIGHT, COVER_VITRINE, COVER_NEON_SIDE, COVER_HORIZON, COVER_LIQUID,
            SHORT_PREVIEW, SHORT_GLASS, SHORT_CAPSULE, SHORT_POSTER, SHORT_AURORA, SHORT_HORIZON,
            COVER_MIX, COVER_HYPER, SHORT_LASERS, SHORT_TUNNEL,
            SHORT_BLACK_PLAYER, COVER_BLACK_PLAYER, COVER_BRUTAL_OLED, SHORT_BRUTAL_OLED,
            SHORT_COROA_NEON, SHORT_CAPA_ORBITA, SHORT_BARRAS_BAILE ->
                clean // The cover (or its player) is the whole picture; no bars, no title.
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
        val keepsSong = this == PAREDAO || this == SHORT_PAREDAO ||
            this == TURBO_REDLINE || this == SHORT_TURBO_REDLINE ||
            this == LASER_CAGE || this == SHORT_LASER_CAGE ||
            this == SAULO_SONGS || this == SPECTRUM_RING || this == SHORT_SPECTRUM_RING ||
            this == KALEIDO_PLAYER || this == SHORT_KALEIDO_PLAYER
        val sameSignatureFormat = (this == TURBO_REDLINE || this == SHORT_TURBO_REDLINE) && current.isTurboDash ||
            (this == LASER_CAGE || this == SHORT_LASER_CAGE) && current.isLaserCage
        val fixedFormat = this == PAREDAO || this == SHORT_PAREDAO ||
            this == TURBO_REDLINE || this == SHORT_TURBO_REDLINE ||
            this == LASER_CAGE || this == SHORT_LASER_CAGE ||
            this == SPECTRUM_RING || this == SHORT_SPECTRUM_RING ||
            this == KALEIDO_PLAYER || this == SHORT_KALEIDO_PLAYER
        // Switching between the ring templates (Saulo Songs included) keeps
        // every manual Spectrum adjustment; only the framing changes.
        val sameRingFormat = (this == SPECTRUM_RING || this == SHORT_SPECTRUM_RING ||
            this == SAULO_SONGS) && current.isSpectrumRing
        // Switching between the kaleidoscope formats keeps every manual
        // card/wave/button adjustment; only the framing changes.
        val sameKaleidoFormat = (this == KALEIDO_PLAYER ||
            this == SHORT_KALEIDO_PLAYER) && current.isKaleidoPlayer
        // 1.75.0: switching format inside the same family keeps the
        // creator's whole-template size/position; a new template starts
        // from its own framing (Barras do Baile starts smaller, with
        // safe margins; everything else starts at 100% centred).
        val sameFrameFamily = sameRingFormat || sameKaleidoFormat ||
            sameSignatureFormat ||
            ((this == PAREDAO || this == SHORT_PAREDAO) && current.isParedao)
        return fresh.copy(
            quality = current.quality,
            beatSyncEnabled = current.beatSyncEnabled,
            beatSyncSensitivity = current.beatSyncSensitivity,
            beatSyncStrictness = current.beatSyncStrictness,
            beatGridLock = current.beatGridLock,
            beatSyncOffsetMs = current.beatSyncOffsetMs,
            beatSyncImpact = current.beatSyncImpact,
            spectrumPunch = current.spectrumPunch,
            centerText = if (this == CRIMSON || this == AVEE_REFERENCE) fresh.centerText else current.centerText,
            // The creator's logos and background follow them into Feline.
            centerLogoUri = if (keepsIdentity) current.centerLogoUri else fresh.centerLogoUri,
            profileNameImageUri = if (keepsIdentity) current.profileNameImageUri else fresh.profileNameImageUri,
            // A Feline background photo is not a song cover: cover templates keep only
            // an image already picked in a cover template.
            backgroundImageUri = if (keepsIdentity && (!fresh.isCoverStage || current.isCoverStage))
                current.backgroundImageUri else fresh.backgroundImageUri,
            backgroundMirrored = if (keepsIdentity) current.backgroundMirrored else fresh.backgroundMirrored,
            centerTextEnabled = (keepsIdentity && !fresh.isCoverStage) || this == NIGHTDRIVE || this == IMPACT || this == SILK ||
                this == CRIMSON || this == AVEE_REFERENCE,
            templateTransition = fresh.templateTransition,
            // Signature stages print the song name under the stage: keep what the creator already typed.
            songTitle = if (keepsSong) current.songTitle else fresh.songTitle,
            songArtist = if (keepsSong) current.songArtist else fresh.songArtist,
            // Switching between formats keeps the creator's controls; only the framing changes.
            paredao = if ((this == PAREDAO || this == SHORT_PAREDAO) &&
                current.isParedao) current.paredao else fresh.paredao,
            signatureStage = if (sameSignatureFormat) current.signatureStage else fresh.signatureStage,
            spectrumRing = if (sameRingFormat) current.spectrumRing else fresh.spectrumRing,
            kaleidoPlayer = if (sameKaleidoFormat) current.kaleidoPlayer
                else fresh.kaleidoPlayer,
            templateFrame = if (sameFrameFamily) current.templateFrame
                else fresh.templateFrame,
            // 1.76.0: same-family format switch keeps the shared
            // grade/particles/pulse the creator dialled in.
            templateFx = if (sameFrameFamily) current.templateFx
                else fresh.templateFx,
            composition = composition,
            exportSize = if (fixedFormat) fresh.exportSize else current.exportSize,
            exportFps = current.exportFps,
            // The auto-preset switch and the Reborn sequence belong to the
            // creator, not to the template: applying a template keeps them.
            autoPresetOnImport = current.autoPresetOnImport,
            rebornSequence = current.rebornSequence,
            rebornSequenceSeconds = current.rebornSequenceSeconds
        )
    }

    /**
     * A fresh template starts with the professional border finish
     * (block 76: SUAVE edge + blurred margin, no hard cut when the
     * whole template shrinks). A saved project never passes through
     * here, so it opens with the finish it was saved with — projects
     * from before 1.76 keep the old hard edge until the creator
     * picks "Suave" in Tamanho e posição.
     */
    fun apply(): VisualizerSettings = applyBase().let {
        it.copy(templateFrame = it.templateFrame.withNewTemplateFinish())
    }

    private fun applyBase(): VisualizerSettings = when (this) {
        PHONK_PULSE -> FELINE.apply().copy(scene = StudioScene.PHONK_PULSE,
            centerText = "ETERNO", logoPeriodSeconds = 4f)
        FELINE -> VisualizerSettings(
            scene = StudioScene.FELINE, gpuPreviewEnabled = true,
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#FFE6E6", customColorMiddle = "#FF384B",
            customColorBottom = "#680C19",
            radius = .39f, glowStrength = .55f, bassStrength = .80f,
            beatSyncImpact = 1.30f, spectrumPunch = 1.0f,
            // Phonk edit: the shader punches on each kick; the camera adds weight.
            shakeStrength = .45f, shakeMode = ShakeMode.IMPACT,
            zoomStrength = .10f, chromaticStrength = .05f,
            vignetteStrength = .20f, particlesEnabled = true,
            showPerformanceHud = false, centerText = "SAULO SONGS",
            centerTextEnabled = true, logoPeriodSeconds = 4f, showTimecode = true
        )
        FELINE_REBORN -> FELINE.apply().copy(
            scene = StudioScene.FELINE_REBORN,
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#DFF6FF", customColorMiddle = "#8B7BFF",
            customColorBottom = "#2A0B3D",
            radius = .38f, glowStrength = .70f, bassStrength = .84f,
            thickness = .52f, barCount = 96,
            beatSyncImpact = 1.45f, spectrumPunch = 1.10f,
            shakeStrength = .55f, shakeMode = ShakeMode.IMPACT,
            cameraPreset = CameraShakePreset.PHONK,
            zoomStrength = .16f, chromaticStrength = .10f, trailStrength = .28f,
            vignetteStrength = .30f, particlesEnabled = true, particleCount = 46,
            felineEarStyle = FelineEarStyle.CLASSIC,
            showPerformanceHud = false, centerText = "SAULO SONGS",
            centerTextEnabled = true, logoPeriodSeconds = 4f, showTimecode = true
        )
        // 1.70.0: Saulo Songs redesigned on the clean Spectrum Circular scene
        // (it was Feline Reborn with bars + echo + ears stacked). Same identity:
        // white bars, red tips, black disc, name/logo inside.
        SAULO_SONGS -> spectrumRingBase(SpectrumRingControls.sauloSongs(),
            ExportSize.PORTRAIT_1080)
        SPECTRUM_RING -> spectrumRingBase(SpectrumRingControls.circular(),
            ExportSize.LANDSCAPE_1080)
        SHORT_SPECTRUM_RING -> spectrumRingBase(SpectrumRingControls.circular(),
            ExportSize.PORTRAIT_1080)
        KALEIDO_PLAYER -> kaleidoPlayerBase(ExportSize.LANDSCAPE_1080)
        SHORT_KALEIDO_PLAYER -> kaleidoPlayerBase(ExportSize.PORTRAIT_1080)
        COVER_SPOTLIGHT -> coverStageBase(CoverStageControls.spotlight())
        COVER_VITRINE -> coverStageBase(CoverStageControls.vitrine())
        SHORT_PREVIEW -> coverStageBase(CoverStageControls.shortPreview())
        SHORT_GLASS -> coverStageBase(CoverStageControls.shortGlass())
        SHORT_CAPSULE -> coverStageBase(CoverStageControls.shortCapsule())
        COVER_NEON_SIDE -> coverStageBase(CoverStageControls.neonSide())
        COVER_HORIZON -> coverStageBase(CoverStageControls.horizon())
        COVER_LIQUID -> coverStageBase(CoverStageControls.liquidOutline())
        SHORT_POSTER -> coverStageBase(CoverStageControls.shortPoster())
        SHORT_AURORA -> coverStageBase(CoverStageControls.shortAurora())
        SHORT_HORIZON -> coverStageBase(CoverStageControls.shortHorizon())
        COVER_MIX -> coverStageBase(CoverStageControls.liveMix())
        COVER_HYPER -> coverStageBase(CoverStageControls.hyperJump())
        SHORT_LASERS -> coverStageBase(CoverStageControls.shortLasers())
        SHORT_TUNNEL -> coverStageBase(CoverStageControls.shortTunnel())
        SHORT_BLACK_PLAYER -> coverStageBase(CoverStageControls.shortBlackPlayer())
        COVER_BLACK_PLAYER -> coverStageBase(CoverStageControls.blackPlayer())
        COVER_BRUTAL_OLED -> coverStageBase(CoverStageControls.brutalOled())
        SHORT_BRUTAL_OLED -> coverStageBase(CoverStageControls.shortBrutalOled())
        SHORT_COROA_NEON -> coverStageBase(CoverStageControls.shortCoroaNeon())
        SHORT_CAPA_ORBITA -> coverStageBase(CoverStageControls.shortCapaOrbita())
        // 1.75.0: Barras do Baile starts at 82% whole-template size so
        // the side bars, the 30 badge and the wave keep real margins
        // from the frame edge and the TikTok zones (founder's print).
        // Old projects open as saved: their JSON has no templateFrame
        // (100%) or carries the size they chose.
        SHORT_BARRAS_BAILE -> coverStageBase(CoverStageControls.shortBarrasBaile())
            .copy(templateFrame = TemplateFrameCustom(scale = 0.82f))
        PAREDAO -> paredaoBase(ExportSize.LANDSCAPE_1080)
        SHORT_PAREDAO -> paredaoBase(ExportSize.PORTRAIT_1080)
        TURBO_REDLINE -> signatureStageBase(StudioScene.TURBO_DASH,
            SignatureStageControls.turboDefault(), ExportSize.LANDSCAPE_1080)
        SHORT_TURBO_REDLINE -> signatureStageBase(StudioScene.TURBO_DASH,
            SignatureStageControls.turboDefault(), ExportSize.PORTRAIT_1080)
        LASER_CAGE -> signatureStageBase(StudioScene.LASER_CAGE,
            SignatureStageControls.laserCageDefault(), ExportSize.LANDSCAPE_1080)
        SHORT_LASER_CAGE -> signatureStageBase(StudioScene.LASER_CAGE,
            SignatureStageControls.laserCageDefault(), ExportSize.PORTRAIT_1080)
        CYBER_REACTOR -> FELINE.apply().copy(
            scene = StudioScene.CYBER_REACTOR,
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#64F5FF", customColorMiddle = "#3B82F6",
            customColorBottom = "#0B1120",
            radius = .40f, glowStrength = .78f, bassStrength = .88f,
            thickness = .62f, barCount = 96,
            beatSyncImpact = 1.50f, spectrumPunch = 1.15f,
            shakeStrength = .50f, shakeMode = ShakeMode.IMPACT,
            cameraPreset = CameraShakePreset.PHONK,
            zoomStrength = .18f, chromaticStrength = .12f, trailStrength = .26f,
            vignetteStrength = .28f, particlesEnabled = true, particleCount = 40,
            rebornBackground = RebornBackground.GRID,
            rebornFloorReflection = true,
            rebornDolly = .35f,
            rebornAccent = RebornAccent.MAGENTA,
            rebornAccentMix = .45f,
            showPerformanceHud = false, centerText = "ETERNO STUDIO",
            centerTextEnabled = true, logoPeriodSeconds = 4f, showTimecode = true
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

    /**
     * Paredão de Som base (etapa 1/MVP, POST dosed in etapa 2): the shader
     * owns the wall, the SS/cover centre and the title; the generic composite
     * only adds bloom, a camera punch on the kick, vignette and a whisper of
     * film grain. No flash, no timecode, no bars.
     */
    private fun paredaoBase(exportSize: ExportSize) = VisualizerSettings(
        scene = StudioScene.PAREDAO, gpuPreviewEnabled = true,
        paredao = ParedaoControls(),
        colorMode = StudioColorMode.GRADIENT,
        customColorTop = "#FF2E88", customColorMiddle = "#FF2E88",
        customColorBottom = "#7B2FFF",
        glowStrength = .65f, bassStrength = .80f,
        beatSyncImpact = 1.35f, spectrumPunch = 1.05f,
        shakeStrength = .45f, shakeMode = ShakeMode.IMPACT,
        cameraPreset = CameraShakePreset.PHONK,
        zoomStrength = .12f, chromaticStrength = .06f, trailStrength = 0f,
        vignetteStrength = .28f, filmGrain = .08f, flashStrength = 0f,
        beatFlash = 0f, impactFrames = false,
        particlesEnabled = false, showPerformanceHud = false,
        centerText = "SAULO SONGS", centerTextEnabled = true,
        showTimecode = false, songCardEnabled = false,
        exportSize = exportSize
    )

    private fun signatureStageBase(
        scene: StudioScene,
        controls: SignatureStageControls,
        exportSize: ExportSize
    ) = VisualizerSettings(
        scene = scene, gpuPreviewEnabled = true,
        signatureStage = controls,
        colorMode = StudioColorMode.GRADIENT,
        customColorTop = StudioHex.encode(controls.palette.primary),
        customColorMiddle = StudioHex.encode(controls.palette.primary),
        customColorBottom = StudioHex.encode(controls.palette.support),
        glowStrength = .62f, bassStrength = .82f,
        beatSyncImpact = 1.35f, spectrumPunch = 1.05f,
        shakeStrength = .40f, shakeMode = ShakeMode.IMPACT,
        cameraPreset = CameraShakePreset.PHONK,
        zoomStrength = .10f, chromaticStrength = .05f, trailStrength = 0f,
        vignetteStrength = .26f, filmGrain = .07f, flashStrength = 0f,
        beatFlash = 0f, impactFrames = false,
        particlesEnabled = false, showPerformanceHud = false,
        centerText = "SAULO SONGS", centerTextEnabled = true,
        showTimecode = false, songCardEnabled = false,
        exportSize = exportSize
    )

    /**
     * Spectrum Circular base (1.70.0): the shader owns bars, disc, dust and
     * halo; the generic composite only adds a whisper of bloom/vignette.
     * No flash, no timecode, no second bar system.
     */
    private fun spectrumRingBase(controls: SpectrumRingControls,
                                 exportSize: ExportSize) = VisualizerSettings(
        scene = StudioScene.SPECTRUM_RING, gpuPreviewEnabled = true,
        spectrumRing = controls,
        colorMode = StudioColorMode.GRADIENT,
        customColorTop = StudioHex.encode(controls.resolvedTip()),
        customColorMiddle = StudioHex.encode(controls.resolvedPrimary()),
        customColorBottom = StudioHex.encode(controls.resolvedSupport()),
        barCount = controls.barCount, thickness = controls.barThickness,
        glowStrength = .55f, bassStrength = .85f,
        beatSyncImpact = 1.35f, spectrumPunch = 1.05f,
        shakeStrength = 0f, shakeMode = ShakeMode.CLASSIC,
        cameraPreset = CameraShakePreset.OFF,
        zoomStrength = 0f, chromaticStrength = 0f, trailStrength = 0f,
        vignetteStrength = .22f, filmGrain = 0f, flashStrength = 0f,
        beatFlash = 0f, impactFrames = false,
        particlesEnabled = false, showPerformanceHud = false,
        centerText = "SAULO SONGS", centerTextEnabled = true,
        showTimecode = false, songCardEnabled = false,
        exportSize = exportSize
    )

    /**
     * Player Caleidoscópio base (1.74.0): the shader owns the kaleidoscope,
     * the glass card and every player element; the generic composite only
     * adds a whisper of bloom/vignette. No flash, no timecode, no bars.
     */
    private fun kaleidoPlayerBase(exportSize: ExportSize) = VisualizerSettings(
        scene = StudioScene.KALEIDO_PLAYER, gpuPreviewEnabled = true,
        kaleidoPlayer = KaleidoPlayerControls.player(),
        colorMode = StudioColorMode.GRADIENT,
        customColorTop = "#FF2E88", customColorMiddle = "#FF2E88",
        customColorBottom = "#7B2FFF",
        glowStrength = .45f, bassStrength = .85f,
        beatSyncImpact = 1.35f, spectrumPunch = 1.05f,
        shakeStrength = 0f, shakeMode = ShakeMode.CLASSIC,
        cameraPreset = CameraShakePreset.OFF,
        zoomStrength = 0f, chromaticStrength = 0f, trailStrength = 0f,
        vignetteStrength = .20f, filmGrain = 0f, flashStrength = 0f,
        beatFlash = 0f, impactFrames = false,
        particlesEnabled = false, showPerformanceHud = false,
        centerText = "SAULO SONGS", centerTextEnabled = true,
        showTimecode = false, songCardEnabled = false,
        exportSize = exportSize
    )

    /**
     * Cover Stage base: the cover shader owns blur, vignette, grain and beat, so the
     * generic composite stays neutral (no camera kick, no bars, no title, no timecode).
     */
    private fun coverStageBase(cover: CoverStageControls) = VisualizerSettings(
        scene = StudioScene.COVER_STAGE, gpuPreviewEnabled = true,
        cover = cover,
        glowStrength = .12f, bassStrength = .60f,
        shakeStrength = 0f, shakeMode = ShakeMode.CLASSIC,
        cameraPreset = CameraShakePreset.OFF,
        zoomStrength = 0f, chromaticStrength = 0f, trailStrength = 0f,
        vignetteStrength = 0f, filmGrain = 0f, flashStrength = 0f,
        particlesEnabled = false, showPerformanceHud = false,
        centerTextEnabled = false, showTimecode = false
    )
}

/** True for the Cover Stage templates. */
val VisualizerSettings.isCoverStage: Boolean get() = scene == StudioScene.COVER_STAGE

/** True for the Paredão de Som scene (both formats). */
val VisualizerSettings.isParedao: Boolean get() = scene == StudioScene.PAREDAO

/** True for the Painel Turbo / Redline scene (both formats). */
val VisualizerSettings.isTurboDash: Boolean get() = scene == StudioScene.TURBO_DASH

/** True for the Gaiola de Lasers / Baile scene (both formats). */
val VisualizerSettings.isLaserCage: Boolean get() = scene == StudioScene.LASER_CAGE

/** True for the 1.69.0 signature stages (Turbo Dash & Laser Cage). */
val VisualizerSettings.isSignatureStage: Boolean get() = isTurboDash || isLaserCage

/** True for scenes that support the Lyrics Studio text overlay on top of the stage. */
val VisualizerSettings.supportsLyricsOverlay: Boolean get() =
    isCoverStage || isParedao || isSignatureStage || isSpectrumRing ||
        isKaleidoPlayer

/** True for the Spectrum Circular scene (Saulo Songs + both formats). */
val VisualizerSettings.isSpectrumRing: Boolean get() = scene == StudioScene.SPECTRUM_RING

/** True for the Player Caleidoscópio scene (both formats). */
val VisualizerSettings.isKaleidoPlayer: Boolean
    get() = scene == StudioScene.KALEIDO_PLAYER
