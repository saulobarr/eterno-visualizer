package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * Integration contracts from real Avee v10 property names. Android JUnit
 * cannot execute Adreno GLSL: image/fps parity still requires Redmi frames.
 */
class AveeVizIntegratedRendererTest {
    private val fixture = """
    {"objType":"Root","ver":10,"compositions":[
      {"elements":[
        {"objType":"AudioProvider","sampleOutCount":{"v":300},
         "lowerHz":{"v":52.5},"higherHz":{"v":500},
         "smooth":{"v":2.5},"outputMultiplier":{"v":1}},
        {"objType":"MotionBlurEffect","visible":{"v":0}},
        {"objType":"AudioProvider","sampleOutCount":{"v":300},
         "lowerHz":{"v":20},"higherHz":{"v":480},
         "smooth":{"v":0.563},"outputMultiplier":{"v":1}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"local:source.png"},
         "MaskImage":{"v":"composition:2"},
         "Color":{"v":"0 0 1 1"}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"local:backdrop.png"},
         "Color":{"v":"0 0 .129412 1"},
         "ColorTo":{"v":"0 0 .772549 1"},
         "MeasureColorBlend":{"v":"",
            "measureWhat":{"v":"BeatRandomShake"},
            "A":{"v":11000.5},"B":{"v":0.505}}}
      ]},
      {"elements":[
        {"objType":"Bars","visible":{"v":1},
         "ShapePath":{"v":"Circle"},
         "Segment1":{"v":"Line"},
         "audioProviderIndex":{"v":1}}
      ]},
      {"elements":[
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":""},
         "Color":{"v":"0 0 1 1"}}
      ]},
      {"elements":[
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:black"},
         "Color":{"v":"0 0 1 1"}}
      ]},
      {"elements":[
        {"objType":"Text","visible":{"v":1},
         "text":{"v":"{TimeCurrent} / {TimeTotal} ({TimeRemaining})"},
         "color":{"v":-1},"position":{"v":"0.5 0.76"},
         "fontSize":{"v":56},"scale":{"v":"0.5 0.5"}}
      ]}
    ]}
    """.trimIndent()

    private fun graph()=AveeCompositionGraph.parse(fixture)

    @Test fun audioProviderIndexCountsProvidersNotAllRootElements(){
        val registry=AveeVizAudioRouter(graph())
        assertEquals(2,registry.providers.size)
        assertEquals(52.5f,registry.providers[0].lowHz,.0001f)
        assertEquals(20f,registry.providers[1].lowHz,.0001f)
        assertEquals(300,registry.providers[1].sampleOutCount)
        val samples=FloatArray(64) { it/63f }
        val bass=registry.resolve(0,samples)
        val extended=registry.resolve(1,samples)
        assertEquals(64,bass.size)
        assertEquals(64,extended.size)
        assertTrue(bass.any { it>0f })
        assertTrue(bass.contentEquals(extended).not())
        assertTrue(bass.all { it in 0f..1f })
    }

    @Test fun providerProcessingDoesNotDestroyInputAndIsSeekDeterministic(){
        val registry=AveeVizAudioRouter(graph())
        val source=FloatArray(64) { (it%5)/4f }
        val preserved=source.clone()
        val first=registry.resolve(1,source)
        val second=registry.resolve(1,source)
        assertArrayEquals(preserved,source,.0001f)
        assertArrayEquals(first,second,.0001f)
        assertEquals(64,registry.resolve(150,source).size)
    }

    @Test fun emptyAlbumMaskIsNeutralButRealBlackMaskIsNeverForged(){
        val g=graph()
        assertEquals(setOf(2),AveeVizMaskFallbacks.neutralMasks(g))
        assertEquals("",g.compositions[2].elements[0].propertyValue("customImage"))
        assertEquals("internalres:black",
            g.compositions[3].elements[0].propertyValue("customImage"))
    }

    @Test fun beatRandomShakeInterpolatesOriginalWallpaperAndIsRepeatable(){
        val node=graph().compositions[0].elements[4]
        val before=graph().unchangedSceneJson()
        val input=FloatArray(64){.12f}
        val first=AveeVizColorAnimation.blend(
            node,.1f,input,timeSeconds=57f)
        val same=AveeVizColorAnimation.blend(
            node,.1f,input,timeSeconds=57f)
        assertArrayEquals(first,same,.0001f)
        assertTrue(first[2] in .1294f..7726f)
        val varying=(0..20).map {
            AveeVizColorAnimation.blend(node,.1f,input,
                timeSeconds=it*1.1f)[2]
        }.toSet()
        assertTrue("Shake must be media-time-dependent",varying.size>1)
        assertEquals(before,graph().unchangedSceneJson())
    }

    @Test fun dynamicImportedTextUsesActualTimelineTime(){
        val node=graph().compositions[4].elements[0]
        val pass=AveeGlesTextPass()
        assertEquals("0:55 / 2:52 (1:57)",
            pass.resolve(node,55f,172f))
        assertEquals("0:00 / 2:52 (2:52)",pass.resolve(node,0f,172f))
    }

    @Test fun androidRendererHasNoHiddenGenericFallbackForMissingAssets(){
        fun source(name:String):String {
            val dir=java.io.File("src/main/java/com/eterno/visualizer")
                .takeIf { it.isDirectory }
                ?:java.io.File("app/src/main/java/com/eterno/visualizer")
            return dir.resolve(name).readText()
        }
        val runner=source("AveeGlesCompositionRunner.kt")
        assertTrue(runner.contains("AveeVizAudioRouter(it)"))
        assertTrue(runner.contains("textPass.draw(node"))
        assertTrue(runner.contains("AveeVizMaskFallbacks.neutralMasks(it)"))
        val bars=source("AveeGlesBarsPass.kt")
        assertTrue(bars.contains("uSampleCount"))
        assertTrue(bars.contains("uAlternate"))
        val effects=source("AveeGlesEffectPass.kt")
        assertTrue(effects.contains("uHistoryMix"))
        assertTrue(effects.contains("glCopyTexSubImage2D"))
        assertTrue(effects.contains("outputAlpha"))
        val assets=source("AveeGlesImagePass.kt")
        assertTrue(assets.contains("uMaskLocal"))
        assertTrue(assets.contains("neutralMissingMask"))
        val particles=source("AveeGlesParticlesPass.kt")
        assertTrue(particles.contains("particle_circle_w_a_64"))
    }
}
