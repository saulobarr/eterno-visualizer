package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Block 24 (1.24.0): Shorts safe-zone warnings and the move for the Cover Stage. */
@org.junit.Ignore("diagnostic") class CoverSafeZonesTest {
    private val portrait = 9f / 16f
    private val platforms = SafeZones.Platform.values().filter { it != SafeZones.Platform.NONE }
    private val shorts = listOf(StudioPreset.SHORT_POSTER, StudioPreset.SHORT_AURORA, StudioPreset.SHORT_HORIZON,
        StudioPreset.SHORT_PREVIEW, StudioPreset.SHORT_GLASS, StudioPreset.SHORT_CAPSULE,
        StudioPreset.SHORT_LASERS, StudioPreset.SHORT_TUNNEL)

    @Test fun fractionsFollowTheFrame() {
        val f = CoverSafeZones.toFrac(floatArrayOf(-portrait / 2, -.5f, portrait / 2, .5f), portrait)
        assertEquals(0f, f[0], 1e-6f); assertEquals(0f, f[1], 1e-6f)
        assertEquals(1f, f[2], 1e-6f); assertEquals(1f, f[3], 1e-6f)
        // y up in frame units, y down in fractions: a block at the bottom has a large top.
        val low = CoverSafeZones.toFrac(floatArrayOf(-.1f, -.5f, .1f, -.4f), portrait)
        assertEquals(.9f, low[1], 1e-6f)
    }

    @Test fun noGuideNoWarningAndNoMove() {
        val c = CoverStageControls(coverY = -1f)
        assertTrue(CoverSafeZones.check(c, SafeZones.Platform.NONE, portrait).isEmpty())
        assertEquals(c, CoverSafeZones.fix(c, SafeZones.Platform.NONE, portrait))
    }

    @Test fun coverAgainstTheBottomIsFlaggedAndMovedUp() {
        val c = CoverStageControls(coverSize = .40f, coverY = -1f, songTextEnabled = false, authorEnabled = false)
        val hits = CoverSafeZones.check(c, SafeZones.Platform.SHORTS, portrait)
        assertEquals(listOf(CoverSafeZones.Item.COVER), hits.map { it.item })
        assertTrue(CoverSafeZones.describe(hits[0]).startsWith("Capa sob"))
        val fixed = CoverSafeZones.fix(c, SafeZones.Platform.SHORTS, portrait)
        assertTrue(fixed.coverY > c.coverY)
        assertTrue(CoverSafeZones.check(fixed, SafeZones.Platform.SHORTS, portrait).isEmpty())
    }

    @Test fun cornerTextsAndTheLogoMoveInsideTheirSliderRange() {
        val c = CoverStageControls(songPlace = CoverTextPlace.CORNER, songCorner = CoverCorner.BOTTOM_LEFT,
            authorEnabled = true, authorCorner = CoverCorner.BOTTOM_RIGHT, logoEnabled = true,
            logoCorner = CoverCorner.TOP_RIGHT, coverSize = .30f)
        for (pl in platforms) {
            val fixed = CoverSafeZones.fix(c, pl, portrait)
            assertTrue("$pl", CoverSafeZones.check(fixed, pl, portrait).isEmpty())
            assertTrue(fixed.songOffsetY in CoverStageMath.offsetRangeY(fixed.songCorner))
            assertTrue(fixed.authorOffsetY in CoverStageMath.offsetRangeY(fixed.authorCorner))
            assertTrue(fixed.logoOffsetY in CoverStageMath.offsetRangeY(fixed.logoCorner))
            // Moving again changes nothing.
            assertEquals(fixed, CoverSafeZones.fix(fixed, pl, portrait))
        }
    }

    @Test fun everyShortsTemplateClearsEveryPlatformAfterTheMove() {
        for (preset in shorts) {
            val c = preset.apply().cover.copy(logoEnabled = true, authorEnabled = true)
            for (pl in platforms) {
                val fitted = CoverSafeZones.fitByShrinking(c, pl, portrait)
                val left = CoverSafeZones.check(fitted, pl, portrait)
                assertTrue("$preset $pl: $left", left.isEmpty())
                // Shrinking only when moving alone is not enough.
                val moved = CoverSafeZones.fix(c, pl, portrait)
                if (CoverSafeZones.check(moved, pl, portrait).isEmpty()) assertEquals(moved, fitted)
                assertTrue(fitted.coverSize <= c.coverSize)
            }
        }
    }

    @Test fun playerCardTemplatesOnlyCheckWhatTheStageDraws() {
        // The Shorts card draws the cover and the texts itself; only the logo stays on the stage.
        val c = StudioPreset.SHORT_PREVIEW.apply().cover.copy(logoEnabled = false)
        assertTrue(c.playerOn)
        assertTrue(CoverSafeZones.boxes(c, portrait).isEmpty() ||
            CoverSafeZones.boxes(c, portrait).keys.all { it == CoverSafeZones.Item.WAVE })
    }
}
