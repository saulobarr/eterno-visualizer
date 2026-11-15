package com.eterno.visualizer

/**
 * Phase 3 (551, ChatGPT spec): the editor's bottom panel has three heights.
 * Height only changes how much room the panel takes, never which features exist.
 */
internal enum class EditorPanelHeight(val label: String, val previewWeight: Float, val panelWeight: Float) {
    COMPACT("Compacto", 1f, 0f),   // fixed COMPACT_DP strip; timeline stays usable
    MEDIUM("Médio", 1.22f, .93f),  // default, ~43% of the editor
    FULL("Completo", .76f, 1.43f); // ~65%: preview still visible

    fun afterDrag(dyPx: Float): EditorPanelHeight = when {
        dyPx < -DRAG_PX -> values()[minOf(ordinal + 1, values().size - 1)]
        dyPx > DRAG_PX -> values()[maxOf(ordinal - 1, 0)]
        else -> this
    }

    fun afterTap(): EditorPanelHeight = if (this == COMPACT) MEDIUM else COMPACT

    companion object {
        const val COMPACT_DP = 156
        const val DRAG_PX = 48f
        fun restore(saved: String?, legacyFocusOnTools: Boolean): EditorPanelHeight =
            values().firstOrNull { it.name == saved } ?: if (legacyFocusOnTools) FULL else MEDIUM
    }
}
