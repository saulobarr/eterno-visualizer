package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Templates 2.0 (1.19.0): free cover position, hidden cover, new backgrounds, text places, wave line. */
@org.junit.Ignore("diagnostic") class CoverTemplates2Test {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val wide = 16f / 9f
    private val tall = 9f / 16f
    private val newLong = listOf(StudioPreset.COVER_NEON_SIDE, StudioPreset.COVER_HORIZON, StudioPreset.COVER_LIQUID)
    private val newShorts = listOf(StudioPreset.SHORT_POSTER, StudioPreset.SHORT_AURORA, StudioPreset.SHORT_HORIZON)

    @Test fun oldProjectsKeepTheCentredVisibleCoverOverThePhoto() {
        val d = CoverStageControls()
        assertTrue(d.coverVisible); assertEquals(0f, d.coverX); assertEquals(0f, d.coverY)
        assertEquals(CoverBgMode.PHOTO, d.bgMode); assertEquals(CoverTextPlace.CORNER, d.songPlace)
        assertEquals(0f, d.waveLine)
        val keys = listOf("coverVisible", "coverX", "coverY", "bgMode", "songPlace",
            "waveLine", "waveLineY", "waveLineWidth", "waveLineHeight")
        val old = CoverStageJson.write(CoverStageControls.neonSide()).apply { keys.forEach { remove(it) } }
        val read = CoverStageJson.read(old)
        assertTrue(read.coverVisible); assertEquals(0f, read.coverX); assertEquals(CoverBgMode.PHOTO, read.bgMode)
        assertEquals(CoverTextPlace.CORNER, read.songPlace); assertEquals(0f, read.waveLine)
        // Spotlight and Vitrine: the square sits where it always did.
        assertEquals(0f, CoverStageMath.coverCenterX(d, wide))
        assertEquals(0f, CoverStageMath.coverCenterY(d, wide))
        val v = CoverStageControls.vitrine()
        assertEquals(.07f * kotlin.math.min(1f, CoverStageMath.coverSide(v, wide) / .56f),
            CoverStageMath.coverCenterY(v, wide), 1e-6f)
    }

    @Test fun newFieldsSurviveSaveAndOpenAndAreSanitized() {
        listOf(CoverStageControls.neonSide(), CoverStageControls.horizon(), CoverStageControls.liquidOutline(),
            CoverStageControls.shortPoster(), CoverStageControls.shortAurora(), CoverStageControls.shortHorizon())
            .forEach { assertEquals(it.sanitized(), CoverStageJson.read(CoverStageJson.write(it))) }
        val bad = CoverStageControls(coverX = 9f, coverY = Float.NaN, waveLine = 3f, waveLineY = -4f,
            waveLineWidth = -1f, waveLineHeight = Float.POSITIVE_INFINITY).sanitized()
        assertEquals(1f, bad.coverX); assertEquals(0f, bad.coverY); assertEquals(1f, bad.waveLine)
        assertEquals(-1f, bad.waveLineY); assertEquals(0f, bad.waveLineWidth); assertEquals(.50f, bad.waveLineHeight)
    }

    @Test fun theMovedSquareNeverLeavesTheFrame() {
        for (aspect in listOf(wide, 1f, tall)) for (x in listOf(-1f, 1f)) for (y in listOf(-1f, 1f)) {
            val c = CoverStageControls(coverSize = 1f, coverX = x, coverY = y)
            val side = CoverStageMath.coverSide(c, aspect)
            val cx = CoverStageMath.coverCenterX(c, aspect)
            val cy = CoverStageMath.coverCenterY(c, aspect)
            assertTrue(kotlin.math.abs(cx) + side / 2f <= aspect / 2f + 1e-5f)
            assertTrue(kotlin.math.abs(cy) + side / 2f <= .5f + 1e-5f)
        }
        assertTrue(CoverStageMath.coverCenterX(CoverStageControls.neonSide(), wide) < -.3f)
        assertTrue(CoverStageMath.coverCenterY(CoverStageControls.shortPoster(), tall) > .1f)
    }

    @Test fun everySongPlaceStaysInsideTheFrame() {
        val out = FloatArray(4)
        for (aspect in listOf(wide, 1f, tall)) for (place in CoverTextPlace.values())
            for (visible in listOf(true, false)) for (ox in listOf(-1f, 0f, 1f)) for (oy in listOf(-1f, 0f, 1f)) {
                val c = CoverStageControls(songPlace = place, coverVisible = visible, songSize = 1f,
                    songOffsetX = if (place == CoverTextPlace.CORNER) kotlin.math.abs(ox) else ox,
                    songOffsetY = if (place == CoverTextPlace.CORNER) -kotlin.math.abs(oy) else oy,
                    songCorner = CoverCorner.BOTTOM_LEFT.takeIf { place != CoverTextPlace.CORNER } ?: CoverCorner.TOP_LEFT,
                    coverX = -.6f, coverY = .4f)
                CoverStageMath.songRect(c, CoverStageMath.songHeight(c), 6f, aspect, out)
                assertTrue("$place $aspect", out[0] >= -aspect / 2f - 1e-4f && out[2] <= aspect / 2f + 1e-4f)
                assertTrue("$place $aspect", out[1] >= -.5f - 1e-4f && out[3] <= .5f + 1e-4f)
                assertTrue(out[2] > out[0] && out[3] > out[1])
            }
    }

    @Test fun besideAndBelowFollowTheSquare() {
        val out = FloatArray(4)
        val side = CoverStageControls.neonSide()
        CoverStageMath.songRect(side, CoverStageMath.songHeight(side), 5f, wide, out)
        val right = CoverStageMath.coverCenterX(side, wide) + CoverStageMath.coverSide(side, wide) / 2f
        assertTrue("text starts right of the square", out[0] >= right)
        assertEquals(0, CoverStageMath.songAlign(side, wide))
        // The square on the right: the text hugs its left side, right-aligned.
        val mirrored = side.copy(coverX = .62f)
        CoverStageMath.songRect(mirrored, CoverStageMath.songHeight(mirrored), 5f, wide, out)
        assertTrue(out[2] <= CoverStageMath.coverCenterX(mirrored, wide) - CoverStageMath.coverSide(mirrored, wide) / 2f)
        assertEquals(1, CoverStageMath.songAlign(mirrored, wide))

        val poster = CoverStageControls.shortPoster()
        CoverStageMath.songRect(poster, CoverStageMath.songHeight(poster), 4f, tall, out)
        val bottom = CoverStageMath.coverCenterY(poster, tall) - CoverStageMath.coverSide(poster, tall) / 2f
        assertTrue("text under the square", out[3] <= bottom)
        assertEquals(2, CoverStageMath.songAlign(poster, tall))
        // Hidden square: beside and below fall back to the centre.
        assertEquals(2, CoverStageMath.songAlign(side.copy(coverVisible = false), wide))
    }

    @Test fun waveLineAndBackgroundsReachTheShader() {
        val c = CoverStageControls(waveLine = .8f, waveLineY = -1f, waveLineWidth = 1f)
        assertTrue(CoverExtras.backgroundOn(c))
        assertEquals(-.42f, CoverStageMath.waveLineY(c), 1e-6f)
        assertTrue(CoverStageMath.waveLineHalfWidth(c, wide) <= wide / 2f)
        assertTrue(CoverStageMath.waveLineHalfWidth(c.copy(waveLineWidth = 0f), wide) > 0f)
        // The blur is skipped only when nothing reads it (the glass card frosts it).
        assertFalse(CoverExtras.blurUnused(CoverStageControls()))
        assertTrue(CoverExtras.blurUnused(CoverStageControls(bgMode = CoverBgMode.DEEP)))
        assertFalse(CoverExtras.blurUnused(CoverStageControls.shortGlass().copy(bgMode = CoverBgMode.BLACK)))
        assertTrue(CoverExtras.blurUnused(CoverStageControls.shortCapsule()))

        val shader = src("CoverStageShader.kt")
        listOf("uniform float uCoverX;", "uniform vec4 uWave;", "vec3 deepBg(", "vec3 waveLine(",
            "else if (uBlackBg > 1.5)", "vec2 C = vec2(uCoverX, uCoverY)").forEach {
            assertTrue(it, shader.contains(it))
        }
        val gpu = src("EternoGpuPreview.kt")
        listOf("val noSquare = player || !c.coverVisible", "\"uWave\"", "\"uCoverX\"",
            "CoverStageMath.songRect(", "CoverStageMath.songAlign(c, aspect)", "CoverExtras.blurUnused(c)",
            "c.bgMode != CoverBgMode.PHOTO -> c.bgMode.shaderValue",
            "CoverStageMath.coverCenterX(c, aspect) + coverMotion[0]").forEach {
            assertTrue(it, gpu.contains(it))
        }
    }

    @Test fun newTemplatesAreInTheirCategoriesAndKeepTheirLook() {
        newLong.forEach {
            assertTrue(it.isCoverLong)
            assertEquals(MainScreensLogic.CreateCategory.LONG, MainScreensLogic.categoryOf(it))
            assertTrue(it in MainScreensLogic.templates(MainScreensLogic.CreateCategory.LONG))
        }
        newShorts.forEach {
            assertTrue(it.isShort)
            assertEquals(MainScreensLogic.CreateCategory.SHORTS, MainScreensLogic.categoryOf(it))
            assertTrue(it in MainScreensLogic.templates(MainScreensLogic.CreateCategory.SHORTS))
        }
        (newLong + newShorts).forEach { assertEquals(StudioScene.COVER_STAGE, it.apply().scene) }
        // With and without a cover, in both formats.
        assertFalse(StudioPreset.COVER_HORIZON.apply().cover.coverVisible)
        assertFalse(StudioPreset.SHORT_HORIZON.apply().cover.coverVisible)
        assertTrue(StudioPreset.COVER_NEON_SIDE.apply().cover.coverVisible)
        assertTrue(StudioPreset.SHORT_POSTER.apply().cover.coverVisible)
        assertEquals(CoverPlayerStyle.GLASS, StudioPreset.SHORT_AURORA.apply().cover.playerStyle)
        assertEquals(CoverTextPlace.BESIDE, StudioPreset.COVER_NEON_SIDE.apply().cover.songPlace)
        assertEquals(CoverTextPlace.BELOW, StudioPreset.SHORT_POSTER.apply().cover.songPlace)
        // Applying keeps the creator's logo and picked cover, like the other cover templates.
        val current = VisualizerSettings(centerLogoUri = "content://logo")
        assertEquals("content://logo", StudioPreset.COVER_LIQUID.curatedFor(current).centerLogoUri)
    }
}
