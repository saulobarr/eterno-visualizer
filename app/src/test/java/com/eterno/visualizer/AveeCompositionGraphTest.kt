package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeCompositionGraphTest {
    private val scene = """
        {
          "objType": "Root",
          "ver": "10",
          "compositions": [
            {"objType": "Composition", "elements": [
              {"objType": "AudioProvider", "customFeature": {"v": "a"}},
              {"objType": "Image", "visible": {"v": 0},
                "blendMode": {"v": "Screen"},
                "position": {"v": "0.25 0.75"}, "customImage": {"v": "9"}}
            ]},
            {"objType": "Composition", "elements": [
              {"objType": "Bars", "visible": {"v": 1},
                "ShapePath": {"v": "Circle", "radius": {"v": 0.42}},
                "customKeyframe": {"v": "preserve-everything"}}
            ]},
            {"objType": "Composition", "elements": []}
          ]
        }
    """.trimIndent()

    @Test fun preservesEveryCompositionAndElementOrderIncludingEmptyOnes() {
        val graph = AveeCompositionGraph.parse(scene)
        assertEquals(3, graph.compositions.size)
        assertEquals(3, graph.elements.size)
        assertEquals(0, graph.compositions[2].elements.size)
        assertEquals(listOf("AudioProvider", "Image", "Bars"),
            graph.elements.map { it.type })
        assertEquals(0, graph.elements[1].compositionIndex)
        assertEquals(1, graph.elements[1].elementIndex)
        assertEquals(1, graph.elements[2].compositionIndex)
        assertEquals(0, graph.elements[2].elementIndex)
    }

    @Test fun retainsHiddenNodesBlendModesAssetIdsAndUnknownProperties() {
        val graph = AveeCompositionGraph.parse(scene)
        val hiddenImage = graph.elements[1]
        assertFalse(hiddenImage.visible)
        assertEquals("Screen", hiddenImage.blendMode)
        assertEquals("9", hiddenImage.propertyValue("customImage"))
        assertEquals("0.25 0.75", hiddenImage.propertyValue("position"))
        assertEquals("preserve-everything", graph.elements[2]
            .rawProperty("customKeyframe")?.optString("v"))
        val again = AveeCompositionGraph.parse(graph.unchangedSceneJson())
        assertEquals(graph.elements.map { it.type }, again.elements.map { it.type })
        assertFalse(again.elements[1].visible)
        assertEquals("0.42", again.elements[2]
            .rawProperty("ShapePath")?.optJSONObject("radius")?.opt("v").toString())
    }

    @Test fun allFifteenKnownElementKindsAreRepresentedWithoutFiltering() {
        val types = AveeElementKind.values().map { it.type }.toSet()
        assertEquals(15, types.size)
        assertTrue(types.containsAll(listOf(
            "Image", "AudioProvider", "Bars", "Particles", "Text",
            "BlurEffect", "MotionBlurEffect", "RgbSplitEffect", "PixelEffect",
            "EdgeEffect", "MirrorEffect", "AppLogo", "ColorCorrection",
            "FOV", "LiquifyEffect"
        )))
    }

    @Test fun exposesUnknownNestedParametersWithoutFlatteningSource() {
        val g = AveeCompositionGraph.parse(scene)
        val properties = AveePropertyInspector.properties(g.elements[2])
        assertTrue(properties.any {
            it.path == listOf("ShapePath", "radius") && it.value == "0.42"
        })
        assertTrue(properties.any {
            it.path == listOf("customKeyframe") &&
                it.value == "preserve-everything"
        })
        assertTrue(properties.any { it.path == listOf("visible") })
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesUnsupportedSceneSchemaRatherThanGuessing() {
        AveeCompositionGraph.parse("""{"objType":"Root","ver":"8","compositions":[]}""")
    }
}
