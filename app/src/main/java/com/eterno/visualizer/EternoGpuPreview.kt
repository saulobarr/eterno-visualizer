package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import java.io.File
import java.io.InputStream
import android.net.Uri
import android.graphics.Canvas as BitmapCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLUtils
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.eterno.visualizer.ui.theme.EternoColors
import androidx.compose.ui.res.stringResource
import com.eterno.visualizer.render.GeometryBufferPlanner
import com.eterno.visualizer.render.DeterministicElementNoise
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Eterno GPU Lab: renderer experimental isolado da interface Compose.
 * A API pública do renderer é apenas settings + fluxo de bandas; nenhuma View é acessada da GL thread.
 * O GLSurfaceView hospeda a prévia. A exportação futura terá um host EGL próprio reutilizando o renderer.
 */
@Composable
internal fun EternoGpuPreview(
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    beatSync: BeatSyncBridge,
    modifier: Modifier = Modifier,
    suspendPreview: Boolean = false,
    /** L2.2: repeat this media-time window (ms) instead of following playback; null = normal. */
    loopMs: LongRange? = null,
) {
    val context = LocalContext.current
    val currentLoop by rememberUpdatedState(loopMs)
    val renderer = remember(levelsFlow, beatSync, context) {
        EternoGpuRenderer(levelsFlow, beatSync, context.applicationContext).also { it.thumbnailsEnabled = true }
    }
    val currentSettings by rememberUpdatedState(settings)
    val view = remember(renderer) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            preserveEGLContextOnPause = false
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    LaunchedEffect(view, settings.quality, suspendPreview) {
        if (suspendPreview) {
            // The export opens its own decoder; this one is given back first.
            renderer.releaseMediaDecoder()
            view.onPause()
            return@LaunchedEffect
        }
        view.onResume()
        var lastRequest = 0L
        var loopStartNs = 0L
        var loopKey: LongRange? = null
        while (coroutineContext.isActive) {
            withFrameNanos { now ->
                val loop = currentLoop
                if (loop != loopKey) { loopKey = loop; loopStartNs = now }
                renderer.fixedMediaTimeUs = loop?.let { LyricsTrial.timeAt(it, (now - loopStartNs) / 1_000_000L) * 1000L }
                // Lyrics projects always run at 60 fps (text motion stutters at 30; the scene is light).
                val fps = if (currentSettings.quality == RenderQuality.HIGH || currentSettings.scene == StudioScene.LYRICS) 60 else 30
                val interval = 1_000_000_000L / fps
                if (lastRequest == 0L || now - lastRequest >= interval - 1_000_000L) {
                    lastRequest = now
                    renderer.settings = currentSettings
                    view.requestRender()
                }
            }
        }
    }
    DisposableEffect(view) {
        onDispose {
            renderer.fixedMediaTimeUs = null
            // 1.32.0: the background video's decoder is not kept while the editor is closed.
            renderer.releaseMediaDecoder()
            view.onPause()
        }
    }
    Box(modifier) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        val vizMessage by renderer.vizDiagnostics.collectAsState()
        if (settings.scene == StudioScene.REFERENCE &&
            settings.nativeVizPreviewEnabled && vizMessage.isNotBlank()) {
            Text(
                text = vizMessage,
                color = Color(0xFFFFC8A7),
                fontSize = 9.sp,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(10.dp)
                    .background(Color(0xDD0B111C), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            )
        }
        if (settings.showPerformanceHud) {
            val stats by renderer.stats.collectAsState()
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    .background(Color(0xCC0C1420), RoundedCornerShape(8.dp)).padding(9.dp)
            ) {
                Text("Prévia · ${stats.fps} FPS", color = EternoColors.Success, fontSize = 10.sp)
                Text("Quadro p50/p95: ${stats.frameP50Ms}/${stats.frameP95Ms} ms · travadas ${stats.janks} · heap ${stats.heapMb} MB",
                    color = EternoColors.Success, fontSize = 10.sp)
                Text("CPU draw p50/p95/p99: ${stats.cpuP50Ms}/${stats.cpuP95Ms}/${stats.cpuP99Ms} ms",
                    color = Color.White, fontSize = 9.sp)
                val cost = EffectCostMeter.result
                if (cost.isNotEmpty()) Text("Custo por efeito: $cost", color = Color(0xFFFFD48A), fontSize = 9.sp)
                Text("Bloom: ${if (stats.bloom) "ON" else "OFF"}", color = Color.White, fontSize = 9.sp)
                if (stats.geometryDrops > 0L) {
                    Text(stringResource(R.string.studio_geometry_drops, stats.geometryDrops),
                        color = Color(0xFFFFC8A7), fontSize = 9.sp)
                }
                if (stats.postEffectFailures > 0L) {
                    Text(stringResource(R.string.studio_effect_failures, stats.postEffectFailures),
                        color = Color(0xFFFFC8A7), fontSize = 9.sp)
                }
            }
        }
    }
}

internal data class EternoRenderStats(
    val fps: Int = 0,
    val cpuP50Ms: String = "–",
    val cpuP95Ms: String = "–",
    val cpuP99Ms: String = "–",
    val bloom: Boolean = false,
    val geometryDrops: Long = 0L,
    val postEffectFailures: Long = 0L,
    /** Real time between frames (includes GPU and vsync), Fase 0.5 baseline. */
    val frameP50Ms: String = "–",
    val frameP95Ms: String = "–",
    val janks: Int = 0,
    val heapMb: Int = 0
)

internal class EternoGpuRenderer(
    private val levelsFlow: StateFlow<List<Float>>,
    private val beatSync: BeatSyncBridge,
    private val appContext: Context? = null
) : GLSurfaceView.Renderer {
    /** Only the on-screen preview captures project thumbnails. */
    @Volatile var thumbnailsEnabled = false
    private val beatFrame = BeatSyncFrame()
    private val spectrumFrame = FloatArray(64)
    private val spectrumHistory20 = FloatArray(64)
    private val spectrumHistory45 = FloatArray(64)
    private val spectrumList: List<Float> = spectrumFrame.asList()
    private val auraAudio = AuraAudioFeatures()
    private val auraSpectrumBytes = ByteBuffer.allocateDirect(64)
    private var auraSpectrumTexture = 0
    private var auraProgram = 0
    private var paredaoProgram = 0
    private var turboDashProgram = 0
    private var laserCageProgram = 0
    private var spectrumRingProgram = 0
    private var kaleidoProgram = 0
    private val kaleidoText = CoverPlayerText(appContext, 6)
    private var spectrumPrevTexture = 0
    // Etapa 2: this frame's Paredão section weights, for the composite POST
    // (bloom/RGB split/grain dosed by section). Set in drawParedao, read by
    // the composite later in the same frame; never carried across frames.
    private var paredaoBuildW = 0f
    private var paredaoDropW = 0f
    private var crimsonProgram = 0
    private var felineProgram = 0
    private var felineMaskProgram = 0
    private var phonkMaskProgram = 0
    private var felineComposeProgram = 0
    // Feline Reborn (636): own mask + compose, sharing Feline's blurred halo,
    // atmosphere and beat post passes.
    private var rebornMaskProgram = 0
    private var rebornComposeProgram = 0
    private var rebornAtmosProgram = 0
    private var cyberMaskProgram = 0
    private var cyberComposeProgram = 0
    private var rebornFxProgram = 0
    private var felinePostProgram = 0
    private var sparkProgram = 0
    private var generativeWorldProgram = 0
    // Cover Stage (1.1.0): one pass over the cover texture, then the shared POST.
    private var coverStageProgram = 0
    private var coverBlurProgram = 0
    private var coverBlur: GpuTarget? = null
    /** 1.32.0: the creator's background image or video, and its pre-blurred copy. */
    private val coverMedia = CoverMediaLayer(appContext)
    private var coverMediaBlur: GpuTarget? = null
    private val coverMediaSize = IntArray(2)
    /** Empty VAO for the attribute-less full-screen passes (lesson 0.6). */
    private var coverVao = 0
    private val coverFbo = IntArray(1)
    private val coverViewport = IntArray(4)
    private var coverRaw: CoverStageControls? = null
    private var coverClean = CoverStageControls()
    private var coverBorder = androidx.compose.ui.graphics.Color.White
    private var coverFxPlan = CoverFx.Plan(CoverStageControls())
    private val coverFxDrives = FloatArray(CoverFx.DRIVES)
    private val coverVhs = FloatArray(3)
    private val coverBeatRgb = FloatArray(4)
    private val coverBeatCustom = FloatArray(3)
    private val coverSection = FloatArray(CoverSectionFx.SIZE)
    private val NO_DROPS = LongArray(0)
    // Particles and ring (1.7.0).
    private var coverParticleProgram = 0
    // Cover shatter on the drop (1.29.0): its own program and an empty VAO (positions from gl_VertexID).
    private var coverShatterProgram = 0
    private var coverShatterVao = 0
    private val coverShatterState = FloatArray(3)
    private var coverShatterOn = false
    private var coverPlayerProgram = 0
    private val coverPlayerText = CoverPlayerText(appContext, 6)
    private val coverPlayerTape = FloatArray(CoverPlayerMath.TAPE_BARS)
    private val coverPlayerAccent = FloatArray(3)
    private var coverPlayerAccentHex = ""
    // YouTube end screen (1.14.0): its own text atlas on unit 7, after the stage is done.
    private var coverEndProgram = 0
    // Track list (1.31.0): parsed once per text change, atlas rebuilt once per track at most.
    private var coverTrackProgram = 0
    private val coverTrackText = CoverTrackText(appContext, 7)
    private var coverTrackSrc: String? = null
    private var coverTracks: List<CoverTrackList.Track> = emptyList()
    private val coverTrackState = FloatArray(CoverTrackList.STATE_SIZE)
    private val coverTrackBox = FloatArray(4)
    private val coverTrackAccent = FloatArray(3)
    private var coverTrackColorHex = ""
    // Opening title card (1.30.0).
    private var coverOpenProgram = 0
    private val coverOpenText = CoverPlayerText(appContext, 7)
    private val coverOpenState = FloatArray(CoverOpening.STATE_SIZE)
    private val coverOpenLayout = FloatArray(8)
    private val coverOpenAccent = FloatArray(3)
    private var coverOpenAccentHex = ""
    private val coverEndText = CoverPlayerText(appContext, 7)
    private val coverEndFade = FloatArray(4)
    private val coverEndLayout = FloatArray(16)
    private val coverEndAccent = FloatArray(3)
    private var coverEndAccentHex = ""
    private var coverSubProgram = 0
    private val coverSubText = CoverPlayerText(appContext, 7)
    private val coverSubState = FloatArray(8)
    /** 1.49.0 engagement stickers: atlas (row 0 sound text, row 1 question), state, colour. */
    private val coverStickerText = CoverPlayerText(appContext, 7)
    private val coverStickerState = FloatArray(CoverStickers.STATE_SIZE)
    private val coverStickerColor = FloatArray(3)
    private var coverStickerColorHex = ""
    private var coverStickerProgram = 0
    private val coverStickerRect = IntArray(4)
    // 1.51.0 "Agora tocando / A seguir" toast.
    private val coverNowText = CoverPlayerText(appContext, 7)
    private val coverNowState = FloatArray(CoverNowPlaying.STATE_SIZE)
    private val coverNowBox = FloatArray(5)
    private val coverNowRowA = FloatArray(3)
    private val coverNowRect = IntArray(4)
    private val coverNowColor = FloatArray(3)
    private var coverNowColorHex = ""
    private var coverNowProgram = 0
    private var coverNowSrc: String? = null
    private var coverNowTracks: List<CoverTrackList.Track> = emptyList()
    private var coverNowSplitTrack = -1
    private var coverNowTitle = ""
    private var coverNowArtist = ""
    private val coverSubRect = IntArray(4)
    private var coverTagsProgram = 0
    private val coverTagsText = CoverPlayerText(appContext, 7)
    private val coverTagColor = FloatArray(3)
    private var coverTagColorHex = ""
    private val coverTagCenter = FloatArray(2)
    private var coverPulse = 0f
    private val coverClockA = FloatArray(4)
    private val coverClockB = FloatArray(4)
    // Tag text cache: rebuilt only when what it shows changes (no per-frame strings).
    private var coverTagLabel = ""
    private var coverTagKeyState = Long.MIN_VALUE
    private val coverSubColor = FloatArray(3)
    private var coverSubColorHex = ""
    private val coverPartAge = FloatArray(SparkBursts.MAX_BURSTS)
    private val coverPartStrength = FloatArray(SparkBursts.MAX_BURSTS)
    private val coverPartSeed = FloatArray(SparkBursts.MAX_BURSTS)
    private val coverPartRgb = FloatArray(4)
    private val coverRingRgb = FloatArray(4)
    private val coverPartCustom = FloatArray(3)
    private val coverRingCustom = FloatArray(3)
    // Channel logo (1.8.0).
    private val coverLogo = CoverLogoTexture(appContext)
    /** Second centre image of the Spectrum two-logo centre (block 73). */
    private val coverLogo2 = CoverLogoTexture(appContext)
    private val coverLogoFx = FloatArray(CoverLogo.SIZE)
    private val coverLogoRect = FloatArray(4)
    private val coverSongText = CoverTextTexture(appContext, 6)
    private val coverAuthorText = CoverTextTexture(appContext, 7)
    private val coverRects = FloatArray(8)
    private val coverArt = CoverArtTexture(appContext)
    /**
     * Export pins the song cover it started with, so changing songs in the app (or a
     * batch item) can never swap the cover in the middle of an MP4. Null = live store.
     */
    @Volatile var albumArtPin: AlbumArtStore.Snapshot? = null
    private val coverBeat = FloatArray(2)
    private val coverBgMotion = FloatArray(3)
    private val coverMotion = FloatArray(5)
    private val coverShake = FloatArray(CoverShake.SIZE)
    private val coverShakeScratch = FloatArray(CoverShake.SCRATCH)
    private var coverShakeHits = CoverShakeHits.EMPTY
    /** 1.33.0: cinema camera output and its cut list (rebuilt when the analysis or bars change). */
    private val coverCamera = FloatArray(CoverCamera.SIZE)
    private val coverCameraScratch = FloatArray(1)
    private var coverCameraCuts = CoverCameraCuts.EMPTY
    private var coverCameraBus: MusicEventBus? = null
    private var coverCineBar = 0f
    // 1.40.0 drop director: state at this media time, the style's colour and the flash pass.
    private val coverDrop = FloatArray(CoverDrop.STATE_SIZE)
    private val coverDropRgb = FloatArray(3)
    private var coverFlashProgram = 0
    // 1.43.0 hook, countdown and loop: camera values and the overlay pass.
    private val coverHook = FloatArray(CoverHook.STATE_SIZE)
    private var coverHookAccent = 0xFF3D7A
    private val coverHookViewport = IntArray(4)
    private var coverHookProgram = 0
    // 1.42.0 Player 3D: tilt/breath, and the frame under the card copied for the glass lens.
    private val coverP3d = FloatArray(CoverPlayer3d.STATE_SIZE)
    private val coverRingBox = FloatArray(CoverPlayerMath.BOX_SIZE)
    /** 1.47.0: this frame's screen effects ([CoverScreenFx] layout) and whether they run after the card. */
    private val coverScreenFx = FloatArray(CoverScreenFx.SIZE)
    private var coverScreenFxOver = false
    private var coverScreenFxProgram = 0
    private var coverScreenFxCopy = 0
    private var coverScreenFxCopyW = 0
    private var coverScreenFxCopyH = 0
    private val coverInvalidate = IntArray(1)
    /** 1.48.0: the travel backgrounds' journey, rebuilt when the analysis changes. */
    private var coverWarp = CoverWarp.EMPTY
    private var coverWarpBus: MusicEventBus? = null
    private val coverLaserBeams = FloatArray(CoverLasers.BEAMS * 4)
    private var coverSceneCopy = 0
    private var coverSceneCopyW = 0
    private var coverSceneCopyH = 0
    // 1.36.0: colour change and the forward-only light pass.
    private val coverTintRgb = FloatArray(3)
    private val coverTintWhere = FloatArray(2)
    private var coverSheenBus: MusicEventBus? = null
    private var coverSheen = CoverSheenTrack.EMPTY
    private var coverCameraBars = -1
    private var coverShakeBus: MusicEventBus? = null
    // 1.41.0 beat edit: the cut plan is rebuilt only when the analysis or the setting changes.
    private var coverEditBus: MusicEventBus? = null
    private var coverEditSections: SectionMap? = null
    private var coverEditFxKey: CoverEditFx? = null
    private var coverEditPlan = CoverEditPlan.EMPTY
    private val coverEdit = FloatArray(CoverEdit.STATE_SIZE)
    private var coverShakeTrigger = CoverShakeTrigger.OFF
    private var coverShakeThreshold = -1f
    private var coverShakeEvery = 0
    // Block 84: shake source cache (direct-signal attacks follow Reação ao beat).
    private var coverShakeSignal: PunchSignal? = null
    private var coverShakeKey = ""
    private val coverCrop = FloatArray(2)
    private val postCamera = FloatArray(PostCamera.SIZE)
    private val cinemaParams = FloatArray(CinemaEngine.SIZE)
    private val audioBands4 = FloatArray(AudioBandSplitter.SIZE)
    // P0 organic ears: pose per layer (CPU, once per frame) and GL upload buffers.
    private val organicEars = FloatArray(OrganicEars.SIZE)
    private val earA = FloatArray(OrganicEars.LAYERS * 4)
    private val earB = FloatArray(OrganicEars.LAYERS * 2)
    private val liveKickAge = FloatArray(1)
    private val liveKickStrength = FloatArray(1)
    private var beatOfflineReady = false
    private val sparkAge = FloatArray(SparkBursts.MAX_BURSTS)
    private val sparkStrength = FloatArray(SparkBursts.MAX_BURSTS)
    private val sparkSeed = FloatArray(SparkBursts.MAX_BURSTS)
    private var felineAtmosProgram = 0
    private var felineAtmos: GpuTarget? = null
    private var felineGlowWideA: GpuTarget? = null
    private var felineGlowWideB: GpuTarget? = null
    private var felineMask: GpuTarget? = null
    private var felineGlowA: GpuTarget? = null
    private var felineGlowB: GpuTarget? = null
    private var felineCompose: GpuTarget? = null
    private var rebornFx: GpuTarget? = null
    private var felineLowTexture = 0
    private val felineLowHist = FloatArray(LOW_FRAME)
    private val felineLowBytes: java.nio.ByteBuffer =
        java.nio.ByteBuffer.allocateDirect(LOW_FRAME).order(java.nio.ByteOrder.nativeOrder())
    private var felineBackgroundTexture = 0
    private var cachedFelineBackgroundUri = ""
    private var referenceProgram = 0
    private var referenceWaveTexture = 0
    private var referenceNameTexture = 0
    private var cachedReferenceNameUri = ""
    private var cachedReferenceSceneKey = ""
    private var cachedReferenceDescriptor = AveeVizRuntimeDescriptor()
    private var vizNativeExecutor: AveeGlesCompositionRunner? = null
    private var crimsonTitleTexture = 0
    private var crimsonLogoTexture = 0
    private var crimsonTimeTexture = 0
    private var songCardTexture = 0
    private var cachedSongCard = ""
    private var cachedCrimsonTitle = ""
    private var cachedCrimsonLogoUri = ""
    private var cachedCrimsonTime = ""
    @Volatile var settings: VisualizerSettings = VisualizerSettings()
    /** EGL/export host may request an exact media timestamp; null resumes live preview. */
    @Volatile var fixedMediaTimeUs: Long? = null
    /** 1.43.0: first and last frame time of the exported window (hook and loop); null = whole track. */
    @Volatile var hookWindowUs: LongArray? = null
    /**
     * 1.32.0: an export or a thumbnail waits for each exact background-video frame.
     * The live preview (also when it pins the time for the lyrics trial) never does.
     */
    @Volatile var strictMedia = false
    /** Why an export could not read its background media, or null. */
    val mediaFailure: String? get() = coverMedia.strictFailure
    /**
     * Automatic light mode for the live preview only. When the phone cannot hold
     * the target frame rate for a few seconds, the preview steps down one quality
     * level (smaller FBO, cheaper Feline/Phonk passes). Export never uses it.
     */
    @Volatile var autoLiteLevel = 0
        private set
    private var lowFpsSeconds = 0
    private var autoLiteKey = ""
    private var previewTargetFps = 30
    private var felineLite = false
    /** Cover Stage with a Shorts player: stage size / frame size in the preview (1.17.0). */
    private var coverStageRatio = 1f
    /** Stage target height / 1080: keeps the neon grid look in frame units (preview = MP4). */
    private var coverStageGridPx = 1f
    /** ECO in effect for this frame (the auto-lite quality in the preview, the project's in an export). */
    private var coverStageEco = false
    // Efeitos 2.0 (1.18.0): colour (rgb + cover flag) and drive (time, kick, bass) of the frame.
    private val coverExtraRgb = FloatArray(4)
    private val coverExtraDrive = FloatArray(3)
    private var coverFrontProgram = 0
    /** Rain is integrated (never t * speed): changing speed can't run it backwards. */
    private val rain = RainMotion()

    val stats = MutableStateFlow(EternoRenderStats())
    val vizDiagnostics = MutableStateFlow("")
    private val engine = SpectrumEngine()
    private val geometry = GpuGeometry()
    private val studioBoxPoints = FloatArray(16)
    private val studioTextTextures = mutableMapOf<String, Int>()
    private val studioImageLayer = StudioImageLayer(appContext)
    private val lyricsRenderer = LyricsRenderer(appContext)
    /** Uniform locations of this renderer's own programs (it never deletes one; cleared with the context). */
    private val uniforms = GlUniformCache()
    private val identityTransition = StudioIdentityTransition()
    private val identityFrame = StudioTransitionClock.Frame()
    private val studioTint = FloatArray(3)
    private var geometryDrops: Long = 0L
    private var width = 1
    private var height = 1
    // Block 80: continuous template camera. Size/position move the
    // scene camera (field of view), never cut the finished picture
    // out and paint a margin over it. Set once per frame.
    private var camScale = 1f
    private var camOffX = 0f
    private var camOffY = 0f
    private fun applyCam(program: Int) {
        if (program <= 0) return
        uniform1f(program, "uCamScale", camScale)
        uniform2f(program, "uCamOffset", camOffX, camOffY)
    }
    private fun identityCam(program: Int) {
        if (program <= 0) return
        uniform1f(program, "uCamScale", 1f)
        uniform2f(program, "uCamOffset", 0f, 0f)
    }
    private var sceneProgram = 0
    private var chromeProgram = 0
    private var elementsProgram = 0
    private var logoTexture = 0
    private var cachedLogoTitle = ""
    private var barsProgram = 0
    private var titleProgram = 0
    private var timerFxProgram = 0
    private var blurProgram = 0
    private var compositeProgram = 0
    private var vbo = 0
    private var vao = 0
    private var scene: GpuTarget? = null
    private var bloomA: GpuTarget? = null
    private var bloomB: GpuTarget? = null
    private var postScratch: GpuTarget? = null
    private val postProcessor = StudioPostEffects()
    private var postEffectFailures = 0L
    private var buffer: FloatBuffer = ByteBuffer.allocateDirect(100_000 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var lastFrameNs = 0L
    private var frameIntervalMs = 16.7f
    private var statsStartNs = 0L
    private var frameCounter = 0
    private val drawTimes = FloatArray(180)
    private var drawCount = 0
    private var lastScale = -1f
    private var lastTargetProfile = ""
    /**
     * 1.61.0 studio-entry guard: the first renderer failure is recorded to the
     * diagnostic file and every later frame is the black fallback, instead of
     * the process dying with no message when a studio opens. A new surface
     * (new GL context) clears it and tries again.
     */
    @Volatile private var renderFailure: String? = null
    private var frameStage = "início"

    private var mediaTimeMs = 0L
    /** The same media time in microseconds (1.32.0: a video frame needs the exact time). */
    private var mediaTimeUs = 0L
    /** One lambda for the lyrics' beat clock (no allocation per frame). */
    private val lyricClockFor: (Float) -> LyricBeatClock = { threshold -> beatSync.lyricClock(threshold) }

    /** Links a base program; a driver refusal leaves it 0 and is recorded, never fatal. */
    private fun linkBase(name: String, vs: String, fs: String): Int =
        runCatching { link(vs, fs) }.onFailure {
            EternoDiagnostics.record(appContext, "link:$name", settings.scene.name, it)
        }.getOrDefault(0)

    /** The black frame shown after a guarded failure; itself failure-proof. */
    private fun drawBlackFallback() {
        runCatching {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glUseProgram(0)
            GLES30.glBindVertexArray(0)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
    }

    private fun guardRenderer(stage: String, block: () -> Unit) {
        if (renderFailure != null) {
            drawBlackFallback()
            return
        }
        try {
            block()
        } catch (error: Throwable) {
            renderFailure = stage
            EternoDiagnostics.record(appContext, stage, settings.scene.name, error,
                "etapa do quadro: $frameStage")
            drawBlackFallback()
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        renderFailure = null
        frameStage = "onSurfaceCreated"
        guardRenderer("onSurfaceCreated") { onSurfaceCreatedInner() }
    }

    private fun onSurfaceCreatedInner() {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        sceneProgram = linkBase("BACKGROUND_FS", FULLSCREEN_VS, BACKGROUND_FS)
        chromeProgram = linkBase("CHROME_FS", FULLSCREEN_VS, CHROME_FS)
        elementsProgram = linkBase("ELEMENTAL_FS", FULLSCREEN_VS, ELEMENTAL_FS)
        // New Signature shader is compiled on first use: legacy scenes are immune
        // to unsupported driver syntax and remain safe on older devices.
        auraProgram = 0
        paredaoProgram = 0
        turboDashProgram = 0
        laserCageProgram = 0
        spectrumRingProgram = 0
        kaleidoProgram = 0
        kaleidoText.resetContext()
        spectrumPrevTexture = 0
        crimsonProgram = 0
        felineProgram = 0
        rebornMaskProgram = 0
        rebornComposeProgram = 0
        rebornAtmosProgram = 0
        cyberMaskProgram = 0
        cyberComposeProgram = 0
        generativeWorldProgram = 0
        coverStageProgram = 0
        coverBlurProgram = 0
        coverParticleProgram = 0
        coverFlashProgram = 0
        coverHookProgram = 0
        coverSceneCopy = 0; coverSceneCopyW = 0; coverSceneCopyH = 0
        coverScreenFxProgram = 0
        coverScreenFxCopy = 0; coverScreenFxCopyW = 0; coverScreenFxCopyH = 0
        coverShatterProgram = 0
        coverShatterVao = 0
        coverPlayerProgram = 0
        coverFrontProgram = 0
        coverPlayerText.resetContext()
        coverEndProgram = 0
        coverEndText.resetContext()
        coverOpenProgram = 0
        coverOpenText.resetContext()
        coverTrackProgram = 0
        coverTrackText.resetContext()
        coverTrackColorHex = ""
        coverOpenAccentHex = ""
        coverEndAccentHex = ""
        coverSubProgram = 0
        coverSubText.resetContext()
        coverStickerText.resetContext()
        coverStickerProgram = 0
        coverNowText.resetContext()
        coverNowProgram = 0
        coverTagsProgram = 0
        coverTagsText.resetContext()
        coverTagColorHex = ""
        coverTagKeyState = Long.MIN_VALUE
        coverSubColorHex = ""
        coverBlur = null
        coverMediaBlur = null
        coverMedia.resetContext()
        coverVao = 0
        coverArt.resetContext()
        coverSongText.resetContext()
        coverAuthorText.resetContext()
        coverLogo.resetContext()
        coverLogo2.resetContext()
        rebornFxProgram = 0
        felineLowTexture = 0
        // GL objects died with the old context; just forget them.
        felineMask = null
        felineGlowA = null
        felineGlowB = null
        felineCompose = null
        rebornFx = null
        felineAtmos = null
        felineAtmosProgram = 0
        felineGlowWideA = null
        felineGlowWideB = null
        felineBackgroundTexture = 0
        cachedFelineBackgroundUri = ""
        referenceProgram = 0
        referenceWaveTexture = 0
        referenceNameTexture = 0
        cachedReferenceNameUri = ""
        cachedReferenceSceneKey = ""
        cachedReferenceDescriptor = AveeVizRuntimeDescriptor()
        vizNativeExecutor?.resetContext()
        auraSpectrumTexture = 0
        crimsonTitleTexture = 0
        crimsonLogoTexture = 0
        crimsonTimeTexture = 0
        songCardTexture = 0
        cachedSongCard = ""
        cachedCrimsonTitle = ""
        cachedCrimsonLogoUri = ""
        cachedCrimsonTime = ""
        logoTexture = createChromeLogo(settings.centerText)
        studioTextTextures.clear()
        studioImageLayer.resetContext()
        identityTransition.resetContext()
        cachedLogoTitle = settings.centerText
        barsProgram = linkBase("BARS_FS", BARS_VS, BARS_FS)
        titleProgram = linkBase("TITLE_FS", FULLSCREEN_VS, TITLE_FS)
        // 0.9.22.0: timer effects; if the driver refuses it, the classic timer is used.
        timerFxProgram = linkBase("TIMER_FX_FS", FULLSCREEN_VS, TIMER_FX_FS)
        blurProgram = linkBase("BLUR_FS", FULLSCREEN_VS, BLUR_FS)
        compositeProgram = linkBase("COMPOSITE_FS", FULLSCREEN_VS, COMPOSITE_FS)
        val ids = IntArray(1)
        GLES30.glGenVertexArrays(1, ids, 0)
        vao = ids[0]
        GLES30.glBindVertexArray(vao)
        GLES30.glGenBuffers(1, ids, 0)
        vbo = ids[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 100_000 * 4, null, GLES30.GL_STREAM_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 6 * 4, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 6 * 4, 2 * 4)
        GLES30.glBindVertexArray(0)
        // O contexto EGL pode ter sido recriado; não reutilizar IDs de texturas antigos.
        scene = null; bloomA = null; bloomB = null; postScratch = null; lastScale = -1f
        postProcessor.resetContext()
        postEffectFailures = 0L
        geometryDrops = 0L
        studioTextTextures.clear()
        studioImageLayer.resetContext()
        identityTransition.resetContext()
        lastTargetProfile = ""
        lastFrameNs = 0L
        ProjectThumbnails.resetContext()
        lyricsRenderer.reset()
        uniforms.clear()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        lastScale = -1f
        lastTargetProfile = ""
    }

    override fun onDrawFrame(gl: GL10?) {
        frameStage = "preparação"
        guardRenderer("onDrawFrame") { onDrawFrameInner() }
    }

    private fun onDrawFrameInner() {
        val started = System.nanoTime()
        var s = settings
        if (s.centerText != cachedLogoTitle) {
            if (logoTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(logoTexture), 0)
            logoTexture = createChromeLogo(s.centerText)
            cachedLogoTitle = s.centerText
        }
        val feline = s.scene == StudioScene.FELINE || s.scene == StudioScene.PHONK_PULSE ||
            s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR ||
            s.scene == StudioScene.GENERATIVE_WORLD || s.scene == StudioScene.COVER_STAGE
        val coverStage = s.scene == StudioScene.COVER_STAGE
        if (s.scene == StudioScene.CRIMSON || s.scene == StudioScene.REFERENCE ||
            feline || s.isSpectrumRing || s.templateId.isNotBlank()) {
            if (crimsonTitleTexture == 0 || s.centerText != cachedCrimsonTitle) {
                if (crimsonTitleTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(crimsonTitleTexture), 0)
                crimsonTitleTexture = createCrimsonTitle(s.centerText)
                cachedCrimsonTitle = s.centerText
            }
            // Cover Stage draws its logo through CoverLogoTexture: no second copy on the GPU.
            if (!coverStage && s.centerLogoUri != cachedCrimsonLogoUri) {
                if (crimsonLogoTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(crimsonLogoTexture), 0)
                crimsonLogoTexture = createImportedCrimsonLogo(s.centerLogoUri)
                cachedCrimsonLogoUri = s.centerLogoUri
            }
            if ((s.scene == StudioScene.REFERENCE || feline || s.isSpectrumRing) &&
                s.profileNameImageUri != cachedReferenceNameUri) {
                if (referenceNameTexture != 0) GLES30.glDeleteTextures(1,
                    intArrayOf(referenceNameTexture), 0)
                referenceNameTexture = createImportedCrimsonLogo(s.profileNameImageUri)
                cachedReferenceNameUri = s.profileNameImageUri
            }
            // Cover Stage reads its image through CoverArtTexture, not this texture.
            if (feline && !coverStage && s.backgroundImageUri != cachedFelineBackgroundUri) {
                if (felineBackgroundTexture != 0) GLES30.glDeleteTextures(1,
                    intArrayOf(felineBackgroundTexture), 0)
                felineBackgroundTexture = createFelineBackground(s.backgroundImageUri)
                cachedFelineBackgroundUri = s.backgroundImageUri
            }
        }
        val dt = if (lastFrameNs == 0L) 1f / 30f
            else ((started - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = started
        // Preview: follow the real refresh (60/90/120 Hz, or a slow GPU) for the display lead.
        if (fixedMediaTimeUs == null && dt in .004f..0.049f) {
            frameIntervalMs += (dt * 1000f - frameIntervalMs) * .05f
            beatSync.displayLeadUs = if (AveeSyncTest.enabled) 0L
                else BeatSyncBridge.displayLeadUs(frameIntervalMs)
        }
        // Both live preview and the future EGL encoder use media-time FFT and effects.
        // fixedMediaTimeUs is the hook for an offscreen host to render any frame order.
        val requestedUs = fixedMediaTimeUs
        // 1.16.0: the analysis drives the picture whenever it is ready, as in the MP4 (the
        // export always rendered with it); the old "Kick independente" switch only changed
        // the preview, so preview and MP4 reacted differently (live FFT vs PCM timeline).
        val offlineReady = if (requestedUs != null) {
            // Export: the output-latency calibration is for the listener's headphones
            // during preview only; a rendered file must never be shifted by it (577).
            beatSync.sampleAt(requestedUs, s.beatSyncSensitivity, 0,
                beatFrame, s.beatSyncStrictness)
        } else {
            beatSync.sample(s.beatSyncSensitivity, if (AveeSyncTest.enabled) 0 else s.beatSyncOffsetMs,
                beatFrame, s.beatSyncStrictness)
        }
        beatOfflineReady = offlineReady
        // One media time per frame. Without analysis the preview follows the player,
        // and an export follows its requested time. Only an empty editor runs free.
        val frameUs = PlaybackClock.frameUs(
            if (offlineReady) beatFrame.mediaTimeUs else PlaybackClock.NO_TIME,
            requestedUs ?: PlaybackClock.NO_TIME,
            if (offlineReady || requestedUs != null) PlaybackClock.NO_TIME
            else beatSync.playbackUs(if (AveeSyncTest.enabled) 0 else s.beatSyncOffsetMs))
        if (offlineReady) {
            beatSync.sampleSpectrum(beatFrame.mediaTimeUs, spectrumFrame)
            beatSync.sampleSpectrum((beatFrame.mediaTimeUs - 20_000L).coerceAtLeast(0L), spectrumHistory20)
            beatSync.sampleSpectrum((beatFrame.mediaTimeUs - 45_000L).coerceAtLeast(0L), spectrumHistory45)
            if (!AveeSyncTest.enabled) SpectrumTimeEnvelope.blend(spectrumFrame, spectrumHistory20, spectrumHistory45)
            engine.updateFromTimeline(spectrumList, s, beatFrame.mediaTimeUs)
            engine.applyBeatSync(beatFrame, s.beatSyncImpact, s.spectrumPunch)
            if (AveeSyncTest.enabled) {
                val sig = beatSync.punch()
                val drive = if (sig?.available == true)
                    CoverReact.drive(s.cover.sanitized(), sig, beatFrame.mediaTimeUs, 0f)
                else beatFrame.beat
                engine.applyAveeDrive(drive, s.spectrumPunch)
            }
        } else {
            // Legacy Visualizer is a nondeterministic compatibility fallback only.
            engine.update(levelsFlow.value, s, dt, frameUs)
        }
        if (s.scene == StudioScene.AURA || s.scene == StudioScene.CRIMSON ||
            s.scene == StudioScene.REFERENCE || s.scene == StudioScene.PAREDAO ||
            s.isSignatureStage || s.isSpectrumRing || s.isKaleidoPlayer || feline) {
            // The PCM timeline is canonical; only use live FFT when it is unavailable.
            if (!offlineReady) {
                val live = levelsFlow.value
                for (i in 0 until 64) spectrumFrame[i] = live.getOrElse(i) { 0f }
            }
            AuraFeatureSampler.sample(spectrumFrame, auraAudio)
        }
        mediaTimeMs = if (frameUs != PlaybackClock.NO_TIME) frameUs / 1000L else (engine.time * 1000f).toLong()
        mediaTimeUs = if (frameUs != PlaybackClock.NO_TIME) frameUs else mediaTimeMs * 1000L
        coverPulse = 0f // set again by the stage pass of this frame; never carried over
        // Etapa 1: animated parameters at this frame's media time (same in preview and export).
        s = s.atTime(mediaTimeMs)
        s.templateFrame.sanitized().let {
            camScale = it.cameraScale; camOffX = it.cameraOffsetX; camOffY = it.cameraOffsetY
        }
        // Lyrics Studio projects are their own world: background + text, nothing of the spectrum.
        if (s.scene == StudioScene.LYRICS) {
            // Text motion needs 60 fps to look smooth; the lyrics scene is light enough.
            previewTargetFps = 60
            // 1.58.0: fade and logo exit use the exported window (the whole song in the preview).
            val window = hookWindowUs
            val lyricStartMs = (window?.get(0) ?: 0L) / 1000L
            val lyricEndMs = window?.get(1)?.div(1000L) ?: (beatSync.trackDurationSeconds() * 1000f).toLong()
            frameStage = "lyrics"
            lyricsRenderer.draw(s.lyrics, mediaTimeMs, width, height, lyricStartMs, lyricEndMs) { threshold -> beatSync.lyricClock(threshold) }
            updateStats(started, System.nanoTime(), false)
            // Never capture a thumbnail of a style that is only being tried (L2.2).
            if (thumbnailsEnabled && requestedUs == null) ProjectThumbnails.captureIfRequested(width, height)
            return
        }
        val liteKey = "${s.scene}:${s.quality}"
        if (liteKey != autoLiteKey) { autoLiteKey = liteKey; autoLiteLevel = 0; lowFpsSeconds = 0 }
        val quality = if (requestedUs != null) s.quality
            else PreviewLiteMode.effectiveQuality(s.quality, autoLiteLevel)
        previewTargetFps = if (s.quality == RenderQuality.HIGH) 60 else 30
        felineLite = requestedUs == null && quality == RenderQuality.ECO
        // 1.17.0: a Shorts player is text and a cover on a mostly plain frame: the preview
        // draws its frame at the screen's own size (no upscale), so the card stays sharp.
        // The heavy stage under it still follows the quality (ECO halves it in drawCoverStage).
        val sharpCard = coverStage && s.cover.playerOn
        val qualityScale = when (quality) {
            RenderQuality.ECO -> 0.65f
            RenderQuality.BALANCED -> 0.80f
            RenderQuality.HIGH -> 1.0f
        }
        val scale = if (sharpCard) 1.0f else qualityScale
        // The stage keeps the size it would have had (scale and cap of the quality in
        // effect, auto-lite included): only the card gains the screen's resolution.
        coverStageRatio = if (sharpCard && requestedUs == null) {
            val cap = when (quality) {
                RenderQuality.ECO -> 960
                RenderQuality.BALANCED -> 1280
                RenderQuality.HIGH -> 1600
            }
            AuraTargetSizing.calculate(max(1, width), max(1, height), qualityScale, cap).width /
                max(1, width).toFloat()
        } else 1f
        coverStageEco = quality == RenderQuality.ECO
        val auraTargets = s.scene == StudioScene.AURA ||
            s.scene == StudioScene.CRIMSON || s.scene == StudioScene.REFERENCE ||
            s.scene == StudioScene.PAREDAO || s.isSignatureStage ||
            s.isSpectrumRing || s.isKaleidoPlayer || feline
        // Paredão etapa 2: SSAA 1.5x scene target on Máximo export only
        // (preview stays light; the encoder surface never changes size).
        val paredaoSsaa = s.scene == StudioScene.PAREDAO &&
            s.paredao.sanitized().maxQualitySsaa
        val targetProfile = if (auraTargets) "aura:$quality:${requestedUs != null}:$sharpCard:$paredaoSsaa" else "legacy"
        if (scale != lastScale || targetProfile != lastTargetProfile) {
            // Native size (like the export) for the Shorts player, never the 960-1600 px cap.
            rebuildTargets(scale, auraTargets, requestedUs != null || sharpCard, quality,
                paredaoSsaa && requestedUs != null)
            lastScale = scale
            lastTargetProfile = targetProfile
        }
        val nativeViz = s.scene == StudioScene.REFERENCE &&
            s.nativeVizPreviewEnabled && s.referenceScenePath.isNotBlank()
        var target = scene
        if (target != null) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.fbo)
            GLES30.glViewport(0, 0, target.w, target.h)
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
        }
        GLES30.glDisable(GLES30.GL_BLEND)
        frameStage = "fundo"
        if (s.composition.layer(LayerId.BACKGROUND).visible) {
            drawBackground(s)
        } else {
            GLES30.glClearColor(0.004f, 0.005f, 0.011f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        }
        // Block 9 + 1.69.0: the song's lyrics over Cover Stage, Paredão and signature stages,
        // from the Lyrics Studio engine, into the frame's scene target before final composite.
        if (CoverLyrics.visible(s)) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target?.fbo ?: 0)
            GLES30.glViewport(0, 0, target?.w ?: width, target?.h ?: height)
            lyricsRenderer.drawOverlay(s.lyrics, mediaTimeMs, target?.w ?: width, target?.h ?: height, lyricClockFor)
        }
        // The native VIZ pipeline already draws the imported scene in graph order.
        // Never paint the old synthetic Aura/Crimson layers on top of it.
        // On imported .viz we skip only the old synthetic background-companion
        // spectrum/title layers. User-added Studio effects and elements remain usable.
        frameStage = "camadas"
        for (key in s.composition.orderedVisualKeys()) {
            if (nativeViz && (key == "SPECTRUM" ||
                    key == "PARTICLES" || key == "TITLE")) continue
            // Feline's ears/rain and signature stages replace the generic spectrum bars and particles.
            if ((feline || s.scene == StudioScene.PAREDAO || s.isSignatureStage ||
                s.isSpectrumRing || s.isKaleidoPlayer) &&
                (key == "SPECTRUM" || key == "PARTICLES")) continue
            when (key) {
                "SPECTRUM" -> drawGeometry(s, renderSpectrum = true, renderParticles = false)
                "PARTICLES" -> drawGeometry(s, renderSpectrum = false, renderParticles = true)
                "TITLE" -> {
                    drawTitle(s)
                    if ((s.scene == StudioScene.CRIMSON || feline ||
                        s.scene == StudioScene.REFERENCE) && s.showTimecode)
                        drawCrimsonTimecode(s)
                    // Cover Stage, Paredão and signature stages draw their own song name.
                    if (s.songCardEnabled && s.scene != StudioScene.COVER_STAGE &&
                        s.scene != StudioScene.PAREDAO && !s.isSignatureStage &&
                        !s.isSpectrumRing && !s.isKaleidoPlayer) drawSongCard(s)
                }
                else -> if (key.startsWith("el")) {
                    s.composition.elements.firstOrNull { it.key == key }?.let { element ->
                        if (element.kind == NativeElementKind.FOV) {
                            val input = target
                            val params = element.config.at(mediaTimeMs)
                            if (input != null && params.visible && params.opacity > .001f) {
                                val output = if (input === scene) {
                                    postScratch ?: GpuTarget.create(input.w, input.h)?.also {
                                        postScratch = it
                                    }
                                } else scene
                                if (output != null && postProcessor.drawFov(
                                        input.texture, output.fbo, output.w, output.h,
                                        params, mediaTimeMs, engine.bass, engine.beat,
                                        beatFrame.snare, beatFrame.hat, beatFrame.drop
                                    )) {
                                    target = output
                                } else {
                                    postEffectFailures++
                                    GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, input.fbo)
                                    GLES30.glViewport(0, 0, input.w, input.h)
                                }
                            }
                        } else drawStudioElement(s, element)
                    }
                } else s.composition.effects.firstOrNull { it.key == key }?.let { effect ->
                    if (StudioPostEffects.supports(effect.kind)) {
                        val input = target
                        val params = effect.config.at(mediaTimeMs)
                        if (input != null && params.visible && params.opacity > .001f) {
                            val output = if (input === scene) {
                                postScratch ?: GpuTarget.create(input.w, input.h)?.also {
                                    postScratch = it
                                }
                            } else scene
                            if (output != null && postProcessor.draw(
                                    input.texture, output.fbo, output.w, output.h,
                                    effect.kind, params, mediaTimeMs, engine.bass, engine.beat,
                                        beatFrame.snare, beatFrame.hat, beatFrame.drop
                                )) {
                                target = output
                            } else {
                                postEffectFailures++
                                if (postEffectFailures <= 2L)
                                    Log.w("EternoGPU", "Pós-processamento indisponível: " +
                                        effect.kind.name + " (" + input.w + "x" + input.h + ")")
                                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, input.fbo)
                                GLES30.glViewport(0, 0, input.w, input.h)
                            }
                        }
                    } else drawEffectLayer(s, effect)
                }
            }
        }
        frameStage = "composite"
        if (target != null) {
            val a = bloomA
            val b = bloomB
            if (a != null && b != null) {
                blurPass(target.texture, a, 1f / a.w, 0f, threshold = 1)
                blurPass(a.texture, b, 0f, 1f / b.h, threshold = 0)
            }
            if (compositeProgram == 0) {
                // COMPOSITE_FS refused by the driver: blit the finished scene
                // (no bloom/shake/grain) instead of drawing with an invalid
                // program. 1.75.0: the blit still honours the whole-template
                // size/position, over black, so the framing never lies.
                // 1.76.0: the border finish/margin/grade live in the
                // composite, so this rare fallback keeps the framing
                // and the plain black margin until the shader links.
                val frame = s.templateFrame.sanitized()
                // Block 80: continuous scene already fills the frame
                // (camera zoomed out in the scene passes): blit 1:1.
                val blitScale = if (frame.continuous) 1f else frame.scale
                val dstW = (width * blitScale).toInt().coerceAtLeast(1)
                val dstH = (height * blitScale).toInt().coerceAtLeast(1)
                val dstX = ((width - dstW) / 2f +
                    (if (frame.continuous) 0f else frame.offsetX) * width).toInt()
                val dstY = ((height - dstH) / 2f +
                    (if (frame.continuous) 0f else frame.offsetY) * height).toInt()
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, width, height)
                GLES30.glClearColor(0f, 0f, 0f, 1f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, target.fbo)
                GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
                GLES30.glBlitFramebuffer(0, 0, target.w, target.h,
                    dstX, dstY, dstX + dstW, dstY + dstH,
                    GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, width, height)
            } else {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, width, height)
                GLES30.glDisable(GLES30.GL_BLEND)
                GLES30.glUseProgram(compositeProgram)
                identityCam(compositeProgram) // block 80 continuous camera
                texture(0, target.texture)
                texture(1, b?.texture ?: target.texture)
                uniform1i(compositeProgram, "uScene", 0)
                uniform1i(compositeProgram, "uBloom", 1)
                // Paredão etapa 2: bloom grows through the build and peaks
                // on the drop (section weights from drawParedao, same frame).
                val paredaoBloom = if (s.scene == StudioScene.PAREDAO)
                    1f + 0.25f * paredaoBuildW + 0.45f * paredaoDropW else 1f
                uniform1f(compositeProgram, "uBloomStrength", if (b != null && blurProgram != 0) s.glowStrength * 0.9f * paredaoBloom else 0f)
                // Feline: RGB split bursts on each kick (phonk edit look).
                // Cover Stage has its own (gated) RGB split; never add the Feline one.
                val felineSplit = if (feline && !coverStage && engine.kickAgeMs >= 0f)
                    kotlin.math.exp(-engine.kickAgeMs * .006f) * engine.kickConfidence *
                        s.crimson.sanitized().kickRippleLevel * .45f *
                        beatFrame.intensity.coerceIn(0f, 1f) *
                        // Phase 3 truthfulness: the camera preset and the effect stack own this split too.
                        s.cameraPreset.amp * s.effectStack.gain(StackEffect.SPLIT) else 0f
                // Paredão: RGB split only swells on the drop impact, grain
                // only thickens a little in the build. No flash, no strobe.
                val paredaoSplit = if (s.scene == StudioScene.PAREDAO)
                    0.35f * paredaoDropW else 0f
                uniform1f(compositeProgram, "uChromatic", s.chromaticStrength + felineSplit + paredaoSplit)
                uniform1f(compositeProgram, "uVignette", s.vignetteStrength)
                uniform1f(compositeProgram, "uLensBarrel", s.lensBarrel)
                uniform1f(compositeProgram, "uGrain", s.filmGrain +
                    if (s.scene == StudioScene.PAREDAO) 0.04f * paredaoBuildW else 0f)
                uniform1f(compositeProgram, "uPosterize", s.posterize)
                uniform1f(compositeProgram, "uSeed", kotlin.math.floor(mediaTimeMs * 24f / 1000f))
                val cameraLayer = s.composition.layer(LayerId.CAMERA).at(mediaTimeMs)
                val cameraRoute = CompositionAudio.sample(cameraLayer, engine.bass, engine.beat,
                beatFrame.snare, beatFrame.hat, beatFrame.drop)
                uniform1f(compositeProgram, "uFlash", cameraRoute.total * s.flashStrength * 0.09f)
                uniform2f(compositeProgram, "uPixel", 1f / width, 1f / height)
                // Screen-space impact: affects the background, chrome emblem and particles together.
                // CLASSIC preserves the original spectrum-only shake for existing projects.
                // Phase of the camera motion resets at each detected kick.
                // The previous implementation used global time, making kicks look random.
                val impact = engine.beat.coerceIn(0f, 1f)
                val wholeScene = cameraLayer.visible && s.shakeMode != ShakeMode.CLASSIC
                // Stage 4: camera IMPULSE must originate from a timestamped kick only.
                // Never turn a continuous bass signal into global-time pseudo-shake.
                val kickValid = offlineReady && engine.kickAgeMs >= 0f
                val rawKick = if (kickValid) (engine.kickConfidence * s.beatSyncImpact).coerceIn(0f, 1f) else 0f
                // Feline: camera kicks only where the section is really driving.
                val sectionGate = if (feline) {
                    val x = ((beatFrame.intensity - .35f) / .45f).coerceIn(0f, 1f)
                    x * x * (3f - 2f * x)
                } else 1f
                val kickImpulse = if (cameraLayer.audioRoute == AudioRoute.NONE) 0f else
                    (rawKick * cameraLayer.reactivity * sectionGate).coerceIn(0f, 1f)
                val camera = if (wholeScene && kickValid) {
                    KickCamera.evaluate(
                        ageMs = engine.kickAgeMs,
                        impulse = kickImpulse, strength = s.shakeStrength * cameraLayer.opacity,
                        frequencyHz = s.shakeFrequency, decayMs = s.shakeDecayMs,
                        rotate = s.shakeRotation,
                        chaos = s.shakeMode == ShakeMode.CHAOS
                    )
                } else KickCamera.Sample(0f, 0f, 0f, 0f)
                // Phase 3 truthfulness: on Feline/Phonk this second (scene) camera also obeys the
                // camera preset and the stack, so "Desligado", Solo and 0% really stop all motion.
                val felineShake = if (feline) s.cameraPreset.amp * s.effectStack.gain(StackEffect.SHAKE) else 1f
                val felineZoom = if (feline) s.cameraPreset.zoom * s.effectStack.gain(StackEffect.ZOOM) else 1f
                val shakeX = camera.x * felineShake
                val shakeY = camera.y * felineShake
                val angle = camera.rotation * felineShake
                val impactZoom = camera.zoom * felineZoom
                // 1.78.0: Tremida no beat from the copied catalog, on every
                // non-Cover scene. Block 84: same reaction source as the
                // Cover shake — direct attacks in DIRECT/MIXED, kicks in EVENTS.
                val catalogShake = if (s.scene != StudioScene.COVER_STAGE && offlineReady) {
                    if (AveeSyncTest.enabled) {
                        val c = s.cover.sanitized()
                        val sig = beatSync.punch()
                        val drive = if (sig?.available == true)
                            CoverReact.drive(c, sig, mediaTimeUs, 0f) else engine.beat
                        val buf = FloatArray(CoverShake.SIZE)
                        CoverShake.evaluateLab(c, c.player3d.custom.syncLabMode,
                            shakeHitsFor(c), drive, mediaTimeUs, buf)
                        KickCamera.Sample(buf[0], buf[1], buf[2], buf[3])
                    } else {
                        val (ageMs, gain) = CoverShakeHits.latest(shakeHitsFor(s.cover), mediaTimeUs)
                        if (ageMs >= 0f) CoverCatalogFx.shake(s.cover, ageMs, gain)
                        else KickCamera.Sample(0f, 0f, 0f, 0f)
                    }
                } else KickCamera.Sample(0f, 0f, 0f, 0f)
                uniform2f(compositeProgram, "uShake",
                    shakeX + catalogShake.x, shakeY + catalogShake.y)
                uniform1f(compositeProgram, "uShakeAngle",
                    angle + catalogShake.rotation)
                uniform1f(compositeProgram, "uImpactZoom",
                    impactZoom + catalogShake.zoom)
                uniform1f(compositeProgram, "uAspectRatio", width.toFloat() / height.coerceAtLeast(1))
                // 1.75.0: whole-template size/position for every scene.
                val frame = s.templateFrame.sanitized()
                uniform1f(compositeProgram, "uTemplateScale", frame.scale)
                uniform2f(compositeProgram, "uTemplateOffset",
                    frame.offsetX, frame.offsetY)
                // 1.69.0: global optical shockwave and lens raindrops (zero cost when 0).
                uniform1f(compositeProgram, "uShockwave", s.postShockwave.coerceIn(0f, 1.5f))
                uniform1f(compositeProgram, "uLensRain", s.postLensRain.coerceIn(0f, 1.5f))
                uniform1f(compositeProgram, "uKickAge", if (kickValid) engine.kickAgeMs * .001f else -1f)
                uniform1f(compositeProgram, "uKickStrength", rawKick)
                uniform1f(compositeProgram, "uTime", mediaTimeMs / 1000f)
                // 1.76.0: border finish + margin fill + shared grade /
                // background dim / particles / pulse, every scene.
                // Neutral values reproduce the pre-1.76 picture.
                // 1.78.0: the copied Barras do Baile catalog drives every
                // non-Cover scene through the composite (deviation from
                // the catalog defaults, so old projects open as saved).
                val fx = if (s.scene == StudioScene.COVER_STAGE)
                    s.templateFx.sanitized()
                else CoverCatalogFx.merge(s.templateFx, s.cover)
                uniform1f(compositeProgram, "uEdgeFinish",
                    frame.edgeFinish.ordinal.toFloat())
                uniform1f(compositeProgram, "uContinuous",
                    if (frame.continuous) 1f else 0f)
                uniform1f(compositeProgram, "uBackdrop",
                    frame.backdrop.ordinal.toFloat())
                val backdropColor = StudioHex.color(frame.backdropHex,
                    androidx.compose.ui.graphics.Color.Black)
                uniform3f(compositeProgram, "uBackdropColor",
                    backdropColor.red, backdropColor.green, backdropColor.blue)
                val accent = TemplateFxLogic.accentColor(s)
                val support = TemplateFxLogic.supportColor(s)
                uniform3f(compositeProgram, "uAccentColor",
                    accent.red, accent.green, accent.blue)
                uniform3f(compositeProgram, "uSupportColor",
                    support.red, support.green, support.blue)
                uniform3f(compositeProgram, "uGrade",
                    fx.color.brightness, fx.color.contrast,
                    fx.color.saturation)
                uniform1f(compositeProgram, "uBackgroundDim",
                    fx.background.dim)
                uniform3f(compositeProgram, "uParticles",
                    fx.particles.amount, fx.particles.size,
                    fx.particles.speed)
                uniform1f(compositeProgram, "uPulseZoom",
                    TemplateFxLogic.pulseZoomAmount(fx,
                        if (kickValid) engine.kickAgeMs else -1f, rawKick))
                // 1.77.0: the rest of the Barras do Baile panel, for
                // every template (centro/anel, fundo, beat, Efeitos
                // 2.0, cinema/VHS, entrada/saída). Neutral = identity.
                uniform4f(compositeProgram, "uFxCenter",
                    fx.center.scale, fx.center.offsetX, fx.center.offsetY,
                    fx.center.corner)
                uniform3f(compositeProgram, "uFxRing",
                    fx.center.ring, fx.center.ringSize, fx.center.ringSpin)
                uniform1f(compositeProgram, "uBorderMode",
                    s.cover.borderLineMode.shaderValue)
                uniform4f(compositeProgram, "uFxBg",
                    fx.background.blur, fx.background.mirror,
                    fx.background.kaleido, fx.background.swirl)
                uniform1f(compositeProgram, "uFxRipple", fx.background.ripple)
                uniform4f(compositeProgram, "uFxBeat",
                    fx.beat.vignetteBeat, fx.beat.beatColor,
                    fx.beat.tint, fx.beat.dropPunch)
                uniform2f(compositeProgram, "uFxGlitchSheen",
                    fx.beat.glitchSlice, fx.beat.sheen)
                uniform4f(compositeProgram, "uFxStage",
                    fx.stage.grid, fx.stage.aurora, fx.stage.tunnel,
                    fx.stage.rays)
                uniform3f(compositeProgram, "uFxStage2",
                    fx.stage.bokeh, fx.stage.waveLine, fx.stage.speed)
                uniform4f(compositeProgram, "uFxScreen",
                    fx.screen.dolly, fx.screen.drift, fx.screen.letterbox,
                    fx.screen.scanlines)
                uniform4f(compositeProgram, "uFxVhs",
                    fx.screen.tracking, fx.screen.jitter,
                    fx.screen.tapeNoise, fx.screen.crt)
                uniform2f(compositeProgram, "uFxDuoHook",
                    fx.screen.duotone, fx.screen.hookZoom)
                uniform1f(compositeProgram, "uFxFade",
                    TemplateFxLogic.entranceFade(fx, mediaTimeMs / 1000f,
                        beatSync.trackDurationSeconds()))
                uniform2f(compositeProgram, "uFxParticleStyle",
                    fx.particles.style.toFloat(),
                    fx.particles.colorMode.toFloat())
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            }
        }
        frameStage = "sobreposições"
        // 1.27.0: BPM / key tag and the progress timer, still, under the end screen.
        if (!s.cover.playerOn &&
            (s.cover.tagEnabled || (s.cover.progressBar && s.cover.progressTimer))) {
            drawCoverTags(s.cover, 0, width, height)
        } else coverTagsText.release()
        // 1.31.0: the mix's track list, still, with the playing track highlighted.
        if (s.cover.trackEnabled) {
            drawCoverTrackList(s.cover, 0, width, height)
        } else coverTrackText.release()
        // 1.30.0: the opening title card, still, over the first seconds.
        if (s.cover.openEnabled) {
            drawCoverOpening(s.cover, s.songTitle, s.songArtist, 0, width, height)
        } else coverOpenText.release()
        // 1.14.0: the YouTube end screen last, over the final composite (its shake, lens and
        // grain included) and every studio layer, so it stays still and lines up with the
        // YouTube Studio elements. Same framebuffer in preview and export.
        if (s.cover.endEnabled) {
            drawCoverEndScreen(s.cover, 0, width, height)
        } else coverEndText.release()
        // 1.26.0: the subscribe button over everything, still, from media time only.
        if (s.cover.subEnabled) {
            drawCoverSubscribe(s.cover, 0, width, height)
        } else coverSubText.release()
        // 1.51.0: "Agora tocando / A seguir" for mixes, from the track list and media time.
        if (s.cover.stageFx.nowPlaying && s.cover.trackList.isNotBlank()) {
            drawCoverNowPlaying(s.cover, 0, width, height)
        } else coverNowText.release()
        // 1.49.0: engagement stickers (sound on, question), still, from media time and the kick.
        if (s.cover.stageFx.stickersOn) {
            drawCoverStickers(s.cover, 0, width, height)
        } else coverStickerText.release()
        // 1.43.0: the hook's black, flash and countdown over the whole finished frame, so the
        // first and last frames of a loop match and nothing is drawn over the black.
        if (s.cover.hookFx.on && coverVao != 0) {
            coverHookViewport[0] = 0; coverHookViewport[1] = 0
            coverHookViewport[2] = width; coverHookViewport[3] = height
            drawHookOverlay(coverHookAccent, 0, coverHookViewport)
            GLES30.glBindVertexArray(0)
        }
        updateStats(started, System.nanoTime(), bloomB != null)
        // Phase 3: real project thumbnails (live preview only, never the export host).
        if (thumbnailsEnabled) ProjectThumbnails.captureIfRequested(width, height)
    }

    private fun drawBackground(s: VisualizerSettings) {
        if (s.scene == StudioScene.REFERENCE) {
            if (s.nativeVizPreviewEnabled && s.referenceScenePath.isNotBlank()) {
                AveeVizBlendModes.alphaFix = s.vizAlphaFix
                AveeVizDebugRules.skipIntroCurtain = s.vizSkipIntroCurtain
                val app = appContext
                if (app != null && vizNativeExecutor == null)
                    vizNativeExecutor = AveeGlesCompositionRunner(app)
                val drawn = vizNativeExecutor?.render(
                    s.referenceScenePath, s.referenceSceneEditsPath,
                    if (scene != null) scene!!.w else width,
                    if (scene != null) scene!!.h else height,
                    spectrumFrame, engine.beat, engine.time,
                    beatSync.trackDurationSeconds(),
                    s.nativeVizPreviewComposition,
                    AveeVizDebugMode.of(s.nativeVizDebugMode)) ?: false
                val diagnostic = vizNativeExecutor?.diagnostic
                    ?: "Contexto GPU indisponível para o renderizador .viz"
                if (vizDiagnostics.value != diagnostic)
                    vizDiagnostics.value = diagnostic
                if (!drawn) {
                    // Do not silently replace unavailable .viz components with Aura.
                    GLES30.glClearColor(.008f,.003f,.007f,1f)
                    GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
                }
            } else {
                if (vizDiagnostics.value.isNotEmpty()) vizDiagnostics.value = ""
                drawReference(s)
            }
            return
        }
        if (s.scene == StudioScene.CRIMSON) {
            drawCrimson(s)
            return
        }
        if (s.scene == StudioScene.GENERATIVE_WORLD) {
            drawGenerativeWorld(s)
            return
        }
        if (s.scene == StudioScene.COVER_STAGE) {
            drawCoverStage(s)
            return
        }
        if (s.scene == StudioScene.FELINE || s.scene == StudioScene.PHONK_PULSE ||
            s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR) {
            drawFeline(s)
            return
        }
        if (s.scene == StudioScene.AURA) {
            drawAura(s)
            return
        }
        if (s.scene == StudioScene.PAREDAO) {
            drawParedao(s)
            return
        }
        if (s.scene == StudioScene.TURBO_DASH) {
            drawSignatureStage(s, isTurbo = true)
            return
        }
        if (s.scene == StudioScene.LASER_CAGE) {
            drawSignatureStage(s, isTurbo = false)
            return
        }
        if (s.scene == StudioScene.SPECTRUM_RING) {
            drawSpectrumRing(s)
            return
        }
        if (s.scene == StudioScene.KALEIDO_PLAYER) {
            drawKaleidoPlayer(s)
            return
        }
        val chrome = s.scene == StudioScene.CHROME_PULSE
        val elements = s.templateId.isNotBlank() ||
            (s.scene != StudioScene.CLASSIC && !chrome)
        val backgroundLayer = s.composition.layer(LayerId.BACKGROUND).at(mediaTimeMs)
        val response = CompositionAudio.sample(backgroundLayer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val program = when {
            chrome -> chromeProgram
            elements -> elementsProgram
            else -> sceneProgram
        }
        if (program == 0) {
            // Base shader refused by the driver (recorded at link time): black
            // background, the composition layers still draw over it.
            GLES30.glClearColor(0.004f, 0.005f, 0.011f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        GLES30.glUseProgram(program)
        applyCam(program) // block 80 continuous camera
        uniform1f(program, "uTime", engine.time * s.sceneSpeed)
        uniform1f(program, "uBass", response.bass * s.bassStrength)
        uniform1f(program, "uLayerOpacity", backgroundLayer.opacity)
        uniform2f(program, "uAspect", width.toFloat(), height.toFloat())
        val color = s.artPalette().middle
        uniform3f(program, "uAccent", color.red, color.green, color.blue)
        if (chrome) {
            val spectrumLayer = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
            val spectrumResponse = CompositionAudio.sample(spectrumLayer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
            uniform1f(program, "uSpectrumBass", spectrumResponse.bass)
            uniform1f(program, "uSpectrumKick", spectrumResponse.kick)
            uniform1f(program, "uSpectrumOpacity", if (spectrumLayer.visible) spectrumLayer.opacity else 0f)
            uniform1f(program, "uKick", response.kick)
            texture(2, logoTexture)
            uniform1i(program, "uLogo", 2)
            uniform1f(program, "uShowLogo", 0f) // Title is a separate composition pass now.
        } else if (elements) {
            uniform1f(program, "uKick", response.kick)
            uniform1f(program, "uFluid", s.fluidStrength)
            texture(2, logoTexture)
            uniform1i(program, "uLogo", 2)
            uniform1f(program, "uShowLogo", 0f) // Title is a separate composition pass now.
            uniform1f(program, "uDetail", if (s.quality == RenderQuality.ECO) .60f else 1f)
            val mode = when (s.scene) {
                StudioScene.FLAME_REACTOR -> 0
                StudioScene.TIDAL_FLOW -> 1
                StudioScene.AURORA_DREAM -> 2
                StudioScene.PRISM_ORB -> 3
                else -> 0
            }
            uniform1i(program, "uMode", mode)
        }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun createAuraSpectrumTexture(): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        auraSpectrumBytes.clear()
        repeat(64) { auraSpectrumBytes.put(0.toByte()) }
        auraSpectrumBytes.flip()
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8,
            64, 1, 0, GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        return id
    }

    private fun drawAura(s: VisualizerSettings) {
        if (auraProgram == 0) {
            auraProgram = runCatching { link(FULLSCREEN_VS, AuraSignatureShader.FRAGMENT) }
                .onFailure { Log.e("EternoAura", "Shader Signature indisponível", it) }
                .getOrDefault(-1)
        }
        if (auraProgram < 0) {
            // Driver fallback is black, not a crash that could affect other projects.
            GLES30.glClearColor(.006f, .009f, .020f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val value = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((value * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)

        val background = s.composition.layer(LayerId.BACKGROUND).at(mediaTimeMs)
        val spectrum = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
        val response = CompositionAudio.sample(background, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val spectrumResponse = CompositionAudio.sample(spectrum, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val palette = s.artPalette()
        GLES30.glUseProgram(auraProgram)
        applyCam(auraProgram) // block 80 continuous camera
        uniform1i(auraProgram, "uBands", 3)
        uniform2f(auraProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(auraProgram, "uTime", engine.time * s.sceneSpeed)
        uniform1f(auraProgram, "uBass", response.bass * s.bassStrength)
        uniform1f(auraProgram, "uSub", auraAudio.sub)
        uniform1f(auraProgram, "uMid", auraAudio.mid + auraAudio.lowMid * .35f)
        uniform1f(auraProgram, "uHigh", auraAudio.high + auraAudio.air * .3f)
        uniform1f(auraProgram, "uKick", spectrumResponse.kick.coerceIn(0f, 1f))
        uniform1f(auraProgram, "uKickAge",
            if (engine.kickAgeMs >= 0f) engine.kickAgeMs * .001f else -1f)
        uniform1f(auraProgram, "uFluid", s.fluidStrength)
        uniform1f(auraProgram, "uGlow", s.glowStrength)
        uniform1f(auraProgram, "uRingOpacity", if (spectrum.visible) spectrum.opacity else 0f)
        // Defaults 0.39 and 0.34 produce exactly the original Aura geometry.
        uniform1f(auraProgram, "uRadiusScale", (s.radius / .39f * spectrum.scale).coerceIn(.3f, 2.5f))
        uniform2f(auraProgram, "uPosition", spectrum.x, spectrum.y)
        uniform1f(auraProgram, "uThickness", (s.thickness / .34f).coerceIn(.4f, 3f))
        uniform1f(auraProgram, "uLayerOpacity", background.opacity)
        uniform3f(auraProgram, "uColor0", palette.top.red, palette.top.green, palette.top.blue)
        uniform3f(auraProgram, "uColor1", palette.middle.red, palette.middle.green, palette.middle.blue)
        uniform3f(auraProgram, "uColor2", palette.bottom.red, palette.bottom.green, palette.bottom.blue)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }


    /**
     * Paredão de Som (1.65.0 MVP, etapa 2 in 1.67.0): one lazy-compiled
     * procedural pass (Aura pattern). A driver refusal falls back to a dark
     * frame with the song title, never a crash; the entry guard covers the
     * rest. Musical decisions (section choreography, camera, echoes) are
     * resolved here from media time; the shader only draws.
     */
    private fun drawParedao(s: VisualizerSettings) {
        if (paredaoProgram == 0) {
            paredaoProgram = runCatching { link(FULLSCREEN_VS, ParedaoShader.FRAGMENT) }
                .onFailure {
                    Log.e("EternoParedao", "Shader do Paredão indisponível", it)
                    EternoDiagnostics.record(appContext, "link:PAREDAO", s.scene.name, it)
                }
                .getOrDefault(-1)
        }
        if (paredaoProgram < 0) {
            paredaoBuildW = 0f
            paredaoDropW = 0f
            GLES30.glClearColor(.008f, .005f, .018f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            drawParedaoTitle(s)
            return
        }
        val controls = s.paredao.sanitized()
        if (controls.centerMode == ParedaoCenterMode.CAPA || controls.centerMode == ParedaoCenterMode.SS_CAPA) {
            coverArt.ensure(s.backgroundImageUri, s.centerText,
                albumArtPin ?: AlbumArtStore.current)
        }
        val logoReady = controls.centerMode == ParedaoCenterMode.LOGO &&
            s.centerLogoUri.isNotBlank() && coverLogo.ensure(s.centerLogoUri)
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val value = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((value * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        CoverArtSource.crop(coverArt.width, coverArt.height, coverCrop)
        val kickValid = beatOfflineReady && engine.kickAgeMs >= 0f
        val kickStrength = if (kickValid)
            (engine.kickConfidence * s.beatSyncImpact).coerceIn(0f, 1.5f) else 0f
        val p = paredaoProgram
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        texture(3, auraSpectrumTexture)
        uniform1i(p, "uBands", 3)
        texture(4, coverArt.id)
        uniform1i(p, "uCover", 4)
        texture(2, if (logoReady) coverLogo.id else coverArt.id)
        uniform1i(p, "uLogo", 2)
        uniform1f(p, "uHasLogo", if (logoReady) 1f else 0f)
        uniform1f(p, "uLogoAspect", if (logoReady) coverLogo.aspect else 1f)
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform2f(p, "uAspect", width.toFloat(), height.toFloat())
        // Media time only: preview and the frame-by-frame MP4 agree.
        uniform1f(p, "uTime", mediaTimeMs / 1000f)
        uniform1f(p, "uKick", ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f, kickStrength))
        uniform1f(p, "uKickAge", if (kickValid) engine.kickAgeMs * .001f else -1f)
        uniform1f(p, "uKickStrength", kickStrength)
        uniform1f(p, "uHat", beatFrame.hat.coerceIn(0f, 1f))
        uniform1f(p, "uSnare", beatFrame.snare.coerceIn(0f, 1f))
        uniform1f(p, "uDrop", beatFrame.drop.coerceIn(0f, 1f))
        uniform1f(p, "uIntensity", beatFrame.intensity.coerceIn(0f, 1f))
        uniform1f(p, "uSub", auraAudio.sub.coerceIn(0f, 1f))
        uniform1f(p, "uHigh", (auraAudio.high + auraAudio.air * .3f).coerceIn(0f, 1f))
        uniform1f(p, "uBeatPhase", beatFrame.beatPhase)
        uniform1f(p, "uOpen", ParedaoFrameLogic.openAmount(beatFrame.drop, controls))
        uniform1f(p, "uConePush", controls.conePush)
        uniform1f(p, "uLed", controls.ledIntensity)
        uniform1f(p, "uGlow", s.glowStrength)
        uniform1f(p, "uCenterMode", when (controls.centerMode) {
            ParedaoCenterMode.SS -> 0f
            ParedaoCenterMode.CAPA -> 1f
            ParedaoCenterMode.SS_CAPA -> 2f
            ParedaoCenterMode.LOGO -> 3f
        })
        val primary = controls.resolvedPrimary()
        val support = controls.resolvedSupport()
        uniform3f(p, "uColor0", primary.red, primary.green, primary.blue)
        uniform3f(p, "uColor1", support.red, support.green, support.blue)
        // Etapa 2: section choreography + virtual camera, resolved from the
        // offline analysis at this media time (preview = MP4).
        val kickEnv = ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f, kickStrength)
        val choreo = ParedaoChoreography.evaluate(
            if (beatOfflineReady && beatSync.hasTimeline()) beatSync.sections()
            else SectionMap.NONE,
            mediaTimeMs * 1000L, beatFrame.intensity, beatFrame.drop,
            kickEnv, controls)
        paredaoBuildW = choreo.build * controls.choreography
        paredaoDropW = choreo.drop * controls.choreography
        uniform4f(p, "uSections", choreo.intro, choreo.build, choreo.drop,
            choreo.breakW)
        uniform1f(p, "uEnergy", choreo.energy)
        uniform4f(p, "uCamera", choreo.camZoom, choreo.camX, choreo.camY,
            choreo.camRoll)
        // Kick echoes: recent kicks (newest first), ages in seconds.
        fun echoAge(i: Int) = if (beatOfflineReady && i < beatFrame.recentKickCount)
            beatFrame.recentKickAgesMs[i] * .001f else -1f
        fun echoStrength(i: Int) =
            if (beatOfflineReady && i < beatFrame.recentKickCount)
                beatFrame.recentKickStrengths[i] else 0f
        uniform4f(p, "uEchoAge", echoAge(0), echoAge(1), echoAge(2), echoAge(3))
        uniform4f(p, "uEchoStrength", echoStrength(0), echoStrength(1),
            echoStrength(2), echoStrength(3))
        uniform1f(p, "uChoreo", controls.choreography)
        uniform1f(p, "uBeam", choreo.beam)
        uniform1f(p, "uSmokeCtl", controls.smoke)
        uniform1f(p, "uSmokeSec", choreo.smoke)
        uniform1f(p, "uEmberCtl", controls.embers)
        uniform1f(p, "uEmberSec", choreo.embers)
        uniform1f(p, "uLedChase", choreo.ledChase)
        uniform1f(p, "uConeCalm", choreo.coneCalm)
        uniform1f(p, "uShockwave", controls.shockwave)
        uniform1f(p, "uPreDrop", choreo.preDrop)
        uniform1f(p, "uLensRain", controls.lensRain)
        // ECO preview sheds the finest fog/ember layer; export keeps it.
        uniform1f(p, "uDetail", if (s.quality == RenderQuality.ECO &&
            fixedMediaTimeUs == null) 0f else 1f)
        val layout = ParedaoLayout.frame(height > width)
        uniform2f(p, "uWallHalf", layout.wallHalfX, layout.wallHalfY)
        uniform2f(p, "uWallC", 0f, layout.wallCenterY)
        uniform2f(p, "uPanelHalf", layout.panelHalfX * controls.centerSize,
            layout.panelHalfY * controls.centerSize)
        uniform2f(p, "uPanelC", 0f, layout.panelCenterY + controls.centerY)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        drawParedaoTitle(s)
    }

    /** Song title + artist under the wall, always legible (same texture cache
     *  as the song card; positioned clear of the TikTok caption zone in 9:16). */
    private fun drawParedaoTitle(s: VisualizerSettings) {
        if (titleProgram == 0) return
        val paredao = s.paredao.sanitized()
        if (!paredao.showTitle) return
        val title = s.songTitle.trim().ifEmpty { s.centerText.trim() }
        val artist = s.songArtist.trim()
        if (title.isEmpty() && artist.isEmpty()) return
        drawStageFooterTitle(title, artist, paredao.resolvedPrimary(),
            titleScale = paredao.titleSize)
    }

    /** 1.69.0 — Painel Turbo / Redline and Gaiola de Lasers: lazy-compiled procedural stages. */
    private fun drawSignatureStage(s: VisualizerSettings, isTurbo: Boolean) {
        val prog = if (isTurbo) {
            if (turboDashProgram == 0) {
                turboDashProgram = runCatching { link(FULLSCREEN_VS, TurboDashShader.FRAGMENT) }
                    .onFailure {
                        Log.e("EternoStage", "Shader Painel Turbo indisponível", it)
                        EternoDiagnostics.record(appContext, "link:TURBO_DASH", s.scene.name, it)
                    }.getOrDefault(-1)
            }
            turboDashProgram
        } else {
            if (laserCageProgram == 0) {
                laserCageProgram = runCatching { link(FULLSCREEN_VS, LaserCageShader.FRAGMENT) }
                    .onFailure {
                        Log.e("EternoStage", "Shader Gaiola de Lasers indisponível", it)
                        EternoDiagnostics.record(appContext, "link:LASER_CAGE", s.scene.name, it)
                    }.getOrDefault(-1)
            }
            laserCageProgram
        }
        val controls = s.signatureStage.sanitized()
        if (prog < 0) {
            GLES30.glClearColor(.006f, .006f, .014f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            drawSignatureStageTitle(s, controls)
            return
        }
        if (controls.centerMode == ParedaoCenterMode.CAPA || controls.centerMode == ParedaoCenterMode.SS_CAPA) {
            coverArt.ensure(s.backgroundImageUri, s.centerText,
                albumArtPin ?: AlbumArtStore.current)
        }
        val logoReady = controls.centerMode == ParedaoCenterMode.LOGO &&
            s.centerLogoUri.isNotBlank() && coverLogo.ensure(s.centerLogoUri)
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val value = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((value * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        CoverArtSource.crop(coverArt.width, coverArt.height, coverCrop)
        val kickValid = beatOfflineReady && engine.kickAgeMs >= 0f
        val kickStrength = if (kickValid)
            (engine.kickConfidence * s.beatSyncImpact).coerceIn(0f, 1.5f) else 0f
        GLES30.glUseProgram(prog)
        applyCam(prog) // block 80 continuous camera
        texture(3, auraSpectrumTexture)
        uniform1i(prog, "uBands", 3)
        texture(4, coverArt.id)
        uniform1i(prog, "uCover", 4)
        texture(2, if (logoReady) coverLogo.id else coverArt.id)
        uniform1i(prog, "uLogo", 2)
        uniform1f(prog, "uHasLogo", if (logoReady) 1f else 0f)
        uniform1f(prog, "uLogoAspect", if (logoReady) coverLogo.aspect else 1f)
        uniform2f(prog, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform2f(prog, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(prog, "uTime", mediaTimeMs / 1000f)
        uniform1f(prog, "uKick", ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f, kickStrength))
        uniform1f(prog, "uKickAge", if (kickValid) engine.kickAgeMs * .001f else -1f)
        uniform1f(prog, "uKickStrength", kickStrength)
        uniform1f(prog, "uHat", beatFrame.hat.coerceIn(0f, 1f))
        uniform1f(prog, "uSnare", beatFrame.snare.coerceIn(0f, 1f))
        uniform1f(prog, "uDrop", beatFrame.drop.coerceIn(0f, 1f))
        uniform1f(prog, "uIntensity", beatFrame.intensity.coerceIn(0f, 1f))
        uniform1f(prog, "uSub", auraAudio.sub.coerceIn(0f, 1f))
        uniform1f(prog, "uHigh", (auraAudio.high + auraAudio.air * .3f).coerceIn(0f, 1f))
        uniform1f(prog, "uBeatPhase", beatFrame.beatPhase)
        uniform1f(prog, "uBassDrive", controls.bassDrive)
        uniform1f(prog, "uLight", controls.lightLevel)
        uniform1f(prog, "uAtmos", controls.atmosphere)
        uniform1f(prog, "uImpactFx", controls.impactFx)
        uniform1f(prog, "uCenterMode", when (controls.centerMode) {
            ParedaoCenterMode.SS -> 0f
            ParedaoCenterMode.CAPA -> 1f
            ParedaoCenterMode.SS_CAPA -> 2f
            ParedaoCenterMode.LOGO -> 3f
        })
        uniform1f(prog, "uDetail", if (s.quality == RenderQuality.ECO &&
            fixedMediaTimeUs == null) 0f else 1f)
        uniform1f(prog, "uCenterSize", controls.centerSize)
        uniform1f(prog, "uCenterY", controls.centerY)
        uniform1f(prog, "uBarsLength", controls.barsLength)
        val primary = controls.resolvedPrimary()
        val support = controls.resolvedSupport()
        uniform3f(prog, "uColor0", primary.red, primary.green, primary.blue)
        uniform3f(prog, "uColor1", support.red, support.green, support.blue)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        drawSignatureStageTitle(s, controls)
    }

    private fun drawSignatureStageTitle(s: VisualizerSettings, controls: SignatureStageControls) {
        if (titleProgram == 0 || !controls.showTitle) return
        val title = s.songTitle.trim().ifEmpty { s.centerText.trim() }
        val artist = s.songArtist.trim()
        if (title.isEmpty() && artist.isEmpty()) return
        drawStageFooterTitle(title, artist, controls.resolvedPrimary(),
            titleScale = controls.titleSize)
    }

    private fun drawStageFooterTitle(title: String, artist: String,
                                     tint: androidx.compose.ui.graphics.Color,
                                     titleScale: Float = 1f,
                                     pulseScale: Float = 1f,
                                     glow: Float = 0f,
                                     shakeX: Float = 0f,
                                     shakeY: Float = 0f) {
        val key = "$title\u0000$artist"
        if (key != cachedSongCard || songCardTexture == 0) {
            if (songCardTexture != 0)
                GLES30.glDeleteTextures(1, intArrayOf(songCardTexture), 0)
            songCardTexture = createSongCard(title, artist)
            cachedSongCard = key
        }
        if (songCardTexture == 0) return
        val portrait = height > width
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(titleProgram)
        applyCam(titleProgram) // block 80 continuous camera
        texture(2, songCardTexture)
        uniform1i(titleProgram, "uLogo", 2)
        uniform2f(titleProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(titleProgram, "uOpacity", 1f)
        uniform1f(titleProgram, "uReactive",
            .35f * beatFrame.beat.coerceIn(0f, 1f))
        // Title quad centre (short-side units, ParedaoLayout): over the
        // floor in 16:9 (approved MVP position), and in 9:16 lifted above
        // the TikTok caption zone and clear of the right button column.
        val layout = ParedaoLayout.frame(portrait)
        // Title fx (block 73): shake offset is in short-side units, the
        // title quad offset is twice that; a whisper of rotation sells it.
        uniform2f(titleProgram, "uOffset", shakeX * 2f,
            layout.titleCenterY * 2f + shakeY * 2f)
        uniform1f(titleProgram, "uScale",
            layout.titleScale * titleScale.coerceIn(0.6f, 1.6f) *
                pulseScale.coerceIn(0.8f, 1.3f))
        uniform1f(titleProgram, "uRotation", shakeX * 0.6f)
        uniform1f(titleProgram, "uSoftMask", 0f)
        uniform3f(titleProgram, "uTint", tint.red, tint.green, tint.blue)
        uniform1f(titleProgram, "uRecolor", 0f)
        uniform1f(titleProgram, "uIdentityGlow", glow.coerceIn(0f, 1.5f))
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }


    /**
     * Spectrum Circular (1.70.0): one clean mirrored bar ring around a disc.
     * Lazy-compiled like Paredão; a driver refusal leaves a dark frame with
     * the title instead of closing the studio.
     */
    private fun drawSpectrumRing(s: VisualizerSettings) {
        if (spectrumRingProgram == 0) {
            spectrumRingProgram = runCatching { link(FULLSCREEN_VS, SpectrumRingShader.FRAGMENT) }
                .onFailure {
                    Log.e("EternoSpectrum", "Shader Spectrum Circular indisponível", it)
                    EternoDiagnostics.record(appContext, "link:SPECTRUM_RING", s.scene.name, it)
                }.getOrDefault(-1)
        }
        val controls = s.spectrumRing.sanitized()
        if (spectrumRingProgram < 0) {
            GLES30.glClearColor(.006f, .007f, .016f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            drawSpectrumRingTitle(s, controls)
            return
        }
        if (controls.centerMode == SpectrumRingCenter.CAPA ||
            controls.stage.background == SpectrumRingBackground.CAPA_DESFOCADA ||
            (controls.centerFx.twoLogos &&
                controls.centerFx.secondSource == SpectrumRingSecondImage.CAPA)) {
            coverArt.ensure(s.backgroundImageUri, s.centerText,
                albumArtPin ?: AlbumArtStore.current)
        }
        val logoReady = s.centerLogoUri.isNotBlank() && coverLogo.ensure(s.centerLogoUri)
        val logo2Ready = controls.centerFx.twoLogos &&
            s.profileNameImageUri.isNotBlank() &&
            coverLogo2.ensure(s.profileNameImageUri)
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        if (spectrumPrevTexture == 0) spectrumPrevTexture = createAuraSpectrumTexture()
        fun uploadBands(textureId: Int, unit: Int, values: FloatArray) {
            auraSpectrumBytes.clear()
            for (i in 0 until 64) {
                val value = values[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                auraSpectrumBytes.put((value * 255f).toInt().toByte())
            }
            auraSpectrumBytes.flip()
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
                GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        }
        uploadBands(auraSpectrumTexture, 3, spectrumFrame)
        // Peak dots read the same bands a moment earlier (media time, so the
        // marker lands on the same frame in preview and MP4).
        uploadBands(spectrumPrevTexture, 7, spectrumHistory45)
        CoverArtSource.crop(coverArt.width, coverArt.height, coverCrop)
        val kickValid = beatOfflineReady && engine.kickAgeMs >= 0f
        val kickStrength = if (kickValid)
            (engine.kickConfidence * s.beatSyncImpact).coerceIn(0f, 1.5f) else 0f
        // 1.78.0: continuous bass joins the timestamped kick, so
        // the card reacts on every beat even when kick detection
        // misses (it felt stiff, "duro igual uma porta").
        val bassEnv = (0 until 8).maxOf {
            spectrumFrame[it].takeIf { v -> v.isFinite() } ?: 0f
        }.coerceIn(0f, 1f)
        val kickEnvelope = maxOf(ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f, kickStrength),
            bassEnv * 0.85f)
        val portrait = height > width
        val p = spectrumRingProgram
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        texture(3, auraSpectrumTexture)
        uniform1i(p, "uBands", 3)
        texture(7, spectrumPrevTexture)
        uniform1i(p, "uBandsPrev", 7)
        texture(4, coverArt.id)
        uniform1i(p, "uCover", 4)
        texture(5, if (logoReady) coverLogo.id else auraSpectrumTexture)
        uniform1i(p, "uLogoTex", 5)
        texture(8, if (logo2Ready) coverLogo2.id else auraSpectrumTexture)
        uniform1i(p, "uLogo2Tex", 8)
        val nameTexture = if (referenceNameTexture != 0) referenceNameTexture
            else crimsonTitleTexture
        texture(6, if (nameTexture != 0) nameTexture else auraSpectrumTexture)
        uniform1i(p, "uNameTex", 6)
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform2f(p, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(p, "uTime", mediaTimeMs / 1000f)
        uniform1f(p, "uBeat", beatFrame.beat.coerceIn(0f, 1f))
        uniform1f(p, "uKick", ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f, kickStrength))
        uniform1f(p, "uIntensity", beatFrame.intensity.coerceIn(0f, 1f))
        uniform1f(p, "uCenterY", SpectrumRingLayout.centerY(
            portrait, controls.size.centerOffsetY))
        uniform1f(p, "uRadius", SpectrumRingLayout.radius(
            portrait, controls.circleSize, controls.size.templateScale))
        uniform1f(p, "uMaxReach", SpectrumRingLayout.maxReach(
            portrait, controls.circleSize, controls.size.templateScale))
        uniform1f(p, "uBarCount", controls.barCount.toFloat())
        uniform1f(p, "uThickness", controls.barThickness)
        uniform1f(p, "uBarLength", controls.barLength)
        uniform1f(p, "uGlow", controls.glow * s.glowStrength.coerceIn(0f, 1.6f) / 0.55f)
        uniform1f(p, "uParticles",
            if (controls.stage.particlesOn) controls.particles else 0f)
        uniform1f(p, "uBassPunch", controls.bassPunch * s.bassStrength.coerceIn(0f, 1.6f) / 0.85f)
        uniform1f(p, "uMirrored", if (controls.mirrored) 1f else 0f)
        uniform1f(p, "uPeakDots", if (controls.peakDots) 1f else 0f)
        uniform1f(p, "uCenterMode", when (controls.centerMode) {
            SpectrumRingCenter.DISCO -> 0f
            SpectrumRingCenter.CAPA -> 1f
            SpectrumRingCenter.LOGO -> 2f
            SpectrumRingCenter.SS -> 3f
            SpectrumRingCenter.NENHUM -> 4f
        })
        // Block 72 customization: every grouped control reaches the shader.
        uniform1f(p, "uCenterScale", controls.size.centerScale)
        uniform1f(p, "uFill", controls.bars.fill)
        uniform1f(p, "uRoundTips", if (controls.bars.roundTips) 1f else 0f)
        uniform1f(p, "uDirection", when (controls.bars.direction) {
            SpectrumRingDirection.FORA -> 0f
            SpectrumRingDirection.DENTRO -> 1f
            SpectrumRingDirection.AMBOS -> 2f
        })
        uniform1f(p, "uSensitivity", controls.bars.sensitivity)
        uniform1f(p, "uAttack", controls.bars.attack)
        uniform1f(p, "uFall", controls.bars.fall)
        uniform1f(p, "uBarOpacity", controls.bars.opacity)
        uniform1f(p, "uGlowOpacity", controls.bars.glowOpacity)
        uniform1f(p, "uMinHeight", controls.bars.minHeight)
        uniform1f(p, "uGradientAmount", controls.colors.gradientAmount)
        // Rotation from media time only: preview and MP4 turn together.
        uniform1f(p, "uRotate", if (controls.motion.rotate)
            mediaTimeMs / 1000f * controls.motion.rotationSpeed * 0.35f else 0f)
        uniform1f(p, "uBgMode", when (controls.stage.background) {
            SpectrumRingBackground.PROFUNDIDADE -> 0f
            SpectrumRingBackground.PRETO -> 1f
            SpectrumRingBackground.CAPA_DESFOCADA -> 2f
        })
        uniform1f(p, "uCenterOpacity", controls.stage.centerOpacity)
        // Block 73: bass/drop shake, two centre images, pulse and glow.
        // All from media time + analysed audio: preview = MP4.
        val shake = SpectrumRingFx.shakeOffset(mediaTimeMs, kickEnvelope,
            controls.motion.shake)
        uniform2f(p, "uShakeOffset", shake.first, shake.second)
        uniform1f(p, "uTwoLogos", if (controls.centerFx.twoLogos) 1f else 0f)
        uniform1f(p, "uSecondSource", when (controls.centerFx.secondSource) {
            SpectrumRingSecondImage.LOGO2 -> 0f
            SpectrumRingSecondImage.CAPA -> 1f
            SpectrumRingSecondImage.NOME -> 2f
        })
        uniform1f(p, "uHasLogo2", if (logo2Ready) 1f else 0f)
        uniform1f(p, "uLogo2Aspect", if (logo2Ready) coverLogo2.aspect else 1f)
        uniform1f(p, "uLogoMix", SpectrumRingFx.transitionMix(mediaTimeMs,
            controls.centerFx.transitionSpeed,
            controls.centerFx.transitionOn))
        uniform1f(p, "uLogoTransStyle",
            when (controls.centerFx.transitionStyle) {
                SpectrumRingTransitionStyle.CROSSFADE -> 0f
                SpectrumRingTransitionStyle.ZOOM -> 1f
                SpectrumRingTransitionStyle.GIRO -> 2f
                SpectrumRingTransitionStyle.FLIP -> 3f
            })
        uniform1f(p, "uLogoPulseScale", SpectrumRingFx.logoPulseScale(
            kickEnvelope, beatFrame.beat, controls.centerFx.logoPulse))
        uniform1f(p, "uLogoGlowAmt", controls.centerFx.logoGlow)
        uniform1f(p, "uHasCover", if (coverArt.id != 0) 1f else 0f)
        uniform1f(p, "uHasLogo", if (logoReady) 1f else 0f)
        uniform1f(p, "uHasName", if (nameTexture != 0 && s.centerTextEnabled &&
            s.centerNameTextEnabled) 1f else 0f)
        uniform1f(p, "uLogoAspect", if (logoReady) coverLogo.aspect else 1f)
        uniform1f(p, "uLogoPeriod", s.logoPeriodSeconds)
        uniform1f(p, "uDetail", if (s.quality == RenderQuality.ECO &&
            fixedMediaTimeUs == null) 0f else 1f)
        val primary = controls.resolvedPrimary()
        val support = controls.resolvedSupport()
        val tip = controls.resolvedTip()
        uniform3f(p, "uColor0", primary.red, primary.green, primary.blue)
        uniform3f(p, "uColor1", support.red, support.green, support.blue)
        uniform3f(p, "uColorTip", tip.red, tip.green, tip.blue)
        val glowColor = controls.resolvedGlow()
        val gradientColor = controls.resolvedGradient()
        uniform3f(p, "uColorGlow", glowColor.red, glowColor.green, glowColor.blue)
        uniform3f(p, "uColorGradient",
            gradientColor.red, gradientColor.green, gradientColor.blue)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        drawSpectrumRingTitle(s, controls)
    }

    private fun drawSpectrumRingTitle(s: VisualizerSettings, controls: SpectrumRingControls) {
        if (titleProgram == 0 || !controls.showTitle) return
        val title = s.songTitle.trim().ifEmpty { s.centerText.trim() }
        val artist = s.songArtist.trim()
        if (title.isEmpty() && artist.isEmpty()) return
        // Title fx (block 73): beat pulse, glow and a light shake that
        // rides the same kick envelope as the ring, from media time.
        val kickValid = beatOfflineReady && engine.kickAgeMs >= 0f
        val kickEnvelope = ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f,
            if (kickValid) (engine.kickConfidence * s.beatSyncImpact)
                .coerceIn(0f, 1.5f) else 0f)
        val titleShake = SpectrumRingFx.shakeOffset(mediaTimeMs,
            kickEnvelope, controls.titleFx.shake * 0.7f)
        drawStageFooterTitle(title, artist, controls.resolvedSupport(),
            controls.stage.titleScale,
            pulseScale = SpectrumRingFx.titlePulseScale(kickEnvelope,
                beatFrame.beat, controls.titleFx.pulse),
            glow = controls.titleFx.glow,
            shakeX = titleShake.first, shakeY = titleShake.second)
    }


    /**
     * Player Caleidoscópio (1.74.0): glass card over the cover kaleidoscope.
     * Lazy-compiled like Paredão/Spectrum; a driver refusal leaves a dark
     * frame with the title instead of closing the studio. Every input is
     * media time + analysed audio, so preview and MP4 match.
     */
    private fun drawKaleidoPlayer(s: VisualizerSettings) {
        if (kaleidoProgram == 0) {
            kaleidoProgram = runCatching { link(FULLSCREEN_VS, KaleidoPlayerShader.FRAGMENT) }
                .onFailure {
                    Log.e("EternoKaleido", "Shader Player Caleidoscópio indisponível", it)
                    EternoDiagnostics.record(appContext, "link:KALEIDO_PLAYER", s.scene.name, it)
                }.getOrDefault(-1)
        }
        val controls = s.kaleidoPlayer.sanitized()
        if (kaleidoProgram < 0) {
            GLES30.glClearColor(.010f, .006f, .020f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (titleProgram != 0 && controls.text.showTitle) {
                val title = s.songTitle.trim().ifEmpty { s.centerText.trim() }
                if (title.isNotEmpty() || s.songArtist.isNotBlank())
                    drawStageFooterTitle(title, s.songArtist.trim(),
                        controls.resolvedAccent())
            }
            return
        }
        if (controls.background == KaleidoBackground.CALEIDOSCOPIO ||
            controls.background == KaleidoBackground.CAPA_DESFOCADA ||
            controls.artMode == KaleidoArtMode.CAPA) {
            coverArt.ensure(s.backgroundImageUri, s.centerText,
                albumArtPin ?: AlbumArtStore.current)
        }
        val logoReady = controls.artMode == KaleidoArtMode.LOGO &&
            s.centerLogoUri.isNotBlank() && coverLogo.ensure(s.centerLogoUri)
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val value = spectrumFrame[i].takeIf { it.isFinite() }
                ?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((value * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        CoverArtSource.crop(coverArt.width, coverArt.height, coverCrop)
        // Title, artist and the editable NOW PLAYING kicker share the
        // player text atlas (row 2 is uppercase + spaced, like the video).
        kaleidoText.ensure(s.songTitle, s.songArtist,
            controls.text.nowPlayingText)
        val tapeShift = beatSync.playerTape(mediaTimeMs * 1000L, coverPlayerTape)
        val duration = beatSync.trackDurationSeconds()
        val mediaSec = mediaTimeMs / 1000f
        val kickValid = beatOfflineReady && engine.kickAgeMs >= 0f
        val kickStrength = if (kickValid)
            (engine.kickConfidence * s.beatSyncImpact).coerceIn(0f, 1.5f) else 0f
        val kickEnvelope = ParedaoFrameLogic.kickEnvelope(
            if (kickValid) engine.kickAgeMs else -1f, kickStrength)
        val portrait = height > width
        val shake = KaleidoPlayerLogic.shakeOffset(mediaTimeMs, kickEnvelope,
            controls.motion.shake)
        // Fade runs over the exported window (hook) or the whole song.
        val window = hookWindowUs
        val fadeStart = (window?.get(0) ?: 0L) / 1_000_000f
        val fadeEnd = window?.get(1)?.div(1_000_000f)
            ?: if (duration > 0f) duration else Float.POSITIVE_INFINITY
        val p = kaleidoProgram
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        texture(3, auraSpectrumTexture)
        uniform1i(p, "uBands", 3)
        texture(4, coverArt.id)
        uniform1i(p, "uCover", 4)
        texture(5, if (logoReady) coverLogo.id else auraSpectrumTexture)
        uniform1i(p, "uLogoTex", 5)
        texture(6, kaleidoText.id)
        uniform1i(p, "uText", 6)
        uniform2f(p, "uAspect", width.toFloat(), height.toFloat())
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform1f(p, "uTime", mediaSec)
        uniform1f(p, "uBeat", beatFrame.beat.coerceIn(0f, 1f))
        uniform1f(p, "uKick", kickEnvelope)
        uniform1f(p, "uIntensity", beatFrame.intensity.coerceIn(0f, 1f))
        uniform1f(p, "uPortrait", if (portrait) 1f else 0f)
        uniform2f(p, "uCardHalf",
            KaleidoPlayerLogic.cardHalfW(portrait, controls.card.scale),
            KaleidoPlayerLogic.cardHalfH(portrait, controls.card.scale))
        uniform2f(p, "uCardCenter",
            controls.card.offsetX + shake.first,
            KaleidoPlayerLogic.centerY(portrait, controls.card.offsetY) +
                shake.second)
        uniform1f(p, "uCoverScale", controls.card.coverScale)
        uniform1f(p, "uGlass", controls.card.glass)
        uniform1f(p, "uBorderGlow", controls.card.borderGlow)
        uniform1f(p, "uBgMode", when (controls.background) {
            KaleidoBackground.CALEIDOSCOPIO -> 0f
            KaleidoBackground.CAPA_DESFOCADA -> 1f
            KaleidoBackground.PRETO -> 2f
            KaleidoBackground.GRADIENTE -> 3f
        })
        uniform4f(p, "uBackdrop", controls.backdrop.intensity,
            controls.backdrop.speed, controls.backdrop.mirrors.toFloat(),
            controls.backdrop.darkness)
        uniform4f(p, "uMotion", controls.motion.distort,
            controls.motion.rgbSplit,
            KaleidoPlayerLogic.pulseScale(kickEnvelope, beatFrame.beat,
                controls.motion.pulse),
            controls.motion.shake)
        uniform4f(p, "uWave", if (controls.wave.show) 1f else 0f,
            controls.wave.height,
            if (controls.wave.showProgress) 1f else 0f,
            if (controls.wave.showTimes) 1f else 0f)
        uniform4f(p, "uButtons", if (controls.buttons.heart) 1f else 0f,
            if (controls.buttons.previous) 1f else 0f,
            if (controls.buttons.pause) 1f else 0f,
            if (controls.buttons.next) 1f else 0f)
        uniform2f(p, "uButtons2", if (controls.buttons.earbuds) 1f else 0f,
            if (controls.buttons.volume) 1f else 0f)
        uniform1f(p, "uVolumeLevel", controls.buttons.volumeLevel)
        uniform4f(p, "uTextCtl",
            if (controls.text.showNowPlaying) 1f else 0f,
            if (controls.text.showEq) 1f else 0f,
            if (controls.text.showTitle) 1f else 0f,
            if (controls.text.showArtist) 1f else 0f)
        uniform1f(p, "uTitleScale", controls.text.titleScale)
        uniform1f(p, "uArtMode", when (controls.artMode) {
            KaleidoArtMode.CAPA -> 0f
            KaleidoArtMode.LOGO -> 1f
            KaleidoArtMode.SS -> 2f
        })
        uniform1f(p, "uHasCover", if (coverArt.id != 0) 1f else 0f)
        uniform1f(p, "uHasLogo", if (logoReady) 1f else 0f)
        uniform1f(p, "uLogoAspect", if (logoReady) coverLogo.aspect else 1f)
        uniform1f(p, "uProgress", CoverPlayerMath.progress(mediaSec, duration))
        uniform1f(p, "uElapsed", mediaSec.coerceAtLeast(0f))
        uniform1f(p, "uRemaining", (duration - mediaSec).coerceAtLeast(0f))
        GLES30.glUniform1fv(uniforms.loc(p, "uTape"), coverPlayerTape.size,
            coverPlayerTape, 0)
        uniform1f(p, "uTapeShift", tapeShift)
        uniform1f(p, "uFade", KaleidoPlayerLogic.fadeAlpha(mediaSec,
            fadeStart, fadeEnd, controls.fade))
        val accent = controls.resolvedAccent()
        val support = controls.resolvedSupport()
        val waveColor = controls.resolvedWave()
        uniform3f(p, "uAccent", accent.red, accent.green, accent.blue)
        uniform3f(p, "uSupport", support.red, support.green, support.blue)
        uniform3f(p, "uWaveColor", waveColor.red, waveColor.green,
            waveColor.blue)
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), kaleidoText.rowAspect[0],
            kaleidoText.rowAspect[1], kaleidoText.rowAspect[2],
            kaleidoText.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), kaleidoText.rowWidth[0],
            kaleidoText.rowWidth[1], kaleidoText.rowWidth[2],
            kaleidoText.rowWidth[3])
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** Feline · Avee Style: one pass for ears, rain, smoke, identity and grade. */
    /**
     * Feline v2: four passes modelled on the Avee scene stack (see
     * FelineAveeShader). Draws into whatever framebuffer was bound by the
     * caller, so the renderer's own bloom/composite still runs afterwards.
     */
    private fun drawFeline(s: VisualizerSettings) {
        if (felineProgram == 0) {
            felineProgram = runCatching {
                felineMaskProgram = link(FULLSCREEN_VS, FelineAveeShader.MASK)
                phonkMaskProgram = link(FULLSCREEN_VS, FelineAveeShader.MASK_LIQUID)
                felineComposeProgram = link(FULLSCREEN_VS, FelineAveeShader.COMPOSE)
                // Compiled separately: a driver problem here must never take the
                // approved Feline down with it (the scene falls back to it).
                rebornMaskProgram = runCatching { link(FULLSCREEN_VS, FelineRebornShader.MASK) }
                    .onFailure { Log.e("EternoFeline", "Máscara do Feline Reborn indisponível", it) }
                    .getOrDefault(0)
                rebornComposeProgram = runCatching { link(FULLSCREEN_VS, FelineRebornShader.COMPOSE) }
                    .onFailure { Log.e("EternoFeline", "Compose do Feline Reborn indisponível", it) }
                    .getOrDefault(0)
                // Rodada B: the Reborn's own atmosphere (grid, stars).
                rebornAtmosProgram = runCatching { link(FULLSCREEN_VS, FelineRebornShader.ATMOS) }
                    .onFailure { Log.w("EternoFeline", "ATMOS do Reborn indisponível, fundo do Feline", it) }
                    .getOrDefault(0)
                // Rodada D: effects layer over the composed Reborn frame.
                rebornFxProgram = runCatching { link(FULLSCREEN_VS, FelineRebornShader.FX) }
                    .onFailure { Log.e("EternoFeline", "FX do Reborn indisponível", it) }
                    .getOrDefault(0)
                cyberMaskProgram = runCatching { link(FULLSCREEN_VS, CyberReactorShader.MASK) }
                    .onFailure { Log.e("EternoCyber", "Máscara do Cyber Reactor indisponível", it) }
                    .getOrDefault(0)
                cyberComposeProgram = runCatching { link(FULLSCREEN_VS, CyberReactorShader.COMPOSE) }
                    .onFailure { Log.e("EternoCyber", "Compose do Cyber Reactor indisponível", it) }
                    .getOrDefault(0)
                felinePostProgram = link(FULLSCREEN_VS, FelineAveeShader.POST)
                // Optional: without it there are simply no sparks.
                sparkProgram = runCatching { link(Particles2Shader.VS, Particles2Shader.FS) }
                    .onFailure { Log.w("EternoFeline", "Faíscas indisponíveis", it) }
                    .getOrDefault(0)
                // Optional: if this one fails, COMPOSE computes the layers inline.
                felineAtmosProgram = runCatching { link(FULLSCREEN_VS, FelineAveeShader.ATMOS) }
                    .onFailure { Log.w("EternoFeline", "ATMOS indisponível, fundo inline", it) }
                    .getOrDefault(0)
                1
            }.onFailure { Log.e("EternoFeline", "Feline shaders indisponíveis", it) }
                .getOrDefault(-1)
        }
        val previousFbo = IntArray(1)
        val viewport = IntArray(4)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, previousFbo, 0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, viewport, 0)
        val fullW = viewport[2].coerceAtLeast(2)
        val fullH = viewport[3].coerceAtLeast(2)
        val maskDiv = if (felineLite) 3 else 2
        val glowDiv = if (felineLite) 6 else 4
        if (felineProgram > 0 && (felineCompose?.w != fullW || felineCompose?.h != fullH ||
                felineMask?.w != max(2, fullW / maskDiv))) {
            listOf(felineMask, felineGlowA, felineGlowB, felineCompose, felineAtmos,
                felineGlowWideA, felineGlowWideB).forEach { it?.destroy() }
            // 522: a second, wider glow level (1/16 of the area of the first).
            felineGlowWideA = GpuTarget.create(max(2, fullW / (glowDiv * 4)), max(2, fullH / (glowDiv * 4)))
            felineGlowWideB = GpuTarget.create(max(2, fullW / (glowDiv * 4)), max(2, fullH / (glowDiv * 4)))
            felineAtmos = GpuTarget.create(max(2, fullW / 4), max(2, fullH / 4))
            felineMask = GpuTarget.create(max(2, fullW / maskDiv), max(2, fullH / maskDiv))
            felineGlowA = GpuTarget.create(max(2, fullW / glowDiv), max(2, fullH / glowDiv))
            felineGlowB = GpuTarget.create(max(2, fullW / glowDiv), max(2, fullH / glowDiv))
            felineCompose = GpuTarget.create(fullW, fullH)
            rebornFx?.destroy()
            rebornFx = null
        }
        val mask = felineMask
        val glowA = felineGlowA
        val glowB = felineGlowB
        val compose = felineCompose
        // Rodada D: the FX layer only allocates its full-res target when used.
        val isRebornLike = s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR
        val fxOn = isRebornLike && rebornFxProgram != 0 &&
            // Mirror, VHS and sweep now live in COMPOSE, each on its own layer (0.9.22.0).
            (s.rebornDistortion > 0f || s.rebornGlitch > 0f || s.rebornEmbers > 0f)
        // ECO: half-size FX target (the post pass upscales it). 4× fewer pixels on the
        // only full-res pass of the Reborn; the effects are soft by nature, so it holds.
        val fxW = max(2, fullW / s.quality.fxDivisor)
        val fxH = max(2, fullH / s.quality.fxDivisor)
        if (fxOn && (rebornFx?.w != fxW || rebornFx?.h != fxH)) {
            rebornFx?.destroy()
            rebornFx = GpuTarget.create(fxW, fxH)
        }
        if (felineProgram < 0 || mask == null || glowA == null || glowB == null || compose == null) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previousFbo[0])
            GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
            GLES30.glClearColor(.004f, .001f, .003f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        // ---- Audio inputs ----
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val v = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((v * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        // Four Avee audio providers (capture 100/131/151/200 ms), one row each.
        val now = beatFrame.mediaTimeUs
        val hasLow = beatSync.sampleLow(now, felineLowHist)
        if (felineLowTexture == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            felineLowTexture = ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, felineLowTexture)
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, LOW_BINS, LOW_LAYERS, 0,
                GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        }
        felineLowBytes.clear()
        for (v in felineLowHist) felineLowBytes.put((v.coerceIn(0f, 1f) * 255f).toInt().toByte())
        felineLowBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE7)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, felineLowTexture)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, LOW_BINS, LOW_LAYERS,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, felineLowBytes)

        val background = s.composition.layer(LayerId.BACKGROUND).at(mediaTimeMs)
        val spectrum = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
        val title = s.composition.layer(LayerId.TITLE).at(mediaTimeMs)
        val audio = CompositionAudio.sample(spectrum, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val controls = s.crimson.sanitized()
        val particles = s.composition.layer(LayerId.PARTICLES).at(mediaTimeMs)
        // Logo image and name/text are separate switches: either one can be
        // turned off without hiding the other (with both on they alternate).
        val identityOn = s.centerTextEnabled && title.visible
        val logoA = if (identityOn && s.centerLogoEnabled) crimsonLogoTexture else 0
        val logoB = if (!identityOn || !s.centerNameTextEnabled) 0 else
            if (referenceNameTexture != 0) referenceNameTexture else crimsonTitleTexture
        val beat = (if (hasLow || beatFrame.beat > 0f) beatFrame.beat else engine.beat * .6f)
            .coerceIn(0f, 1f)
        val impact = controls.kickRippleLevel * s.beatSyncImpact
        // Rodada B: slow dolly on media time, so preview and MP4 match exactly.
        val dolly = if ((s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR) &&
            s.rebornDolly > 0f)
            1f + s.rebornDolly * 0.07f * sin(now / 1_000_000f * 0.45f) else 1f
        val scale = (s.radius / .39f * spectrum.scale * dolly).coerceIn(.3f, 2.5f)
        // Rodada C: the shot list rewrites shape/background/accent at each cut,
        // as a pure function of media time (same frame in preview and MP4).
        val baseLook = RebornLook(s.rebornShape, s.rebornBackground, s.rebornAccent)
        val look = if ((s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR) &&
            s.rebornSequence)
            RebornSequence.lookAt(now / 1_000_000f, s.rebornSequenceSeconds, baseLook)
        else baseLook
        val kickAge = if (engine.kickAgeMs >= 0f) engine.kickAgeMs * .001f else -1f
        val time = engine.time * s.sceneSpeed
        // Rodada A: the drop collapse reads the shared event bus, so the same
        // analyzed drop lands on the same frame in preview and in the MP4.
        val dropEnv = if (s.rebornDropCollapse)
            beatSync.events().envelope(MusicEventKind.DROP, now,
                FelineRebornShader.DROP_RESPONSE).coerceIn(0f, 1f)
        else 0f
        GLES30.glDisable(GLES30.GL_BLEND)

        EffectCostMeter.beginFrame()
        // ---- 1. Mask: stacked mirrored circular bars + disc ----
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, mask.fbo)
        GLES30.glViewport(0, 0, mask.w, mask.h)
        var p = when (s.scene) {
            StudioScene.PHONK_PULSE -> phonkMaskProgram
            // Fallback keeps the scene usable if only the new shader failed to link.
            StudioScene.FELINE_REBORN -> if (rebornMaskProgram > 0) rebornMaskProgram else felineMaskProgram
            StudioScene.CYBER_REACTOR -> if (cyberMaskProgram > 0) cyberMaskProgram else felineMaskProgram
            else -> felineMaskProgram
        }
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1f(p, "uKick", audio.kick.coerceIn(0f, 1f))
        uniform1f(p, "uKickAge", kickAge)
        uniform1f(p, "uIntensity", beatFrame.intensity.coerceIn(0f, 1f))
        uniform1i(p, "uLowHist", 7)
        uniform1i(p, "uBands", 3)
        uniform1f(p, "uHasLow", if (hasLow) 1f else 0f)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        uniform2f(p, "uOffset", spectrum.x, spectrum.y)
        uniform1f(p, "uScale", scale)
        uniform1f(p, "uEarLevel", controls.ringLevel)
        uniform1f(p, "uBeat", beat)
        uniform1f(p, "uMediaSec", now / 1_000_000f)
        // Bar width for Feline Reborn; ignored by the other mask shaders.
        uniform1f(p, "uThickness", s.thickness)
        uniform1f(p, "uShape", when (look.shape) {
            RebornShape.BARS -> 0f
            RebornShape.WAVE -> 1f
            RebornShape.DOTS -> 2f
        })
        uniform1f(p, "uPeak", if (s.rebornPeakHold) 1f else 0f)
        uniform1f(p, "uDrop", dropEnv)
        if (s.scene != StudioScene.PHONK_PULSE) uploadEars(p, s)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        EffectCostMeter.endPass(0)
        // ---- 2. Halo: Gaussian blur twice at quarter resolution ----
        // Light preview: one wider pass pair on a smaller buffer gives the same
        // halo radius in screen space at roughly a quarter of the cost.
        if (felineLite) {
            blurPass(mask.texture, glowA, 2f / glowA.w, 0f, 0)
            blurPass(glowA.texture, glowB, 0f, 2f / glowB.h, 0)
        } else {
            blurPass(mask.texture, glowA, 2f / glowA.w, 0f, 0)
            blurPass(glowA.texture, glowB, 0f, 2f / glowB.h, 0)
            blurPass(glowB.texture, glowA, 4f / glowA.w, 0f, 0)
            blurPass(glowA.texture, glowB, 0f, 4f / glowB.h, 0)
        }

        // ---- 2a. Deep glow: wide level blurred from the first halo ----
        val wideA = felineGlowWideA
        val wideB = felineGlowWideB
        val wideOn = wideA != null && wideB != null && !felineLite
        if (wideOn) {
            blurPass(glowB.texture, wideA!!, 2f / wideA.w, 0f, 0)
            blurPass(wideA.texture, wideB!!, 0f, 2f / wideB.h, 0)
        }

        EffectCostMeter.endPass(1)
        // ---- 2b. Atmosphere: background + fog at quarter resolution ----
        // They are low-frequency noise; drawing them at 1/16 of the pixels is
        // visually the same and removes most of COMPOSE's per-pixel noise work.
        val atmos = felineAtmos
        // Reborn with Grid/Stars uses its own background pass (Rodada B).
        val rebornAtmos = (s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR) &&
            look.background != RebornBackground.ATMOS && rebornAtmosProgram != 0
        val atmosProgram = if (rebornAtmos) rebornAtmosProgram else felineAtmosProgram
        val atmosOn = atmos != null && atmosProgram != 0
        if (atmosOn) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, atmos!!.fbo)
            GLES30.glViewport(0, 0, atmos.w, atmos.h)
            texture(4, if (felineBackgroundTexture != 0) felineBackgroundTexture else auraSpectrumTexture)
            p = atmosProgram
            GLES30.glUseProgram(p)
            identityCam(p) // block 80 continuous camera
            uniform1i(p, "uBg", 4)
            uniform1f(p, "uHasBg", if (felineBackgroundTexture != 0) 1f else 0f)
            uniform1f(p, "uBgMirror", if (s.backgroundMirrored) 1f else 0f)
            uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
            uniform1f(p, "uTime", time)
            uniform1f(p, "uMotion", controls.motionLevel)
            if (rebornAtmos) {
                uniform1f(p, "uBgMode", when (look.background) {
                    RebornBackground.GRID -> 1f
                    RebornBackground.STARS -> 2f
                    else -> 0f
                })
                uniform1f(p, "uBeat", beat)
            }
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }

        EffectCostMeter.endPass(2)
        // ---- 3. Compose ----
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, compose.fbo)
        GLES30.glViewport(0, 0, compose.w, compose.h)
        texture(0, mask.texture)
        texture(1, glowB.texture)
        texture(4, if (felineBackgroundTexture != 0) felineBackgroundTexture else auraSpectrumTexture)
        texture(5, if (logoA != 0) logoA else auraSpectrumTexture)
        texture(6, if (logoB != 0) logoB else auraSpectrumTexture)
        texture(2, if (atmosOn) atmos!!.texture else auraSpectrumTexture)
        texture(8, if (wideOn) wideB!!.texture else glowB.texture)
        val palette = s.artPalette()
        p = when {
            s.scene == StudioScene.CYBER_REACTOR && cyberComposeProgram > 0 -> cyberComposeProgram
            s.scene == StudioScene.FELINE_REBORN && rebornComposeProgram > 0 -> rebornComposeProgram
            else -> felineComposeProgram
        }
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        uniform1i(p, "uMask", 0)
        uniform1i(p, "uGlow", 1)
        uniform1i(p, "uBg", 4)
        uniform1i(p, "uLogoA", 5)
        uniform1i(p, "uLogoB", 6)
        uniform1i(p, "uAtmos", 2)
        uniform1i(p, "uGlowWide", 8)
        uniform1f(p, "uHasAtmos", if (atmosOn) 1f else 0f)
        if (p == rebornComposeProgram || p == cyberComposeProgram) {
            // 0.9.22.0: background-only kaleidoscope and VHS, sweep on the logos only.
            uniform1f(p, "uMirror", s.rebornMirror)
            uniform1f(p, "uScan", s.rebornScan)
            uniform1f(p, "uSweep", s.rebornSweep)
            val top = s.artPalette().top
            uniform3f(p, "uSweepColor", top.red, top.green, top.blue)
        }
        uniform1f(p, "uFlash", if (s.beatFlash > 0f)
            (beatSync.flashAt(beatFrame.mediaTimeUs) * s.beatFlash * FlashPlan.COMFORT_MAX *
                s.effectStack.gain(StackEffect.FLASH))
                .coerceIn(0f, FlashPlan.COMFORT_MAX) else 0f)
        uniform1f(p, "uBgMirror", if (s.backgroundMirrored) 1f else 0f)
        uniform1f(p, "uHasBg", if (felineBackgroundTexture != 0) 1f else 0f)
        uniform1f(p, "uHasLogoA", if (logoA != 0) 1f else 0f)
        uniform1f(p, "uHasLogoB", if (logoB != 0) 1f else 0f)
        uniform1f(p, "uLogoBIsText", if (logoB != 0 && referenceNameTexture == 0) 1f else 0f)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        uniform2f(p, "uOffset", spectrum.x, spectrum.y)
        uniform2f(p, "uMaskPixel", 1f / mask.w, 1f / mask.h)
        uniform1f(p, "uScale", scale)
        uniform1f(p, "uThickness", s.thickness)
        uniform1f(p, "uTime", time)
        uniform1f(p, "uMediaSec", mediaTimeMs / 1000f)
        uniform1f(p, "uLogoPeriod", s.logoPeriodSeconds)
        uniform1f(p, "uBeat", beat)
        uniform1f(p, "uIntensity", beatFrame.intensity.coerceIn(0f, 1f))
        uniform1f(p, "uKick", audio.kick.coerceIn(0f, 1f))
        uniform1f(p, "uKickAge", kickAge)
        rain.step(mediaTimeMs * 1000L, beatFrame.intensity, beat, audio.kick, mediaTimeMs / 1000f)
        uniform1f(p, "uRainPhase", rain.fall)
        uniform1f(p, "uWindPhase", rain.wind)
        uniform1f(p, "uRainLevel",
            if (s.particlesEnabled && particles.visible) controls.particleLevel *
                particles.opacity else 0f)
        uniform1f(p, "uSmokeLevel", controls.atmosphereLevel)
        uniform1f(p, "uLogoScale", controls.logoScale * title.scale)
        uniform1f(p, "uLogoScaleB", controls.secondLogoScale * title.scale)
        uniform1f(p, "uImpact", impact)
        uniform1f(p, "uMotion", controls.motionLevel)
        uniform1f(p, "uLayerOpacity", background.opacity)
        uniform1f(p, "uSpectrumOpacity", if (spectrum.visible) spectrum.opacity else 0f)
        uniform1f(p, "uFloor", if (s.rebornFloorReflection) 1f else 0f)
        // Rodada C: the palette stays the approved one unless the user asks for
        // the accent stop or the hue drift (both Reborn-only).
        val accent = look.accent.color
        val reborn = s.scene == StudioScene.FELINE_REBORN || s.scene == StudioScene.CYBER_REACTOR
        uniform1f(p, "uAccent", if (reborn) s.rebornAccentMix else 0f)
        uniform1f(p, "uHue", if (reborn) s.rebornHueDrift else 0f)
        uniform3f(p, "uAccentColor", accent.red, accent.green, accent.blue)
        uniform3f(p, "uColor0", palette.top.red, palette.top.green, palette.top.blue)
        uniform3f(p, "uColor1", palette.middle.red, palette.middle.green, palette.middle.blue)
        uniform3f(p, "uColor2", palette.bottom.red, palette.bottom.green, palette.bottom.blue)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        // ---- 3b. Sparks (534), additive into the composed frame, before the camera ----
        val sparkGain = s.effectStack.gain(StackEffect.SPARKS)
        if (sparkProgram > 0 && s.sparkEmitter != SparkEmitter.OFF && s.sparkDensity * sparkGain > 0f) {
            val bursts = beatSync.sparkBursts(beatFrame.mediaTimeUs, sparkAge, sparkStrength, sparkSeed)
            if (bursts > 0) {
                val sp = sparkProgram
                GLES30.glUseProgram(sp)
                val aspect = fullW.toFloat() / fullH.coerceAtLeast(1)
                uniform2f(sp, "uAspect", fullW.toFloat(), fullH.toFloat())
                uniform2f(sp, "uCenter", spectrum.x * aspect, spectrum.y)
                uniform1f(sp, "uR", .25f * scale)
                GLES30.glUniform1i(uniforms.loc(sp, "uEmitter"),
                    if (s.sparkEmitter == SparkEmitter.DISC) 1 else 2)
                GLES30.glUniform1i(uniforms.loc(sp, "uBursts"), bursts)
                GLES30.glUniform1fv(uniforms.loc(sp, "uAge"), bursts, sparkAge, 0)
                GLES30.glUniform1fv(uniforms.loc(sp, "uStrength"), bursts, sparkStrength, 0)
                GLES30.glUniform1fv(uniforms.loc(sp, "uSeed"), bursts, sparkSeed, 0)
                uniform1f(sp, "uDensity", s.sparkDensity * sparkGain * impact.coerceIn(0f, 1.5f))
                uniform3f(sp, "uColorHot", 1f, .94f, .86f)
                uniform3f(sp, "uColorMid", palette.top.red, palette.top.green, palette.top.blue)
                uniform3f(sp, "uColorEnd", palette.bottom.red * .4f, palette.bottom.green * .4f, palette.bottom.blue * .4f)
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
                GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, 6, bursts * SparkBursts.PER_BURST)
                GLES30.glDisable(GLES30.GL_BLEND)
            }
        }

        // Composition ends here; the FX layer below is timed on its own line.
        EffectCostMeter.endPass(3)

        // ---- 3c. Reborn FX (Rodada D): glass, glitch and embers ----
        val fxTarget = if (fxOn) rebornFx else null
        if (fxTarget != null) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fxTarget.fbo)
            GLES30.glViewport(0, 0, fxTarget.w, fxTarget.h)
            texture(0, compose.texture)
            p = rebornFxProgram
            GLES30.glUseProgram(p)
            identityCam(p) // block 80 continuous camera
            uniform1i(p, "uSrc", 0)
            uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
            uniform1f(p, "uTime", time)
            uniform1f(p, "uMediaSec", mediaTimeMs / 1000f)
            uniform1f(p, "uBeat", beat)
            uniform1f(p, "uKick", audio.kick.coerceIn(0f, 1f))
            uniform1f(p, "uDistort", s.rebornDistortion)
            uniform1f(p, "uGlitch", s.rebornGlitch)
            uniform1f(p, "uEmbers", s.rebornEmbers)
            uniform3f(p, "uEmberColor", palette.middle.red, palette.middle.green,
                palette.middle.blue)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }

        EffectCostMeter.endPass(4)
        // ---- 4. Beat post (zoom, radial motion blur, shake, RGB split) ----
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previousFbo[0])
        GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        texture(0, (fxTarget ?: compose).texture)
        p = felinePostProgram
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uScene", 0)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        PostCamera.compute(mediaTimeMs / 1000f, time, beat, audio.kick.coerceIn(0f, 1f), kickAge,
            beatFrame.snare, impact, controls.motionLevel, s.cameraPreset, postCamera, s.effectStack)
        CinemaEngine.compute(mediaTimeMs / 1000f, beat, audio.kick.coerceIn(0f, 1f), kickAge,
            dropEnv, s.cinemaMode, s.cinemaFlare, s.cinemaBars, s.quality, cinemaParams)
        uniform2f(p, "uShake", postCamera[0] + cinemaParams[4], postCamera[1] + cinemaParams[5])
        uniform1f(p, "uRoll", postCamera[2])
        uniform1f(p, "uZoom", postCamera[3] + cinemaParams[6])
        uniform1f(p, "uAmount", postCamera[4])
        uniform2f(p, "uSplit", postCamera[5], postCamera[6])
        uniform2f(p, "uVel", postCamera[7], postCamera[8])
        uniform1f(p, "uImpactFrame", if (s.impactFrames) beatSync.impactAt(beatFrame.mediaTimeUs) *
            s.effectStack.gain(StackEffect.IMPACT).coerceIn(0f, 1f) else 0f)
        uniform1f(p, "uCinemaFlare", cinemaParams[0])
        uniform3f(p, "uCinemaFlareColor", cinemaParams[1], cinemaParams[2], cinemaParams[3])
        uniform1f(p, "uCinemaCa", cinemaParams[7])
        uniform1f(p, "uCinemaFilmic", cinemaParams[8])
        uniform1f(p, "uCinemaLetterbox", cinemaParams[9])
        uniform2f(p, "uFilmGrade", 0f, 0f)
        GLES30.glUniform4f(uniforms.loc(p, "uFilmTint"), 0f, 0f, 0f, 0f)
        uniform4f(p, "uDrop", 0f, 0f, 0f, -1f)
        uniform4f(p, "uDropTint", 0f, 0f, 0f, 0f)
        uniform1f(p, "uMirror", 0f)
        uniform1f(p, "uCinemaDrop", dropEnv)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        EffectCostMeter.endPass(5)
        EffectCostMeter.endFrame()
    }

    /**
     * Eterno Studio 1.0 Generative World pipeline: single-pass SDF/raymarched/warped
     * world driven by 4 physical audio bands -> shared POST (PostCamera + CinemaEngine).
     */
    private fun drawGenerativeWorld(s: VisualizerSettings) {
        if (generativeWorldProgram == 0) {
            generativeWorldProgram = runCatching { link(FULLSCREEN_VS, GenerativeWorldShader.FRAGMENT) }
                .onFailure { Log.e("EternoWorld", "Generative world shader unavailable", it) }
                .getOrDefault(-1)
        }
        if (felinePostProgram == 0) {
            felinePostProgram = runCatching { link(FULLSCREEN_VS, FelineAveeShader.POST) }
                .onFailure { Log.e("EternoWorld", "POST shader unavailable", it) }
                .getOrDefault(-1)
        }
        if (generativeWorldProgram <= 0 || felinePostProgram <= 0) {
            GLES30.glClearColor(.02f, .015f, .01f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        val previousFbo = IntArray(1)
        val viewport = IntArray(4)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, previousFbo, 0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, viewport, 0)
        val fullW = max(16, viewport[2])
        val fullH = max(16, viewport[3])
        val scaleDiv = if (s.quality == RenderQuality.ECO) 2 else 1
        val targetW = max(16, fullW / scaleDiv)
        val targetH = max(16, fullH / scaleDiv)
        if (felineCompose == null || felineCompose?.w != targetW || felineCompose?.h != targetH) {
            felineCompose?.destroy()
            felineCompose = GpuTarget.create(targetW, targetH)
        }
        val compose = felineCompose ?: return

        val now = beatFrame.mediaTimeUs
        val mediaSec = mediaTimeMs / 1000f
        val time = engine.time * s.sceneSpeed
        val kickAge = if (engine.kickAgeMs >= 0f) engine.kickAgeMs * .001f else -1f
        val dropEnv = beatSync.events().envelope(MusicEventKind.DROP, now,
            FelineRebornShader.DROP_RESPONSE).coerceIn(0f, 1f)
        val audio = CompositionAudio.sample(
            s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs),
            engine.bass, engine.beat, beatFrame.snare, beatFrame.hat, beatFrame.drop
        )
        AudioBandSplitter.split(spectrumFrame, audio.kick, beatFrame.snare, beatFrame.hat, audioBands4)
        val controls = s.crimson.sanitized()
        val title = s.composition.layer(LayerId.TITLE).at(mediaTimeMs)
        val identityOn = s.centerTextEnabled && title.visible
        val logoA = if (identityOn && s.centerLogoEnabled) crimsonLogoTexture else 0
        val logoB = if (!identityOn || !s.centerNameTextEnabled) 0 else
            if (referenceNameTexture != 0) referenceNameTexture else crimsonTitleTexture
        val beat = (if (beatFrame.beat > 0f) beatFrame.beat else engine.beat * .6f).coerceIn(0f, 1f)
        val impact = controls.kickRippleLevel * s.beatSyncImpact
        val palette = s.artPalette()

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, compose.fbo)
        GLES30.glViewport(0, 0, compose.w, compose.h)
        texture(5, if (logoA != 0) logoA else auraSpectrumTexture)
        texture(6, if (logoB != 0) logoB else auraSpectrumTexture)
        var p = generativeWorldProgram
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        uniform1i(p, "uWorld", s.generativeWorld.ordinal)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        uniform1f(p, "uMediaSec", mediaSec)
        GLES30.glUniform4f(
            uniforms.loc(p, "uAudio4"),
            audioBands4[0], audioBands4[1], audioBands4[2], audioBands4[3]
        )
        uniform1f(p, "uKickAge", kickAge)
        uniform1f(p, "uDrop", dropEnv)
        uniform1f(p, "uEnergy", s.worldEnergy)
        uniform1f(p, "uChaos", s.worldChaos)
        uniform1f(p, "uQuality", when (s.quality) {
            RenderQuality.ECO -> 0f
            RenderQuality.BALANCED -> 0.5f
            RenderQuality.HIGH -> 1f
        })
        uniform3f(p, "uColor0", palette.top.red, palette.top.green, palette.top.blue)
        uniform3f(p, "uColor1", palette.middle.red, palette.middle.green, palette.middle.blue)
        uniform3f(p, "uColor2", palette.bottom.red, palette.bottom.green, palette.bottom.blue)
        uniform1f(p, "uFlash", if (s.beatFlash > 0f)
            (beatSync.flashAt(now) * s.beatFlash * FlashPlan.COMFORT_MAX *
                s.effectStack.gain(StackEffect.FLASH)).coerceIn(0f, FlashPlan.COMFORT_MAX) else 0f)
        uniform1i(p, "uLogoA", 5)
        uniform1i(p, "uLogoB", 6)
        uniform1f(p, "uHasLogoA", if (logoA != 0) 1f else 0f)
        uniform1f(p, "uHasLogoB", if (logoB != 0) 1f else 0f)
        uniform1f(p, "uLogoPeriod", s.logoPeriodSeconds)
        uniform1f(p, "uLogoScale", controls.logoScale * title.scale)
        uniform1f(p, "uLogoScaleB", controls.secondLogoScale * title.scale)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

        // Shared POST pass: PostCamera + Cinema Engine + EffectStack + Impact Frame.
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previousFbo[0])
        GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        texture(0, compose.texture)
        p = felinePostProgram
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uScene", 0)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        PostCamera.compute(mediaSec, time, beat, audio.kick.coerceIn(0f, 1f), kickAge,
            beatFrame.snare, impact, controls.motionLevel, s.cameraPreset, postCamera, s.effectStack)
        CinemaEngine.compute(mediaSec, beat, audio.kick.coerceIn(0f, 1f), kickAge,
            dropEnv, s.cinemaMode, s.cinemaFlare, s.cinemaBars, s.quality, cinemaParams)
        uniform2f(p, "uShake", postCamera[0] + cinemaParams[4], postCamera[1] + cinemaParams[5])
        uniform1f(p, "uRoll", postCamera[2])
        uniform1f(p, "uZoom", postCamera[3] + cinemaParams[6])
        uniform1f(p, "uAmount", postCamera[4])
        uniform2f(p, "uSplit", postCamera[5], postCamera[6])
        uniform2f(p, "uVel", postCamera[7], postCamera[8])
        uniform1f(p, "uImpactFrame", if (s.impactFrames) beatSync.impactAt(now) *
            s.effectStack.gain(StackEffect.IMPACT).coerceIn(0f, 1f) else 0f)
        uniform1f(p, "uCinemaFlare", cinemaParams[0])
        uniform3f(p, "uCinemaFlareColor", cinemaParams[1], cinemaParams[2], cinemaParams[3])
        uniform1f(p, "uCinemaCa", cinemaParams[7])
        uniform1f(p, "uCinemaFilmic", cinemaParams[8])
        uniform1f(p, "uCinemaLetterbox", cinemaParams[9])
        uniform2f(p, "uFilmGrade", 0f, 0f)
        GLES30.glUniform4f(uniforms.loc(p, "uFilmTint"), 0f, 0f, 0f, 0f)
        uniform4f(p, "uDrop", 0f, 0f, 0f, -1f)
        uniform4f(p, "uDropTint", 0f, 0f, 0f, 0f)
        uniform1f(p, "uMirror", 0f)
        uniform1f(p, "uCinemaDrop", dropEnv)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    /** YouTube end screen (1.14.0): one premultiplied pass into [fbo], from media time only. */
    private fun drawCoverEndScreen(c: CoverStageControls, fbo: Int, w: Int, h: Int) {
        val mediaSec = mediaTimeMs / 1000f
        val duration = beatSync.trackDurationSeconds()
        // Not on screen yet (or after a seek back): no atlas kept for the rest of the song.
        if (CoverEndScreen.fades(c, mediaSec, duration, coverEndFade) <= 0f) { coverEndText.release(); return }
        if (coverEndProgram == 0) {
            coverEndProgram = runCatching { link(FULLSCREEN_VS, CoverEndScreenShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "End screen shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverEndProgram
        if (p <= 0) return
        // Its own attribute-less draw needs a VAO even when the stage pass did not run
        // (background layer hidden, stage shader refused).
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        coverEndText.ensure(c.endText, c.endSubText, "", emptyTitle = "")
        if (c.endAccentHex != coverEndAccentHex) {
            coverEndAccentHex = c.endAccentHex
            val rgb = StudioHex.color(c.endAccentHex, androidx.compose.ui.graphics.Color.White)
            coverEndAccent[0] = rgb.red; coverEndAccent[1] = rgb.green; coverEndAccent[2] = rgb.blue
        }
        CoverEndScreen.layout(c.endLayout, w.toFloat() / max(1, h), coverEndLayout)
        val l = coverEndLayout
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, coverEndText.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        uniform1f(p, "uDim", c.endDim)
        GLES30.glUniform4f(uniforms.loc(p, "uFade"),
            coverEndFade[0], coverEndFade[1], coverEndFade[2], coverEndFade[3])
        GLES30.glUniform4f(uniforms.loc(p, "uVideoA"), l[0], l[1], l[2], l[3])
        GLES30.glUniform4f(uniforms.loc(p, "uVideoB"), l[4], l[5], l[6], l[7])
        uniform3f(p, "uSub", l[8], l[9], l[10])
        GLES30.glUniform4f(uniforms.loc(p, "uTexts"), l[12], l[13], l[14], l[15])
        uniform1f(p, "uGuides", if (c.endGuides) 1f else 0f)
        uniform3f(p, "uAccent", coverEndAccent[0], coverEndAccent[1], coverEndAccent[2])
        uniform1f(p, "uTime", mediaSec)
        val t = coverEndText
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), t.rowAspect[0], t.rowAspect[1], t.rowAspect[2], t.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), t.rowWidth[0], t.rowWidth[1], t.rowWidth[2], t.rowWidth[3])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(0)
    }

    /** Track list (1.31.0): one premultiplied pass into [fbo], from media time only. */
    private fun drawCoverTrackList(c: CoverStageControls, fbo: Int, w: Int, h: Int) {
        if (c.trackList !== coverTrackSrc) {
            coverTrackSrc = c.trackList
            coverTracks = CoverTrackList.parse(c.trackList)
        }
        val tracks = coverTracks
        if (tracks.isEmpty()) { coverTrackText.release(); return }
        if (coverTrackProgram == 0) {
            coverTrackProgram = runCatching { link(FULLSCREEN_VS, CoverTrackListShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Track list shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverTrackProgram
        if (p <= 0) return
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        val mediaSec = mediaTimeMs / 1000f
        val duration = beatSync.trackDurationSeconds()
        // Comes in and goes out with the stage (after the opening card), like the tags.
        val show = CoverStageMath.show(c, mediaSec, duration)
        if (show <= 0f) return
        val rows = CoverTrackList.rows(c)
        val st = coverTrackState
        CoverTrackList.state(tracks, rows, mediaSec, duration, st)
        coverTrackText.ensure(tracks, st[5].toInt(), st[6].toInt())
        if (c.trackColorHex != coverTrackColorHex) {
            coverTrackColorHex = c.trackColorHex
            val rgb = StudioHex.color(c.trackColorHex, androidx.compose.ui.graphics.Color.White)
            coverTrackAccent[0] = rgb.red; coverTrackAccent[1] = rgb.green; coverTrackAccent[2] = rgb.blue
        }
        val aspect = w.toFloat() / max(1, h)
        // The panel width uses the atlas font box: text height = .62 of a row.
        CoverTrackList.box(c, aspect, coverTrackText.maxAspect, coverTrackBox)
        val b = coverTrackBox
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, coverTrackText.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        GLES30.glUniform4f(uniforms.loc(p, "uBox"), b[0] * w, b[1] * h, b[2] * w, b[3] * h)
        uniform1f(p, "uRowH", CoverTrackList.rowHeight(c) * h)
        GLES30.glUniform4f(uniforms.loc(p, "uState"), st[0], st[1], st[2], st[3])
        uniform2f(p, "uProg", st[4], st[7])
        uniform3f(p, "uAccent", coverTrackAccent[0], coverTrackAccent[1], coverTrackAccent[2])
        uniform1f(p, "uPanel", c.trackPanel)
        uniform1f(p, "uShow", show)
        uniform1f(p, "uSlots", CoverTrackList.SLOTS.toFloat())
        GLES30.glUniform1fv(uniforms.loc(p, "uRowA"), CoverTrackList.SLOTS, coverTrackText.rowAspect, 0)
        GLES30.glUniform1fv(uniforms.loc(p, "uRowW"), CoverTrackList.SLOTS, coverTrackText.rowWidth, 0)
        // Only the panel's rectangle is touched.
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        val sx = kotlin.math.floor(b[0] * w).toInt().coerceIn(0, w)
        val sy = kotlin.math.floor((1f - b[1] - b[3]) * h).toInt().coerceIn(0, h)
        GLES30.glScissor(sx, sy, (kotlin.math.ceil(b[2] * w).toInt() + 2).coerceAtMost(w - sx),
            (kotlin.math.ceil(b[3] * h).toInt() + 2).coerceAtMost(h - sy))
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glBindVertexArray(0)
    }

    /** Opening title card (1.30.0): one premultiplied pass into [fbo], from media time only. */
    private fun drawCoverOpening(c: CoverStageControls, songTitle: String, songArtist: String, fbo: Int, w: Int, h: Int) {
        val mediaSec = mediaTimeMs / 1000f
        // Past the card (or before a seek back): no atlas kept for the rest of the song.
        if (!CoverOpening.state(c, mediaSec, coverOpenState)) { coverOpenText.release(); return }
        if (coverOpenProgram == 0) {
            coverOpenProgram = runCatching { link(FULLSCREEN_VS, CoverOpeningShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Opening card shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverOpenProgram
        if (p <= 0) return
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        coverOpenText.ensure(CoverOpening.title(c, songTitle), CoverOpening.subtitle(c, songArtist), c.openKicker,
            emptyTitle = "")
        if (c.openAccentHex != coverOpenAccentHex) {
            coverOpenAccentHex = c.openAccentHex
            val rgb = StudioHex.color(c.openAccentHex, androidx.compose.ui.graphics.Color.White)
            coverOpenAccent[0] = rgb.red; coverOpenAccent[1] = rgb.green; coverOpenAccent[2] = rgb.blue
        }
        CoverOpening.layout(w.toFloat() / max(1, h), coverOpenLayout)
        CoverOpening.applyFx(c.openFx, coverOpenLayout)
        val l = coverOpenLayout
        val st = coverOpenState
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, coverOpenText.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        GLES30.glUniform4f(uniforms.loc(p, "uIn"), st[0], st[1], st[2], st[3])
        uniform2f(p, "uOut", st[4], st[5])
        uniform1f(p, "uStyle", c.openStyle.shaderValue)
        uniform4f(p, "uOpt", c.openFx.backdrop.shaderValue, c.openFx.exit.shaderValue,
            if (c.openFx.line) 1f else 0f, st[6])
        uniform3f(p, "uAccent", coverOpenAccent[0], coverOpenAccent[1], coverOpenAccent[2])
        uniform1f(p, "uTime", mediaSec)
        GLES30.glUniform4f(uniforms.loc(p, "uLayA"), l[0], l[1], l[2], l[3])
        GLES30.glUniform4f(uniforms.loc(p, "uLayB"), l[4], l[5], l[6], l[7])
        val t = coverOpenText
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), t.rowAspect[0], t.rowAspect[1], t.rowAspect[2], t.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), t.rowWidth[0], t.rowWidth[1], t.rowWidth[2], t.rowWidth[3])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(0)
    }

    /** 1.40.0 drop flash: one premultiplied full-frame quad, slightly warm white. */
    private fun drawDropFlash(amount: Float, fbo: Int, viewport: IntArray) {
        if (amount < .004f) return
        if (coverFlashProgram == 0) {
            coverFlashProgram = runCatching { link(FULLSCREEN_VS, CoverDrop.FLASH_FS) }
                .onFailure { Log.e("EternoCover", "Drop flash shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverFlashProgram
        if (p <= 0) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        GLES30.glBindVertexArray(coverVao)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform4f(p, "uFlash", 1f, .97f, .92f, amount.coerceIn(0f, .9f))
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** 1.43.0: black, white flash and the "3, 2, 1" digit over every layer (premultiplied). */
    private fun drawHookOverlay(accent: Int, fbo: Int, viewport: IntArray) {
        val black = coverHook[CoverHook.BLACK]
        val white = coverHook[CoverHook.WHITE]
        val digit = coverHook[CoverHook.DIGIT]
        if (black < .002f && white < .002f && digit < .5f) return
        if (coverHookProgram == 0) {
            coverHookProgram = runCatching { link(FULLSCREEN_VS, CoverHook.FS) }
                .onFailure { Log.e("EternoCover", "Hook overlay shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverHookProgram
        if (p <= 0) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        GLES30.glBindVertexArray(coverVao)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform2f(p, "uRes", viewport[2].toFloat(), viewport[3].toFloat())
        uniform2f(p, "uLayer", black, white)
        uniform3f(p, "uDigit", digit, coverHook[CoverHook.DIGIT_AGE], coverHook[CoverHook.BEAT_SEC])
        uniform3f(p, "uAccent", ((accent shr 16) and 255) / 255f, ((accent shr 8) and 255) / 255f, (accent and 255) / 255f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** BPM / key tag and progress timer (1.27.0): one premultiplied pass, from media time and the analysis. */
    private fun drawCoverTags(c: CoverStageControls, fbo: Int, w: Int, h: Int) {
        val mediaSec = mediaTimeMs / 1000f
        val duration = beatSync.trackDurationSeconds()
        val show = CoverStageMath.show(c, mediaSec, duration)
        // Analysis values only (the export always has them; the preview shows the tag
        // once the analysis is ready).
        val t = if (beatOfflineReady) beatSync.editedTimeline() else null
        val label = if (c.tagEnabled && t != null) {
            val state = CoverTags.stateKey(c, t.rhythm.bpm, t.key)
            if (state != coverTagKeyState) {
                coverTagKeyState = state
                coverTagLabel = CoverTags.text(c, t.rhythm.bpm, t.key)
            }
            coverTagLabel
        } else ""
        val timerOn = c.progressBar && c.progressTimer && duration > 0f
        if (label.isEmpty() && !timerOn) { coverTagsText.release(); return }
        if (coverTagsProgram == 0) {
            coverTagsProgram = runCatching { link(FULLSCREEN_VS, CoverTagsShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Tag shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverTagsProgram
        if (p <= 0) return
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        coverTagsText.ensure(label, "", "", emptyTitle = "")
        if (c.tagColorHex != coverTagColorHex) {
            coverTagColorHex = c.tagColorHex
            val rgb = StudioHex.color(c.tagColorHex, androidx.compose.ui.graphics.Color.White)
            coverTagColor[0] = rgb.red; coverTagColor[1] = rgb.green; coverTagColor[2] = rgb.blue
        }
        val tx = coverTagsText
        val tagH = CoverTags.height(c)
        // Same width as the shader: text at .62 of the pill height plus .95 pill heights.
        val wFrac = (tx.rowAspect[0] * tagH * .62f + tagH * .95f) * h / max(1, w)
        CoverTags.center(c, w.toFloat() / max(1, h), wFrac, coverTagCenter)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, tx.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        GLES30.glUniform4f(uniforms.loc(p, "uTag"), coverTagCenter[0], coverTagCenter[1], tagH,
            if (label.isNotEmpty()) show else 0f)
        uniform3f(p, "uTagColor", coverTagColor[0], coverTagColor[1], coverTagColor[2])
        uniform1f(p, "uBeat", coverPulse.coerceIn(0f, 1f))
        // Timer: just above the stage's progress line (line at .03 of the height, ends .045 in).
        GLES30.glUniform4f(uniforms.loc(p, "uTimer"), 0f, 0f,
            if (timerOn) show else 0f, .028f)
        CoverTags.clockDigits(mediaSec, coverClockA)
        CoverTags.clockDigits(duration, coverClockB)
        GLES30.glUniform4f(uniforms.loc(p, "uClockA"), coverClockA[0], coverClockA[1], coverClockA[2], coverClockA[3])
        GLES30.glUniform4f(uniforms.loc(p, "uClockB"), coverClockB[0], coverClockB[1], coverClockB[2], coverClockB[3])
        // The spectrum style's bars stand up to ~.034 over the line: lift the timer above them.
        val lift = if (c.progressStyle == CoverProgressStyle.SPECTRUM) .034f else 0f
        val timerY = 1f - .03f - .030f - lift
        uniform2f(p, "uTimerY", timerY, .045f)
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), tx.rowAspect[0], tx.rowAspect[1], tx.rowAspect[2], tx.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), tx.rowWidth[0], tx.rowWidth[1], tx.rowWidth[2], tx.rowWidth[3])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        // Two small scissored draws (the tag, the timer strip) instead of the whole frame.
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        if (label.isNotEmpty()) {
            val hw = wFrac * w * .5f + tagH * h * .35f
            val hh = tagH * h * .85f
            val cx = coverTagCenter[0] * w
            val cy = coverTagCenter[1] * h
            val x0 = (cx - hw).toInt().coerceIn(0, w); val x1 = (cx + hw).toInt().coerceIn(0, w)
            val y0 = (cy - hh).toInt().coerceIn(0, h); val y1 = (cy + hh).toInt().coerceIn(0, h)
            if (x1 > x0 && y1 > y0) {
                GLES30.glScissor(x0, h - y1, x1 - x0, y1 - y0)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            }
        }
        if (timerOn) {
            val y0 = ((timerY - .02f) * h).toInt().coerceIn(0, h)
            val y1 = ((timerY + .02f) * h).toInt().coerceIn(0, h)
            if (y1 > y0) {
                GLES30.glScissor(0, h - y1, w, y1 - y0)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            }
        }
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(0)
    }

    /** Shards of the cover (1.29.0), drawn premultiplied over the stage in the bound framebuffer. */
    private fun drawCoverShatter(c: CoverStageControls, aspect: Float, side: Float, shape: CoverShape, show: Float) {
        if (coverShatterProgram == 0) {
            coverShatterProgram = runCatching { link(CoverShatterShader.VS, CoverShatterShader.FS) }
                .onFailure { Log.e("EternoCover", "Cover shatter shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverShatterProgram
        if (p <= 0) return
        if (coverShatterVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverShatterVao = ids[0]
        }
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        uniform1f(p, "uAspect", aspect)
        uniform2f(p, "uCoverC", CoverStageMath.coverCenterX(c, aspect) + coverMotion[0],
            CoverStageMath.coverCenterY(c, aspect) + coverMotion[1])
        uniform1f(p, "uCoverS", side)
        uniform1f(p, "uCoverRot", coverMotion[2])
        uniform2f(p, "uTilt", coverMotion[3], coverMotion[4])
        uniform1f(p, "uCoverH", shape.heightFrac)
        uniform1i(p, "uGrid", CoverShatter.grid(c))
        uniform1f(p, "uSpread", coverShatterState[1])
        uniform1f(p, "uForce", c.shatterForce)
        uniform1f(p, "uSeed", coverShatterState[2])
        texture(4, coverArt.id)
        uniform1i(p, "uCover", 4)
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform1f(p, "uShape", shape.shaderValue)
        uniform1f(p, "uRadius", c.coverRadius * .12f)
        uniform1f(p, "uCrack", kotlin.math.exp(-coverShatterState[0] * 7f))
        uniform1f(p, "uGain", 1f + kotlin.math.min(coverBeat[1], 1.4f) * .05f)
        // 1.36.0: the shards keep the cover's colour change.
        CoverTint.stageTargets(c, coverTintWhere)
        GLES30.glUniform4f(uniforms.loc(p, "uTint"), coverTintRgb[0], coverTintRgb[1], coverTintRgb[2],
            if (coverTintWhere[1] > .5f) c.tintAmount else 0f)
        uniform2f(p, "uTransition", coverSection[1], coverSection[2])
        uniform1f(p, "uShow", show)
        GLES30.glBindVertexArray(coverShatterVao)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, CoverShatter.vertexCount(c))
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(coverVao)
    }

    /**
     * Engagement stickers (1.49.0): premultiplied passes into [fbo], each scissored to its
     * sticker, from media time and the analysed kick. Timed from the video's first frame
     * (the exported window's start; 0 in the preview), like the hook.
     */
    private fun drawCoverStickers(c: CoverStageControls, fbo: Int, w: Int, h: Int) {
        val fx = c.stageFx.sanitized()
        val mediaSec = mediaTimeMs / 1000f
        val startSec = (hookWindowUs?.get(0) ?: 0L) / 1_000_000f
        val soundAge = CoverStickers.soundAge(fx, c, mediaSec, startSec)
        val askAge = CoverStickers.askAge(fx, c, mediaSec, startSec)
        // Off screen: nothing to draw (the atlas stays until the stickers are turned off).
        if (soundAge < 0f && askAge < 0f) return
        if (coverStickerProgram == 0) {
            coverStickerProgram = runCatching { link(FULLSCREEN_VS, CoverStickerShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Sticker shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverStickerProgram
        if (p <= 0) return
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        coverStickerText.ensure(fx.soundText, fx.askText, "", emptyTitle = "")
        if (fx.stickerColorHex != coverStickerColorHex) {
            coverStickerColorHex = fx.stickerColorHex
            val rgb = StudioHex.color(fx.stickerColorHex, androidx.compose.ui.graphics.Color(0xFFFF3D7A))
            coverStickerColor[0] = rgb.red; coverStickerColor[1] = rgb.green; coverStickerColor[2] = rgb.blue
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, coverStickerText.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        uniform3f(p, "uColor", coverStickerColor[0], coverStickerColor[1], coverStickerColor[2])
        val t = coverStickerText
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), t.rowAspect[0], t.rowAspect[1], t.rowAspect[2], t.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), t.rowWidth[0], t.rowWidth[1], t.rowWidth[2], t.rowWidth[3])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        // The kick from the analysis only (coverPulse), so the beat bump matches the MP4.
        val st = coverStickerState
        val r = coverStickerRect
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        for (kind in 0..1) {
            val age = if (kind == 0) soundAge else askAge
            val len = if (kind == 0) CoverStickers.soundLength(fx) else CoverStickers.ASK_LENGTH
            if (CoverStickers.state(age, len, coverPulse, st) <= 0f) continue
            val y = if (kind == 0) CoverStickers.SOUND_Y else fx.askY
            val hgt = if (kind == 0) CoverStickers.SOUND_HEIGHT else CoverStickers.ASK_HEIGHT
            CoverStickers.scissor(kind, t.rowAspect[kind], .5f, y, hgt, st[1], w, h, r)
            if (r[2] <= r[0] || r[3] <= r[1]) continue
            GLES30.glScissor(r[0], h - r[3], r[2] - r[0], r[3] - r[1])
            GLES30.glUniform1i(uniforms.loc(p, "uKind"), kind)
            GLES30.glUniform4f(uniforms.loc(p, "uState"), st[0], st[1], st[2], st[3])
            uniform3f(p, "uPos", .5f, y, hgt)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindVertexArray(0)
    }

    /**
     * "Agora tocando / A seguir" toast (1.51.0): one premultiplied pass into [fbo], scissored
     * to the card, from media time (the song's clock, like the track list) and the kick.
     */
    private fun drawCoverNowPlaying(c: CoverStageControls, fbo: Int, w: Int, h: Int) {
        val fx = c.stageFx.sanitized()
        if (c.trackList !== coverNowSrc) {
            coverNowSrc = c.trackList
            coverNowTracks = CoverTrackList.parse(c.trackList)
            coverNowSplitTrack = -1
        }
        val tracks = coverNowTracks
        val mediaSec = mediaTimeMs / 1000f
        val startSec = (hookWindowUs?.get(0) ?: 0L) / 1_000_000f
        val endSec = hookWindowUs?.get(1)?.let { it / 1_000_000f } ?: Float.POSITIVE_INFINITY
        val show = CoverNowPlaying.show(tracks, fx, mediaSec, startSec, CoverOpening.end(c), endSec) ?: return
        val st = coverNowState
        if (CoverNowPlaying.state(show.age, show.length, st) <= 0f) return
        if (coverNowProgram == 0) {
            coverNowProgram = runCatching { link(FULLSCREEN_VS, CoverNowPlayingShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Now playing shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverNowProgram
        if (p <= 0) return
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        if (show.track != coverNowSplitTrack) {
            coverNowSplitTrack = show.track
            val (title, artist) = CoverNowPlaying.split(tracks[show.track].title)
            coverNowTitle = title; coverNowArtist = artist
        }
        val label = if (show.kind == CoverNowPlaying.Kind.NOW) fx.nowLabel else fx.nextLabel
        coverNowText.ensure(coverNowTitle, coverNowArtist, label, emptyTitle = "")
        if (c.trackColorHex != coverNowColorHex) {
            coverNowColorHex = c.trackColorHex
            val rgb = StudioHex.color(c.trackColorHex, androidx.compose.ui.graphics.Color(0xFFFFD166))
            coverNowColor[0] = rgb.red; coverNowColor[1] = rgb.green; coverNowColor[2] = rgb.blue
        }
        val t = coverNowText
        coverNowRowA[0] = t.rowAspect[0]; coverNowRowA[1] = t.rowAspect[1]; coverNowRowA[2] = t.rowAspect[2]
        val b = coverNowBox
        CoverNowPlaying.layout(coverNowRowA, fx.nowY, w, h, b)
        val r = coverNowRect
        CoverNowPlaying.scissor(b, w, h, r)
        if (r[2] <= r[0] || r[3] <= r[1]) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, t.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        uniform3f(p, "uColor", coverNowColor[0], coverNowColor[1], coverNowColor[2])
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), t.rowAspect[0], t.rowAspect[1], t.rowAspect[2], t.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), t.rowWidth[0], t.rowWidth[1], t.rowWidth[2], t.rowWidth[3])
        GLES30.glUniform4f(uniforms.loc(p, "uState"), st[0], st[1], st[2], st[3])
        GLES30.glUniform4f(uniforms.loc(p, "uBox"), b[0], b[1], b[2], b[3])
        uniform1f(p, "uTextK", b[4])
        // The kick from the analysis only (coverPulse), so the bars match the MP4.
        uniform1f(p, "uKick", coverPulse)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(r[0], h - r[3], r[2] - r[0], r[3] - r[1])
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindVertexArray(0)
    }

    /** Animated subscribe button (1.26.0): one premultiplied pass into [fbo], from media time only. */
    private fun drawCoverSubscribe(c: CoverStageControls, fbo: Int, w: Int, h: Int) {
        val mediaSec = mediaTimeMs / 1000f
        // Off screen: nothing to draw. The atlas stays (released only when the button is
        // turned off), so a repeat does not rebuild it on the GL thread at each pop-in.
        if (CoverSubscribe.state(c, mediaSec, coverSubState) <= 0f) return
        if (coverSubProgram == 0) {
            coverSubProgram = runCatching { link(FULLSCREEN_VS, CoverSubscribeShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Subscribe shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverSubProgram
        if (p <= 0) return
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        coverSubText.ensure(c.subText, c.subDoneText, "", emptyTitle = "")
        if (c.subColorHex != coverSubColorHex) {
            coverSubColorHex = c.subColorHex
            val rgb = StudioHex.color(c.subColorHex, androidx.compose.ui.graphics.Color.Red)
            coverSubColor[0] = rgb.red; coverSubColor[1] = rgb.green; coverSubColor[2] = rgb.blue
        }
        val st = coverSubState
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, w, h)
        GLES30.glBindVertexArray(coverVao)
        texture(7, coverSubText.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uText", 7)
        uniform2f(p, "uRes", w.toFloat(), h.toFloat())
        GLES30.glUniform4f(uniforms.loc(p, "uStateA"), st[0], st[1], st[2], st[3])
        GLES30.glUniform4f(uniforms.loc(p, "uStateB"), st[4], st[5], st[6], st[7])
        uniform3f(p, "uPos", c.subX, c.subY, CoverSubscribe.height(c))
        uniform3f(p, "uColor", coverSubColor[0], coverSubColor[1], coverSubColor[2])
        uniform2f(p, "uFlags", if (c.subBell) 1f else 0f, if (c.subCursor) 1f else 0f)
        val t = coverSubText
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), t.rowAspect[0], t.rowAspect[1], t.rowAspect[2], t.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), t.rowWidth[0], t.rowWidth[1], t.rowWidth[2], t.rowWidth[3])
        // Only the button's rect is shaded, not the whole frame.
        val r = coverSubRect
        CoverSubscribe.scissor(c, w, h, t.rowAspect[0], t.rowAspect[1], r)
        if (r[2] <= r[0] || r[3] <= r[1]) { GLES30.glBindVertexArray(0); return }
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glScissor(r[0], h - r[3], r[2] - r[0], r[3] - r[1])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        GLES30.glBindVertexArray(0)
    }

    /**
     * Shorts player (1.13.0): one premultiplied pass. 1.17.0: drawn after the POST, straight
     * into the frame's target at its full size, so the cover and the names are never
     * resampled (ECO half size, camera overscan zoom, smear). The camera's shift, roll and
     * zoom ([camShakeX], [camShakeY], [camRoll], [camZoom], the POST's own values) are
     * applied in the shader, so the card still moves with the shake.
     */
    private fun drawCoverPlayer(s: VisualizerSettings, c: CoverStageControls, fbo: Int,
                                vx: Int, vy: Int, vw: Int, vh: Int, aspect: Float, mediaSec: Float,
                                duration: Float, show: Float, react: Float,
                                camShakeX: Float, camShakeY: Float, camRoll: Float, camZoom: Float,
                                camVelX: Float, camVelY: Float) {
        if (coverPlayerProgram == 0) {
            coverPlayerProgram = runCatching { link(FULLSCREEN_VS, CoverPlayerShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Cover player shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverPlayerProgram
        if (p <= 0) return
        coverPlayerText.ensure(s.songTitle, s.songArtist, if (c.authorEnabled) c.authorText else "")
        if (c.playerAccentHex != coverPlayerAccentHex) {
            coverPlayerAccentHex = c.playerAccentHex
            val rgb = StudioHex.color(c.playerAccentHex, androidx.compose.ui.graphics.Color.White)
            coverPlayerAccent[0] = rgb.red; coverPlayerAccent[1] = rgb.green; coverPlayerAccent[2] = rgb.blue
        }
        val shift = beatSync.playerTape(mediaTimeMs * 1000L, coverPlayerTape)
        val style = c.playerStyle
        // Glitch only on a real kick: kickEnv from the analysis, never the live FFT.
        val kickEnv = if (beatOfflineReady && engine.kickAgeMs >= 0f)
            CoverStageMath.kickEnvelope(engine.kickAgeMs, engine.kickConfidence) else 0f
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(vx, vy, vw, vh)
        val p3 = c.player3d
        // No copy while the stage is faded out (the lens would show nothing).
        val lens = p3.refract > .001f && show > .001f
        if (lens) {
            // Glass lens: copy the finished frame under the card (RGB: the window may have no alpha).
            if (coverSceneCopy == 0 || coverSceneCopyW != vw || coverSceneCopyH != vh) {
                if (coverSceneCopy == 0) {
                    val ids = IntArray(1)
                    GLES30.glGenTextures(1, ids, 0)
                    coverSceneCopy = ids[0]
                }
                GLES30.glActiveTexture(GLES30.GL_TEXTURE7)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, coverSceneCopy)
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGB8, vw, vh, 0,
                    GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, null)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
                coverSceneCopyW = vw; coverSceneCopyH = vh
            }
            GLES30.glActiveTexture(GLES30.GL_TEXTURE7)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, coverSceneCopy)
            GLES30.glCopyTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, vx, vy, vw, vh)
        }
        // The POST used unit 0; the stage's textures are still on 3, 4 and 5.
        texture(6, coverPlayerText.id)
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        uniform1i(p, "uCover", 4)
        uniform1i(p, "uBlur", 5)
        uniform1i(p, "uSpec", 3)
        uniform1i(p, "uText", 6)
        // Unit 7 holds the frame copy only with the lens; otherwise the cover art (never sampled).
        if (!lens) texture(7, coverArt.id)
        uniform1i(p, "uScene", 7)
        uniform3f(p, "uTilt3", coverP3d[CoverPlayer3d.YAW], coverP3d[CoverPlayer3d.PITCH], coverP3d[CoverPlayer3d.SCALE])
        uniform4f(p, "uFx3", if (lens) p3.refract else 0f, p3.floor, p3.edge, if (p3.trail) 1f else 0f)
        uniform2f(p, "uCamVel", camVelX, camVelY)
        // The pass's own target size: edges and text mips match the pixels drawn.
        uniform2f(p, "uAspect", vw.toFloat(), vh.toFloat())
        uniform2f(p, "uCamShake", camShakeX, camShakeY)
        uniform1f(p, "uCamRoll", camRoll)
        uniform1f(p, "uCamZoom", camZoom)
        // 1.36.0: the Shorts card follows the Cover Stage letterbox, grade and colour change.
        uniform1f(p, "uLetterbox", max(cinemaParams[9], coverCineBar))
        val cardTint = c.tintAmount > 0f && (c.tintTarget == CoverTintTarget.COVER || c.tintTarget == CoverTintTarget.BOTH)
        GLES30.glUniform4f(uniforms.loc(p, "uTint"), coverTintRgb[0], coverTintRgb[1], coverTintRgb[2],
            if (cardTint) c.tintAmount else 0f)
        GLES30.glUniform4f(uniforms.loc(p, "uFilmTint"), coverTintRgb[0], coverTintRgb[1], coverTintRgb[2],
            if (CoverTint.general(c)) c.tintAmount else 0f)
        uniform2f(p, "uFilmGrade", c.cineGrade.shaderValue, c.cineGradeAmount)
        uniform2f(p, "uSheen", c.fxSheen, coverSheen.position(mediaTimeUs, c.fxSheenBeat))
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform1f(p, "uCoverTexels", kotlin.math.max(1, kotlin.math.min(coverArt.width, coverArt.height)).toFloat())
        GLES30.glUniform1i(uniforms.loc(p, "uStyle"), style.shaderValue)
        uniform1f(p, "uScale", CoverPlayerMath.effectiveScale(style, aspect, c.playerSize, c.player3d.custom))
        uniform1f(p, "uOffsetY", CoverPlayerMath.offsetY(c.playerY))
        uniform1f(p, "uCompact", if (CoverPlayerMath.compact(aspect)) 1f else 0f)
        uniform3f(p, "uAccent", coverPlayerAccent[0], coverPlayerAccent[1], coverPlayerAccent[2])
        uniform1f(p, "uTime", mediaSec)
        uniform1f(p, "uShow", show)
        uniform1f(p, "uIntro", CoverPlayerMath.intro(c.playerIntro, mediaSec - CoverOpening.delay(c), duration - CoverOpening.delay(c)))
        uniform1f(p, "uKick", react.coerceIn(0f, 1.4f))
        uniform1f(p, "uGlitch", if (style == CoverPlayerStyle.GLASS) (c.playerGlitch * kickEnv).coerceIn(0f, 1f) else 0f)
        uniform1f(p, "uMotion", c.playerMotion)
        uniform1f(p, "uControls", if (c.playerControls) 1f else 0f)
        uniform1f(p, "uBadge30", if (c.player3d.custom.badge30) 1f else 0f)
        uniform1f(p, "uBadgeValue", c.player3d.custom.sanitized().badgeNumber.toFloat())
        uniform1f(p, "uBadgeSize", c.player3d.custom.sanitized().badgeSize)
        val badgeArgb = runCatching {
            android.graphics.Color.parseColor(c.player3d.custom.badgeColorHex)
        }.getOrNull()
        uniform3f(p, "uBadgeColor",
            badgeArgb?.let { android.graphics.Color.red(it) / 255f } ?: 1f,
            badgeArgb?.let { android.graphics.Color.green(it) / 255f } ?: 1f,
            badgeArgb?.let { android.graphics.Color.blue(it) / 255f } ?: 1f)
        // Block 81: continuous camera already shrinks the structure in
        // scene space; compensating again here overestimated the pixel
        // size and mip-faded the badge digits away at small sizes.
        uniform1f(p, "uFrameScale", if (s.templateFrame.continuous) 1f else s.templateFrame.sanitized().scale)
        uniform1f(p, "uBorderMode", c.borderLineMode.shaderValue)
        uniform1f(p, "uProgress", CoverPlayerMath.progress(mediaSec, duration))
        uniform1f(p, "uElapsed", mediaSec.coerceAtLeast(0f))
        uniform1f(p, "uTotal", duration.coerceAtLeast(0f))
        GLES30.glUniform1fv(uniforms.loc(p, "uTape"), coverPlayerTape.size, coverPlayerTape, 0)
        uniform1f(p, "uTapeShift", shift)
        uniform1f(p, "uBars", if (c.playerBars) 1f else 0f)
        // 1.64.0: Player Preto personalização (Prévia only; other styles keep 1.0).
        val previewCustom = if (style == CoverPlayerStyle.PREVIEW) c.player3d.custom.sanitized()
            else CoverPlayerCustom()
        uniform1f(p, "uRedBars", previewCustom.redBars)
        uniform1f(p, "uTemplateScale", previewCustom.templateScale)
        uniform2f(p, "uOutline", c.fxOutline, c.fxOutlineWave)
        GLES30.glUniform4f(uniforms.loc(p, "uExtra"),
            coverExtraRgb[0], coverExtraRgb[1], coverExtraRgb[2], coverExtraRgb[3])
        uniform3f(p, "uExtraDrive", coverExtraDrive[0], coverExtraDrive[1], coverExtraDrive[2])
        val t = coverPlayerText
        GLES30.glUniform4f(uniforms.loc(p, "uRowA"), t.rowAspect[0], t.rowAspect[1], t.rowAspect[2], t.rowAspect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uRowW"), t.rowWidth[0], t.rowWidth[1], t.rowWidth[2], t.rowWidth[3])
        // Always over: the black backdrop is already in the frame (the stage cleared it and
        // the POST graded it), so flashes and the letterbox still reach the black around.
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * 1.47.0: the screen (VHS) effects over the finished frame, Shorts card included. The
     * frame is copied (RGB, like the glass lens) and drawn back through the effects with
     * the values the stage pass would have used ([coverScreenFx]).
     */
    private fun drawCoverScreenFx(fbo: Int, viewport: IntArray, mediaSec: Float) {
        if (coverScreenFxProgram == 0) {
            coverScreenFxProgram = runCatching { link(FULLSCREEN_VS, CoverStageShader.SCREEN_FX) }
                .onFailure { Log.e("EternoCover", "Cover screen effects shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverScreenFxProgram
        if (p <= 0) return
        val vw = viewport[2]
        val vh = viewport[3]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(viewport[0], viewport[1], vw, vh)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE7)
        if (coverScreenFxCopy == 0 || coverScreenFxCopyW != vw || coverScreenFxCopyH != vh) {
            if (coverScreenFxCopy == 0) {
                val ids = IntArray(1)
                GLES30.glGenTextures(1, ids, 0)
                coverScreenFxCopy = ids[0]
            }
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, coverScreenFxCopy)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGB8, vw, vh, 0,
                GLES30.GL_RGB, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            coverScreenFxCopyW = vw; coverScreenFxCopyH = vh
        }
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, coverScreenFxCopy)
        GLES30.glCopyTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, viewport[0], viewport[1], vw, vh)
        // The mosaic reads mips that average each block (same colour at any output size).
        val mosaic = coverScreenFx[13] > .001f
        if (mosaic) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
            if (mosaic) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR)
        // Every pixel is redrawn opaque: tilers (Mali) need not reload the old colour.
        coverInvalidate[0] = if (fbo == 0) GLES30.GL_COLOR else GLES30.GL_COLOR_ATTACHMENT0
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, coverInvalidate, 0)
        texture(4, coverArt.id)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uScene", 7)
        uniform1i(p, "uCover", 4)
        uniform1f(p, "uCoverLods", coverArt.lods)
        uniform2f(p, "uAspect", vw.toFloat(), vh.toFloat())
        uniform1f(p, "uTime", mediaSec)
        val sf = coverScreenFx
        GLES30.glUniform4f(uniforms.loc(p, "uVhsA"), sf[0], sf[1], sf[2], sf[3])
        GLES30.glUniform4f(uniforms.loc(p, "uFxB"), sf[4], sf[5], sf[6], sf[7])
        GLES30.glUniform4f(uniforms.loc(p, "uFxC"), sf[8], sf[9], sf[10], sf[11])
        GLES30.glUniform4f(uniforms.loc(p, "uFxD"), 0f, sf[12], 0f, 0f)
        uniform1f(p, "uMosaic", sf[13])
        GLES30.glUniform4f(uniforms.loc(p, "uBeatColor"),
            coverBeatRgb[0], coverBeatRgb[1], coverBeatRgb[2], sf[14])
        uniform1f(p, "uBeatColorMode", coverBeatRgb[3])
        GLES30.glDisable(GLES30.GL_BLEND)
        // Its own empty VAO (gl_VertexID quad): never a VAO left bound by another pass.
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        GLES30.glBindVertexArray(coverVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        // Unit 7 must not keep a texture that is also the target's source next frame.
        GLES30.glActiveTexture(GLES30.GL_TEXTURE7)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
    }

    /** Efeitos 2.0 (1.18.0): additive light (rays, bokeh) over the whole frame. */
    private fun drawCoverFront(c: CoverStageControls, fbo: Int, viewport: IntArray, show: Float) {
        if (coverFrontProgram == 0) {
            coverFrontProgram = runCatching { link(FULLSCREEN_VS, CoverFrontShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Cover front shader unavailable", it) }
                .getOrDefault(-1)
        }
        val p = coverFrontProgram
        if (p <= 0) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        texture(4, coverArt.id)
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        uniform1i(p, "uCover", 4)
        uniform1f(p, "uCoverLods", coverArt.lods)
        uniform2f(p, "uAspect", viewport[2].toFloat(), viewport[3].toFloat())
        GLES30.glUniform4f(uniforms.loc(p, "uExtra"),
            coverExtraRgb[0], coverExtraRgb[1], coverExtraRgb[2], coverExtraRgb[3])
        uniform3f(p, "uExtraDrive", coverExtraDrive[0], coverExtraDrive[1], coverExtraDrive[2])
        uniform2f(p, "uFront", c.fxRays, c.fxBokeh)
        uniform1f(p, "uShow", show)
        // 1.36.0: the Cover Stage letterbox covers the front layer too, and "Geral" colours its light.
        uniform1f(p, "uLetterbox", max(cinemaParams[9], coverCineBar))
        GLES30.glUniform4f(uniforms.loc(p, "uFilmTint"), coverTintRgb[0], coverTintRgb[1], coverTintRgb[2],
            if (CoverTint.general(c)) c.tintAmount else 0f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * Cover Stage (1.1.0): the cover in the centre over itself, enlarged and blurred.
     * All motion and beat inputs come from media time and the analysed kick
     * ([CoverStageMath]); then the shared POST pass (PostCamera + Cinema Engine).
     */
    /**
     * Block 84: shake hits for the catalog controls, rebuilt only when the
     * analysis or a shake/reaction setting changes. DIRECT/MIXED take the
     * attacks of the direct signal (same source as the infinite lines);
     * EVENTS keeps the detected kicks. Preview and MP4 share this list.
     */
    private fun shakeHitsFor(c: CoverStageControls): CoverShakeHits {
        val bus = if (beatSync.hasTimeline()) beatSync.events()
            else coverShakeBus ?: beatSync.events()
        val signal = if (beatOfflineReady) beatSync.punch() else null
        val key = "${c.shakeTrigger}|${c.shakeThreshold}|${c.shakeEvery}|${c.reactMode}|" +
            "${c.reactBand}|${c.reactHit}|${c.beatSensitivity}|${c.player3d.custom.syncLabMode}"
        if (bus !== coverShakeBus || signal !== coverShakeSignal || key != coverShakeKey) {
            coverShakeBus = bus
            coverShakeSignal = signal
            coverShakeKey = key
            coverShakeTrigger = c.shakeTrigger
            coverShakeThreshold = c.shakeThreshold
            coverShakeEvery = c.shakeEvery
            coverShakeHits = CoverShakeHits.buildForMode(bus, signal, c)
        }
        return coverShakeHits
    }

    private fun drawCoverStage(s: VisualizerSettings) {
        if (coverStageProgram == 0) {
            coverStageProgram = runCatching { link(FULLSCREEN_VS, CoverStageShader.FRAGMENT) }
                .onFailure { Log.e("EternoCover", "Cover Stage shader unavailable", it) }
                .getOrDefault(-1)
        }
        if (felinePostProgram == 0) {
            felinePostProgram = runCatching { link(FULLSCREEN_VS, FelineAveeShader.POST) }
                .onFailure { Log.e("EternoCover", "POST shader unavailable", it) }
                .getOrDefault(-1)
        }
        if (coverBlurProgram == 0) {
            coverBlurProgram = runCatching { link(FULLSCREEN_VS, CoverStageShader.BLUR) }
                .onFailure { Log.e("EternoCover", "Cover blur shader unavailable", it) }
                .getOrDefault(-1)
        }
        if (coverStageProgram <= 0 || coverBlurProgram <= 0 || felinePostProgram <= 0) {
            GLES30.glClearColor(.02f, .015f, .03f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        if (coverVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            coverVao = ids[0]
        }
        val previousFbo = coverFbo
        val viewport = coverViewport
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, previousFbo, 0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, viewport, 0)
        val fullW = max(16, viewport[2])
        val fullH = max(16, viewport[3])
        val scaleDiv = if (coverStageEco) 2 else 1
        val targetW = max(16, (fullW * coverStageRatio).toInt() / scaleDiv)
        val targetH = max(16, (fullH * coverStageRatio).toInt() / scaleDiv)
        coverStageGridPx = targetH / 1080f
        if (felineCompose == null || felineCompose?.w != targetW || felineCompose?.h != targetH) {
            felineCompose?.destroy()
            felineCompose = GpuTarget.create(targetW, targetH)
        }
        val compose = felineCompose ?: return

        coverArt.ensure(s.backgroundImageUri, s.centerText, albumArtPin ?: AlbumArtStore.current)
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val value = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((value * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)

        // Sanitize (and parse the border colour) only when the controls change.
        if (s.cover !== coverRaw) {
            coverRaw = s.cover
            coverClean = s.cover.sanitized()
            coverBorder = StudioHex.color(coverClean.coverBorderColor, androidx.compose.ui.graphics.Color.White)
            coverFxPlan = CoverFx.Plan(coverClean)
            val beatRgb = StudioHex.color(coverClean.beatColorHex, androidx.compose.ui.graphics.Color.Magenta)
            coverBeatCustom[0] = beatRgb.red; coverBeatCustom[1] = beatRgb.green; coverBeatCustom[2] = beatRgb.blue
            val partRgb = StudioHex.color(coverClean.particleColorHex, androidx.compose.ui.graphics.Color.White)
            coverPartCustom[0] = partRgb.red; coverPartCustom[1] = partRgb.green; coverPartCustom[2] = partRgb.blue
            val ringRgb = StudioHex.color(coverClean.ringColorHex, androidx.compose.ui.graphics.Color.White)
            coverRingCustom[0] = ringRgb.red; coverRingCustom[1] = ringRgb.green; coverRingCustom[2] = ringRgb.blue
            CoverParticles.color(coverClean.particleColor, coverPartCustom, coverPartRgb)
            CoverParticles.color(coverClean.ringColor, coverRingCustom, coverRingRgb)
            CoverExtras.color(coverClean, coverExtraRgb)
            val tintRgb = StudioHex.color(coverClean.tintHex, androidx.compose.ui.graphics.Color.Magenta)
            coverTintRgb[0] = tintRgb.red; coverTintRgb[1] = tintRgb.green; coverTintRgb[2] = tintRgb.blue
        }
        val c = coverClean
        val now = beatFrame.mediaTimeUs
        val mediaSec = mediaTimeMs / 1000f
        val aspect = fullW.toFloat() / fullH
        val kickValid = beatOfflineReady && engine.kickAgeMs >= 0f
        val kickEnv = if (kickValid)
            CoverStageMath.kickEnvelope(engine.kickAgeMs, engine.kickConfidence) else 0f
        // Block 84: one beat clock for the whole stage — the age of the
        // latest hit of the chosen reaction source (direct attacks in
        // DIRECT/MIXED), so shader, post camera and cinema land with the lines.
        val kickAge = if (AveeSyncTest.enabled &&
            c.player3d.custom.syncLabMode == SyncLabMode.AVEE_PURE) {
            val sig = if (beatOfflineReady) beatSync.punch() else null
            val drive = if (sig?.available == true) CoverReact.drive(c, sig, now, 0f) else 0f
            if (drive > .02f) 0f else -1f
        } else if (beatOfflineReady) {
            val (ageMs, _) = CoverShakeHits.latest(shakeHitsFor(c), now)
            if (ageMs >= 0f) ageMs * .001f else -1f
        } else -1f
        // Song sections: calm parts hold the effects back, drops get them all.
        CoverSectionFx.evaluate(c, if (beatOfflineReady && beatSync.hasTimeline()) beatSync.sections()
            else SectionMap.NONE, now, coverSection)
        val level = coverSection[0]
        val glitch = coverSection[4]
        // Analisador 3.2: the continuous reactions follow the sound itself (or the kicks).
        val punchSignal = if (beatOfflineReady) beatSync.punch() else null
        val react = CoverReact.drive(c, punchSignal, now, kickEnv)
        val directOn = punchSignal?.available == true && c.reactMode != CoverReactMode.EVENTS
        // The direct signal already carries the bass; the old bass share stays for kicks only.
        CoverStageMath.beatResponse(c, react, if (directOn) 0f else engine.bass, coverBeat)
        coverExtraDrive[0] = CoverExtras.time(c, mediaSec)
        coverExtraDrive[1] = CoverExtras.kick(c, react)
        coverExtraDrive[2] = CoverExtras.bass(c, if (directOn) react else engine.bass)
        coverBeat[0] *= level; coverBeat[1] *= level
        // 1.27.0: the bar and the tag's dot follow the kick on their own, whatever
        // "Pulso na batida" targets (that control is about the cover and the background).
        coverPulse = (react * level).coerceIn(0f, 1.4f)
        CoverStageMath.backgroundMotion(c, mediaSec, coverBgMotion)
        CoverStageMath.coverMotion(c, mediaSec, coverMotion)
        // Player 3D (1.42.0): the cover sways in depth and nods/breathes on the analysed kick.
        CoverPlayer3d.motion(c.player3d, mediaSec, react.coerceAtMost(1f), coverP3d)
        // The stage camera looks from the other side of the plane: the signs flip so the
        // cover nods the same way as the Shorts card (top away on the kick).
        coverMotion[3] -= coverP3d[CoverPlayer3d.YAW]
        coverMotion[4] -= coverP3d[CoverPlayer3d.PITCH]
        // Beat shake (block 84): hits from the chosen reaction source —
        // direct-signal attacks in DIRECT/MIXED, detected kicks in EVENTS.
        val shakeBus = if (beatSync.hasTimeline()) beatSync.events() else coverShakeBus ?: beatSync.events()
        if (beatOfflineReady && AveeSyncTest.enabled)
            CoverShake.evaluateLab(c, c.player3d.custom.syncLabMode,
                shakeHitsFor(c), react, now, coverShake, coverShakeScratch)
        else if (beatOfflineReady) CoverShake.evaluate(c, shakeHitsFor(c), now, coverShake, coverShakeScratch)
        else coverShake.fill(0f)
        for (i in coverShake.indices) coverShake[i] *= level
        // Screen and beat effects: envelopes of the analysed kicks at this media time.
        if (beatOfflineReady && beatSync.hasTimeline())
            CoverFx.drives(shakeBus, coverFxPlan, c, now, beatFrame.intensity, coverFxDrives)
        else coverFxDrives.fill(0f)
        CoverReact.fxDrives(c, punchSignal, now, coverFxDrives)
        CoverFx.vhs(c, coverFxDrives[2], coverVhs)
        // The glitch transition borrows the VHS lines and colour bleed for an instant.
        coverVhs[0] *= level
        coverVhs[1] = coverVhs[1] * level + 1.2f * glitch
        coverVhs[2] = coverVhs[2] * level + 1.0f * glitch
        // 1.23.0: the VHS rewind transition tangles the whole tape for an instant.
        val rewind = coverSection[CoverSectionFx.VHS]
        coverVhs[0] += 1.6f * rewind; coverVhs[1] += 1.4f * rewind; coverVhs[2] += 1.2f * rewind
        CoverFx.beatColor(c, coverBeatCustom, mediaSec, coverBeatRgb)
        var bgScale = CoverStageMath.motionZoom(c, mediaSec, cover = false)
        var coverScale = CoverStageMath.motionZoom(c, mediaSec, cover = true) * coverP3d[CoverPlayer3d.SCALE]
        when (c.shakeTarget) {
            CoverShakeTarget.CAMERA -> {
                // Depth (1.22.0): the cover travels further than the camera and the
                // background less, so the layers separate like a real lens.
                val par = coverShake[9]
                if (par > 0f) {
                    coverMotion[0] += coverShake[0] * par; coverMotion[1] += coverShake[1] * par
                    coverScale *= 1f + coverShake[3] * par
                    coverBgMotion[0] -= coverShake[0] * .5f * par; coverBgMotion[1] -= coverShake[1] * .5f * par
                    bgScale *= 1f - coverShake[3] * .35f * par
                }
            }
            CoverShakeTarget.COVER -> {
                coverMotion[0] += coverShake[0]; coverMotion[1] += coverShake[1]
                coverMotion[2] += coverShake[2]; coverScale *= 1f + coverShake[3]
                // The pushed square leans away from the background (depth only, no shift).
                coverBgMotion[0] -= coverShake[0] * .35f * coverShake[9]
                coverBgMotion[1] -= coverShake[1] * .35f * coverShake[9]
            }
            CoverShakeTarget.BACKGROUND -> {
                coverBgMotion[0] += coverShake[0]; coverBgMotion[1] += coverShake[1]
                coverBgMotion[2] += coverShake[2]; bgScale *= 1f + coverShake[3]
            }
        }
        if (c.shakeTarget != CoverShakeTarget.BACKGROUND) {
            // 3D lean of the square (yaw, pitch), added to its own tilt.
            coverMotion[3] += coverShake[7]; coverMotion[4] += coverShake[8]
        }
        // Cinema camera (1.33.0): the cover stays the subject, the background travels further.
        // PUSH and CUTS follow the analysed song, so they wait for it like the shake does.
        val cameraReady = beatOfflineReady && beatSync.hasTimeline() ||
            (c.cameraMove != CoverCameraMove.PUSH && c.cameraMove != CoverCameraMove.CUTS)
        if (c.cameraMove != CoverCameraMove.OFF && cameraReady) {
            if (c.cameraMove == CoverCameraMove.CUTS) {
                val bus = if (beatOfflineReady && beatSync.hasTimeline()) shakeBus else null
                if (bus !== coverCameraBus || c.cameraCutBars != coverCameraBars) {
                    coverCameraBus = bus
                    coverCameraBars = c.cameraCutBars
                    coverCameraCuts = CoverCameraCuts.build(bus, c.cameraCutBars)
                }
            }
            CoverCamera.evaluate(c, mediaTimeUs,
                if (beatOfflineReady && beatSync.hasTimeline()) beatSync.sections() else SectionMap.NONE,
                coverCameraCuts, coverCamera, coverCameraScratch)
            coverMotion[0] += coverCamera[0]; coverMotion[1] += coverCamera[1]; coverMotion[2] += coverCamera[2]
            coverScale *= 1f + coverCamera[3]
            coverMotion[3] += coverCamera[4]; coverMotion[4] += coverCamera[5]
            coverBgMotion[0] += coverCamera[6]; coverBgMotion[1] += coverCamera[7]; coverBgMotion[2] += coverCamera[8]
            bgScale *= 1f + coverCamera[9]
        }
        // Speed ramp (1.35.0): a quick push-in at each new section, settling slowly.
        val cineSections = if (beatOfflineReady && beatSync.hasTimeline()) beatSync.sections() else SectionMap.NONE
        val ramp = CoverCinemaFx.ramp(c, cineSections, mediaTimeUs)
        if (ramp > 0f) { coverScale *= 1f + ramp; bgScale *= 1f + ramp * .6f }
        coverCineBar = CoverCinemaFx.barHeight(c, cineSections, mediaTimeUs)
        // Drop director (1.40.0): build-up before each analysed drop, explosion on it.
        CoverDrop.evaluate(c.dropFx, cineSections.dropTimesUs, cineSections.heaviness(mediaTimeUs), mediaTimeUs, coverDrop)
        val dropStyle = c.dropFx.style
        val dropBuild = coverDrop[CoverDrop.BUILD]
        // Beat edit (1.41.0): one cut per chosen kick, only from the finished analysis.
        if (c.editFx.on && beatOfflineReady && beatSync.hasTimeline()) {
            val bus = beatSync.events()
            if (bus !== coverEditBus || cineSections !== coverEditSections || c.editFx != coverEditFxKey) {
                coverEditBus = bus; coverEditSections = cineSections; coverEditFxKey = c.editFx
                coverEditPlan = CoverEdit.plan(c.editFx, bus, cineSections)
            }
            CoverEdit.evaluate(c.editFx, coverEditPlan, mediaTimeUs, coverEdit)
        } else {
            coverEdit.fill(0f); coverEdit[CoverEdit.ZOOM] = 1f
        }
        // Hook, countdown and loop (1.43.0): media time; the countdown needs the finished analysis.
        if (c.hookFx.on) {
            val analysed = beatOfflineReady && beatSync.hasTimeline()
            val tl = if (analysed) beatSync.editedTimeline() else null
            val window = hookWindowUs
            CoverHook.evaluate(c.hookFx, mediaTimeUs, window?.get(0) ?: 0L,
                window?.get(1) ?: (beatSync.trackDurationSeconds() * 1_000_000f).toLong(),
                if (analysed) cineSections.dropTimesUs else CoverHook.NO_TIMES,
                if (analysed) beatSync.beatGridUs() else CoverHook.NO_TIMES, tl?.rhythm?.bpm ?: 0f, coverHook)
        } else {
            coverHook.fill(0f); coverHook[CoverHook.ZOOM] = 1f
        }
        val dropHit = coverDrop[CoverDrop.HIT]
        if (dropBuild > 0f || dropHit > 0f) {
            coverScale *= (1f - .14f * dropStyle.shrink * dropBuild) * (1f + .16f * dropStyle.punch * dropHit)
            bgScale *= 1f + .08f * dropStyle.punch * dropHit
            coverCineBar = max(coverCineBar, .12f * dropStyle.bars * dropBuild)
        }
        CoverDrop.tint(dropStyle, coverDropRgb)
        // The light pass reacts only to analysed kicks (same in the preview and the MP4).
        val sheenBus = if (c.fxSheen > 0f && c.fxSheenBeat && beatOfflineReady && beatSync.hasTimeline()) shakeBus else null
        if (sheenBus !== coverSheenBus) { coverSheenBus = sheenBus; coverSheen = CoverSheenTrack.build(sheenBus) }
        // The stacked push, shake and breath stay inside the frame (side up to 1.1 of its height).
        val coverCap = max(1f, 1.1f / CoverStageMath.coverSide(c, aspect).coerceAtLeast(.05f))
        coverScale = CoverShake.softLimit(coverScale, coverCap)
        // Constant margin so the deeper travel never shows the background's edge.
        bgScale *= CoverCamera.bgGuard(c, aspect) + CoverShake.bgGuard(c, aspect) - 1f
        // 3D flip transition (1.23.0), then the lean is held inside what the
        // perspective of the square handles at the frame corners.
        coverMotion[3] = (coverMotion[3] + CoverSectionFx.FLIP_YAW * coverSection[CoverSectionFx.FLIP])
            .let { CoverShake.softLimit(it, CoverSectionFx.MAX_YAW) }
        coverMotion[4] = CoverShake.softLimit(coverMotion[4], CoverSectionFx.MAX_PITCH)
        CoverArtSource.crop(coverArt.width, coverArt.height, coverCrop)
        val bgFx = c.bgBeatFx && c.beatTarget.background
        val coverBeatOn = c.beatTarget.cover && c.beatAmount > 0f
        // 1.32.0: background media. The clip keeps decoding while a drop hides it, so it
        // comes back at the right frame; an export waits for each exact frame.
        val mediaWanted = CoverExtras.mediaOn(c)
        val mediaAlpha = if (mediaWanted) CoverBgMedia.alpha(c,
            if (beatOfflineReady && beatSync.hasTimeline()) beatSync.sections() else SectionMap.NONE,
            mediaTimeUs) else 0f
        val mediaOn = if (mediaWanted) {
            coverMedia.update(c.bgMediaUri, c.bgMediaVideo, mediaTimeUs, c.bgMediaSpeed,
                strict = strictMedia, visible = mediaAlpha > .001f,
                mips = CoverBgMedia.blurLod(c.bgMediaBlur, coverMedia.lods) > .05f) && mediaAlpha > .001f
        } else {
            coverMedia.release()
            false
        }
        if (!mediaOn && coverMediaBlur != null) { coverMediaBlur?.destroy(); coverMediaBlur = null }

        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(coverVao)
        // Pass 1: the background blur, once per frame, into a small square target.
        val blurSide = CoverStageMath.blurTargetSide(c)
        if (coverBlur?.w != blurSide) {
            coverBlur?.destroy()
            coverBlur = GpuTarget.create(blurSide, blurSide)
        }
        val blur = coverBlur ?: run { GLES30.glBindVertexArray(0); return }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, blur.fbo)
        GLES30.glViewport(0, 0, blur.w, blur.h)
        texture(4, coverArt.id)
        var p = coverBlurProgram
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uCover", 4)
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform1f(p, "uCoverTexel", 1f / max(1, kotlin.math.min(coverArt.width, coverArt.height)))
        uniform1f(p, "uLod", (CoverStageMath.blurLod(c, coverBeat[0], bgFx, coverArt.lods) +
            2.5f * dropStyle.blur * dropBuild).coerceAtMost(coverArt.lods - 1.5f))
        uniform2f(p, "uDiscScale", 1f, 1f)
        // Nobody reads the blur under an opaque Prévia 30s or Cápsula player, nor over a
        // black or deep-colour background (the glass card still frosts it).
        // Media that covers everything hides the blurred cover too (the glass card still frosts it).
        val mediaCovers = mediaOn && mediaAlpha >= .999f && !(c.playerOn && c.playerStyle == CoverPlayerStyle.GLASS)
        if (!CoverExtras.blurUnused(c) && !mediaCovers)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        // Pass 1b (1.32.0): the background media through the same blur, at its own aspect.
        var mediaBlur: GpuTarget? = null
        if (mediaOn) {
            CoverBgMedia.blurTargetSize(coverMedia.width, coverMedia.height, c.bgMediaBlur, coverMediaSize,
                max(compose.w, compose.h))
            if (coverMediaBlur?.w != coverMediaSize[0] || coverMediaBlur?.h != coverMediaSize[1]) {
                coverMediaBlur?.destroy()
                coverMediaBlur = GpuTarget.create(coverMediaSize[0], coverMediaSize[1])
            }
            mediaBlur = coverMediaBlur
            if (mediaBlur != null) {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, mediaBlur.fbo)
                GLES30.glViewport(0, 0, mediaBlur.w, mediaBlur.h)
                texture(4, coverMedia.texture)
                val side = max(1, kotlin.math.min(coverMedia.width, coverMedia.height)).toFloat()
                uniform2f(p, "uCoverCrop", 1f, 1f)
                uniform1f(p, "uCoverTexel", 1f / side)
                uniform1f(p, "uLod", CoverBgMedia.blurLod(c.bgMediaBlur, coverMedia.lods))
                uniform2f(p, "uDiscScale", side / coverMedia.width, side / coverMedia.height)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
            }
        }

        // Pass 2: the whole stage.
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, compose.fbo)
        GLES30.glViewport(0, 0, compose.w, compose.h)
        texture(4, coverArt.id)
        texture(3, auraSpectrumTexture)
        texture(5, blur.texture)
        texture(1, mediaBlur?.texture ?: blur.texture)
        // Overlay texts and the intro/outro, all from media time.
        val duration = beatSync.trackDurationSeconds()
        val show = CoverStageMath.show(c, mediaSec, duration)
        // Shorts player: the card carries the cover, the name and the signature itself.
        val player = c.playerOn
        // No square on the stage: the Shorts card draws it, or the template hides it (1.19.0).
        val noSquare = player || !c.coverVisible
        if (!player) coverPlayerText.release()
        // The copy lives only while a screen effect is set (not toggled by the sections).
        if ((!player || !CoverExtras.screenFxOn(c)) && coverScreenFxCopy != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(coverScreenFxCopy), 0)
            coverScreenFxCopy = 0; coverScreenFxCopyW = 0; coverScreenFxCopyH = 0
        }
        if ((!player || c.player3d.refract <= .001f) && coverSceneCopy != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(coverSceneCopy), 0)
            coverSceneCopy = 0; coverSceneCopyW = 0; coverSceneCopyH = 0
        }
        val songOn = !player && c.songTextEnabled &&
            coverSongText.ensureSong(s.songTitle, s.songArtist, CoverStageMath.songAlign(c, aspect))
        val authorOn = !player && c.authorEnabled && coverAuthorText.ensureAuthor(c.authorText, c.authorCorner.left)
        if (!songOn) coverSongText.release()
        if (!authorOn) coverAuthorText.release()
        CoverStageMath.songRect(c, CoverStageMath.songHeight(c) * coverSongText.heightScale,
            coverSongText.aspect, aspect, coverRects, 0)
        CoverStageMath.textRect(c.authorCorner, CoverStageMath.authorHeight(c) * coverAuthorText.heightScale,
            c.authorMargin, coverAuthorText.aspect, aspect, coverRects, 4, c.authorOffsetX, c.authorOffsetY)
        val logoOn = c.logoEnabled && coverLogo.ensure(s.centerLogoUri)
        // Also forgets a failed image, so switching the logo back on retries it.
        if (!c.logoEnabled) coverLogo.release()
        if (logoOn) {
            // Gain above 1x is for the cover pulse; the logo keeps its 0..1 look.
            CoverLogo.motion(c, mediaSec, react.coerceAtMost(1f), coverLogoFx)
            CoverStageMath.textRect(c.logoCorner, CoverLogo.height(c), c.logoMargin, coverLogo.aspect,
                aspect, coverLogoRect, 0, c.logoOffsetX, c.logoOffsetY,
                // Room for the pulse (up to 1.16x), the float and the swing.
                CoverLogo.height(c) * .12f + .012f)
            // Pulse grows about the centre; float moves it up and down.
            val cx = (coverLogoRect[0] + coverLogoRect[2]) * .5f
            val cy = (coverLogoRect[1] + coverLogoRect[3]) * .5f + coverLogoFx[2]
            val hw = (coverLogoRect[2] - coverLogoRect[0]) * .5f * coverLogoFx[0]
            val hh = (coverLogoRect[3] - coverLogoRect[1]) * .5f * coverLogoFx[0]
            coverLogoRect[0] = cx - hw; coverLogoRect[1] = cy - hh
            coverLogoRect[2] = cx + hw; coverLogoRect[3] = cy + hh
        }
        texture(2, if (logoOn) coverLogo.id else coverArt.id)
        texture(6, if (songOn) coverSongText.id else coverArt.id)
        texture(7, if (authorOn) coverAuthorText.id else coverArt.id)
        p = coverStageProgram
        GLES30.glUseProgram(p)
        applyCam(p) // block 80 continuous camera
        uniform1i(p, "uCover", 4)
        uniform1i(p, "uSpec", 3)
        uniform1i(p, "uBlur", 5)
        uniform1i(p, "uMedia", 1)
        GLES30.glUniform4f(uniforms.loc(p, "uMediaA"),
            if (mediaBlur != null) mediaAlpha else 0f,
            coverMedia.width.toFloat() / max(1, coverMedia.height), c.bgMediaZoom, if (c.bgMediaMirror) 1f else 0f)
        GLES30.glUniform4f(uniforms.loc(p, "uMediaB"),
            c.bgMediaX, c.bgMediaY, c.bgMediaContrast, c.bgMediaSat)
        uniform1f(p, "uMediaBright", c.bgMediaBright)
        uniform1i(p, "uSongTex", 6)
        uniform1i(p, "uAuthorTex", 7)
        uniform1i(p, "uLogoTex", 2)
        uniform1f(p, "uLogoHaloLod", coverLogo.haloLod)
        GLES30.glUniform4f(uniforms.loc(p, "uLogoRect"),
            coverLogoRect[0], coverLogoRect[1], coverLogoRect[2], coverLogoRect[3])
        GLES30.glUniform4f(uniforms.loc(p, "uLogoFx"),
            if (logoOn) c.logoOpacity * show else 0f, coverLogoFx[1], coverLogoFx[3], coverLogoFx[4])
        uniform1f(p, "uShow", show)
        GLES30.glUniform4f(uniforms.loc(p, "uSongRect"),
            coverRects[0], coverRects[1], coverRects[2], coverRects[3])
        GLES30.glUniform4f(uniforms.loc(p, "uAuthorRect"),
            coverRects[4], coverRects[5], coverRects[6], coverRects[7])
        val songVis = CoverStageMath.songVisibility(c, mediaSec, duration)
        val reveal = c.songFx == CoverTextFx.REVEAL
        uniform1f(p, "uSongAlpha", if (songOn) CoverStageMath.textAlpha(c.songFx, c.songOpacity, c,
            mediaSec, react, show) * (if (reveal) 1f else songVis) else 0f)
        uniform1f(p, "uSongReveal", if (reveal) songVis else -1f)
        uniform1f(p, "uSongLeft", if (CoverStageMath.songAlign(c, aspect) == 1) 0f else 1f)
        uniform1f(p, "uAuthorAlpha", if (authorOn)
            CoverStageMath.textAlpha(c.authorFx, c.authorOpacity, c, mediaSec, react, show) else 0f)
        uniform1f(p, "uSongSheen", if (c.songFx == CoverTextFx.SHEEN) 1f else 0f)
        uniform1f(p, "uAuthorSheen", if (c.authorFx == CoverTextFx.SHEEN) 1f else 0f)
        uniform1f(p, "uHideCover", if (noSquare) 1f else 0f)
        // Shatter (1.29.0): from the media time and the analysed drops only.
        coverShatterOn = !noSquare && c.shatterEnabled && beatOfflineReady && beatSync.hasTimeline() &&
            CoverShatter.state(c, mediaTimeMs * 1000L, beatSync.sections().dropTimesUs, coverShatterState)
        // During the crack the stage keeps the whole cover; it hides it once the shards part.
        uniform1f(p, "uShatter", if (coverShatterOn && coverShatterState[1] > 0f) 1f else 0f)
        uniform1f(p, "uProgress", if (!player && c.progressBar && duration > 0f)
            (mediaSec / duration).coerceIn(0f, 1f) else -1f)
        uniform1f(p, "uProgressStyle", c.progressStyle.shaderValue)
        uniform1f(p, "uBarKick", coverPulse)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        uniform2f(p, "uCoverCrop", coverCrop[0], coverCrop[1])
        uniform1f(p, "uCoverLods", coverArt.lods)
        uniform1f(p, "uTime", mediaSec)
        uniform1f(p, "uKickBg", coverBeat[0])
        uniform1f(p, "uKickCover", coverBeat[1])
        uniform1f(p, "uKickAge", kickAge)
        uniform1f(p, "uEchoGate", if (coverBeatOn) 1f else 0f)
        uniform3f(p, "uBgMotion", coverBgMotion[0], coverBgMotion[1], coverBgMotion[2])
        uniform3f(p, "uCoverMotion", coverMotion[0], coverMotion[1], coverMotion[2])
        uniform2f(p, "uTilt", coverMotion[3], coverMotion[4])
        uniform2f(p, "uStageZoom", bgScale, coverScale)
        uniform1f(p, "uFxLayer", c.fxLayer.shaderValue)
        val sf = coverScreenFx
        sf[0] = coverVhs[0]; sf[1] = coverVhs[1]; sf[2] = coverVhs[2]; sf[3] = c.vhsScanlines * level
        sf[4] = c.vhsNoise * level + .8f * rewind; sf[5] = c.vhsTape * level; sf[6] = c.fxLens * level; sf[7] = c.fxCrt
        // Screen effects 2: the tape ones follow the sections like the other VHS
        // effects; bloom, halftone, depth of field and duotone are a look and stay whole.
        sf[8] = c.vhsWarp * level + 1.2f * rewind; sf[9] = c.vhsBars * level + .9f * rewind; sf[10] = c.fxBloom; sf[11] = c.fxHalftone
        sf[12] = c.fxDuotone
        sf[13] = max(CoverFx.mosaic(c, coverFxDrives[2]) * level, if (glitch > .03f) .55f * glitch else 0f)
        sf[14] = c.beatColor * coverFxDrives[1] * level
        // 1.47.0: with the Shorts card on and the effects on the whole picture, the stage
        // leaves them out and the pass after the card runs them over stage and card.
        coverScreenFxOver = player && c.fxLayer == CoverFxLayer.ALL && CoverScreenFx.active(sf)
        val sk = if (coverScreenFxOver) 0f else 1f
        GLES30.glUniform4f(uniforms.loc(p, "uVhsA"), sf[0] * sk, sf[1] * sk, sf[2] * sk, sf[3] * sk)
        GLES30.glUniform4f(uniforms.loc(p, "uFxB"), sf[4] * sk, sf[5] * sk, sf[6] * sk, sf[7] * sk)
        GLES30.glUniform4f(uniforms.loc(p, "uFxC"), sf[8] * sk, sf[9] * sk, sf[10] * sk, sf[11] * sk)
        GLES30.glUniform4f(uniforms.loc(p, "uFxD"), c.fxDof, sf[12] * sk, 0f, 0f)
        uniform1f(p, "uMosaic", sf[13] * sk)
        uniform1f(p, "uBeatVig", c.beatVignette * coverFxDrives[0] * level)
        GLES30.glUniform4f(uniforms.loc(p, "uBeatColor"),
            coverBeatRgb[0], coverBeatRgb[1], coverBeatRgb[2], sf[14] * sk)
        uniform2f(p, "uTransition", coverSection[1], coverSection[2])
        // The ring is a visualizer: calm parts dim it, but never switch it off.
        // 1.47.0: with the Shorts card on, the ring runs round the card (no square, no ring
        // only when the template hides the cover without a card).
        val ringRound = if (player) true else c.coverVisible
        if (player) {
            CoverPlayerMath.ringBox(c.playerStyle, aspect, c.playerSize, c.playerY, coverP3d[CoverPlayer3d.SCALE], coverRingBox, c.player3d.custom)
            // 1.50.0: the ring stays on the card through the hook's zoom and shake.
            CoverPlayerMath.hookAlign(coverRingBox, coverHook[CoverHook.ZOOM], coverHook[CoverHook.SHAKE_X],
                coverHook[CoverHook.SHAKE_Y], aspect)
        }
        GLES30.glUniform4f(uniforms.loc(p, "uRingBox"),
            if (player) coverRingBox[CoverPlayerMath.BOX_X] else 0f, if (player) coverRingBox[CoverPlayerMath.BOX_Y] else 0f,
            if (player) coverRingBox[CoverPlayerMath.BOX_HW] else 0f, if (player) coverRingBox[CoverPlayerMath.BOX_HH] else 0f)
        uniform1f(p, "uRingBoxR", if (player) coverRingBox[CoverPlayerMath.BOX_R] else 0f)
        // The ring opens and closes with the card, never before it.
        val ringOpen = if (player) CoverPlayerMath.ringOpen(c.playerStyle, CoverPlayerMath.intro(c.playerIntro,
            mediaSec - CoverOpening.delay(c), duration - CoverOpening.delay(c))) else 1f
        GLES30.glUniform4f(uniforms.loc(p, "uRing"), if (ringRound) c.ringStyle.shaderValue else 0f,
            c.ringAmount * (.4f + .6f * level) * ringOpen, c.ringGap,
            (if (directOn) react else engine.bass).coerceIn(0f, 1f))
        uniform2f(p, "uRing2", c.ringThickness, CoverStageMath.ringSpinTurns(c, mediaSec))
        GLES30.glUniform4f(uniforms.loc(p, "uRingColor"),
            coverRingRgb[0], coverRingRgb[1], coverRingRgb[2], if (c.ringRainbow) 2f else coverRingRgb[3])
        uniform1f(p, "uBeatColorMode", coverBeatRgb[3])
        // The streak follows the square: none when the square is hidden or under the Shorts player.
        uniform2f(p, "uCine", if (noSquare) 0f else c.cineStreak,
            (if (kickValid) kickEnv * level else 0f).coerceIn(0f, 1.2f))
        uniform1f(p, "uCoverSize", CoverStageMath.coverSide(c, aspect))
        uniform1f(p, "uCoverY", CoverStageMath.coverCenterY(c, aspect))
        uniform1f(p, "uCoverX", CoverStageMath.coverCenterX(c, aspect))
        uniform1f(p, "uCoverRadius", c.coverRadius)
        // Vinyl (1.25.0), CD and cassette (1.28.0): angle from the media time and the
        // analysed drops only; the cassette's tape follows the song's progress.
        val shape = if (noSquare) CoverShape.SQUARE else c.coverShape
        val spins = shape.spins
        val drops = if (spins && beatOfflineReady && beatSync.hasTimeline()) beatSync.sections().dropTimesUs
            else NO_DROPS
        GLES30.glUniform4f(uniforms.loc(p, "uVinyl"), shape.shaderValue,
            if (spins) (CoverVinyl.turnsAtUs(c, mediaTimeMs * 1000L, drops) * 2.0 * Math.PI).toFloat() else 0f,
            if (shape == CoverShape.CD) 1f else CoverVinyl.labelRadius(c),
            if (shape == CoverShape.CASSETTE && duration > 0f) (mediaSec / duration).coerceIn(0f, 1f) else 0f)
        uniform1f(p, "uCoverShadow", if (noSquare) 0f else c.coverShadow)
        uniform1f(p, "uCoverBorder", c.coverBorder)
        uniform3f(p, "uBorderColor", coverBorder.red, coverBorder.green, coverBorder.blue)
        uniform1f(p, "uCoverGlow", if (noSquare) 0f else c.coverGlow)
        uniform1f(p, "uCoverPulse", if (coverBeatOn) c.coverPulse else 0f)
        uniform1f(p, "uBgZoom", c.bgZoom)
        uniform1f(p, "uBgBright", c.bgBrightness)
        uniform1f(p, "uBgSat", c.bgSaturation)
        uniform1f(p, "uBgVignette", c.bgVignette)
        uniform1f(p, "uFxZoom", if (bgFx) c.bgBeatZoom else 0f)
        uniform1f(p, "uFxFlash", if (bgFx) c.bgBeatFlash else 0f)
        uniform1f(p, "uFxShock", if (bgFx && kickValid) c.bgBeatShock else 0f)
        uniform1f(p, "uFxSplit", if (bgFx) c.bgBeatSplit else 0f)
        uniform1f(p, "uDWave", c.distortWave)
        uniform1f(p, "uDLiquid", c.distortLiquid)
        uniform1f(p, "uDSwirl", c.distortSwirl)
        uniform1f(p, "uDHeat", c.distortHeat)
        uniform1f(p, "uDSpeed", c.distortSpeed)
        // 1.38.0: slices follow the newest analysed kick (its id from the kick's own media time,
        // so it never changes inside one kick); the push follows the smooth kick envelope.
        val distortReady = beatOfflineReady && beatSync.hasTimeline()
        var sliceAge = -1f
        var sliceId = 0f
        if (distortReady && beatFrame.recentKickCount > 0 && beatFrame.recentKickAgesMs[0] < 600f) {
            val ageUs = kotlin.math.round(beatFrame.recentKickAgesMs[0] * 1000f).toLong()
            sliceAge = ageUs / 1_000_000f
            sliceId = (((beatFrame.mediaTimeUs - ageUs) / 1000L) % 997L).toFloat()
        }
        uniform4f(p, "uDist2", c.distortFx.ripple, c.distortFx.kaleido, c.distortFx.lens,
            if (distortReady) c.distortFx.slices else 0f)
        uniform4f(p, "uDist3", c.distortFx.mirror.shaderValue,
            if (distortReady) c.distortFx.kick * kickEnv.coerceIn(0f, 1f) * 1.5f else 0f, sliceAge, sliceId)
        uniform1f(p, "uDust", c.fxDust)
        uniform1f(p, "uLeak", c.fxLightLeak)
        uniform1f(p, "uSheen", c.fxSheen)
        uniform1f(p, "uSheenPos", coverSheen.position(mediaTimeUs, c.fxSheenBeat))
        CoverTint.stageTargets(c, coverTintWhere)
        GLES30.glUniform4f(uniforms.loc(p, "uTint"), coverTintRgb[0], coverTintRgb[1], coverTintRgb[2], c.tintAmount)
        uniform2f(p, "uTintWhere", coverTintWhere[0], coverTintWhere[1])
        uniform1f(p, "uGrain", c.fxGrain)
        uniform1f(p, "uEcho", if (noSquare) 0f else c.fxEcho)
        uniform1f(p, "uReflect", if (noSquare) 0f else max(c.fxReflection, c.player3d.floor))
        uniform1f(p, "uSpectrum", if (noSquare) 0f else c.fxSpectrum)
        val onBlack = player && c.playerBackdrop
        // The template's background (1.19.0) wins; else the Shorts black backdrop; else the photo.
        uniform1f(p, "uBlackBg", when {
            c.bgMode != CoverBgMode.PHOTO -> c.bgMode.shaderValue
            onBlack -> 1f
            else -> 0f
        })
        GLES30.glUniform4f(uniforms.loc(p, "uWave"), c.waveLine,
            CoverStageMath.waveLineY(c), CoverStageMath.waveLineHalfWidth(c, aspect), c.waveLineHeight)
        uniform1f(p, "uGridPx", coverStageGridPx)
        GLES30.glUniform4f(uniforms.loc(p, "uBgFx"), c.fxGrid, c.fxFloaters, c.fxAurora, c.fxFloaterSize)
        GLES30.glUniform4f(uniforms.loc(p, "uExtra"),
            coverExtraRgb[0], coverExtraRgb[1], coverExtraRgb[2], coverExtraRgb[3])
        uniform3f(p, "uExtraDrive", coverExtraDrive[0], coverExtraDrive[1], coverExtraDrive[2])
        uniform2f(p, "uOutline", c.fxOutline, c.fxOutlineWave)
        uniform1f(p, "uBorderMode", c.borderLineMode.shaderValue)
        // 1.48.0 travel backgrounds: the journey distance from media time and the analysed
        // kicks and drops (rebuilt only when the analysis changes), the drop from the bus.
        val sfx = c.stageFx
        if (sfx.on) {
            val warpBus = if (beatOfflineReady && beatSync.hasTimeline()) beatSync.events() else null
            if (warpBus !== coverWarpBus) {
                coverWarpBus = warpBus
                coverWarp = if (warpBus != null) CoverWarp.from(warpBus) else CoverWarp.EMPTY
            }
            val warpDrop = if (warpBus != null) warpBus.envelope(MusicEventKind.DROP, now,
                FelineRebornShader.DROP_RESPONSE).coerceIn(0f, 1f) else 0f
            uniform4f(p, "uWarp", sfx.hyperspace, sfx.tunnel, sfx.lasers,
                coverWarp.distance(mediaTimeUs, CoverWarp.speed(sfx), CoverWarp.push(sfx)))
            uniform2f(p, "uWarp2", coverExtraDrive[1].coerceIn(0f, 1.4f), warpDrop * level)
            if (sfx.lasers > 0f) {
                CoverLasers.beams(aspect, mediaSec, coverLaserBeams)
                GLES30.glUniform4fv(uniforms.loc(p, "uLaser"), CoverLasers.BEAMS, coverLaserBeams, 0)
            }
        } else {
            uniform4f(p, "uWarp", 0f, 0f, 0f, 0f)
            uniform2f(p, "uWarp2", 0f, 0f)
        }
        if (onBlack && c.bgMode == CoverBgMode.PHOTO && !CoverExtras.stageOnBlack(c)) {
            // Black backdrop with nothing to show on it: a plain clear (as before 1.18.0).
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
        } else {
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }

        // Pass 2b (1.29.0): the cover's shards, before the POST so the camera carries them too.
        if (coverShatterOn) {
            // Same cover as the stage pass: centre, side (zoom, pulse, intro) and rotation.
            val pulse = if (coverBeatOn) 1f + kotlin.math.min(coverBeat[1], 1.4f) * c.coverPulse * .07f else 1f
            drawCoverShatter(c, aspect, CoverStageMath.coverSide(c, aspect) * coverScale * pulse * (.94f + .06f * show), shape, show)
        }

        // Pass 3: kick particles over the stage, before the POST so the camera carries them.
        // 1.18.0: also behind a Shorts card (the card is drawn after the POST, over them).
        // 1.40.0: the drop fires a big burst; with the particles off it uses the drop style's own.
        val dropAge = coverDrop[CoverDrop.AGE]
        val burstAge = coverDrop[CoverDrop.BURST_AGE]
        val burstOnly = c.particleStyle == CoverParticleStyle.OFF && dropStyle.burst != CoverParticleStyle.OFF &&
            burstAge >= 0f && burstAge <= CoverParticles.lifeSec(dropStyle.burst)
        val partStyle = if (burstOnly) dropStyle.burst else c.particleStyle
        val partDensity = if (burstOnly) .85f * c.dropFx.amount else c.particleAmount * level
        if (partStyle != CoverParticleStyle.OFF && beatOfflineReady && partDensity > .01f) {
            if (coverParticleProgram == 0) {
                coverParticleProgram = runCatching { link(CoverParticlesShader.VS, CoverParticlesShader.FS) }
                    .onFailure { Log.e("EternoCover", "Cover particles shader unavailable", it) }
                    .getOrDefault(-1)
            }
            // Block 84: particle bursts from the same hit list as the shake.
            var found = if (coverParticleProgram > 0 && !burstOnly && AveeSyncTest.enabled &&
                c.player3d.custom.syncLabMode == SyncLabMode.AVEE_PURE) {
                val drive = CoverReact.drive(c, beatSync.punch(), now, 0f)
                if (drive > .05f && coverPartAge.isNotEmpty()) {
                    coverPartAge[0] = 0f; coverPartStrength[0] = drive.coerceIn(0f, 1f)
                    coverPartSeed[0] = .5f; 1
                } else 0
            } else if (coverParticleProgram > 0 && !burstOnly)
                CoverShakeHits.bursts(shakeHitsFor(c), now, coverPartAge, coverPartStrength, coverPartSeed) else 0
            if (coverParticleProgram > 0 && c.dropFx.on)
                found = CoverDrop.injectBurst(coverDrop, found, coverPartAge, coverPartStrength, coverPartSeed)
            val bursts = CoverParticles.filter(partStyle, found, coverPartAge, coverPartStrength, coverPartSeed)
            if (bursts > 0) {
                val pp = coverParticleProgram
                GLES30.glUseProgram(pp)
                applyCam(pp) // block 80 continuous camera
                // Same square as the stage pass: centre, side, rotation and 3D lean.
                val pulse = if (coverBeatOn) 1f + kotlin.math.min(coverBeat[1], 1.4f) * c.coverPulse * .07f else 1f
                val side = CoverStageMath.coverSide(c, aspect) * coverScale * pulse * (.94f + .06f * show)
                uniform2f(pp, "uAspect", fullW.toFloat(), fullH.toFloat())
                uniform2f(pp, "uCoverC", CoverStageMath.coverCenterX(c, aspect) + coverMotion[0],
                    CoverStageMath.coverCenterY(c, aspect) + coverMotion[1])
                uniform1f(pp, "uCoverS", side)
                uniform1f(pp, "uCoverRot", coverMotion[2])
                uniform2f(pp, "uTilt", coverMotion[3], coverMotion[4])
                uniform1f(pp, "uCoverH", c.coverShape.heightFrac)
                GLES30.glUniform1i(uniforms.loc(pp, "uStyle"), partStyle.shaderValue)
                GLES30.glUniform1i(uniforms.loc(pp, "uBursts"), bursts)
                GLES30.glUniform1fv(uniforms.loc(pp, "uAge"), bursts, coverPartAge, 0)
                GLES30.glUniform1fv(uniforms.loc(pp, "uStrength"), bursts, coverPartStrength, 0)
                GLES30.glUniform1fv(uniforms.loc(pp, "uSeed"), bursts, coverPartSeed, 0)
                uniform1f(pp, "uDensity", partDensity * show)
                uniform1f(pp, "uSize", c.particleSize)
                uniform1f(pp, "uSpeed", c.particleSpeed)
                uniform1i(pp, "uCover", 4)
                uniform1f(pp, "uCoverLods", coverArt.lods)
                GLES30.glUniform4f(uniforms.loc(pp, "uColor"),
                    coverPartRgb[0], coverPartRgb[1], coverPartRgb[2], coverPartRgb[3])
                GLES30.glEnable(GLES30.GL_BLEND)
                // Smoke, confetti and petals are solid (premultiplied over); light adds.
                if (partStyle == CoverParticleStyle.SMOKE || partStyle == CoverParticleStyle.CONFETTI ||
                    partStyle == CoverParticleStyle.PETALS)
                    GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                else GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
                GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, 6, bursts * CoverParticles.PER_BURST)
                GLES30.glDisable(GLES30.GL_BLEND)
            }
        }

        // Shared POST pass: the creator can still add a camera preset or Cinema Engine.
        val time = engine.time * s.sceneSpeed
        val beat = (if (beatFrame.beat > 0f) beatFrame.beat else engine.beat * .6f).coerceIn(0f, 1f)
        val dropEnv = beatSync.events().envelope(MusicEventKind.DROP, now,
            FelineRebornShader.DROP_RESPONSE).coerceIn(0f, 1f)
        val kick = engine.beat.coerceIn(0f, 1f)
        val controls = s.crimson.sanitized()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previousFbo[0])
        GLES30.glViewport(viewport[0], viewport[1], viewport[2], viewport[3])
        texture(0, compose.texture)
        p = felinePostProgram
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        uniform1i(p, "uScene", 0)
        uniform2f(p, "uAspect", fullW.toFloat(), fullH.toFloat())
        PostCamera.compute(mediaSec, time, beat, kick, kickAge,
            beatFrame.snare, controls.kickRippleLevel * s.beatSyncImpact, controls.motionLevel,
            s.cameraPreset, postCamera, s.effectStack)
        CinemaEngine.compute(mediaSec, beat, kick, kickAge,
            dropEnv, s.cinemaMode, s.cinemaFlare, s.cinemaBars, s.quality, cinemaParams)
        // The camera beat shake rides on top of the creator's camera preset. Frame-height
        // units become UV: x is divided by the aspect; the overscan hides the edges.
        val cam = c.shakeTarget == CoverShakeTarget.CAMERA
        val camX = if (cam) coverShake[0] / aspect else 0f
        val camY = if (cam) coverShake[1] else 0f
        val camZoom = if (cam) CoverShake.overscan(c, aspect) * (1f + coverShake[3]) else 1f
        // Only the shake's own smear is limited; the preset's smear stays as before.
        var shakeVx = if (cam) coverShake[4] / aspect * .5f else 0f
        var shakeVy = if (cam) coverShake[5] * .5f else 0f
        val shakeVlen = kotlin.math.sqrt(shakeVx * shakeVx + shakeVy * shakeVy)
        if (shakeVlen > .02f) { shakeVx *= .02f / shakeVlen; shakeVy *= .02f / shakeVlen }
        // 1.23.0 transitions on the camera: whip (sideways slide and smear, in UV so
        // the zoom margin covers it in any aspect), spin (roll with a covering zoom)
        // and the RGB shock (split and a small punch).
        val whip = coverSection[CoverSectionFx.WHIP]
        val spin = coverSection[CoverSectionFx.SPIN]
        val rgbShock = coverSection[CoverSectionFx.RGB]
        val velX = postCamera[7] + shakeVx + .030f * whip + coverEdit[CoverEdit.VEL_X]
        val velY = postCamera[8] + shakeVy
        // A tiny zoom hit is not worth the 10-tap radial blur path.
        val shakeAmount = if (cam && coverShake[3] * .8f >= .01f) coverShake[3] * .8f else 0f
        val split = if (cam) coverShake[6] else 0f
        val postShakeX = postCamera[0] + cinemaParams[4] + camX + .035f * whip + coverDrop[CoverDrop.RUMBLE_X] / aspect +
            coverEdit[CoverEdit.SHAKE_X] + coverHook[CoverHook.SHAKE_X]
        val postShakeY = postCamera[1] + cinemaParams[5] + camY + coverDrop[CoverDrop.RUMBLE_Y] + coverEdit[CoverEdit.SHAKE_Y] +
            coverHook[CoverHook.SHAKE_Y]
        val editRoll = coverEdit[CoverEdit.ROLL]
        val postRoll = postCamera[2] + (if (cam) coverShake[2] else 0f) + CoverSectionFx.SPIN_ROLL * spin + editRoll
        val punch = coverSection[3]
        val postZoom = (postCamera[3] + cinemaParams[6]) * camZoom * (1f + .12f * punch) *
            (1f + .15f * kotlin.math.abs(whip)) * (1f + .05f * rgbShock) *
            CoverSectionFx.rollCover(CoverSectionFx.SPIN_ROLL * spin, aspect) *
            (1f + .10f * dropStyle.punch * dropHit) * (1f + 2.3f * .010f * dropStyle.rumble * dropBuild * max(1f, 1f / aspect)) *
            coverEdit[CoverEdit.ZOOM] * CoverSectionFx.rollCover(editRoll, aspect) * coverHook[CoverHook.ZOOM]
        uniform2f(p, "uShake", postShakeX, postShakeY)
        uniform1f(p, "uRoll", postRoll)
        uniform1f(p, "uZoom", postZoom)
        // Like the shake: a fading punch below 1% is not worth the 10-tap blur.
        val punchSum = .25f * punch + .18f * kotlin.math.abs(spin) + .06f * rgbShock + .22f * dropStyle.punch * dropHit +
            coverEdit[CoverEdit.PUNCH]
        // A strong whip smear needs the 10-tap path: the 4-tap one shows ghost copies.
        val punchAmount = if (punchSum >= .01f) punchSum
            else if (kotlin.math.abs(whip) > .02f || kotlin.math.abs(coverEdit[CoverEdit.VEL_X]) > .02f) .004f else 0f
        uniform1f(p, "uAmount", postCamera[4] + shakeAmount + punchAmount)
        val glitchSplit = .010f * coverSection[4] + .022f * rgbShock + .028f * dropStyle.split * dropHit
        uniform2f(p, "uSplit", postCamera[5] + split + glitchSplit, postCamera[6] - split * .4f)
        uniform2f(p, "uVel", velX, velY)
        uniform1f(p, "uImpactFrame", max(if (s.impactFrames) beatSync.impactAt(now) *
            s.effectStack.gain(StackEffect.IMPACT).coerceIn(0f, 1f) else 0f, coverEdit[CoverEdit.INVERT]))
        // Texts and the logo are drawn into the stage before the POST: no mirror cut then,
        // or they would read backwards (the Shorts card comes after the POST and is safe).
        uniform1f(p, "uMirror", if (songOn || authorOn || logoOn) 0f else coverEdit[CoverEdit.MIRROR])
        uniform1f(p, "uCinemaFlare", cinemaParams[0])
        uniform3f(p, "uCinemaFlareColor", cinemaParams[1], cinemaParams[2], cinemaParams[3])
        uniform1f(p, "uCinemaCa", cinemaParams[7])
        uniform1f(p, "uCinemaFilmic", cinemaParams[8])
        // 1.35.0: the Cover Stage letterbox and grade live here, fixed on screen and over every layer.
        uniform1f(p, "uCinemaLetterbox", max(cinemaParams[9], coverCineBar))
        uniform2f(p, "uFilmGrade", c.cineGrade.shaderValue, c.cineGradeAmount)
        GLES30.glUniform4f(uniforms.loc(p, "uFilmTint"), coverTintRgb[0], coverTintRgb[1], coverTintRgb[2],
            if (CoverTint.general(c)) c.tintAmount else 0f)
        uniform4f(p, "uDrop", dropStyle.drain * dropBuild, .8f * coverDrop[CoverDrop.PULSE] * c.dropFx.amount,
            if (dropAge >= 0f) dropStyle.shock * c.dropFx.amount else 0f, dropAge)
        uniform4f(p, "uDropTint", coverDropRgb[0], coverDropRgb[1], coverDropRgb[2], .30f * coverDrop[CoverDrop.COLOR])
        uniform1f(p, "uCinemaDrop", dropEnv)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        // Pass 4: the Shorts player card at the frame's full size (never resampled).
        if (player) drawCoverPlayer(s, c, previousFbo[0], viewport[0], viewport[1], viewport[2],
            viewport[3], aspect, mediaSec, duration, show, react, postShakeX - coverHook[CoverHook.SHAKE_X],
            postShakeY - coverHook[CoverHook.SHAKE_Y], postRoll, postZoom / coverHook[CoverHook.ZOOM], velX, velY)
        // 1.47.0: the VHS and screen effects over the card too (the stage pass left them out).
        if (player && coverScreenFxOver) drawCoverScreenFx(previousFbo[0], viewport, mediaSec)
        // Efeitos 2.0 front layer: light over the stage, the card and the texts.
        if (CoverExtras.frontOn(c)) drawCoverFront(c, previousFbo[0], viewport, show)
        // 1.40.0: the drop flash goes over every layer, the Shorts card included.
        if (dropAge >= 0f && dropStyle.flash > 0f) drawDropFlash(dropStyle.flash * c.dropFx.amount *
            kotlin.math.exp(-dropAge * 9f), previousFbo[0], viewport)
        // The hook overlay is drawn at the very end of the frame (after the lyrics, tags,
        // opening card, end screen and subscribe button): see onDrawFrame.
        coverHookAccent = if (c.dropFx.on) dropStyle.tint else 0xFF3D7A
        GLES30.glBindVertexArray(0)
    }

    /** Background photo: bounded size, mipmapped so the shader can blur cheaply. */
    private fun createFelineBackground(uriString: String): Int {
        val context = appContext ?: return 0
        // SAF image, or background restored from a complete backup.
        if (!uriString.startsWith("content://") && !uriString.startsWith("file://")) return 0
        return runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            StudioMediaFiles.open(context, uriString)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }
            options.inJustDecodeBounds = false
            options.inSampleSize = max(1, max(options.outWidth, options.outHeight) / 1280)
            val bitmap = StudioMediaFiles.open(context, uriString)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return@runCatching 0
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
                GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            bitmap.recycle()
            ids[0]
        }.onFailure { Log.w("EternoFeline", "Imagem de fundo inacessível", it) }
            .getOrDefault(0)
    }

    /** Avee-inspired form, but Aura's deterministic PCM texture and kick clock. */
    private fun drawCrimson(s: VisualizerSettings) {
        if (crimsonProgram == 0) {
            crimsonProgram = runCatching { link(FULLSCREEN_VS, CrimsonAveeShader.FRAGMENT) }
                .onFailure { Log.e("EternoCrimson", "Crimson shader indisponível", it) }
                .getOrDefault(-1)
        }
        if (crimsonProgram < 0) {
            GLES30.glClearColor(.004f, .001f, .003f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val v = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((v * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        val background = s.composition.layer(LayerId.BACKGROUND).at(mediaTimeMs)
        val spectrum = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
        val audio = CompositionAudio.sample(spectrum, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val palette = s.artPalette()
        GLES30.glUseProgram(crimsonProgram)
        applyCam(crimsonProgram) // block 80 continuous camera
        uniform1i(crimsonProgram, "uBands", 3)
        uniform2f(crimsonProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform2f(crimsonProgram, "uOffset", spectrum.x, spectrum.y)
        uniform1f(crimsonProgram, "uScale", (s.radius / .39f * spectrum.scale).coerceIn(.3f, 2.5f))
        uniform1f(crimsonProgram, "uThickness", s.thickness)
        uniform1f(crimsonProgram, "uTime", engine.time * s.sceneSpeed)
        uniform1f(crimsonProgram, "uBass", (audio.bass * s.bassStrength).coerceIn(0f, 1f))
        uniform1f(crimsonProgram, "uSub", auraAudio.sub)
        uniform1f(crimsonProgram, "uMid", auraAudio.mid + auraAudio.lowMid * .35f)
        uniform1f(crimsonProgram, "uHigh", auraAudio.high + auraAudio.air * .3f)
        uniform1f(crimsonProgram, "uKick", audio.kick.coerceIn(0f, 1f))
        uniform1f(crimsonProgram, "uKickAge",
            if (engine.kickAgeMs >= 0f) engine.kickAgeMs * .001f else -1f)
        uniform1f(crimsonProgram, "uFluid", s.fluidStrength)
        uniform1f(crimsonProgram, "uGlow", s.glowStrength)
        uniform1f(crimsonProgram, "uRingOpacity",
            if (spectrum.visible) spectrum.opacity else 0f)
        val controls = s.crimson.sanitized()
        val particles = s.composition.layer(LayerId.PARTICLES).at(mediaTimeMs)
        uniform1f(crimsonProgram, "uRingLevel", controls.ringLevel)
        uniform1f(crimsonProgram, "uBarsLevel", controls.outerBarsLevel)
        uniform1f(crimsonProgram, "uBarsWidth", controls.outerBarsWidth)
        uniform1f(crimsonProgram, "uRibbonsLevel", controls.ribbonLevel)
        uniform1f(crimsonProgram, "uParticlesLevel",
            if (s.particlesEnabled && particles.visible) controls.particleLevel *
                particles.opacity else 0f)
        uniform1f(crimsonProgram, "uAtmosphereLevel", controls.atmosphereLevel)
        uniform1f(crimsonProgram, "uRippleLevel", controls.kickRippleLevel)
        // Same visual features on preview and export. Quality controls FBO size,
        // not a different number of effects or frequencies.
        uniform1f(crimsonProgram, "uDetail", 1f)
        uniform1f(crimsonProgram, "uLayerOpacity", background.opacity)
        uniform3f(crimsonProgram, "uColor0", palette.top.red, palette.top.green, palette.top.blue)
        uniform3f(crimsonProgram, "uColor1", palette.middle.red, palette.middle.green, palette.middle.blue)
        uniform3f(crimsonProgram, "uColor2", palette.bottom.red, palette.bottom.green, palette.bottom.blue)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }


    /**
     * Source-based .viz scene, not a reuse of the Aura/Crimson shaders.
     * Multiple circular FFT rings + four user-supplied transparent wave paths.
     * Both EGL preview and offline MP4 call this same method at the same media time.
     */
    private fun drawReference(s: VisualizerSettings) {
        if (referenceProgram == 0) {
            referenceProgram = runCatching { link(FULLSCREEN_VS, VizReferenceShader.FRAGMENT) }
                .onFailure { Log.e("EternoReference", "Shader da referência indisponível", it) }
                .getOrDefault(-1)
        }
        if (referenceProgram < 0) {
            GLES30.glClearColor(.005f, .001f, .002f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            return
        }
        if (referenceWaveTexture == 0) referenceWaveTexture = AveeVizWaveMap.createTexture()
        if (auraSpectrumTexture == 0) auraSpectrumTexture = createAuraSpectrumTexture()
        auraSpectrumBytes.clear()
        for (i in 0 until 64) {
            val value = spectrumFrame[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            auraSpectrumBytes.put((value * 255f).toInt().toByte())
        }
        auraSpectrumBytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, auraSpectrumTexture)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, 64, 1,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, auraSpectrumBytes)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, referenceWaveTexture)
        val background = s.composition.layer(LayerId.BACKGROUND).at(mediaTimeMs)
        val spectrum = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
        val particles = s.composition.layer(LayerId.PARTICLES).at(mediaTimeMs)
        val audio = CompositionAudio.sample(spectrum, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val palette = s.artPalette()
        val ctrl = s.crimson.sanitized()
        val sourceKey = "${s.referenceScenePath}|${s.referenceSceneEditsPath}"
        if (sourceKey != cachedReferenceSceneKey) {
            cachedReferenceSceneKey = sourceKey
            val app = appContext
            cachedReferenceDescriptor = if (s.referenceScenePath.isBlank() ||
                app == null) AveeVizRuntimeDescriptor()
            else runCatching {
                AveeSceneEditStore.load(app,
                    s.referenceScenePath, s.referenceSceneEditsPath)
                    ?.let(AveeVizRuntimeDescriptor::fromGraph)
            }.onFailure {
                Log.w("EternoReference", "Arquivo .viz ainda não interpretado", it)
            }.getOrNull() ?: AveeVizRuntimeDescriptor()
        }
        GLES30.glUseProgram(referenceProgram)
        applyCam(referenceProgram) // block 80 continuous camera
        uniform1i(referenceProgram, "uBands", 3)
        uniform1i(referenceProgram, "uWaveArt", 4)
        uniform2f(referenceProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform2f(referenceProgram, "uOffset", spectrum.x, spectrum.y)
        uniform1f(referenceProgram, "uScale", (s.radius / .39f * spectrum.scale).coerceIn(.30f, 2.5f))
        uniform1f(referenceProgram, "uTime", engine.time * s.sceneSpeed)
        uniform1f(referenceProgram, "uBass", (audio.bass * s.bassStrength).coerceIn(0f, 1f))
        uniform1f(referenceProgram, "uSub", auraAudio.sub)
        uniform1f(referenceProgram, "uMid", auraAudio.mid)
        uniform1f(referenceProgram, "uHigh", auraAudio.high + .3f*auraAudio.air)
        uniform1f(referenceProgram, "uKick", audio.kick.coerceIn(0f, 1f))
        uniform1f(referenceProgram, "uKickAge",
            if (engine.kickAgeMs>=0f) engine.kickAgeMs*.001f else -1f)
        uniform1f(referenceProgram, "uGlow", s.glowStrength)
        uniform1f(referenceProgram, "uFluid", s.fluidStrength)
        uniform1f(referenceProgram, "uThickness", s.thickness)
        uniform1f(referenceProgram, "uRingOpacity", if (spectrum.visible) spectrum.opacity else 0f)
        uniform1f(referenceProgram, "uLayerOpacity", background.opacity)
        uniform1f(referenceProgram, "uRingLevel", ctrl.ringLevel)
        uniform1f(referenceProgram, "uSourceRingCount",
            cachedReferenceDescriptor.ringCount.toFloat())
        uniform1f(referenceProgram, "uSourceRingScale",
            cachedReferenceDescriptor.ringScale)
        uniform1f(referenceProgram, "uBarsLevel", ctrl.outerBarsLevel)
        uniform1f(referenceProgram, "uBarsWidth", ctrl.outerBarsWidth)
        uniform1f(referenceProgram, "uRibbonsLevel", ctrl.ribbonLevel)
        uniform1f(referenceProgram, "uParticlesLevel",
            if (particles.visible && s.particlesEnabled)
                ctrl.particleLevel * particles.opacity else 0f)
        uniform1f(referenceProgram, "uAtmosphereLevel", ctrl.atmosphereLevel)
        uniform1f(referenceProgram, "uRippleLevel", ctrl.kickRippleLevel)
        uniform3f(referenceProgram, "uColor0", palette.top.red, palette.top.green, palette.top.blue)
        uniform3f(referenceProgram, "uColor1", palette.middle.red, palette.middle.green, palette.middle.blue)
        uniform3f(referenceProgram, "uColor2", palette.bottom.red, palette.bottom.green, palette.bottom.blue)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawReferenceIdentity(s: VisualizerSettings, layer: LayerConfig, response: Float) {
        if (titleProgram == 0) return
        val hasLogo = s.centerLogoEnabled && crimsonLogoTexture != 0
        val logoOpacity = CrimsonFrameLogic.logoOpacity(mediaTimeMs, s.logoPeriodSeconds, hasLogo)
        val nameTex = if (referenceNameTexture != 0) referenceNameTexture else crimsonTitleTexture
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(titleProgram)
        identityCam(titleProgram) // block 80 continuous camera
        val tint = s.artPalette().middle
        uniform1i(titleProgram, "uLogo", 2)
        uniform2f(titleProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(titleProgram, "uReactive", response)
        uniform2f(titleProgram, "uOffset", layer.x, layer.y)
        uniform1f(titleProgram, "uScale", .52f * layer.scale *
            s.crimson.logoScale * (s.radius/.39f))
        uniform1f(titleProgram, "uRotation", layer.rotation*.0174532925f)
        uniform1f(titleProgram, "uSoftMask", layer.softMask)
        uniform3f(titleProgram, "uTint", tint.red, tint.green, tint.blue)
        uniform1f(titleProgram, "uRecolor", 1f)
        uniform1f(titleProgram, "uIdentityGlow", s.glowStrength*.6f)
        if (nameTex != 0 && s.centerNameTextEnabled && logoOpacity < .999f) {
            texture(2, nameTex)
            uniform1f(titleProgram, "uOpacity", layer.opacity*(1f-logoOpacity))
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        if (hasLogo && logoOpacity > .001f) {
            texture(2, crimsonLogoTexture)
            uniform1f(titleProgram, "uOpacity", layer.opacity*logoOpacity)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawCrimsonIdentity(s: VisualizerSettings, layer: LayerConfig, response: Float) {
        if (titleProgram == 0) return
        val logoWeight = CrimsonFrameLogic.logoOpacity(
            mediaTimeMs, s.logoPeriodSeconds, s.centerLogoEnabled && crimsonLogoTexture != 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(titleProgram)
        identityCam(titleProgram) // block 80 continuous camera
        uniform1i(titleProgram, "uLogo", 2)
        uniform2f(titleProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(titleProgram, "uReactive", response)
        uniform2f(titleProgram, "uOffset", layer.x, layer.y)
        uniform1f(titleProgram, "uScale",
            layer.scale * .82f * (s.radius/.39f) * s.crimson.logoScale)
        uniform1f(titleProgram, "uRotation", layer.rotation * .0174532925f)
        uniform1f(titleProgram, "uSoftMask", layer.softMask)
        val identity = s.artPalette().middle
        uniform3f(titleProgram, "uTint", identity.red, identity.green, identity.blue)
        uniform1f(titleProgram, "uRecolor", 1f)
        uniform1f(titleProgram, "uIdentityGlow", s.glowStrength)
        if (crimsonTitleTexture != 0 && s.centerNameTextEnabled && 1f-logoWeight > .001f) {
            texture(2, crimsonTitleTexture)
            uniform1f(titleProgram, "uOpacity", layer.opacity * (1f-logoWeight))
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        if (crimsonLogoTexture != 0 && logoWeight > .001f) {
            texture(2, crimsonLogoTexture)
            uniform1f(titleProgram, "uOpacity", layer.opacity * logoWeight)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun trackDurationMs(): Long = (beatSync.trackDurationSeconds() * 1000f).toLong()

    /** Song name + artist, animated in at the start (and optionally the end). */
    private fun drawSongCard(s: VisualizerSettings) {
        val title = s.songTitle.trim()
        val artist = s.songArtist.trim()
        if (title.isEmpty() && artist.isEmpty()) return
        val (visible, slide) = StudioOnScreenText.cardState(s.songCardMode, mediaTimeMs,
            trackDurationMs())
        if (visible <= .003f || titleProgram == 0) return
        val key = "$title\u0000$artist"
        if (key != cachedSongCard || songCardTexture == 0) {
            if (songCardTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(songCardTexture), 0)
            songCardTexture = createSongCard(title, artist)
            cachedSongCard = key
        }
        if (songCardTexture == 0) return
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        // Half of the long side in the title shader's units (short side = 1).
        val halfY = if (h > w) .5f * h / w else .5f
        val y = 2f * (halfY - .21f) + slide * .14f
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(titleProgram)
        identityCam(titleProgram) // block 80 continuous camera
        texture(2, songCardTexture)
        uniform1i(titleProgram, "uLogo", 2)
        uniform2f(titleProgram, "uAspect", w, h)
        uniform1f(titleProgram, "uOpacity", visible)
        uniform1f(titleProgram, "uReactive", .45f * beatFrame.beat.coerceIn(0f, 1f))
        uniform2f(titleProgram, "uOffset", 0f, y)
        uniform1f(titleProgram, "uScale", .92f + .04f * visible)
        uniform1f(titleProgram, "uRotation", 0f)
        uniform1f(titleProgram, "uSoftMask", 0f)
        uniform3f(titleProgram, "uTint", 1f, 1f, 1f)
        uniform1f(titleProgram, "uRecolor", 0f)
        uniform1f(titleProgram, "uIdentityGlow", 0f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun createSongCard(title: String, artist: String): Int {
        val image = Bitmap.createBitmap(1024, 512, Bitmap.Config.ARGB_8888)
        val canvas = BitmapCanvas(image)
        fun fit(paint: Paint, text: String, base: Float, maxWidth: Float) {
            paint.textSize = base
            val measured = paint.measureText(text).coerceAtLeast(1f)
            if (measured > maxWidth) paint.textSize = base * maxWidth / measured
        }
        val shadow = android.graphics.Color.argb(170, 0, 0, 0)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            color = android.graphics.Color.WHITE
            setShadowLayer(14f, 0f, 4f, shadow)
        }
        val artistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            color = android.graphics.Color.argb(205, 255, 255, 255)
            letterSpacing = .22f
            setShadowLayer(10f, 0f, 3f, shadow)
        }
        val upperArtist = artist.uppercase(java.util.Locale.ROOT)
        fit(titlePaint, title, 150f, 940f)
        fit(artistPaint, upperArtist, 62f, 900f)
        when {
            title.isNotEmpty() && artist.isNotEmpty() -> {
                canvas.drawText(title, 512f, 262f, titlePaint)
                // Thin accent line between the two lines of text.
                val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(150, 255, 255, 255); strokeWidth = 3f
                }
                canvas.drawLine(452f, 308f, 572f, 308f, line)
                canvas.drawText(upperArtist, 512f, 378f, artistPaint)
            }
            title.isNotEmpty() -> canvas.drawText(title, 512f, 306f, titlePaint)
            else -> canvas.drawText(upperArtist, 512f, 284f, artistPaint)
        }
        return uploadCrimsonBitmap(image)
    }

    private fun drawCrimsonTimecode(s: VisualizerSettings) {
        val label = StudioOnScreenText.timerLabel(s.timerStyle, mediaTimeMs, trackDurationMs())
        if (label != cachedCrimsonTime || crimsonTimeTexture == 0) {
            if (crimsonTimeTexture != 0) GLES30.glDeleteTextures(1, intArrayOf(crimsonTimeTexture), 0)
            crimsonTimeTexture = createCrimsonTime(label)
            cachedCrimsonTime = label
        }
        if (crimsonTimeTexture == 0) return
        val layer = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
        if ((s.timerFx != TimerFx.CLASSIC || s.timerProgress) && timerFxProgram != 0) {
            drawTimerFx(s, layer); return
        }
        if (titleProgram == 0) return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(titleProgram)
        identityCam(titleProgram) // block 80 continuous camera
        texture(2, crimsonTimeTexture)
        uniform1i(titleProgram, "uLogo", 2)
        uniform2f(titleProgram, "uAspect", width.toFloat(), height.toFloat())
        // Bottom element (Fase 1): answers the SAME kick as the bars and camera, but
        // with its own slower, rounder response: a breath up and a soft return.
        val breath = BottomElementMotion.response(engine.kickConfidence, engine.kickAgeMs) *
            s.beatSyncImpact.coerceIn(0f, 1.6f)
        uniform1f(titleProgram, "uOpacity", (layer.opacity * (.80f + .20f * breath)).coerceAtMost(1f))
        uniform1f(titleProgram, "uReactive", 0f)
        uniform2f(titleProgram, "uOffset", layer.x,
            layer.y - (if (s.scene == StudioScene.REFERENCE) .68f else .88f) *
                s.radius/.39f + .012f * breath)
        uniform1f(titleProgram, "uScale", (if (s.scene == StudioScene.REFERENCE) .40f else .57f) *
            (1f + .07f * breath))
        uniform1f(titleProgram, "uRotation", 0f)
        uniform1f(titleProgram, "uSoftMask", 0f)
        val identity = s.artPalette().middle
        uniform3f(titleProgram, "uTint", identity.red, identity.green, identity.blue)
        uniform1f(titleProgram, "uRecolor", 1f)
        uniform1f(titleProgram, "uIdentityGlow", s.glowStrength)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** 0.9.22.0: the timer with its effect (same place and size as the classic one). */
    private fun drawTimerFx(s: VisualizerSettings, layer: LayerConfig) {
        val p = timerFxProgram
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(p)
        identityCam(p) // block 80 continuous camera
        texture(2, crimsonTimeTexture)
        uniform1i(p, "uLogo", 2)
        uniform2f(p, "uAspect", width.toFloat(), height.toFloat())
        val kick = TimerMotion.kick(engine.kickAgeMs, engine.kickConfidence) * s.beatSyncImpact.coerceIn(0f, 1.6f)
        val breath = BottomElementMotion.response(engine.kickConfidence, engine.kickAgeMs) *
            s.beatSyncImpact.coerceIn(0f, 1.6f)
        val pulse = if (s.timerFx == TimerFx.NEON || s.timerFx == TimerFx.GLITCH) .10f * kick else 0f
        uniform1f(p, "uOpacity", (layer.opacity * (.85f + .15f * breath)).coerceAtMost(1f))
        uniform2f(p, "uOffset", layer.x,
            layer.y - (if (s.scene == StudioScene.REFERENCE) .68f else .88f) * s.radius / .39f + .012f * breath)
        uniform1f(p, "uScale", (if (s.scene == StudioScene.REFERENCE) .40f else .57f) * (1f + .07f * breath + pulse))
        val pal = s.artPalette()
        uniform3f(p, "uTint", pal.middle.red, pal.middle.green, pal.middle.blue)
        uniform3f(p, "uTint2", pal.top.red, pal.top.green, pal.top.blue)
        uniform1f(p, "uGlow", s.glowStrength)
        uniform1f(p, "uMode", when (s.timerFx) { TimerFx.CLASSIC -> 0f; TimerFx.NEON -> 1f; TimerFx.GLITCH -> 2f; TimerFx.CINEMA -> 3f })
        uniform1f(p, "uKick", kick.coerceIn(0f, 1f))
        uniform1f(p, "uTick", TimerMotion.tick(mediaTimeMs))
        uniform1f(p, "uRise", TimerMotion.rise(mediaTimeMs))
        uniform1f(p, "uProgress", TimerMotion.progress(mediaTimeMs, trackDurationMs()))
        uniform1f(p, "uShowBar", if (s.timerProgress) 1f else 0f)
        uniform1f(p, "uMediaSec", mediaTimeMs / 1000f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun uploadCrimsonBitmap(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        return id
    }

    private fun createCrimsonTitle(name: String): Int {
        val image = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        val canvas = BitmapCanvas(image)
        val label = name.trim().ifEmpty { " " }
        val parts = label.split(" ", limit = 2)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC)
            // White alpha mask; the GPU uses the user's palette for every frame.
            color = android.graphics.Color.WHITE
            textSize = if (parts.size == 1) 112f else 94f
        }
        for ((i, part) in parts.withIndex()) {
            val maxWidth = 460f
            val measured = paint.measureText(part).coerceAtLeast(1f)
            val base = if (parts.size == 1) 112f else 94f
            paint.textSize = base * min(1f, maxWidth / measured)
            val baseline = if (parts.size == 1) 153f else 118f + 94f*i
            canvas.drawText(part, 256f, baseline, paint)
        }
        return uploadCrimsonBitmap(image)
    }

    private fun createCrimsonTime(label: String): Int {
        val image = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            color = android.graphics.Color.WHITE
            textSize = 100f
        }
        val measured = paint.measureText(label).coerceAtLeast(1f)
        if (measured > 480f) paint.textSize = 100f * 480f / measured
        BitmapCanvas(image).drawText(label, 256f, 161f, paint)
        return uploadCrimsonBitmap(image)
    }

    private fun logoInput(context: Context, uriString: String): InputStream? =
        // SAF image, .viz reference asset, or logo restored from a complete
        // backup: file:// is only opened inside the app's private folders.
        StudioMediaFiles.open(context, uriString)

    private fun createImportedCrimsonLogo(uriString: String): Int {
        val context = appContext ?: return 0
        if (!uriString.startsWith("content://") && !uriString.startsWith("file://"))
            return 0
        return runCatching {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            logoInput(context, uriString)?.use { BitmapFactory.decodeStream(it, null, options) }
            options.inJustDecodeBounds = false
            options.inSampleSize = max(1, max(options.outWidth, options.outHeight) / 1024)
            val source = logoInput(context, uriString)?.use {
                BitmapFactory.decodeStream(it, null, options)
            } ?: return@runCatching 0
            val canvasBitmap = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val factor = min(460f/source.width, 226f/source.height)
            val w = source.width * factor
            val h = source.height * factor
            BitmapCanvas(canvasBitmap).drawBitmap(
                source, null, RectF(256f-w/2f, 128f-h/2f, 256f+w/2f, 128f+h/2f), paint)
            source.recycle()
            uploadCrimsonBitmap(canvasBitmap)
        }.onFailure { Log.w("EternoCrimson", "Logo inacessível; exibindo texto", it) }
            .getOrDefault(0)
    }

    /** Independent title pass: can be hidden or adjusted without hiding the scene. */
    private fun drawTitle(s: VisualizerSettings) {
        if (titleProgram == 0) return
        val layer = s.composition.layer(LayerId.TITLE).at(mediaTimeMs)
        if (!layer.visible || !s.centerTextEnabled || s.scene == StudioScene.CLASSIC) return
        val response = CompositionAudio.sample(layer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        if (s.scene == StudioScene.CRIMSON) {
            drawCrimsonIdentity(s, layer, response.total)
            return
        }
        if (s.scene == StudioScene.REFERENCE) {
            drawReferenceIdentity(s, layer, response.total)
            return
        }
        // Feline draws both logos and their slash transition inside its shader;
        // Feline Reborn does the same, so it must not stack a title pass on top.
        if (s.scene == StudioScene.FELINE || s.scene == StudioScene.FELINE_REBORN ||
            s.scene == StudioScene.CYBER_REACTOR || s.scene == StudioScene.GENERATIVE_WORLD ||
            s.scene == StudioScene.PHONK_PULSE || s.scene == StudioScene.COVER_STAGE ||
            s.scene == StudioScene.PAREDAO || s.isSignatureStage ||
            s.scene == StudioScene.SPECTRUM_RING ||
            s.scene == StudioScene.KALEIDO_PLAYER) return
        // Text identity off: the logo image (if any) is drawn by its own path.
        if (!s.centerNameTextEnabled) return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(titleProgram)
        applyCam(titleProgram) // block 80 continuous camera
        texture(2, logoTexture)
        uniform1i(titleProgram, "uLogo", 2)
        uniform1f(titleProgram, "uRecolor", 0f)
        uniform1f(titleProgram, "uIdentityGlow", 0f)
        uniform2f(titleProgram, "uAspect", width.toFloat(), height.toFloat())
        uniform1f(titleProgram, "uOpacity", layer.opacity)
        uniform1f(titleProgram, "uReactive", response.total)
        uniform2f(titleProgram, "uOffset", layer.x, layer.y)
        uniform1f(titleProgram, "uScale", layer.scale)
        uniform1f(titleProgram, "uRotation", layer.rotation * .0174532925f)
        uniform1f(titleProgram, "uSoftMask", layer.softMask)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** Native, independently ordered composition elements. Invisible data-provider
     * and grouping elements intentionally perform no draw call. */
    private fun drawStudioElement(s: VisualizerSettings, item: StudioElement) {
        val layer = item.config.at(mediaTimeMs)
        val alpha = if (s.templateId.isNotBlank()) {
            StudioTransitionClock.sampleInto(mediaTimeMs,
                (s.logoPeriodSeconds * 1000f).toInt(), s.templateTransitionDurationMs,
                (beatSync.trackDurationSeconds() * 1000f).toLong(), identityFrame,
                s.templateTransitionEasing)
            val stagger = if (item.kind == NativeElementKind.STATTEXT)
                ((mediaTimeMs - 350L) / 750f).coerceIn(0f,1f) else 1f
            layer.opacity * identityFrame.envelope * stagger
        } else layer.opacity
        if (!layer.visible || alpha <= .001f) return
        if (item.kind == NativeElementKind.IMAGE) {
            if (item.imageUri.isBlank()) return
            val tint = s.artPalette().middle
            studioTint[0] = tint.red
            studioTint[1] = tint.green
            studioTint[2] = tint.blue
            if (!studioImageLayer.draw(item.imageUri, width, height, mediaTimeMs,
                    engine.beat, alpha, studioTint)) postEffectFailures++
            return
        }
        if (s.templateId.isNotBlank() && item.kind == NativeElementKind.APPLOGO) return
        if (item.kind == NativeElementKind.TEXT && !s.centerNameTextEnabled) return
        if (item.kind == NativeElementKind.APPLOGO && !s.centerLogoEnabled) return
        when (item.kind) {
            NativeElementKind.COMPOSITION, NativeElementKind.AUDIOPROVIDER,
            NativeElementKind.DUMMYELEMENT, NativeElementKind.FOV, NativeElementKind.IMAGE -> return
            NativeElementKind.TEXT,
            NativeElementKind.APPLOGO, NativeElementKind.STATTEXT -> {
                val cached = when (item.kind) {
                    NativeElementKind.TEXT -> {
                        val name = item.content.ifBlank { s.centerText }.take(100)
                        studioTextTextures[name] ?: if (studioTextTextures.size < 12) {
                            createChromeLogo(name).also { studioTextTextures[name] = it }
                        } else 0
                    }
                    NativeElementKind.APPLOGO -> if (crimsonLogoTexture != 0)
                        crimsonLogoTexture else logoTexture
                    NativeElementKind.STATTEXT -> {
                        val label = CrimsonFrameLogic.timeLabel(mediaTimeMs)
                        if (label != cachedCrimsonTime || crimsonTimeTexture == 0) {
                            if (crimsonTimeTexture != 0) GLES30.glDeleteTextures(
                                1, intArrayOf(crimsonTimeTexture), 0)
                            crimsonTimeTexture = createCrimsonTime(label)
                            cachedCrimsonTime = label
                        }
                        crimsonTimeTexture
                    }
                    else -> 0
                }
                if (cached == 0 || titleProgram == 0) return
                if (s.templateId.isNotBlank() && item.kind == NativeElementKind.TEXT &&
                    s.centerLogoEnabled && crimsonLogoTexture > 0) {
                    StudioTransitionClock.sampleInto(mediaTimeMs,
                        (s.logoPeriodSeconds * 1000f).toInt(),
                        s.templateTransitionDurationMs,
                        (beatSync.trackDurationSeconds() * 1000f).toLong(), identityFrame,
                        s.templateTransitionEasing)
                    if (identityTransition.draw(crimsonLogoTexture,cached,width,height,layer,
                            identityFrame,s.templateTransition,mediaTimeMs)) return
                    postEffectFailures++
                }
                val response = CompositionAudio.sample(layer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
                val accent = s.artPalette().middle
                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glUseProgram(titleProgram)
                applyCam(titleProgram) // block 80 continuous camera
                texture(2, cached)
                uniform1i(titleProgram, "uLogo", 2)
                uniform2f(titleProgram, "uAspect", width.toFloat(), height.toFloat())
                uniform1f(titleProgram, "uOpacity", alpha)
                uniform1f(titleProgram, "uReactive", response.total)
                uniform2f(titleProgram, "uOffset", layer.x, layer.y)
                uniform1f(titleProgram, "uScale", layer.scale)
                uniform1f(titleProgram, "uRotation", layer.rotation * .0174532925f)
                uniform1f(titleProgram, "uSoftMask", layer.softMask)
                uniform3f(titleProgram, "uTint", accent.red, accent.green, accent.blue)
                uniform1f(titleProgram, "uRecolor", if (item.kind ==
                    NativeElementKind.STATTEXT) 1f else 0f)
                uniform1f(titleProgram, "uIdentityGlow", 0f)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
                GLES30.glDisable(GLES30.GL_BLEND)
                return
            }
            NativeElementKind.BARS, NativeElementKind.PARTICLES, NativeElementKind.BOX3D -> Unit
        }
        if (barsProgram == 0) return

        val response = CompositionAudio.sample(layer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        geometry.clear(width, height, camScale, camOffX, camOffY)
        configureGeometryDisplacement(s)
        geometry.setTransform(layer.basePose(), layer.softMask)
        val unit = min(width, height).toFloat()
        val palette = s.artPalette()
        val cx = width * .5f
        val cy = height * .5f
        when (item.kind) {
            NativeElementKind.BARS -> {
                // Independent double vertical bands; sampled from canonical PCM timeline.
                val count = 64
                for (i in 0 until count) {
                    val amp = engine.level(i).coerceIn(0f, 1f) *
                        (.45f + response.total).coerceIn(0f, 2f)
                    val x = (i + .5f) * width / count
                    val h = (5f + amp * height * .24f) * layer.scale
                    val thickness = max(1.0f, width.toFloat() / count * .23f)
                    geometry.beam(x, cy - h, x, cy - h * .15f,
                        thickness, palette.top, alpha * .82f, s.glowStrength)
                    geometry.beam(x, cy + h * .15f, x, cy + h,
                        thickness, palette.bottom, alpha * .82f, s.glowStrength)
                }
            }
            NativeElementKind.PARTICLES -> {
                for (i in 0 until 64) {
                    val angle = (i * 6.2831853f / 64f +
                        (mediaTimeMs / 1000f * (0.15f + i % 4 * .08f)))
                    val radius = unit * (.25f + .13f * response.kick +
                        .04f * sin(i * 1.7f + mediaTimeMs / 2000f))
                    geometry.dot(cx + cos(angle) * radius, cy + sin(angle) * radius,
                        1.25f + (i % 4) + response.kick * 2f,
                        palette.middle, alpha * .55f, s.glowStrength)
                }
            }
            NativeElementKind.BOX3D -> {
                StudioBoxProjection.compute(studioBoxPoints,
                    mediaTimeMs, layer.rotation, response.total)
                val size = unit * .28f * layer.scale
                for (i in StudioBoxProjection.edgeStart.indices) {
                    val a = StudioBoxProjection.edgeStart[i] * 2
                    val b = StudioBoxProjection.edgeEnd[i] * 2
                    geometry.beam(cx + studioBoxPoints[a] * size,
                        cy + studioBoxPoints[a + 1] * size,
                        cx + studioBoxPoints[b] * size,
                        cy + studioBoxPoints[b + 1] * size,
                        max(1.0f, unit * .003f), palette.middle,
                        alpha * .9f, s.glowStrength)
                }
            }
            else -> Unit
        }
        buffer = geometry.upload(buffer)
        geometryDrops += geometry.droppedVertices.toLong()
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(barsProgram)
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER,
            geometry.floatCount * 4, buffer, GLES30.GL_STREAM_DRAW)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, geometry.vertexCount)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /**
     * One stateless modifier influences every geometric element consistently.
     * Seek and encoder passes at the same media timestamp receive the same offsets.
     * Legacy projects have no modifier and therefore keep their old appearance.
     */
    private fun configureGeometryDisplacement(s: VisualizerSettings) {
        val modifier = s.composition.effects.firstOrNull {
            it.kind == EffectKind.RANDOMDISPLACEMENT && it.config.visible
        } ?: return
        val config = modifier.config.at(mediaTimeMs)
        val energy = CompositionAudio.sample(config, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop).total
        val amplitude = min(width, height) * 0.018f * config.opacity *
            (0.30f + energy).coerceIn(0f, 2f) * config.reactivity
        val seed = modifier.key.drop(2).toIntOrNull() ?: 17
        geometry.setDisplacement(amplitude, config.scale.coerceIn(0.2f, 3f),
            mediaTimeMs, seed)
    }

    private fun drawGeometry(s: VisualizerSettings, renderSpectrum: Boolean, renderParticles: Boolean) {
        if (barsProgram == 0) return
        val spectrumLayer = s.composition.layer(LayerId.SPECTRUM).at(mediaTimeMs)
        val particlesLayer = s.composition.layer(LayerId.PARTICLES).at(mediaTimeMs)
        if ((!renderSpectrum || !spectrumLayer.visible) &&
            (!renderParticles || !particlesLayer.visible || !s.particlesEnabled)) return
        if ((s.scene == StudioScene.CRIMSON ||
            s.scene == StudioScene.REFERENCE) && (renderSpectrum || renderParticles)) {
            // Crimson's shader owns its ring, side bands and particles.
            // Do not overpaint them with the legacy geometry batch.
            return
        }
        if (s.scene == StudioScene.AURA && renderSpectrum) {
            // Aura's 64-band organic ring is drawn in its original shader instead of bars.
            return
        }
        if (s.scene == StudioScene.CHROME_PULSE) {
            // Chrome's spectral material is part of the background shader, but dust is a pass.
            if (renderParticles) drawChromeParticles(s)
            return
        }
        geometry.clear(width, height, camScale, camOffX, camOffY)
        configureGeometryDisplacement(s)
        val selected = if (renderSpectrum) spectrumLayer else particlesLayer
        geometry.setTransform(selected.basePose(), selected.softMask)
        val centerX = width * 0.5f
        val centerY = height * 0.5f
        val unit = min(width, height).toFloat()
        val spectrumAudio = CompositionAudio.sample(spectrumLayer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val particleAudio = CompositionAudio.sample(particlesLayer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        val pulse = spectrumAudio.total.coerceIn(0f, 1f)
        val impact = spectrumAudio.kick.coerceIn(0f, 1f)
        val shake = if (s.shakeMode == ShakeMode.CLASSIC &&
            s.composition.layer(LayerId.CAMERA).visible) unit * 0.014f * s.shakeStrength *
            CompositionAudio.sample(s.composition.layer(LayerId.CAMERA), engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop).total else 0f
        val phase = if (engine.kickAgeMs >= 0f) engine.kickAgeMs * .001f else engine.time
        val cx = centerX + sin(phase * s.shakeFrequency * 6.28318f) * shake
        val cy = centerY + cos(phase * s.shakeFrequency * 6.28318f) * shake * 0.7f
        val zoom = 1f + s.zoomStrength * pulse * 0.085f
        val count = min(s.barCount, when (s.quality) {
            RenderQuality.ECO -> 64
            RenderQuality.BALANCED -> 112
            RenderQuality.HIGH -> 192
        }).coerceAtLeast(16)
        val sceneOpacity = (if (s.scene == StudioScene.CLASSIC) 1f else .55f) * spectrumLayer.opacity
        val spectrumBoost = (1f + spectrumAudio.total * .8f).coerceIn(1f, 2.6f)
        val colorA = s.artPalette().top
        val colorB = s.artPalette().middle
        val colorC = s.artPalette().bottom
        val baseRadius = unit * 0.5f * s.radius.coerceIn(.22f, .70f) * zoom
        val reachMax = (unit * .49f - baseRadius).coerceAtLeast(3f)
        val thickness = max(1.3f, (2f * PI.toFloat() * baseRadius / count) * s.thickness)
        val glow = s.glowStrength
        val segments = if (s.quality == RenderQuality.ECO) 72 else 120
        if (renderSpectrum && spectrumLayer.visible) {
        if (s.style != SpectrumStyle.LINEAR && s.style != SpectrumStyle.MIRROR) {
            for (i in 0 until segments) {
                val a = i * (2f * PI.toFloat() / segments)
                val b = (i + 1) * (2f * PI.toFloat() / segments)
                geometry.beam(cx + cos(a) * baseRadius, cy + sin(a) * baseRadius,
                    cx + cos(b) * baseRadius, cy + sin(b) * baseRadius,
                    max(1f, thickness * .22f), colorB, .20f * sceneOpacity, glow * .15f)
            }
        }
        for (i in 0 until count) {
            val fraction = i.toFloat() / count
            // Block 70: mirrored reading (lows meet at the top, highs at the
            // bottom) instead of low-to-high around the full circle, which
            // read as two different bar systems stitched together.
            val mirrored = if (fraction < .5f) fraction * 2f else (1f - fraction) * 2f
            val level = engine.level((mirrored * (count - 1)).toInt().coerceIn(0, count - 1))
            val color = if (level > .72f) colorA else if (level > .38f) colorB else colorC
            if (s.style == SpectrumStyle.LINEAR || s.style == SpectrumStyle.MIRROR) {
                val source = if (s.style == SpectrumStyle.MIRROR) {
                    if (i < count / 2) i * 2 else (count - 1 - i) * 2
                } else i
                val v = engine.level((source.toFloat() / count * (count - 1)).toInt().coerceIn(0, count - 1))
                val x = (i + .5f) * width / count
                val half = (0.015f + v * v * .985f) * height * .39f * zoom * spectrumBoost
                geometry.beam(x, cy - half, x, cy + half,
                    max(1f, width.toFloat() / count * s.thickness), color, .9f * sceneOpacity, glow)
                continue
            }
            val angle = (2f * PI.toFloat() * fraction) - PI.toFloat() / 2f
            val dx = cos(angle)
            val dy = sin(angle)
            val reach = 3f + level * level * reachMax * .95f * spectrumBoost
            when (s.style) {
                SpectrumStyle.WAVE -> {
                    val next = (i + 1) % count
                    val nextAngle = (2f * PI.toFloat() * next / count) - PI.toFloat() / 2f
                    val nextReach = 3f + engine.level((next.toFloat() / count * (count - 1)).toInt()) * reachMax * .76f
                    val r = baseRadius + reach * .75f
                    val rn = baseRadius + nextReach
                    geometry.beam(cx + dx * r, cy + dy * r,
                        cx + cos(nextAngle) * rn, cy + sin(nextAngle) * rn,
                        max(2f, thickness * .55f), color, .86f * sceneOpacity, glow)
                }
                SpectrumStyle.ORBIT -> {
                    val r = baseRadius + reach
                    geometry.dot(cx + dx * r, cy + dy * r,
                        max(1.8f, thickness * .50f), color, .92f * sceneOpacity, glow)
                }
                else -> {
                    // Thin bars with air between them and a small gap from
                    // the ring, AveePlayer-style, instead of fat wedges.
                    val gap = unit * .012f
                    val inner = if (s.style == SpectrumStyle.RING) baseRadius - reach * .3f
                        else baseRadius + gap
                    val outer = if (s.style == SpectrumStyle.RING) baseRadius + reach * .7f
                        else baseRadius + gap + reach
                    geometry.beam(cx + dx * inner, cy + dy * inner,
                        cx + dx * outer, cy + dy * outer,
                        thickness * .58f, color, .92f * sceneOpacity, glow)
                    geometry.dot(cx + dx * outer, cy + dy * outer,
                        thickness * .30f, colorA, .85f * sceneOpacity, glow)
                }
            }
        }
        } // spectrum pass
        if (renderParticles && s.particlesEnabled && particlesLayer.visible) {
            val particleCount = min(s.particleCount, if (s.quality == RenderQuality.ECO) 24 else 96)
            for (i in 0 until particleCount) {
                val seed = i * 11.317f
                val x = ((sin(seed * 2.1f) * 0.5f + .5f) * width + sin(engine.time * .37f + seed) * unit * .03f)
                val y = ((cos(seed * 1.7f) * .5f + .5f) * height - engine.time * (7f + i % 7) % height + height) % height
                val alpha = (.20f + .20f * sin(engine.time + seed)).coerceIn(.04f, .42f) *
                    particlesLayer.opacity * (1f + .4f * particleAudio.total)
                geometry.dot(x, y, 1.0f + i % 3, colorB, alpha.coerceIn(0f,1f), glow * .25f)
            }
        }
        buffer = geometry.upload(buffer)
        geometryDrops += geometry.droppedVertices.toLong()
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(barsProgram)
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geometry.floatCount * 4, buffer, GLES30.GL_STREAM_DRAW)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, geometry.vertexCount)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** Sparse white crosses, outlines and dust. The chrome shape itself is drawn in GLSL. */
    private fun drawChromeParticles(s: VisualizerSettings) {
        if (barsProgram == 0) return
        geometry.clear(width, height, camScale, camOffX, camOffY)
        configureGeometryDisplacement(s)
        val particleLayer = s.composition.layer(LayerId.PARTICLES).at(mediaTimeMs)
        geometry.setTransform(particleLayer.basePose(), particleLayer.softMask)
        val response = CompositionAudio.sample(particleLayer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        if (s.particlesEnabled && particleLayer.visible) {
            val n = min(s.particleCount, if (s.quality == RenderQuality.ECO) 24 else 80)
            val white = Color.White
            val unit = min(width, height).toFloat()
            for (i in 0 until n) {
                val seed = i * 13.73f
                val x = (sin(seed * 2.11f) * .5f + .5f) * width
                val y = ((cos(seed * 1.71f) * .5f + .5f) * height -
                    engine.time * (5f + i % 5) + height * 10f) % height
                val alpha = (.14f + .13f * sin(seed + engine.time * .9f)).coerceIn(.04f, .34f) *
                    particleLayer.opacity * (1f + .5f * response.total)
                val size = 1.4f + i % 4
                when (i % 11) {
                    0, 1 -> {
                        geometry.beam(x - size, y, x + size, y, 1.0f, white, alpha, .12f)
                        geometry.beam(x, y - size, x, y + size, 1.0f, white, alpha, .12f)
                    }
                    2 -> {
                        val r = size * 3.2f
                        geometry.beam(x - r, y - r, x + r, y - r, 1f, white, alpha * .4f, 0f)
                        geometry.beam(x + r, y - r, x + r, y + r, 1f, white, alpha * .4f, 0f)
                        geometry.beam(x + r, y + r, x - r, y + r, 1f, white, alpha * .4f, 0f)
                        geometry.beam(x - r, y + r, x - r, y - r, 1f, white, alpha * .4f, 0f)
                    }
                    else -> geometry.dot(x, y, size * .45f, white, alpha, .10f)
                }
            }
            // Four vertical liquid streaks drift near the outer edges of the composition.
            for (i in 0 until 4) {
                val x = width * (.08f + i * .27f) + sin(engine.time * .4f + i) * unit * .06f
                val top = height * (.13f + (i % 3) * .19f)
                geometry.beam(x, top, x + sin(engine.time + i) * unit * .025f,
                    top + height * .19f, 1.4f, white, .08f * particleLayer.opacity, .2f)
            }
        }
        buffer = geometry.upload(buffer)
        geometryDrops += geometry.droppedVertices.toLong()
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(barsProgram)
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geometry.floatCount * 4, buffer, GLES30.GL_STREAM_DRAW)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, geometry.vertexCount)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** User-created geometry layers: GPU beams using the existing vector batch. */
    private fun drawEffectLayer(s: VisualizerSettings, item: EffectLayer) {
        if (barsProgram == 0) return
        val layer = item.config.at(mediaTimeMs)
        if (!layer.visible || layer.opacity <= .001f) return
        val response = CompositionAudio.sample(layer, engine.bass, engine.beat,
            beatFrame.snare, beatFrame.hat, beatFrame.drop)
        geometry.clear(width, height, camScale, camOffX, camOffY)
        configureGeometryDisplacement(s)
        geometry.setTransform(layer.basePose(), layer.softMask)
        val unit = min(width, height).toFloat()
        val cx = width * .5f
        val cy = height * .5f
        val time = engine.time
        val force = response.total.coerceIn(0f, 2f)
        if (item.kind == EffectKind.RANDOMDISPLACEMENT) return
        if (item.kind != EffectKind.HALO && item.kind != EffectKind.SHAPE) return
        val tint = if (item.kind == EffectKind.HALO) s.artPalette().top else s.artPalette().middle
        if (item.kind == EffectKind.HALO) {
            // Concentric rings pulse discretely on confirmed kicks.
            val segmentCount = if (s.quality == RenderQuality.ECO) 48 else 96
            for (ring in 0..2) {
                val radius = unit * (.16f + ring * .07f) * (1f + response.kick * .18f)
                val alpha = layer.opacity * (.58f - ring * .12f)
                for (i in 0 until segmentCount) {
                    val a = 2.0 * PI * i / segmentCount
                    val b = 2.0 * PI * (i+1) / segmentCount
                    geometry.beam(cx + cos(a).toFloat() * radius, cy + sin(a).toFloat() * radius,
                        cx + cos(b).toFloat() * radius, cy + sin(b).toFloat() * radius,
                        1.25f + response.kick * 2f, tint, alpha, s.glowStrength)
                }
            }
        } else {
            // Flowing closed petal shape with independent rotation, scale and softness.
            val segments = if (s.quality == RenderQuality.ECO) 64 else 112
            for (i in 0 until segments) {
                fun radiusAt(step: Int): Float {
                    val a = 2.0 * PI * step / segments
                    val modulation = sin(5.0*a + time*1.2).toFloat() * .10f +
                        cos(3.0*a - time*.75).toFloat() * .10f
                    return unit * .24f * (1f + modulation*(.5f + force*.6f))
                }
                val a = 2.0 * PI * i / segments
                val b = 2.0 * PI * (i+1) / segments
                val ra = radiusAt(i)
                val rb = radiusAt(i+1)
                geometry.beam(cx + cos(a).toFloat()*ra, cy + sin(a).toFloat()*ra,
                    cx + cos(b).toFloat()*rb, cy + sin(b).toFloat()*rb,
                    1.6f + response.kick*2.3f, tint, layer.opacity*.76f, s.glowStrength)
            }
        }
        buffer = geometry.upload(buffer)
        geometryDrops += geometry.droppedVertices.toLong()
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(barsProgram)
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geometry.floatCount * 4, buffer, GLES30.GL_STREAM_DRAW)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, geometry.vertexCount)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** Generated locally: no brand/logo asset from the reference video is copied. */
    private fun createChromeLogo(text: String): Int {
        val bitmap = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        val canvas = BitmapCanvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC)
            textSize = 95f
            shader = LinearGradient(0f, 45f, 0f, 170f,
                intArrayOf(android.graphics.Color.LTGRAY, android.graphics.Color.WHITE,
                    android.graphics.Color.DKGRAY, android.graphics.Color.WHITE),
                floatArrayOf(0f, .38f, .75f, 1f), Shader.TileMode.CLAMP)
        }
        val label = text.take(24).ifBlank { " " }
        // Fit longer artist names without clipping the bitmap.
        paint.textSize = 95f
        val measured = paint.measureText(label)
        if (measured > 440f) paint.textSize *= 440f / measured
        canvas.drawText(label, 256f, 134f, paint)
        paint.shader = null
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = 21f
        paint.color = android.graphics.Color.LTGRAY
        canvas.drawText("E T E R N O   S T U D I O", 256f, 180f, paint)
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        return id[0]
    }

    private fun blurPass(sourceTexture: Int, target: GpuTarget, dx: Float, dy: Float, threshold: Int) {
        if (blurProgram == 0) return
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.fbo)
        GLES30.glViewport(0, 0, target.w, target.h)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(blurProgram)
        identityCam(blurProgram) // block 80 continuous camera
        texture(0, sourceTexture)
        uniform1i(blurProgram, "uTexture", 0)
        uniform2f(blurProgram, "uStep", dx, dy)
        uniform1i(blurProgram, "uThreshold", threshold)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    /**
     * Every export pixel is rendered at the requested encoder dimensions.
     * When a large offscreen FBO cannot be allocated, the GLES window surface
     * itself can be the target: native pixels, but without the 2-pass bloom.
     */
    /** 1.32.0: gives the background video's hardware decoder back; any thread. */
    fun releaseMediaDecoder() = coverMedia.releaseDecoder()

    /** 1.32.0: frees the background media and its GL objects (GL thread). */
    fun releaseMedia() {
        coverMedia.release()
        coverMediaBlur?.destroy()
        coverMediaBlur = null
    }

    fun hasNativeRasterTarget(): Boolean {
        val target = scene
        if (target != null) return target.w == width && target.h == height
        // EGL window/default framebuffer draws at width/height directly.
        // Check GL's supported viewport to avoid claiming false UHD pixels.
        val dims = IntArray(2)
        GLES30.glGetIntegerv(GLES30.GL_MAX_VIEWPORT_DIMS, dims, 0)
        return width <= dims[0] && height <= dims[1]
    }

    private fun rebuildTargets(
        scale: Float, aura: Boolean, export: Boolean, quality: RenderQuality,
        paredaoSsaaExport: Boolean = false
    ) {
        scene?.destroy(); bloomA?.destroy(); bloomB?.destroy(); postScratch?.destroy()
        postScratch = null
        val maxTexture = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, maxTexture, 0)
        // Paredão SSAA: render the scene 1.5x and let the composite
        // downsample into the encoder surface (cleaner cabinet/SS edges,
        // same MP4 size). Capped in ParedaoQuality; if the bigger target
        // cannot be created, GpuTarget.create fails soft and the existing
        // direct-to-surface path below takes over, as before.
        val ssaa = ParedaoQuality.ssaaFactor(paredaoSsaaExport, quality,
            paredaoSsaaExport, width, height, maxTexture[0])
        val target = if (aura || export) {
            // Export ALL templates at their native raster size, never stretch an
            // old 900x900 legacy framebuffer into a high-resolution 9:16 MP4.
            val maxSide = if (export) max(width, height) else when (quality) {
                RenderQuality.ECO -> 960
                RenderQuality.BALANCED -> 1280
                RenderQuality.HIGH -> 1600
            }
            AuraTargetSizing.calculate(width, height, if (export) 1f else scale,
                min(maxSide, maxTexture[0].coerceAtLeast(16)))
        } else null
        val w = if (ssaa > 1f) (width * ssaa).toInt()
            else target?.width ?: min(900, max(16, (width * scale).toInt()))
        val h = if (ssaa > 1f) (height * ssaa).toInt()
            else target?.height ?: min(900, max(16, (height * scale).toInt()))
        if (aura || export) Log.i("EternoGPU",
            "FBO ${w}x${h}, viewport ${width}x${height}, export=$export")
        scene = GpuTarget.create(w, h)
        // UHD full-size RGBA8 + two half-size bloom buffers can exceed
        // affordable GPU memory on entry-level Redmi devices. Preserve
        // pixel resolution first; bloom is an OPTIONAL compositing layer.
        val allowBloom = !export || w.toLong() * h.toLong() <= 5_000_000L
        bloomA = if (scene != null && allowBloom)
            GpuTarget.create(max(8,w/2),max(8,h/2)) else null
        bloomB = if (scene != null && allowBloom && bloomA != null)
            GpuTarget.create(max(8,w/2),max(8,h/2)) else null
        if (scene == null) {
            Log.w("EternoGPU", "FBO indisponível; render direto no EGL nativo sem bloom")
            bloomA?.destroy(); bloomB?.destroy()
            bloomA = null; bloomB = null
        } else if (bloomA == null || bloomB == null) {
            bloomA?.destroy(); bloomB?.destroy()
            bloomA = null; bloomB = null
            Log.i("EternoGPU", "FBO nativo OK; bloom multipass desativado para poupar memória")
        }
    }

    private val frameMeter = FrameIntervalMeter()

    private fun updateStats(start: Long, end: Long, bloom: Boolean) {
        frameMeter.onFrame(start)
        val ms = (end - start) / 1_000_000f
        drawTimes[drawCount % drawTimes.size] = ms
        drawCount++
        frameCounter++
        if (statsStartNs == 0L) statsStartNs = start
        val elapsed = end - statsStartNs
        if (elapsed >= 1_000_000_000L) {
            val n = min(drawCount, drawTimes.size)
            val values = FloatArray(n) { drawTimes[it] }
            values.sort()
            val p50 = values[(n * .50f).toInt().coerceIn(0, n - 1)]
            val p95 = values[(n * .95f).toInt().coerceIn(0, n - 1)]
            val p99 = values[(n * .99f).toInt().coerceIn(0, n - 1)]
            val fps = (frameCounter * 1_000_000_000L / elapsed).toInt()
            if (fixedMediaTimeUs == null) {
                lowFpsSeconds = if (PreviewLiteMode.isSlow(fps, previewTargetFps))
                    lowFpsSeconds + 1 else 0
                if (lowFpsSeconds >= PreviewLiteMode.SLOW_SECONDS &&
                    autoLiteLevel < PreviewLiteMode.MAX_LEVEL) {
                    autoLiteLevel++
                    lowFpsSeconds = 0
                    Log.i("EternoGPU", "Prévia lenta ($fps FPS): modo leve nível $autoLiteLevel")
                }
            }
            val pacing = frameMeter.summary(previewTargetFps)
            frameMeter.reset()
            val runtime = Runtime.getRuntime()
            val heapMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)).toInt()
            if (pacing != null && fixedMediaTimeUs == null) Log.i("EternoPerf",
                "fps=$fps frame_p50=${pacing.p50Ms} frame_p95=${pacing.p95Ms} max=${pacing.maxMs} " +
                    "janks=${pacing.janks}/${pacing.frames} cpu_p95=$p95 heap=${heapMb}MB")
            stats.value = EternoRenderStats(
                fps = (frameCounter * 1_000_000_000L / elapsed).toInt(),
                frameP50Ms = pacing?.let { "%.1f".format(java.util.Locale.US, it.p50Ms) } ?: "–",
                frameP95Ms = pacing?.let { "%.1f".format(java.util.Locale.US, it.p95Ms) } ?: "–",
                janks = pacing?.janks ?: 0,
                heapMb = heapMb,
                cpuP50Ms = "%.1f".format(java.util.Locale.US, p50),
                cpuP95Ms = "%.1f".format(java.util.Locale.US, p95),
                cpuP99Ms = "%.1f".format(java.util.Locale.US, p99),
                bloom = bloom,
                geometryDrops = geometryDrops,
                postEffectFailures = postEffectFailures
            )
            statsStartNs = end
            frameCounter = 0
            drawCount = 0
        }
    }

    private fun texture(unit: Int, tex: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
    }
    /** P0: classic ears (uEarMode 0) or the organic pose from [OrganicEars]. */
    private fun uploadEars(p: Int, s: VisualizerSettings) {
        val organic = s.felineEarStyle == FelineEarStyle.ORGANIC
        uniform1f(p, "uEarMode", if (organic) 1f else 0f)
        if (!organic) return
        if (beatOfflineReady) {
            OrganicEars.compute(beatFrame.recentKickAgesMs, beatFrame.recentKickStrengths,
                beatFrame.recentKickCount, organicEars)
        } else {
            // Live analysis only knows the newest kick.
            liveKickAge[0] = engine.kickAgeMs
            liveKickStrength[0] = engine.kickConfidence
            OrganicEars.compute(liveKickAge, liveKickStrength, if (engine.kickAgeMs >= 0f) 1 else 0, organicEars)
        }
        for (layer in 0 until OrganicEars.LAYERS) {
            val o = layer * OrganicEars.STRIDE
            earA[layer * 4] = organicEars[o + OrganicEars.CENTRE]
            earA[layer * 4 + 1] = organicEars[o + OrganicEars.HEIGHT]
            earA[layer * 4 + 2] = organicEars[o + OrganicEars.SIGMA_LEAD]
            earA[layer * 4 + 3] = organicEars[o + OrganicEars.SIGMA_TRAIL]
            earB[layer * 2] = organicEars[o + OrganicEars.LEAN]
            earB[layer * 2 + 1] = organicEars[o + OrganicEars.SHARP]
        }
        GLES30.glUniform4fv(uniforms.loc(p, "uEarA"), OrganicEars.LAYERS, earA, 0)
        GLES30.glUniform2fv(uniforms.loc(p, "uEarB"), OrganicEars.LAYERS, earB, 0)
    }

    private fun uniform1f(p: Int, name: String, value: Float) =
        GLES30.glUniform1f(uniforms.loc(p, name), value)
    private fun uniform1i(p: Int, name: String, value: Int) =
        GLES30.glUniform1i(uniforms.loc(p, name), value)
    private fun uniform2f(p: Int, name: String, x: Float, y: Float) =
        GLES30.glUniform2f(uniforms.loc(p, name), x, y)
    private fun uniform3f(p: Int, name: String, x: Float, y: Float, z: Float) =
        GLES30.glUniform3f(uniforms.loc(p, name), x, y, z)
    private fun uniform4f(p: Int, name: String, x: Float, y: Float, z: Float, w: Float) =
        GLES30.glUniform4f(uniforms.loc(p, name), x, y, z, w)

    private fun link(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, src)
            GLES30.glCompileShader(shader)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                val log = GLES30.glGetShaderInfoLog(shader)
                GLES30.glDeleteShader(shader)
                error("Shader GPU inválido: $log")
            }
            return shader
        }
        val vert = compile(GLES30.GL_VERTEX_SHADER, vs)
        val frag = compile(GLES30.GL_FRAGMENT_SHADER, fs)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vert)
        GLES30.glAttachShader(p, frag)
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        GLES30.glDeleteShader(vert); GLES30.glDeleteShader(frag)
        if (ok[0] == 0) error("Falha no link GLSL: ${GLES30.glGetProgramInfoLog(p)}")
        return p
    }
}

private class GpuGeometry {
    private var values = FloatArray(GeometryBufferPlanner.INITIAL_FLOATS)
    private var cursor = 0
    private var omittedVertices = 0
    private var amplitudePx = 0f
    private var frequencyHz = 1f
    private var noiseTimeMs = 0L
    private var noiseSeed = 0
    private var beamIndex = 0
    val droppedVertices: Int get() = omittedVertices
    private var w = 1f
    private var h = 1f
    private var tx = 0f
    private var ty = 0f
    private var sc = 1f
    private var cs = 1f
    private var sn = 0f
    private var soft = 0f
    fun setTransform(pose: LayerPose, softMask: Float) {
        tx = pose.x * w * .5f
        ty = pose.y * h * .5f
        sc = pose.scale
        val radians = pose.rotation * .0174532925f
        cs = cos(radians); sn = sin(radians)
        soft = softMask.coerceIn(0f, 1f)
    }
    val vertexCount: Int get() = cursor / 6
    val floatCount: Int get() = cursor
    private var camSc = 1f
    private var camOx = 0f
    private var camOy = 0f
    fun clear(width: Int, height: Int, camScale: Float = 1f,
              camOffX: Float = 0f, camOffY: Float = 0f) {
        cursor = 0; omittedVertices = 0; beamIndex = 0
        amplitudePx = 0f
        w = width.toFloat(); h = height.toFloat()
        tx = 0f; ty = 0f; sc = 1f; cs = 1f; sn = 0f; soft = 0f
        // Block 80: bars/particles move with the continuous camera.
        camSc = camScale; camOx = camOffX; camOy = camOffY
    }
    fun setDisplacement(intensityPixels: Float, speedHz: Float, timeMs: Long, seed: Int) {
        amplitudePx = intensityPixels.coerceIn(0f, min(w, h) * .08f)
        frequencyHz = speedHz.coerceIn(.1f, 4f)
        noiseTimeMs = timeMs
        noiseSeed = seed
    }
    private fun vertex(x: Float, y: Float, color: Color, alpha: Float) {
        if (cursor + 6 > values.size) {
            val capacity = GeometryBufferPlanner.grow(values.size, cursor + 6)
            if (capacity < cursor + 6) {
                // Expose the explicit memory guard in the performance HUD.
                omittedVertices++
                return
            }
            values = values.copyOf(capacity) // only when growing, never per frame
        }
        val dx = (x - w * .5f) * sc
        val dy = (y - h * .5f) * sc
        val xx0 = w * .5f + dx * cs - dy * sn + tx
        val yy0 = h * .5f + dx * sn + dy * cs + ty
        val xx = w * .5f + (xx0 - w * .5f) * camSc + camOx * w
        val yy = h * .5f + (yy0 - h * .5f) * camSc - camOy * h
        val fx = if (soft <= 0f) 1f else {
            val nx = (x - w * .5f) / (w * .5f)
            val ny = (y - h * .5f) / (h * .5f)
            val radius = sqrt(nx*nx + ny*ny)
            (1f - soft * ((radius - .45f) / .6f).coerceIn(0f, 1f))
        }
        values[cursor++] = xx * 2f / w - 1f
        values[cursor++] = 1f - yy * 2f / h
        values[cursor++] = color.red
        values[cursor++] = color.green
        values[cursor++] = color.blue
        values[cursor++] = (alpha * fx).coerceIn(0f, 1f)
    }
    private fun quad(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float,
        color: Color, alpha: Float
    ) {
        vertex(ax, ay, color, alpha); vertex(bx, by, color, alpha); vertex(cx, cy, color, alpha)
        vertex(ax, ay, color, alpha); vertex(cx, cy, color, alpha); vertex(dx, dy, color, alpha)
    }
    private fun segment(x1: Float, y1: Float, x2: Float, y2: Float, thick: Float, color: Color, alpha: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
        val nx = -dy / length * thick * .5f
        val ny = dx / length * thick * .5f
        quad(x1 + nx, y1 + ny, x2 + nx, y2 + ny,
            x2 - nx, y2 - ny, x1 - nx, y1 - ny, color, alpha)
    }
    fun beam(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float,
             color: Color, alpha: Float, glow: Float) {
        // Move each whole beam coherently (not each vertex independently).
        val index = beamIndex++
        val shiftX = if (amplitudePx > 0f)
            amplitudePx * DeterministicElementNoise.sample(noiseSeed, index * 2,
                noiseTimeMs, frequencyHz) else 0f
        val shiftY = if (amplitudePx > 0f)
            amplitudePx * DeterministicElementNoise.sample(noiseSeed, index * 2 + 1,
                noiseTimeMs, frequencyHz) else 0f
        val ax = x1 + shiftX
        val ay = y1 + shiftY
        val bx = x2 + shiftX
        val by = y2 + shiftY
        if (glow > .01f) {
            segment(ax, ay, bx, by, thickness * 4.0f, color, glow * .055f)
            segment(ax, ay, bx, by, thickness * 2.2f, color, glow * .13f)
        }
        segment(ax, ay, bx, by, thickness, color, alpha)
    }
    fun dot(x: Float, y: Float, radius: Float, color: Color, alpha: Float, glow: Float) {
        beam(x - radius, y, x + radius, y, radius * 1.8f, color, alpha, glow)
    }
    fun upload(buffer: FloatBuffer): FloatBuffer {
        // Resize the off-heap staging area only when geometry has grown.
        val target = if (buffer.capacity() < cursor)
            ByteBuffer.allocateDirect(cursor * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            else buffer
        target.clear()
        target.put(values, 0, cursor)
        target.flip()
        return target
    }
}

private class GpuTarget(val fbo: Int, val texture: Int, val w: Int, val h: Int) {
    fun destroy() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
    }
    companion object {
        fun create(w: Int, h: Int): GpuTarget? {
            val tex = IntArray(1)
            val fb = IntArray(1)
            GLES30.glGenTextures(1, tex, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glGenFramebuffers(1, fb, 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fb[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, tex[0], 0)
            val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            if (!complete) {
                GLES30.glDeleteFramebuffers(1, fb, 0)
                GLES30.glDeleteTextures(1, tex, 0)
                return null
            }
            return GpuTarget(fb[0], tex[0], w, h)
        }
    }
}


private const val FULLSCREEN_VS = """#version 300 es
precision highp float;
out vec2 vUv;
// Block 80 continuous template camera: uCamScale < 1 zooms the
// scene camera OUT, so vUv expands beyond 0..1 and the procedural
// background continues to the screen edges (the parts that normally
// sit outside the phone's limit). The conjunto shrinks inside a
// full-bleed scene; nothing is cut out and no margin is painted.
// Default 0 = identity, so passes that never set it are untouched.
uniform float uCamScale;
uniform vec2 uCamOffset;
void main() {
    vec2 p = vec2((gl_VertexID & 1) == 0 ? -1.0 : 1.0, gl_VertexID < 2 ? -1.0 : 1.0);
    vec2 uv = p * 0.5 + 0.5;
    float cs = uCamScale < 0.01 ? 1.0 : clamp(uCamScale, 0.40, 1.35);
    vUv = 0.5 + (uv - 0.5 - uCamOffset) / cs;
    gl_Position = vec4(p, 0.0, 1.0);
}
"""
private const val BARS_VS = """#version 300 es
layout(location=0) in vec2 aPosition;
layout(location=1) in vec4 aColor;
out vec4 vColor;
void main() { vColor = aColor; gl_Position = vec4(aPosition, 0.0, 1.0); }
"""
/**
 * 0.9.22.0 — timer effects. Same quad and mapping as TITLE_FS (the approved layout),
 * plus: NEON halo, GLITCH slices/RGB split, CINEMA digit rise + light sweep, and an
 * optional progress bar under the digits. All inputs come from media time and the
 * analysed kicks (TimerMotion), so preview and MP4 match.
 */
internal const val TIMER_FX_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec2 uAspect;
uniform sampler2D uLogo;
uniform float uOpacity;
uniform vec2 uOffset;
uniform float uScale;
uniform vec3 uTint;
uniform vec3 uTint2;
uniform float uGlow;
uniform float uMode;      // 1 neon, 2 glitch, 3 cinema (0 = classic look, bar only)
uniform float uKick;      // 0..1 kick envelope
uniform float uTick;      // 0..1 flash right after the second changes
uniform float uRise;      // cinema: 1 = digits just changed, 0 = settled
uniform float uProgress;  // 0..1 song progress
uniform float uShowBar;
uniform float uMediaSec;
out vec4 frag;
float h21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float ink(vec2 uv) {
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return 0.0;
    return texture(uLogo, uv).a;
}
void main() {
    vec2 p = (vUv - .5) * uAspect / max(1., min(uAspect.x, uAspect.y));
    p -= uOffset * .5;
    p /= max(.2, uScale);
    vec2 uv = vec2(p.x / .64 + .5, .5 - p.y / .32);
    if (uv.x < -0.2 || uv.x > 1.2 || uv.y < -0.1 || uv.y > 1.1) { frag = vec4(0.); return; }
    vec2 tuv = uv;
    float alphaMul = 1.0;
    // Cinema: the new digits rise into place and fade in at each second.
    if (uMode > 2.5) { tuv.y += uRise * 0.16; alphaMul = 1.0 - uRise * 0.85; }
    // Glitch: horizontal slices jump on the kick and at the second change.
    float split = 0.0;
    if (uMode > 1.5 && uMode < 2.5) {
        float k = clamp(uKick * 1.2 + uTick * 0.45, 0.0, 1.0);
        float lane = floor(tuv.y * 14.0);
        float rnd = h21(vec2(lane, floor(uMediaSec * 18.0)));
        tuv.x += (rnd - 0.5) * 0.10 * k * step(0.55, rnd);
        split = 0.018 * k;
    }
    float a = ink(tuv);
    vec3 col = uTint * (0.85 + 0.35 * uTick);
    if (split > 0.0001) {
        float ar = ink(tuv + vec2(split, 0.0));
        float ab = ink(tuv - vec2(split, 0.0));
        // Channels tinted by the palette (not raw RGB primaries).
        vec3 rgb = vec3(ar, a, ab) / max(max(ar, max(a, ab)), 0.001);
        col = mix(uTint, mix(uTint, vec3(1.0), 0.35) * rgb + uTint2 * (1.0 - rgb) * 0.6, 0.65);
        a = max(a, max(ar, ab));
    }
    a *= alphaMul;
    // Neon: soft 8-tap halo in the second palette colour, brighter on kick and tick.
    float halo = 0.0;
    if (uMode > 0.5 && uMode < 1.5) {
        // Two close rings of taps: a soft glow, not visible copies of the digits.
        float r = 0.010 + 0.004 * uKick;
        for (int i = 0; i < 8; i++) {
            float ang = float(i) * 0.7853982 + 0.39;
            vec2 dir = vec2(cos(ang), sin(ang) * 2.0);
            halo += ink(tuv + dir * r) * 0.6 + ink(tuv + dir * r * 2.2) * 0.4;
        }
        halo = clamp(halo / 8.0, 0.0, 1.0) * (1.0 - a) * (0.8 + 0.7 * uKick + 0.5 * uTick) * (0.6 + uGlow);
        col = mix(col, vec3(1.0), 0.25 * uTick);
    }
    // Cinema: a light band crossing the digits.
    float sweep = 0.0;
    if (uMode > 2.5) {
        float travel = fract(uMediaSec * 0.30) * 1.8 - 0.4;
        float d = (tuv.x * 0.8 + tuv.y * 0.35) - travel;
        sweep = exp(-d * d * 90.0) * a;
    }
    // Premultiplied mix: the halo keeps the palette colour instead of washing to white.
    float hA = clamp(halo, 0.0, 1.0);
    vec3 outCol = col * a + uTint2 * hA + vec3(1.0) * sweep * 0.9;
    float outA = clamp(a + hA, 0.0, 1.0);
    // Progress bar under the digits: track, fill in the palette, glowing head.
    if (uShowBar > 0.5) {
        float by = 0.80;
        float bx0 = 0.22, bx1 = 0.78;
        float inX = step(bx0, uv.x) * step(uv.x, bx1);
        float dy = abs(uv.y - by);
        float track = inX * (1.0 - smoothstep(0.006, 0.012, dy));
        float fx = (uv.x - bx0) / (bx1 - bx0);
        float filled = track * step(fx, uProgress);
        vec2 head = vec2(bx0 + (bx1 - bx0) * uProgress, by);
        float hd = length((uv - head) * vec2(2.0, 1.0));
        float headGlow = exp(-hd * hd * 1800.0) * (1.0 + 0.8 * uKick);
        vec3 fill = mix(uTint, uTint2, fx);
        outCol += track * vec3(0.18) * (1.0 - filled) + filled * fill + headGlow * mix(uTint2, vec3(1.0), 0.5);
        outA = max(outA, max(track * (0.35 + 0.65 * filled), clamp(headGlow, 0.0, 1.0)));
    }
    frag = vec4(outCol / max(outA, 0.001), outA * uOpacity);
}
"""
private const val TITLE_FS = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform vec2 uAspect;
uniform sampler2D uLogo;
uniform float uOpacity;
uniform float uReactive;
uniform vec2 uOffset;
uniform float uScale;
uniform float uRotation;
uniform float uSoftMask;
uniform vec3 uTint;
uniform float uRecolor;
uniform float uIdentityGlow;
out vec4 frag;
void main() {
    vec2 p = (vUv - .5) * uAspect / max(1., min(uAspect.x, uAspect.y));
    p -= uOffset * .5;
    float cs=cos(-uRotation), sn=sin(-uRotation);
    p = mat2(cs,-sn,sn,cs)*p/max(.2,uScale);
    vec2 uv = vec2(p.x/.64+.5, .5-p.y/.32);
    if (uv.x<0. || uv.x>1. || uv.y<0. || uv.y>1.) { frag=vec4(0.); return; }
    vec4 logo = texture(uLogo, uv);
    float edge = min(min(uv.x,1.-uv.x),min(uv.y,1.-uv.y));
    float softness = 1. - uSoftMask + uSoftMask*smoothstep(0.,.28,edge);
    float brightness = dot(logo.rgb, vec3(.2126,.7152,.0722));
    vec3 brand = uTint * (.70 + .30*brightness);
    vec3 inkColor = mix(logo.rgb,brand,clamp(uRecolor,0.,1.));
    float glow = 0.0;
    if (uIdentityGlow > .001) {
        // Cheap 4-tap local aura, only evaluated over the title/logo quad.
        glow = (texture(uLogo,uv+vec2(.024,0.)).a
              + texture(uLogo,uv-vec2(.024,0.)).a
              + texture(uLogo,uv+vec2(0.,.035)).a
              + texture(uLogo,uv-vec2(0.,.035)).a)*.25;
        glow = max(glow-logo.a,0.) * .65*uIdentityGlow;
    }
    vec3 finalInk = inkColor * (.85 + .25*clamp(uReactive,0.,2.))
                  + uTint * glow * 1.7;
    frag = vec4(finalInk, clamp(logo.a+glow,0.,1.)*uOpacity*softness);
}
"""
private const val BARS_FS = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 frag;
void main() { frag = vColor; }
"""
private const val BACKGROUND_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec3 uAccent;
uniform vec2 uAspect;
uniform float uTime;
uniform float uBass;
uniform float uLayerOpacity;
out vec4 frag;
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
void main() {
    vec2 uv = vUv - 0.5;
    uv.x *= uAspect.x / max(1.0,uAspect.y);
    float r = length(uv);
    float aura = exp(-r*r*8.0) * (0.15 + 0.15 * uBass);
    float halo = exp(-pow(abs(r - 0.26),2.0)*450.0) * 0.06;
    vec3 bg = mix(vec3(0.011,0.018,0.043), vec3(0.025,0.028,0.064), vUv.y);
    bg += uAccent * (aura + halo);
    float star = step(0.9987, hash(floor(vUv * 280.0)));
    float twinkle = 0.5 + 0.5*sin(uTime*0.9 + hash(floor(vUv*280.0))*6.28);
    bg += vec3(star * twinkle * 0.18);
    bg += (hash(vUv * 900.0 + fract(uTime*0.1)) - 0.5) * 0.009;
    frag = vec4(bg * uLayerOpacity,1.0);
}
"""
private const val BLUR_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uTexture;
uniform vec2 uStep;
uniform int uThreshold;
out vec4 frag;
vec3 source(vec2 uv) {
    vec3 c = texture(uTexture,uv).rgb;
    return uThreshold == 1 ? max(c - vec3(0.15), vec3(0.0)) : c;
}
void main() {
    vec3 c = source(vUv) * 0.227027;
    c += source(vUv + uStep * 1.384615) * 0.316216;
    c += source(vUv - uStep * 1.384615) * 0.316216;
    c += source(vUv + uStep * 3.230769) * 0.070270;
    c += source(vUv - uStep * 3.230769) * 0.070270;
    frag = vec4(c,1.0);
}
"""
private const val COMPOSITE_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uBloomStrength;
uniform float uChromatic;
uniform float uVignette;
uniform float uLensBarrel;
uniform float uGrain;
uniform float uPosterize;
uniform float uSeed;
uniform float uFlash;
uniform vec2 uPixel;
uniform vec2 uShake;
uniform float uShakeAngle;
uniform float uImpactZoom;
uniform float uAspectRatio;
uniform float uTemplateScale;
uniform vec2 uTemplateOffset;
uniform float uShockwave;
uniform float uLensRain;
uniform float uKickAge;
uniform float uKickStrength;
uniform float uTime;
// 1.76.0: border finish (0 suave, 1 moldura, 2 cheio), margin fill
// (0 preto, 1 brilho desfocado, 2 gradiente, 3 cor), shared grade,
// background dim, particles and kick pulse. Neutral = old picture.
uniform float uEdgeFinish;
uniform float uContinuous; // block 80: 1 = scene camera already zoomed, full-bleed
uniform float uBackdrop;
uniform vec3 uBackdropColor;
uniform vec3 uAccentColor;
uniform vec3 uSupportColor;
uniform vec3 uGrade;
uniform float uBackgroundDim;
uniform vec3 uParticles;
uniform float uPulseZoom;
// 1.77.0 universal equivalents of the Barras do Baile panel.
uniform vec4 uFxCenter;   // scale, offsetX, offsetY, corner
uniform vec3 uFxRing;     // amount, size, spin
uniform float uBorderMode; // block 81: 0 infinito, 1 circular
uniform vec4 uFxBg;       // blur, mirror, kaleido, swirl
uniform float uFxRipple;
uniform vec4 uFxBeat;     // vignetteBeat, beatColor, tint, dropPunch
uniform vec2 uFxGlitchSheen;
uniform vec4 uFxStage;    // grid, aurora, tunnel, rays
uniform vec3 uFxStage2;   // bokeh, waveLine, speed
uniform vec4 uFxScreen;   // dolly, drift, letterbox, scanlines
uniform vec4 uFxVhs;      // tracking, jitter, tapeNoise, crt
uniform vec2 uFxDuoHook;  // duotone, hookZoom
uniform float uFxFade;
uniform vec2 uFxParticleStyle; // style, colour mode
out vec4 frag;
float compHash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
vec3 compRain(vec2 p, float scale, float speed, float seed, float kickKick) {
    vec2 gp = p * vec2(scale, scale * 0.65) + vec2(seed * 3.1, uTime * speed + kickKick * 0.12);
    vec2 cell = floor(gp);
    float rnd = compHash(cell + seed * 17.0);
    if (rnd > 0.34) return vec3(0.0);
    vec2 f = fract(gp) - 0.5;
    float sway = sin(gp.y * 2.2 + rnd * 25.0) * 0.12;
    vec2 d = vec2(f.x - sway, (f.y - (compHash(cell + 4.7) - 0.5) * 0.45) * 0.72);
    float rad = 0.11 + 0.12 * compHash(cell + 9.3);
    float drop = smoothstep(rad, rad * 0.25, length(d));
    vec2 nrm = d / max(rad, 1e-3);
    float glint = pow(max(0.0, dot(normalize(vec2(-nrm.x, nrm.y) + vec2(0.0, 0.001)), normalize(vec2(-0.5, 0.85)))), 6.0) * drop;
    return vec3(nrm * drop, glint);
}
float compParticles(vec2 p, float amount, float size, float speed) {
    // Deterministic sparkle dust rising over any scene (media time
    // only, so preview = MP4). Two layers, accent-coloured by caller.
    float acc = 0.0;
    for (int layer = 0; layer < 2; layer++) {
        float fl = float(layer);
        float scale = mix(9.0, 15.0, fl);
        vec2 gp = p * scale;
        gp.y -= uTime * speed * mix(0.16, 0.27, fl);
        gp.x += sin(uTime * 0.35 * speed + fl * 2.1) * 0.12;
        vec2 cell = floor(gp);
        float rnd = compHash(cell + fl * 31.7);
        if (rnd > amount * 0.55) continue;
        vec2 f = fract(gp) - 0.5;
        vec2 off = vec2(compHash(cell + 3.1) - 0.5,
            compHash(cell + 7.9) - 0.5) * 0.55;
        float d = length(f - off);
        float rad = (0.035 + 0.05 * compHash(cell + 5.3)) * size;
        float twinkle = 0.55 + 0.45 * sin(uTime * (1.6 + rnd * 2.4) * speed
            + rnd * 40.0);
        acc += smoothstep(rad, rad * 0.15, d) * twinkle
            * mix(0.85, 0.5, fl);
    }
    return acc;
}
void main() {
    vec2 centered = vUv - 0.5;
    vec2 q = centered;
    q.x *= uAspectRatio;
    float cs = cos(uShakeAngle);
    float sn = sin(uShakeAngle);
    q = mat2(cs, sn, -sn, cs) * q / (1.0 + uImpactZoom + uPulseZoom);
    // 1.75.0: whole-template size/position ("Tamanho geral do
    // template"). 1.0 + centred is the identity, so every approved
    // picture is untouched until the creator moves the slider.
    // Outside the scaled picture the frame is black, never a
    // stretched edge, so shrinking really creates safe margins.
    float frameScale = clamp(uTemplateScale, 0.40, 1.35);
    // Block 80: continuous = the scene camera already moved; the
    // composite must NOT cut the picture out and paint a margin.
    // Only the explicit Refletor option shrinks here.
    if (uContinuous < 0.5) {
        q = (q - vec2(uTemplateOffset.x * uAspectRatio, uTemplateOffset.y))
            / frameScale;
    }
    q.x /= max(0.1, uAspectRatio);
    vec2 rawUv = q + 0.5 + uShake;
    // 1.77.0 centre size/position + cinema dolly/drift + hook zoom.
    float kickEnv = (uKickAge >= 0.0 && uKickAge < 0.8)
        ? exp(-uKickAge * 5.0) * clamp(uKickStrength, 0.0, 1.5) : 0.0;
    float hookZ = 1.0 + uFxDuoHook.y * 0.35 * exp(-uTime * 2.2);
    float dollyZ = 1.0 + uFxScreen.x * 0.10 * sin(uTime * 0.35)
        + uFxBeat.w * 0.06 * kickEnv;
    vec2 drift = uFxScreen.y * 0.02 * vec2(sin(uTime * 0.31), cos(uTime * 0.23));
    rawUv = (rawUv - 0.5 - vec2(uFxCenter.y, uFxCenter.z) - drift)
        / max(uFxCenter.x * hookZ * dollyZ, 0.2) + 0.5;
    // Background distortion equivalents (mirror/kaleido/swirl/ripple).
    if (uFxBg.y > 0.001) {
        vec2 mUv = vec2(abs(rawUv.x - 0.5) + 0.5, rawUv.y);
        rawUv = mix(rawUv, mUv, clamp(uFxBg.y, 0.0, 1.0));
    }
    if (uFxBg.z > 0.001 || uFxBg.w > 0.001) {
        vec2 cp = (rawUv - 0.5) * vec2(uAspectRatio, 1.0);
        float rr = length(cp);
        float aa = atan(cp.y, cp.x);
        float wedge = 6.2831853 / 8.0;
        float ka = abs(mod(aa, wedge) - wedge * 0.5);
        float mixA = mix(aa, ka + floor(aa / wedge) * wedge,
            clamp(uFxBg.z, 0.0, 1.0));
        float sw = uFxBg.w * (0.9 * exp(-rr * 2.2) + 0.10 * sin(uTime * 0.6)); // continuous phase, never kick-reset
        vec2 np = vec2(cos(mixA + sw), sin(mixA + sw)) * rr;
        np.x /= max(0.1, uAspectRatio);
        rawUv = np + 0.5;
    }
    if (uFxRipple > 0.001) {
        rawUv.x += sin(rawUv.y * 42.0 + uTime * 3.0) * 0.006 * uFxRipple;
        rawUv.y += cos(rawUv.x * 38.0 - uTime * 2.4) * 0.005 * uFxRipple;
    }
    // VHS jitter + glitch slices on the kick.
    if (uFxVhs.y > 0.001) {
        float row = floor(rawUv.y * 90.0);
        rawUv.x += (compHash(vec2(row, floor(uTime * 18.0))) - 0.5)
            * 0.012 * uFxVhs.y;
    }
    if (uFxGlitchSheen.x > 0.001 && kickEnv > 0.01) {
        float band = floor(rawUv.y * 14.0);
        float r = compHash(vec2(band, floor(uTime * 24.0)));
        rawUv.x += step(0.72, r) * (r - 0.72) * 0.22
            * uFxGlitchSheen.x * kickEnv;
    }
    // 1.76.0 "Acabamento da borda": SUAVE/MOLDURA fade the last
    // stretch of the picture out (edge effects dissolve, no straight
    // cut mid-frame when the template shrinks); CHEIO is a clean hard
    // edge at the picture border. The margin behind comes
    // from uBackdrop, computed after the scene colour.
    float edgeDist = min(min(rawUv.x, 1.0 - rawUv.x),
        min(rawUv.y, 1.0 - rawUv.y));
    float feather = 0.055;
    // 1.79.0: NO edge stretching / reflector. CHEIO is a clean hard
    // edge at the picture border; outside the picture only the margin
    // fill shows. (Before, CHEIO returned 1.0 everywhere and the
    // clamped edge pixels streaked across the margin like a mirror.)
    // REFLETOR (3) is the old look as an explicit opt-in only.
    float edgeAlpha = uContinuous > 0.5 ? 1.0
        : uEdgeFinish > 2.5 ? 1.0
        : uEdgeFinish > 1.5 ? step(0.0, edgeDist)
        : smoothstep(0.0, feather, edgeDist);
    float inside = edgeAlpha;
    if (uFxCenter.w > 0.001) {
        vec2 rp2 = (rawUv - 0.5) * vec2(uAspectRatio, 1.0);
        vec2 half2 = vec2(0.5 * uAspectRatio, 0.5) - vec2(0.004);
        float cr = uFxCenter.w * 0.16;
        vec2 dd2 = abs(rp2) - half2 + vec2(cr);
        float boxD2 = length(max(dd2, vec2(0.0)))
            + min(max(dd2.x, dd2.y), 0.0) - cr;
        inside *= 1.0 - smoothstep(-0.004, 0.004, boxD2);
    }
    vec2 uv = clamp(rawUv, vec2(0.001), vec2(0.999));
    float extraChroma = 0.0;
    // 1.69.0: optical refraction shockwave ring on kicks.
    if (uShockwave > 0.001 && uKickAge >= 0.0 && uKickAge < 0.75) {
        vec2 sd = (uv - 0.5) * vec2(uAspectRatio, 1.0);
        float sLen = max(length(sd), 1e-4);
        float waveR = 0.06 + uKickAge * 1.15;
        float band = exp(-pow((sLen - waveR) * 16.0, 2.0)) * exp(-uKickAge * 4.5)
            * clamp(uKickStrength, 0.0, 1.5) * uShockwave;
        vec2 dir = sd / sLen;
        dir.x /= max(0.1, uAspectRatio);
        uv = clamp(uv - dir * band * 0.032, vec2(0.001), vec2(0.999));
        extraChroma = band * 0.55;
    }
    // 1.69.0: refractive raindrops on camera glass.
    float rainGlint = 0.0;
    if (uLensRain > 0.001) {
        float kJump = (uKickAge >= 0.0 && uKickAge < 0.35) ? exp(-uKickAge * 8.0) * uKickStrength : 0.0;
        vec2 rp = (uv - 0.5) * vec2(uAspectRatio, 1.0);
        vec3 r1 = compRain(rp, 8.0, 0.32, 1.0, kJump);
        vec3 r2 = compRain(rp, 14.0, 0.50, 5.0, kJump);
        vec2 off = (r1.xy * 0.018 + r2.xy * 0.011) * uLensRain;
        off.x /= max(0.1, uAspectRatio);
        uv = clamp(uv + off, vec2(0.001), vec2(0.999));
        rainGlint = (r1.z + 0.65 * r2.z) * uLensRain;
    }
    float totalChroma = uChromatic + extraChroma;
    vec2 offset = centered * totalChroma * 4.0 * uPixel;
    vec2 lensUv = uv;
    if (uLensBarrel > 0.001) {
        vec2 c = uv - 0.5;
        c *= 1.0 + uLensBarrel * dot(c, c) * 2.0;
        lensUv = clamp(c + 0.5, vec2(0.001), vec2(0.999));
    }
    // 1.78.0 ROOT FIX (founder: the badge bug appeared right after
    // whole-template size/position landed in 1.75): shrinking the
    // picture sampled the scene target with ONE bilinear tap, so
    // thin strokes (ring, "30", needles) aliased and shimmered
    // frame to frame as the shake moved sub-pixel. Now the sample
    // footprint grows with the downscale: a 3x3 box over the exact
    // area one output pixel covers. Identity at 100% and above.
    float downscale = uContinuous > 0.5 ? 1.0 : clamp(1.0 / frameScale, 1.0, 2.5);
    vec2 foot = uPixel * (downscale - 1.0) * 0.5;
    vec3 scene = vec3(0.0);
    vec3 bloom = vec3(0.0);
    for (int ty = -1; ty <= 1; ty++) {
        for (int tx = -1; tx <= 1; tx++) {
            vec2 suv = clamp(lensUv + vec2(float(tx), float(ty)) * foot,
                vec2(0.001), vec2(0.999));
            scene += texture(uScene, suv).rgb;
            bloom += texture(uBloom, suv).rgb;
        }
    }
    scene /= 9.0;
    bloom /= 9.0;
    if (totalChroma > 0.001) {
        scene.r = texture(uScene,clamp(lensUv + offset, vec2(0.001), vec2(0.999))).r;
        scene.b = texture(uScene,clamp(lensUv - offset, vec2(0.001), vec2(0.999))).b;
    }
    vec3 picture = scene + bloom * uBloomStrength;
    // 1.76.0 shared grade + background dim (neutral at 1/1/1 and 0).
    float pictureLuma = dot(picture, vec3(0.2126, 0.7152, 0.0722));
    picture = mix(vec3(pictureLuma), picture, uGrade.z);
    picture = (picture - 0.5) * uGrade.y + 0.5;
    picture *= uGrade.x;
    float dimWeight = (1.0 - smoothstep(0.02, 0.42, pictureLuma))
        * clamp(uBackgroundDim, 0.0, 1.0);
    picture *= 1.0 - 0.82 * dimWeight;
    if (uFxBg.x > 0.001)
        picture = mix(picture, bloom * 1.6 + picture * 0.35,
            clamp(uFxBg.x, 0.0, 1.0) * 0.75);
    // Beat colour + tint (accent) + sheen sweep.
    picture = mix(picture, picture * (0.55 + uAccentColor * 1.1),
        clamp(uFxBeat.z, 0.0, 1.0) * 0.55);
    picture += uAccentColor * kickEnv * clamp(uFxBeat.y, 0.0, 1.5) * 0.16;
    if (uFxGlitchSheen.y > 0.001) {
        float diag = (vUv.x - 0.5) * 0.8 + (vUv.y - 0.5);
        float sweep = fract(uTime * 0.14) * 3.0 - 1.5;
        float xs = (diag - sweep) * 5.0;
        picture += vec3(1.0) * exp(-xs * xs) * 0.22 * uFxGlitchSheen.y;
    }
    if (uFxDuoHook.x > 0.001) {
        vec3 duo = mix(uSupportColor * 0.25, uAccentColor * 1.15,
            clamp(pictureLuma, 0.0, 1.0));
        picture = mix(picture, duo, clamp(uFxDuoHook.x, 0.0, 1.0) * 0.8);
    }
    // Margin fill behind the (possibly shrunk/faded) picture.
    vec3 margin = vec3(0.0);
    if (uBackdrop > 2.5) {
        margin = uBackdropColor;
    } else if (uBackdrop > 1.5) {
        margin = mix(uSupportColor, uAccentColor,
            clamp(vUv.y * 0.75 + vUv.x * 0.25, 0.0, 1.0)) * 0.16;
    } else if (uBackdrop > 0.5) {
        // 1.79.0 clean blurred glow, NO mirror/reflector: never sample
        // the scene or bloom in the margin. Sampling bloom at the
        // clamped edge UV stretched the neon lines sideways across
        // both borders (founder prints 05:04, template at 61%) — it
        // read as a mirror. The glow is now a soft accent/support
        // halo that fades with distance from the picture rectangle.
        float halo = exp(max(edgeDist, -0.6) * 5.5);
        margin = mix(uSupportColor, uAccentColor,
            clamp(vUv.y * 0.7 + vUv.x * 0.3, 0.0, 1.0))
            * (0.015 + 0.10 * halo);
        if (uEdgeFinish > 2.5) {
            // Explicit Refletor option: old clamped-bloom reflector.
            margin = bloom * (0.55 + uBloomStrength)
                + mix(uSupportColor, uAccentColor, vUv.y) * 0.035;
        }
    }
    vec3 color = picture * inside + margin * (1.0 - inside)
        + vec3(rainGlint * 0.28);
    // Moldura: rounded neon frame hugging the picture border.
    if (uEdgeFinish > 0.5 && uEdgeFinish < 1.5) {
        // Frame hugs the conjunto rectangle over the continuous scene.
        vec2 rectUv = uContinuous > 0.5
            ? 0.5 + (vUv - 0.5 - uTemplateOffset) / frameScale : rawUv;
        vec2 rp = (rectUv - 0.5) * vec2(uAspectRatio, 1.0);
        vec2 half_ = vec2(0.5 * uAspectRatio, 0.5) - vec2(0.012);
        vec2 dd = abs(rp) - half_ + vec2(0.045);
        float boxD = length(max(dd, vec2(0.0)))
            + min(max(dd.x, dd.y), 0.0) - 0.045;
        float frameLine = exp(-abs(boxD) * 260.0);
        float frameGlow = exp(-abs(boxD) * 55.0) * 0.35;
        color += mix(uAccentColor, uSupportColor,
            clamp(rawUv.y, 0.0, 1.0)) * (frameLine + frameGlow)
            * step(-0.06, boxD);
    }
    // Shared particles over the whole frame, accent coloured.
    if (uParticles.x > 0.001) {
        vec2 pp = (vUv - 0.5) * vec2(uAspectRatio, 1.0);
        float dust = compParticles(pp, clamp(uParticles.x, 0.0, 1.0),
            clamp(uParticles.y, 0.4, 2.5), clamp(uParticles.z, 0.2, 3.0));
        vec3 pCol = uFxParticleStyle.y > 1.5 ? uSupportColor
            : uFxParticleStyle.y > 0.5 ? vec3(1.0)
            : mix(uAccentColor, vec3(1.0), 0.35);
        float pBoost = uFxParticleStyle.x > 2.5 ? 0.85
            : uFxParticleStyle.x > 0.5 ? 1.25 : 1.0;
        color += pCol * dust * 0.55 * pBoost;
    }
    // Efeitos 2.0 equivalents over any scene.
    {
        vec2 pp2 = (vUv - 0.5) * vec2(uAspectRatio, 1.0);
        float tt = uTime * uFxStage2.z;
        if (uFxStage.x > 0.001) {
            vec2 gp = abs(fract(pp2 * vec2(9.0, 9.0) + vec2(0.0, tt * 0.35)) - 0.5);
            float line = smoothstep(0.46, 0.5, max(gp.x, gp.y));
            color += uAccentColor * line * 0.30 * uFxStage.x
                * (0.6 + 0.4 * kickEnv);
        }
        if (uFxStage.y > 0.001) {
            float band = exp(-pow((pp2.y - 0.22
                - 0.10 * sin(pp2.x * 3.0 + tt * 0.7)) * 4.5, 2.0));
            color += mix(uSupportColor, uAccentColor, 0.5 + 0.5 * sin(pp2.x * 2.0 + tt))
                * band * 0.35 * uFxStage.y;
        }
        if (uFxStage.z > 0.001) {
            float rr2 = max(length(pp2), 1e-3);
            float rings = 0.5 + 0.5 * sin(18.0 / (rr2 + 0.25) - tt * 3.0);
            color += uAccentColor * pow(rings, 6.0) * 0.28 * uFxStage.z
                * smoothstep(0.03, 0.30, rr2);
        }
        if (uFxStage.w > 0.001) {
            float aa2 = atan(pp2.y, pp2.x);
            float rays = pow(0.5 + 0.5 * sin(aa2 * 12.0 + tt * 0.6), 8.0);
            color += mix(uAccentColor, vec3(1.0), 0.3) * rays * 0.22
                * uFxStage.w * (0.5 + kickEnv);
        }
        if (uFxStage2.x > 0.001) {
            float bok = compParticles(pp2 * 0.55, 0.85, 3.2, 0.35 * uFxStage2.z);
            color += mix(uSupportColor, vec3(1.0), 0.4) * bok * 0.30 * uFxStage2.x;
        }
        if (uFxStage2.y > 0.001) {
            float wy = -0.34 + 0.035 * sin(pp2.x * 14.0 + tt * 6.0)
                * (0.5 + kickEnv);
            float wl = exp(-abs(pp2.y - wy) * 90.0);
            color += mix(uAccentColor, vec3(1.0), 0.35) * wl * 0.8 * uFxStage2.y;
        }
        // Border lines: infinito (default) = two straight horizontal
        // lines edge to edge; circular = neon ring around the centre.
        if (uFxRing.x > 0.001) {
            float target = 0.30 * clamp(uFxRing.y, 0.4, 1.8);
            float dist = uBorderMode < 0.5
                ? abs(abs(pp2.y) - target)
                : abs(length(pp2) - target);
            float aa3 = uBorderMode < 0.5
                ? pp2.x * 6.0 + uTime * uFxRing.z
                : atan(pp2.y, pp2.x) + uTime * uFxRing.z;
            float dash = 0.72 + 0.28 * sin(aa3 * 24.0);
            float ringLine = exp(-dist * 160.0) * dash;
            float ringGlow = exp(-dist * 36.0) * 0.35;
            color += mix(uAccentColor, uSupportColor,
                0.5 + 0.5 * sin(aa3)) * (ringLine + ringGlow)
                * clamp(uFxRing.x, 0.0, 1.5) * (0.75 + 0.45 * kickEnv);
        }
    }
    // VHS / CRT screen treatment.
    if (uFxScreen.w > 0.001)
        color *= 1.0 - uFxScreen.w * 0.28
            * (0.5 + 0.5 * sin(vUv.y * 720.0));
    if (uFxVhs.x > 0.001) {
        float ty2 = fract(uTime * 0.07);
        float tband = exp(-pow((vUv.y - ty2) * 9.0, 2.0));
        color += vec3(0.10, 0.12, 0.14) * tband * uFxVhs.x;
        color.r += tband * 0.05 * uFxVhs.x;
    }
    if (uFxVhs.z > 0.001) {
        float n2 = compHash(vUv * vec2(640.0, 360.0)
            + fract(uTime * 7.0) * 91.0);
        color += (n2 - 0.5) * 0.20 * uFxVhs.z;
    }
    if (uFxVhs.w > 0.001) {
        float grille = 0.85 + 0.15 * sin(vUv.x * 900.0);
        color *= mix(1.0, grille, clamp(uFxVhs.w, 0.0, 1.0));
        float crtV = 1.0 - uFxVhs.w * 0.45
            * smoothstep(0.25, 0.85, length(centered));
        color *= crtV;
    }
    if (uPosterize > 0.001) {
        float levels = mix(256.0, 5.0, uPosterize);
        color = mix(color, floor(color * levels) / levels, uPosterize);
    }
    if (uGrain > 0.001) {
        vec3 gp = fract(vec3(vUv * 512.0, vUv.x * 512.0) * 0.1031);
        gp += dot(gp, gp.yzx + 33.33);
        float n = fract((gp.x + gp.y) * gp.z + fract(uSeed * 0.1031));
        color += (n - 0.5) * uGrain * 0.16;
    }
    float vignette = 1.0 - uVignette * 0.72 * smoothstep(0.16, 0.70, length(centered));
    vignette *= 1.0 - clamp(uFxBeat.x, 0.0, 1.5) * kickEnv * 0.55
        * smoothstep(0.10, 0.75, length(centered));
    color = color * vignette + vec3(uFlash);
    if (uFxScreen.z > 0.001) {
        float barH = uFxScreen.z * 0.11;
        float inBar = step(vUv.y, barH) + step(1.0 - barH, vUv.y);
        color = mix(color, vec3(0.0), clamp(inBar, 0.0, 1.0));
    }
    color *= clamp(uFxFade, 0.0, 1.0);
    color = color / (1.0 + color * 0.25);
    frag = vec4(color,1.0);
}
"""

/** Monochrome liquid-metal composition inspired by the user's reference clip. */
private const val CHROME_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec2 uAspect;
uniform float uTime;
uniform float uBass;
uniform float uKick;
uniform float uSpectrumBass;
uniform float uSpectrumKick;
uniform float uSpectrumOpacity;
uniform float uLayerOpacity;
uniform sampler2D uLogo;
uniform float uShowLogo;
out vec4 frag;
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.0-2.0*f);
    return mix(mix(hash(i), hash(i+vec2(1.0,0.0)), f.x),
               mix(hash(i+vec2(0.0,1.0)), hash(i+vec2(1.0,1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 2; ++i) {
        v += noise(p) * a;
        p *= 2.05;
        a *= 0.5;
    }
    return v;
}
void main() {
    float unit = max(1.0, min(uAspect.x, uAspect.y));
    vec2 p = (vUv - 0.5) * uAspect / unit;
    float r = length(p);
    float a = atan(p.y, p.x);
    float t = uTime;
    float smoke = fbm(p * 5.8 + vec2(sin(t*.12), -t*.10));
    float smoke2 = noise(p * 10.0 - vec2(t*.09, t*.14));
    vec3 col = vec3(0.003 + 0.038 * smoke * smoke + 0.018 * smoke2);
    col += 0.05 * exp(-r*r*5.0) * smoke;
    // Symmetric liquid chrome ring, breathing with bass and expanding on kicks.
    float wobble = 0.055*sin(5.0*a + t*1.35) * sin(3.0*a - t*.84);
    wobble += 0.022*sin(11.0*a - t*2.3);
    wobble += 0.013*sin(17.0*a + t*1.9);
    float radius = 0.275 + wobble + uSpectrumBass * 0.019 + uSpectrumKick * 0.075 * sin(4.0*a+t*5.0);
    float d = abs(r - radius);
    float chrome = exp(-pow(d / 0.009, 2.0));
    float edge = exp(-pow((d - 0.014) / 0.0045, 2.0));
    float steel = 0.48 + 0.52 * sin(a*9.0 + t*1.8 + r*55.0);
    col += vec3(chrome * (0.46 + steel * 0.47) + edge * (0.12 + steel*.13)) * uSpectrumOpacity;
    col += vec3(exp(-d * 37.0) * (0.025 + 0.09*uSpectrumKick)) * uSpectrumOpacity;
    // Soft liquid filaments on the sides, with high-contrast metallic reflections.
    float xWarp = p.x + 0.09*sin(p.y*5.8+t*.8) + 0.035*sin(p.y*16.0-t*1.7);
    float side = abs(abs(xWarp) - (0.42 + 0.035*sin(p.y*4.0-t*.55)));
    float ribbon = exp(-pow(side / 0.011, 2.0));
    float ribbonHighlight = exp(-pow((side - .016) / .004, 2.0));
    col += vec3((ribbon * .32 + ribbonHighlight * .13) * (0.55 + .45*smoke));
    // Floating square outlines and fine white dust, especially at screen edges.
    vec2 cell = floor((p + vec2(1.0)) * 14.0);
    vec2 local = fract((p + vec2(1.0)) * 14.0) - .5;
    float chance = step(.945, hash(cell));
    float square = 1.0 - smoothstep(.017, .042, abs(max(abs(local.x),abs(local.y)) - .34));
    col += vec3(square * chance * .09);
    float grain = hash(vUv * uAspect + fract(t*.1));
    col += vec3((grain - .5) * .012);
    // Center remains dark; logo is rendered from an Eterno-owned texture.
    float mask = 1.0 - smoothstep(.175, .235, r);
    col *= 1.0 - .84 * mask;
    vec2 logoUv = vec2(p.x / .56 + .5, .5 - p.y / .28);
    if (logoUv.x > 0.0 && logoUv.x < 1.0 && logoUv.y > 0.0 && logoUv.y < 1.0) {
        vec4 logo = texture(uLogo, logoUv);
        col = mix(col, vec3(logo.rgb) * (0.75 + .20*uKick), logo.a*uShowLogo);
    }
    col += vec3(uKick * .065 * exp(-pow((r-.32)/.13,2.0)));
    frag = vec4(max(col, vec3(0.0)) * uLayerOpacity, 1.0);
}
"""

/** Four original procedural atmospheres inspired by the user's reference videos. No external assets. */
private const val ELEMENTAL_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec2 uAspect;
uniform float uTime;
uniform float uBass;
uniform float uKick;
uniform float uLayerOpacity;
uniform float uFluid;
uniform float uDetail;
uniform vec3 uAccent;
uniform int uMode;
uniform sampler2D uLogo;
uniform float uShowLogo;
out vec4 frag;
float h21(vec2 p) { return fract(sin(dot(p,vec2(127.1,311.7)))*43758.5453123); }
float no(vec2 p) {
    vec2 i=floor(p),f=fract(p); f=f*f*(3.0-2.0*f);
    return mix(mix(h21(i),h21(i+vec2(1.,0.)),f.x),
               mix(h21(i+vec2(0.,1.)),h21(i+vec2(1.,1.)),f.x),f.y);
}
float fbm(vec2 p) {
    float v=0.0, a=.55;
    for(int i=0;i<3;i++) { v+=a*no(p); p=p*2.06+vec2(3.2,8.9); a*=.48; }
    return v;
}
float glow(float x,float k) { return exp(-abs(x)*k); }
void main() {
    float mn=max(1.0,min(uAspect.x,uAspect.y));
    vec2 p=(vUv-.5)*uAspect/mn;
    float t=uTime, bass=clamp(uBass,0.,1.), kick=clamp(uKick,0.,1.);
    float flow=clamp(uFluid,0.,1.5);
    float r=length(p),a=atan(p.y,p.x);
    float n=fbm(p*4.+vec2(t*.16,-t*.34));
    vec3 col=vec3(.003,.005,.012);
    if(uMode==0) {
        // Flame reactor: amber-hot core, magenta gas and radial tongues.
        float vortex=sin(a*7. + t*.9 + sin(a*3.-t*.5)*2.5);
        float lick=fbm(vec2(a*2.8 + t*.18, r*9. - t*.86));
        float edge=.245 + (.055 + .060*flow)*(lick-.35) + .028*vortex + .045*kick;
        float tongue=glow(r-edge,23.+10.*(1.-flow));
        float inner=1.-smoothstep(.04,edge+.05,r);
        float heat=clamp(tongue*.9 + inner*.48 + kick*glow(r-.27,15.)*.38,0.,1.8);
        col=vec3(.012,.003,.019)+vec3(.040,.005,.035)*n;
        col += vec3(1.05,.22,.045)*heat*.68;
        col += vec3(1.0,.74,.24)*pow(heat,3.)*.7;
        col += vec3(.66,.015,.22)*glow(r-edge,.0+7.)*.13;
        col += vec3(.65,.13,.33)*glow(r-.34,10.)*(.06+.10*bass);
        float spark=step(.992,h21(floor((p+vec2(.7))*vec2(50.,72.)+t*2.)));
        col+=vec3(1.0,.62,.28)*spark*.3*(.3+kick);
    } else if(uMode==1) {
        // Water: iridescent wavefronts and translucent concentric ripples.
        float w=fbm(p*5.+vec2(t*.23,t*.11));
        float shift=(w-.5)*(.13+.18*flow) + .026*sin(p.x*14.-t*1.7);
        float dist=p.y + shift;
        float layer=sin(dist*19. + sin(p.x*5.-t)*1.7 -t*1.5);
        float wave=pow(.5+.5*layer,8.);
        float caustic=pow(.5+.5*sin((p.x+shift)*25.+t+sin(p.y*14.)),13.);
        float ring=glow(r-(.26+.018*sin(a*8.+t)+kick*.047),58.);
        float halo=glow(r-.30,8.);
        col=vec3(.007,.021,.062)+vec3(.008,.075,.115)*w;
        col+=mix(vec3(.05,.31,.55),vec3(.27,.84,.90),clamp(p.y+.4,0.,1.)) * wave*.65;
        col+=vec3(.2,.75,1.)*caustic*.28;
        col+=vec3(.39,.93,1.)*ring*(.68+.32*bass);
        col+=vec3(.10,.33,.70)*halo*.18;
    } else if(uMode==2) {
        // Aurora: silk ribbons with low-frequency undulation; sparse stars.
        float v=.2+.15*sin(p.y*3. + t*.30);
        float band=abs(p.x -(.16*sin(p.y*3.1+t*.25)+(.11+.08*flow)*sin(p.y*5.2-t*.21)));
        float ribbon=glow(band-.11,12.);
        float ribbon2=glow(abs(p.x+.27*sin(p.y*4.7+t*.2))-.25,14.);
        float radial=glow(r-.31,16.);
        vec3 mint=vec3(.15,.85,.69),blue=vec3(.21,.37,.96),pink=vec3(.77,.31,.94);
        col=vec3(.004,.007,.025)+vec3(.020,.018,.07)*n;
        col+=mix(mint,blue,.5+.5*sin(p.y*6.+t*.7))*ribbon*(.18+.26*flow+.20*bass);
        col+=pink*ribbon2*(.17+.21*flow);
        col+=uAccent*radial*(.07+.12*kick);
        vec2 g=floor(vUv*uAspect/8.);
        float star=step(.997,h21(g));
        col+=vec3(.7,.85,1.)*star*(.4+.5*pow(no(g),3.));
    } else if(uMode==3) {
        // Prism orb: soft glossy sphere, fresnel lighting, flowing refraction.
        float distort=fbm(p*5.+vec2(t*.14,-t*.19));
        float radius=.285 + .012*sin(a*7.+t*.63) + (distort-.5)*.05*flow + kick*.034;
        float d=r-radius;
        float inside=1.-smoothstep(-.012,.013,d);
        vec2 q=p/max(.001,radius);
        float sphereZ=sqrt(max(0.,1.-dot(q,q)));
        float fresnel=pow(1.-sphereZ,2.5);
        float sw=sin(p.x*18.+p.y*11.+t*.8+distort*6.);
        vec3 pearly=mix(vec3(.055,.12,.38),vec3(.12,.72,.96),.5+.5*sw);
        pearly=mix(pearly,vec3(.78,.39,.88),.5+.5*sin(p.y*13.-t*.52));
        col=vec3(.002,.003,.014)+vec3(.018,.024,.059)*n;
        col+=inside*(pearly*(.26+.42*sphereZ) + vec3(.8,.89,1.)*fresnel*.72);
        col+=vec3(.42,.73,1.)*glow(d,31.)*(.14+.16*kick);
        col+=vec3(.38,.13,.65)*glow(r-.36,8.)*.11;
        float spark=step(.995,h21(floor(p*45.)));
        col+=spark*vec3(.52,.78,1.)*.17;
    } else if(uMode==4) {
        // NEBULA PULSE: volumetric-looking clouds, distant stars, twin wavefronts.
        float gas=fbm(p*3.6+vec2(t*.08,-t*.10));
        float dust=fbm(p*13.0+vec2(-t*.12,t*.06));
        float rings=glow(r-.23-.038*kick,32.0)+
            .58*glow(r-.43-.027*sin(t*.34),22.0);
        vec3 neb=mix(vec3(.12,.14,.34),vec3(.45,.22,.62),gas);
        col=vec3(.002,.004,.013)+neb*pow(gas,2.0)*.46+
            uAccent*(rings*.32+.055*dust);
        vec2 cell=floor((p+vec2(.7))*vec2(135.0));
        float star=step(.993,h21(cell));
        col+=vec3(.7,.83,1.0)*star*(.24+.52*dust);
    } else if(uMode==5) {
        // NEON GRID: vanishing-point grid and magenta/cyan atmospheric horizon.
        float horizon=.05+.032*sin(p.x*4.0+t*.15);
        vec2 vanishing=vec2(p.x/max(.06,abs(p.y-horizon)),
            1.0/max(.05,abs(p.y-horizon)));
        float lineX=exp(-38.0*abs(sin(vanishing.x*1.6)));
        float lineY=exp(-34.0*abs(sin(vanishing.y*.2-t*.14)));
        float floorMask=smoothstep(horizon+.015,horizon+.18,p.y);
        float grid=(lineX*.63+lineY*.52)*floorMask;
        vec3 cyan=vec3(.04,.7,.92),magenta=vec3(.85,.1,.48);
        float cloud=fbm(p*5.0+vec2(t*.07,-t*.08));
        col=vec3(.007,.003,.024)+magenta*pow(cloud,3.0)*.18;
        col+=mix(cyan,magenta,clamp(p.x+.5,0.0,1.0))*grid*(.17+.16*kick);
        col+=uAccent*glow(p.y-horizon,14.0)*.11;
    } else if(uMode==6) {
        // LIQUID AURA: undulating fluid folds and two translucent ribbons.
        float tide=fbm(p*5.0+vec2(sin(t*.12),-t*.15));
        float curl=sin(p.x*12.0+t*.65+tide*5.0);
        float flowLine=glow(p.y-.12*sin(p.x*7.0+t*.32)-.15*(tide-.5),20.0);
        float flowLine2=glow(p.y+.18*sin(p.x*5.0-t*.25)+.16*(tide-.5),25.0);
        float halo=glow(r-(.27+.022*curl+.05*kick),31.0);
        col=vec3(.002,.011,.022)+uAccent*(.13+.28*tide)*(.25+.3*flow);
        col+=vec3(.14,.8,.73)*flowLine*.29+
             vec3(.6,.35,.85)*flowLine2*.21+
             vec3(.73,.9,1.0)*halo*.39;
    } else if(uMode==7) {
        // KALEIDO BLOOM: radial reflections, polygonal details, multiscale bloom.
        float wedge=6.2831853/8.0;
        float angle=abs(mod(a+t*.075,2.0*wedge)-wedge);
        vec2 q=vec2(cos(angle),sin(angle))*r;
        float tiles=fbm(q*12.0+vec2(t*.15,-t*.11));
        float iris=pow(.5+.5*sin(angle*16.0+r*41.0-t*.44),13.0);
        float bloom=glow(r-.23-.025*kick,27.0);
        col=vec3(.007,.004,.021)+uAccent*(.04+.17*tiles);
        col+=vec3(.82,.24,.76)*iris*.19+
             vec3(.26,.62,1.0)*bloom*.52;
    } else {
        // CINEMATIC EQ: low chroma, soft radial light, restrained grain.
        float fog=fbm(p*3.3+vec2(t*.025,-t*.039));
        float beams=pow(max(0.0,cos(a*4.0+t*.04)),12.0);
        float grading=smoothstep(-.5,.5,p.y);
        col=mix(vec3(.002,.006,.011),vec3(.014,.022,.034),grading);
        col+=vec3(.07,.13,.17)*fog*.16+
             vec3(.18,.24,.27)*beams*(.015+.045*bass);
        col+=uAccent*glow(r-.32,7.0)*(.015+.014*kick);
    }
    col+=uAccent*glow(r-.48,5.)*(.014+.028*bass);
    col*=1.-.35*smoothstep(.35,.9,length(p));
    // 8-bit-friendly gentle dithering, no hard overexposure.
    col+=(h21(vUv*uAspect + fract(t*.07))-.5)/330.;
    // Optional editable title overlay, kept understated on procedural scenes.
    vec2 labelUv=vec2(p.x/.64+.5, .5-p.y/.32);
    if(uShowLogo>.5 && labelUv.x>0. && labelUv.x<1. && labelUv.y>0. && labelUv.y<1.) {
        vec4 title=texture(uLogo,labelUv);
        col=mix(col,vec3(title.rgb)*(.62+.23*kick),title.a*.75);
    }
    frag=vec4(max(col,vec3(0.))*uLayerOpacity,1.);
}
"""

/** Fase 1: the bottom element's own envelope for a kick (pure, unit-tested). */
internal object BottomElementMotion {
    /** strength 0..1, age in ms (<0 = no kick). Attack ~25 ms, release ~420 ms, one soft bounce. */
    fun response(strength: Float, ageMs: Float): Float {
        if (ageMs < 0f || strength <= 0f) return 0f
        val t = ageMs / 1000f
        val attack = 1f - kotlin.math.exp(-t / .025f)
        val body = kotlin.math.exp(-t / .42f)
        val bounce = 1f + .18f * kotlin.math.sin(t * 9.4f) * kotlin.math.exp(-t / .25f)
        return (strength.coerceIn(0f, 1f) * attack * body * bounce).coerceIn(0f, 1.2f)
    }
}
