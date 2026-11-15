package com.eterno.visualizer

/**
 * Real frame pacing (Fase 0.5): the time between the starts of consecutive
 * frames, which includes GPU back-pressure and vsync, unlike the CPU draw time
 * the HUD showed before. No allocation per frame.
 */
internal class FrameIntervalMeter(capacity: Int = 240) {
    private val intervals = FloatArray(capacity)
    private val scratch = FloatArray(capacity)
    private var count = 0
    private var lastNs = 0L

    data class Summary(val p50Ms: Float, val p95Ms: Float, val maxMs: Float, val janks: Int, val frames: Int)

    /** Call once at the start of every frame with System.nanoTime(). */
    fun onFrame(nowNs: Long) {
        if (lastNs != 0L) {
            val ms = (nowNs - lastNs) / 1_000_000f
            // A pause (app in background, preview stopped) is not a frame interval.
            if (ms in 0f..500f) {
                intervals[count % intervals.size] = ms
                count++
            }
        }
        lastNs = nowNs
    }

    /** Janks = frames that took longer than 1.5x the target interval. */
    fun summary(targetFps: Int): Summary? {
        val n = minOf(count, intervals.size)
        if (n == 0) return null
        System.arraycopy(intervals, 0, scratch, 0, n)
        java.util.Arrays.sort(scratch, 0, n)
        val limit = 1.5f * 1000f / targetFps.coerceAtLeast(1)
        var janks = 0
        for (i in 0 until n) if (scratch[i] > limit) janks++
        return Summary(scratch[(n * .50f).toInt().coerceIn(0, n - 1)],
            scratch[(n * .95f).toInt().coerceIn(0, n - 1)], scratch[n - 1], janks, n)
    }

    fun reset() { count = 0 }
}
