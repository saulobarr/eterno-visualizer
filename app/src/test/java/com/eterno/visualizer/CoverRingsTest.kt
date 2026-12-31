package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Visualizers around the cover (1.21.0): six new styles, thickness and spin. */
@org.junit.Ignore("diagnostic") class CoverRingsTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun stylesKeepTheirShaderValuesAndOldOnesAreUnchanged() {
        val v = CoverRingStyle.values().associate { it.name to it.shaderValue }
        assertEquals(mapOf("OFF" to 0f, "BARS" to 1f, "WAVE" to 2f, "GLOW" to 3f, "DOTS" to 4f, "SPIKES" to 5f,
            "LED" to 6f, "DOUBLE_WAVE" to 7f, "CIRCLE" to 8f, "ORBIT" to 9f, "SOUND_WAVES" to 10f,
            "NEON_BARS" to 11f, "SPARKS" to 12f, "RIBBON" to 13f, "FRAME_PULSE" to 14f, "SCOPE" to 15f), v)
        assertEquals(listOf(CoverRingStyle.CIRCLE, CoverRingStyle.ORBIT, CoverRingStyle.SOUND_WAVES),
            CoverRingStyle.values().filter { it.circular })
    }

    @Test fun newControlsSaveOpenAndSanitize() {
        val c = CoverStageControls(ringStyle = CoverRingStyle.ORBIT, ringThickness = .8f, ringSpin = -.4f)
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val old = CoverStageJson.write(c).apply { remove("ringThickness"); remove("ringSpin") }
        val read = CoverStageJson.read(old)
        assertEquals(.50f, read.ringThickness); assertEquals(.30f, read.ringSpin)
        val bad = CoverStageControls(ringThickness = 4f, ringSpin = Float.NaN).sanitized()
        assertEquals(1f, bad.ringThickness); assertEquals(.30f, bad.ringSpin)
    }

    @Test fun spinIsAPureFunctionOfMediaTime() {
        val c = CoverStageControls(ringSpin = 1f)
        assertEquals(0f, CoverStageMath.ringSpinTurns(c, 0f), 0f)
        assertEquals(CoverStageMath.ringSpinTurns(c, 3.3f), CoverStageMath.ringSpinTurns(c, 3.3f), 0f)
        assertEquals(.12f * 2f, CoverStageMath.ringSpinTurns(c, 2f), 1e-5f)
        // Always one turn or less, also after an hour; reversed spin goes the other way.
        val late = CoverStageMath.ringSpinTurns(c, 3600.5f)
        assertTrue(late in 0f..1f)
        val back = CoverStageMath.ringSpinTurns(c.copy(ringSpin = -1f), 2f)
        assertEquals(1f - .24f, back, 1e-5f)
        assertEquals(0f, CoverStageMath.ringSpinTurns(c.copy(ringSpin = 0f), 99f), 0f)
    }

    @Test fun shaderAndRendererContract() {
        val shader = src("CoverStageShader.kt")
        listOf("uniform vec2 uRing2;", "float ringLevel(float s, float nb)", "uRing.x > 7.5",
            "uRing.x < 7.5", "-uRing2.y * 2.0").forEach { assertTrue(it, shader.contains(it)) }
        // The circular block reads the spectrum with an explicit LOD only (no derivatives inside).
        val circ = shader.substringAfter("if (uRing.x > 7.5 && uRing.x < 10.5 && uRing.y > 0.001)").substringBefore("if (uOutline.x")
        assertFalse(circ.contains("fwidth") || circ.contains("dFdx") || circ.contains("texture(uSpec"))
        val gpu = src("EternoGpuPreview.kt")
        assertTrue(gpu.contains("uniform2f(p, \"uRing2\", c.ringThickness, CoverStageMath.ringSpinTurns(c, mediaSec))"))
    }

    @Test fun edgeStylesUseTheSquareBlockAndRainbowSaves() {
        val shader = src("CoverStageShader.kt")
        // 11..15 run in the square block, never in the circular one.
        assertTrue(shader.contains("bool edgeStyle = (uRing.x > 0.5 && uRing.x < 7.5) || uRing.x > 10.5;"))
        assertTrue(shader.contains("if (uRing.x > 7.5 && uRing.x < 10.5 && uRing.y > 0.001)"))
        assertTrue(shader.contains("uRingColor.w > 1.5 ? ringHue("))
        val c = CoverStageControls(ringStyle = CoverRingStyle.SCOPE, ringRainbow = true)
        assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
        assertEquals(false, CoverStageJson.read(org.json.JSONObject()).ringRainbow)
    }
}
