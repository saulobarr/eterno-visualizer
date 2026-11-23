package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeRenderPlanTest {
    @Test fun nestedCompositionGraphResolvesDependenciesBeforeConsumers() {
        val json = """
        {"objType":"Root","ver":10,"compositions":[
          {"elements":[{"objType":"MotionBlurEffect","visible":{"v":1},
            "TargetImage":{"v":"composition:1"}},
            {"objType":"Image","visible":{"v":1},
             "customImage":{"v":"local:logo.png"}}]},
          {"elements":[{"objType":"RgbSplitEffect","visible":{"v":1},
            "targetImage":{"v":"composition:2"}}]},
          {"elements":[{"objType":"BlurEffect","visible":{"v":1},
            "sourceCompositionIndex":{"v":3}}]},
          {"elements":[{"objType":"Image","visible":{"v":1},
            "customImage":{"v":"composition:4"}}]},
          {"elements":[{"objType":"Bars","visible":{"v":1},
            "ShapePath":{"v":"Circle"},
            "Segment1":{"v":"Line"},"audioProviderIndex":{"v":4}}]},
          {"elements":[{"objType":"Image","visible":{"v":1},
            "customImage":{"v":"local:unused.png"}}]}
        ]}
        """.trimIndent()
        val p=AveeRenderPlanner.compile(AveeCompositionGraph.parse(json))
        assertEquals(listOf(4,3,2,1,0),p.ordered.map { it.index })
        assertEquals(listOf(5),p.unreachableCompositionIndices)
        assertTrue(p.unresolvedReferences.isEmpty())
        assertEquals(6,p.totalVisibleElements)
        assertEquals(AveePassCoverage.BARS_CIRCLE,
            AveeRenderCoverage.classify(p.ordered[0].elements[0]))
        // MotionBlur and RgbSplit are ported from AVRX; Blur is still approximate.
        assertEquals(mapOf("BlurEffect" to 1),AveeRenderCoverage.unimplementedByType(p))
    }

    @Test fun hiddenElementsDontPullInUnrelatedCompositions() {
        val json = """
        {"objType":"Root","ver":10,"compositions":[
         {"elements":[{"objType":"Image","visible":{"v":0},
             "customImage":{"v":"composition:1"}}]},
         {"elements":[{"objType":"Particles","visible":{"v":1}}]}
        ]}
        """.trimIndent()
        val p=AveeRenderPlanner.compile(AveeCompositionGraph.parse(json))
        assertEquals(listOf(0),p.ordered.map { it.index })
        assertEquals(listOf(1),p.unreachableCompositionIndices)
        assertEquals(0,p.totalVisibleElements)
    }

    @Test fun invalidOrCyclicReferencesProduceDiagnosticsInsteadOfInfiniteRecursion() {
        val broken="""
        {"objType":"Root","ver":10,"compositions":[
        {"elements":[
          {"objType":"Image","customImage":{"v":"composition:1"}},
          {"objType":"Image","customImage":{"v":"composition:99"}}]},
        {"elements":[{"objType":"Image","customImage":{"v":"composition:0"}}]}
        ]}
        """.trimIndent()
        val result=AveeRenderPlanner.compile(AveeCompositionGraph.parse(broken))
        assertEquals(2,result.ordered.size)
        assertTrue(result.feedbackReferences.any { it.contains("Composição") })
        assertTrue(result.unresolvedReferences.any { it.contains("composition:99") })
        assertTrue(result.ordered.first().dependencies.none {
            it.targetComposition == result.ordered.last().index
        })
    }

    @Test fun allPreservedEffectTypesAreReportableWithoutPretendingToRenderThem() {
        val types = listOf("Image","Bars","Particles","Text","LiquifyEffect",
            "MotionBlurEffect","MirrorEffect","ColorCorrection","FOV","FutureFX")
        val elements = types.joinToString(",") { type ->
            """{"objType":"$type","visible":{"v":1},
                "ShapePath":{"v":"Circle"}}"""
        }
        val graph=AveeCompositionGraph.parse(
            """{"objType":"Root","ver":10,"compositions":[{"elements":[$elements]}]}""")
        val p=AveeRenderPlanner.compile(graph)
        val uncovered=AveeRenderCoverage.unimplementedByType(p)
        // Ported (MotionBlur) and covered (Image, circle Bars) types drop out.
        assertEquals(7,uncovered.values.sum())
        assertFalse(uncovered.containsKey("MotionBlurEffect"))
        assertTrue(uncovered.containsKey("LiquifyEffect"))
        assertTrue(uncovered.containsKey("FutureFX"))
        assertFalse(uncovered.containsKey("Image"))
        assertFalse(uncovered.containsKey("Bars"))
    }

    @Test fun feedbackCyclesDoNotInvalidateUnrelatedVisibleElements() {
        val data = """
        {"objType":"Root","ver":10,"compositions":[
           {"elements":[
             {"objType":"Image","visible":{"v":1},
                "customImage":{"v":"composition:1"}},
             {"objType":"Image","visible":{"v":1},
                "customImage":{"v":"local:background.png"}}]},
           {"elements":[
             {"objType":"Image","visible":{"v":1},
                "customImage":{"v":"composition:0"}},
             {"objType":"Bars","visible":{"v":1},
                "ShapePath":{"v":"Circle"}}]}
        ]}
        """.trimIndent()
        val graph=AveeCompositionGraph.parse(data)
        val p=AveeRenderPlanner.compile(graph)
        assertEquals(listOf(1,0),p.ordered.map { it.index })
        assertEquals(1,p.feedbackReferences.size)
        assertTrue(p.unresolvedReferences.isEmpty())
        assertEquals(4,p.totalVisibleElements)
        // The file still has its original reference; only the render order
        // suppresses the feedback edge for this frame.
        assertEquals("composition:0",
            graph.compositions[1].elements[0].propertyValue("customImage"))
    }

    @Test fun nativeVizPreviewDisabledByDefaultAndPersistsWhenEnabled() {
        val default=VisualizerSettings()
        assertFalse(default.nativeVizPreviewEnabled)
        val copy=default.copy(nativeVizPreviewEnabled=true,
            referenceScenePath="/data/user/0/app/files/avee_scene_archives/id/scene.json")
        val serialized=VisualizerProjectStore.serialize(copy)
        val recovered=VisualizerProjectStore.deserialize(serialized)
        assertTrue(recovered.nativeVizPreviewEnabled)
        assertEquals(copy.referenceScenePath,recovered.referenceScenePath)
    }
}
