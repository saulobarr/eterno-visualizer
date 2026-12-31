package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverTextPositionTest {
    private val aspect = 16f / 9f

    private fun rect(corner: CoverCorner, x: Float = 0f, y: Float = 0f, texAspect: Float = 4f): FloatArray =
        FloatArray(4).also { CoverStageMath.textRect(corner, .15f, .45f, texAspect, aspect, it, 0, x, y) }

    @Test fun zeroOffsetIsTheCornerAsBefore() {
        val before = FloatArray(4).also { CoverStageMath.textRect(CoverCorner.BOTTOM_LEFT, .15f, .45f, 4f, aspect, it) }
        assertArrayEquals(before, rect(CoverCorner.BOTTOM_LEFT), 0f)
    }

    @Test fun offsetsMoveRightAndUpBySizeKept() {
        val base = rect(CoverCorner.BOTTOM_LEFT)
        val moved = rect(CoverCorner.BOTTOM_LEFT, .2f, .3f)
        assertEquals(base[0] + .2f * aspect, moved[0], 1e-5f)
        assertEquals(base[1] + .3f, moved[1], 1e-5f)
        assertEquals(base[2] - base[0], moved[2] - moved[0], 1e-5f)
        assertEquals(base[3] - base[1], moved[3] - moved[1], 1e-5f)
    }

    @Test fun keepsTheSafeEdgeInsideTheFrame() {
        val m = .02f + .08f * .45f
        val inset = minOf(CoverStageMath.SAFE_EDGE, m)
        for (corner in CoverCorner.values()) for (x in listOf(-1f, -.5f, 0f, .5f, 1f)) for (y in listOf(-1f, 0f, 1f)) {
            val r = rect(corner, x, y)
            assertTrue(r[0] >= -aspect / 2f + inset - 1e-5f && r[2] <= aspect / 2f - inset + 1e-5f)
            assertTrue(r[1] >= -.5f + inset - 1e-5f && r[3] <= .5f - inset + 1e-5f)
        }
        // Full right from the left corner lands at the right safe edge.
        assertEquals(aspect / 2f - inset, rect(CoverCorner.TOP_LEFT, 1f)[2], 1e-5f)
    }

    @Test fun motionPadKeepsRoomForTheLogoUpToTheCornerMargin() {
        val big = .02f + .08f * 1f
        val r = FloatArray(4).also { CoverStageMath.textRect(CoverCorner.TOP_LEFT, .15f, 1f, 1f, aspect, it, 0, 1f, -1f, .04f) }
        assertEquals(aspect / 2f - minOf(CoverStageMath.SAFE_EDGE + .04f, big), r[2], 1e-5f)
        assertEquals(-.5f + minOf(CoverStageMath.SAFE_EDGE + .04f, big), r[1], 1e-5f)
    }

    @Test fun moveOnOneAxisDoesNotShiftTheOther() {
        for (corner in CoverCorner.values()) {
            val base = rect(corner)
            val dx = if (corner.left) .3f else -.3f
            assertEquals(base[1], rect(corner, dx, 0f)[1], 1e-6f)
            val dy = if (corner.top) -.2f else .2f
            assertEquals(base[0], rect(corner, 0f, dy)[0], 1e-6f)
        }
    }

    @Test fun sliderRangesPointAwayFromTheCorner() {
        assertEquals(0f..1f, CoverStageMath.offsetRangeX(CoverCorner.BOTTOM_LEFT))
        assertEquals(-1f..0f, CoverStageMath.offsetRangeX(CoverCorner.TOP_RIGHT))
        assertEquals(-1f..0f, CoverStageMath.offsetRangeY(CoverCorner.TOP_LEFT))
        assertEquals(0f..1f, CoverStageMath.offsetRangeY(CoverCorner.BOTTOM_RIGHT))
    }

    @Test fun invalidOffsetsAreSanitised() {
        val c = CoverStageControls(songOffsetX = 3f, songOffsetY = Float.NaN, logoOffsetX = -2f).sanitized()
        assertEquals(1f, c.songOffsetX, 0f)
        assertEquals(0f, c.songOffsetY, 0f)
        assertEquals(-1f, c.logoOffsetX, 0f)
    }

    @Test fun jsonRoundTripAndOldProjects() {
        val c = CoverStageControls(songOffsetX = .25f, songOffsetY = -.1f, authorOffsetX = -.4f,
            authorOffsetY = .05f, logoOffsetX = .6f, logoOffsetY = -.3f)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(.25f, back.songOffsetX, 1e-5f); assertEquals(-.1f, back.songOffsetY, 1e-5f)
        assertEquals(-.4f, back.authorOffsetX, 1e-5f); assertEquals(.05f, back.authorOffsetY, 1e-5f)
        assertEquals(.6f, back.logoOffsetX, 1e-5f); assertEquals(-.3f, back.logoOffsetY, 1e-5f)
        val old = CoverStageJson.read(org.json.JSONObject().put("layout", CoverLayout.values().first().name))
        assertEquals(0f, old.songOffsetX, 0f); assertEquals(0f, old.logoOffsetY, 0f)
    }

    @Test fun looksKeepTheChannelsPositions() {
        val mine = CoverStageControls(songOffsetX = .3f, logoOffsetY = -.2f, authorOffsetX = .1f)
        val looked = CoverLooks.apply(CoverLook.values().first(), mine)
        assertEquals(.3f, looked.songOffsetX, 0f)
        assertEquals(-.2f, looked.logoOffsetY, 0f)
        assertEquals(.1f, looked.authorOffsetX, 0f)
    }

    @Test fun labels() {
        assertEquals("0%", CoverStageMath.offsetLabel(0f))
        assertEquals("+12%", CoverStageMath.offsetLabel(.12f))
        assertEquals("-30%", CoverStageMath.offsetLabel(-.3f))
    }
}
