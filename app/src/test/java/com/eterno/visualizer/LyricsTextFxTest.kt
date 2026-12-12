package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LyricsTextFxTest {
    private val renderer = (File("app/src/main/java/com/eterno/visualizer/LyricsRenderer.kt").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/LyricsRenderer.kt")).readText()
    private val newFx = listOf(LyricFxType.HOLOGRAM, LyricFxType.NEON_FLICKER, LyricFxType.GRADIENT_FLOW, LyricFxType.CHROME,
        LyricFxType.PIXELATE, LyricFxType.FIRE, LyricFxType.GLITCH_BLOCKS)

    @Test
    fun everyEffectIsWiredIntoTheRenderer() {
        LyricFxType.values().forEach { assertTrue("${it.name} não chega ao renderer", renderer.contains("LyricFxType.${it.name}")) }
        listOf("uHolo", "uFlicker", "uFlow", "uChrome", "uPixel", "uFire", "uBlocks").forEach { u ->
            assertTrue("$u sem uniform no TEXT_FS", LyricsRenderer.TEXT_FS.contains("uniform float $u;"))
            assertTrue("$u não é enviado a cada quadro", renderer.contains("u(\"$u\")"))
        }
    }

    @Test
    fun oldEffectsKeepTheirPlace() {
        assertEquals(7, LyricFxType.SCAN_LINES.ordinal)
        assertEquals(LyricFxType.values().size, LyricFxType.values().map { it.label }.toSet().size)
    }

    @Test
    fun newEffectsSurviveSaving() {
        newFx.forEach { t ->
            val fx = LyricFx(t, amount = .7f, p1 = .3f, p2 = .8f, beat = .4f)
            assertEquals(fx, LyricFx.fromJson(JSONObject(fx.toJson().toString())))
        }
    }

    @Test
    fun newEffectsUseMediaTimeOnly() {
        // Nothing in the new effects reads wall time: only timeMs and the kick envelope.
        val section = renderer.substringAfter("// 1.60.0 effects").substringBefore("drawText(")
        assertTrue(!section.contains("System.") && !section.contains("Random"))
    }

    @Test
    fun shaderAvoidsUndefinedAndMipLeaks() {
        val fs = LyricsRenderer.TEXT_FS
        // pow() with a negative base is undefined on Adreno/Mali (NaN).
        assertTrue(!fs.contains("pow("))
        // Cell rewrite breaks uv continuity: atlas reads must use the unbroken derivatives.
        assertTrue(!fs.contains("texture(uAtlas"))
        assertTrue(fs.contains("dFdx(vUv)"))
    }

    @Test
    fun firePhaseWrapsOnWholeTurns() {
        val turns = LyricsRenderer.FIRE_WRAP / (2.0 * Math.PI)
        assertEquals(64.0, turns, 1e-4)
    }
}
