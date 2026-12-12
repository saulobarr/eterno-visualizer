package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoSpacing
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = EternoColors.Background
private val Panel = EternoColors.Surface
private val Line = EternoColors.Divider
private val Accent = EternoColors.Accent
private val TextColor = EternoColors.Text
private val Secondary = EternoColors.Muted

@Composable
internal fun VisualizerEditor(
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    musicName: String,
    projectName: String,
    onPickAudio: () -> Unit,
    beatSync: BeatSyncBridge,
    beatSyncStatus: BeatSyncStatus,
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    onPlayPause: () -> Unit,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onBack: () -> Unit,
    exportStatus: EternoExportStatus,
    onExport: (EternoExportOptions) -> Unit,
    onCancelExport: () -> Unit,
    onDismissExport: () -> Unit,
    onSave: () -> Boolean = { false },
    exportedUri: android.net.Uri? = null,
    onBatchExport: ((List<android.net.Uri>, android.net.Uri, EternoExportOptions) -> Unit)? = null,
    onMomentsExport: ((Int, Long, android.net.Uri, EternoExportOptions) -> Unit)? = null,
    musicUri: android.net.Uri? = null,
    /** E2: tab, mode and panel height come back with this project (null = old path). */
    projectId: String? = null
) {
    val context = LocalContext.current
    val crimsonLogoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onSettingsChange(settings.copy(centerLogoUri = uri.toString()))
        }
    }
    val nameArtPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onSettingsChange(settings.copy(profileNameImageUri = uri.toString()))
        }
    }
    val backgroundPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            onSettingsChange(settings.copy(backgroundImageUri = uri.toString()))
        }
    }
    // A UI preference, not project data: creators retain their editing layout across sessions.
    val editorPreferences = remember(context) {
        context.getSharedPreferences("eterno_creative_editor_ui_v1", Context.MODE_PRIVATE)
    }
    // E2: the layout this project was left in, read once before the state below is created.
    val storedLayout = remember(projectId) {
        EditorLayoutMemory.read(editorPreferences.getString("layouts", null), projectId)
    }
    val editorScope = rememberCoroutineScope()
    var selectedTab by rememberSaveable { mutableIntStateOf(storedLayout?.tab ?: 0) }
    var coverLyricsMode by rememberSaveable { mutableStateOf(false) }
    var importMessage by remember { mutableStateOf("") }
    var sceneGraph by remember { mutableStateOf<AveeCompositionGraph?>(null) }
    var sceneGraphLoading by remember { mutableStateOf(false) }
    var sceneGraphError by remember { mutableStateOf("") }
    var sceneGraphSaving by remember { mutableStateOf(false) }
    LaunchedEffect(settings.referenceScenePath, settings.referenceSceneEditsPath) {
        if (settings.referenceScenePath.isBlank()) {
            sceneGraph = null
            sceneGraphError = ""
        } else {
            sceneGraphLoading = true
            val graphResult = runCatching {
                withContext(Dispatchers.IO) {
                    AveeSceneEditStore.load(context.applicationContext,
                        settings.referenceScenePath, settings.referenceSceneEditsPath)
                }
            }
            sceneGraph = graphResult.getOrNull()
            sceneGraphError = graphResult.exceptionOrNull()?.message ?: ""
            sceneGraphLoading = false
        }
    }
    val vizPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) editorScope.launch {
            importMessage = "Lendo as camadas e artes do .viz..."
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    // The full archive is retained, not flattened into the old
                    // two-logo/six-bars recreation.
                    val full = AveeFullVizArchive.import(context.applicationContext, uri)
                    // The two SAULO SONGS images belong to one specific .viz.
                    // Other VIZ projects must import even if neither exists.
                    val identity = runCatching {
                        AveeVizAssetImporter.import(context.applicationContext, uri)
                    }.getOrNull()
                    full to identity
                }
            }
            result.onSuccess { (full, identity) ->
                onSettingsChange(applyImportedVizSettings(
                    current = settings,
                    scenePath = full.sceneFile.absolutePath,
                    logoUri = identity?.profileLogo ?: "",
                    nameArtUri = identity?.profileNameArt ?: ""
                ))
                importMessage = "Importação integral: ${full.compositionCount} composições, " +
                    "${full.elementCount} elementos, ${full.archiveEntries} entradas. " +
                    "Prévia nativa .viz ativada em Composições."
                selectedTab = 7
            }.onFailure {
                importMessage = "Importação não concluída: ${it.message}"
            }
        }
    }
    var fullscreen by remember { mutableStateOf(false) }
    // L2.2 "Experimentar": temporary Lyrics settings (never saved, not in history) and the phrase loop.
    var trialSettings by remember { mutableStateOf<VisualizerSettings?>(null) }
    var trialLoop by remember { mutableStateOf<LongRange?>(null) }
    // Block 9: leaving the cover's lyrics editor ends a running "Experimentar" (it is lyrics-only).
    LaunchedEffect(coverLyricsMode, selectedTab, settings.isCoverStage) {
        if (settings.isCoverStage && (!coverLyricsMode || selectedTab != 6)) { trialSettings = null; trialLoop = null }
    }
    val editorHaptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    var savedMessage by remember { mutableStateOf("") }
    // Undo/redo and saved styles for Personalizar; survives switching editor tabs.
    val history = remember { SettingsHistory<VisualizerSettings>() }
    var historyTick by remember { mutableIntStateOf(0) }
    var showStyles by remember { mutableStateOf(false) }
    var advancedMode by rememberSaveable {
        mutableStateOf(storedLayout?.advanced ?: editorPreferences.getBoolean("advanced", false))
    }
    // L2.5: safe-zone guide over the preview (a viewing aid kept on this phone, never in the MP4).
    var safeZone by remember { mutableStateOf(SafeZones.Platform.restore(editorPreferences.getString("safeZone", null))) }
    // Keep preview and editing tools available simultaneously on narrow devices.
    // Phase 3 (551): bottom panel in three heights; migrates the old "focus on tools" flag.
    var panelHeight by rememberSaveable {
        mutableStateOf(storedLayout?.height ?: EditorPanelHeight.restore(
            editorPreferences.getString("panelHeight", null),
            editorPreferences.getBoolean("focusOnTools", false)))
    }
    val editingFocus = panelHeight == EditorPanelHeight.FULL
    fun setPanelHeight(h: EditorPanelHeight) {
        panelHeight = h
        editorPreferences.edit().putString("panelHeight", h.name).apply()
    }
    var previewLayout by rememberSaveable {
        val legacyLayout = if (editorPreferences.getBoolean("portraitPreview", true))
            ExportLayout.PORTRAIT else ExportLayout.SQUARE
        val restored = runCatching {
            ExportLayout.valueOf(editorPreferences.getString("previewLayout", "") ?: "")
        }.getOrDefault(legacyLayout)
        mutableStateOf(restored)
    }
    var selectedLayerKey by rememberSaveable { mutableStateOf("SPECTRUM") }
    var pendingFlash by remember { mutableStateOf(0f) }
    var selectedBeatRoute by rememberSaveable {
        mutableStateOf(BeatSyncOutputRoute.SPEAKER)
    }
    // 578: follow the real output (Bluetooth / wired / speaker) and apply the
    // calibration saved for it. A manual tap still works until the device changes.
    val detectedRoute by rememberAudioOutputRoute()
    LaunchedEffect(detectedRoute) {
        selectedBeatRoute = detectedRoute
        val stored = BeatSyncCalibrationStore.offset(context, detectedRoute)
        if (stored != settings.beatSyncOffsetMs) onSettingsChange(settings.copy(beatSyncOffsetMs = stored))
    }
    val elementImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            settings.composition.elements.firstOrNull { it.key == selectedLayerKey }
                ?.let { element ->
                    onSettingsChange(settings.copy(composition =
                        settings.composition.withElement(element.copy(imageUri = uri.toString()))))
                }
        }
    }
    var showExport by remember { mutableStateOf(false) }
    var showDisplayMenu by remember { mutableStateOf(false) }
    val inspectorScroll = rememberScrollState()
    LaunchedEffect(selectedTab) { inspectorScroll.scrollTo(0) }
    LaunchedEffect(Unit) {
        if (selectedTab == 2 || selectedTab == 3) selectedTab = 6
    }
    LaunchedEffect(settings.scene, selectedTab) {
        if (settings.scene == StudioScene.LYRICS && selectedTab != 6) selectedTab = 6
    }
    // E2: remember this project's layout as soon as it changes. Never project data, and
    // never written for a project that is not in the library (projectId null).
    LaunchedEffect(selectedTab, advancedMode, panelHeight, projectId) {
        if (projectId.isNullOrBlank()) return@LaunchedEffect
        val raw = editorPreferences.getString("layouts", null)
        val next = EditorLayoutMemory.write(raw, projectId,
            EditorLayout(selectedTab, advancedMode, panelHeight))
        if (next != raw) editorPreferences.edit().putString("layouts", next).apply()
    }
    // A successful save should not remain displayed after a further edit.
    LaunchedEffect(settings) { savedMessage = "" }

    // Export uses a dedicated screen, not a small modal over the editing controls.
    BackHandler(enabled=showExport && !exportStatus.running) {
        showExport=false
        onDismissExport()
    }
    // O gesto/botão voltar do sistema sai do editor como o botão do cabeçalho
    // (salvando o projeto); na prévia em tela cheia, primeiro sai da tela cheia.
    BackHandler(enabled = !showExport) {
        if (fullscreen) fullscreen = false else onBack()
    }
    if(showExport) {
        EternoExportScreen(durationMs=durationMs,settings=settings,
            beatSyncReady=beatSyncStatus.phase==BeatSyncPhase.READY,
            status=exportStatus,
            onDismiss={showExport=false;onDismissExport()},
            onCancel=onCancelExport,onExport=onExport,
            musicName=musicName,
            exportedUri=exportedUri,
            onBatchExport=onBatchExport,
            onMomentsExport=onMomentsExport,
            dropWindow={ clip -> beatSync.dropWindowMs(durationMs, clip) },
            quickPreview=musicUri?.takeIf { beatSync.hasTimeline() }?.let { music ->
                { opts, progress -> QuickPreview.render(context, music, settings, beatSync, opts, progress) } },
            thumbnail=if (settings.isCoverStage) { uri, opts ->
                CoverThumbnail.render(context, uri, settings, beatSync, opts, positionMs, musicName) } else null,
            thumbnailName=CoverThumbnail.fileName(settings, musicName))
        return
    }

    if (fullscreen) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            StudioPreview(modifier = Modifier.fillMaxSize(), levelsFlow = levelsFlow, settings = trialSettings ?: settings,
                beatSync = beatSync, suspendPreview = exportStatus.running, loopMs = trialLoop, safeZone = safeZone)
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Tela cheia", color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                        fontFamily = com.eterno.visualizer.ui.theme.EternoFonts.Display)
                    Text("Prévia sem controles", color = Secondary, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { fullscreen = false },
                    border = BorderStroke(1.dp, Line)) {
                    Text("Fechar prévia", color = TextColor, fontSize = 12.sp)
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().background(Ink).padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(58.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                TextButton(
                    onClick = onBack,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    androidx.compose.material3.Icon(com.eterno.visualizer.ui.theme.EternoIcons.Back,
                        contentDescription = "Voltar", tint = TextColor, modifier = Modifier.size(24.dp))
                }
                // Redesign: the project is the title; the brand stays on Início.
                Column(Modifier.weight(1f)) {
                    Text(projectName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextColor,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val kind = if (settings.scene == StudioScene.LYRICS) "Lyrics" else "Spectrum"
                    Text(if (durationMs > 0L) kind + " · " + StudioTransportLogic.clock(durationMs) else kind,
                        fontSize = 11.sp, color = Secondary)
                }
                StudioHeaderAction(
                    if (savedMessage == "Visual salvo neste aparelho.") "Salvo" else "Salvar",
                    highlighted = false,
                    icon = if (savedMessage == "Visual salvo neste aparelho.") com.eterno.visualizer.ui.theme.EternoIcons.Check
                        else com.eterno.visualizer.ui.theme.EternoIcons.Save
                ) {
                    val ok = onSave()
                    if (ok) editorHaptics.confirm() else editorHaptics.reject()
                    savedMessage = if (ok) "Visual salvo neste aparelho."
                        else "Não foi possível salvar."
                }
                StudioHeaderAction("Exportar", highlighted = true,
                    icon = com.eterno.visualizer.ui.theme.EternoIcons.Share) { showExport = true }
                Box {
                    TextButton(onClick = { showDisplayMenu = true }) {
                        androidx.compose.material3.Icon(com.eterno.visualizer.ui.theme.EternoIcons.More,
                            contentDescription = "Mais opções", tint = TextColor)
                    }
                    DropdownMenu(expanded = showDisplayMenu,
                        onDismissRequest = { showDisplayMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (advancedMode) "Modo Simples" else "Modo Avançado") },
                            onClick = {
                                advancedMode = !advancedMode
                                editorPreferences.edit().putBoolean("advanced",advancedMode).apply()
                                showDisplayMenu = false
                            })
                        DropdownMenuItem(
                            text = { Text(if (editingFocus) "Dar espaço à prévia"
                                          else "Dar espaço às ferramentas") },
                            onClick = {
                                setPanelHeight(if (editingFocus) EditorPanelHeight.MEDIUM else EditorPanelHeight.FULL)
                                showDisplayMenu = false
                            })
                        DropdownMenuItem(text = { Text("Prévia em tela cheia") },
                            onClick = { fullscreen = true; showDisplayMenu = false })
                        DropdownMenuItem(text = { Text("Camadas clássicas") },
                            onClick = { selectedTab = 4; showDisplayMenu = false })
                        HorizontalDivider()
                        listOf("Vertical · 9:16" to ExportLayout.PORTRAIT,
                            "Quadrado · 1:1" to ExportLayout.SQUARE,
                            "Horizontal · 16:9" to ExportLayout.LANDSCAPE).forEach { (name,layout) ->
                            DropdownMenuItem(
                                text = { Text(if (previewLayout == layout) "✓ $name" else name) },
                                onClick = {
                                    previewLayout = layout
                                    editorPreferences.edit().putString("previewLayout",layout.name).apply()
                                    showDisplayMenu = false
                                })
                        }
                    }
                }
            }
            if (savedMessage == "Não foi possível salvar.") {
                Text(savedMessage, color = EternoColors.Error, fontSize = 11.sp)
            }

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(panelHeight.previewWeight),
                contentAlignment = Alignment.Center
            ) {
                // Match the actual vertical export canvas rather than squeezing it into 1:1.
                val ratio = when (previewLayout) {
                    ExportLayout.PORTRAIT -> 9f / 16f
                    ExportLayout.SQUARE -> 1f
                    ExportLayout.LANDSCAPE -> 16f / 9f
                }
                val previewWidth = maxWidth.coerceAtMost(maxHeight * ratio)
                val previewHeight = previewWidth / ratio
                val showStatus = StudioPreviewPresentation.showStatus(
                    editingFocus, previewWidth.value, previewHeight.value
                )
                val showFullscreen = StudioPreviewPresentation.showFullscreenShortcut(
                    editingFocus, previewWidth.value, previewHeight.value
                )
                Box(
                    modifier = Modifier.width(previewWidth).height(previewHeight)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Panel)
                        .border(
                            BorderStroke(1.dp, Line.copy(alpha = .65f)),
                            RoundedCornerShape(20.dp)
                        )
                ) {
                    StudioPreview(
                        modifier = Modifier.fillMaxSize(), levelsFlow = levelsFlow,
                        settings = trialSettings ?: settings, beatSync = beatSync,
                        suspendPreview = exportStatus.running, loopMs = trialLoop, safeZone = safeZone
                    )
                    // In Tools focus, no metadata or buttons cover the tiny 9:16 preview.
                    // Fullscreen stays available in the editor's permanent toolbar.
                    if (showStatus || showFullscreen) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            // Engine badge is developer info: only in advanced mode.
                            if (showStatus && advancedMode) {
                                Surface(
                                    color = EternoColors.Overlay,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                        Text("Ao vivo", color = EternoColors.Live,
                                            fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        Text(if (settings.gpuPreviewEnabled || settings.scene == StudioScene.LYRICS) "GPU 3.0" else "CANVAS",
                                            color = Secondary, fontSize = 8.sp)
                                    }
                                }
                            } else Spacer(Modifier.width(1.dp))
                            if (showFullscreen) {
                                Surface(
                                    modifier = Modifier.clickable { fullscreen = true },
                                    color = EternoColors.Overlay,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, Line)
                                ) {
                                    Text("⛶", modifier = Modifier.padding(
                                        horizontal = 10.dp, vertical = 6.dp
                                    ), color = TextColor, fontSize = 16.sp)
                                }
                            }
                        }
                    }
                }
            }

            val overview = remember(beatSyncStatus.phase, beatSyncStatus.detail, settings.kickEdits, beatSync.timelineVersion) { beatSync.overview() }
            StudioTransportDock(
                musicName = musicName, positionMs = positionMs, durationMs = durationMs,
                isPlaying = isPlaying, onPickAudio = onPickAudio,
                onPlayPause = onPlayPause, onSeekTo = onSeekTo, overview = overview,
                keyTimesMs = remember(settings.automation) { Automation.allKeyTimes(settings.automation) }
            )
            Spacer(Modifier.height(6.dp))
            PanelHandle(panelHeight, ::setPanelHeight)
                        Column(
                modifier = Modifier.fillMaxWidth()
                    .then(if (panelHeight == EditorPanelHeight.COMPACT)
                        Modifier.height(EditorPanelHeight.COMPACT_DP.dp)
                        else Modifier.weight(panelHeight.panelWeight))
                    .background(Panel)
                    // E2: with the keyboard open the panel shrinks instead of hiding the
                    // numeric/HEX field behind it (the app targets 35, so the window is not resized).
                    .imePadding()
                    .verticalScroll(inspectorScroll)
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        StudioTitle("Geometria", "Escolha como a música toma forma")
                        StudioLabel("CENAS PROCEDURAIS · GPU")
                        StudioScene.values().filter {
                            it == StudioScene.CLASSIC || it == StudioScene.AURA ||
                                it == StudioScene.FELINE || it == StudioScene.PHONK_PULSE ||
                                it == StudioScene.FELINE_REBORN || it == StudioScene.CYBER_REACTOR ||
                                it == StudioScene.COVER_STAGE ||
                                it == StudioScene.REFERENCE || it == settings.scene
                        }.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { scene ->
                                    ChoiceTile(
                                        modifier = Modifier.weight(1f),
                                        label = when(scene) {
                                            StudioScene.CLASSIC -> "Original"
                                            StudioScene.CHROME_PULSE -> "Chrome Pulse"
                                            StudioScene.FLAME_REACTOR -> "Flame Reactor"
                                            StudioScene.TIDAL_FLOW -> "Tidal Flow"
                                            StudioScene.AURORA_DREAM -> "Aurora Dream"
                                            StudioScene.PRISM_ORB -> "Prism Orb"
                                            StudioScene.AURA -> "Aura ♾"
                                            StudioScene.CRIMSON -> "Crimson legado"
                                            StudioScene.REFERENCE -> "Avee · Reference"
                                            StudioScene.FELINE -> "Feline"
                                            StudioScene.FELINE_REBORN -> "Feline Reborn"
                                            StudioScene.CYBER_REACTOR -> "Cyber Reactor"
                                            StudioScene.GENERATIVE_WORLD -> "Mundos Generativos (legado)"
                                            StudioScene.COVER_STAGE -> "Capa · YouTube"
                                            StudioScene.PHONK_PULSE -> "Phonk Pulse"
                                            StudioScene.LYRICS -> "Lyrics"
                                        },
                                        subtitle = when(scene) {
                                            StudioScene.CLASSIC -> "Espectro clássico"
                                            StudioScene.CHROME_PULSE -> "Metal líquido"
                                            StudioScene.FLAME_REACTOR -> "Fogo orgânico"
                                            StudioScene.TIDAL_FLOW -> "Água luminosa"
                                            StudioScene.AURORA_DREAM -> "Luzes boreais"
                                            StudioScene.PRISM_ORB -> "Esfera prismática"
                                            StudioScene.AURA -> "Signature · núcleo orgânico"
                                            StudioScene.CRIMSON -> "Projeto legado 5.4.8"
                                            StudioScene.REFERENCE -> "Seis anéis e curvas do .viz"
                                            StudioScene.FELINE -> "Orelhas, chuva e fumaça"
                                            StudioScene.FELINE_REBORN -> "Espectro radial, raios e grão"
                                            StudioScene.CYBER_REACTOR -> "Anel duplo, núcleo 3D e raios"
                                            StudioScene.GENERATIVE_WORLD -> "SDF 3D, lente e plasma 4 bandas"
                                            StudioScene.COVER_STAGE -> "Capa nítida sobre ela mesma desfocada"
                                            StudioScene.PHONK_PULSE -> "Espectro líquido e impacto"
                                            StudioScene.LYRICS -> "Letra animada"
                                        },
                                        selected = settings.scene == scene,
                                        onClick = {
                                            if (scene == StudioScene.CLASSIC) {
                                                onSettingsChange(StudioPreset.NIGHTDRIVE.curatedFor(settings))
                                            } else {
                                                val preset = StudioPreset.values().firstOrNull {
                                                    it.apply().scene == scene
                                                }
                                                if (preset != null) onSettingsChange(preset.curatedFor(settings))
                                            }
                                        }
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        StudioSwitch("Auto-preset por música",
                            "Ao carregar uma faixa num projeto, escolhe o template pela análise " +
                                "(energia, graves, kicks e drops)",
                            settings.autoPresetOnImport) {
                            onSettingsChange(settings.copy(autoPresetOnImport = it))
                        }
                        if (settings.scene == StudioScene.CRIMSON || settings.scene == StudioScene.AURA ||
                            settings.scene == StudioScene.REFERENCE || settings.scene == StudioScene.FELINE ||
                            settings.scene == StudioScene.PHONK_PULSE ||
                            settings.scene == StudioScene.FELINE_REBORN) {
                            StudioLabel("TAMANHO DO NÚCLEO")
                            StudioSlider("Tamanho do visual", settings.radius, .22f..0.70f,
                                "${(settings.radius / .39f * 100).roundToInt()}%") {
                                onSettingsChange(settings.copy(radius = it))
                            }
                            Hint("O espectro orgânico usa as 64 bandas do Aura. " +
                                "Os ajustes de tamanho, camadas e cor atuam sobre a cena GPU.")
                            if (settings.scene == StudioScene.FELINE_REBORN) {
                                StudioLabel("ESPECTRO REBORN")
                                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RebornShape.values().forEach { shape ->
                                        com.eterno.visualizer.ui.components.EternoChip(
                                            shape.label, settings.rebornShape == shape,
                                            { onSettingsChange(settings.copy(rebornShape = shape)) })
                                    }
                                }
                                StudioSwitch("Linha de pico",
                                    "Segura o topo das bandas por um instante antes de descer",
                                    settings.rebornPeakHold) {
                                    onSettingsChange(settings.copy(rebornPeakHold = it))
                                }
                                StudioSwitch("Colapso no drop",
                                    "O espectro recolhe no drop e volta com o impacto",
                                    settings.rebornDropCollapse) {
                                    onSettingsChange(settings.copy(rebornDropCollapse = it))
                                }
                                StudioLabel("FUNDO REBORN")
                                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RebornBackground.values().forEach { bg ->
                                        com.eterno.visualizer.ui.components.EternoChip(
                                            bg.label, settings.rebornBackground == bg,
                                            { onSettingsChange(settings.copy(rebornBackground = bg)) })
                                    }
                                }
                                StudioSwitch("Reflexo no chão",
                                    "Espelha o visual abaixo do núcleo, como piso molhado",
                                    settings.rebornFloorReflection) {
                                    onSettingsChange(settings.copy(rebornFloorReflection = it))
                                }
                                StudioSlider("Câmera dolly", settings.rebornDolly, 0f..1f,
                                    if (settings.rebornDolly <= 0f) "Desligada"
                                    else percent(settings.rebornDolly)) {
                                    onSettingsChange(settings.copy(rebornDolly = it))
                                }
                                StudioLabel("PALETA REBORN")
                                Hint("Contraste põe um quarto stop de cor nos picos; a deriva gira a " +
                                    "matiz devagar. Com os dois em zero, a paleta aprovada fica igual.")
                                RebornAccent.values().toList().chunked(3).forEach { row ->
                                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { accent ->
                                            com.eterno.visualizer.ui.components.EternoChip(
                                                accent.label, settings.rebornAccent == accent,
                                                { onSettingsChange(settings.copy(rebornAccent = accent)) })
                                        }
                                    }
                                }
                                StudioSlider("Contraste da paleta", settings.rebornAccentMix, 0f..1f,
                                    if (settings.rebornAccentMix <= 0f) "Desligado"
                                    else percent(settings.rebornAccentMix)) {
                                    onSettingsChange(settings.copy(rebornAccentMix = it))
                                }
                                StudioSlider("Deriva de matiz", settings.rebornHueDrift, 0f..1f,
                                    if (settings.rebornHueDrift <= 0f) "Desligada"
                                    else percent(settings.rebornHueDrift)) {
                                    onSettingsChange(settings.copy(rebornHueDrift = it))
                                }
                                StudioLabel("SEQUÊNCIA REBORN")
                                Hint("A cada N segundos a cena troca forma, fundo e cor de " +
                                    "contraste, como um corte de edição. A primeira cena é a sua.")
                                StudioSwitch("Sequência de cenas",
                                    "Cortes determinísticos no tempo da música, iguais na prévia e no MP4",
                                    settings.rebornSequence) {
                                    onSettingsChange(settings.copy(rebornSequence = it))
                                }
                                StudioSlider("Duração de cada cena", settings.rebornSequenceSeconds,
                                    3f..24f, "${settings.rebornSequenceSeconds.roundToInt()} s") {
                                    onSettingsChange(settings.copy(rebornSequenceSeconds = it))
                                }
                            }
                            if (settings.scene == StudioScene.CRIMSON || settings.scene == StudioScene.FELINE ||
                                settings.scene == StudioScene.PHONK_PULSE ||
                                settings.scene == StudioScene.FELINE_REBORN ||
                                settings.scene == StudioScene.REFERENCE) {
                                TextButton(onClick = { selectedTab = 6 }) {
                                    Text("Editar componentes na aba Personalizar")
                                }
                            }
                        } else {
                        StudioLabel("ESPECTRO")
                        SpectrumStyle.values().toList().chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { style ->
                                    ChoiceTile(
                                        modifier = Modifier.weight(1f),
                                        label = style.label,
                                        subtitle = style.subtitle,
                                        selected = settings.style == style,
                                        onClick = { onSettingsChange(settings.copy(style = style)) }
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        StudioSlider("Elementos", settings.barCount.toFloat(), 16f..192f,
                            "${settings.barCount}") {
                            onSettingsChange(settings.copy(barCount = ((it / 8f).roundToInt() * 8).coerceIn(16, 192)))
                        }
                        if (advancedMode) {
                            StudioSlider("Espessura", settings.thickness, .15f..1f,
                                percent(settings.thickness)) {
                                onSettingsChange(settings.copy(thickness = it))
                            }
                        }
                        if (advancedMode && settings.style != SpectrumStyle.LINEAR && settings.style != SpectrumStyle.MIRROR) {
                            StudioSlider("Raio", settings.radius, .22f..0.70f,
                                percent(settings.radius)) {
                                onSettingsChange(settings.copy(radius = it))
                            }
                        }
                        }
                    }
                    1 -> {
                        StudioTitle("Resposta sonora", "Ajuste o comportamento da energia")
                        KickEditorCard(bridge = beatSync, ready = beatSyncStatus.phase == BeatSyncPhase.READY,
                            positionMs = positionMs, durationMs = durationMs, editsRaw = settings.kickEdits,
                            onEdits = { onSettingsChange(settings.copy(kickEdits = it)) }, onSeekTo = onSeekTo)
                        StudioSlider("Sensibilidade", settings.sensitivity, .25f..2.5f,
                            "${(settings.sensitivity * 100f).roundToInt()}%") {
                            onSettingsChange(settings.copy(sensitivity = it))
                        }
                        StudioSlider("Força dos graves", settings.bassStrength, 0f..1f,
                            percent(settings.bassStrength)) {
                            onSettingsChange(settings.copy(bassStrength = it))
                        }
                        if (advancedMode) {
                            StudioSlider("Ataque", settings.attack, 0f..1f, percent(settings.attack)) {
                                onSettingsChange(settings.copy(attack = it))
                            }
                            StudioSlider("Decaimento", settings.release, 0f..1f,
                                percent(settings.release)) {
                                onSettingsChange(settings.copy(release = it))
                            }
                            StudioSlider("Movimento mínimo", settings.floorLevel, 0f..1f,
                                percent(settings.floorLevel)) {
                                onSettingsChange(settings.copy(floorLevel = it))
                            }
                        }
                        Spacer(Modifier.height(13.dp))
                        StudioLabel("RITMO E SINCRONIZAÇÃO")
                        // 1.16.0: no switch: the analysis is always used when ready (prévia = MP4).
                        Text("Os impactos vêm da análise da música, na prévia e no MP4. Enquanto ela " +
                            "não fica pronta, a prévia usa o analisador ao vivo.",
                            color = Secondary, fontSize = 11.sp)
                        Text(
                            when (beatSyncStatus.phase) {
                                BeatSyncPhase.IDLE -> "BeatSync: selecione uma música"
                                BeatSyncPhase.ANALYZING -> "Analisando música... ${beatSyncStatus.progress}%"
                                BeatSyncPhase.READY -> "✓ ${beatSyncStatus.detail}"
                                BeatSyncPhase.FALLBACK -> "⚠ ${beatSyncStatus.detail}"
                            },
                            color = if (beatSyncStatus.phase == BeatSyncPhase.READY) EternoColors.Success else Secondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        StudioSlider("Detecção de kick", settings.beatSyncSensitivity, .5f..2f,
                            "${(settings.beatSyncSensitivity * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(beatSyncSensitivity = it))
                        }
                        StudioSlider("Impacto do kick", settings.beatSyncImpact, 0f..1.6f,
                            "${(settings.beatSyncImpact * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(beatSyncImpact = it))
                        }
                        StudioSlider("Punch do espectro", settings.spectrumPunch, 0f..2.5f,
                            "${(settings.spectrumPunch * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(spectrumPunch = it))
                        }
                        StudioLabel(stringResource(R.string.studio_output_route))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BeatSyncOutputRoute.values().forEach { route ->
                                StudioTab(stringResource(route.labelRes),
                                    selectedBeatRoute == route) {
                                    selectedBeatRoute = route
                                    val stored = BeatSyncCalibrationStore.offset(context,route)
                                    onSettingsChange(settings.copy(beatSyncOffsetMs=stored))
                                }
                            }
                        }
                        Hint("Detectado agora: " + stringResource(detectedRoute.labelRes) +
                            ". A saída muda sozinha quando você conecta ou desconecta um fone.")
                        Hint(stringResource(R.string.studio_output_route_hint))
                        StudioSlider("Ajuste de sincronia", settings.beatSyncOffsetMs.toFloat(), -250f..350f,
                            "${if (settings.beatSyncOffsetMs > 0) "+" else ""}${settings.beatSyncOffsetMs} ms") {
                            val adjusted=BeatSyncCalibrationStore.normalized(it.roundToInt())
                            BeatSyncCalibrationStore.save(context,selectedBeatRoute,adjusted)
                            onSettingsChange(settings.copy(beatSyncOffsetMs=adjusted))
                        }
                        TapCalibrationCard(bridge = beatSync,
                            ready = beatSyncStatus.phase == BeatSyncPhase.READY,
                            isPlaying = isPlaying, route = selectedBeatRoute,
                            routeLabel = stringResource(selectedBeatRoute.labelRes), trackKey = musicUri,
                            currentMs = settings.beatSyncOffsetMs, onPlay = onPlayPause) { measured ->
                            val adjusted = BeatSyncCalibrationStore.normalized(measured)
                            BeatSyncCalibrationStore.save(context, selectedBeatRoute, adjusted)
                            onSettingsChange(settings.copy(beatSyncOffsetMs = adjusted))
                        }
                        StudioSwitch("Travar na grade",
                            "Kicks quase no tempo encaixam na batida, como uma máquina. Viradas e golpes fora do tempo ficam onde estão. Vale na prévia e no vídeo.",
                            settings.beatGridLock) { onSettingsChange(settings.copy(beatGridLock = it)) }
                        if (advancedMode) {
                            StudioSlider("Filtro de falsos kicks", settings.beatSyncStrictness, 0f..1f,
                                percent(settings.beatSyncStrictness)) {
                                onSettingsChange(settings.copy(beatSyncStrictness = it))
                            }
                            Hint("Maior rigor = menos falsos disparos. Offset positivo atrasa a imagem; negativo antecipa. No GPU, as barras e a câmera usam o tempo musical do BeatSync quando o PCM está pronto.")
                        } else Hint("Se o shake disparar sem kick, aumente o rigor no modo Avançado.")
                    }
                    2 -> {
                        StudioTitle("Efeitos", "Movimento e profundidade, sob seu controle")
                        if (settings.scene == StudioScene.FELINE_REBORN) {
                                    StudioLabel("EFEITOS REBORN")
                                    StudioSlider("Distorção vítrea", settings.rebornDistortion, 0f..1f,
                                        if (settings.rebornDistortion <= 0f) "Desligada"
                                        else percent(settings.rebornDistortion)) {
                                        onSettingsChange(settings.copy(rebornDistortion = it))
                                    }
                                    StudioSlider("Glitch", settings.rebornGlitch, 0f..1f,
                                        if (settings.rebornGlitch <= 0f) "Desligado"
                                        else percent(settings.rebornGlitch)) {
                                        onSettingsChange(settings.copy(rebornGlitch = it))
                                    }
                                    StudioSlider("Brasas", settings.rebornEmbers, 0f..1f,
                                        if (settings.rebornEmbers <= 0f) "Desligadas"
                                        else percent(settings.rebornEmbers)) {
                                        onSettingsChange(settings.copy(rebornEmbers = it))
                                    }
                                    Hint("Cada efeito numa camada só: o espelho e o VHS mexem só no fundo " +
                                        "(o spectrum fica limpo) e a luz passa só sobre a logo e o nome.")
                                    StudioSlider("Espelho no fundo (caleidoscópio)", settings.rebornMirror, 0f..1f,
                                        if (settings.rebornMirror <= 0f) "Desligado"
                                        else percent(settings.rebornMirror)) {
                                        onSettingsChange(settings.copy(rebornMirror = it))
                                    }
                                    StudioSlider("Luz varrendo na logo e no nome", settings.rebornSweep, 0f..1f,
                                        if (settings.rebornSweep <= 0f) "Desligada"
                                        else percent(settings.rebornSweep)) {
                                        onSettingsChange(settings.copy(rebornSweep = it))
                                    }
                                    StudioSlider("VHS no fundo", settings.rebornScan, 0f..1f,
                                        if (settings.rebornScan <= 0f) "Desligadas"
                                        else percent(settings.rebornScan)) {
                                        onSettingsChange(settings.copy(rebornScan = it))
                                    }
                        }
                        StudioLabel("CÂMERA · FELINE E PHONK PULSE")
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CameraShakePreset.values().forEach { preset ->
                                StudioTab(preset.label, settings.cameraPreset == preset) {
                                    onSettingsChange(settings.copy(cameraPreset = preset))
                                }
                            }
                        }
                        Hint(settings.cameraPreset.subtitle)
                        StudioSlider("Flash no beat", settings.beatFlash, 0f..1f,
                            if (settings.beatFlash <= 0f) "desligado" else percent(settings.beatFlash)) { v ->
                            if (v > 0f && settings.beatFlash <= 0f &&
                                !editorPreferences.getBoolean("flashWarningAccepted", false)) {
                                pendingFlash = v
                            } else onSettingsChange(settings.copy(beatFlash = v))
                        }
                        Hint("Só kicks médios/fortes piscam, no máximo 3 vezes por segundo e nunca em branco total.")
                        if (pendingFlash > 0f) {
                            androidx.compose.material3.AlertDialog(
                                onDismissRequest = { pendingFlash = 0f },
                                title = { Text("Aviso de fotossensibilidade") },
                                text = { Text("O flash no beat produz luz piscando. Pode causar desconforto e, " +
                                    "em pessoas com epilepsia fotossensível, crises. O app limita a 3 flashes " +
                                    "por segundo e a intensidade máxima, mas use com cuidado e avise quem for assistir.") },
                                confirmButton = {
                                    androidx.compose.material3.TextButton(onClick = {
                                        editorPreferences.edit().putBoolean("flashWarningAccepted", true).apply()
                                        onSettingsChange(settings.copy(beatFlash = pendingFlash))
                                        pendingFlash = 0f
                                    }) { Text("Entendi, ativar") }
                                },
                                dismissButton = {
                                    androidx.compose.material3.TextButton(onClick = { pendingFlash = 0f }) { Text("Cancelar") }
                                })
                        }
                        StudioLabel("SHAKE PRO · GPU")
                        StudioSlider("Intensidade do shake", settings.shakeStrength, 0f..5f,
                            "${(settings.shakeStrength * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(shakeStrength = it))
                        }
                        ShakeMode.values().forEach { mode ->
                            StudioSwitch(mode.label, mode.subtitle, settings.shakeMode == mode) { checked ->
                                if (checked) onSettingsChange(settings.copy(shakeMode = mode))
                            }
                        }
                        if (advancedMode) {
                            StudioSlider("Frequência do shake", settings.shakeFrequency, 2f..20f,
                                "${settings.shakeFrequency.roundToInt()} Hz") {
                                onSettingsChange(settings.copy(shakeFrequency = it))
                            }
                            StudioSlider("Duração do impacto", settings.shakeDecayMs, 40f..400f,
                                "${settings.shakeDecayMs.roundToInt()} ms") {
                                onSettingsChange(settings.copy(shakeDecayMs = it))
                            }
                            StudioSlider("Giro de câmera", settings.shakeRotation, 0f..1f,
                                percent(settings.shakeRotation)) {
                                onSettingsChange(settings.copy(shakeRotation = it))
                            }
                        }
                        Hint("O novo shake reinicia sua fase em cada kick detectado. Impacto e Terremoto movem a composição inteira; o Clássico só movimenta o espectro.")
                        StudioSlider("Zoom no grave", settings.zoomStrength, 0f..1f,
                            percent(settings.zoomStrength)) {
                            onSettingsChange(settings.copy(zoomStrength = it))
                        }
                        StudioSlider("Glow", settings.glowStrength, 0f..1f,
                            percent(settings.glowStrength)) {
                            onSettingsChange(settings.copy(glowStrength = it))
                        }
                        if (advancedMode) {
                            StudioSlider("Rastro", settings.trailStrength, 0f..1f,
                                percent(settings.trailStrength)) {
                                onSettingsChange(settings.copy(trailStrength = it))
                            }
                            StudioSlider("Separação RGB", settings.chromaticStrength, 0f..1f,
                                percent(settings.chromaticStrength)) {
                                onSettingsChange(settings.copy(chromaticStrength = it))
                            }
                            StudioLabel("MATERIAIS E SIMULAÇÃO")
                            StudioSlider("Movimento do material", settings.sceneSpeed, .2f..2.5f,
                                "${(settings.sceneSpeed * 100).roundToInt()}%") {
                                onSettingsChange(settings.copy(sceneSpeed = it))
                            }
                            StudioSlider("Fluidez / deformação", settings.fluidStrength, 0f..1.5f,
                                "${(settings.fluidStrength * 100).roundToInt()}%") {
                                onSettingsChange(settings.copy(fluidStrength = it))
                            }
                        }
                        StudioSlider("Flash no beat", settings.flashStrength, 0f..1f,
                            percent(settings.flashStrength)) {
                            onSettingsChange(settings.copy(flashStrength = it))
                        }
                        if (advancedMode) {
                            StudioSlider("Vinheta", settings.vignetteStrength, 0f..1f,
                                percent(settings.vignetteStrength)) {
                                onSettingsChange(settings.copy(vignetteStrength = it))
                            }
                        }
                        StudioSwitch("Partículas", "Pontos em movimento no fundo",
                            settings.particlesEnabled) {
                            onSettingsChange(settings.copy(particlesEnabled = it))
                        }
                        if (settings.particlesEnabled) {
                            StudioSlider("Quantidade", settings.particleCount.toFloat(), 0f..96f,
                                "${settings.particleCount}") {
                                onSettingsChange(settings.copy(particleCount = it.roundToInt()))
                            }
                        }
                        Hint("Glow e rastro são aproximações leves, sem desfoque gaussiano. O flash vem desligado por padrão.")
                    }
                    3 -> {
                        StudioTitle("Estética", "Sua identidade visual, sem comprometer a fluidez")
                        StudioLabel("TIPO DE COLORIZAÇÃO")
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StudioTab("Paletas", settings.colorMode == StudioColorMode.PRESET) {
                                onSettingsChange(settings.copy(colorMode = StudioColorMode.PRESET))
                            }
                            StudioTab("Cor sólida", settings.colorMode == StudioColorMode.SOLID) {
                                onSettingsChange(settings.copy(
                                    colorMode = StudioColorMode.SOLID,
                                    customColorMiddle = StudioHex.encode(settings.artPalette().middle)
                                ))
                            }
                            StudioTab("Gradiente", settings.colorMode == StudioColorMode.GRADIENT) {
                                val current = settings.artPalette()
                                onSettingsChange(settings.copy(
                                    colorMode = StudioColorMode.GRADIENT,
                                    customColorTop = StudioHex.encode(current.top),
                                    customColorMiddle = StudioHex.encode(current.middle),
                                    customColorBottom = StudioHex.encode(current.bottom)
                                ))
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        val art = settings.artPalette()
                        Box(
                            Modifier.fillMaxWidth().height(48.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(Brush.horizontalGradient(
                                    listOf(art.top, art.middle, art.bottom)))
                        )
                        Text("PRÉVIA DA PALETA ATIVA",
                            color = Secondary, fontSize = 10.sp,
                            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
                        if (settings.colorMode == StudioColorMode.PRESET) {
                            StudioLabel("PALETAS CURADAS")
                            SpectrumPalette.values().toList().chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEach { palette ->
                                        Surface(
                                            modifier = Modifier.weight(1f).clickable {
                                                onSettingsChange(settings.copy(
                                                    palette = palette,
                                                    colorMode = StudioColorMode.PRESET
                                                ))
                                            },
                                            shape = RoundedCornerShape(13.dp),
                                            color = if (settings.palette == palette)
                                                EternoColors.Selected else EternoColors.Card,
                                            border = BorderStroke(1.dp,
                                                if (settings.palette == palette) Accent else Line)
                                        ) {
                                            Column(Modifier.padding(12.dp)) {
                                                Box(
                                                    Modifier.fillMaxWidth().height(27.dp)
                                                        .clip(RoundedCornerShape(7.dp))
                                                        .background(Brush.horizontalGradient(
                                                            listOf(palette.top, palette.middle, palette.bottom)))
                                                )
                                                Spacer(Modifier.height(8.dp))
                                                Text(palette.label, color = TextColor, fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        } else {
                            StudioLabel(if (settings.colorMode == StudioColorMode.SOLID)
                                "COR ÚNICA · HEX" else "TRÊS PONTOS DE COR · HEX")
                            if (settings.colorMode == StudioColorMode.GRADIENT) {
                                StudioHexField("Início", settings.customColorTop) {
                                    onSettingsChange(settings.copy(customColorTop = it))
                                }
                            }
                            StudioHexField(if (settings.colorMode == StudioColorMode.SOLID)
                                "Cor" else "Centro", settings.customColorMiddle) {
                                onSettingsChange(settings.copy(customColorMiddle = it))
                            }
                            if (settings.colorMode == StudioColorMode.GRADIENT) {
                                StudioHexField("Final", settings.customColorBottom) {
                                    onSettingsChange(settings.copy(customColorBottom = it))
                                }
                            }
                            Hint("Use códigos #RRGGBB (exemplo: #B5A1FF). " +
                                "A cor muda na prévia e na exportação. " +
                                "As alterações válidas são salvas com o projeto.")
                        }
                    }
                    4 -> {
                        StudioTitle("Camadas", "Selecione acima; edite somente a camada escolhida")
                        if (!settings.gpuPreviewEnabled) {
                            Hint("Ative o motor GPU em Projeto para visualizar camadas e efeitos adicionais.")
                        }
                        if (advancedMode) {
                            StudioLabel("LINHA DO TEMPO · KEYFRAMES")
                            StudioTab(if (isPlaying) "⏸ Pausar música" else "▶ Reproduzir música", false) {
                                onPlayPause()
                            }
                            Spacer(Modifier.height(8.dp))
                            val safeDuration = durationMs.coerceAtLeast(1000L)
                            StudioSlider("Posição", positionMs.toFloat().coerceIn(0f,safeDuration.toFloat()),
                                0f..safeDuration.toFloat(), "${positionMs/1000}s / ${safeDuration/1000}s") {
                                onSeekTo(it.toLong())
                            }
                            Hint("Mova a música para o instante desejado, ajuste a camada e toque em 'Marcar quadro'. "+
                                "Os quadros intermediários são interpolados automaticamente.")
                        }
                        StudioLabel("COMPOSIÇÃO · DE BAIXO PARA CIMA")
                        val project = settings.composition
                        val keys = listOf("BACKGROUND") + project.orderedVisualKeys() + "CAMERA"
                        keys.forEachIndexed { orderIndex, key ->
                            val effect = project.effects.firstOrNull { it.key == key }
                            val element = project.elements.firstOrNull { it.key == key }
                            val core = if (effect == null && element == null)
                                runCatching { LayerId.valueOf(key) }.getOrNull() else null
                            if (core != null || effect != null || element != null) {
                                val layer = element?.config ?: effect?.config ?: project.layer(core!!)
                                fun commitLayer(updated: LayerConfig) {
                                    val changed = when {
                                        element != null -> project.withElement(element.copy(config = updated))
                                        effect != null -> project.withEffect(effect.copy(config = updated))
                                        else -> project.withLayer(updated)
                                    }
                                    onSettingsChange(settings.copy(composition = changed))
                                }
                                CompactLayerRow(
                                    order = orderIndex + 1,
                                    title = element?.name ?: effect?.name ?: core!!.label,
                                    layer = layer,
                                    selected = selectedLayerKey == key,
                                    onSelect = { selectedLayerKey = key },
                                    onToggle = { visible -> commitLayer(layer.copy(visible = visible)) },
                                    onLock = { commitLayer(layer.copy(locked = !layer.locked)) }
                                )
                            }
                        }
                        if (advancedMode) {
                            StudioLabel("INSPETOR · CAMADA SELECIONADA")
                            val key = if (keys.contains(selectedLayerKey)) selectedLayerKey else "SPECTRUM"
                            val effect = project.effects.firstOrNull { it.key == key }
                            val element = project.elements.firstOrNull { it.key == key }
                            val core = if (effect == null && element == null)
                                runCatching { LayerId.valueOf(key) }.getOrNull() else null
                            if (core != null || effect != null || element != null) {
                                val layer = element?.config ?: effect?.config ?: project.layer(core!!)
                                val order = project.orderedVisualKeys()
                                val movable = key != "BACKGROUND" && key != "CAMERA" && !layer.locked
                                StudioLayerCard(
                                    title = element?.name ?: effect?.name ?: core!!.label,
                                    subtitle = element?.kind?.description ?:
                                        effect?.kind?.description ?: core!!.description,
                                    layer = layer, selected = true, advanced = true,
                                    movable = movable,
                                    canMoveDown = movable && order.indexOf(key) > 0,
                                    canMoveUp = movable && order.indexOf(key) in 0 until order.lastIndex,
                                    removable = (effect != null || element != null) && !layer.locked,
                                    positionMs = positionMs,
                                    onSelect = {},
                                    onChange = { updated ->
                                        val changed = when {
                                            element != null -> project.withElement(
                                                element.copy(config = updated))
                                            effect != null -> project.withEffect(
                                                effect.copy(config = updated))
                                            else -> project.withLayer(updated)
                                        }
                                        onSettingsChange(settings.copy(composition = changed))
                                    },
                                    onMove = { delta -> onSettingsChange(
                                        settings.copy(composition = project.shift(key, delta))) },
                                    onRemove = {
                                        val updated = if (element != null) project.removeElement(key)
                                            else project.removeEffect(key)
                                        onSettingsChange(settings.copy(composition = updated))
                                        selectedLayerKey = "SPECTRUM"
                                    },
                                    onJump = onSeekTo
                                )
                                if (element?.kind == NativeElementKind.TEXT) {
                                    OutlinedTextField(
                                        value = element.content,
                                        onValueChange = { value ->
                                            onSettingsChange(settings.copy(composition =
                                                project.withElement(element.copy(content = value.take(100)))))
                                        },
                                        label = { Text(stringResource(R.string.studio_element_text)) },
                                        singleLine = true, modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (element?.kind == NativeElementKind.IMAGE) {
                                    OutlinedButton(
                                        onClick = { elementImagePicker.launch(arrayOf("image/*")) }
                                    ) {
                                        Text(stringResource(R.string.studio_element_pick_image))
                                    }
                                    if (element.imageUri.isNotBlank())
                                        TextButton(onClick = {
                                            onSettingsChange(settings.copy(composition =
                                                project.withElement(element.copy(imageUri = ""))))
                                        }) { Text(stringResource(R.string.studio_element_clear_image)) }
                                }
                                if (element?.kind == NativeElementKind.FOV)
                                    Hint(stringResource(R.string.studio_element_fov_note))
                                if (element?.kind == NativeElementKind.AUDIOPROVIDER ||
                                    element?.kind == NativeElementKind.COMPOSITION ||
                                    element?.kind == NativeElementKind.DUMMYELEMENT)
                                    Hint(stringResource(R.string.studio_element_structure_note))
                            }
                        }
                        if (advancedMode) {
                            StudioLabel(stringResource(R.string.studio_add_native_elements))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NativeElementKind.values().forEach { kind ->
                                    StudioTab("+ ${kind.displayName}", false) {
                                        val updated = project.addElement(kind)
                                        onSettingsChange(settings.copy(composition = updated))
                                        selectedLayerKey = updated.elements.lastOrNull()?.key ?: selectedLayerKey
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            StudioLabel(stringResource(R.string.studio_add_gpu_effects))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                EffectKind.values().forEach { kind ->
                                    StudioTab("+ ${kind.label}", false) {
                                        val updated = project.addEffect(kind)
                                        onSettingsChange(settings.copy(composition = updated))
                                        selectedLayerKey = updated.effects.lastOrNull()?.key ?: selectedLayerKey
                                    }
                                }
                            }
                            Hint("Cenário e câmera ficam nas extremidades por serem passes especiais. " +
                                "As camadas visuais podem ser reordenadas; no Chrome Pulse, o anel interno ainda é parte do material do fundo.")
                        } else {
                            Hint("Toque em uma camada para selecioná-la. Ative Avançado para ajustar transformações, " +
                                "adicionar efeitos e animar por keyframes.")
                        }
                    }
                    7 -> {
                        StudioSwitch("Correção de transparência (.viz)",
                            "Camadas 'Alpha' não escurecem a cada composição. Desligue para comparar com o Avee.",
                            settings.vizAlphaFix) { checked ->
                            onSettingsChange(settings.copy(vizAlphaFix = checked))
                        }
                        StudioSwitch("Ocultar cortina preta inicial (.viz)",
                            "Evita que overlays pretos de introdução cubram o início do vídeo. Desligue para manter original.",
                            settings.vizSkipIntroCurtain) { checked ->
                            onSettingsChange(settings.copy(vizSkipIntroCurtain = checked))
                        }
                        AveeCompositionsPanel(
                            graph = sceneGraph,
                            isLoading = sceneGraphLoading,
                            error = sceneGraphError,
                            isSaving = sceneGraphSaving,
                            nativePreviewEnabled = settings.nativeVizPreviewEnabled,
                            selectedPreviewComposition = settings.nativeVizPreviewComposition,
                            debugMode = settings.nativeVizDebugMode,
                            scenePath = settings.referenceScenePath,
                            onDebugModeChange = { mode ->
                                onSettingsChange(settings.copy(nativeVizDebugMode = mode))
                            },
                            onPreviewCompositionChange = { index ->
                                onSettingsChange(settings.copy(nativeVizPreviewComposition = index))
                            },
                            onNativePreviewChange = { enabled ->
                                onSettingsChange(settings.copy(nativeVizPreviewEnabled = enabled))
                            },
                            onImport = { vizPicker.launch(arrayOf("*/*")) },
                            onEdit = { compIndex, elementIndex, propertyPath, replacement ->
                                if (!sceneGraphSaving) {
                                    sceneGraphSaving = true
                                    editorScope.launch {
                                        val result = runCatching {
                                            withContext(Dispatchers.IO) {
                                                AveeSceneEditStore.edit(context.applicationContext,
                                                    settings.referenceScenePath,
                                                    settings.referenceSceneEditsPath,
                                                    compIndex, elementIndex,
                                                    propertyPath, replacement)
                                            }
                                        }
                                        result.onSuccess { newPath ->
                                            sceneGraphError = ""
                                            onSettingsChange(settings.copy(
                                                referenceSceneEditsPath = newPath))
                                        }.onFailure { error ->
                                            sceneGraphError = error.message
                                                ?: "Não foi possível editar a propriedade."
                                        }
                                        sceneGraphSaving = false
                                    }
                                }
                            }
                        )
                        if (importMessage.isNotBlank()) {
                            Text(importMessage,color=Accent,fontSize=11.sp)
                        }
                    }
                    6 -> {
                        historyTick.let { }
                        if (showStyles) {
                            StudioStylesDialog(settings, onApply = { styled ->
                                history.checkpoint(settings); historyTick++
                                onSettingsChange(styled)
                            }, onDismiss = { showStyles = false })
                        }
                        // Block 9: the Cover Stage edits its lyrics with the same Lyrics Studio panel.
                        if (settings.isCoverStage) CoverEditorSwitch(coverLyricsMode, settings.lyrics.enabled) { coverLyricsMode = it }
                        if (settings.scene == StudioScene.LYRICS || (settings.isCoverStage && coverLyricsMode)) LyricsStudioPanel(
                            settings = trialSettings ?: settings, timeMs = positionMs, songMs = durationMs,
                            beatGridUs = { beatSync.beatGridUs() }, onSeekTo = onSeekTo,
                            advanced = advancedMode,
                            onAdvancedChange = { adv ->
                                advancedMode = adv
                                editorPreferences.edit().putBoolean("advanced", adv).apply()
                            },
                            canUndo = history.canUndo && trialSettings == null,
                            canRedo = history.canRedo && trialSettings == null,
                            onUndo = { history.undo(settings)?.let { historyTick++; onSettingsChange(it) } },
                            onRedo = { history.redo(settings)?.let { historyTick++; onSettingsChange(it) } },
                            onSettingsChange = { changed ->
                                // L2.2: while trying, edits go to the temporary copy only.
                                if (trialSettings != null) trialSettings = changed
                                else {
                                    history.record(settings, System.currentTimeMillis()); historyTick++
                                    onSettingsChange(changed)
                                }
                            },
                            trying = trialSettings != null,
                            canTry = LyricsTrial.loopFor(settings.lyrics, positionMs) != null,
                            onTryStart = {
                                trialLoop = LyricsTrial.loopFor(settings.lyrics, positionMs)
                                if (trialLoop != null) trialSettings = settings
                            },
                            onTryApply = {
                                trialSettings?.let { trial ->
                                    // Over the cover, a trial only ever changes the lyrics.
                                    val tried = if (settings.isCoverStage) settings.copy(lyrics = trial.lyrics) else trial
                                    if (tried != settings) { history.checkpoint(settings); historyTick++; onSettingsChange(tried) }
                                }
                                trialSettings = null; trialLoop = null
                            },
                            onTryDiscard = { trialSettings = null; trialLoop = null },
                            songName = musicName,
                            safeZone = safeZone,
                            onSafeZone = { z -> safeZone = z; editorPreferences.edit().putString("safeZone", z.name).apply() },
                            overlay = settings.isCoverStage,
                        ) else EternoPersonalizationPanel(
                            safeZone = safeZone,
                            onSafeZone = { z -> safeZone = z; editorPreferences.edit().putString("safeZone", z.name).apply() },
                            previewPortrait = previewLayout == ExportLayout.PORTRAIT,
                            timeMs = positionMs,
                            songMs = durationMs,
                            beatGridUs = { beatSync.beatGridUs() },
                            onSeekTo = onSeekTo,
                            musicName = musicName,
                            settings = settings,
                            advanced = advancedMode,
                            onSettingsChange = { changed ->
                                history.record(settings, System.currentTimeMillis()); historyTick++
                                onSettingsChange(changed)
                            },
                            canUndo = history.canUndo,
                            canRedo = history.canRedo,
                            onUndo = { history.undo(settings)?.let { historyTick++; onSettingsChange(it) } },
                            onRedo = { history.redo(settings)?.let { historyTick++; onSettingsChange(it) } },
                            onStyles = { showStyles = true },
                            onAdvancedChange = { adv ->
                                advancedMode = adv
                                editorPreferences.edit().putBoolean("advanced", adv).apply()
                            },
                            onPickLogo = {
                                crimsonLogoPicker.launch(arrayOf(
                                    "image/png", "image/jpeg", "image/webp"
                                ))
                            },
                            onImportViz = { vizPicker.launch(arrayOf("*/*")) },
                            onPickNameArt = {
                                nameArtPicker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
                            },
                            onPickBackground = {
                                backgroundPicker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
                            }
                        )
                        if (importMessage.isNotEmpty()) {
                            Text(importMessage, fontSize = 12.sp,
                                color = if (importMessage.startsWith("Importação não"))
                                    EternoColors.Error else Accent)
                        }
                    }
                    5 -> {
                        StudioTitle("Projeto", "Salvar, desempenho e ajustes de renderização.")
                        StudioLabel("ÁREA DE TRABALHO")
                        Hint("Cores, identidade, imagens e efeitos ficam em Personalizar. " +
                            "Os templates estão em Criar. Aqui permanecem somente as " +
                            "preferências técnicas e as opções do projeto.")
                        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            OutlinedButton(onClick = { selectedTab = 6 }) {
                                Text("Personalizar", fontSize = 12.sp)
                            }
                            OutlinedButton(onClick = { selectedTab = 0 }) {
                                Text("Explorar bases", fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        if (advancedMode) {
                        StudioLabel("GPU LAB — EXPERIMENTAL")
                        StudioSwitch(
                            "Motor gráfico GPU",
                            "Prévia com OpenGL ES 3.0, shaders e bloom em duas passagens. Desative para voltar ao Canvas 4.1.",
                            settings.gpuPreviewEnabled
                        ) { onSettingsChange(settings.copy(gpuPreviewEnabled = it)) }
                        StudioSwitch(
                            "Mostrar diagnóstico",
                            "FPS, intervalo real entre quadros (p50/p95), travadas, memória e tempo de CPU.",
                            settings.showPerformanceHud
                        ) { onSettingsChange(settings.copy(showPerformanceHud = it)) }
                        OutlinedButton(onClick = {
                            if (!settings.showPerformanceHud)
                                onSettingsChange(settings.copy(showPerformanceHud = true))
                            EffectCostMeter.requested = true
                        }) { Text("Medir custo de cada efeito (3 s)") }
                        Hint("Feline e Phonk Pulse: mede bars, brilho, fundo, composição, FX do Reborn e câmera, e mostra no diagnóstico. É uma estimativa; durante a medição a prévia fica um pouco mais lenta. O FX em 0,0 ms significa que ele não está rodando (distorção, glitch e brasas desligados).")
                        Hint("BeatSync sincroniza barras, graves, kicks e câmera offline no GPU. No modo Canvas, algumas respostas ainda são aproximadas. Para exportar MP4, toque no ícone ↥ no topo do Studio.")
                        Spacer(Modifier.height(14.dp))
                        StudioLabel("RENDERIZAÇÃO")
                        RenderQuality.values().forEach { option ->
                            StudioSwitch(option.label,
                                when (option) {
                                    RenderQuality.ECO -> "30 FPS · até 64 elementos · efeitos simplificados"
                                    RenderQuality.BALANCED -> "30 FPS · até 112 elementos · FX completos"
                                    RenderQuality.HIGH -> "Até 60 FPS · até 192 elementos · FX completos"
                                },
                                settings.quality == option
                            ) { checked ->
                                if (checked) onSettingsChange(settings.copy(quality = option))
                            }
                        }
                        Hint("Se o app engasgar, use Equilibrado ou Econômico. A quantidade de elementos escolhida fica salva; o limite afeta apenas a prévia no perfil selecionado.")
                        }
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                savedMessage = if (onSave()) "Visual salvo neste aparelho."
                                    else "Não foi possível salvar."
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)
                        ) {
                            Text("Salvar meu visual", color = Ink, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onSettingsChange(VisualizerSettings())
                                savedMessage = "Configurações restauradas. Salve para manter."
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, Line)
                        ) {
                            Text("Restaurar padrão", color = Secondary)
                        }
                        if (savedMessage.isNotEmpty()) {
                            Text(savedMessage, modifier = Modifier.padding(top = 8.dp),
                                color = Accent, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(6.dp))
                        Hint("Os projetos são organizados no Creative Workspace. Salvar também atualiza a biblioteca. Para exportar em MP4, toque em ↥ no canto superior direito.")
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            // Lyrics projects have one editor (the Lyrics Studio); the spectrum tabs stay hidden.
            if (settings.scene != StudioScene.LYRICS) NavigationBar(
                modifier = Modifier.fillMaxWidth().height(70.dp),
                containerColor = EternoColors.Surface,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets(0,0,0,0)
            ) {
                listOf(
                    Triple(0,"Criar",EternoTabIcon.CREATE),
                    Triple(6,"Personalizar",EternoTabIcon.CUSTOMIZE),
                    Triple(1,"Áudio",EternoTabIcon.AUDIO),
                    Triple(7,"Composições",EternoTabIcon.LAYERS),
                    Triple(5,"Projeto",EternoTabIcon.PROJECT)
                ).forEach { (tab,name,symbol) ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { EternoStudioIcon(symbol,
                            if (selectedTab==tab) Accent else Secondary) },
                        label = { Text(name,fontSize=9.sp,maxLines=1) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Ink,
                            selectedTextColor = Accent, 
                            indicatorColor = Accent,
                            unselectedIconColor = Secondary,
                            unselectedTextColor = Secondary
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactLayerRow(
    order: Int, title: String, layer: LayerConfig, selected: Boolean,
    onSelect: () -> Unit, onToggle: (Boolean) -> Unit, onLock: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(bottom = 5.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) EternoColors.Selected else EternoColors.Card,
        border = BorderStroke(1.dp, if (selected) Accent else Line)
    ) {
        Row(Modifier.fillMaxWidth().height(48.dp).padding(start = 12.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("${order.toString().padStart(2, '0')}", color = Secondary, fontSize = 10.sp)
            Spacer(Modifier.width(12.dp))
            Text(title, modifier = Modifier.weight(1f).clickable(onClick = onSelect),
                color = if (selected) Accent else TextColor, fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
            Text(if (selected) "EDITANDO" else "Selecionar",
                color = Secondary, fontSize = 9.sp,
                modifier = Modifier.clickable(onClick = onSelect).padding(horizontal = 5.dp))
            TextButton(onClick = onLock) {
                Text(if (layer.locked) "Destravar" else "Travar",
                    color = if (layer.locked) Accent else Secondary, fontSize = 10.sp)
            }
            Switch(checked = layer.visible, onCheckedChange = onToggle,
                colors = com.eterno.visualizer.ui.components.eternoSwitchColors())
        }
    }
}

@Composable
private fun StudioLayerCard(
    title: String,
    subtitle: String,
    layer: LayerConfig,
    selected: Boolean,
    advanced: Boolean,
    movable: Boolean,
    canMoveDown: Boolean,
    canMoveUp: Boolean,
    removable: Boolean,
    positionMs: Long,
    onSelect: () -> Unit,
    onChange: (LayerConfig) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onJump: (Long) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected && advanced) EternoColors.Selected else EternoColors.Card)
        .padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { onSelect() }) {
                Text(title, color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = Secondary, fontSize = 10.sp)
            }
            TextButton(onClick = { onChange(layer.copy(locked = !layer.locked)) }) {
                Text(if (layer.locked) "Destravar" else "Travar", color = if (layer.locked) Accent else Secondary, fontSize = 11.sp)
            }
            Switch(checked = layer.visible, onCheckedChange = { onChange(layer.copy(visible = it)) },
                colors = com.eterno.visualizer.ui.components.eternoSwitchColors())
        }
        if (advanced && selected && !layer.locked) {
            Spacer(Modifier.height(8.dp))
            if (movable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onMove(-1) }, enabled = canMoveDown) { Text("↓ Abaixo", color = Accent) }
                    TextButton(onClick = { onMove(1) }, enabled = canMoveUp) { Text("↑ Acima", color = Accent) }
                    if (removable) TextButton(onClick = onRemove) { Text("Excluir", color = EternoColors.Error) }
                }
            }
            StudioLabel("REAGIR À MÚSICA")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AudioRoute.values().forEach { route ->
                    StudioTab(route.label, layer.audioRoute == route) {
                        onChange(layer.copy(audioRoute = route))
                    }
                }
            }
            StudioSlider("Reatividade", layer.reactivity, 0f..2f,
                "${(layer.reactivity * 100).roundToInt()}%") { onChange(layer.copy(reactivity = it)) }
            val isKeyframe = layer.keyframes.any { kotlin.math.abs(it.timeMs-positionMs) <= 120L }
            val pose = if (isKeyframe) layer.poseAt(positionMs) else layer.basePose()
            fun editPose(transform: (LayerPose)->LayerPose) { onChange(layer.editPoseNear(positionMs,transform)) }
            StudioSlider("Opacidade", pose.opacity, 0f..1f, percent(pose.opacity)) { value ->
                editPose { it.copy(opacity = value) }
            }
            if (movable) {
                StudioLabel("TRANSFORMAÇÃO")
                StudioSlider("Horizontal", pose.x, -1f..1f, "${(pose.x*100).roundToInt()}%") { value ->
                    editPose { it.copy(x = value) }
                }
                StudioSlider("Vertical", pose.y, -1f..1f, "${(pose.y*100).roundToInt()}%") { value ->
                    editPose { it.copy(y = value) }
                }
                StudioSlider("Escala", pose.scale, .2f..3f, "${(pose.scale*100).roundToInt()}%") { value ->
                    editPose { it.copy(scale = value) }
                }
                StudioSlider("Rotação", pose.rotation, -180f..180f, "${pose.rotation.roundToInt()}°") { value ->
                    editPose { it.copy(rotation = value) }
                }
                StudioSlider("Máscara suave", layer.softMask, 0f..1f, percent(layer.softMask)) {
                    onChange(layer.copy(softMask = it))
                }
                StudioLabel("KEYFRAMES")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onChange(layer.keyframeAt(positionMs)) }) {
                        Text(if (isKeyframe) "Atualizar quadro" else "+ Marcar quadro", color = Accent)
                    }
                }
                if (layer.keyframes.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        layer.keyframes.forEach { key ->
                            TextButton(onClick = { onJump(key.timeMs) }) {
                                Text("${"%.2f".format(java.util.Locale.US,key.timeMs/1000.0)}s",
                                    color = if (kotlin.math.abs(key.timeMs-positionMs) <= 120L) Accent else TextColor)
                            }
                        }
                    }
                    if (isKeyframe) {
                        val found = layer.keyframes.firstOrNull { kotlin.math.abs(it.timeMs - positionMs) <= 120L }
                        if (found != null) TextButton(onClick = { onChange(layer.withoutKeyframe(found.timeMs)) }) {
                            Text("Remover quadro neste instante", color = EternoColors.Error)
                        }
                    }
                }
            }
        } else if (advanced) {
            Text("Toque para editar", color = Accent, fontSize = 10.sp,
                modifier = Modifier.clickable(onClick = onSelect).padding(top = 6.dp))
        }
    }
}

@Composable
private fun StudioHeaderAction(
    label: String,
    highlighted: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Surface(
        modifier = Modifier.height(40.dp)
            .then(if (highlighted) Modifier.background(com.eterno.visualizer.ui.components.EternoBrush.Signature, shape) else Modifier)
            .clip(shape).clickable(onClick = onClick),
        shape = shape,
        color = if (highlighted) Color.Transparent else EternoColors.Card,
        border = if (highlighted) null else BorderStroke(1.dp, Line)
    ) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                androidx.compose.material3.Icon(icon, contentDescription = null,
                    tint = if (highlighted) Ink else TextColor, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(label, color = if (highlighted) Ink else TextColor,
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
    }
}

/** Editor navigation lives outside the scrolling inspector to stay accessible. */
@Composable
private fun StudioToolTab(
    symbol: String, title: String, selected: Boolean, onClick: () -> Unit
) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { haptics.tick(); onClick() },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) EternoColors.Selected else EternoColors.Card,
        border = BorderStroke(1.dp, if (selected) com.eterno.visualizer.ui.components.EternoBrush.Signature else androidx.compose.ui.graphics.SolidColor(Line))
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Text(symbol, fontSize = 15.sp, color = if (selected) EternoColors.AccentSoft else Secondary)
            Text(title, fontSize = 12.sp,
                color = if (selected) EternoColors.AccentSoft else Secondary,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

/** Slim playback dock: music selection, pause and accurate seeking stay visible in all tool tabs. */
@Composable
private fun StudioTransportDock(
    musicName: String,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onPickAudio: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    overview: TimelineOverview? = null,
    keyTimesMs: List<Long> = emptyList()
) {
    // Seek only when the gesture ends: constant player.seekTo calls can stutter preview/audio.
    var draggedProgress by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(durationMs) { draggedProgress = null }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = EternoColors.Card,
        border = BorderStroke(1.dp, Line),
        shape = RoundedCornerShape(15.dp)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp)
                    .background(if (durationMs > 0) EternoColors.Success else Secondary,
                        RoundedCornerShape(5.dp)))
                Spacer(Modifier.width(9.dp))
                Text(musicName.ifBlank { "Nenhuma música selecionada" },
                    color = TextColor, fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    overflow = TextOverflow.Ellipsis, maxLines = 1,
                    modifier = Modifier.weight(1f))
                if (keyTimesMs.isNotEmpty() && durationMs > 0L) {
                    // Keyframes, part 2: jump to the next keyframe (wraps to the first).
                    TextButton(onClick = {
                        val next = keyTimesMs.firstOrNull { it > positionMs + Automation.SNAP_MS } ?: keyTimesMs.first()
                        onSeekTo(next)
                    }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("◆ PRÓXIMO", fontSize = 10.sp, color = Accent)
                    }
                }
                if (overview != null && durationMs > 0L) {
                    TextButton(onClick = {
                        overview.nextKick(StudioTransportLogic.progress(positionMs, durationMs))
                            ?.let { onSeekTo(StudioTransportLogic.seekMs(it, durationMs)) }
                    }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Text("PRÓXIMO KICK", fontSize = 10.sp, color = EternoColors.Live)
                    }
                }
                TextButton(onClick = onPickAudio, contentPadding = PaddingValues(0.dp)) {
                    Text("TROCAR", fontSize = 10.sp, color = Accent)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    modifier = Modifier.size(33.dp).clickable(enabled = durationMs > 0L,
                        onClick = onPlayPause),
                    shape = RoundedCornerShape(10.dp),
                    color = if (durationMs > 0L) Accent else Line
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(if (isPlaying) "Ⅱ" else "▶",
                            color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text(StudioTransportLogic.clock(positionMs), color = Secondary, fontSize = 10.sp)
                if (overview != null && durationMs > 0L) {
                    // Phase 3: waveform + detected kicks; tap or drag to seek.
                    TimelineStrip(overview, draggedProgress ?: StudioTransportLogic.progress(positionMs, durationMs),
                        keyFractions = keyTimesMs.map { (it.toFloat() / durationMs).coerceIn(0f, 1f) },
                        onDrag = { draggedProgress = it },
                        onRelease = {
                            draggedProgress?.let { onSeekTo(StudioTransportLogic.seekMs(it, durationMs)) }
                            draggedProgress = null
                        },
                        modifier = Modifier.weight(1f).height(38.dp))
                } else Slider(
                    value = draggedProgress ?: StudioTransportLogic.progress(positionMs, durationMs),
                    onValueChange = { draggedProgress = it },
                    onValueChangeFinished = {
                        draggedProgress?.let { onSeekTo(StudioTransportLogic.seekMs(it, durationMs)) }
                        draggedProgress = null
                    },
                    enabled = durationMs > 0L,
                    modifier = Modifier.weight(1f).height(30.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = Accent, activeTrackColor = Accent,
                        inactiveTrackColor = EternoColors.Track
                    )
                )
                Text(StudioTransportLogic.clock(durationMs), color = Secondary, fontSize = 10.sp)
            }
        }
    }
}

/** 551: drag the handle up/down between the three heights; a tap toggles compact/medium. */
@Composable
private fun PanelHandle(height: EditorPanelHeight, onHeightRaw: (EditorPanelHeight) -> Unit) {
    var drag by remember { mutableStateOf(0f) }
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    val onHeight = { h: EditorPanelHeight -> if (h != height) haptics.tick(); onHeightRaw(h) }
    Column(Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
        .background(Panel)
        .pointerInput(height) {
            detectVerticalDragGestures(
                onDragStart = { drag = 0f },
                onDragEnd = { onHeight(height.afterDrag(drag)); drag = 0f },
                onDragCancel = { drag = 0f },
                onVerticalDrag = { _, dy -> drag += dy })
        }
        .pointerInput(height) { detectTapGestures { onHeight(height.afterTap()) } }
        .semantics { contentDescription = "Altura do painel: " + height.label + ". Arraste para mudar." }
        .padding(top = 8.dp, bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(EternoColors.Track))
        Spacer(Modifier.height(5.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorPanelHeight.values().forEach { h ->
                Text(h.label.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                    color = if (h == height) Accent else Secondary)
            }
        }
    }
}

/** Energy bars, kick ticks (cyan = audio), played part in gold and the playhead. */
@Composable
private fun TimelineStrip(o: TimelineOverview, progress: Float, keyFractions: List<Float> = emptyList(),
                          onDrag: (Float) -> Unit, onRelease: () -> Unit, modifier: Modifier) {
    val gold = Accent; val dim = EternoColors.Track; val kick = EternoColors.Live; val head = TextColor
    Canvas(modifier
        .semantics { contentDescription = "Linha do tempo com os kicks; toque para ir ao ponto" }
        .pointerInput(o) {
            detectTapGestures { p -> onDrag((p.x / size.width).coerceIn(0f, 1f)); onRelease() }
        }
        .pointerInput(o) {
            detectHorizontalDragGestures(
                onDragEnd = onRelease, onDragCancel = onRelease,
                onHorizontalDrag = { change, _ -> onDrag((change.position.x / size.width).coerceIn(0f, 1f)) })
        }) {
        val n = o.levels.size
        val w = size.width; val h = size.height
        val bar = w / n
        val mid = h * .5f
        for (i in 0 until n) {
            val x = i * bar
            val amp = (.12f + .88f * o.levels[i]) * h * .40f
            val played = (i + .5f) / n <= progress
            drawRect(if (played) gold.copy(alpha = .85f) else dim,
                topLeft = Offset(x + bar * .15f, mid - amp), size = Size(bar * .7f, amp * 2f))
        }
        for (k in o.kickPositions.indices) {
            val x = o.kickPositions[k] * w
            val len = h * (.25f + .25f * o.kickStrengths[k])
            drawLine(kick.copy(alpha = .55f + .45f * o.kickStrengths[k]), Offset(x, 0f), Offset(x, len),
                strokeWidth = 1.5.dp.toPx())
        }
        // Etapa 1: keyframes as small violet diamonds along the bottom.
        val d = 3.5.dp.toPx()
        for (f in keyFractions) {
            val x = f * w; val y = h - d
            drawPath(androidx.compose.ui.graphics.Path().apply {
                moveTo(x, y - d); lineTo(x + d, y); lineTo(x, y + d); lineTo(x - d, y); close()
            }, gold)
        }
        val px = progress.coerceIn(0f, 1f) * w
        drawLine(head, Offset(px, 0f), Offset(px, h), strokeWidth = 2.dp.toPx())
    }
}

@Composable
private fun StudioTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    Surface(
        modifier = Modifier.clip(shape).then(if (selected) Modifier.background(com.eterno.visualizer.ui.components.EternoBrush.Signature, shape) else Modifier)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) Color.Transparent else Panel,
        border = if (selected) null else BorderStroke(1.dp, Line)
    ) {
        Text(label, modifier = Modifier.defaultMinSize(minHeight = EternoSpacing.TouchTarget)
            .padding(horizontal = 11.dp, vertical = 8.dp),
            color = if (selected) Ink else Secondary,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StudioHexField(label: String, colorHex: String, onApply: (String) -> Unit) {
    var draft by remember(colorHex) { mutableStateOf(colorHex) }
    val normalized = StudioHex.normalize(draft)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            Modifier.size(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(StudioHex.color(colorHex, Accent))
        )
        OutlinedTextField(
            value = draft,
            onValueChange = { typed ->
                if (typed.length <= 8) {
                    draft = typed
                    StudioHex.normalize(typed)?.let(onApply)
                }
            },
            label = { Text(label) },
            singleLine = true,
            isError = draft.isNotEmpty() && normalized == null,
            modifier = Modifier.weight(1f),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextColor, unfocusedTextColor = TextColor,
                focusedBorderColor = Accent, unfocusedBorderColor = Line,
                focusedLabelColor = Accent, unfocusedLabelColor = Secondary
            )
        )
    }
}

@Composable
private fun StudioTitle(title: String, detail: String) {
    Text(title, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(3.dp))
    Text(detail, color = Secondary, fontSize = 11.sp)
    Spacer(Modifier.height(15.dp))
}

@Composable
private fun StudioLabel(label: String) {
    // Design 2: section titles in sentence case and the text colour (amber is for selection/actions).
    Text(label.lowercase().replaceFirstChar { it.uppercase() }.replace("Vhs", "VHS").replace("Gpu", "GPU").replace("reborn", "Reborn"),
        color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun ChoiceTile(
    modifier: Modifier, label: String, subtitle: String,
    selected: Boolean, onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) EternoColors.Selected else EternoColors.Card,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) com.eterno.visualizer.ui.components.EternoBrush.Signature else androidx.compose.ui.graphics.SolidColor(Line))
    ) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 12.dp)) {
            Text(label, color = TextColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(subtitle, color = Secondary, fontSize = 10.sp, maxLines = 2,
                lineHeight = 13.sp)
        }
    }
}

@Composable
private fun StudioSlider(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>,
    number: String, onChange: (Float) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(number, color = Accent, fontSize = 12.sp)
    }
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange, valueRange = range,
        modifier = Modifier.fillMaxWidth().height(38.dp),
        colors = com.eterno.visualizer.ui.components.eternoSliderColors()
    )
}

@Composable
private fun StudioSwitch(
    title: String, description: String, checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(description, color = Secondary, fontSize = 10.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = com.eterno.visualizer.ui.components.eternoSwitchColors())
    }
}

@Composable
private fun Hint(message: String) {
    Spacer(Modifier.height(11.dp))
    Text(message, color = Secondary, fontSize = 11.sp, lineHeight = 16.sp)
}

private fun percent(value: Float): String = "${(value * 100f).roundToInt()}%"

@Composable
private fun StudioPreview(
    modifier: Modifier,
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    beatSync: BeatSyncBridge,
    suspendPreview: Boolean = false,
    loopMs: LongRange? = null,
    safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
) {
    Box(modifier) {
        StudioPreviewContent(Modifier.fillMaxSize(), levelsFlow, settings, beatSync, suspendPreview, loopMs)
        SafeZoneOverlay(safeZone, Modifier.matchParentSize())
    }
}

@Composable
private fun StudioPreviewContent(
    modifier: Modifier,
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    beatSync: BeatSyncBridge,
    suspendPreview: Boolean,
    loopMs: LongRange?,
) {
    val context = LocalContext.current
    val gl3Available = remember(context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        (manager?.deviceConfigurationInfo?.reqGlEsVersion ?: 0) >= 0x30000
    }
    // Lyrics projects only exist on the GPU renderer (the Canvas preview draws a spectrum).
    val lyrics = settings.scene == StudioScene.LYRICS
    if ((settings.gpuPreviewEnabled || lyrics) && gl3Available) {
        EternoGpuPreview(levelsFlow = levelsFlow, settings = settings, beatSync = beatSync,
            modifier = modifier, suspendPreview = suspendPreview, loopMs = loopMs)
    } else if (lyrics) {
        Box(modifier.background(androidx.compose.ui.graphics.Color.Black), contentAlignment = Alignment.Center) {
            Text("A prévia do Lyrics precisa de OpenGL ES 3.0, que este aparelho não oferece.",
                color = EternoColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(24.dp))
        }
    } else {
        AudioVisualizer(modifier = modifier, levelsFlow = levelsFlow, settings = settings)
    }
}

internal fun applyImportedVizSettings(
    current: VisualizerSettings,
    scenePath: String,
    logoUri: String,
    nameArtUri: String
): VisualizerSettings {
    val base = if (current.scene == StudioScene.REFERENCE) current
        else StudioPreset.AVEE_REFERENCE.curatedFor(current)
    return base.copy(
        referenceScenePath = scenePath,
        referenceSceneEditsPath = "",
        nativeVizPreviewEnabled = true,
        nativeVizPreviewComposition = 0,
        nativeVizDebugMode = 0,
        centerLogoUri = logoUri,
        profileNameImageUri = nameArtUri,
        centerTextEnabled = true,
        showTimecode = true
    )
}
