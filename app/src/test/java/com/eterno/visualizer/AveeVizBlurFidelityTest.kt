package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeVizBlurFidelityTest {
    private val fixture = """
    {"objType":"Root","ver":10,"compositions":[
      {"elements":[
        {"objType":"BlurEffect","visible":{"v":1},
         "sourceCompositionIndex":{"v":4},
         "blurRadius":{"v":0},"blurMultiplier":{"v":2.5},
         "showUnblurredContentUnder":{"v":1},
         "showUnblurredContent":{"v":0},
         "1layerScale":{"v":"1.000000 1.000000"},
         "2layerScale":{"v":"1.000000 1.000000"},
         "3layerScale":{"v":"0.000000 0.000000"},
         "1layerColor":{"v":-1507328},
         "2layerColor":{"v":-7065207},
         "3layerColor":{"v":-3552823}}
      ]},
      {"elements":[
        {"objType":"BlurEffect","visible":{"v":1},
         "sourceCompositionIndex":{"v":5},
         "blurRadius":{"v":1.725},"blurMultiplier":{"v":3.0},
         "showUnblurredContentUnder":{"v":1},
         "showUnblurredContent":{"v":0},
         "1layerScale":{"v":"1.000000 1.000000"},
         "2layerScale":{"v":"1.000000 1.000000"},
         "3layerScale":{"v":"0.000000 0.000000"},
         "1layerColor":{"v":-16777216},
         "2layerColor":{"v":-16777216},
         "3layerColor":{"v":-16777216}}
      ]},
      {"elements":[
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:black"},
         "Shape":{"v":"Circle"},"scale":{"v":"0.375000 0.375000"}}
      ]}
    ]}
    """.trimIndent()

    @Test fun redPurpleAndUnderContentArePreservedFromAveeBlur() {
        val original=AveeCompositionGraph.parse(fixture)
        val node=original.compositions[0].elements[0]
        val style=AveeVizBlurStyle.from(node)
        assertEquals(0f,style.radius,0.001f)
        assertEquals(2.5f,style.multiplier,0.001f)
        assertTrue(style.showOriginalUnder)
        assertFalse(style.showOriginalOver)
        assertEquals(3,style.layers.size)
        assertTrue(style.layers[0].red > .9f)
        assertEquals(0f,style.layers[0].green,.001f)
        assertEquals(0f,style.layers[0].blue,.001f)
        assertTrue(style.layers[1].red > .5f)
        assertTrue(style.layers[1].blue > .45f)
        assertTrue(style.layers[0].enabled)
        assertTrue(style.layers[1].enabled)
        assertFalse(style.layers[2].enabled)
    }

    @Test fun blackBlurLayersDoNotEraseTheUnblurredSource() {
        val n=AveeCompositionGraph.parse(fixture).compositions[1].elements[0]
        val style=AveeVizBlurStyle.from(n)
        assertTrue(style.showOriginalUnder)
        assertEquals(1.725f,style.radius,.001f)
        assertEquals(3f,style.multiplier,.001f)
        assertTrue(style.layers.all {
            it.red == 0f && it.green == 0f && it.blue == 0f
        })
    }

    @Test fun sourceGraphRemainsLosslessAfterFidelityAnalysis() {
        val graph=AveeCompositionGraph.parse(fixture)
        val before=graph.unchangedSceneJson()
        repeat(10) {
            AveeVizBlurStyle.from(graph.compositions[0].elements[0])
            AveeVizBlurStyle.from(graph.compositions[1].elements[0])
        }
        assertEquals(before,graph.unchangedSceneJson())
        assertEquals("Circle",graph.compositions[2]
            .elements[0].propertyValue("Shape"))
    }

    @Test fun gpuShadersUseSourceLayerColorsAndGeometricCircleClip() {
        fun source(name: String): String {
            val first=java.io.File("src/main/java/com/eterno/visualizer/$name")
            val file=if(first.isFile) first
                else java.io.File("app/src/main/java/com/eterno/visualizer/$name")
            return file.readText()
        }
        val effect=source("AveeGlesEffectPass.kt")
        assertTrue(effect.contains("AveeVizBlurStyle.from(node)"))
        assertTrue(effect.contains("uBlurColor0"))
        assertTrue(effect.contains("uBlurSizes"))
        assertTrue(effect.contains("uBlurShowUnder"))
        assertTrue(effect.contains("sampledBlur"))
        val image=source("AveeGlesImagePass.kt")
        assertTrue(image.contains("uShapeCircle"))
        assertTrue(image.contains("dot(uv-.5,uv-.5)>.25"))
    }
}
