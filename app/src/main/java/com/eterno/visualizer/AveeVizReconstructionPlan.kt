package com.eterno.visualizer

import org.json.JSONObject

/**
 * Explicitly user-opted source-only reconstruction of a VIZ project.
 *
 * This is NOT an Avee "faithful" renderer: it bypasses post FX and masked
 * composition transforms that can currently obliterate otherwise valid visual
 * source layers. Every selected image, particle and bar is from the imported
 * source graph. Nothing is generated from a fixed "Saulo" template or saved
 * over the original scene.
 */
internal data class AveeVizReconstructionPlan(
    val background:AveeGraphNode?,
    val bars:List<AveeGraphNode>,
    val particles:List<AveeGraphNode>,
    val foreground:AveeGraphNode?,
    val text:List<AveeGraphNode>,
    val glowColors:List<Int>,
    val glowBars:List<AveeGraphNode>
) {
    val totalElements:Int
        get()=(if(background!=null)1 else 0) +bars.size+
            particles.size+(if(foreground!=null)1 else 0)+text.size
}

internal object AveeVizReconstructionPlanner {
    fun create(graph:AveeCompositionGraph):AveeVizReconstructionPlan {
        val visible=graph.elements.filter { it.visible }
        val local=visible.filter {
            it.type=="Image" &&
                it.propertyValue("customImage").orEmpty().startsWith("local:")
        }
        fun scale(node:AveeGraphNode):FloatArray=AveeVizAnimation.pair(
            node.propertyValue("scale"),1f,1f
        )
        val background=local.filter {
            val s=scale(it)
            s[0]>=.8f && s[1]>=.8f &&
                it.propertyValue("MaskImage").isNullOrEmpty()
        }.maxByOrNull { scale(it)[0]*scale(it)[1] }
        val foreground=local.filter { it !=background }
            .sortedWith(compareByDescending<AveeGraphNode> {
                it.propertyValue("blendMode")=="Add"
            }.thenByDescending { it.propertyValue("MaskImage").orEmpty()
                .startsWith("composition:") })
            .firstOrNull()
        val bars=visible.filter { it.type=="Bars" &&
            it.propertyValue("ShapePath")=="Circle" &&
            it.propertyValue("Segment1")=="Line" }.take(12)
        val particles=visible.filter { it.type=="Particles" }.take(7)
        val text=visible.filter { it.type=="Text" }.take(3)
        val glows=visible.filter { it.type=="BlurEffect" }
            .flatMap { AveeVizBlurStyle.from(it).layers }
            .filter { it.enabled && (it.red>.2f || it.blue>.2f) }
            .sortedWith(compareByDescending<AveeVizBlurLayer>{it.red}
                .thenByDescending{it.blue})
            .take(2).map {
                (64 shl 24) or
                ((it.red*255f).toInt().coerceIn(0,255) shl 16) or
                ((it.green*255f).toInt().coerceIn(0,255) shl 8) or
                (it.blue*255f).toInt().coerceIn(0,255)
            }
        // Recreate the original BlurEffect tint as additional soft-looking
        // Bars. These are source-derived **approximations**, clearly labelled
        // in the optional mode. Clone JSON; do not mutate imported nodes.
        val glowBars=glows.flatMapIndexed { colorIndex, argb ->
            bars.filter { it.propertyValue("audioProviderIndex")!=null }
                .filter { it.rawProperty("Segment1")
                    ?.optJSONObject("colorFrom")?.optInt("v",-1)==-1 }
                .take(3).map { source ->
                    val props=JSONObject(source.properties.toString())
                    val segment=props.optJSONObject("Segment1")
                    segment?.optJSONObject("colorFrom")?.put("v",argb)
                    segment?.optJSONObject("colorTo")?.put("v",argb)
                    props.optJSONObject("minHeightScale")?.put("v",
                        if(colorIndex==0).028 else .018)
                    source.copy(properties=props)
                }
        }
        return AveeVizReconstructionPlan(
            background,bars,particles,foreground,text,glows,glowBars
        )
    }
}
