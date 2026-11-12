package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeVizSourceReconstructionTest {
    private val source = """
    {"objType":"Root","ver":10,"compositions":[
      {"elements":[{"objType":"BlurEffect","visible":{"v":1},
        "blurRadius":{"v":0},"blurMultiplier":{"v":2.5},
        "1layerColor":{"v":-1507328},
        "2layerColor":{"v":-7065207},
        "3layerColor":{"v":-3552823},
        "1layerScale":{"v":"1 1"},
        "2layerScale":{"v":"1 1"},
        "3layerScale":{"v":"0 0"}}]},
      {"elements":[{"objType":"Image","visible":{"v":1},
        "customImage":{"v":"local:1000360591"},
        "MaskImage":{"v":""},
        "scale":{"v":"1.000000 1.000000"},
        "Color":{"v":"0 0 .129412 1"}}]},
      {"elements":[
        {"objType":"Bars","visible":{"v":1},
          "audioProviderIndex":{"v":6},
          "ShapePath":{"v":"Circle"},
          "Segment1":{"v":"Line","colorFrom":{"v":-1},
              "colorTo":{"v":-1}},
          "scale":{"v":"0.37 0.37"},
          "minHeightScale":{"v":0.009}},
        {"objType":"Bars","visible":{"v":1},
          "audioProviderIndex":{"v":5},
          "ShapePath":{"v":"Circle"},
          "Segment1":{"v":"Line","colorFrom":{"v":-16777216},
              "colorTo":{"v":-16777216}},
          "scale":{"v":"0.37 0.37"},
          "minHeightScale":{"v":0.009}}
      ]},
      {"elements":[{"objType":"Text","visible":{"v":1},
          "text":{"v":"{TimeCurrent}"}}]},
      {"elements":[
        {"objType":"Image","visible":{"v":1},"blendMode":{"v":"Add"},
         "customImage":{"v":"local:1000993067"},
         "MaskImage":{"v":"composition:18"},
         "scale":{"v":"0.465 0.375"}}
      ]},
      {"elements":[{"objType":"Particles","visible":{"v":1},
        "customImage":{"v":"internalres:particle_circle_w_a_64"}}]}
    ]}
    """.trimIndent()

    @Test fun recreationIsAnIndependentPlanPreservingOriginalScene(){
        val graph=AveeCompositionGraph.parse(source)
        val baseline=graph.unchangedSceneJson()
        val plan=AveeVizReconstructionPlanner.create(graph)
        assertEquals("local:1000360591",
            plan.background?.propertyValue("customImage"))
        assertEquals("local:1000993067",
            plan.foreground?.propertyValue("customImage"))
        assertEquals(2,plan.bars.size)
        assertEquals(1,plan.particles.size)
        assertEquals(1,plan.text.size)
        assertEquals(2,plan.glowColors.size)
        assertEquals(2,plan.glowBars.size)
        assertEquals(baseline,graph.unchangedSceneJson())
        assertEquals("composition:18",plan.foreground?.propertyValue("MaskImage"))
    }

    @Test fun licensedColorFromAveeBlurBecomesReversiblePremultipliedBarGlow(){
        val plan=AveeVizReconstructionPlanner.create(
            AveeCompositionGraph.parse(source))
        assertTrue(plan.glowColors.first() != -1)
        for(glow in plan.glowBars){
            val segment=glow.rawProperty("Segment1")
            val from=segment?.optJSONObject("colorFrom")?.optInt("v")
            assertNotNull(from)
            assertTrue(from!= -1)
            assertEquals(from,segment?.optJSONObject("colorTo")?.optInt("v"))
            assertTrue((glow.propertyValue("minHeightScale")
                ?.toFloatOrNull() ?: 0f)>=.018f)
        }
        val original=AveeCompositionGraph.parse(source)
        assertEquals(-1,original.compositions[2].elements[0]
            .rawProperty("Segment1")?.optJSONObject("colorFrom")?.optInt("v"))
    }

    @Test fun disabledReferenceNodesAndMissingBackgroundDoNotCreateFakeAsset(){
        val empty=AveeCompositionGraph.parse(
            """{"objType":"Root","ver":10,"compositions":[{"elements":[
               {"objType":"Image","visible":{"v":0},
                "customImage":{"v":"local:private.png"}}]}]}""")
        val p=AveeVizReconstructionPlanner.create(empty)
        assertNull(p.background)
        assertNull(p.foreground)
        assertEquals(0,p.totalElements)
        assertTrue(p.glowBars.isEmpty())
    }

    @Test fun reconstructedModeDoesNotChangeNormalDefaultOrLoseProjectSelection(){
        assertEquals(AveeVizDebugMode.NORMAL,AveeVizDebugMode.of(0))
        assertEquals(7,AveeVizDebugMode.SOURCE_RECONSTRUCTION.ordinal)
        val s=VisualizerSettings(
            nativeVizPreviewEnabled=true,
            nativeVizDebugMode=AveeVizDebugMode.SOURCE_RECONSTRUCTION.ordinal)
        val serialized=VisualizerProjectStore.serialize(s)
        val restored=VisualizerProjectStore.deserialize(serialized)
        assertEquals(AveeVizDebugMode.SOURCE_RECONSTRUCTION.ordinal,
            restored.nativeVizDebugMode)
    }

    @Test fun reconstructionIsOptInNotTheNativeDAGRenderer(){
        fun code(name:String):String{
            val root=java.io.File("src/main/java/com/eterno/visualizer/$name")
            return (if(root.isFile) root else
                java.io.File("app/src/main/java/com/eterno/visualizer/$name"))
                .readText()
        }
        val runner=code("AveeGlesCompositionRunner.kt")
        assertTrue(runner.contains(
            "debugMode==AveeVizDebugMode.SOURCE_RECONSTRUCTION"))
        assertTrue(runner.contains("sourceReconstruction.render("))
        val paint=code("AveeGlesSourceReconstruction.kt")
        assertTrue(paint.contains("plan.background"))
        assertTrue(paint.contains("plan.bars"))
        assertTrue(paint.contains("plan.foreground"))
        assertTrue(paint.contains("plan.text"))
        assertTrue(paint.contains("plan.particles"))
    }
}
