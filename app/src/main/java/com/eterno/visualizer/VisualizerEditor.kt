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

internal val Ink = EternoColors.Background
internal val EditorPanel = EternoColors.Surface
internal val Line = EternoColors.Divider
internal val Accent = EternoColors.Accent
internal val TextColor = EternoColors.Text
internal val Secondary = EternoColors.Muted

/**
 * Block 62 (1.62.0-editor-fix): everything the editor screen receives, in one
 * holder. The old VisualizerEditor took 24 parameters (two Long) and the
 * Compose compiler added a Composer plus four $changed masks; on the founder's
 * Redmi the Android verifier rejected that giant method's class at load time
 * (VerifyError), closing both studios instantly. One holder parameter keeps
 * the signature tiny and verifiable. See VisualizerEditorTabs.kt.
 */
internal class VisualizerEditorArgs(
    val levelsFlow: StateFlow<List<Float>>,
    val settings: VisualizerSettings,
    val musicName: String,
    val projectName: String,
    val onPickAudio: () -> Unit,
    val beatSync: BeatSyncBridge,
    val beatSyncStatus: BeatSyncStatus,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val onSeekTo: (Long) -> Unit,
    val onPlayPause: () -> Unit,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onBack: () -> Unit,
    val exportStatus: EternoExportStatus,
    val onExport: (EternoExportOptions) -> Unit,
    val onCancelExport: () -> Unit,
    val onDismissExport: () -> Unit,
    val onSave: () -> Boolean = { false },
    val exportedUri: android.net.Uri? = null,
    val onBatchExport: ((List<android.net.Uri>, android.net.Uri, EternoExportOptions) -> Unit)? = null,
    val onMomentsExport: ((Int, Long, android.net.Uri, EternoExportOptions) -> Unit)? = null,
    val musicUri: android.net.Uri? = null,
    /** E2: tab, mode and panel height come back with this project (null = old path). */
    val projectId: String? = null,
    val onReanalyzeKicks: () -> Unit = {}
)

@Composable
internal fun VisualizerEditor(args: VisualizerEditorArgs) {
    val levelsFlow = args.levelsFlow
    val settings = args.settings
    val musicName = args.musicName
    val projectName = args.projectName
    val onPickAudio = args.onPickAudio
    val beatSync = args.beatSync
    val beatSyncStatus = args.beatSyncStatus
    val durationMs = args.durationMs
    val positionMs = args.positionMs
    val isPlaying = args.isPlaying
    val onSeekTo = args.onSeekTo
    val onPlayPause = args.onPlayPause
    val onSettingsChange = args.onSettingsChange
    val onBack = args.onBack
    val exportStatus = args.exportStatus
    val onExport = args.onExport
    val onCancelExport = args.onCancelExport
    val onDismissExport = args.onDismissExport
    val onSave = args.onSave
    val exportedUri = args.exportedUri
    val onBatchExport = args.onBatchExport
    val onMomentsExport = args.onMomentsExport
    val musicUri = args.musicUri
    val projectId = args.projectId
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
    val selectedTabState = rememberSaveable { mutableIntStateOf(storedLayout?.tab ?: 0) }
    var selectedTab by selectedTabState
    val coverLyricsModeState = rememberSaveable { mutableStateOf(false) }
    var coverLyricsMode by coverLyricsModeState
    val importMessageState = remember { mutableStateOf("") }
    var importMessage by importMessageState
    val sceneGraphState = remember { mutableStateOf<AveeCompositionGraph?>(null) }
    var sceneGraph by sceneGraphState
    val sceneGraphLoadingState = remember { mutableStateOf(false) }
    var sceneGraphLoading by sceneGraphLoadingState
    val sceneGraphErrorState = remember { mutableStateOf("") }
    var sceneGraphError by sceneGraphErrorState
    val sceneGraphSavingState = remember { mutableStateOf(false) }
    var sceneGraphSaving by sceneGraphSavingState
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
    val trialSettingsState = remember { mutableStateOf<VisualizerSettings?>(null) }
    var trialSettings by trialSettingsState
    val trialLoopState = remember { mutableStateOf<LongRange?>(null) }
    var trialLoop by trialLoopState
    // Block 9 + 1.69.0: leaving a stage's lyrics editor ends a running "Experimentar" (it is lyrics-only).
    LaunchedEffect(coverLyricsMode, selectedTab, settings.supportsLyricsOverlay) {
        if (settings.supportsLyricsOverlay && (!coverLyricsMode || selectedTab != 6)) { trialSettings = null; trialLoop = null }
    }
    val editorHaptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    val savedMessageState = remember { mutableStateOf("") }
    var savedMessage by savedMessageState
    // Undo/redo and saved styles for Personalizar; survives switching editor tabs.
    val history = remember { SettingsHistory<VisualizerSettings>() }
    val historyTickState = remember { mutableIntStateOf(0) }
    var historyTick by historyTickState
    val showStylesState = remember { mutableStateOf(false) }
    var showStyles by showStylesState
    val advancedModeState = rememberSaveable {
        mutableStateOf(storedLayout?.advanced ?: editorPreferences.getBoolean("advanced", false))
    }
    var advancedMode by advancedModeState
    // L2.5: safe-zone guide over the preview (a viewing aid kept on this phone, never in the MP4).
    val safeZoneState = remember { mutableStateOf(SafeZones.Platform.restore(editorPreferences.getString("safeZone", null))) }
    var safeZone by safeZoneState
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
    val previewLayoutState = rememberSaveable {
        val legacyLayout = if (editorPreferences.getBoolean("portraitPreview", true))
            ExportLayout.PORTRAIT else ExportLayout.SQUARE
        val restored = runCatching {
            ExportLayout.valueOf(editorPreferences.getString("previewLayout", "") ?: "")
        }.getOrDefault(legacyLayout)
        mutableStateOf(restored)
    }
    var previewLayout by previewLayoutState
    val selectedLayerKeyState = rememberSaveable { mutableStateOf("SPECTRUM") }
    var selectedLayerKey by selectedLayerKeyState
    val pendingFlashState = remember { mutableStateOf(0f) }
    var pendingFlash by pendingFlashState
    val selectedBeatRouteState = rememberSaveable {
        mutableStateOf(BeatSyncOutputRoute.SPEAKER)
    }
    var selectedBeatRoute by selectedBeatRouteState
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
    val showDisplayMenuState = remember { mutableStateOf(false) }
    var showDisplayMenu by showDisplayMenuState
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
        EditorExportRoute(args, context) { showExport=false;onDismissExport() }
        return
    }
    if (fullscreen) {
        EditorFullscreenPreview(
            EditorPreviewContext(
                modifier = Modifier.fillMaxSize(),
                previewLayout = previewLayout,
                editingFocus = editingFocus,
                levelsFlow = levelsFlow,
                settings = trialSettings ?: settings,
                beatSync = beatSync,
                suspendPreview = exportStatus.running,
                loopMs = trialLoop,
                safeZone = safeZone,
                advancedMode = advancedMode,
                onFullscreen = { fullscreen = true }
            )
        ) { fullscreen = false }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().background(Ink).padding(horizontal = 16.dp)
        ) {
            EditorHeader(
                EditorHeaderContext(
                    projectName = projectName,
                    settings = settings,
                    durationMs = durationMs,
                    onBack = onBack,
                    savedMessageState = savedMessageState,
                    onSave = onSave,
                    editorHaptics = editorHaptics,
                    onExportClick = { showExport = true },
                    showDisplayMenuState = showDisplayMenuState,
                    advancedModeState = advancedModeState,
                    editorPreferences = editorPreferences,
                    editingFocus = editingFocus,
                    onPanelHeight = ::setPanelHeight,
                    onFullscreen = { fullscreen = true },
                    selectedTabState = selectedTabState,
                    previewLayoutState = previewLayoutState
                )
            )
            EditorPreviewBox(
                EditorPreviewContext(
                    modifier = Modifier.fillMaxWidth().weight(panelHeight.previewWeight),
                    previewLayout = previewLayout,
                    editingFocus = editingFocus,
                    levelsFlow = levelsFlow,
                    settings = trialSettings ?: settings,
                    beatSync = beatSync,
                    suspendPreview = exportStatus.running,
                    loopMs = trialLoop,
                    safeZone = safeZone,
                    advancedMode = advancedMode,
                    onFullscreen = { fullscreen = true }
                )
            )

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
                    .background(EditorPanel)
                    // E2: with the keyboard open the panel shrinks instead of hiding the
                    // numeric/HEX field behind it (the app targets 35, so the window is not resized).
                    .imePadding()
                    .verticalScroll(inspectorScroll)
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp)
            ) {
                // Block 62: tabs are separate composables (VisualizerEditorTabs.kt);
                // they share this screen's state through one context object.
                val tabContext = EditorTabContext(
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    selectedTabState = selectedTabState,
                    advancedModeState = advancedModeState,
                    beatSync = beatSync,
                    beatSyncStatus = beatSyncStatus,
                    onReanalyzeKicks = args.onReanalyzeKicks,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    onSeekTo = onSeekTo,
                    onPlayPause = onPlayPause,
                    context = context,
                    editorPreferences = editorPreferences,
                    selectedBeatRouteState = selectedBeatRouteState,
                    detectedRoute = detectedRoute,
                    musicUri = musicUri,
                    musicName = musicName,
                    pendingFlashState = pendingFlashState,
                    selectedLayerKeyState = selectedLayerKeyState,
                    onPickElementImage = { elementImagePicker.launch(arrayOf("image/*")) },
                    sceneGraphState = sceneGraphState,
                    sceneGraphLoadingState = sceneGraphLoadingState,
                    sceneGraphErrorState = sceneGraphErrorState,
                    sceneGraphSavingState = sceneGraphSavingState,
                    importMessageState = importMessageState,
                    editorScope = editorScope,
                    onImportViz = { vizPicker.launch(arrayOf("*/*")) },
                    history = history,
                    historyTickState = historyTickState,
                    showStylesState = showStylesState,
                    coverLyricsModeState = coverLyricsModeState,
                    trialSettingsState = trialSettingsState,
                    trialLoopState = trialLoopState,
                    safeZoneState = safeZoneState,
                    previewPortrait = previewLayout == ExportLayout.PORTRAIT,
                    onPickLogo = {
                        crimsonLogoPicker.launch(arrayOf(
                            "image/png", "image/jpeg", "image/webp"
                        ))
                    },
                    onPickNameArt = {
                        nameArtPicker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
                    },
                    onPickBackground = {
                        backgroundPicker.launch(arrayOf("image/png", "image/jpeg", "image/webp"))
                    },
                    savedMessageState = savedMessageState,
                    onSave = onSave
                )
                when (selectedTab) {
                    0 -> EditorCreateTab(tabContext)
                    1 -> EditorAudioTab(tabContext)
                    2 -> EditorEffectsTab(tabContext)
                    3 -> EditorStyleTab(tabContext)
                    4 -> EditorLayersTab(tabContext)
                    7 -> EditorCompositionsTab(tabContext)
                    6 -> EditorCustomizeTab(tabContext)
                    5 -> EditorProjectTab(tabContext)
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
internal fun CompactLayerRow(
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
internal fun StudioLayerCard(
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
internal fun StudioHeaderAction(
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
        .background(EditorPanel)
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
internal fun StudioTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(11.dp)
    Surface(
        modifier = Modifier.clip(shape).then(if (selected) Modifier.background(com.eterno.visualizer.ui.components.EternoBrush.Signature, shape) else Modifier)
            .clickable(onClick = onClick),
        shape = shape,
        color = if (selected) Color.Transparent else EditorPanel,
        border = if (selected) null else BorderStroke(1.dp, Line)
    ) {
        Text(label, modifier = Modifier.defaultMinSize(minHeight = EternoSpacing.TouchTarget)
            .padding(horizontal = 11.dp, vertical = 8.dp),
            color = if (selected) Ink else Secondary,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun StudioHexField(label: String, colorHex: String, onApply: (String) -> Unit) {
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
internal fun StudioTitle(title: String, detail: String) {
    Text(title, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(3.dp))
    Text(detail, color = Secondary, fontSize = 11.sp)
    Spacer(Modifier.height(15.dp))
}

@Composable
internal fun StudioLabel(label: String) {
    // Design 2: section titles in sentence case and the text colour (amber is for selection/actions).
    Text(label.lowercase().replaceFirstChar { it.uppercase() }.replace("Vhs", "VHS").replace("Gpu", "GPU").replace("reborn", "Reborn"),
        color = TextColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.height(10.dp))
}

@Composable
internal fun ChoiceTile(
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
internal fun StudioSlider(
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
internal fun StudioSwitch(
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
internal fun Hint(message: String) {
    Spacer(Modifier.height(11.dp))
    Text(message, color = Secondary, fontSize = 11.sp, lineHeight = 16.sp)
}

internal fun percent(value: Float): String = "${(value * 100f).roundToInt()}%"

@Composable
internal fun StudioPreview(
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
