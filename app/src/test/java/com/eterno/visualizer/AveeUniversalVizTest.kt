package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Four real user VIZ files have 22/23/29/32 compositions and contain mixed
 * effect families. These synthetic graphs verify no effect type is filtered.
 */
class AveeUniversalVizTest {
    @Test fun importsNewAndUnknownEffectsWithoutDiscardingThem() {
        val types = listOf(
            "Image", "Bars", "Particles", "AudioProvider", "BlurEffect",
            "MotionBlurEffect", "RgbSplitEffect", "Text", "MirrorEffect",
            "EdgeEffect", "AppLogo", "LiquifyEffect", "ColorCorrection", "FOV",
            "FutureShaderOf2027"
        )
        val comps = (0 until 32).joinToString(",") { index ->
            val t = types[index % types.size]
            """{"elements":[{"objType":"$t",
                "visible":{"v":1,"t":"b"},
                "blendMode":{"v":"Add","t":"sel"},
                "customNested":{"v":"myFX","intensity":{"v":0.86,"t":"f 0 2"}},
                "unknownShaderParam":{"v":"keep_me_$index"}}]}"""
        }
        val raw = """{"objType":"Root","ver":10,"compositions":[$comps]}"""
        val graph = AveeCompositionGraph.parse(raw)
        assertEquals(32, graph.compositions.size)
        assertEquals(32, graph.elements.size)
        assertTrue(graph.elements.any { it.type == "LiquifyEffect" })
        assertTrue(graph.elements.any { it.type == "FOV" })
        assertTrue(graph.elements.any { it.type == "FutureShaderOf2027" })
        val again = AveeCompositionGraph.parse(graph.unchangedSceneJson())
        assertEquals(graph.elements.map { it.type }, again.elements.map { it.type })
        assertEquals("keep_me_31", again.elements[31].propertyValue("unknownShaderParam"))
    }

    @Test fun editsPreserveAllOtherNestedPropertiesAndDoNotChangeSource() {
        val source = """{"objType":"Root","ver":10,"compositions":[
            {"elements":[{"objType":"Bars","visible":{"v":1,"t":"b"},
              "scale":{"v":"0.370000 0.370000","t":"f2 0 1"},
              "ShapePath":{"v":"Circle","segments":{"v":75,"t":"i 1 512"}},
              "blendMode":{"v":"Screen","t":"sel"}}]},
            {"elements":[{"objType":"LiquifyEffect",
              "intensity":{"v":0.3,"t":"f 0 1"},
              "noise":{"v":0.1,"t":"f 0 1"}}]}
        ]}"""
        val toggled = AveeSceneEditStore.applyEditToJson(
            source,0,0,listOf("visible"),"0")
        val altered = AveeSceneEditStore.applyEditToJson(
            toggled,0,0,listOf("ShapePath","segments"),"114")
        val a = AveeCompositionGraph.parse(altered)
        assertEquals(0,a.elements[0].rawProperty("visible")!!.getInt("v"))
        assertEquals(114,a.elements[0].rawProperty("ShapePath")!!
            .getJSONObject("segments").getInt("v"))
        assertEquals("Screen",a.elements[0].blendMode)
        assertEquals("0.370000 0.370000",a.elements[0].propertyValue("scale"))
        assertEquals(0.3,a.elements[1].rawProperty("intensity")!!.getDouble("v"),0.0)
        val original = AveeCompositionGraph.parse(source)
        assertTrue(original.elements[0].visible)
        assertEquals(75,original.elements[0].rawProperty("ShapePath")!!
            .getJSONObject("segments").getInt("v"))
    }

    @Test fun importNameHashSupportsWeirdAndUntrustedFilenamesWithoutZipSlip() {
        val names = listOf(
            "visualizer_v318.json","TrenTechtamil32.json",
            "21548 (1)null","1000270743","8",
            "../escape.png","nested/asset.png","scene (7).json"
        )
        val outputs = names.map { AveeFullVizArchive.safeDiskName(it) }
        assertEquals(names.size, outputs.toSet().size)
        outputs.forEach { output ->
            assertTrue(output.matches(Regex("[a-f0-9]{64}\\.dat")))
            assertFalse(output.contains('/'))
            assertFalse(output.contains(".."))
        }
    }

    @Test fun editablePropertiesExposeNestedEffectTuningAndVisibility() {
        val src = """{"objType":"Root","ver":"10","compositions":[
            {"elements":[{"objType":"LiquifyEffect",
              "visible":{"v":1,"t":"b"},
              "ShapePath":{"v":"Circle",
                "control":{"v":0.45,"t":"f 0 2"}},
              "warp":{"v":"spiral","control":{"v":0.4,"t":"f"}}}]}]}"""
        val node = AveeCompositionGraph.parse(src).elements.single()
        val props = AveePropertyInspector.properties(node)
        assertTrue(props.any { it.path == listOf("visible") })
        assertTrue(props.any { it.path == listOf("ShapePath","control") &&
            it.value == "0.45" })
        assertTrue(props.any { it.path == listOf("warp","control") })
    }

    @Test fun sceneRuntimeCountsOnlyVisibleBarsAndUsesImportedScale() {
        val graph = AveeCompositionGraph.parse(
            """{"objType":"Root","ver":10,"compositions":[{"elements":[
              {"objType":"Bars","visible":{"v":1},"scale":{"v":"0.370000 0.370000"}},
              {"objType":"Bars","visible":{"v":1},"scale":{"v":"0.370000 0.370000"}},
              {"objType":"Bars","visible":{"v":0},"scale":{"v":"0.370000 0.370000"}},
              {"objType":"Bars","visible":{"v":1},"scale":{"v":"0.370000 0.370000"}}
            ]}]}""")
        val state = AveeVizRuntimeDescriptor.fromGraph(graph)
        assertEquals(3,state.ringCount)
        assertEquals(1f,state.ringScale,0.001f)
        val hidden = AveeCompositionGraph.parse(AveeSceneEditStore.applyEditToJson(
            graph.unchangedSceneJson(),0,1,listOf("visible"),"0"))
        assertEquals(2,AveeVizRuntimeDescriptor.fromGraph(hidden).ringCount)
    }
}
