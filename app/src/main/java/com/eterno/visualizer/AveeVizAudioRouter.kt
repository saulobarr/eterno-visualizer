package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Source-driven AudioProvider routing. Provider indices in Avee refer to
 * AudioProvider objects (not root element offsets); the 7th provider in the
 * supplied template follows a MotionBlurEffect.
 *
 * Our analyzer currently exposes 64 normalized bands, not Avee's original
 * PCM/FFT window. Frequency re-sampling is deterministic and respects each
 * provider's own lowerHz, higherHz, smooth and outputMultiplier. It is not
 * a claim of identical Spectrum2 transfer functions.
 */
internal class AveeVizAudioRouter(graph:AveeCompositionGraph) {
    internal data class Provider(
        val sampleOutCount:Int,
        val lowHz:Float,
        val highHz:Float,
        val smooth:Float,
        val multiplier:Float,
        val frequencyShift:Float,
        val repeats:Int,
        /** Spectrum2 beat range (fraction of the bars) that Avee turns into the frame RMS. */
        val beatFirst:Float=0f,
        val beatLast:Float=.2f
    )
    val providers:List<Provider> = graph.compositions.firstOrNull()?.elements
        .orEmpty().filter { it.type=="AudioProvider" }.map { node ->
            fun f(k:String,d:Float)=node.propertyValue(k)?.toFloatOrNull()
                ?.takeIf { it.isFinite() } ?: d
            fun int(k:String,d:Int)=node.propertyValue(k)?.toIntOrNull() ?: d
            Provider(
                int("sampleOutCount",64).coerceIn(16,1024),
                f("lowerHz",20f).coerceIn(10f,20000f),
                f("higherHz",12000f).coerceIn(20f,22000f),
                f("smooth",1f).coerceIn(0f,10f),
                f("outputMultiplier",1f).coerceIn(0f,20f),
                f("freqShift",0f).coerceIn(-1f,1f),
                int("repeatSamples",1).coerceIn(1,32),
                f("beatRangeBarFirst",0f).coerceIn(0f,1f),
                f("beatRangeBarLast",.2f).coerceIn(0f,1f)
            )
        }

    /**
     * Avee's Meter keeps the RMS of the last AudioProvider processed in the
     * frame (AudioDataProviderElement.onEarlyUpdate runs in element order).
     */
    fun frameRms(input:FloatArray):Float {
        val index=providers.lastIndex
        val level=if(index<0) AveeVizMeasure.rmsFromBands(input,0f,.2f)
            else providers[index].let { p ->
                AveeVizMeasure.rmsFromBands(resolve(index,input),p.beatFirst,p.beatLast) }
        return (level*AVEE_RMS_GAIN).coerceIn(0f,1f)
    }

    companion object {
        /**
         * UNCALIBRATED. Our bands are dB-normalized per track; Avee's RangeBox works on
         * linear FFT bar magnitudes whose absolute scale was not measured. 0.5 puts loud
         * music at ~0.2-0.35, the range Avee's Beat formulas are tuned for. Calibrate by
         * comparing the same song side by side with Avee.
         */
        const val AVEE_RMS_GAIN=.5f
    }

    fun resolve(index:Int,input:FloatArray):FloatArray {
        if(input.isEmpty())return FloatArray(64)
        val p=providers.getOrNull(index)
            ?:return FloatArray(64) { i ->
                input[(i * (input.size-1)/63f).toInt().coerceIn(0,input.lastIndex)]
                    .takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f
            }
        val out=FloatArray(64)
        val low=ln(max(10f,p.lowHz))
        val high=ln(max(p.lowHz+1f,p.highHz))
        val spectrumLow=ln(20f)
        val spectrumWidth=ln(20000f)-spectrumLow
        fun sample(t:Float):Float {
            val position=t.coerceIn(0f,1f)*(input.size-1)
            val i=position.toInt().coerceIn(0,input.lastIndex)
            val next=min(i+1,input.lastIndex)
            val mix=position-i
            val a=input[i].takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f
            val b=input[next].takeIf { it.isFinite() }?.coerceIn(0f,1f) ?: 0f
            return a+(b-a)*mix
        }
        for(i in out.indices){
            val repeatPhase=((i.toFloat()/out.size) * p.repeats)%1f
            val t=(repeatPhase + p.frequencyShift).coerceIn(0f,1f)
            val hzLog=low+(high-low)*t
            out[i]=sample((hzLog-spectrumLow)/spectrumWidth)*p.multiplier
        }
        // Spatial filtering approximates Avee smooth, without introducing
        // non-deterministic history when seeking/exporting exact timestamps.
        if(p.smooth<=.01f) return out.map { it.coerceIn(0f,1f) }.toFloatArray()
        val radius=(p.smooth*.8f).toInt().coerceIn(1,6)
        return FloatArray(out.size) { i ->
            var sum=0f;var weight=0f
            for(delta in -radius..radius){
                val j=(i+delta).coerceIn(0,out.lastIndex)
                val w=1f/(1f+kotlin.math.abs(delta))
                sum+=out[j]*w;weight+=w
            }
            (sum/weight).coerceIn(0f,1f)
        }
    }
}
