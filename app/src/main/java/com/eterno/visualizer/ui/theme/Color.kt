package com.eterno.visualizer.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Item 541 — Eterno Design System, colour tokens.
 * Redesign "Nocturne / Iris" (art direction approved by the founder, 15/11):
 * graphite and dark petrol surfaces, violet reserved for the ∞ brand and the
 * primary action, cyan only for audio/beat data. Gold is retired as the UI
 * colour. Template colours belong to the visuals, never to the chrome.
 * Restyling the app = changing values here (docs/DESIGN_SYSTEM.md).
 */
object EternoColors {
    // Surfaces, darkest to lightest
    val Background = Color(0xFF090C13)
    val Surface = Color(0xFF111722)
    val Card = Color(0xFF151C28)
    val Elevated = Color(0xFF1B2431)
    val Selected = Color(0xFF241F3D)
    val SuccessSurface = Color(0xFF10302C)
    val Overlay = Color(0xC30E1220)
    val Scrim = Color(0xCC070910)
    // Lines
    val Divider = Color(0xFF262F3D)
    val Border = Color(0xFF303949)
    val Track = Color(0xFF303949)
    // Brand and content
    val Accent = Color(0xFFAC94FF)       // ∞, selection, primary action
    val AccentSoft = Color(0xFFD2C7FF)   // focus, logo glow
    val OnAccent = Color(0xFF110D22)
    val Text = Color(0xFFF1F4FA)
    val Muted = Color(0xFF9BA8B8)
    // Status
    val Success = Color(0xFF7FDDB8)
    val Live = Color(0xFF70E7EC)         // audio, beat, live
    val Warning = Color(0xFFFFC978)
    val Caution = Color(0xFFFFC59C)
    val Error = Color(0xFFF4A89F)
}
