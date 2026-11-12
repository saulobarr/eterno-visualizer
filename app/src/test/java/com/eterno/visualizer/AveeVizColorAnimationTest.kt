package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeVizColorAnimationTest {
    private val root = """
      {"objType":"Root","ver":10,"compositions":[{"elements":[
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:vignette80"},
         "Color":{"v":"0.000000 0.000000 0.000000 1.000000","t":"chsla4f"},
         "ColorTo":{"v":"0.000000 0.000000 0.000000 0.000000","t":"chsla4f"},
         "MeasureColorBlend":{"v":"","measureWhat":{"v":"Beat"},
            "A":{"v":10},"B":{"v":10}}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"local:wallpaper"},
         "Color":{"v":"0.000000 0.000000 0.129412 1.000000"},
         "ColorTo":{"v":"0.000000 0.000000 0.772549 1.000000"},
         "MeasureColorBlend":{"v":"","measureWhat":{"v":"BeatRandomShake"},
            "A":{"v":11000.5},"B":{"v":0.505}}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:white"},
         "Color":{"v":"0.700000 0.900000 0.600000 1.000000"},
         "ColorTo":{"v":"0.100000 0.200000 0.300000 0.000000"},
         "MeasureColorBlend":{"v":"","measureWhat":{"v":"Nothing"}}}
      ]}]}
    """.trimIndent()

    private fun node(index:Int)=AveeCompositionGraph.parse(root).elements[index]

    @Test fun beatControlledVignetteHasOpaqueColorAndTransparentColorTo() {
        val (from,to)=AveeVizColorAnimation.pair(node(0))
        assertEquals(1f,from[3],.0001f)
        assertEquals(0f,to[3],.0001f)
        assertEquals(1f,AveeVizColorAnimation.blend(
            node(0),kick=0f,spectrum=FloatArray(64))[3],.0001f)
    }

    @Test fun beatControlledVignetteFadesOnPcmSignalAndCanForceColorTo() {
        val still=FloatArray(64)
        assertEquals(1f,AveeVizColorAnimation.blend(
            node(0),0f,still)[3],.0001f)
        val beat=FloatArray(64){if(it<10) .1f else 0f}
        val mixed=AveeVizColorAnimation.blend(node(0),0f,beat)
        assertEquals(0f,mixed[3],.0001f)
        val forced=AveeVizColorAnimation.blend(node(0),0f,still,true)
        assertEquals(0f,forced[3],.0001f)
        assertEquals(.5f,AveeVizColorAnimation.blend(
            node(0),.05f,still)[3],.0001f)
    }

    @Test fun beatIsDeterministicEvenWhenUserPausesMusic() {
        val music=FloatArray(64){if(it<10) .025f else 0f}
        val a=AveeVizColorAnimation.blend(node(0),0f,music)
        val b=AveeVizColorAnimation.blend(node(0),0f,music)
        assertArrayEquals(a,b,.0001f)
        assertEquals(.75f,a[3],.0001f)
    }

    @Test fun randomShakeAnimatesWallpaperWithinOriginalColorEndpoints() {
        val wallpaper=node(1)
        val audio=FloatArray(64){.75f}
        val color=AveeVizColorAnimation.blend(
            wallpaper,.8f,audio,timeSeconds=58f)
        assertTrue(color[2] in .129412f..77255f)
        assertEquals(1f,color[3],.0001f)
        val again=AveeVizColorAnimation.blend(
            wallpaper,.8f,audio,timeSeconds=58f)
        assertArrayEquals(color,again,.0001f)
        // Non-animated color measures still retain their source value.
        val nothing=node(2)
        assertEquals(.6f,AveeVizColorAnimation.blend(nothing,1f,
            FloatArray(64){1f},true)[2],.0001f)
    }

    @Test fun switchingDebugModesPreservesAllOriginalVignetteParameters() {
        val graph=AveeCompositionGraph.parse(root)
        val json=graph.unchangedSceneJson()
        val n=graph.elements[0]
        repeat(6) { step ->
            AveeVizColorAnimation.blend(n,step*.1f,FloatArray(64),
                AveeVizDebugRules.forceBeatColorTo(
                    AveeVizDebugMode.FORCE_BEAT_COLOR_TO))
        }
        assertEquals(json,graph.unchangedSceneJson())
        assertEquals("Beat",n.rawProperty("MeasureColorBlend")
            ?.optJSONObject("measureWhat")?.optString("v"))
        val project=VisualizerProjectStore.serialize(VisualizerSettings(
            nativeVizDebugMode=AveeVizDebugMode.FORCE_BEAT_COLOR_TO.ordinal))
        assertEquals(AveeVizDebugMode.FORCE_BEAT_COLOR_TO.ordinal,
            VisualizerProjectStore.deserialize(project).nativeVizDebugMode)
    }
}
