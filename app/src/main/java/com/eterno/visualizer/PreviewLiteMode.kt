package com.eterno.visualizer

/** Rules for the automatic light preview. Pure so it is unit-testable. */
internal object PreviewLiteMode {
    const val SLOW_SECONDS = 3
    const val MAX_LEVEL = 2

    fun isSlow(fps: Int, targetFps: Int): Boolean = fps in 1 until (targetFps * 3) / 4

    fun effectiveQuality(chosen: RenderQuality, level: Int): RenderQuality {
        val all = RenderQuality.values()
        val index = (chosen.ordinal - level.coerceIn(0, MAX_LEVEL)).coerceAtLeast(0)
        return all[index]
    }
}
