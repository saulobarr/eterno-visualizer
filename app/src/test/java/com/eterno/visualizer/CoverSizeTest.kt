package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cover size freedom (1.20.0): a wider size range, a width limit and a smaller Shorts card. */
@org.junit.Ignore("diagnostic") class CoverSizeTest {
    private val wide = 16f / 9f
    private val tall = 9f / 16f

    @Test fun oldProjectsKeepTheirSquare() {
        val d = CoverStageControls()
        assertEquals(.80f, d.coverFit)
        val old = CoverStageJson.write(d.copy(coverSize = .9f)).apply { remove("coverFit") }
        val read = CoverStageJson.read(old)
        assertEquals(.80f, read.coverFit)
        // Same side as before 1.20.0: min(size, aspect * .8).
        assertEquals(kotlin.math.min(.9f, tall * .8f), CoverStageMath.coverSide(read, tall), 1e-6f)
        assertEquals(.9f, CoverStageMath.coverSide(read, wide), 1e-6f)
    }

    @Test fun theRangeGoesSmallerAndBigger() {
        val tiny = CoverStageControls(coverSize = 0f).sanitized()
        assertEquals(CoverStageControls.MIN_COVER, tiny.coverSize)
        assertEquals(CoverStageControls.MIN_COVER, CoverStageMath.coverSide(tiny, wide), 1e-6f)
        val huge = CoverStageControls(coverSize = 5f, coverFit = 3f).sanitized()
        assertEquals(CoverStageControls.MAX_COVER, huge.coverSize)
        assertEquals(1f, huge.coverFit)
        assertEquals(CoverStageControls.MAX_COVER, CoverStageMath.coverSide(huge, wide), 1e-6f)
        // Shorts: the square can now fill the width.
        assertEquals(tall, CoverStageMath.coverSide(huge, tall), 1e-6f)
        assertTrue(CoverStageMath.coverSide(huge, tall) > tall * .8f)
        assertEquals(CoverStageControls.MIN_FIT, CoverStageControls(coverFit = 0f).sanitized().coverFit)
        assertEquals(CoverStageControls(coverFit = .6f).sanitized(),
            CoverStageJson.read(CoverStageJson.write(CoverStageControls(coverFit = .6f))))
    }

    @Test fun aBigSquareNeverPushesTheCentreOffFrame() {
        val c = CoverStageControls(coverSize = 1.25f, coverFit = 1f, coverX = 1f, coverY = 1f)
        assertEquals(0f, CoverStageMath.coverCenterY(c, wide), 1e-6f)
        assertTrue(CoverStageMath.coverCenterX(c, wide) >= 0f)
    }

    @Test fun theShortsCardCanBeMuchSmaller() {
        val s = CoverPlayerStyle.GLASS
        val base = CoverPlayerMath.scale(s, tall, 0f)
        assertEquals(base * .40f / .70f, CoverPlayerMath.scale(s, tall, -.5f), 1e-5f)
        assertEquals(CoverPlayerMath.scale(s, tall, -.5f), CoverPlayerMath.scale(s, tall, -3f), 1e-6f)
        assertEquals(-.5f, CoverStageControls(playerSize = -2f).sanitized().playerSize)
        assertEquals(1f, CoverPlayerMath.sizeFactor(.5f), 1e-6f)
    }

    @Test fun looksNeverMoveOrResizeTheSquare() {
        val keep = CoverStageControls(coverSize = .3f, coverFit = .5f, coverX = .4f, coverY = -.2f,
            coverVisible = false, bgMode = CoverBgMode.DEEP)
        val merged = CoverLooks.merge(CoverStageControls.vitrine(), keep, keepIdentity = true)
        assertEquals(.3f, merged.coverSize); assertEquals(.5f, merged.coverFit)
        assertEquals(.4f, merged.coverX); assertEquals(-.2f, merged.coverY)
        assertEquals(false, merged.coverVisible); assertEquals(CoverBgMode.DEEP, merged.bgMode)
    }
}
