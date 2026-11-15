package com.eterno.visualizer.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.unit.dp

/** Item 541 — motion tokens: one set of durations and curves for every UI animation. */
object EternoMotion {
    const val FastMs = 120
    const val MediumMs = 220
    const val SlowMs = 360
    /** Enter/leave and most state changes. */
    val Standard: Easing = CubicBezierEasing(.2f, 0f, 0f, 1f)
    /** Hero moments (opening the editor, export finished). */
    val Emphasized: Easing = CubicBezierEasing(.3f, 0f, .1f, 1f)
}

/** Item 541 — elevation tokens (tonal; the dark theme avoids heavy shadows). */
object EternoElevation {
    val Flat = 0.dp
    val Raised = 1.dp
    val Overlay = 3.dp
    val Modal = 6.dp
}

/** Item 541 — corner radius tokens; EternoShapes uses the same values. */
object EternoRadius {
    val Small = 8.dp
    val Medium = 14.dp
    val Large = 22.dp
    val Pill = 999.dp
}
