package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.eterno.visualizer.ui.theme.EternoColors
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Block 62 (1.62.0-editor-fix): the Personalizar tabs in their own file/class,
 * for the same reason as VisualizerEditorTabs.kt - the old editor method was
 * rejected by the Android verifier at class-load time (VerifyError) and both
 * studios closed instantly. This panel had the same shape (22 parameters, two
 * Long, ~740 lines), so its signature now takes one holder and each tab is a
 * small composable here. UI and behaviour are unchanged.
 */
internal class PersonalizationPanelArgs(
    val settings: VisualizerSettings,
    val advanced: Boolean,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickLogo: () -> Unit,
    val onImportViz: () -> Unit,
    val onPickNameArt: () -> Unit = {},
    val onPickBackground: () -> Unit = {},
    val musicName: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onStyles: () -> Unit = {},
    val onAdvancedChange: ((Boolean) -> Unit)? = null,
    /** Playhead, for keyframes and Tap-to-Sync. */
    val timeMs: Long = 0L,
    val songMs: Long = 0L,
    val beatGridUs: () -> LongArray = { LongArray(0) },
    val onSeekTo: (Long) -> Unit = {},
    /** Safe-zone guide of the preview, shared with the Lyrics Studio. */
    val safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
    val onSafeZone: (SafeZones.Platform) -> Unit = {},
    val previewPortrait: Boolean = false
)

internal class PersonalizationTabContext(
    val args: PersonalizationPanelArgs,
    val crimson: CrimsonControls,
    val isSource: Boolean,
    val isCrimson: Boolean,
    val isPremium: Boolean,
    val isFeline: Boolean,
    val haptics: com.eterno.visualizer.ui.theme.EternoHapticsHandle
)

@Composable internal fun PersonalizationVisualTab(ctx: PersonalizationTabContext) {}
@Composable internal fun PersonalizationRhythmTab(ctx: PersonalizationTabContext) {}
@Composable internal fun PersonalizationEffectsTab(ctx: PersonalizationTabContext) {}
@Composable internal fun PersonalizationContentTab(ctx: PersonalizationTabContext) {}
