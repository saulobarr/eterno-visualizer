package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@org.junit.Ignore("diagnostic") class CoverPlayerTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun tapeTakesTheLoudestValueOfEachBarWindow() {
        val step = CoverPlayerMath.TAPE_STEP_US
        val times = LongArray(40) { it * step / 2 }           // two frames per bar
        val values = FloatArray(40) { if (it % 2 == 0) .2f else .9f }
        val out = FloatArray(8)
        val phase = CoverPlayerMath.tape(times, values, 10 * step + step / 4, out)
        assertEquals(.25f, phase, 1e-4f)
        // Bar 4 is the window that holds the playhead (first = 10 - 4 = 6).
        for (k in out.indices) assertEquals("bar $k", .9f, out[k], 1e-6f)
    }

    @Test fun tapeIsStillAndEvenWithoutAnalysisOrBeforeTheSong() {
        val out = FloatArray(6)
        CoverPlayerMath.tape(LongArray(0), FloatArray(0), 0L, out)
        val again = FloatArray(6)
        CoverPlayerMath.tape(LongArray(0), FloatArray(0), 0L, again)
        assertTrue(out.contentEquals(again))
        assertTrue(out.all { it == .55f || it == .25f })
    }

    @Test fun tapeIsAPureFunctionOfMediaTime() {
        val times = LongArray(500) { it * 23_220L }
        val values = FloatArray(500) { ((it * 37) % 100) / 100f }
        val a = FloatArray(CoverPlayerMath.TAPE_BARS); val b = FloatArray(CoverPlayerMath.TAPE_BARS)
        val pa = CoverPlayerMath.tape(times, values, 4_321_000L, a)
        CoverPlayerMath.tape(times, values, 9_000_000L, b) // another frame in between
        val pb = CoverPlayerMath.tape(times, values, 4_321_000L, b)
        assertTrue(a.contentEquals(b)); assertEquals(pa, pb, 0f)
    }

    @Test fun cardFitsLandscapeAndShortsFrames() {
        for (style in CoverPlayerStyle.values().filter { it != CoverPlayerStyle.OFF }) {
            for (aspect in floatArrayOf(16f / 9f, 9f / 16f, 1f)) {
                val s = CoverPlayerMath.scale(style, aspect, .5f)
                assertTrue("$style $aspect", s > .3f && s < 2f)
                assertTrue(CoverPlayerMath.scale(style, aspect, 1f) > s)
                assertTrue(CoverPlayerMath.scale(style, aspect, 0f) < s)
            }
        }
        assertTrue(CoverPlayerMath.compact(9f / 16f)); assertFalse(CoverPlayerMath.compact(16f / 9f))
    }

    @Test fun openingAndClosingFollowMediaTime() {
        assertEquals(1f, CoverPlayerMath.intro(false, 0f, 100f), 0f)
        assertEquals(0f, CoverPlayerMath.intro(true, 0f, 100f), 0f)
        assertEquals(1f, CoverPlayerMath.intro(true, 50f, 100f), 0f)
        assertEquals(0f, CoverPlayerMath.intro(true, 100f, 100f), 0f)
        assertEquals(.5f, CoverPlayerMath.intro(true, .8f, 100f), 1e-4f)
    }

    @Test fun clockAndProgress() {
        assertEquals("0:00", CoverPlayerMath.clock(0f))
        assertEquals("1:05", CoverPlayerMath.clock(65.9f))
        assertEquals("12:00", CoverPlayerMath.clock(720f))
        assertEquals(.5f, CoverPlayerMath.progress(30f, 60f), 0f)
        assertEquals(0f, CoverPlayerMath.progress(30f, 0f), 0f)
        assertEquals(1f, CoverPlayerMath.progress(90f, 60f), 0f)
    }

    @Test fun playerSurvivesSaveAndOpenAndOldProjectsHaveNone() {
        val c = CoverStageControls.shortCapsule().copy(playerSize = .8f, playerY = -.4f, playerGlitch = .2f,
            playerMotion = .9f, playerControls = false, playerIntro = false, playerAccentHex = "#112233")
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val old = CoverStageJson.write(CoverStageControls()).apply {
            keys().asSequence().toList().filter { it.startsWith("player") }.forEach { remove(it) }
        }
        assertEquals(CoverPlayerStyle.OFF, CoverStageJson.read(old).playerStyle)
        assertEquals("#FFFFFF", c.copy(playerAccentHex = "nope").sanitized().playerAccentHex)
    }

    @Test fun previewBarsCanBeSwitchedOffAndOldProjectsKeepThem() {
        val off = CoverStageControls.shortPreview().copy(playerBars = false)
        assertFalse(CoverStageJson.read(CoverStageJson.write(off)).playerBars)
        val old = CoverStageJson.write(CoverStageControls.shortPreview()).apply { remove("playerBars") }
        assertTrue(CoverStageJson.read(old).playerBars)
        // A look never removes the choice (player keys are layout).
        assertFalse(CoverLooks.apply(CoverLook.VHS_90, off).playerBars)
        // Only the bars go: the window and its fill stay.
        val shader = CoverPlayerShader.FRAGMENT
        assertTrue(shader.contains("bar * max(edgeFade, inW) * open * uBars"))
        // 1.61.0: the window fill follows the accent (white on the Prévia 30s).
        assertTrue(shader.contains("o = over(o, mix(vec3(0.97), uAccent, 0.9), filled * open);"))
        assertTrue(src("EternoGpuPreview.kt").contains("uniform1f(p, \"uBars\", if (c.playerBars) 1f else 0f)"))
    }

    @Test fun looksKeepThePlayerAndTemplatesStartWithIt() {
        val short = CoverStageControls.shortGlass()
        val looked = CoverLooks.apply(CoverLook.VHS_90, short)
        assertEquals(CoverPlayerStyle.GLASS, looked.playerStyle)
        assertEquals(short.playerBackdrop, looked.playerBackdrop)
        assertEquals(CoverPlayerStyle.PREVIEW, StudioPreset.SHORT_PREVIEW.apply().cover.playerStyle)
        assertEquals(CoverPlayerStyle.GLASS, StudioPreset.SHORT_GLASS.apply().cover.playerStyle)
        assertEquals(CoverPlayerStyle.CAPSULE, StudioPreset.SHORT_CAPSULE.apply().cover.playerStyle)
        // Shorts are Cover Stage players, plus Paredão de Som (1.65.0),
        // signature stages (1.69.0) and Player Caleidoscópio (1.74.0).
        assertTrue(StudioPreset.values().filter { it.isShort }
            .all { it.apply().isCoverStage || it.apply().isParedao ||
                it.apply().isSignatureStage || it.apply().isKaleidoPlayer })
    }

    @Test fun shaderAndRendererContract() {
        val shader = src("CoverPlayerShader.kt")
        assertTrue(shader.contains("uniform float uTape[${CoverPlayerMath.TAPE_BARS}];"))
        assertTrue("no derivatives in the player", !shader.contains("fwidth(") && !shader.contains("dFdx("))
        val r = src("EternoGpuPreview.kt")
        // 1.17.0: the card comes after the POST draw, at the frame's size (never resampled),
        // and replays the POST camera itself (same mapping as FelineAveeShader.POST).
        val post = r.indexOf("// Shared POST pass")
        val pass = r.indexOf("if (player) drawCoverPlayer(")
        assertTrue(post > 0 && pass > r.indexOf("uniform1f(p, \"uCinemaDrop\", dropEnv)", post))
        // 1.43.0: the card follows the POST camera minus the hook's own zoom and shake.
        assertTrue(r.contains("postShakeX - coverHook[CoverHook.SHAKE_X]"))
        assertTrue(r.contains("postRoll, postZoom / coverHook[CoverHook.ZOOM], velX, velY)"))
        for (u in listOf("uCamShake", "uCamRoll", "uCamZoom")) assertTrue(u, shader.contains(u))
        assertTrue(shader.contains("vec2 uv = d0 / zoom + 0.5 + uCamShake;"))
        assertTrue(src("FelineAveeShader.kt").contains("vec2 uv = d0 / uZoom + c + uShake;"))
        // The preview draws a player frame at the screen's size (no upscale of the card).
        assertTrue(r.contains("val sharpCard = coverStage && s.cover.playerOn"))
        // The square and the corner texts step aside while the player is on.
        assertTrue(r.contains("val noSquare = player || !c.coverVisible"))
        assertTrue(r.contains("uniform1f(p, \"uHideCover\", if (noSquare) 1f else 0f)"))
        assertTrue(r.contains("val songOn = !player && c.songTextEnabled"))
        assertTrue(src("CoverStageShader.kt").contains("* (1.0 - uHideCover)"))
    }
}
