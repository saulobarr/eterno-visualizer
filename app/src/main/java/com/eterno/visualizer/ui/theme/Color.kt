package com.eterno.visualizer.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Item 541 — Eterno Design System, colour tokens.
 * Warm-copper accent over graphite surfaces. Preset/visual colours belong to
 * the visuals; every piece of editor chrome uses these tokens only
 * (see docs/DESIGN_SYSTEM.md). Restyling the app = changing values here.
 */
object EternoColors {
    // Surfaces, darkest to lightest
    val Background = Color(0xFF0C1012)
    val Surface = Color(0xFF151B1E)
    val Card = Color(0xFF1A2230)
    val Elevated = Color(0xFF1D262A)
    val Selected = Color(0xFF2A2440)
    val SuccessSurface = Color(0xFF123A30)
    val Overlay = Color(0xC3121724)
    val Scrim = Color(0xCC0A1013)
    // Lines
    val Divider = Color(0xFF304046)
    val Border = Color(0xFF2E3850)
    val Track = Color(0xFF374152)
    // Content
    val Accent = Color(0xFFE6B77B)
    val OnAccent = Color(0xFF171714)
    val Text = Color(0xFFEAF0EF)
    val Muted = Color(0xFFA0ADB1)
    // Status
    val Success = Color(0xFF8FD8BE)
    val Live = Color(0xFF7DE2DB)
    val Warning = Color(0xFFFFC978)
    val Caution = Color(0xFFFFC59C)
    val Error = Color(0xFFF4A89F)
}
