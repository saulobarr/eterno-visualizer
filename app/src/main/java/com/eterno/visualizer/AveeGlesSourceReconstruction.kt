package com.eterno.visualizer

import android.content.Context
import android.opengl.GLES30
import org.json.JSONObject

/**
 * Opt-in visual working preview when a modern .viz uses effects unknown to
 * the historical Avee 1.0.34 open-source release. Draws *actual uploaded*
 * background, particle, Bars, logo and Text nodes; skips the post-effect DAG.
 *
 * This is explicitly a RECONSTRUCTION, not a claim that the masks or Avee
 * shaders match the current proprietary application. It does not persist
 * changes to the imported ZIP or edited scene.
 */
internal class AveeGlesSourceReconstruction {
    private fun withoutMask(source:AveeGraphNode):AveeGraphNode {
        val p=JSONObject(source.properties.toString())
        p.optJSONObject("MaskImage")?.put("v","")
        return source.copy(properties=p)
    }

    fun render(
        plan:AveeVizReconstructionPlan,
        sourcePath:String,
        assets:AveeGlesImagePass,
        bars:AveeGlesBarsPass,
        particles:AveeGlesParticlesPass,
        texts:AveeGlesTextPass,
        router:AveeVizAudioRouter?,
        width:Int,height:Int,
        timeSeconds:Float,durationSeconds:Float,
        spectrum:FloatArray,kick:Float
    ):Int {
        var count=0
        val providerFrames=mutableMapOf<Int,FloatArray>()
        fun renderBar(node:AveeGraphNode) {
            val index=node.propertyValue("audioProviderIndex")
                ?.toIntOrNull() ?: 0
            bars.setBands(providerFrames.getOrPut(index){
                router?.resolve(index,spectrum) ?: spectrum
            })
            if(bars.draw(node,width,height,kick,
                router?.providers?.getOrNull(index)?.sampleOutCount ?: 64))
                count++
        }
        // Source JPEG/PNG is rendered at full original brightness in this
        // fallback, so a dark authored HSL + unsupported measure cannot
        // make even the user's own wallpaper completely disappear.
        plan.background?.let { node ->
            if(assets.draw(node,sourcePath,{0},width,height,
                timeSeconds,durationSeconds,kick,spectrum,
                AveeVizDebugMode.NEUTRAL_TINT)) count++
        }
        // Halo colors come from the original BlurEffect 1/2layerColor,
        // not a random neon palette.
        plan.glowBars.forEach(::renderBar)
        plan.bars.forEach(::renderBar)
        plan.particles.forEach { node ->
            if(particles.draw(node,width,height,timeSeconds,kick)) count++
        }
        plan.foreground?.let {
            // The original JPG/PNG is available in .viz; complex offscreen
            // composition masks are bypassed ONLY in this labelled mode.
            val foreground=withoutMask(it)
            if(assets.draw(foreground,sourcePath,{0},width,height,
                timeSeconds,durationSeconds,kick,spectrum,
                AveeVizDebugMode.NEUTRAL_TINT)) count++
        }
        plan.text.forEach { node ->
            if(texts.draw(node,width,height,timeSeconds,durationSeconds))
                count++
        }
        return count
    }
}
