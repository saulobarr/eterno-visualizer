package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AveeVizGpuDiagnosticsTest {
    private val raw = """
      {"objType":"Root","ver":10,"compositions":[{"elements":[
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:particle_circle_blur4"},
         "Color":{"v":"0.000000 0.000000 0.000000 1.000000"},
         "scale":{"v":"5.000000 5.000000"}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:vignette80"},
         "Color":{"v":"0.000000 0.000000 0.000000 1.000000"},
         "scale":{"v":"1.000000 1.000000"}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"local:1000360591"},
         "Color":{"v":"0.000000 0.000000 0.129412 1.000000"},
         "scale":{"v":"1.000000 1.000000"}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:particle_circle_blur4"},
         "Color":{"v":"0.000000 0.000000 1.000000 1.000000"},
         "scale":{"v":"3.000000 3.000000"}},
        {"objType":"Image","visible":{"v":1},
         "customImage":{"v":"internalres:white"},
         "MaskImage":{"v":"composition:14"},
         "Color":{"v":"0.000000 0.000000 0.000000 1.000000"},
         "scale":{"v":"1.000000 1.000000"}}
      ]}]}
    """.trimIndent()

    @Test fun darkIntroBisectOnlySuppressesKnownLargeBlackDisks() {
        val g=AveeCompositionGraph.parse(raw)
        val nodes=g.elements
        val mode=AveeVizDebugMode.NO_DARK_OVERLAYS
        assertTrue(AveeVizDebugRules.skipImage(nodes[0],mode))
        assertFalse(AveeVizDebugRules.skipImage(nodes[1],mode))
        assertFalse(AveeVizDebugRules.skipImage(nodes[2],mode))
        assertFalse(AveeVizDebugRules.skipImage(nodes[3],mode))
        assertTrue(nodes.all { !AveeVizDebugRules.skipImage(it,
            AveeVizDebugMode.NORMAL) })
    }

    @Test fun modeSwitchesAreTemporaryAndDoNotRewriteTheScene() {
        val g=AveeCompositionGraph.parse(raw)
        val original=g.unchangedSceneJson()
        assertTrue(AveeVizDebugRules.skipImage(g.elements[1],
            AveeVizDebugMode.NO_VIGNETTES))
        assertTrue(AveeVizDebugRules.ignoreMask(AveeVizDebugMode.NO_MASKS))
        // Never draw a black fullscreen masked image *without* its mask.
        assertTrue(AveeVizDebugRules.skipImage(g.elements[4],
            AveeVizDebugMode.NO_MASKS))
        assertFalse(AveeVizDebugRules.skipImage(g.elements[2],
            AveeVizDebugMode.NO_MASKS))
        assertTrue(AveeVizDebugRules.bypassFx(AveeVizDebugMode.BYPASS_FX))
        assertTrue(AveeVizDebugRules.neutralTint(AveeVizDebugMode.NEUTRAL_TINT))
        assertFalse(AveeVizDebugRules.ignoreMask(AveeVizDebugMode.NORMAL))
        assertEquals(original,g.unchangedSceneJson())
        assertEquals("0.000000 0.000000 0.129412 1.000000",
            g.elements[2].propertyValue("Color"))
    }

    @Test fun gpuMetricsDistinguishMissingVisiblePixelsFromSuccessfulCalls() {
        val black=AveeVizPassStats(7,0f,0f,1f,1f,0f,1f)
        assertTrue(black.likelyBlack)
        assertTrue(black.description().contains("ESCURA"))
        val barelyVisible=AveeVizPassStats(6,.002f,.08f,.5f,.8f,.1f,.4f)
        assertFalse(barelyVisible.likelyBlack)
        assertTrue(barelyVisible.description().contains("pico"))
        val invisible=AveeVizPassStats(2,.001f,.5f,.1f,.8f,.001f,.1f)
        assertTrue(invisible.likelyBlack)
    }

    @Test fun snapshotsReportDependencyOrderAndDarkDropWithoutExposingPhonePath() {
        val a=AveeVizPassStats(6,.18f,.65f,.8f,1f,.7f,.9f)
        val b=AveeVizPassStats(5,.025f,.2f,.5f,.8f,.3f,.5f)
        val c=AveeVizPassStats(0,0f,.001f,1f,1f,0f,1f)
        val snapshot=AveeVizFrameSnapshot(
            scenePath="/data/user/0/com.eterno.visualizer/files/private/scene.json",
            selectedComposition=0, mode=AveeVizDebugMode.NORMAL,
            timeSeconds=52f, stats=listOf(a,b,c),
            problems=listOf("Máscara sem fonte"))
        assertEquals(1,snapshot.emptyCount)
        assertEquals(6 to 0,snapshot.biggestDrop)
        val text=snapshot.asText()
        assertTrue(text.contains("C7 → C6 → C1"))
        assertTrue(text.contains("Tempo da música: 52s"))
        assertTrue(text.contains("Máscara sem fonte"))
        assertFalse(text.contains("/data/user/0/"))
    }

    @Test fun oldProjectPreservesNormalDebugModeByDefault() {
        val old=VisualizerSettings()
        assertEquals(0,old.nativeVizDebugMode)
        val saved=VisualizerProjectStore.serialize(
            old.copy(nativeVizDebugMode=AveeVizDebugMode.BYPASS_FX.ordinal))
        assertEquals(AveeVizDebugMode.BYPASS_FX.ordinal,
            VisualizerProjectStore.deserialize(saved).nativeVizDebugMode)
        assertEquals(AveeVizDebugMode.NORMAL,AveeVizDebugMode.of(-100))
        assertEquals(AveeVizDebugMode.NORMAL,AveeVizDebugMode.of(500))
    }

    @Test fun probeRequestsHaveMonotonicIdsAndClearLastSnapshot() {
        val previous=AveeVizDebugStore.currentRequest()
        val next=AveeVizDebugStore.request()
        assertEquals(previous+1,next)
        assertNull(AveeVizDebugStore.snapshot.value)
    }
}
