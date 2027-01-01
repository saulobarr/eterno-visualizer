package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Cover Stage (1.1.0): YouTube-first templates built around the song's cover art.
 *
 * The cover sits sharp in the centre; the same cover, enlarged and blurred, fills
 * the frame behind it. Every value here is read identically by the live preview
 * and the MP4 export: motion and beat responses are pure functions of media time
 * and of the analysed kick, never of the wall clock.
 */
enum class CoverLayout(val label: String, val subtitle: String) {
    SPOTLIGHT("Capa em Destaque", "Capa nítida no centro sobre ela mesma, ampliada e desfocada"),
    VITRINE("Vitrine Eterna", "Capa em 3D sobre piso de vidro, reflexo, ecos no kick e espectro na cor da capa")
}

/** What fills the frame behind the cover (1.19.0). */
enum class CoverBgMode(val label: String, val subtitle: String, val shaderValue: Float) {
    PHOTO("Capa desfocada", "A própria capa, ampliada e desfocada atrás", 0f),
    BLACK("Preto", "Fundo preto: só os efeitos aparecem sobre ele", 1f),
    DEEP("Cor profunda", "Gradiente escuro na cor dos Efeitos 2.0, com um brilho embaixo", 2f)
}

/** Where the song name and artist sit (1.19.0). */
enum class CoverTextPlace(val label: String, val subtitle: String) {
    CORNER("No canto", "No canto escolhido, movido pela posição X/Y"),
    CENTER("Centro", "Centralizado; a posição X/Y o leva para cima, para baixo e para os lados"),
    BESIDE("Ao lado da capa", "Do lado livre da capa, na mesma altura dela"),
    BELOW("Embaixo da capa", "Centralizado logo abaixo da capa")
}

/** Which part of the picture answers the kick. */
enum class CoverBeatTarget(val label: String, val background: Boolean, val cover: Boolean) {
    BOTH("Fundo e capa", true, true),
    BACKGROUND("Só o fundo", true, false),
    COVER("Só a capa", false, true),
    NONE("Nenhum", false, false)
}

/** Which part of the picture drifts slowly on its own. */
enum class CoverMotionTarget(val label: String, val background: Boolean, val cover: Boolean) {
    OFF("Parado", false, false),
    BACKGROUND("Só o fundo", true, false),
    COVER("Só a capa", false, true),
    BOTH("Os dois", true, true)
}

/** Shape of the slow random motion (1.4.0). Every style is a pure function of media time. */
enum class CoverMotionStyle(val label: String, val subtitle: String) {
    DRIFT("Deriva", "Passeio lento e irregular que nunca se repete"),
    FLOAT("Flutuar", "Sobe e desce devagar, como se estivesse na água"),
    ORBIT("Órbita", "Gira em círculo suave em volta do centro"),
    FIGURE8("Oito", "Desenha um oito deitado, fluido e contínuo"),
    PENDULUM("Pêndulo", "Balança de um lado ao outro num arco"),
    HANDHELD("Câmera na mão", "Pequenas correções orgânicas de quem segura a câmera"),
    BREATHE("Respirar", "Aproxima e afasta devagar, como uma respiração")
}

/** Corner of the frame for an overlay text. */
enum class CoverCorner(val label: String, val left: Boolean, val top: Boolean) {
    TOP_LEFT("Sup. esq.", true, true),
    TOP_RIGHT("Sup. dir.", false, true),
    BOTTOM_LEFT("Inf. esq.", true, false),
    BOTTOM_RIGHT("Inf. dir.", false, false)
}

/** Light effects for the overlay texts; all driven by media time and the analysed kick. */
enum class CoverTextFx(val label: String) {
    /** Broadcast-style: an accent line draws first, then the text rises and wipes in. */
    REVEAL("Revelar"),
    NONE("Fixo"),
    FADE_IN("Entra suave"),
    BREATHE("Respira"),
    BEAT("Pulsa no beat"),
    SHEEN("Brilho passando")
}

/** When the song name is on screen. */
enum class CoverTextTiming(val label: String) {
    ALWAYS("Sempre"),
    START("No início"),
    END("No final"),
    START_END("Início e final"),
    REPEAT("Repetir"),
    AT_TIME("Num momento")
}

/**
 * All Cover Stage controls. Floats are 0..1 unless the range says otherwise;
 * 0 always means "effect off", so every effect can be removed one by one.
 */
data class CoverStageControls(
    val layout: CoverLayout = CoverLayout.SPOTLIGHT,
    // Cover square.
    /** Side of the square as a fraction of the frame height (.35..1). */
    val coverSize: Float = .84f,
    // Share of the frame width the square may take (1.20.0); .80 is the old limit.
    val coverFit: Float = .80f,
    val coverRadius: Float = 0f,
    /** 1.25.0: square artwork or a spinning vinyl record with the art as its label. */
    val coverShape: CoverShape = CoverShape.SQUARE,
    /** Record speed 0..1 (8 to 45 turns a minute; 0.68 is 33, an LP). */
    val vinylSpeed: Float = .68f,
    /** Label radius as a share of the record (0..1 maps to 30%..70%). */
    val vinylLabel: Float = .40f,
    /** The record is pulled back before each drop and released on it. */
    val vinylScratch: Boolean = true,
    /** 1.29.0: the cover breaks into shards on each analysed drop and comes back together. */
    val shatterEnabled: Boolean = false,
    val shatterPieces: Float = .5f,
    val shatterForce: Float = .5f,
    val shatterTime: Float = .4f,
    val coverShadow: Float = .70f,
    val coverBorder: Float = 0f,
    val coverBorderColor: String = "#FFFFFF",
    /** Halo around the square in the cover's own average colour. */
    val coverGlow: Float = .22f,
    /** 3D angle of the square (0 = flat). */
    val coverTilt: Float = 0f,
    // Background: the same cover, enlarged and blurred.
    val bgBlur: Float = .60f,
    /** Enlargement of the background cover (1..2.5). */
    val bgZoom: Float = 1.60f,
    /** Brightness of the background (.1..1.2). */
    val bgBrightness: Float = .80f,
    /** Colour saturation of the background (0..1.6). */
    val bgSaturation: Float = .95f,
    val bgVignette: Float = .55f,
    // Beat.
    val beatTarget: CoverBeatTarget = CoverBeatTarget.BOTH,
    /** Master strength of every beat response (0..1.5). */
    val beatAmount: Float = .75f,
    /** How much the square grows on the kick. */
    val coverPulse: Float = .45f,
    /** Background beat effects on/off; the amounts below are kept when off. */
    val bgBeatFx: Boolean = true,
    val bgBeatZoom: Float = .45f,
    val bgBeatFlash: Float = .30f,
    /** The blur briefly clears on the kick. */
    val bgBeatFocus: Float = .30f,
    /** A ring wave that runs through the background. */
    val bgBeatShock: Float = 0f,
    val bgBeatSplit: Float = .18f,
    // Slow random drift.
    val motionTarget: CoverMotionTarget = CoverMotionTarget.BOTH,
    val motionAmount: Float = .30f,
    val motionSpeed: Float = .40f,
    val motionRotation: Float = .25f,
    val motionStyle: CoverMotionStyle = CoverMotionStyle.DRIFT,
    // Beat shake (off by default: the templates and old projects keep their look).
    val shakeTrigger: CoverShakeTrigger = CoverShakeTrigger.OFF,
    val shakeStyle: CoverShakeStyle = CoverShakeStyle.PUNCH,
    val shakeTarget: CoverShakeTarget = CoverShakeTarget.CAMERA,
    val shakeStrength: Float = .50f,
    /** Oscillation speed of a hit: 3..18 Hz. */
    val shakeFrequency: Float = .45f,
    /** How long a hit rings: 60..600 ms. */
    val shakeDecay: Float = .35f,
    val shakeRotation: Float = .40f,
    // 1.22.0: how much the shake tilts the cover in 3D and splits the layers (0 = flat).
    val shakeDepth: Float = 0f,
    /** Shake on one hit out of [shakeEvery] (1, 2, 4 or 8). */
    val shakeEvery: Int = 1,
    /** STRONG_KICK: how strong a kick must be. */
    val shakeThreshold: Float = .50f,
    // Light background distortions (0 = off).
    val distortWave: Float = 0f,
    val distortLiquid: Float = .12f,
    val distortSwirl: Float = 0f,
    val distortHeat: Float = 0f,
    val distortSpeed: Float = .40f,
    // 1.38.0: more background distortions, grouped (the JVM caps a constructor at 255 slots).
    val distortFx: CoverDistortFx = CoverDistortFx(),
    // 1.40.0 drop director: build-up before each drop and the explosion on it.
    val dropFx: CoverDropFx = CoverDropFx(),
    // 1.41.0 automatic beat edit: a different cut on the chosen kicks.
    val editFx: CoverEditFx = CoverEditFx(),
    // 1.42.0 Player 3D: tilt, breath, glass lens, mirrored floor, edge spectrum, trail.
    val player3d: CoverPlayer3dFx = CoverPlayer3dFx(),
    // 1.43.0 first-second hook, countdown to the drop and the Shorts loop.
    val hookFx: CoverHookFx = CoverHookFx(),
    // 1.48.0 travel backgrounds (hyperspace, neon tunnel, lasers); later stage effects join it.
    val stageFx: CoverStageFx = CoverStageFx(),
    // Extra effects (0 = off).
    val fxDust: Float = 0f,
    val fxLightLeak: Float = 0f,
    val fxSheen: Float = 0f,
    /** 1.36.0: the light speeds up on the kick (never backwards); off = a steady pass. */
    val fxSheenBeat: Boolean = true,
    val fxGrain: Float = .10f,
    /** Frames that leave the square on each kick. */
    val fxEcho: Float = 0f,
    /** Mirror image of the square on a glass floor. */
    val fxReflection: Float = 0f,
    /** Thin spectrum on both sides of the square, in the cover's colour. */
    val fxSpectrum: Float = 0f,
    // Screen effects (1.5.0, 0 = off) and where they show.
    val fxLayer: CoverFxLayer = CoverFxLayer.ALL,
    /** VHS: a rolling band of bad tracking plus the head-switching strip at the bottom. */
    val vhsTracking: Float = 0f,
    /** VHS: every line wobbles sideways a little. */
    val vhsJitter: Float = 0f,
    /** VHS: colour bleeds sideways off the picture. */
    val vhsChroma: Float = 0f,
    val vhsScanlines: Float = 0f,
    /** VHS: snow and tape dropouts. */
    val vhsNoise: Float = 0f,
    /** VHS: washed tape colour (lifted blacks, warm highlights, teal shadows). */
    val vhsTape: Float = 0f,
    /** How much a kick pushes tracking, jitter and colour bleed. */
    val vhsBeat: Float = .50f,
    /** Lens chromatic aberration towards the frame edges. */
    val fxLens: Float = 0f,
    /** Curved CRT screen with rounded corners. */
    val fxCrt: Float = 0f,
    /** The picture breaks into blocks on each kick. */
    val fxMosaic: Float = 0f,
    // Screen effects 2 (1.23.0, 0 = off).
    /** VHS: the whole picture sways sideways, like a stretched tape. */
    val vhsWarp: Float = 0f,
    /** VHS: a bright interference bar rolls up the screen, with a slow hum bar. */
    val vhsBars: Float = 0f,
    /** Highlights glow and bleed out. */
    val fxBloom: Float = 0f,
    /** Printed halftone dots. */
    val fxHalftone: Float = 0f,
    /** Depth of field: the background away from the cover goes out of focus and darker. */
    val fxDof: Float = 0f,
    /** Two-colour grade: deep shadows, highlights in the cover's colour. */
    val fxDuotone: Float = 0f,
    // Beat effects that rise and fall with the music (0 = off).
    /** Background vignette that closes in only while the beat is strong. */
    val beatVignette: Float = 0f,
    /** How slowly the vignette leaves when the beat stops (0..1). */
    val beatVignetteSmooth: Float = .50f,
    val beatColor: Float = 0f,
    val beatColorMode: CoverBeatColorMode = CoverBeatColorMode.COVER,
    val beatColorHex: String = "#FF2D6F",
    val beatColorSmooth: Float = .35f,
    /** Which kicks drive the beat effects: 1 = all, 0 = only the strongest. */
    val beatSensitivity: Float = .60f,
    // Analisador 3.2 (1.9.0): what the continuous reactions follow. New projects get the
    // direct signal; projects saved before keep the detected kicks (see CoverStageJson.read).
    val reactMode: CoverReactMode = CoverReactMode.AVEE,
    val reactBand: PunchBand = PunchBand.KICK,
    /** 0 = the band's level (like a spectrum bar), 1 = only the attacks. */
    val reactHit: Float = .65f,
    val reactRelease: Float = .25f,
    val reactGain: Float = .50f,
    // Song sections (1.6.0): calm parts hold back, drops get everything.
    val sectionsEnabled: Boolean = false,
    /** Share of the effects kept in calm parts (0 = none, 1 = no difference). */
    val sectionCalm: Float = .30f,
    val transitionStyle: CoverTransitionStyle = CoverTransitionStyle.OFF,
    val transitionWhen: CoverTransitionWhen = CoverTransitionWhen.DROPS,
    val transitionStrength: Float = .75f,
    // Particles on the kick and the audio ring around the square (1.7.0).
    val particleStyle: CoverParticleStyle = CoverParticleStyle.OFF,
    val particleAmount: Float = .60f,
    val particleSize: Float = .50f,
    val particleSpeed: Float = .50f,
    val particleColor: CoverFxColor = CoverFxColor.COVER,
    val particleColorHex: String = "#FFB347",
    val ringStyle: CoverRingStyle = CoverRingStyle.OFF,
    val ringAmount: Float = .60f,
    /** Space between the square and the ring (0 = touching). */
    val ringGap: Float = .30f,
    val ringColor: CoverFxColor = CoverFxColor.COVER,
    val ringColorHex: String = "#7FE8FF",
    /** 1.34.0: the colour runs through the rainbow around the square. */
    val ringRainbow: Boolean = false,
    // 1.21.0: line or bar thickness, and the spin of the circular visualizers.
    val ringThickness: Float = .50f,
    val ringSpin: Float = .30f,
    // Channel logo (1.8.0): the image is VisualizerSettings.centerLogoUri.
    val logoEnabled: Boolean = false,
    val logoCorner: CoverCorner = CoverCorner.TOP_LEFT,
    val logoSize: Float = .35f,
    val logoMargin: Float = .45f,
    /** Free position from the corner (1.10.0): -1..1 of the frame, x right, y up. */
    val logoOffsetX: Float = 0f,
    val logoOffsetY: Float = 0f,
    val logoOpacity: Float = .90f,
    val logoAnim: CoverLogoAnim = CoverLogoAnim.PULSE,
    val logoAnimAmount: Float = .50f,
    // Song name and artist (the strings are VisualizerSettings.songTitle / songArtist).
    val songTextEnabled: Boolean = true,
    val songCorner: CoverCorner = CoverCorner.BOTTOM_LEFT,
    val songSize: Float = .35f,
    val songMargin: Float = .45f,
    val songOffsetX: Float = 0f,
    val songOffsetY: Float = 0f,
    val songOpacity: Float = .92f,
    val songFx: CoverTextFx = CoverTextFx.REVEAL,
    val songTiming: CoverTextTiming = CoverTextTiming.START_END,
    /** Seconds the name stays on screen each time it appears (2..30). */
    val songShowSeconds: Float = 8f,
    /** REPEAT: seconds between appearances (20..600). */
    val songRepeatSeconds: Float = 90f,
    /** AT_TIME: media second where it appears (0..3600). */
    val songAtSeconds: Float = 30f,
    // The video author's small signature.
    val authorEnabled: Boolean = true,
    val authorText: String = "Saulo Xongs",
    val authorCorner: CoverCorner = CoverCorner.TOP_RIGHT,
    val authorSize: Float = .30f,
    val authorMargin: Float = .45f,
    val authorOffsetX: Float = 0f,
    val authorOffsetY: Float = 0f,
    val authorOpacity: Float = .60f,
    val authorFx: CoverTextFx = CoverTextFx.BREATHE,
    // Automatic intro and outro (seconds of media time).
    val introOutro: Boolean = true,
    val introSeconds: Float = 2f,
    val outroSeconds: Float = 2.5f,
    // Thin progress line at the bottom of the frame (off by default).
    val progressBar: Boolean = false,
    /** 1.27.0: look of the progress bar. */
    val progressStyle: CoverProgressStyle = CoverProgressStyle.LINE,
    /** 1.27.0: elapsed and total time above the progress bar. */
    val progressTimer: Boolean = false,
    // BPM / key tag (1.27.0), from the song's analysis; off by default.
    val tagEnabled: Boolean = false,
    val tagBpm: Boolean = true,
    val tagKey: Boolean = true,
    val tagNotation: KeyNotation = KeyNotation.LETTERS,
    val tagCorner: CoverCorner = CoverCorner.TOP_LEFT,
    val tagSize: Float = .45f,
    /** Pushes the tag away from its corner's top/bottom edge (0..1). */
    val tagOffsetY: Float = 0f,
    val tagColorHex: String = "#FFFFFF",
    // Shorts player (1.13.0): the song as a music player card over the stage.
    val playerStyle: CoverPlayerStyle = CoverPlayerStyle.OFF,
    /** Card size (0..1, .5 = fits the frame). */
    val playerSize: Float = .50f,
    /** Card height in the frame (-1 low .. 1 high). */
    val playerY: Float = 0f,
    /** Solid black behind the player instead of the blurred cover. */
    val playerBackdrop: Boolean = true,
    val playerAccentHex: String = "#FFFFFF",
    /** Vidro: how hard the card glitches on the kick (0 = never). */
    val playerGlitch: Float = .55f,
    /** How lively the tape, the needles and the ribbon are. */
    val playerMotion: Float = .60f,
    /** Buttons, the "30" ring, the progress and the clocks. */
    val playerControls: Boolean = true,
    /** The player opens at the start and closes at the end. */
    val playerIntro: Boolean = true,
    /** Prévia 30s: the song's bars on the tape (off = only the window filling). */
    val playerBars: Boolean = true,
    // YouTube end screen (1.14.0): a still card over the last seconds (off by default).
    val endEnabled: Boolean = false,
    /** Length of the end screen, 5..20 s (the YouTube end screen limit is 20 s). */
    val endSeconds: Float = 12f,
    val endLayout: CoverEndLayout = CoverEndLayout.TWO_VIDEOS,
    val endText: String = "Obrigado por ouvir",
    val endSubText: String = "Inscreva-se para mais",
    /** Placeholder frames where the YouTube elements go. */
    val endGuides: Boolean = true,
    /** How dark the scene gets behind the end screen (0..1). */
    val endDim: Float = .65f,
    val endAccentHex: String = "#FFFFFF",
    // Track list for mixes (1.31.0): one "3:25 Title" per line, the playing one highlighted.
    val trackEnabled: Boolean = false,
    val trackList: String = "",
    val trackCorner: CoverCorner = CoverCorner.TOP_LEFT,
    val trackRows: Int = 5,
    val trackSize: Float = .35f,
    val trackPanel: Float = .7f,
    val trackOffsetY: Float = 0f,
    val trackColorHex: String = "#FFD166",
    // Background media (1.32.0): the creator's image or looping video behind the stage.
    val bgMediaEnabled: Boolean = false,
    val bgMediaUri: String = "",
    val bgMediaVideo: Boolean = false,
    val bgMediaWhen: CoverMediaWhen = CoverMediaWhen.ALWAYS,
    /** How much the media covers the normal background (0..1). */
    val bgMediaOpacity: Float = 1f,
    /** Enlargement over "fill the frame" (1..3). */
    val bgMediaZoom: Float = 1f,
    /** Framing inside the enlarged media (-1..1 each). */
    val bgMediaX: Float = 0f,
    val bgMediaY: Float = 0f,
    val bgMediaBlur: Float = 0f,
    val bgMediaBright: Float = .85f,
    val bgMediaContrast: Float = 1f,
    val bgMediaSat: Float = 1f,
    /** Loop speed (.25..2). */
    val bgMediaSpeed: Float = 1f,
    val bgMediaMirror: Boolean = false,
    // Cinema camera (1.33.0): a slow 3D move with parallax between the cover and the background.
    val cameraMove: CoverCameraMove = CoverCameraMove.OFF,
    val cameraAmount: Float = .50f,
    val cameraSpeed: Float = .35f,
    /** How much further the background travels than the cover (0..1). */
    val cameraDepth: Float = .60f,
    /** Bars per shot for [CoverCameraMove.CUTS] (1, 2, 4 or 8). */
    val cameraCutBars: Int = 2,
    // Cinema effects (1.35.0): film grade, letterbox, anamorphic streak, speed ramp.
    val cineGrade: CoverGrade = CoverGrade.OFF,
    val cineGradeAmount: Float = .70f,
    val cineBars: Float = 0f,
    /** The bars open on the drops and close in the calm parts. */
    val cineBarsOpen: Boolean = false,
    val cineStreak: Float = 0f,
    val cineRamp: Float = 0f,
    // Colour change (1.36.0): background, cover, both, the whole frame, or original.
    val tintTarget: CoverTintTarget = CoverTintTarget.ORIGINAL,
    val tintHex: String = "#FF4F8B",
    val tintAmount: Float = .60f,
    // Opening title card (1.30.0): kicker, title, line and subtitle over the first seconds.
    val openEnabled: Boolean = false,
    /** Look, length, texts and 1.39.0 options, grouped (the JVM caps a constructor at 255 slots). */
    val openFx: CoverOpenFx = CoverOpenFx(),
    // Animated subscribe button (1.26.0): a generic pill drawn from scratch, off by default.
    val subEnabled: Boolean = false,
    /** Media second of the first appearance. */
    val subAt: Float = 8f,
    /** Comes back every N seconds; 0 = only once. */
    val subEvery: Float = 0f,
    /** Centre as frame fractions (y from the top). */
    val subX: Float = .5f,
    val subY: Float = .84f,
    val subSize: Float = .50f,
    val subText: String = "INSCREVA-SE",
    val subDoneText: String = "INSCRITO",
    val subColorHex: String = "#E5383B",
    val subBell: Boolean = true,
    val subCursor: Boolean = true,
    // Efeitos 2.0 (1.18.0): background, cover and front layers; 0 = off. They also
    // work on the Shorts black backdrop and around the player's cover.
    /** Fundo: neon floor and ceiling grid in perspective, running towards the camera. */
    val fxGrid: Float = 0f,
    /** Fundo: glowing dust rising slowly through the frame. */
    val fxFloaters: Float = 0f,
    val fxFloaterSize: Float = .50f,
    /** Fundo: soft bands of light flowing across the top. */
    val fxAurora: Float = 0f,
    /** Capa: a thin line around the cover that swells in smooth waves with the bass. */
    val fxOutline: Float = 0f,
    /** How far the outline's waves travel. */
    val fxOutlineWave: Float = .50f,
    /** Frente: beams of light from the top, over everything. */
    val fxRays: Float = 0f,
    /** Frente: large out-of-focus lights drifting in front of the camera. */
    val fxBokeh: Float = 0f,
    /** Colour of the new effects. */
    val extrasColor: CoverFxColor = CoverFxColor.COVER,
    val extrasColorHex: String = "#8FB8FF",
    /** Speed of the new effects. */
    val extrasSpeed: Float = .40f,
    /** How much the kick and the bass drive the new effects. */
    val extrasReact: Float = .60f,
    // Templates 2.0 (1.19.0): free cover position, a frame without the cover, new
    // backgrounds, new places for the song name and the mirrored wave line.
    val coverVisible: Boolean = true,
    val coverX: Float = 0f,
    val coverY: Float = 0f,
    val bgMode: CoverBgMode = CoverBgMode.PHOTO,
    val songPlace: CoverTextPlace = CoverTextPlace.CORNER,
    val waveLine: Float = 0f,
    val waveLineY: Float = 0f,
    val waveLineWidth: Float = .70f,
    val waveLineHeight: Float = .50f
) {
    /** Block 81: stored in the holder (JVM constructor limit). */
    val borderLineMode: CoverBorderLineMode get() = player3d.custom.borderLineMode
    val openStyle: CoverOpenStyle get() = openFx.style
    val openSeconds: Float get() = openFx.seconds
    val openTitle: String get() = openFx.title
    val openSubtitle: String get() = openFx.subtitle
    val openKicker: String get() = openFx.kicker
    val openAccentHex: String get() = openFx.accentHex

    fun sanitized() = copy(
        coverSize = coverSize.valid(MIN_COVER, MAX_COVER, .84f),
        coverFit = coverFit.valid(MIN_FIT, 1f, .80f),
        coverRadius = coverRadius.unit(0f),
        vinylSpeed = vinylSpeed.unit(.68f),
        vinylLabel = vinylLabel.unit(.40f),
        shatterPieces = shatterPieces.unit(.5f),
        shatterForce = shatterForce.unit(.5f),
        shatterTime = shatterTime.unit(.4f),
        coverShadow = coverShadow.unit(.70f),
        coverBorder = coverBorder.unit(0f),
        coverBorderColor = StudioHex.safe(coverBorderColor, "#FFFFFF"),
        coverGlow = coverGlow.unit(.22f),
        coverTilt = coverTilt.unit(0f),
        bgBlur = bgBlur.unit(.60f),
        bgZoom = bgZoom.valid(1f, 2.5f, 1.60f),
        bgBrightness = bgBrightness.valid(.1f, 1.2f, .80f),
        bgSaturation = bgSaturation.valid(0f, 1.6f, .95f),
        bgVignette = bgVignette.unit(.55f),
        beatAmount = beatAmount.valid(0f, 1.5f, .75f),
        coverPulse = coverPulse.unit(.45f),
        bgBeatZoom = bgBeatZoom.unit(.45f),
        bgBeatFlash = bgBeatFlash.unit(.30f),
        bgBeatFocus = bgBeatFocus.unit(.30f),
        bgBeatShock = bgBeatShock.unit(0f),
        bgBeatSplit = bgBeatSplit.unit(.18f),
        motionAmount = motionAmount.unit(.30f),
        motionSpeed = motionSpeed.unit(.40f),
        motionRotation = motionRotation.unit(.25f),
        shakeStrength = shakeStrength.unit(.50f),
        shakeFrequency = shakeFrequency.unit(.45f),
        shakeDecay = shakeDecay.unit(.35f),
        shakeRotation = shakeRotation.unit(.40f),
        // 1.33.0: up to 200% for a deeper 3D shake.
        shakeDepth = shakeDepth.valid(0f, MAX_SHAKE_DEPTH, 0f),
        shakeEvery = if (shakeEvery in SHAKE_EVERY) shakeEvery else 1,
        shakeThreshold = shakeThreshold.unit(.50f),
        distortWave = distortWave.unit(0f),
        distortLiquid = distortLiquid.unit(.12f),
        distortSwirl = distortSwirl.unit(0f),
        distortHeat = distortHeat.unit(0f),
        distortSpeed = distortSpeed.unit(.40f),
        distortFx = distortFx.sanitized(),
        dropFx = dropFx.sanitized(),
        editFx = editFx.sanitized(),
        player3d = player3d.sanitized(),
        hookFx = hookFx.sanitized(),
        stageFx = stageFx.sanitized(),
        fxDust = fxDust.unit(0f),
        fxLightLeak = fxLightLeak.unit(0f),
        fxSheen = fxSheen.unit(0f),
        fxGrain = fxGrain.unit(.10f),
        fxEcho = fxEcho.unit(0f),
        fxReflection = fxReflection.unit(0f),
        fxSpectrum = fxSpectrum.unit(0f),
        vhsTracking = vhsTracking.unit(0f),
        vhsJitter = vhsJitter.unit(0f),
        vhsChroma = vhsChroma.unit(0f),
        vhsScanlines = vhsScanlines.unit(0f),
        vhsNoise = vhsNoise.unit(0f),
        vhsTape = vhsTape.unit(0f),
        vhsBeat = vhsBeat.unit(.50f),
        fxLens = fxLens.unit(0f),
        fxCrt = fxCrt.unit(0f),
        fxMosaic = fxMosaic.unit(0f),
        vhsWarp = vhsWarp.unit(0f),
        vhsBars = vhsBars.unit(0f),
        fxBloom = fxBloom.unit(0f),
        fxHalftone = fxHalftone.unit(0f),
        fxDof = fxDof.unit(0f),
        fxDuotone = fxDuotone.unit(0f),
        beatVignette = beatVignette.unit(0f),
        beatVignetteSmooth = beatVignetteSmooth.unit(.50f),
        beatColor = beatColor.unit(0f),
        beatColorHex = StudioHex.safe(beatColorHex, "#FF2D6F"),
        beatColorSmooth = beatColorSmooth.unit(.35f),
        beatSensitivity = beatSensitivity.unit(.60f),
        reactHit = reactHit.unit(.65f),
        reactRelease = reactRelease.unit(.25f),
        reactGain = reactGain.unit(.50f),
        sectionCalm = sectionCalm.unit(.30f),
        transitionStrength = transitionStrength.unit(.75f),
        particleAmount = particleAmount.unit(.60f),
        particleSize = particleSize.unit(.50f),
        particleSpeed = particleSpeed.unit(.50f),
        particleColorHex = StudioHex.safe(particleColorHex, "#FFB347"),
        fxGrid = fxGrid.unit(0f),
        fxFloaters = fxFloaters.unit(0f),
        fxFloaterSize = fxFloaterSize.unit(.50f),
        fxAurora = fxAurora.unit(0f),
        fxOutline = fxOutline.unit(0f),
        fxOutlineWave = fxOutlineWave.unit(.50f),
        fxRays = fxRays.unit(0f),
        fxBokeh = fxBokeh.unit(0f),
        extrasColorHex = StudioHex.safe(extrasColorHex, "#8FB8FF"),
        extrasSpeed = extrasSpeed.unit(.40f),
        extrasReact = extrasReact.unit(.60f),
        coverX = coverX.valid(-1f, 1f, 0f),
        coverY = coverY.valid(-1f, 1f, 0f),
        waveLine = waveLine.unit(0f),
        waveLineY = waveLineY.valid(-1f, 1f, 0f),
        waveLineWidth = waveLineWidth.unit(.70f),
        waveLineHeight = waveLineHeight.unit(.50f),
        ringAmount = ringAmount.unit(.60f),
        ringGap = ringGap.unit(.30f),
        ringColorHex = StudioHex.safe(ringColorHex, "#7FE8FF"),
        ringThickness = ringThickness.unit(.50f),
        ringSpin = ringSpin.valid(-1f, 1f, .30f),
        logoSize = logoSize.unit(.35f),
        logoMargin = logoMargin.unit(.45f),
        logoOffsetX = logoOffsetX.valid(-1f, 1f, 0f),
        logoOffsetY = logoOffsetY.valid(-1f, 1f, 0f),
        logoOpacity = logoOpacity.unit(.90f),
        logoAnimAmount = logoAnimAmount.unit(.50f),
        songSize = songSize.unit(.35f),
        songMargin = songMargin.unit(.45f),
        songOffsetX = songOffsetX.valid(-1f, 1f, 0f),
        songOffsetY = songOffsetY.valid(-1f, 1f, 0f),
        songOpacity = songOpacity.unit(.92f),
        songShowSeconds = songShowSeconds.valid(2f, 30f, 8f),
        songRepeatSeconds = songRepeatSeconds.valid(20f, 600f, 90f),
        songAtSeconds = songAtSeconds.valid(0f, 3600f, 30f),
        authorText = authorText.replace('\n', ' ').trim().take(MAX_AUTHOR),
        authorSize = authorSize.unit(.30f),
        authorMargin = authorMargin.unit(.45f),
        authorOffsetX = authorOffsetX.valid(-1f, 1f, 0f),
        authorOffsetY = authorOffsetY.valid(-1f, 1f, 0f),
        authorOpacity = authorOpacity.unit(.60f),
        introSeconds = introSeconds.valid(.5f, 6f, 2f),
        outroSeconds = outroSeconds.valid(.5f, 8f, 2.5f),
        playerSize = playerSize.valid(-.5f, 1f, .50f),
        playerY = playerY.valid(-1f, 1f, 0f),
        playerAccentHex = StudioHex.safe(playerAccentHex, "#FFFFFF"),
        playerGlitch = playerGlitch.unit(.55f),
        playerMotion = playerMotion.unit(.60f),
        endSeconds = endSeconds.valid(CoverEndScreen.MIN_SECONDS, CoverEndScreen.MAX_SECONDS, 12f),
        endText = endText.replace('\n', ' ').trim().take(CoverEndScreen.MAX_TEXT),
        endSubText = endSubText.replace('\n', ' ').trim().take(CoverEndScreen.MAX_TEXT),
        endDim = endDim.unit(.65f),
        endAccentHex = StudioHex.safe(endAccentHex, "#FFFFFF"),
        trackList = trackList.take(CoverTrackList.MAX_TEXT),
        trackRows = trackRows.coerceIn(CoverTrackList.MIN_ROWS, CoverTrackList.MAX_ROWS),
        trackSize = trackSize.unit(.35f),
        trackPanel = trackPanel.unit(.7f),
        trackOffsetY = trackOffsetY.unit(0f),
        trackColorHex = StudioHex.safe(trackColorHex, "#FFD166"),
        bgMediaUri = bgMediaUri.trim().take(2048),
        bgMediaOpacity = bgMediaOpacity.unit(1f),
        bgMediaZoom = bgMediaZoom.valid(CoverBgMedia.MIN_ZOOM, CoverBgMedia.MAX_ZOOM, 1f),
        bgMediaX = bgMediaX.valid(-1f, 1f, 0f),
        bgMediaY = bgMediaY.valid(-1f, 1f, 0f),
        bgMediaBlur = bgMediaBlur.unit(0f),
        bgMediaBright = bgMediaBright.valid(0f, 1.5f, .85f),
        bgMediaContrast = bgMediaContrast.valid(0f, 2f, 1f),
        bgMediaSat = bgMediaSat.valid(0f, 2f, 1f),
        bgMediaSpeed = bgMediaSpeed.valid(CoverBgMedia.MIN_SPEED, CoverBgMedia.MAX_SPEED, 1f),
        cameraAmount = cameraAmount.unit(.50f),
        cameraSpeed = cameraSpeed.unit(.35f),
        cameraDepth = cameraDepth.unit(.60f),
        cameraCutBars = CoverCameraCuts.BAR_CHOICES.minByOrNull { kotlin.math.abs(it - cameraCutBars) } ?: 2,
        cineGradeAmount = cineGradeAmount.unit(.70f),
        cineBars = cineBars.unit(0f),
        cineStreak = cineStreak.unit(0f),
        cineRamp = cineRamp.unit(0f),
        tintHex = StudioHex.safe(tintHex, "#FF4F8B"),
        tintAmount = tintAmount.unit(.60f),
        openFx = openFx.sanitized(),
        subAt = subAt.valid(0f, CoverSubscribe.MAX_AT, 8f),
        subEvery = if (subEvery.isFinite() && subEvery > 0f)
            subEvery.coerceIn(CoverSubscribe.MIN_EVERY, CoverSubscribe.MAX_EVERY) else 0f,
        subX = subX.unit(.5f),
        subY = subY.unit(.84f),
        subSize = subSize.unit(.50f),
        subText = subText.replace('\n', ' ').trim().take(CoverSubscribe.MAX_TEXT),
        subDoneText = subDoneText.replace('\n', ' ').trim().take(CoverSubscribe.MAX_TEXT),
        subColorHex = StudioHex.safe(subColorHex, "#E5383B"),
        tagSize = tagSize.unit(.45f),
        tagOffsetY = tagOffsetY.unit(0f),
        tagColorHex = StudioHex.safe(tagColorHex, "#FFFFFF")
    ).let { AveeSyncTest.controls(it) }

    /** True when the player card replaces the square and the overlay texts. */
    val playerOn: Boolean get() = playerStyle != CoverPlayerStyle.OFF

    companion object {
        const val MAX_AUTHOR = 40
        /** Square side range in frame heights (1.20.0: was .35..1). */
        const val MIN_COVER = .12f
        const val MAX_COVER = 1.25f
        const val MIN_FIT = .40f
        /** "Profundidade 3D" of the beat shake goes up to 200% (1.33.0). */
        const val MAX_SHAKE_DEPTH = 2f
        val SHAKE_EVERY = listOf(1, 2, 4, 8)

        /** The founder's template: the reference look, lively but clean. */
        fun spotlight() = CoverStageControls()

        /**
         * Vitrine Eterna: the cover as a product on a glass stage. A slight 3D angle,
         * a reflection, echo frames on the kick and a spectrum drawn in the cover's colour.
         */
        fun vitrine() = CoverStageControls(
            layout = CoverLayout.VITRINE,
            coverSize = .56f, coverRadius = .18f, coverShadow = .80f, coverGlow = .55f,
            coverTilt = .45f,
            bgBlur = .82f, bgZoom = 1.35f, bgBrightness = .42f, bgSaturation = 1.15f, bgVignette = .70f,
            beatTarget = CoverBeatTarget.BOTH, beatAmount = .85f, coverPulse = .35f,
            bgBeatZoom = .30f, bgBeatFlash = .35f, bgBeatFocus = .20f, bgBeatShock = .45f, bgBeatSplit = .12f,
            motionTarget = CoverMotionTarget.BOTH, motionAmount = .40f, motionSpeed = .35f, motionRotation = .20f,
            distortLiquid = .25f, distortSpeed = .30f,
            fxDust = .45f, fxLightLeak = .40f, fxSheen = .55f, fxGrain = .08f,
            fxEcho = .60f, fxReflection = .60f, fxSpectrum = .75f
        )

        /** Shorts · Prévia 30s: black, minimal, the waveform tape; a soft pulse only. */
        fun shortPreview() = CoverStageControls(
            playerStyle = CoverPlayerStyle.PREVIEW, playerBackdrop = true, playerAccentHex = "#FFFFFF",
            playerMotion = .60f, beatAmount = .70f, fxGrain = 0f, introOutro = true,
            introSeconds = 1f, outroSeconds = 1.2f, songTextEnabled = false, authorEnabled = true
        )

        /** Shorts · Player de vidro: glass card over the cover in grey, swirling, glitch on the kick. */
        fun shortGlass() = CoverStageControls(
            playerStyle = CoverPlayerStyle.GLASS, playerBackdrop = false, playerAccentHex = "#FFFFFF",
            playerGlitch = .60f, bgBlur = .55f, bgZoom = 1.9f, bgBrightness = .55f, bgSaturation = .25f,
            bgVignette = .75f, distortSwirl = .55f, distortSpeed = .30f, distortLiquid = .10f,
            fxDust = .55f, fxGrain = .12f, bgBeatZoom = .55f, bgBeatSplit = .35f, beatAmount = .90f,
            shakeTrigger = CoverShakeTrigger.STRONG_KICK, shakeStyle = CoverShakeStyle.PUNCH,
            shakeStrength = .45f, introOutro = true, introSeconds = 1.2f, outroSeconds = 1.5f,
            songTextEnabled = false, authorEnabled = true
        )

        /** Shorts · Cápsula de ondas: black, neon pill, silk ribbon, the player buttons. */
        fun shortCapsule() = CoverStageControls(
            playerStyle = CoverPlayerStyle.CAPSULE, playerBackdrop = true, playerAccentHex = "#6FE3F5",
            playerMotion = .55f, beatAmount = .70f, fxGrain = 0f, introOutro = true,
            introSeconds = .8f, outroSeconds = 1.2f, songTextEnabled = false, authorEnabled = true
        )

        // ---- Templates 2.0 (1.19.0) ----

        /** Long, with cover: the cover on the left, the big name beside it, neon floor. */
        fun neonSide() = CoverStageControls(
            coverSize = .56f, coverRadius = .12f, coverShadow = .85f, coverGlow = .50f, coverX = -.62f, coverY = .12f,
            bgMode = CoverBgMode.DEEP, bgVignette = .45f,
            beatTarget = CoverBeatTarget.COVER, beatAmount = .80f, coverPulse = .40f,
            motionTarget = CoverMotionTarget.COVER, motionAmount = .18f, motionSpeed = .30f,
            motionRotation = .10f, motionStyle = CoverMotionStyle.FLOAT,
            distortLiquid = 0f, fxGrain = .05f,
            ringStyle = CoverRingStyle.GLOW, ringAmount = .45f, ringGap = .25f,
            fxGrid = .55f, fxFloaters = .40f, fxFloaterSize = .40f,
            waveLine = .85f, waveLineY = -.90f, waveLineWidth = .92f, waveLineHeight = .40f,
            extrasSpeed = .35f, extrasReact = .65f,
            songPlace = CoverTextPlace.BESIDE, songSize = .80f, songFx = CoverTextFx.REVEAL,
            songTiming = CoverTextTiming.ALWAYS, authorCorner = CoverCorner.TOP_RIGHT,
            progressBar = false, introSeconds = 2.2f
        )

        /** Long, no cover: a big centred name over the horizon, aurora and the wave line. */
        fun horizon() = CoverStageControls(
            coverVisible = false, bgMode = CoverBgMode.DEEP, bgVignette = .55f,
            beatTarget = CoverBeatTarget.NONE, motionTarget = CoverMotionTarget.OFF,
            distortLiquid = 0f, fxGrain = .06f,
            fxGrid = .65f, fxFloaters = .30f, fxFloaterSize = .30f, fxAurora = .80f, fxRays = .25f,
            waveLine = 1f, waveLineY = 0f, waveLineWidth = 1f, waveLineHeight = .60f,
            extrasSpeed = .30f, extrasReact = .70f,
            songPlace = CoverTextPlace.CENTER, songOffsetY = .62f, songSize = 1f,
            songFx = CoverTextFx.REVEAL, songTiming = CoverTextTiming.ALWAYS,
            authorCorner = CoverCorner.TOP_RIGHT, progressBar = true, introSeconds = 2.5f
        )

        /** Long, with cover: the cover centred on its blurred self, a liquid outline, light. */
        fun liquidOutline() = CoverStageControls(
            coverSize = .58f, coverRadius = .08f, coverShadow = .75f, coverGlow = .30f,
            bgBlur = .72f, bgZoom = 1.5f, bgBrightness = .55f, bgSaturation = 1.05f, bgVignette = .65f,
            beatAmount = .80f, coverPulse = .35f, bgBeatZoom = .35f, bgBeatFlash = .25f,
            motionAmount = .22f, motionSpeed = .30f, distortLiquid = .15f,
            fxDust = .30f, fxGrain = .08f,
            fxOutline = .90f, fxOutlineWave = .60f, fxRays = .45f, fxBokeh = .30f,
            extrasColor = CoverFxColor.CUSTOM, extrasColorHex = "#FFFFFF",
            extrasSpeed = .40f, extrasReact = .70f,
            logoEnabled = true, logoCorner = CoverCorner.TOP_LEFT,
            songCorner = CoverCorner.BOTTOM_LEFT, songFx = CoverTextFx.REVEAL
        )

        /** Shorts, with cover: a poster (cover on top, name under it), wave line, neon floor. */
        fun shortPoster() = CoverStageControls(
            coverSize = .80f, coverRadius = .10f, coverShadow = .85f, coverGlow = .45f, coverY = .60f,
            bgMode = CoverBgMode.DEEP, bgVignette = .40f,
            beatTarget = CoverBeatTarget.COVER, beatAmount = .80f, coverPulse = .40f,
            motionTarget = CoverMotionTarget.COVER, motionAmount = .15f, motionSpeed = .30f,
            motionRotation = .08f, motionStyle = CoverMotionStyle.FLOAT,
            distortLiquid = 0f, fxGrain = .05f,
            ringStyle = CoverRingStyle.GLOW, ringAmount = .40f, ringGap = .22f,
            fxGrid = .50f, fxFloaters = .45f, fxFloaterSize = .45f, fxBokeh = .20f,
            waveLine = .90f, waveLineY = -.86f, waveLineWidth = .95f, waveLineHeight = .45f,
            extrasSpeed = .35f, extrasReact = .65f,
            songPlace = CoverTextPlace.BELOW, songSize = .70f, songFx = CoverTextFx.REVEAL,
            songTiming = CoverTextTiming.ALWAYS, authorCorner = CoverCorner.TOP_RIGHT,
            progressBar = true, introSeconds = 1.2f, outroSeconds = 1.5f
        )

        /** Shorts, with cover: the glass player over an aurora, outline and bokeh. */
        fun shortAurora() = shortGlass().copy(
            bgSaturation = .70f, bgBrightness = .45f, distortSwirl = .30f,
            fxAurora = .75f, fxOutline = .75f, fxOutlineWave = .45f, fxBokeh = .30f,
            extrasSpeed = .35f, extrasReact = .65f
        )

        /** Shorts, no cover: the name big in the middle, the wave line under it, aurora. */
        fun shortHorizon() = CoverStageControls(
            coverVisible = false, bgMode = CoverBgMode.DEEP, bgVignette = .50f,
            beatTarget = CoverBeatTarget.NONE, motionTarget = CoverMotionTarget.OFF,
            distortLiquid = 0f, fxGrain = .06f,
            fxGrid = .60f, fxFloaters = .40f, fxFloaterSize = .35f, fxAurora = .85f, fxRays = .30f,
            waveLine = 1f, waveLineY = -.10f, waveLineWidth = 1f, waveLineHeight = .70f,
            extrasSpeed = .30f, extrasReact = .70f,
            songPlace = CoverTextPlace.CENTER, songOffsetY = .40f, songSize = 1f,
            songFx = CoverTextFx.REVEAL, songTiming = CoverTextTiming.ALWAYS,
            authorCorner = CoverCorner.TOP_RIGHT, progressBar = true,
            introSeconds = 1.2f, outroSeconds = 1.5f
        )

        // ---- Templates 3.0 (1.53.0): the 1.47-1.52 features put together ----

        /**
         * Long, mix: the cover in the middle under slow lasers, the track list in the corner
         * and the "Agora tocando / A seguir" card, the subscribe button. Fill the track list.
         */
        fun liveMix() = CoverStageControls(
            coverSize = .50f, coverRadius = .06f, coverShadow = .85f, coverGlow = .45f,
            bgBlur = .80f, bgZoom = 1.4f, bgBrightness = .30f, bgSaturation = 1.10f, bgVignette = .70f,
            beatAmount = .75f, coverPulse = .30f, bgBeatZoom = .20f, bgBeatFlash = .15f,
            motionAmount = .15f, motionSpeed = .25f, distortLiquid = 0f, fxGrain = .06f,
            ringStyle = CoverRingStyle.NEON_BARS, ringAmount = .55f, ringRainbow = true,
            fxBloom = .30f,
            stageFx = CoverStageFx(lasers = .45f, warpKick = .45f, warpSpeed = .30f, nowPlaying = true),
            trackEnabled = true, trackCorner = CoverCorner.TOP_LEFT,
            subEnabled = true, songCorner = CoverCorner.BOTTOM_RIGHT, songFx = CoverTextFx.REVEAL,
            progressBar = true, introSeconds = 2f
        )

        /** Long, with cover: the cover rushing through hyperspace, a jump on every drop. */
        fun hyperJump() = CoverStageControls(
            coverSize = .56f, coverRadius = .10f, coverShadow = .90f, coverGlow = .60f,
            bgMode = CoverBgMode.DEEP, bgVignette = .55f,
            beatTarget = CoverBeatTarget.COVER, beatAmount = .85f, coverPulse = .40f,
            motionTarget = CoverMotionTarget.COVER, motionAmount = .12f, motionSpeed = .30f,
            distortLiquid = 0f, fxGrain = .05f,
            stageFx = CoverStageFx(hyperspace = .90f, tunnel = .30f, warpKick = .70f, warpSpeed = .45f),
            ringStyle = CoverRingStyle.SPARKS, ringAmount = .55f,
            shakeTrigger = CoverShakeTrigger.STRONG_KICK, shakeStyle = CoverShakeStyle.PUNCH,
            shakeStrength = .40f, shakeDepth = .80f,
            cameraMove = CoverCameraMove.PUSH, cameraAmount = .35f, cameraSpeed = .30f, cameraDepth = .60f,
            cineStreak = .35f, fxBloom = .25f, dropFx = CoverDropFx(CoverDropStyle.TRAP, .60f),
            songCorner = CoverCorner.BOTTOM_LEFT, songFx = CoverTextFx.REVEAL, progressBar = true, introSeconds = 2f
        )

        /**
         * Shorts: the neon capsule over a laser show, the visualizer round the card, a punch
         * out of the black and "Ative o som" in the first seconds.
         */
        fun shortLasers() = shortCapsule().copy(
            playerAccentHex = "#FF4FD8",
            stageFx = CoverStageFx(lasers = .75f, warpKick = .55f, soundBadge = true, stickerColorHex = "#FF4FD8"),
            ringStyle = CoverRingStyle.NEON_BARS, ringAmount = .60f, ringRainbow = true,
            fxBloom = .35f, shakeTrigger = CoverShakeTrigger.KICK, shakeStyle = CoverShakeStyle.HEADBANG,
            shakeStrength = .30f, shakeDepth = .60f,
            hookFx = CoverHookFx(CoverHookStyle.PUNCH, .9f, CoverCountStyle.OFF, loop = true)
        )

        /**
         * Shorts: the glass card flying down a neon tunnel, tape scanlines over the card, a
         * slam to start and a question asking for a comment.
         */
        fun shortTunnel() = shortGlass().copy(
            bgBrightness = .40f, bgSaturation = .60f, distortSwirl = .20f,
            stageFx = CoverStageFx(tunnel = .80f, hyperspace = .25f, warpKick = .65f, warpSpeed = .50f,
                askEnabled = true, askAt = 6f, stickerColorHex = "#36C8FF"),
            ringStyle = CoverRingStyle.GLOW, ringAmount = .50f,
            vhsScanlines = .35f, vhsChroma = .25f, fxBloom = .20f,
            hookFx = CoverHookFx(CoverHookStyle.SLAM, .9f, CoverCountStyle.OFF, loop = true)
        )

        // ---- Player Preto (1.61.0): the founder's black-and-red reference ----

        /**
         * Player Preto: pure black, the small cover with a red liquid outline, title and
         * artist centred, the red progress and the waveform tape whose window fills as the
         * song plays (the Prévia player with a red accent). Deep but clean: embers, a glow
         * ring round the card, bloom, a punch on the strong kicks, the Phonk drop director
         * and calm sections holding the effects back. No strong flash by default, and the
         * black backdrop keeps the render cheap: pick the song and the cover, export, post.
         * The same factory serves Shorts (9:16) and long videos (16:9): the player card
         * already has a compact and a wide arrangement.
         */
        fun blackPlayer() = CoverStageControls(
            playerStyle = CoverPlayerStyle.PREVIEW, playerBackdrop = true, playerAccentHex = "#FF2A2A",
            playerMotion = .85f, playerBars = true, playerControls = true, playerIntro = true,
            beatAmount = 1.0f, reactHit = .80f, reactGain = .65f,
            fxOutline = .85f, fxOutlineWave = .50f,
            extrasColor = CoverFxColor.CUSTOM, extrasColorHex = "#FF2A2A",
            extrasSpeed = .35f, extrasReact = .85f,
            ringStyle = CoverRingStyle.GLOW, ringAmount = .50f, ringGap = .18f,
            ringColor = CoverFxColor.CUSTOM, ringColorHex = "#FF2A2A",
            ringThickness = .45f, ringSpin = 0f,
            particleStyle = CoverParticleStyle.EMBERS, particleAmount = .40f,
            particleSize = .45f, particleSpeed = .40f,
            particleColor = CoverFxColor.CUSTOM, particleColorHex = "#FF5A3C",
            fxSheen = .50f, fxBloom = .25f, fxGrain = .06f,
            beatColor = .20f, beatColorMode = CoverBeatColorMode.CUSTOM, beatColorHex = "#FF2A2A",
            shakeTrigger = CoverShakeTrigger.STRONG_KICK, shakeStyle = CoverShakeStyle.PUNCH,
            shakeTarget = CoverShakeTarget.CAMERA, shakeStrength = .38f, shakeDepth = .60f,
            player3d = CoverPlayer3dFx(tilt = .35f, breathe = .70f),
            dropFx = CoverDropFx(CoverDropStyle.PHONK, .50f),
            sectionsEnabled = true, sectionCalm = .45f,
            introOutro = true, introSeconds = 1f, outroSeconds = 1.2f,
            songTextEnabled = false, authorEnabled = true
        )

        /** Shorts · Player Preto: the black player with a punch hook and a seamless loop. */
        fun shortBlackPlayer() = blackPlayer().copy(
            hookFx = CoverHookFx(CoverHookStyle.PUNCH, .9f, CoverCountStyle.OFF, loop = true)
        )

        /** 1.69.0 — Player Brutalista OLED (YouTube 16:9): pure #000000 hardware aesthetic with Estúdio Noturno amber. */
        fun brutalOled() = blackPlayer().copy(
            playerStyle = CoverPlayerStyle.PREVIEW,
            playerBackdrop = true,
            playerAccentHex = "#F8910E",
            playerMotion = .95f,
            playerBars = true,
            playerControls = true,
            fxOutline = .70f,
            fxOutlineWave = .28f,
            extrasColor = CoverFxColor.CUSTOM,
            extrasColorHex = "#F8910E",
            ringStyle = CoverRingStyle.SCOPE,
            ringAmount = .65f,
            ringGap = .14f,
            ringColor = CoverFxColor.CUSTOM,
            ringColorHex = "#F8910E",
            ringThickness = .35f,
            particleStyle = CoverParticleStyle.SPARKS,
            particleAmount = .28f,
            particleColor = CoverFxColor.CUSTOM,
            particleColorHex = "#FFBA70",
            beatColor = .18f,
            beatColorMode = CoverBeatColorMode.CUSTOM,
            beatColorHex = "#F8910E",
            fxBloom = .22f,
            fxGrain = .08f,
            tagEnabled = true,
            tagBpm = true,
            tagKey = true,
            tagColorHex = "#F8910E",
            player3d = CoverPlayer3dFx(tilt = .28f, breathe = .60f, edge = .45f),
            dropFx = CoverDropFx(CoverDropStyle.TRAP, .55f)
        )

        /** 1.69.0 — Shorts · Player Brutalista OLED (9:16): punch hook and seamless loop. */
        fun shortBrutalOled() = brutalOled().copy(
            hookFx = CoverHookFx(CoverHookStyle.PUNCH, .9f, CoverCountStyle.OFF, loop = true)
        )

        // ---- Shorts neon (1.71.0): three originals grown from the black player,
        // in the channel's pink/purple identity. Same Prévia player and ring
        // machinery, no new shader: the ring style, the accent and the scale
        // are what change. No flash by default (bgBeatFlash = 0), the card sits
        // a little high so title and tape stay clear of the TikTok caption zone,
        // and the bars/template-size controls of the Prévia player keep working.

        /** Shorts · Coroa Neon: square neon frames breathing out of the cover. */
        fun shortCoroaNeon() = shortBlackPlayer().copy(
            playerAccentHex = "#FF4FD8", playerY = .06f, bgBeatFlash = 0f,
            fxOutline = .90f, fxOutlineWave = .55f,
            extrasColorHex = "#9D6BFF",
            ringStyle = CoverRingStyle.FRAME_PULSE, ringAmount = .55f, ringGap = .22f,
            ringColorHex = "#FF4FD8", ringThickness = .55f,
            particleStyle = CoverParticleStyle.GLITTER, particleAmount = .35f,
            particleColorHex = "#FF9DE2",
            beatColor = .22f, beatColorHex = "#FF4FD8", fxBloom = .35f,
            logoEnabled = true, logoCorner = CoverCorner.TOP_LEFT
        )

        /** Shorts · Capa em Órbita: the whole template bigger, a discreet circular spectrum. */
        fun shortCapaOrbita() = shortBlackPlayer().copy(
            playerAccentHex = "#B06BFF", playerY = .05f, bgBeatFlash = 0f,
            fxOutline = .70f, fxOutlineWave = .40f,
            extrasColorHex = "#B06BFF",
            ringStyle = CoverRingStyle.CIRCLE, ringAmount = .45f, ringGap = .30f,
            ringColorHex = "#FF4FD8", ringThickness = .40f, ringSpin = .35f,
            particleAmount = .30f, particleColorHex = "#C39BFF",
            beatColor = .20f, beatColorHex = "#B06BFF", fxBloom = .30f,
            player3d = CoverPlayer3dFx(tilt = .30f, breathe = .65f,
                custom = CoverPlayerCustom(redBars = 1.10f, templateScale = 1.18f))
        )

        /** Shorts · Barras do Baile: neon bars dancing on every edge of the card. */
        fun shortBarrasBaile() = shortBlackPlayer().copy(
            playerAccentHex = "#FF2E88", playerY = .06f, bgBeatFlash = 0f,
            fxOutline = .80f, fxOutlineWave = .50f,
            extrasColorHex = "#FF2E88",
            ringStyle = CoverRingStyle.NEON_BARS, ringAmount = .65f, ringGap = .16f,
            ringColorHex = "#9D6BFF", ringThickness = .55f,
            particleStyle = CoverParticleStyle.SPARKS, particleAmount = .35f,
            particleColorHex = "#FF2E88",
            beatColor = .24f, beatColorHex = "#FF2E88", fxBloom = .40f,
            // 1.75.0: bars back to 100% and the preset starts at 82%
            // whole-template size (see StudioPreset): comfortable
            // margins instead of touching every edge.
            player3d = CoverPlayer3dFx(tilt = .35f, breathe = .70f,
                custom = CoverPlayerCustom(redBars = 1.0f))
        )
    }
}

/** Pure Cover Stage math, shared by the renderer and the JVM tests. */
internal object CoverStageMath {
    /** Kick envelope decay (ms). */
    const val KICK_DECAY_MS = 170f
    /** The ring wave and the echo frames live this long after a kick (s). */
    const val SHOCK_SECONDS = 1.2f
    const val ECHO_SECONDS = .9f

    /** 1 at the kick, falling exponentially; 0 when there is no kick. */
    fun kickEnvelope(kickAgeMs: Float, confidence: Float): Float {
        if (kickAgeMs < 0f || !kickAgeMs.isFinite()) return 0f
        return confidence.coerceIn(0f, 1f) * exp(-kickAgeMs / KICK_DECAY_MS)
    }

    /**
     * Beat response for the background and for the square, with the master amount
     * and the chosen target applied. A small share of the bass keeps the picture
     * breathing between kicks.
     */
    fun beatResponse(c: CoverStageControls, kickEnv: Float, bass: Float, out: FloatArray) {
        val drive = (kickEnv + .22f * bass.coerceIn(0f, 1f)).coerceIn(0f, 1.2f) * c.beatAmount
        out[0] = if (c.beatTarget.background) drive else 0f
        out[1] = if (c.beatTarget.cover) drive else 0f
    }

    /**
     * Smooth, bounded (-1..1) drift for x, y and rotation. Three incommensurate
     * sines per axis: it never visibly repeats, and it depends only on media time.
     */
    fun drift(timeSec: Float, speed: Float, seed: Int, out: FloatArray, offset: Int = 0) {
        val rate = .25f + 1.75f * speed.coerceIn(0f, 1f)
        val t = timeSec * rate
        val s = seed * 1.618034f
        for (axis in 0..2) {
            val k = axis * 2.399963f + s
            val v = .55f * sin(t * (.31f + .07f * axis) + k) +
                .30f * sin(t * (.53f + .05f * axis) + 2.1f * k) +
                .15f * sin(t * (.97f + .03f * axis) + 3.7f * k)
            out[offset + axis] = v.coerceIn(-1f, 1f)
        }
    }

    /**
     * Bounded (-1..1) x, y and rotation for a motion [style]. DRIFT is the 1.1.0
     * motion, unchanged, so saved projects move exactly as before.
     */
    fun motionShape(style: CoverMotionStyle, timeSec: Float, speed: Float, seed: Int,
                    out: FloatArray, offset: Int = 0) {
        if (style == CoverMotionStyle.DRIFT) { drift(timeSec, speed, seed, out, offset); return }
        // One cycle every 12 s (slowest) to 2.2 s (fastest).
        val hz = 1f / (12f - 9.8f * speed.coerceIn(0f, 1f))
        val tau = 2f * PI.toFloat()
        // The square runs a little behind the background, so the two never move as one.
        val w = tau * hz * timeSec + (seed - 1) * 1.1f
        var x: Float; var y: Float; var r: Float
        when (style) {
            CoverMotionStyle.DRIFT -> { x = 0f; y = 0f; r = 0f }
            CoverMotionStyle.FLOAT -> {
                x = .35f * sin(w * .5f + 1f)
                y = sin(w)
                r = .40f * sin(w * .5f + 2f)
            }
            CoverMotionStyle.ORBIT -> { x = kotlin.math.cos(w); y = sin(w); r = .30f * sin(w) }
            CoverMotionStyle.FIGURE8 -> { x = sin(w); y = .80f * sin(2f * w); r = .30f * kotlin.math.cos(w) }
            CoverMotionStyle.PENDULUM -> {
                val swing = sin(w)
                x = .70f * swing
                // The bob rises at both ends of the arc.
                y = .45f * swing * swing - .22f
                r = swing
            }
            CoverMotionStyle.HANDHELD -> {
                val t = timeSec.toDouble() * (.3 + 1.2 * speed.coerceIn(0f, 1f))
                x = .70f * SeededNoise.value(seed * 7 + 1, t) + .30f * SeededNoise.value(seed * 7 + 2, t * 2.3)
                y = .70f * SeededNoise.value(seed * 7 + 3, t * 1.1) + .30f * SeededNoise.value(seed * 7 + 4, t * 2.1)
                r = .75f * SeededNoise.value(seed * 7 + 5, t * .8) + .25f * SeededNoise.value(seed * 7 + 6, t * 1.9)
            }
            CoverMotionStyle.BREATHE -> { x = 0f; y = .15f * sin(w); r = 0f }
        }
        out[offset] = x.coerceIn(-1f, 1f)
        out[offset + 1] = y.coerceIn(-1f, 1f)
        out[offset + 2] = r.coerceIn(-1f, 1f)
    }

    /**
     * Extra scale from the motion (1 = none): only [CoverMotionStyle.BREATHE] zooms.
     * [cover] picks the square (true) or the background (false).
     */
    fun motionZoom(c: CoverStageControls, timeSec: Float, cover: Boolean): Float {
        if (c.motionStyle != CoverMotionStyle.BREATHE || c.motionAmount <= 0f) return 1f
        if (if (cover) !c.motionTarget.cover else !c.motionTarget.background) return 1f
        val hz = 1f / (12f - 9.8f * c.motionSpeed)
        val w = 2f * PI.toFloat() * hz * timeSec + (if (cover) 1.1f else 0f)
        return 1f + (if (cover) .045f else .060f) * c.motionAmount * (.5f + .5f * sin(w))
    }

    /** Background drift in frame-height units and radians. */
    fun backgroundMotion(c: CoverStageControls, timeSec: Float, out: FloatArray) {
        if (!c.motionTarget.background || c.motionAmount <= 0f) { out.fill(0f, 0, 3); return }
        motionShape(c.motionStyle, timeSec, c.motionSpeed, 1, out)
        out[0] *= .045f * c.motionAmount
        out[1] *= .030f * c.motionAmount
        out[2] *= (2.5f * PI.toFloat() / 180f) * c.motionRotation * c.motionAmount
    }

    /** Square drift in frame-height units and radians, plus a 3D sway (yaw, pitch). */
    fun coverMotion(c: CoverStageControls, timeSec: Float, out: FloatArray) {
        val tiltBase = c.coverTilt * .30f
        if (!c.motionTarget.cover || c.motionAmount <= 0f) {
            out.fill(0f, 0, 5); out[3] = tiltBase; out[4] = -tiltBase * .25f; return
        }
        motionShape(c.motionStyle, timeSec, c.motionSpeed, 2, out)
        val a = c.motionAmount
        val sway0 = out[0]; val sway1 = out[1]
        out[0] *= .022f * a
        out[1] *= .018f * a
        out[2] *= (3f * PI.toFloat() / 180f) * c.motionRotation * a
        out[3] = tiltBase + c.coverTilt * .16f * a * sway0
        out[4] = -tiltBase * .25f + c.coverTilt * .10f * a * sway1
    }

    /**
     * Square side (frame-height units) for a frame of aspect [aspect] (w/h). It is
     * limited by "Largura máxima" (share of the frame width, .80 before 1.20.0), so a
     * portrait frame can now take a square almost as wide as itself.
     */
    fun coverSide(c: CoverStageControls, aspect: Float): Float =
        min(c.coverSize, aspect * c.coverFit.coerceIn(CoverStageControls.MIN_FIT, 1f)).coerceAtLeast(.05f)

    /**
     * Blur size as a mip level of the cover ([lods] = index of its 1x1 level). On the
     * kick the background focus effect briefly shrinks it.
     */
    fun blurLod(c: CoverStageControls, kickBg: Float, bgFx: Boolean, lods: Float): Float {
        val focus = if (bgFx) (1f - kickBg * c.bgBeatFocus * .65f).coerceIn(0f, 1f) else 1f
        return c.bgBlur * focus * (lods - 1.5f).coerceAtLeast(0f)
    }

    /** Side of the pre-blur target: a sharp background needs more pixels. */
    fun blurTargetSide(c: CoverStageControls): Int = if (c.bgBlur < .2f) 1024 else 512

    /**
     * Intro/outro visibility (0 = black, 1 = fully shown) at [timeSec] for a track of
     * [durationSec]. The outro is skipped when the duration is unknown or too short.
     */
    fun show(c: CoverStageControls, timeSec: Float, durationSec: Float): Float {
        if (!c.introOutro) return 1f
        // 1.30.0: with the opening card the intro starts as the card opens.
        val t = (timeSec - CoverOpening.delay(c)).coerceAtLeast(0f)
        var v = smooth(t / c.introSeconds)
        if (durationSec > c.introSeconds + c.outroSeconds + 1f)
            v = min(v, smooth((durationSec - t) / c.outroSeconds))
        return v
    }

    /** Seconds for the song name to come in or go out. */
    const val TEXT_TRANSITION = .9f

    /**
     * How much the song name is on screen (0 hidden .. 1 shown) for its timing.
     * Every appearance has a [TEXT_TRANSITION] in and out, all from media time.
     */
    fun songVisibility(c: CoverStageControls, timeSec: Float, durationSec: Float): Float {
        val first = (if (c.introOutro) c.introSeconds * .6f else .4f) + CoverOpening.delay(c)
        val len = c.songShowSeconds
        // The last appearance ends a little before the outro starts.
        val lastEnd = if (durationSec > 0f)
            durationSec - (if (c.introOutro) c.outroSeconds else 0f) - .5f else -1f
        fun window(start: Float, length: Float) =
            smooth((timeSec - start) / TEXT_TRANSITION) * smooth((start + length - timeSec) / TEXT_TRANSITION)
        return when (c.songTiming) {
            CoverTextTiming.ALWAYS -> smooth((timeSec - first) / TEXT_TRANSITION)
            CoverTextTiming.START -> window(first, len)
            CoverTextTiming.END -> if (lastEnd > len) window(lastEnd - len, len) else 0f
            CoverTextTiming.START_END -> max(window(first, len),
                if (lastEnd > first + 2f * len) window(lastEnd - len, len) else 0f)
            CoverTextTiming.REPEAT -> {
                val period = c.songRepeatSeconds.coerceAtLeast(len + 2f * TEXT_TRANSITION)
                val k = kotlin.math.floor((timeSec - first) / period).coerceAtLeast(0f)
                val start = first + k * period
                if (lastEnd > 0f && start + len > lastEnd + TEXT_TRANSITION) 0f else window(start, len)
            }
            CoverTextTiming.AT_TIME -> window(c.songAtSeconds, len)
        }
    }

    /** Opacity of an overlay text: its own fade, its effect and the intro/outro. */
    fun textAlpha(fx: CoverTextFx, opacity: Float, c: CoverStageControls, timeSec: Float,
                  kickEnv: Float, show: Float): Float {
        val effect = when (fx) {
            CoverTextFx.NONE, CoverTextFx.SHEEN, CoverTextFx.REVEAL -> 1f
            CoverTextFx.FADE_IN -> {
                // Arrives a little after the picture, so the cover is seen first.
                val start = (if (c.introOutro) c.introSeconds * .6f else .4f) + CoverOpening.delay(c)
                smooth((timeSec - start) / 1.2f)
            }
            CoverTextFx.BREATHE -> .62f + .38f * (.5f + .5f * sin(timeSec * (2f * PI.toFloat() / 6f)))
            CoverTextFx.BEAT -> .72f + .28f * kickEnv.coerceIn(0f, 1f)
        }
        return (opacity * effect * show).coerceIn(0f, 1f)
    }

    /**
     * Rectangle (x0, y0, x1, y1) of an overlay text in frame-height units, centre 0,
     * y up. [texAspect] = texture width / height; [height] = text block height.
     * [moveX] / [moveY] (-1..1) slide it from its corner by that share of the frame
     * width / height (x right, y up). A moved item keeps the corner's own inset from
     * every edge, up to [SAFE_EDGE] + [motionPad] (room for the logo's pulse and
     * swing), so the camera zoom and the CRT edge do not cut it.
     */
    fun textRect(corner: CoverCorner, height: Float, margin: Float, texAspect: Float,
                 aspect: Float, out: FloatArray, offset: Int = 0,
                 moveX: Float = 0f, moveY: Float = 0f, motionPad: Float = 0f) {
        val m = .02f + .08f * margin
        val w = min(height * texAspect, aspect - 2f * m)
        val h = w / texAspect.coerceAtLeast(.01f)
        var x0 = if (corner.left) -aspect / 2f + m else aspect / 2f - m - w
        var y0 = if (corner.top) .5f - m - h else -.5f + m
        // The same inset as the corner itself (up to the safe edge plus the motion room),
        // so a corner item is unchanged and moving it never jumps on the other axis.
        if (moveX != 0f || moveY != 0f) {
            val inset = min(SAFE_EDGE + motionPad.coerceAtLeast(0f), m)
            x0 = (x0 + moveX.coerceIn(-1f, 1f) * aspect)
                .coerceIn(-aspect / 2f + inset, max(-aspect / 2f + inset, aspect / 2f - inset - w))
            y0 = (y0 + moveY.coerceIn(-1f, 1f)).coerceIn(-.5f + inset, max(-.5f + inset, .5f - inset - h))
        }
        out[offset] = x0; out[offset + 1] = y0; out[offset + 2] = x0 + w; out[offset + 3] = y0 + h
    }

    /** Inset kept from the frame edge by a moved text or logo (camera zoom + CRT edge). */
    const val SAFE_EDGE = .035f

    /** Slider range of a position offset: always away from the chosen corner. */
    fun offsetRangeX(corner: CoverCorner) = if (corner.left) 0f..1f else -1f..0f
    fun offsetRangeY(corner: CoverCorner) = if (corner.top) -1f..0f else 0f..1f

    /** Panel label of a position offset: "+12%", "-30%" or "0%" (the corner). */
    fun offsetLabel(v: Float): String {
        val p = kotlin.math.round(v * 100f).toInt()
        return if (p > 0) "+$p%" else "$p%"
    }

    /** Height of the song block (title + artist) and of the author line. */
    fun songHeight(c: CoverStageControls) = .07f + .13f * c.songSize
    fun authorHeight(c: CoverStageControls) = .022f + .05f * c.authorSize

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    /**
     * Square centre height: the Vitrine lifts it to leave room for the floor; then the
     * "Posição vertical" slider (-1..1) moves it up to the frame edge, never past it.
     */
    fun coverCenterY(c: CoverStageControls, aspect: Float): Float {
        val base = if (c.layout == CoverLayout.VITRINE) .07f * min(1f, coverSide(c, aspect) / .56f) else 0f
        val room = max(.5f - coverSide(c, aspect) * .5f - COVER_EDGE - kotlin.math.abs(base), 0f)
        return base + c.coverY.coerceIn(-1f, 1f) * room
    }

    /** Square centre across (1.19.0): -1 = against the left edge, 1 = against the right. */
    fun coverCenterX(c: CoverStageControls, aspect: Float): Float {
        val room = max(aspect * .5f - coverSide(c, aspect) * .5f - COVER_EDGE, 0f)
        return c.coverX.coerceIn(-1f, 1f) * room
    }

    /** Gap kept between a moved square and the frame edge (motion and shake room). */
    const val COVER_EDGE = .06f

    /** Gap between the square and a song name placed beside or below it. */
    const val TEXT_GAP = .05f

    /**
     * Song block rect for [CoverStageControls.songPlace] (frame-height units, x0 y0 x1 y1).
     * CORNER is [textRect]; CENTER centres the block and the X/Y sliders move it (-1..1);
     * BESIDE puts it on the wider free side of the square, at its height; BELOW centres
     * it under the square. Without a visible square BESIDE and BELOW fall back to CENTER.
     * The block always stays inside the frame (it shrinks instead of leaving it).
     */
    fun songRect(c: CoverStageControls, height: Float, texAspect: Float, aspect: Float,
                 out: FloatArray, offset: Int = 0) {
        val ta = texAspect.coerceAtLeast(.01f)
        val m = .02f + .08f * c.songMargin
        val place = if (!c.coverVisible && (c.songPlace == CoverTextPlace.BESIDE ||
                c.songPlace == CoverTextPlace.BELOW)) CoverTextPlace.CENTER else c.songPlace
        if (place == CoverTextPlace.CORNER) {
            textRect(c.songCorner, height, c.songMargin, ta, aspect, out, offset, c.songOffsetX, c.songOffsetY)
            return
        }
        val side = coverSide(c, aspect)
        val cx = coverCenterX(c, aspect)
        val cy = coverCenterY(c, aspect)
        var w = min(height * ta, aspect - 2f * m)
        var h = w / ta
        val x0: Float
        val y0: Float
        when (place) {
            CoverTextPlace.BESIDE -> {
                val rightRoom = aspect * .5f - m - (cx + side * .5f + TEXT_GAP)
                val leftRoom = (cx - side * .5f - TEXT_GAP) - (-aspect * .5f + m)
                val right = rightRoom >= leftRoom
                w = min(w, max(if (right) rightRoom else leftRoom, .05f)); h = w / ta
                x0 = if (right) cx + side * .5f + TEXT_GAP else cx - side * .5f - TEXT_GAP - w
                y0 = cy - h * .5f + c.songOffsetY.coerceIn(-1f, 1f) * side * .5f
            }
            CoverTextPlace.BELOW -> {
                val top = cy - side * .5f * c.coverShape.heightFrac - TEXT_GAP
                val room = top - (-.5f + m)
                if (h > room) { h = max(room, .03f); w = h * ta }
                x0 = cx - w * .5f + c.songOffsetX.coerceIn(-1f, 1f) * aspect * .25f
                y0 = top - h
            }
            else -> {
                x0 = -w * .5f + c.songOffsetX.coerceIn(-1f, 1f) * (aspect * .5f - m - w * .5f).coerceAtLeast(0f)
                y0 = -h * .5f + c.songOffsetY.coerceIn(-1f, 1f) * (.5f - m - h * .5f).coerceAtLeast(0f)
            }
        }
        val cxs = x0.coerceIn(-aspect * .5f + SAFE_EDGE, max(-aspect * .5f + SAFE_EDGE, aspect * .5f - SAFE_EDGE - w))
        val cys = y0.coerceIn(-.5f + SAFE_EDGE, max(-.5f + SAFE_EDGE, .5f - SAFE_EDGE - h))
        out[offset] = cxs; out[offset + 1] = cys; out[offset + 2] = cxs + w; out[offset + 3] = cys + h
    }

    /**
     * Text alignment inside the song texture: 0 left, 1 right, 2 centred. Beside the
     * square the text hugs it (left on its right side, right on its left side).
     */
    fun songAlign(c: CoverStageControls, aspect: Float): Int {
        val place = if (!c.coverVisible && (c.songPlace == CoverTextPlace.BESIDE ||
                c.songPlace == CoverTextPlace.BELOW)) CoverTextPlace.CENTER else c.songPlace
        return when (place) {
            CoverTextPlace.CORNER -> if (c.songCorner.left) 0 else 1
            CoverTextPlace.CENTER, CoverTextPlace.BELOW -> 2
            CoverTextPlace.BESIDE -> {
                val side = coverSide(c, aspect); val cx = coverCenterX(c, aspect)
                val rightRoom = aspect * .5f - (cx + side * .5f)
                val leftRoom = (cx - side * .5f) + aspect * .5f
                if (rightRoom >= leftRoom) 0 else 1
            }
        }
    }

    /**
     * Spin of the circular visualizers in turns (0..1), from media time only:
     * "Giro" -1..1 is up to 0.12 turn per second either way. Computed in double so
     * a long song keeps its precision.
     */
    fun ringSpinTurns(c: CoverStageControls, mediaSec: Float): Float {
        val turns = mediaSec.toDouble().coerceAtLeast(0.0) * c.ringSpin.coerceIn(-1f, 1f) * .12
        return (turns - kotlin.math.floor(turns)).toFloat()
    }

    /** Wave line centre height (frame-height units) and half width, from the sliders. */
    fun waveLineY(c: CoverStageControls): Float = c.waveLineY.coerceIn(-1f, 1f) * .42f
    fun waveLineHalfWidth(c: CoverStageControls, aspect: Float): Float =
        aspect * .5f * (.25f + .73f * c.waveLineWidth.coerceIn(0f, 1f))
}

private fun Float.valid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

private fun Float.unit(fallback: Float): Float = valid(0f, 1f, fallback)

/** Nested "cover" object of the project JSON. Missing keys fall back to the defaults. */
internal object CoverStageJson {
    fun write(c: CoverStageControls): org.json.JSONObject = org.json.JSONObject().apply {
        put("layout", c.layout.name)
        put("coverSize", c.coverSize.toDouble())
        put("coverFit", c.coverFit.toDouble())
        put("coverRadius", c.coverRadius.toDouble())
        put("coverShape", c.coverShape.name)
        put("vinylSpeed", c.vinylSpeed.toDouble())
        put("vinylLabel", c.vinylLabel.toDouble())
        put("vinylScratch", c.vinylScratch)
        put("shatterEnabled", c.shatterEnabled)
        put("shatterPieces", c.shatterPieces.toDouble())
        put("shatterForce", c.shatterForce.toDouble())
        put("shatterTime", c.shatterTime.toDouble())
        put("coverShadow", c.coverShadow.toDouble())
        put("coverBorder", c.coverBorder.toDouble())
        put("coverBorderColor", c.coverBorderColor)
        put("coverGlow", c.coverGlow.toDouble())
        put("coverTilt", c.coverTilt.toDouble())
        put("bgBlur", c.bgBlur.toDouble())
        put("bgZoom", c.bgZoom.toDouble())
        put("bgBrightness", c.bgBrightness.toDouble())
        put("bgSaturation", c.bgSaturation.toDouble())
        put("bgVignette", c.bgVignette.toDouble())
        put("beatTarget", c.beatTarget.name)
        put("beatAmount", c.beatAmount.toDouble())
        put("coverPulse", c.coverPulse.toDouble())
        put("bgBeatFx", c.bgBeatFx)
        put("bgBeatZoom", c.bgBeatZoom.toDouble())
        put("bgBeatFlash", c.bgBeatFlash.toDouble())
        put("bgBeatFocus", c.bgBeatFocus.toDouble())
        put("bgBeatShock", c.bgBeatShock.toDouble())
        put("bgBeatSplit", c.bgBeatSplit.toDouble())
        put("motionTarget", c.motionTarget.name)
        put("motionAmount", c.motionAmount.toDouble())
        put("motionSpeed", c.motionSpeed.toDouble())
        put("motionRotation", c.motionRotation.toDouble())
        put("motionStyle", c.motionStyle.name)
        put("shakeTrigger", c.shakeTrigger.name)
        put("shakeStyle", c.shakeStyle.name)
        put("shakeTarget", c.shakeTarget.name)
        put("shakeStrength", c.shakeStrength.toDouble())
        put("shakeFrequency", c.shakeFrequency.toDouble())
        put("shakeDecay", c.shakeDecay.toDouble())
        put("shakeRotation", c.shakeRotation.toDouble())
        put("shakeDepth", c.shakeDepth.toDouble())
        put("shakeEvery", c.shakeEvery)
        put("shakeThreshold", c.shakeThreshold.toDouble())
        put("distortWave", c.distortWave.toDouble())
        put("distortLiquid", c.distortLiquid.toDouble())
        put("distortSwirl", c.distortSwirl.toDouble())
        put("distortHeat", c.distortHeat.toDouble())
        put("distortSpeed", c.distortSpeed.toDouble())
        put("distortRipple", c.distortFx.ripple.toDouble())
        put("distortKaleido", c.distortFx.kaleido.toDouble())
        put("distortLens", c.distortFx.lens.toDouble())
        put("distortSlices", c.distortFx.slices.toDouble())
        put("distortMirror", c.distortFx.mirror.name)
        put("distortKick", c.distortFx.kick.toDouble())
        put("dropStyle", c.dropFx.style.name)
        put("dropAmount", c.dropFx.amount.toDouble())
        put("dropBuild", c.dropFx.buildSec.toDouble())
        put("dropColor", c.dropFx.keepColor)
        put("editStyle", c.editFx.style.name)
        put("editAmount", c.editFx.amount.toDouble())
        put("editDensity", c.editFx.density.toDouble())
        put("editDrops", c.editFx.onlyDrops)
        put("p3dTilt", c.player3d.tilt.toDouble())
        put("p3dBreathe", c.player3d.breathe.toDouble())
        put("p3dRefract", c.player3d.refract.toDouble())
        put("p3dFloor", c.player3d.floor.toDouble())
        put("p3dEdge", c.player3d.edge.toDouble())
        put("p3dTrail", c.player3d.trail)
        put("hookStyle", c.hookFx.style.name)
        put("hookSec", c.hookFx.seconds.toDouble())
        put("hookCount", c.hookFx.count.name)
        put("hookLoop", c.hookFx.loop)
        put("sfxHyper", c.stageFx.hyperspace.toDouble())
        put("sfxTunnel", c.stageFx.tunnel.toDouble())
        put("sfxLasers", c.stageFx.lasers.toDouble())
        put("sfxWarpKick", c.stageFx.warpKick.toDouble())
        put("sfxWarpSpeed", c.stageFx.warpSpeed.toDouble())
        put("stkSound", c.stageFx.soundBadge)
        put("stkSoundText", c.stageFx.soundText)
        put("stkSoundSec", c.stageFx.soundSec.toDouble())
        put("stkAsk", c.stageFx.askEnabled)
        put("stkAskText", c.stageFx.askText)
        put("stkAskAt", c.stageFx.askAt.toDouble())
        put("stkAskEvery", c.stageFx.askEvery.toDouble())
        put("stkAskY", c.stageFx.askY.toDouble())
        put("stkColor", c.stageFx.stickerColorHex)
        put("npOn", c.stageFx.nowPlaying)
        put("npNext", c.stageFx.nowNext)
        put("npSec", c.stageFx.nowSec.toDouble())
        put("npY", c.stageFx.nowY.toDouble())
        put("npLabel", c.stageFx.nowLabel)
        put("npNextLabel", c.stageFx.nextLabel)
        put("fxDust", c.fxDust.toDouble())
        put("fxLightLeak", c.fxLightLeak.toDouble())
        put("fxSheen", c.fxSheen.toDouble())
        put("fxSheenBeat", c.fxSheenBeat)
        put("fxGrain", c.fxGrain.toDouble())
        put("fxEcho", c.fxEcho.toDouble())
        put("fxReflection", c.fxReflection.toDouble())
        put("fxSpectrum", c.fxSpectrum.toDouble())
        put("fxLayer", c.fxLayer.name)
        put("vhsTracking", c.vhsTracking.toDouble())
        put("vhsJitter", c.vhsJitter.toDouble())
        put("vhsChroma", c.vhsChroma.toDouble())
        put("vhsScanlines", c.vhsScanlines.toDouble())
        put("vhsNoise", c.vhsNoise.toDouble())
        put("vhsTape", c.vhsTape.toDouble())
        put("vhsBeat", c.vhsBeat.toDouble())
        put("fxLens", c.fxLens.toDouble())
        put("fxCrt", c.fxCrt.toDouble())
        put("fxMosaic", c.fxMosaic.toDouble())
        put("vhsWarp", c.vhsWarp.toDouble())
        put("vhsBars", c.vhsBars.toDouble())
        put("fxBloom", c.fxBloom.toDouble())
        put("fxHalftone", c.fxHalftone.toDouble())
        put("fxDof", c.fxDof.toDouble())
        put("fxDuotone", c.fxDuotone.toDouble())
        put("beatVignette", c.beatVignette.toDouble())
        put("beatVignetteSmooth", c.beatVignetteSmooth.toDouble())
        put("beatColor", c.beatColor.toDouble())
        put("beatColorMode", c.beatColorMode.name)
        put("beatColorHex", c.beatColorHex)
        put("beatColorSmooth", c.beatColorSmooth.toDouble())
        put("beatSensitivity", c.beatSensitivity.toDouble())
        put("reactMode", c.reactMode.name)
        put("reactBand", c.reactBand.name)
        put("reactHit", c.reactHit.toDouble())
        put("reactRelease", c.reactRelease.toDouble())
        put("reactGain", c.reactGain.toDouble())
        put("sectionsEnabled", c.sectionsEnabled)
        put("sectionCalm", c.sectionCalm.toDouble())
        put("transitionStyle", c.transitionStyle.name)
        put("transitionWhen", c.transitionWhen.name)
        put("transitionStrength", c.transitionStrength.toDouble())
        put("particleStyle", c.particleStyle.name)
        put("particleAmount", c.particleAmount.toDouble())
        put("particleSize", c.particleSize.toDouble())
        put("particleSpeed", c.particleSpeed.toDouble())
        put("particleColor", c.particleColor.name)
        put("particleColorHex", c.particleColorHex)
        put("ringStyle", c.ringStyle.name)
        put("borderLineMode", c.player3d.custom.borderLineMode.name)
        put("syncLabMode", c.player3d.custom.syncLabMode.name)
        put("ringAmount", c.ringAmount.toDouble())
        put("ringGap", c.ringGap.toDouble())
        put("ringColor", c.ringColor.name)
        put("ringColorHex", c.ringColorHex)
        put("ringRainbow", c.ringRainbow)
        put("ringThickness", c.ringThickness.toDouble())
        put("ringSpin", c.ringSpin.toDouble())
        put("logoEnabled", c.logoEnabled)
        put("logoCorner", c.logoCorner.name)
        put("logoSize", c.logoSize.toDouble())
        put("logoMargin", c.logoMargin.toDouble())
        put("logoOffsetX", c.logoOffsetX.toDouble())
        put("logoOffsetY", c.logoOffsetY.toDouble())
        put("logoOpacity", c.logoOpacity.toDouble())
        put("logoAnim", c.logoAnim.name)
        put("logoAnimAmount", c.logoAnimAmount.toDouble())
        put("songTextEnabled", c.songTextEnabled)
        put("songCorner", c.songCorner.name)
        put("songSize", c.songSize.toDouble())
        put("songMargin", c.songMargin.toDouble())
        put("songOffsetX", c.songOffsetX.toDouble())
        put("songOffsetY", c.songOffsetY.toDouble())
        put("songOpacity", c.songOpacity.toDouble())
        put("songFx", c.songFx.name)
        put("songTiming", c.songTiming.name)
        put("songShowSeconds", c.songShowSeconds.toDouble())
        put("songRepeatSeconds", c.songRepeatSeconds.toDouble())
        put("songAtSeconds", c.songAtSeconds.toDouble())
        put("authorEnabled", c.authorEnabled)
        put("authorText", c.authorText)
        put("authorCorner", c.authorCorner.name)
        put("authorSize", c.authorSize.toDouble())
        put("authorMargin", c.authorMargin.toDouble())
        put("authorOffsetX", c.authorOffsetX.toDouble())
        put("authorOffsetY", c.authorOffsetY.toDouble())
        put("authorOpacity", c.authorOpacity.toDouble())
        put("authorFx", c.authorFx.name)
        put("introOutro", c.introOutro)
        put("introSeconds", c.introSeconds.toDouble())
        put("outroSeconds", c.outroSeconds.toDouble())
        put("progressBar", c.progressBar)
        put("progressStyle", c.progressStyle.name)
        put("progressTimer", c.progressTimer)
        put("tagEnabled", c.tagEnabled)
        put("tagBpm", c.tagBpm)
        put("tagKey", c.tagKey)
        put("tagNotation", c.tagNotation.name)
        put("tagCorner", c.tagCorner.name)
        put("tagSize", c.tagSize.toDouble())
        put("tagOffsetY", c.tagOffsetY.toDouble())
        put("tagColorHex", c.tagColorHex)
        put("playerStyle", c.playerStyle.name)
        put("playerSize", c.playerSize.toDouble())
        put("playerY", c.playerY.toDouble())
        put("playerBackdrop", c.playerBackdrop)
        put("playerAccentHex", c.playerAccentHex)
        put("playerGlitch", c.playerGlitch.toDouble())
        put("playerMotion", c.playerMotion.toDouble())
        put("playerControls", c.playerControls)
        put("playerIntro", c.playerIntro)
        put("playerBars", c.playerBars)
        put("playerRedBars", c.player3d.custom.redBars.toDouble())
        put("playerTemplateScale", c.player3d.custom.templateScale.toDouble())
        put("playerBadge30", c.player3d.custom.badge30)
        put("playerBadge30V2", c.player3d.custom.badge30)
        put("playerBadgeNumber", c.player3d.custom.badgeNumber)
        put("playerBadgeSize", c.player3d.custom.badgeSize.toDouble())
        put("playerBadgeColor", c.player3d.custom.badgeColorHex)
        put("endEnabled", c.endEnabled)
        put("endSeconds", c.endSeconds.toDouble())
        put("endLayout", c.endLayout.name)
        put("endText", c.endText)
        put("endSubText", c.endSubText)
        put("endGuides", c.endGuides)
        put("endDim", c.endDim.toDouble())
        put("endAccentHex", c.endAccentHex)
        put("trackEnabled", c.trackEnabled)
        put("trackList", c.trackList)
        put("trackCorner", c.trackCorner.name)
        put("trackRows", c.trackRows)
        put("trackSize", c.trackSize.toDouble())
        put("trackPanel", c.trackPanel.toDouble())
        put("trackOffsetY", c.trackOffsetY.toDouble())
        put("trackColorHex", c.trackColorHex)
        put("bgMediaEnabled", c.bgMediaEnabled)
        put("bgMediaUri", c.bgMediaUri)
        put("bgMediaVideo", c.bgMediaVideo)
        put("bgMediaWhen", c.bgMediaWhen.name)
        put("bgMediaOpacity", c.bgMediaOpacity.toDouble())
        put("bgMediaZoom", c.bgMediaZoom.toDouble())
        put("bgMediaX", c.bgMediaX.toDouble())
        put("bgMediaY", c.bgMediaY.toDouble())
        put("bgMediaBlur", c.bgMediaBlur.toDouble())
        put("bgMediaBright", c.bgMediaBright.toDouble())
        put("bgMediaContrast", c.bgMediaContrast.toDouble())
        put("bgMediaSat", c.bgMediaSat.toDouble())
        put("bgMediaSpeed", c.bgMediaSpeed.toDouble())
        put("bgMediaMirror", c.bgMediaMirror)
        put("cameraMove", c.cameraMove.name)
        put("cameraAmount", c.cameraAmount.toDouble())
        put("cameraSpeed", c.cameraSpeed.toDouble())
        put("cameraDepth", c.cameraDepth.toDouble())
        put("cameraCutBars", c.cameraCutBars)
        put("cineGrade", c.cineGrade.name)
        put("cineGradeAmount", c.cineGradeAmount.toDouble())
        put("cineBars", c.cineBars.toDouble())
        put("cineBarsOpen", c.cineBarsOpen)
        put("cineStreak", c.cineStreak.toDouble())
        put("cineRamp", c.cineRamp.toDouble())
        put("tintTarget", c.tintTarget.name)
        put("tintHex", c.tintHex)
        put("tintAmount", c.tintAmount.toDouble())
        put("openEnabled", c.openEnabled)
        put("openStyle", c.openStyle.name)
        put("openSeconds", c.openSeconds.toDouble())
        put("openTitle", c.openTitle)
        put("openSubtitle", c.openSubtitle)
        put("openKicker", c.openKicker)
        put("openAccentHex", c.openAccentHex)
        put("openBackdrop", c.openFx.backdrop.name)
        put("openExit", c.openFx.exit.name)
        put("openSize", c.openFx.size.toDouble())
        put("openPlace", c.openFx.place.name)
        put("openLine", c.openFx.line)
        put("subEnabled", c.subEnabled)
        put("subAt", c.subAt.toDouble())
        put("subEvery", c.subEvery.toDouble())
        put("subX", c.subX.toDouble())
        put("subY", c.subY.toDouble())
        put("subSize", c.subSize.toDouble())
        put("subText", c.subText)
        put("subDoneText", c.subDoneText)
        put("subColorHex", c.subColorHex)
        put("subBell", c.subBell)
        put("subCursor", c.subCursor)
        put("fxGrid", c.fxGrid.toDouble())
        put("fxFloaters", c.fxFloaters.toDouble())
        put("fxFloaterSize", c.fxFloaterSize.toDouble())
        put("fxAurora", c.fxAurora.toDouble())
        put("fxOutline", c.fxOutline.toDouble())
        put("fxOutlineWave", c.fxOutlineWave.toDouble())
        put("fxRays", c.fxRays.toDouble())
        put("fxBokeh", c.fxBokeh.toDouble())
        put("extrasColor", c.extrasColor.name)
        put("extrasColorHex", c.extrasColorHex)
        put("extrasSpeed", c.extrasSpeed.toDouble())
        put("extrasReact", c.extrasReact.toDouble())
        put("coverVisible", c.coverVisible)
        put("coverX", c.coverX.toDouble())
        put("coverY", c.coverY.toDouble())
        put("bgMode", c.bgMode.name)
        put("songPlace", c.songPlace.name)
        put("waveLine", c.waveLine.toDouble())
        put("waveLineY", c.waveLineY.toDouble())
        put("waveLineWidth", c.waveLineWidth.toDouble())
        put("waveLineHeight", c.waveLineHeight.toDouble())
    }

    fun read(o: org.json.JSONObject?): CoverStageControls {
        val d = CoverStageControls()
        if (o == null) return d
        fun f(name: String, base: Float) = o.optDouble(name, base.toDouble()).toFloat()
        return CoverStageControls(
            layout = CoverLayout.values().firstOrNull { it.name == o.optString("layout") } ?: d.layout,
            coverSize = f("coverSize", d.coverSize),
            coverFit = f("coverFit", d.coverFit),
            coverRadius = f("coverRadius", d.coverRadius),
            coverShape = CoverShape.values().firstOrNull { it.name == o.optString("coverShape") } ?: d.coverShape,
            vinylSpeed = f("vinylSpeed", d.vinylSpeed),
            vinylLabel = f("vinylLabel", d.vinylLabel),
            vinylScratch = o.optBoolean("vinylScratch", d.vinylScratch),
            shatterEnabled = o.optBoolean("shatterEnabled", d.shatterEnabled),
            shatterPieces = f("shatterPieces", d.shatterPieces),
            shatterForce = f("shatterForce", d.shatterForce),
            shatterTime = f("shatterTime", d.shatterTime),
            coverShadow = f("coverShadow", d.coverShadow),
            coverBorder = f("coverBorder", d.coverBorder),
            coverBorderColor = o.optString("coverBorderColor", d.coverBorderColor),
            coverGlow = f("coverGlow", d.coverGlow),
            coverTilt = f("coverTilt", d.coverTilt),
            bgBlur = f("bgBlur", d.bgBlur),
            bgZoom = f("bgZoom", d.bgZoom),
            bgBrightness = f("bgBrightness", d.bgBrightness),
            bgSaturation = f("bgSaturation", d.bgSaturation),
            bgVignette = f("bgVignette", d.bgVignette),
            beatTarget = CoverBeatTarget.values().firstOrNull { it.name == o.optString("beatTarget") }
                ?: d.beatTarget,
            beatAmount = f("beatAmount", d.beatAmount),
            coverPulse = f("coverPulse", d.coverPulse),
            bgBeatFx = o.optBoolean("bgBeatFx", d.bgBeatFx),
            bgBeatZoom = f("bgBeatZoom", d.bgBeatZoom),
            bgBeatFlash = f("bgBeatFlash", d.bgBeatFlash),
            bgBeatFocus = f("bgBeatFocus", d.bgBeatFocus),
            bgBeatShock = f("bgBeatShock", d.bgBeatShock),
            bgBeatSplit = f("bgBeatSplit", d.bgBeatSplit),
            motionTarget = CoverMotionTarget.values().firstOrNull { it.name == o.optString("motionTarget") }
                ?: d.motionTarget,
            motionAmount = f("motionAmount", d.motionAmount),
            motionSpeed = f("motionSpeed", d.motionSpeed),
            motionRotation = f("motionRotation", d.motionRotation),
            motionStyle = CoverMotionStyle.values().firstOrNull { it.name == o.optString("motionStyle") }
                ?: d.motionStyle,
            shakeTrigger = CoverShakeTrigger.values().firstOrNull { it.name == o.optString("shakeTrigger") }
                ?: d.shakeTrigger,
            shakeStyle = CoverShakeStyle.values().firstOrNull { it.name == o.optString("shakeStyle") }
                ?: d.shakeStyle,
            shakeTarget = CoverShakeTarget.values().firstOrNull { it.name == o.optString("shakeTarget") }
                ?: d.shakeTarget,
            shakeStrength = f("shakeStrength", d.shakeStrength),
            shakeFrequency = f("shakeFrequency", d.shakeFrequency),
            shakeDecay = f("shakeDecay", d.shakeDecay),
            shakeRotation = f("shakeRotation", d.shakeRotation),
            shakeDepth = f("shakeDepth", d.shakeDepth),
            shakeEvery = o.optInt("shakeEvery", d.shakeEvery),
            shakeThreshold = f("shakeThreshold", d.shakeThreshold),
            distortWave = f("distortWave", d.distortWave),
            distortLiquid = f("distortLiquid", d.distortLiquid),
            distortSwirl = f("distortSwirl", d.distortSwirl),
            distortHeat = f("distortHeat", d.distortHeat),
            distortSpeed = f("distortSpeed", d.distortSpeed),
            distortFx = CoverDistortFx(
                ripple = f("distortRipple", d.distortFx.ripple),
                kaleido = f("distortKaleido", d.distortFx.kaleido),
                lens = f("distortLens", d.distortFx.lens),
                slices = f("distortSlices", d.distortFx.slices),
                mirror = CoverMirror.values().firstOrNull { it.name == o.optString("distortMirror") }
                    ?: d.distortFx.mirror,
                kick = f("distortKick", d.distortFx.kick),
            ),
            dropFx = CoverDropFx(
                style = CoverDropStyle.values().firstOrNull { it.name == o.optString("dropStyle") } ?: d.dropFx.style,
                amount = f("dropAmount", d.dropFx.amount),
                buildSec = f("dropBuild", d.dropFx.buildSec),
                keepColor = o.optBoolean("dropColor", d.dropFx.keepColor),
            ),
            editFx = CoverEditFx(
                style = CoverEditStyle.values().firstOrNull { it.name == o.optString("editStyle") } ?: d.editFx.style,
                amount = f("editAmount", d.editFx.amount),
                density = f("editDensity", d.editFx.density),
                onlyDrops = o.optBoolean("editDrops", d.editFx.onlyDrops),
            ),
            player3d = CoverPlayer3dFx(
                tilt = f("p3dTilt", d.player3d.tilt),
                breathe = f("p3dBreathe", d.player3d.breathe),
                refract = f("p3dRefract", d.player3d.refract),
                floor = f("p3dFloor", d.player3d.floor),
                edge = f("p3dEdge", d.player3d.edge),
                trail = o.optBoolean("p3dTrail", d.player3d.trail),
                // 1.64.0: projects saved before have no template size; their old
                // card size becomes it, so the Prévia player keeps the same picture.
                custom = CoverPlayerCustom(
                    redBars = f("playerRedBars", d.player3d.custom.redBars),
                    templateScale = if (o.has("playerTemplateScale"))
                        f("playerTemplateScale", d.player3d.custom.templateScale)
                    else CoverPlayerMath.sizeFactor(f("playerSize", d.playerSize)),
                    // Block 81: badge back visible by default. Projects
                    // saved before the V2 marker (incl. the 1.77 era that
                    // turned it off) reopen with the number on; turning
                    // it off now saves the marker and is respected.
                    badge30 = if (o.has("playerBadge30V2"))
                        o.optBoolean("playerBadge30V2", true) else true,
                    badgeNumber = o.optInt("playerBadgeNumber", 30),
                    badgeSize = o.optDouble("playerBadgeSize", 1.0).toFloat(),
                    badgeColorHex = o.optString("playerBadgeColor", ""),
                    borderLineMode = CoverBorderLineMode.values()
                        .firstOrNull { it.name == o.optString("borderLineMode") }
                        ?: CoverBorderLineMode.INFINITO,
                    syncLabMode = SyncLabMode.values()
                        .firstOrNull { it.name == o.optString("syncLabMode") }
                        ?: SyncLabMode.AVEE_PUNCH,
                ),
            ),
            hookFx = CoverHookFx(
                style = CoverHookStyle.values().firstOrNull { it.name == o.optString("hookStyle") } ?: d.hookFx.style,
                seconds = f("hookSec", d.hookFx.seconds),
                count = CoverCountStyle.values().firstOrNull { it.name == o.optString("hookCount") } ?: d.hookFx.count,
                loop = o.optBoolean("hookLoop", d.hookFx.loop),
            ),
            stageFx = CoverStageFx(
                hyperspace = f("sfxHyper", d.stageFx.hyperspace),
                tunnel = f("sfxTunnel", d.stageFx.tunnel),
                lasers = f("sfxLasers", d.stageFx.lasers),
                warpKick = f("sfxWarpKick", d.stageFx.warpKick),
                warpSpeed = f("sfxWarpSpeed", d.stageFx.warpSpeed),
                soundBadge = o.optBoolean("stkSound", d.stageFx.soundBadge),
                soundText = o.optString("stkSoundText", d.stageFx.soundText),
                soundSec = f("stkSoundSec", d.stageFx.soundSec),
                askEnabled = o.optBoolean("stkAsk", d.stageFx.askEnabled),
                askText = o.optString("stkAskText", d.stageFx.askText),
                askAt = f("stkAskAt", d.stageFx.askAt),
                askEvery = f("stkAskEvery", d.stageFx.askEvery),
                askY = f("stkAskY", d.stageFx.askY),
                stickerColorHex = o.optString("stkColor", d.stageFx.stickerColorHex),
                nowPlaying = o.optBoolean("npOn", d.stageFx.nowPlaying),
                nowNext = o.optBoolean("npNext", d.stageFx.nowNext),
                nowSec = f("npSec", d.stageFx.nowSec),
                nowY = f("npY", d.stageFx.nowY),
                nowLabel = o.optString("npLabel", d.stageFx.nowLabel),
                nextLabel = o.optString("npNextLabel", d.stageFx.nextLabel),
            ),
            fxDust = f("fxDust", d.fxDust),
            fxLightLeak = f("fxLightLeak", d.fxLightLeak),
            fxSheen = f("fxSheen", d.fxSheen),
            fxSheenBeat = o.optBoolean("fxSheenBeat", d.fxSheenBeat),
            fxGrain = f("fxGrain", d.fxGrain),
            fxEcho = f("fxEcho", d.fxEcho),
            fxReflection = f("fxReflection", d.fxReflection),
            fxSpectrum = f("fxSpectrum", d.fxSpectrum),
            fxLayer = CoverFxLayer.values().firstOrNull { it.name == o.optString("fxLayer") } ?: d.fxLayer,
            vhsTracking = f("vhsTracking", d.vhsTracking),
            vhsJitter = f("vhsJitter", d.vhsJitter),
            vhsChroma = f("vhsChroma", d.vhsChroma),
            vhsScanlines = f("vhsScanlines", d.vhsScanlines),
            vhsNoise = f("vhsNoise", d.vhsNoise),
            vhsTape = f("vhsTape", d.vhsTape),
            vhsBeat = f("vhsBeat", d.vhsBeat),
            fxLens = f("fxLens", d.fxLens),
            fxCrt = f("fxCrt", d.fxCrt),
            fxMosaic = f("fxMosaic", d.fxMosaic),
            vhsWarp = f("vhsWarp", d.vhsWarp),
            vhsBars = f("vhsBars", d.vhsBars),
            fxBloom = f("fxBloom", d.fxBloom),
            fxHalftone = f("fxHalftone", d.fxHalftone),
            fxDof = f("fxDof", d.fxDof),
            fxDuotone = f("fxDuotone", d.fxDuotone),
            beatVignette = f("beatVignette", d.beatVignette),
            beatVignetteSmooth = f("beatVignetteSmooth", d.beatVignetteSmooth),
            beatColor = f("beatColor", d.beatColor),
            beatColorMode = CoverBeatColorMode.values().firstOrNull { it.name == o.optString("beatColorMode") }
                ?: d.beatColorMode,
            beatColorHex = o.optString("beatColorHex", d.beatColorHex),
            beatColorSmooth = f("beatColorSmooth", d.beatColorSmooth),
            beatSensitivity = f("beatSensitivity", d.beatSensitivity),
            // Saved before 1.9.0: keep the detected kicks so the video does not change.
            reactMode = CoverReactMode.values().firstOrNull { it.name == o.optString("reactMode") }
                ?: CoverReactMode.EVENTS,
            reactBand = PunchBand.values().firstOrNull { it.name == o.optString("reactBand") } ?: d.reactBand,
            reactHit = f("reactHit", d.reactHit),
            reactRelease = f("reactRelease", d.reactRelease),
            reactGain = f("reactGain", d.reactGain),
            sectionsEnabled = o.optBoolean("sectionsEnabled", d.sectionsEnabled),
            sectionCalm = f("sectionCalm", d.sectionCalm),
            transitionStyle = CoverTransitionStyle.values().firstOrNull { it.name == o.optString("transitionStyle") }
                ?: d.transitionStyle,
            transitionWhen = CoverTransitionWhen.values().firstOrNull { it.name == o.optString("transitionWhen") }
                ?: d.transitionWhen,
            transitionStrength = f("transitionStrength", d.transitionStrength),
            particleStyle = CoverParticleStyle.values().firstOrNull { it.name == o.optString("particleStyle") }
                ?: d.particleStyle,
            particleAmount = f("particleAmount", d.particleAmount),
            particleSize = f("particleSize", d.particleSize),
            particleSpeed = f("particleSpeed", d.particleSpeed),
            particleColor = CoverFxColor.values().firstOrNull { it.name == o.optString("particleColor") }
                ?: d.particleColor,
            particleColorHex = o.optString("particleColorHex", d.particleColorHex),
            ringStyle = CoverRingStyle.values().firstOrNull { it.name == o.optString("ringStyle") } ?: d.ringStyle,
            ringAmount = f("ringAmount", d.ringAmount),
            ringGap = f("ringGap", d.ringGap),
            ringColor = CoverFxColor.values().firstOrNull { it.name == o.optString("ringColor") } ?: d.ringColor,
            ringColorHex = o.optString("ringColorHex", d.ringColorHex),
            ringRainbow = o.optBoolean("ringRainbow", d.ringRainbow),
            ringThickness = f("ringThickness", d.ringThickness),
            ringSpin = f("ringSpin", d.ringSpin),
            logoEnabled = o.optBoolean("logoEnabled", d.logoEnabled),
            logoCorner = CoverCorner.values().firstOrNull { it.name == o.optString("logoCorner") } ?: d.logoCorner,
            logoSize = f("logoSize", d.logoSize),
            logoMargin = f("logoMargin", d.logoMargin),
            logoOffsetX = f("logoOffsetX", d.logoOffsetX),
            logoOffsetY = f("logoOffsetY", d.logoOffsetY),
            logoOpacity = f("logoOpacity", d.logoOpacity),
            logoAnim = CoverLogoAnim.values().firstOrNull { it.name == o.optString("logoAnim") } ?: d.logoAnim,
            logoAnimAmount = f("logoAnimAmount", d.logoAnimAmount),
            songTextEnabled = o.optBoolean("songTextEnabled", false),
            songCorner = CoverCorner.values().firstOrNull { it.name == o.optString("songCorner") } ?: d.songCorner,
            songSize = f("songSize", d.songSize),
            songMargin = f("songMargin", d.songMargin),
            songOffsetX = f("songOffsetX", d.songOffsetX),
            songOffsetY = f("songOffsetY", d.songOffsetY),
            songOpacity = f("songOpacity", d.songOpacity),
            songFx = CoverTextFx.values().firstOrNull { it.name == o.optString("songFx") } ?: d.songFx,
            songTiming = CoverTextTiming.values().firstOrNull { it.name == o.optString("songTiming") }
                ?: d.songTiming,
            songShowSeconds = f("songShowSeconds", d.songShowSeconds),
            songRepeatSeconds = f("songRepeatSeconds", d.songRepeatSeconds),
            songAtSeconds = f("songAtSeconds", d.songAtSeconds),
            // Projects saved before these keys existed keep their look: no
            // signature, no fades, no song name unless the user turns them on.
            authorEnabled = o.optBoolean("authorEnabled", false),
            authorText = o.optString("authorText", d.authorText),
            authorCorner = CoverCorner.values().firstOrNull { it.name == o.optString("authorCorner") } ?: d.authorCorner,
            authorSize = f("authorSize", d.authorSize),
            authorMargin = f("authorMargin", d.authorMargin),
            authorOffsetX = f("authorOffsetX", d.authorOffsetX),
            authorOffsetY = f("authorOffsetY", d.authorOffsetY),
            authorOpacity = f("authorOpacity", d.authorOpacity),
            authorFx = CoverTextFx.values().firstOrNull { it.name == o.optString("authorFx") } ?: d.authorFx,
            introOutro = o.optBoolean("introOutro", false),
            introSeconds = f("introSeconds", d.introSeconds),
            outroSeconds = f("outroSeconds", d.outroSeconds),
            progressBar = o.optBoolean("progressBar", d.progressBar),
            // Projects saved before 1.27.0: the plain line, no timer, no tag.
            progressStyle = CoverProgressStyle.values().firstOrNull { it.name == o.optString("progressStyle") }
                ?: d.progressStyle,
            progressTimer = o.optBoolean("progressTimer", d.progressTimer),
            tagEnabled = o.optBoolean("tagEnabled", d.tagEnabled),
            tagBpm = o.optBoolean("tagBpm", d.tagBpm),
            tagKey = o.optBoolean("tagKey", d.tagKey),
            tagNotation = KeyNotation.values().firstOrNull { it.name == o.optString("tagNotation") } ?: d.tagNotation,
            tagCorner = CoverCorner.values().firstOrNull { it.name == o.optString("tagCorner") } ?: d.tagCorner,
            tagSize = f("tagSize", d.tagSize),
            tagOffsetY = f("tagOffsetY", d.tagOffsetY),
            tagColorHex = o.optString("tagColorHex", d.tagColorHex),
            // Projects saved before 1.13.0 have no player.
            playerStyle = CoverPlayerStyle.values().firstOrNull { it.name == o.optString("playerStyle") }
                ?: d.playerStyle,
            playerSize = f("playerSize", d.playerSize),
            playerY = f("playerY", d.playerY),
            playerBackdrop = o.optBoolean("playerBackdrop", d.playerBackdrop),
            playerAccentHex = o.optString("playerAccentHex", d.playerAccentHex),
            playerGlitch = f("playerGlitch", d.playerGlitch),
            playerMotion = f("playerMotion", d.playerMotion),
            playerControls = o.optBoolean("playerControls", d.playerControls),
            playerIntro = o.optBoolean("playerIntro", d.playerIntro),
            playerBars = o.optBoolean("playerBars", d.playerBars),
            // Projects saved before 1.14.0 have no end screen.
            endEnabled = o.optBoolean("endEnabled", d.endEnabled),
            endSeconds = f("endSeconds", d.endSeconds),
            endLayout = CoverEndLayout.values().firstOrNull { it.name == o.optString("endLayout") }
                ?: d.endLayout,
            endText = o.optString("endText", d.endText),
            endSubText = o.optString("endSubText", d.endSubText),
            endGuides = o.optBoolean("endGuides", d.endGuides),
            endDim = f("endDim", d.endDim),
            endAccentHex = o.optString("endAccentHex", d.endAccentHex),
            trackEnabled = o.optBoolean("trackEnabled", d.trackEnabled),
            trackList = o.optString("trackList", d.trackList),
            trackCorner = CoverCorner.values().firstOrNull { it.name == o.optString("trackCorner") } ?: d.trackCorner,
            trackRows = o.optInt("trackRows", d.trackRows),
            trackSize = f("trackSize", d.trackSize),
            trackPanel = f("trackPanel", d.trackPanel),
            trackOffsetY = f("trackOffsetY", d.trackOffsetY),
            trackColorHex = o.optString("trackColorHex", d.trackColorHex),
            // Projects saved before 1.32.0 have no background media.
            bgMediaEnabled = o.optBoolean("bgMediaEnabled", d.bgMediaEnabled),
            bgMediaUri = o.optString("bgMediaUri", d.bgMediaUri),
            bgMediaVideo = o.optBoolean("bgMediaVideo", d.bgMediaVideo),
            bgMediaWhen = CoverMediaWhen.values().firstOrNull { it.name == o.optString("bgMediaWhen") }
                ?: d.bgMediaWhen,
            bgMediaOpacity = f("bgMediaOpacity", d.bgMediaOpacity),
            bgMediaZoom = f("bgMediaZoom", d.bgMediaZoom),
            bgMediaX = f("bgMediaX", d.bgMediaX),
            bgMediaY = f("bgMediaY", d.bgMediaY),
            bgMediaBlur = f("bgMediaBlur", d.bgMediaBlur),
            bgMediaBright = f("bgMediaBright", d.bgMediaBright),
            bgMediaContrast = f("bgMediaContrast", d.bgMediaContrast),
            bgMediaSat = f("bgMediaSat", d.bgMediaSat),
            bgMediaSpeed = f("bgMediaSpeed", d.bgMediaSpeed),
            bgMediaMirror = o.optBoolean("bgMediaMirror", d.bgMediaMirror),
            // Projects saved before 1.33.0 have no cinema camera.
            cameraMove = CoverCameraMove.values().firstOrNull { it.name == o.optString("cameraMove") } ?: d.cameraMove,
            cameraAmount = f("cameraAmount", d.cameraAmount),
            cameraSpeed = f("cameraSpeed", d.cameraSpeed),
            cameraDepth = f("cameraDepth", d.cameraDepth),
            cameraCutBars = o.optInt("cameraCutBars", d.cameraCutBars),
            // Projects saved before 1.35.0 have no cinema effects.
            cineGrade = CoverGrade.values().firstOrNull { it.name == o.optString("cineGrade") } ?: d.cineGrade,
            cineGradeAmount = f("cineGradeAmount", d.cineGradeAmount),
            cineBars = f("cineBars", d.cineBars),
            cineBarsOpen = o.optBoolean("cineBarsOpen", d.cineBarsOpen),
            cineStreak = f("cineStreak", d.cineStreak),
            cineRamp = f("cineRamp", d.cineRamp),
            // Projects saved before 1.36.0 keep their original colours.
            tintTarget = CoverTintTarget.values().firstOrNull { it.name == o.optString("tintTarget") } ?: d.tintTarget,
            tintHex = o.optString("tintHex", d.tintHex),
            tintAmount = f("tintAmount", d.tintAmount),
            openEnabled = o.optBoolean("openEnabled", d.openEnabled),
            openFx = CoverOpenFx(
                style = CoverOpenStyle.values().firstOrNull { it.name == o.optString("openStyle") } ?: d.openStyle,
                seconds = f("openSeconds", d.openSeconds),
                title = o.optString("openTitle", d.openTitle),
                subtitle = o.optString("openSubtitle", d.openSubtitle),
                kicker = o.optString("openKicker", d.openKicker),
                accentHex = o.optString("openAccentHex", d.openAccentHex),
                backdrop = CoverOpenBackdrop.values().firstOrNull { it.name == o.optString("openBackdrop") }
                    ?: d.openFx.backdrop,
                exit = CoverOpenExit.values().firstOrNull { it.name == o.optString("openExit") } ?: d.openFx.exit,
                size = f("openSize", d.openFx.size),
                place = CoverOpenPlace.values().firstOrNull { it.name == o.optString("openPlace") } ?: d.openFx.place,
                line = o.optBoolean("openLine", d.openFx.line),
            ),
            // Projects saved before 1.26.0 have no subscribe button.
            subEnabled = o.optBoolean("subEnabled", d.subEnabled),
            subAt = f("subAt", d.subAt),
            subEvery = f("subEvery", d.subEvery),
            subX = f("subX", d.subX),
            subY = f("subY", d.subY),
            subSize = f("subSize", d.subSize),
            subText = o.optString("subText", d.subText),
            subDoneText = o.optString("subDoneText", d.subDoneText),
            subColorHex = o.optString("subColorHex", d.subColorHex),
            subBell = o.optBoolean("subBell", d.subBell),
            subCursor = o.optBoolean("subCursor", d.subCursor),
            // Projects saved before 1.18.0 have none of the new effects.
            fxGrid = f("fxGrid", d.fxGrid),
            fxFloaters = f("fxFloaters", d.fxFloaters),
            fxFloaterSize = f("fxFloaterSize", d.fxFloaterSize),
            fxAurora = f("fxAurora", d.fxAurora),
            fxOutline = f("fxOutline", d.fxOutline),
            fxOutlineWave = f("fxOutlineWave", d.fxOutlineWave),
            fxRays = f("fxRays", d.fxRays),
            fxBokeh = f("fxBokeh", d.fxBokeh),
            extrasColor = CoverFxColor.values().firstOrNull { it.name == o.optString("extrasColor") }
                ?: d.extrasColor,
            extrasColorHex = o.optString("extrasColorHex", d.extrasColorHex),
            extrasSpeed = f("extrasSpeed", d.extrasSpeed),
            extrasReact = f("extrasReact", d.extrasReact),
            // Projects saved before 1.19.0: centred, visible cover over the blurred photo.
            coverVisible = o.optBoolean("coverVisible", d.coverVisible),
            coverX = f("coverX", d.coverX),
            coverY = f("coverY", d.coverY),
            bgMode = CoverBgMode.values().firstOrNull { it.name == o.optString("bgMode") } ?: d.bgMode,
            songPlace = CoverTextPlace.values().firstOrNull { it.name == o.optString("songPlace") }
                ?: d.songPlace,
            waveLine = f("waveLine", d.waveLine),
            waveLineY = f("waveLineY", d.waveLineY),
            waveLineWidth = f("waveLineWidth", d.waveLineWidth),
            waveLineHeight = f("waveLineHeight", d.waveLineHeight)
        ).sanitized()
    }
}
