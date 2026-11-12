package com.eterno.visualizer

import kotlin.math.cos
import kotlin.math.sin

/**
 * 8 projected corners of a rotating cube. Pure, deterministic and allocation-free
 * when [out] is reused by the GL thread. Coordinates are center-relative.
 */
internal object StudioBoxProjection {
    val edgeStart = intArrayOf(0,1,2,3,4,5,6,7,0,1,2,3)
    val edgeEnd   = intArrayOf(1,3,0,2,5,7,4,6,4,5,6,7)
    fun compute(out: FloatArray, mediaTimeMs: Long, angleDegrees: Float,
                audio: Float) {
        require(out.size >= 16)
        val angle = mediaTimeMs.coerceAtLeast(0L) / 1000f * .45f +
            angleDegrees * .0174532925f
        val tilt = .38f + .13f * audio.coerceIn(0f, 2f)
        val cy = cos(angle)
        val sy = sin(angle)
        val cx = cos(tilt)
        val sx = sin(tilt)
        for (i in 0 until 8) {
            val x = if ((i and 1) == 0) -1f else 1f
            val y = if ((i and 2) == 0) -1f else 1f
            val z = if ((i and 4) == 0) -1f else 1f
            val xr = cy * x + sy * z
            val zr = -sy * x + cy * z
            val yr = cx * y - sx * zr
            val depth = sx * y + cx * zr
            val perspective = 3.2f / (3.2f + depth)
            out[i * 2] = xr * perspective
            out[i * 2 + 1] = yr * perspective
        }
    }
}
