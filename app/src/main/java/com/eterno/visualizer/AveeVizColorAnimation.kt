package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.max

/**
 * Executes the original Avee Color / ColorTo pair for measure modes understood
 * by the native renderer. No change is ever made to source v10 JSON.
 *
 * NOTE: Exact Avee Beat meter coefficients are not yet verified. The PCM
 * envelope is an approximation, isolated to the experimental .viz renderer.
 */
internal object AveeVizColorAnimation {
    private fun hsla(raw:String?, fallback:FloatArray):FloatArray {
        val tokens=raw.orEmpty().trim().split(Regex("\\s+"))
        return FloatArray(4) { i ->
            tokens.getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() }
                ?.coerceIn(0f,1f) ?: fallback[i]
        }
    }

    fun pair(node:AveeGraphNode):Pair<FloatArray,FloatArray> {
        val from=hsla(node.propertyValue("Color"),floatArrayOf(0f,0f,1f,1f))
        val finalColor=hsla(node.propertyValue("ColorTo"),from)
        return Pair(from,finalColor)
    }

    /** Deterministic at the same media timestamp, even if playback is paused. */
    fun beatEnvelope(kick:Float,spectrum:FloatArray):Float {
        var bass=0f
        val sampleCount=minOf(10,spectrum.size)
        if(sampleCount>0) {
            for(i in 0 until sampleCount) {
                val v=spectrum[i]
                if(v.isFinite())bass+=v.coerceIn(0f,1f)
            }
            bass/=sampleCount
        }
        return max(kick.takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f,
            bass)
    }

    fun blend(
        node:AveeGraphNode, kick:Float, spectrum:FloatArray,
        forceEndColor:Boolean=false
    ):FloatArray {
        val (from,to)=pair(node)
        val m=node.rawProperty("MeasureColorBlend")
            ?.optJSONObject("measureWhat")?.optString("v").orEmpty()
        if(m!="Beat")return from
        if(forceEndColor)return to
        val measure=node.rawProperty("MeasureColorBlend")
        val a=measure?.optJSONObject("A")?.optDouble("v",1.0)?.toFloat() ?: 1f
        val b=measure?.optJSONObject("B")?.optDouble("v",1.0)?.toFloat() ?: 1f
        val gain=((abs(a)+abs(b))*0.5f).coerceIn(0f,20f)
        val t=(beatEnvelope(kick,spectrum)*gain).coerceIn(0f,1f)
        // Hue wraps: interpolate through the nearest hue, then normalize.
        val hueDelta=((to[0]-from[0]+1.5f)%1f)-.5f
        return floatArrayOf(
            ((from[0]+hueDelta*t+1f)%1f),
            from[1]+(to[1]-from[1])*t,
            from[2]+(to[2]-from[2])*t,
            from[3]+(to[3]-from[3])*t
        )
    }
}
