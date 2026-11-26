package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AveeVizIntroCurtainTest {

    private fun imageNode(
        scale: String = "4.0 4.0",
        color: String = "0.0 0.0 0.0 1.0",
        measurePosWhat: String = "TrackPosition",
        measureScale: JSONObject? = null
    ): AveeGraphNode {
        val raw = JSONObject().apply {
            put("typeName", JSONObject().put("v", "Image"))
            put("visible", JSONObject().put("v", 1))
            put("customImage", JSONObject().put("v", "internalres:particle_circle_blur4"))
            put("scale", JSONObject().put("v", scale))
            put("Color", JSONObject().put("v", color))
            if (measurePosWhat.isNotEmpty()) {
                put("MeasurePos", JSONObject().apply {
                    put("measureWhat", JSONObject().put("v", measurePosWhat))
                    put("A", JSONObject().put("v", 0.5))
                    put("B", JSONObject().put("v", 25.0))
                })
            }
            if (measureScale != null) put("MeasureScale", measureScale)
        }
        return AveeGraphNode(
            compositionIndex = 5,
            elementIndex = 3,
            type = "Image",
            visible = true,
            blendMode = "Alpha",
            properties = raw
        )
    }

    @Test
    fun detectsAndSkipsTrackPositionBlackIntroCurtainWhenEnabled() {
        val curtain = imageNode()
        assertTrue(AveeVizDebugRules.isIntroDarkCurtain(curtain))
        assertTrue(AveeVizDebugRules.skipImage(curtain, AveeVizDebugMode.NORMAL, suppressIntroCurtain = true))
        assertFalse(AveeVizDebugRules.skipImage(curtain, AveeVizDebugMode.NORMAL, suppressIntroCurtain = false))
    }

    @Test
    fun doesNotSkipStaticDarkOverlayWhenNotTrackPositionIntro() {
        val staticGlow = imageNode(measurePosWhat = "Nothing")
        assertFalse(AveeVizDebugRules.isIntroDarkCurtain(staticGlow))
        assertFalse(AveeVizDebugRules.skipImage(staticGlow, AveeVizDebugMode.NORMAL, suppressIntroCurtain = true))
        assertTrue(AveeVizDebugRules.skipImage(staticGlow, AveeVizDebugMode.NO_DARK_OVERLAYS, suppressIntroCurtain = false))
    }

    @Test
    fun trackPositionMeasureScaleAnimatesDeterministicallyByMediaProgress() {
        val measureScale = JSONObject().apply {
            put("measureWhat", JSONObject().put("v", "TrackPosition"))
            put("A", JSONObject().put("v", 1.0))
            put("B", JSONObject().put("v", 0.5))
        }
        val node = imageNode(scale = "0.0 1.0", measureScale = measureScale)
        val atStart = AveeVizAnimation.scale(node, timeSeconds = 0f, durationSeconds = 100f)
        val atHalf = AveeVizAnimation.scale(node, timeSeconds = 50f, durationSeconds = 100f)
        assertEquals(0f, atStart[0], 1e-4f)
        assertEquals(1f, atStart[1], 1e-4f)
        assertEquals(0.5f, atHalf[0], 1e-4f)
        assertEquals(1.25f, atHalf[1], 1e-4f)
    }

    @Test
    fun settingsPersistVizSkipIntroCurtainDefaultAndToggle() {
        assertTrue(VisualizerSettings().vizSkipIntroCurtain)
        val json = VisualizerProjectStore.serialize(VisualizerSettings(vizSkipIntroCurtain = false))
        val restored = VisualizerProjectStore.deserialize(json)
        assertFalse(restored.vizSkipIntroCurtain)
    }
}
