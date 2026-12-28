package com.eterno.visualizer

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState

internal class CoverPanelContext(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickImage: () -> Unit,
    val musicName: String,
    val onPickLogo: () -> Unit,
    val safeZone: SafeZones.Platform,
    val onSafeZone: (SafeZones.Platform) -> Unit,
    val portrait: Boolean,
    val context: Context,
    val hasKitState: MutableState<Boolean>,
    val c: CoverStageControls,
    val d: CoverStageControls,
    val haptics: com.eterno.visualizer.ui.theme.EternoHapticsHandle,
    val muted: androidx.compose.ui.graphics.Color,
    val set: (CoverStageControls) -> Unit
)

@Composable internal fun CoverPanelSectionA(ctx: CoverPanelContext) {}
@Composable internal fun CoverPanelSectionB(ctx: CoverPanelContext) {}
@Composable internal fun CoverPanelSectionC(ctx: CoverPanelContext) {}
