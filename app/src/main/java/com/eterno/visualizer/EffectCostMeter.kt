package com.eterno.visualizer

import android.opengl.GLES30

/**
 * Item 540 (cost per effect): on request, for 90 frames, each Feline pass is
 * closed with glFinish() and timed. glFinish stalls the pipeline, so the numbers
 * are an estimate of each pass's GPU+driver time, not exact counters — but they
 * show clearly which effect is heavy on this phone. Off the rest of the time.
 */
internal object EffectCostMeter {
    /**
     * One line per timed pass, in draw order. "FX (Reborn)" is its own line on purpose:
     * it used to be counted inside "Composição", and it is the pass whose cost changes
     * with the quality mode (half size in ECO).
     */
    val PASSES = arrayOf("Bars", "Brilho", "Fundo", "Composição", "FX (Reborn)", "Pós/câmera")
    @Volatile var requested = false
    @Volatile var result: String = ""
        private set
    private val sums = DoubleArray(PASSES.size)
    private var frames = 0
    private var active = false
    private var mark = 0L

    fun beginFrame() {
        if (requested && !active) {
            requested = false; active = true; frames = 0; sums.fill(0.0)
            result = "Medindo…"
        }
        if (active) { GLES30.glFinish(); mark = System.nanoTime() }
    }

    fun endPass(index: Int) {
        if (!active) return
        GLES30.glFinish()
        val now = System.nanoTime()
        sums[index] += (now - mark) / 1_000_000.0
        mark = now
    }

    fun endFrame() {
        if (!active) return
        if (++frames >= 90) {
            active = false
            result = PASSES.indices.joinToString(" · ") {
                "%s %.1f".format(java.util.Locale.US, PASSES[it], sums[it] / frames)
            } + " ms"
        }
    }

    val measuring: Boolean get() = active
}
