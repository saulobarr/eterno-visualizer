package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * PixelEffect support and RgbSplit source colors. Fixture values are taken
 * verbatim from the founder's exem.viz (compositions 29 → 30 → 45 and the
 * RgbSplitEffect of composition 1). JVM tests cannot run Adreno GLSL; the
 * shaders are compiled and linked by tools/shaders/check_shaders.py.
 */
class AveeVizPixelEffectTest {
    private val chain = """
    {"objType":"Root","ver":10,"compositions":[
      {"elements":[
        {"objType":"LiquifyEffect","visible":{"v":1},
         "TargetImage":{"v":"composition:1"},
         "intensity":{"v":"Beat 6.7 0.3"}}]},
      {"elements":[
        {"objType":"PixelEffect","visible":{"v":1},
         "blendMode":{"v":"PreMulAlpha"},
         "TargetImage":{"v":"composition:2"},
         "amount":{"v":"Constant 0.7 0.5"},
         "aspectRatio":{"v":"Constant 0.25 0.5"}}]},
      {"elements":[
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"local:art.png"}}]}
    ]}
    """.trimIndent()

    @Test fun pixelEffectIsACompositionEffectAndKeepsTheChainOrdered() {
        val plan = AveeRenderPlanner.compile(AveeCompositionGraph.parse(chain))
        assertEquals(listOf(2, 1, 0), plan.ordered.map { it.index })
        val pixel = plan.ordered[1].elements.single()
        assertEquals("PixelEffect", pixel.type)
        assertEquals(AveePassCoverage.NEEDS_COMPOSITION_FX, AveeRenderCoverage.classify(pixel))
        assertEquals(AveeVizEffectKinds.PIXEL, AveeVizEffectKinds.modeOf("PixelEffect"))
    }

    @Test fun everyEffectTypeInTheFounderFilesHasARunnerPass() {
        // objTypes counted in exem.viz and visualizer_19(2).viz (22/11/2026).
        val effects = listOf("BlurEffect", "EdgeEffect", "MotionBlurEffect", "MirrorEffect",
            "RgbSplitEffect", "PixelEffect", "LiquifyEffect", "FOV")
        for (type in effects) assertTrue(type, AveeVizEffectKinds.isCompositionFx(type))
        assertFalse(AveeVizEffectKinds.isCompositionFx("Image"))
        assertFalse(AveeVizEffectKinds.isCompositionFx("AudioProvider"))
    }

    @Test fun elementKindEnumListsEveryRunnerEffect() {
        val enumTypes = AveeElementKind.values().map { it.type }.toSet()
        assertTrue(enumTypes.containsAll(AveeVizEffectKinds.types))
    }

    @Test fun shaderModesAreUnique() {
        val modes = AveeVizEffectKinds.types.map { AveeVizEffectKinds.modeOf(it) }
        assertEquals(modes.size, modes.toSet().size)
        assertFalse(modes.contains(0)) // 0 is the bypass mode in the shader
    }

    @Test fun pixelCellSizeFollowsAmountAndAspect() {
        val none = AveeVizPixelStyle.of(0f, 1f, 1080, 1920)
        assertEquals(1f, none.cellWidthPx, 1e-4f)
        assertEquals(1f, none.cellHeightPx, 1e-4f)

        val full = AveeVizPixelStyle.of(1f, 1f, 1080, 1920)
        assertEquals(1080f / 8f, full.cellWidthPx, 1e-2f)
        assertEquals(full.cellWidthPx, full.cellHeightPx, 1e-4f)

        // aspect = width / height, square-cell area preserved.
        val tall = AveeVizPixelStyle.of(.7f, .25f, 1080, 1920)
        assertEquals(.25f, tall.cellWidthPx / tall.cellHeightPx, 1e-3f)
        val square = AveeVizPixelStyle.of(.7f, 1f, 1080, 1920)
        assertEquals(square.cellWidthPx * square.cellHeightPx,
            tall.cellWidthPx * tall.cellHeightPx, 1e-1f)
    }

    @Test fun pixelStyleIsMonotonicAndSafeOnBadInput() {
        var last = 0f
        for (i in 0..10) {
            val w = AveeVizPixelStyle.of(i / 10f, 1f, 720, 1280).cellWidthPx
            assertTrue(w >= last); last = w
        }
        val bad = AveeVizPixelStyle.of(Float.NaN, Float.POSITIVE_INFINITY, 0, 0)
        assertTrue(bad.cellWidthPx >= 1f && bad.cellHeightPx >= 1f)
        assertTrue(bad.cellWidthPx.isFinite() && bad.cellHeightPx.isFinite())
    }

    @Test fun pixelStyleReadsTheMeasuredSourceValues() {
        val node = AveeRenderPlanner.compile(AveeCompositionGraph.parse(chain))
            .ordered[1].elements.single()
        assertEquals(AveeVizPixelStyle.of(.7f, .25f, 1080, 1920),
            AveeVizPixelStyle.from(node, 1080, 1920))
        assertEquals(.4f, AveeVizPixelStyle.firstNumber("Beat 0.4 0.3;Constant 0.1 0.0", 9f), 0f)
        assertEquals(9f, AveeVizPixelStyle.firstNumber("", 9f), 0f)
    }

    @Test fun rgbSplitReadsTheThreeSourceColors() {
        val graph = AveeCompositionGraph.parse("""
        {"objType":"Root","ver":10,"compositions":[{"elements":[
          {"objType":"RgbSplitEffect","visible":{"v":1},
           "targetImage":{"v":"composition:0"},
           "splitColor0":{"v":-65536},"splitColor1":{"v":-8448},
           "splitColor2":{"v":-16773121}},
          {"objType":"RgbSplitEffect","visible":{"v":1}}
        ]}]}
        """.trimIndent())
        val (withColors, legacy) = graph.compositions[0].elements
        val style = AveeVizRgbSplitStyle.from(withColors)!!
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 1f), style.colors[0], 1e-6f)
        assertArrayEquals(floatArrayOf(1f, 223f / 255f, 0f, 1f), style.colors[1], 1e-6f)
        // -16773121 = 0xFF000FFF
        assertArrayEquals(floatArrayOf(0f, 15f / 255f, 1f, 1f), style.colors[2], 1e-6f)
        assertNull("older templates keep the legacy red/blue split",
            AveeVizRgbSplitStyle.from(legacy))
    }
}
