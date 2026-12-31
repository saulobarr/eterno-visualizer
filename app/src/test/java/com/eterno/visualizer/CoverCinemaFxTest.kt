package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverCinemaFxTest {
    private val map = SectionMap(longArrayOf(10_000_000L, 30_000_000L), booleanArrayOf(false, true, false))

    @Test fun rampStartsAtZeroPeaksAndSettles() {
        val c = CoverStageControls(cineRamp = 1f)
        assertEquals(0f, CoverCinemaFx.ramp(c, map, 10_000_000L), 1e-6f)
        val peak = (0..1000).maxOf { CoverCinemaFx.ramp(c, map, 10_000_000L + it * 1000L) }
        assertEquals(CoverCinemaFx.RAMP_PEAK, peak, .002f)
        assertTrue(CoverCinemaFx.ramp(c, map, 14_000_000L) < .005f)
        // A second section 2 s later never drops the zoom at its boundary.
        val close = SectionMap(longArrayOf(10_000_000L, 12_000_000L), booleanArrayOf(false, true, false))
        assertTrue(CoverCinemaFx.ramp(c, close, 12_000_000L) >= CoverCinemaFx.ramp(c, close, 11_990_000L) - 1e-3f)
        // Before the first boundary and with no analysis, nothing moves.
        assertEquals(0f, CoverCinemaFx.ramp(c, map, 5_000_000L), 0f)
        assertEquals(0f, CoverCinemaFx.ramp(c, SectionMap.NONE, 5_000_000L), 0f)
        // Small steps never jump (continuous shape).
        var last = 0f
        for (t in 10_000_000L..13_000_000L step 16_667L) {
            val v = CoverCinemaFx.ramp(c, map, t)
            assertTrue(kotlin.math.abs(v - last) < .05f); last = v
        }
    }

    @Test fun barsCloseInCalmPartsWhenAsked() {
        val c = CoverStageControls(cineBars = 1f)
        assertEquals(CoverCinemaFx.BAR_FULL, CoverCinemaFx.barHeight(c, map, 20_000_000L), 1e-6f)
        val open = c.copy(cineBarsOpen = true)
        assertTrue(CoverCinemaFx.barHeight(open, map, 25_000_000L) < CoverCinemaFx.barHeight(open, map, 5_000_000L))
        assertEquals(0f, CoverCinemaFx.barHeight(CoverStageControls(), map, 20_000_000L), 0f)
    }

    @Test fun controlsSaveSanitizeAndLooksKeepTheBackgroundMedia() {
        val c = CoverStageControls(cineGrade = CoverGrade.NOIR, cineGradeAmount = .4f, cineBars = .5f,
            cineBarsOpen = true, cineStreak = .3f, cineRamp = .2f)
        assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
        assertEquals(CoverGrade.OFF, CoverStageJson.read(org.json.JSONObject()).cineGrade)
        assertEquals(1f, c.copy(cineBars = 7f).sanitized().cineBars, 0f)
        val mine = CoverStageControls(bgMediaEnabled = true, bgMediaUri = "content://x", bgMediaZoom = 1.4f)
        val looked = CoverLooks.apply(CoverLook.EPIC, mine)
        assertTrue(looked.bgMediaEnabled && looked.bgMediaUri == "content://x" && looked.bgMediaZoom == 1.4f)
        assertEquals(CoverGrade.TEAL_ORANGE, looked.cineGrade)
    }

    @Test fun shaderAndRendererContract() {
        val shader = java.io.File("src/main/java/com/eterno/visualizer/CoverStageShader.kt").takeIf { it.exists() }
            ?: java.io.File("app/src/main/java/com/eterno/visualizer/CoverStageShader.kt")
        val s = shader.readText()
        assertTrue(s.contains("uniform vec2 uCine;") && !s.contains("uGrade"))
        // Grade and letterbox sit in the POST: fixed on screen, over shards, particles and texts.
        val post = shader.resolveSibling("FelineAveeShader.kt").readText()
        assertTrue(post.contains("uniform vec2 uFilmGrade;") && post.contains("vec3 filmGrade(vec3 c, float style)"))
        val gpu = shader.resolveSibling("EternoGpuPreview.kt").readText()
        assertTrue(gpu.contains("uniform1f(p, \"uCinemaLetterbox\", max(cinemaParams[9], coverCineBar))"))
        assertEquals(listOf(0f, 1f, 2f, 3f, 4f, 5f), CoverGrade.values().map { it.shaderValue })
    }
}
