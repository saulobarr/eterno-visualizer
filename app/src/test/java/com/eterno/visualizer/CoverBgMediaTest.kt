package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverBgMediaTest {
    private val on = CoverStageControls(bgMediaEnabled = true, bgMediaUri = "content://clip", bgMediaVideo = true)

    @Test
    fun loopPositionComesFromMediaTimeAndSpeed() {
        val dur = 4_000_000L
        assertEquals(0L, CoverBgMedia.loopUs(0L, dur, 1f))
        assertEquals(1_000_000L, CoverBgMedia.loopUs(5_000_000L, dur, 1f))
        assertEquals(2_000_000L, CoverBgMedia.loopUs(5_000_000L, dur, 2f))
        assertEquals(1_250_000L, CoverBgMedia.loopUs(5_000_000L, dur, .25f))
        // Out-of-range speed is clamped, never negative, never past the clip.
        assertEquals(CoverBgMedia.loopUs(5_000_000L, dur, 2f), CoverBgMedia.loopUs(5_000_000L, dur, 9f))
        assertEquals(0L, CoverBgMedia.loopUs(-3L, dur, 1f))
        assertTrue(CoverBgMedia.loopUs(123_456_789L, dur, 1.3f) in 0 until dur)
        // A clip too short to loop holds its first frame.
        assertEquals(0L, CoverBgMedia.loopUs(5_000_000L, 1_000L, 1f))
    }

    @Test
    fun alphaFollowsTheChosenSections() {
        // Calm until 10 s, heavy (a drop) from 10 s.
        val map = SectionMap(longArrayOf(10_000_000L), booleanArrayOf(false, true))
        assertEquals(0f, CoverBgMedia.alpha(CoverStageControls(), map, 0L))
        assertEquals(0f, CoverBgMedia.alpha(on.copy(bgMediaUri = " "), map, 0L))
        assertEquals(1f, CoverBgMedia.alpha(on, map, 5_000_000L))
        assertEquals(.5f, CoverBgMedia.alpha(on.copy(bgMediaOpacity = .5f), map, 5_000_000L))
        val drops = on.copy(bgMediaWhen = CoverMediaWhen.DROPS)
        assertEquals(0f, CoverBgMedia.alpha(drops, map, 5_000_000L))
        assertEquals(1f, CoverBgMedia.alpha(drops, map, 12_000_000L))
        val calm = on.copy(bgMediaWhen = CoverMediaWhen.CALM)
        assertEquals(1f, CoverBgMedia.alpha(calm, map, 5_000_000L))
        assertEquals(0f, CoverBgMedia.alpha(calm, map, 12_000_000L))
    }

    @Test
    fun frameAndBlurSizesKeepTheAspect() {
        val out = IntArray(2)
        CoverBgMedia.frameSize(3840, 2160, 0, out)
        assertArrayEquals(intArrayOf(1920, 1080), out)
        CoverBgMedia.frameSize(1920, 1080, 90, out)
        assertArrayEquals(intArrayOf(1080, 1920), out)
        CoverBgMedia.frameSize(1280, 720, 270, out)
        assertArrayEquals(intArrayOf(720, 1280), out)
        CoverBgMedia.blurTargetSize(1920, 1080, 0f, out)
        assertArrayEquals(intArrayOf(1920, 1080), out)
        CoverBgMedia.blurTargetSize(1920, 1080, .1f, out)
        assertArrayEquals(intArrayOf(1024, 576), out)
        CoverBgMedia.blurTargetSize(1080, 1920, .6f, out)
        assertArrayEquals(intArrayOf(288, 512), out)
        CoverBgMedia.blurTargetSize(3840, 2160, 0f, out, frameLong = 1280)
        assertArrayEquals(intArrayOf(1280, 720), out)
        CoverBgMedia.blurTargetSize(1080, 1920, .6f, out)
        assertArrayEquals(intArrayOf(288, 512), out)
    }

    @Test
    fun limitedRangeWhiteAndBlackMapToRgbEnds() {
        val m = FloatArray(11)
        for (bt709 in listOf(true, false)) {
            CoverBgMedia.yuvMatrix(bt709, full = false, out = m)
            fun rgb(y: Float, u: Float, v: Float): FloatArray {
                val l = (y - m[9]) * m[10]
                return FloatArray(3) { r -> m[r] * l + m[3 + r] * (u - .5f) + m[6 + r] * (v - .5f) }
            }
            rgb(235f / 255f, .5f, .5f).forEach { assertEquals(1f, it, 1e-4f) }
            rgb(16f / 255f, .5f, .5f).forEach { assertEquals(0f, it, 1e-4f) }
            // Pure red in BT.709 / BT.601 limited range.
            val red = if (bt709) rgb(63f / 255f, 102f / 255f, 240f / 255f) else rgb(81f / 255f, 90f / 255f, 240f / 255f)
            assertEquals(1f, red[0], .02f); assertEquals(0f, red[1], .02f); assertEquals(0f, red[2], .02f)
        }
    }

    @Test
    fun controlsSurviveJsonAndSanitize() {
        val c = on.copy(bgMediaWhen = CoverMediaWhen.DROPS, bgMediaOpacity = .7f, bgMediaZoom = 1.8f,
            bgMediaX = -.4f, bgMediaY = .3f, bgMediaBlur = .25f, bgMediaBright = 1.1f, bgMediaContrast = 1.4f,
            bgMediaSat = .6f, bgMediaSpeed = .5f, bgMediaMirror = true)
        assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
        val wild = c.copy(bgMediaZoom = 9f, bgMediaSpeed = 0f, bgMediaX = 4f, bgMediaContrast = Float.NaN).sanitized()
        assertEquals(CoverBgMedia.MAX_ZOOM, wild.bgMediaZoom)
        assertEquals(CoverBgMedia.MIN_SPEED, wild.bgMediaSpeed)
        assertEquals(1f, wild.bgMediaX)
        assertEquals(1f, wild.bgMediaContrast)
        // Old projects: no media.
        assertEquals(false, CoverStageJson.read(org.json.JSONObject()).bgMediaEnabled)
    }
}
