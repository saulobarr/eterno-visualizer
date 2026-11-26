package com.eterno.visualizer

/**
 * Evaluates the timeline-dependent part of Avee v10 transforms.
 *
 * The original JSON is untouched. In particular, TrackPosition is NOT a fixed
 * transform: the signed A/B coefficients animate the element with media
 * progress. Treating them as zero pins huge full-screen intro overlays over
 * every underlying effect (the observed all-black final composition).
 *
 * Other measure modes must be added independently after source comparison.
 */
internal object AveeVizAnimation {
    fun playbackProgress(timeSeconds: Float, durationSeconds: Float): Float =
        if (timeSeconds.isFinite() && durationSeconds.isFinite() && durationSeconds > 0f)
            (timeSeconds / durationSeconds).coerceIn(0f, 1f)
        else 0f

    fun position(
        node: AveeGraphNode, timeSeconds: Float, durationSeconds: Float
    ): FloatArray {
        val base = pair(node.propertyValue("position"), .5f, .5f)
        val measure = node.rawProperty("MeasurePos") ?: return base
        if (measure.optJSONObject("measureWhat")?.optString("v") != "TrackPosition")
            return base
        val progress = playbackProgress(timeSeconds, durationSeconds)
        val ax = measure.optJSONObject("A")?.optDouble("v", 0.0)?.toFloat() ?: 0f
        val by = measure.optJSONObject("B")?.optDouble("v", 0.0)?.toFloat() ?: 0f
        if (!ax.isFinite() || !by.isFinite()) return base
        return floatArrayOf(
            base[0] + ax.coerceIn(-1000f, 1000f) * progress,
            base[1] + by.coerceIn(-1000f, 1000f) * progress
        )
    }

    fun scale(
        node: AveeGraphNode, timeSeconds: Float, durationSeconds: Float
    ): FloatArray {
        val base = pair(node.propertyValue("scale"), 1f, 1f)
        val measure = node.rawProperty("MeasureScale") ?: return base
        if (measure.optJSONObject("measureWhat")?.optString("v") != "TrackPosition")
            return base
        val progress = playbackProgress(timeSeconds, durationSeconds)
        val ax = measure.optJSONObject("A")?.optDouble("v", 0.0)?.toFloat() ?: 0f
        val by = measure.optJSONObject("B")?.optDouble("v", 0.0)?.toFloat() ?: 0f
        if (!ax.isFinite() || !by.isFinite()) return base
        return floatArrayOf(
            base[0] + ax.coerceIn(-1000f, 1000f) * progress,
            base[1] + by.coerceIn(-1000f, 1000f) * progress
        )
    }

    fun pair(raw: String?, a: Float, b: Float): FloatArray {
        val tokens = raw.orEmpty().trim().split(Regex("\\s+"))
        return floatArrayOf(
            tokens.getOrNull(0)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: a,
            tokens.getOrNull(1)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: b
        )
    }
}
