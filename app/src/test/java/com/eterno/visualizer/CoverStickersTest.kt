package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.49.0: engagement stickers ("Ative o som" and the question bubble). */
@org.junit.Ignore("diagnostic") class CoverStickersTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val base = CoverStageControls.shortPreview()

    @Test fun soundBadgeShowsOnlyInTheFirstSeconds() {
        val c = base.copy(stageFx = CoverStageFx(soundBadge = true, soundSec = 3f))
        val start = kotlin.math.max(.2f, CoverOpening.end(c))
        assertEquals(-1f, CoverStickers.soundAge(c.stageFx, c, start - .01f), 0f)
        assertEquals(1f, CoverStickers.soundAge(c.stageFx, c, start + 1f), 1e-4f)
        assertEquals(-1f, CoverStickers.soundAge(c.stageFx, c, start + 3.01f), 0f)
        val off = base.copy(stageFx = CoverStageFx(soundBadge = false))
        assertEquals(-1f, CoverStickers.soundAge(off.stageFx, off, 1f), 0f)
    }

    @Test fun questionPopsAtItsSecondAndRepeats() {
        val c = base.copy(stageFx = CoverStageFx(askEnabled = true, askAt = 10f, askEvery = 30f))
        val fx = c.stageFx
        assertEquals(-1f, CoverStickers.askAge(fx, c, 9.9f), 0f)
        assertEquals(2f, CoverStickers.askAge(fx, c, 12f), 1e-4f)
        assertEquals(-1f, CoverStickers.askAge(fx, c, 10f + CoverStickers.ASK_LENGTH + .1f), 0f)
        assertEquals(1f, CoverStickers.askAge(fx, c, 41f), 1e-3f)
        // Once only.
        val once = c.copy(stageFx = fx.copy(askEvery = 0f))
        assertEquals(-1f, CoverStickers.askAge(once.stageFx, once, 41f), 0f)
        // Long songs keep the cadence exact (double maths).
        assertEquals(1f, CoverStickers.askAge(fx, c, 10f + 30f * 100f + 1f), 1e-2f)
    }

    @Test fun stickersCountFromTheExportedWindowStart() {
        // A Shorts cut around the drop starts at 62 s of the song: the badge and the question
        // come in at the start of that video, not at the start of the song.
        val c = base.copy(stageFx = CoverStageFx(soundBadge = true, soundSec = 3f, askEnabled = true, askAt = 4f))
        val fx = c.stageFx
        assertEquals(-1f, CoverStickers.soundAge(fx, c, 63f), 0f)
        assertEquals(.8f, CoverStickers.soundAge(fx, c, 63f, startSec = 62f), 1e-4f)
        assertEquals(1f, CoverStickers.askAge(fx, c, 67f, startSec = 62f), 1e-4f)
        assertEquals(-1f, CoverStickers.askAge(fx, c, 65f, startSec = 62f), 0f)
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("val startSec = (hookWindowUs?.get(0) ?: 0L) / 1_000_000f"))
    }

    @Test fun scissorHoldsTheWholeSticker() {
        val out = IntArray(4)
        CoverStickers.scissor(1, 8f, .5f, .7f, CoverStickers.ASK_HEIGHT, 1.1f, 1080, 1920, out)
        val h0 = CoverStickers.ASK_HEIGHT * 1920
        val halfW = (8f * .6f * h0 + .95f * h0) * .5f
        assertTrue(out[0] <= 540 - halfW && out[2] >= 540 + halfW)
        assertTrue(out[1] <= 1344 - h0 && out[3] >= 1344 + h0)
        assertTrue(out[0] >= 0 && out[2] <= 1080 && out[1] >= 0 && out[3] <= 1920)
    }

    @Test fun animationPopsFadesAndBumpsOnTheKick() {
        val st = FloatArray(CoverStickers.STATE_SIZE)
        assertEquals(0f, CoverStickers.state(-1f, 5f, 0f, st), 0f)
        assertEquals(0f, CoverStickers.state(5f, 5f, 0f, st), 0f)
        assertEquals(1f, CoverStickers.state(2f, 5f, 0f, st), 1e-5f)
        val calm = st[1]
        CoverStickers.state(2f, 5f, 1f, st)
        assertTrue(st[1] > calm)
        assertTrue(CoverStickers.state(4.9f, 5f, 0f, st) < .5f)
        // Same inputs, same state (preview = MP4).
        val a = FloatArray(4); val b = FloatArray(4)
        CoverStickers.state(1.234f, 5f, .7f, a); CoverStickers.state(1.234f, 5f, .7f, b)
        assertTrue(a.contentEquals(b))
    }

    @Test fun settingsSanitizeAndRoundTrip() {
        val fx = CoverStageFx(soundText = "a\nb" + "x".repeat(80), soundSec = 99f, askAt = Float.NaN,
            askEvery = 3f, askY = 5f, stickerColorHex = "zz").sanitized()
        assertFalse(fx.soundText.contains('\n'))
        assertTrue(fx.soundText.length <= CoverStickers.MAX_TEXT)
        assertEquals(CoverStickers.MAX_SOUND_SEC, fx.soundSec, 0f)
        assertEquals(4f, fx.askAt, 0f)
        assertEquals(CoverStickers.MIN_EVERY, fx.askEvery, 0f)
        assertEquals(.92f, fx.askY, 0f)
        val c = CoverStageControls.spotlight().copy(stageFx = CoverStageFx(soundBadge = true, soundText = "SOM!",
            soundSec = 4f, askEnabled = true, askText = "Qual parte?", askAt = 7f, askEvery = 20f, askY = .6f,
            stickerColorHex = "#00FF88"))
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
    }

    @Test fun shaderAndRendererAgree() {
        val fs = CoverStickerShader.FRAGMENT
        assertFalse(fs.contains("pow(")); assertFalse(fs.contains("gl_FragCoord"))
        val r = src("EternoGpuPreview.kt")
        val body = r.substringAfter("private fun drawCoverStickers(").substringBefore("\n    }\n")
        Regex("\\(p, \"(u\\w+)\"").findAll(body).map { it.groupValues[1] }.toSet().forEach {
            assertTrue(it, Regex("uniform \\w+ $it(\\[\\d+\\])?;").containsMatchIn(fs))
        }
        assertTrue(r.contains("drawCoverStickers(s.cover, 0, width, height)"))
        // Kick from the analysis (coverPulse), never the live FFT.
        assertTrue(body.contains("coverPulse"))
    }
}
