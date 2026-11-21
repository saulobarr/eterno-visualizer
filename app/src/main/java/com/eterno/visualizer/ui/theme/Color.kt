package com.eterno.visualizer.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Item 541 — Eterno Design System, colour tokens.
 * Design 1 (founder 21/11, "parece genérico"): **Estúdio noturno**. Warm graphite
 * surfaces (a trace of amber in the black instead of cold blue-grey), one signal
 * colour — sodium amber — for the ∞, selection and the main action, cyan kept only
 * for audio/beat data. No gradients, glows or gradient text in the chrome: colour and
 * light belong to the video. OKLCH values in docs/DESIGN_SYSTEM.md (all text pairs
 * pass WCAG AA). Restyling the app = changing values here.
 */
object EternoColors {
    // Surfaces, darkest to lightest (warm graphite, OKLCH hue 60)
    val Background = Color(0xFF100B07)   // neutral-950
    val Surface = Color(0xFF1A1511)      // neutral-900
    val Card = Color(0xFF221D18)         // neutral-850
    val Elevated = Color(0xFF2D2823)     // neutral-800
    val Selected = Color(0xFF2B1E12)     // amber-tinted surface for the chosen item
    val SuccessSurface = Color(0xFF14261D)
    val Overlay = Color(0xD9100B07)
    val Scrim = Color(0xCC0A0704)
    // Lines
    val Divider = Color(0xFF2D2823)
    val Border = Color(0xFF423C37)       // neutral-700
    val Track = Color(0xFF423C37)
    // Brand and content
    val Accent = Color(0xFFF8910E)       // amber-500: ∞, selection, main action
    val AccentSoft = Color(0xFFFFBA70)   // amber-300: selected text, focus
    val AccentPressed = Color(0xFFE07B00) // amber-600
    val OnAccent = Color(0xFF100B07)
    val Text = Color(0xFFF9F4F0)         // neutral-50 (off-white)
    val Muted = Color(0xFF96918D)        // neutral-400
    // Status
    val Success = Color(0xFF68D7A1)
    val Live = Color(0xFF58E5ED)         // audio, beat, live — never decoration
    val Warning = Color(0xFFEACC56)      // close to amber: always icon + text
    val Caution = Color(0xFFFFC59C)
    val Error = Color(0xFFF2716A)
}
