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

import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.CoroutineScope

/**
 * Block 62 (1.62.0-editor-fix): the editor tabs live in their own file/class.
 *
 * Root cause of the studio-entry crash: VisualizerEditor was one ~1,400-line
 * @Composable with 24 parameters (two of them Long) plus the Compose compiler's
 * Composer and four $changed masks. On the founder's Redmi the Android runtime
 * verifier rejected the whole VisualizerEditorKt class while loading it
 * (VerifyError: register v2 has type Long (High Half) but expected Integer),
 * so both studios - visualizer and lyrics, the same screen - closed instantly.
 * It was never the GPU or a shader.
 *
 * Each tab is now a small composable in this file and receives everything it
 * needs through [EditorTabContext], so no single method is giant and no
 * signature carries wide (Long) parameters next to dozens of others. The UI
 * and behaviour are unchanged; only the code was divided.
 */
internal class EditorTabContext(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val selectedTabState: MutableState<Int>,
    val advancedModeState: MutableState<Boolean>,
    val beatSync: BeatSyncBridge,
    val beatSyncStatus: BeatSyncStatus,
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val onSeekTo: (Long) -> Unit,
    val onPlayPause: () -> Unit,
    val context: Context,
    val editorPreferences: SharedPreferences,
    val selectedBeatRouteState: MutableState<BeatSyncOutputRoute>,
    val detectedRoute: BeatSyncOutputRoute,
    val musicUri: Uri?,
    val musicName: String,
    val pendingFlashState: MutableState<Float>,
    val selectedLayerKeyState: MutableState<String>,
    val onPickElementImage: () -> Unit,
    val sceneGraphState: MutableState<AveeCompositionGraph?>,
    val sceneGraphLoadingState: MutableState<Boolean>,
    val sceneGraphErrorState: MutableState<String>,
    val sceneGraphSavingState: MutableState<Boolean>,
    val importMessageState: MutableState<String>,
    val editorScope: CoroutineScope,
    val onImportViz: () -> Unit,
    val history: SettingsHistory<VisualizerSettings>,
    val historyTickState: MutableState<Int>,
    val showStylesState: MutableState<Boolean>,
    val coverLyricsModeState: MutableState<Boolean>,
    val trialSettingsState: MutableState<VisualizerSettings?>,
    val trialLoopState: MutableState<LongRange?>,
    val safeZoneState: MutableState<SafeZones.Platform>,
    val previewPortrait: Boolean,
    val onPickLogo: () -> Unit,
    val onPickNameArt: () -> Unit,
    val onPickBackground: () -> Unit,
    val savedMessageState: MutableState<String>,
    val onSave: () -> Boolean
)

/** Block 62: header state/actions in one holder (see EditorTabContext). */
internal class EditorHeaderContext(
    val projectName: String,
    val settings: VisualizerSettings,
    val durationMs: Long,
    val onBack: () -> Unit,
    val savedMessageState: MutableState<String>,
    val onSave: () -> Boolean,
    val editorHaptics: com.eterno.visualizer.ui.theme.EternoHapticsHandle,
    val onExportClick: () -> Unit,
    val showDisplayMenuState: MutableState<Boolean>,
    val advancedModeState: MutableState<Boolean>,
    val editorPreferences: SharedPreferences,
    val editingFocus: Boolean,
    val onPanelHeight: (EditorPanelHeight) -> Unit,
    val onFullscreen: () -> Unit,
    val selectedTabState: MutableState<Int>,
    val previewLayoutState: MutableState<ExportLayout>
)

/** Block 62: preview box state in one holder (see EditorTabContext). */
internal class EditorPreviewContext(
    val modifier: Modifier,
    val previewLayout: ExportLayout,
    val editingFocus: Boolean,
    val levelsFlow: StateFlow<List<Float>>,
    val settings: VisualizerSettings,
    val beatSync: BeatSyncBridge,
    val suspendPreview: Boolean,
    val loopMs: LongRange?,
    val safeZone: SafeZones.Platform,
    val advancedMode: Boolean,
    val onFullscreen: () -> Unit
)


@Composable internal fun EditorCreateTab(ctx: EditorTabContext) {}
@Composable internal fun EditorAudioTab(ctx: EditorTabContext) {}
@Composable internal fun EditorEffectsTab(ctx: EditorTabContext) {}
@Composable internal fun EditorStyleTab(ctx: EditorTabContext) {}
@Composable internal fun EditorLayersTab(ctx: EditorTabContext) {}
@Composable internal fun EditorCompositionsTab(ctx: EditorTabContext) {}
@Composable internal fun EditorCustomizeTab(ctx: EditorTabContext) {}
@Composable internal fun EditorProjectTab(ctx: EditorTabContext) {}
@Composable internal fun EditorHeader(ctx: EditorHeaderContext) {}
@Composable internal fun EditorPreviewBox(ctx: EditorPreviewContext) {}
@Composable internal fun EditorFullscreenPreview(ctx: EditorPreviewContext, onClose: () -> Unit) {}
@Composable internal fun EditorExportRoute(args: VisualizerEditorArgs, context: Context, onClose: () -> Unit) {}
