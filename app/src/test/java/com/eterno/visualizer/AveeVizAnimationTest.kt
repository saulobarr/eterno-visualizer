package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeVizAnimationTest {
    private val fixture = """
        {"objType":"Root","ver":10,"compositions":[{"elements":[
          {"objType":"Image","visible":{"v":1},
           "tag":{"v":"intro black "},
           "customImage":{"v":"internalres:particle_circle_blur4"},
           "position":{"v":"0.500000 0.750000"},
           "scale":{"v":"5.000000 5.000000"},
           "Color":{"v":"0.000000 0.000000 0.000000 1.000000","t":"chsla4f"},
           "MeasurePos":{"v":"elementDescription",
              "measureWhat":{"v":"TrackPosition"},
              "A":{"v":0},"B":{"v":-35}}},
          {"objType":"Image","visible":{"v":1},
           "position":{"v":"0.500000 0.500000"},
           "MeasurePos":{"v":"elementDescription",
              "measureWhat":{"v":"TrackPosition"},
              "A":{"v":0.5},"B":{"v":25}}},
          {"objType":"Image","visible":{"v":1},
           "position":{"v":"0.250000 0.750000"},
           "MeasurePos":{"v":"elementDescription",
              "measureWhat":{"v":"Nothing"},
              "A":{"v":3},"B":{"v":-35}}}
        ]}]}
    """.trimIndent()

    @Test fun introOverlayMovesOffCanvasWithActualTrackProgress() {
        val node = AveeCompositionGraph.parse(fixture).elements[0]
        assertEquals("intro black ",node.propertyValue("tag"))
        val start=AveeVizAnimation.position(node,0f,172f)
        val during=AveeVizAnimation.position(node,110f,172f)
        assertEquals(.5f,start[0],.0001f)
        assertEquals(.75f,start[1],.0001f)
        assertEquals(.5f,during[0],.0001f)
        // Previously the native renderer ignored TrackPosition, leaving a
        // 5x black overlay at y=.75 for the ENTIRE song.
        assertTrue(during[1] < -10f)
        assertEquals(.75f-35f*(110f/172f),during[1],.0001f)
    }

    @Test fun secondMotionLayerDoesNotBecomeAStaticOverlay() {
        val node=AveeCompositionGraph.parse(fixture).elements[1]
        val middle=AveeVizAnimation.position(node,86f,172f)
        assertEquals(.75f,middle[0],.0001f)
        assertEquals(13f,middle[1],.0001f)
    }

    @Test fun unrelatedMeasureModesRemainUnchanged() {
        val node=AveeCompositionGraph.parse(fixture).elements[2]
        val after=AveeVizAnimation.position(node,110f,172f)
        assertEquals(.25f,after[0],.0001f)
        assertEquals(.75f,after[1],.0001f)
    }

    @Test fun trackProgressIsClampedAndUnknownDurationIsSafe() {
        assertEquals(0f,AveeVizAnimation.playbackProgress(55f,0f),.0001f)
        assertEquals(0f,AveeVizAnimation.playbackProgress(-2f,172f),.0001f)
        assertEquals(1f,AveeVizAnimation.playbackProgress(500f,172f),.0001f)
        assertEquals(0f,AveeVizAnimation.playbackProgress(Float.NaN,172f),.0001f)
    }

    @Test fun shaderUsesOriginalHslAndInvertedTransparencyForMasks() {
        val source=java.io.File("src/main/java/com/eterno/visualizer/AveeGlesImagePass.kt")
            .takeIf { it.isFile }
            ?: java.io.File("app/src/main/java/com/eterno/visualizer/AveeGlesImagePass.kt")
        val code=source.readText()
        assertTrue(code.contains("AveeVizAnimation.position(node,timeSeconds,durationSeconds)"))
        assertTrue(code.contains("InvertedTransparency"))
        assertTrue(code.contains("if(uMaskMode==1)factor=1.-factor"))
        assertTrue(code.contains("vec3 hsl(vec3 c)"))
        assertTrue(code.contains("src.rgb*=hsl(uHSVA.rgb)"))
    }
}
