package com.eterno.visualizer.scene

import com.eterno.visualizer.StudioPreset
import com.eterno.visualizer.StudioScene
import com.eterno.visualizer.VisualizerProjectStore
import com.eterno.visualizer.VisualizerSettings
import org.junit.Assert.*
import org.junit.Test

/** The CPU side of the scene renderer (bloco 2). GLSL is compiled/linked by check_shaders.py. */
class SceneRenderSupportTest {
    private val ramp = FloatArray(64) { it / 63f }

    @Test fun lineBarsGoFromBassOnTheLeftToHighs() {
        val out = FloatArray(SceneRenderer.MAX_BARS)
        SceneBarLevels.fill(ramp, 10, mirrored = false, out)
        assertEquals(0f, out[0], 1e-6f)
        assertEquals(1f, out[9], 1e-6f)
        for (i in 1 until 10) assertTrue(out[i] >= out[i - 1])
        for (i in 10 until out.size) assertEquals(0f, out[i], 0f)   // unused bars are zero
    }

    @Test fun mirroredBarsHaveBassInTheMiddleAndEqualHalves() {
        val out = FloatArray(SceneRenderer.MAX_BARS)
        SceneBarLevels.fill(ramp, 9, mirrored = true, out)
        assertEquals(0f, out[4], 1e-6f)
        for (i in 0 until 4) assertEquals(out[i], out[8 - i], 1e-6f)
        assertEquals(1f, out[0], 1e-6f)
    }

    @Test fun barLevelsAreSafeOnBadInput() {
        val out = FloatArray(SceneRenderer.MAX_BARS)
        val bad = FloatArray(64) { if (it % 2 == 0) Float.NaN else 5f }
        SceneBarLevels.fill(bad, 300, mirrored = false, out)          // clamped to MAX_BARS
        for (v in out) assertTrue(v in 0f..1f)
        SceneBarLevels.fill(FloatArray(0), 16, mirrored = true, out)
        for (v in out) assertEquals(0f, v, 0f)
    }

    @Test fun hsvMatchesKnownColors() {
        assertArrayEquals(floatArrayOf(1f, 1f, 1f), SceneColor.hsv(.3f, 0f, 1f).copyOf(), 1e-6f)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f), SceneColor.hsv(0f, 1f, 1f).copyOf(), 1e-6f)
        assertArrayEquals(floatArrayOf(0f, 1f, 0f), SceneColor.hsv(1f / 3f, 1f, 1f).copyOf(), 1e-5f)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f), SceneColor.hsv(2f / 3f, 1f, 1f).copyOf(), 1e-5f)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f), SceneColor.hsv(1f, 1f, 1f).copyOf(), 1e-5f)
    }

    @Test fun cameraShakeIsDeterministicAndBounded() {
        assertArrayEquals(floatArrayOf(0f, 0f), SceneCamera.shake(0f, 123_456).copyOf(), 0f)
        val a = SceneCamera.shake(1f, 2_000_000).copyOf()
        SceneCamera.shake(1f, 9_000_000)
        assertArrayEquals(a, SceneCamera.shake(1f, 2_000_000).copyOf(), 0f)
        for (t in 0L..5_000_000L step 33_333L) {
            val s = SceneCamera.shake(1f, t)
            assertTrue(kotlin.math.abs(s[0]) <= .03f && kotlin.math.abs(s[1]) <= .03f)
        }
        assertArrayEquals(floatArrayOf(0f, 0f), SceneCamera.shake(Float.NaN, 1).copyOf(), 0f)
    }

    @Test fun effectShaderModesFollowTheEnumOrder() {
        // FX_FS branches on uMode == SceneEffectType.ordinal.
        assertEquals(listOf("GLOW", "BLUR", "RGB_SPLIT", "MIRROR", "PIXEL", "ZOOM"),
            SceneEffectType.values().map { it.name })
        assertEquals(1, SceneSpectrumShape.CIRCLE.ordinal)   // BARS_VS: uShape==1 circle
        assertEquals(2, SceneSpectrumShape.WAVE.ordinal)     // BARS_VS: uShape==2 wave
    }

    @Test fun presetOpensTheStarterSceneAndProjectsKeepIt() {
        val s = StudioPreset.ETERNO_SCENE.curatedFor(VisualizerSettings())
        assertEquals(StudioScene.ETERNO_SCENE, s.scene)
        assertTrue(s.gpuPreviewEnabled)
        assertEquals(SceneTemplates.starter(), EternoSceneCodec.decode(s.sceneJson))
        val back = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(s))
        assertEquals(StudioScene.ETERNO_SCENE, back.scene)
        assertEquals(s.sceneJson, back.sceneJson)
        // Old projects (no field) load with an empty scene and keep their scene.
        assertEquals("", VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(VisualizerSettings())).sceneJson)
    }
}
