package com.eterno.visualizer

/**
 * Presentation decisions shared across phone / tablet previews.
 * These choices do not affect the rendered video or the music timeline.
 */
internal object StudioPreviewPresentation {
    /**
     * A small preview should display the visual itself, not text over the image.
     * Inputs are Compose sizes in dp, kept primitive so policy can be unit tested.
     */
    fun showStatus(focusOnTools: Boolean, widthDp: Float, heightDp: Float): Boolean {
        if (!widthDp.isFinite() || !heightDp.isFinite()) return false
        return !focusOnTools && widthDp >= 145f && heightDp >= 220f
    }

    /** Fullscreen is also available in the persistent preview toolbar. */
    fun showFullscreenShortcut(focusOnTools: Boolean, widthDp: Float, heightDp: Float): Boolean {
        if (!widthDp.isFinite() || !heightDp.isFinite()) return false
        return !focusOnTools && widthDp >= 125f && heightDp >= 190f
    }

    fun savedProjectCount(count: Int): String {
        val safe = count.coerceAtLeast(0)
        return "$safe ${if (safe == 1) "salvo" else "salvos"}"
    }
}
