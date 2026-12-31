package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.48.0: travel backgrounds (hyperspace, neon tunnel, lasers) and their journey. */
@org.junit.Ignore("diagnostic") class CoverStageFxTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val kicks = LongArray(40) { 500_000L + it * 500_000L }
    private val strengths = FloatArray(40) { if (it % 2 == 0) 1f else .3f }
    private val drops = longArrayOf(8_000_000L)
    private val warp = CoverWarp.build(kicks, strengths, drops)

    /** Unwrapped distance: the wrap keeps the value in 0..16, so add the turns back. */
    private fun unwrapped(times: LongArray, speed: Float, push: Float): DoubleArray {
        var turns = 0.0
        var last = -1f
        return DoubleArray(times.size) {
            val d = warp.distance(times[it], speed, push)
            if (last >= 0f && d < last - 8f) turns += CoverWarp.WRAP
            last = d
            turns + d
        }
    }

    @Test fun journeyNeverGoesBackAndSurgesOnKicks() {
        val times = LongArray(2_400) { it * 10_000L }   // 24 s, 100 fps
        val d = unwrapped(times, .3f, .4f)
        for (i in 1 until d.size) assertTrue("t=${times[i]}", d[i] >= d[i - 1] - 1e-6)
        // Faster right after a kick than just before it.
        val before = d[149] - d[148]    // 1.48 s, kick at 1.5 s
        val after = d[152] - d[151]
        assertTrue(after > before * 2)
        // A drop pushes more than a kick.
        val dropJump = d[815] - d[800]   // drop at 8 s
        val kickJump = d[515] - d[500]   // kick at 5 s (strong)
        assertTrue(dropJump > kickJump * 2)
    }

    @Test fun journeyIsContinuousAndIndependentOfFrameHistory() {
        // Same moment, same distance, in any order (preview and MP4 match).
        val t = 7_777_000L
        val a = warp.distance(t, .3f, .4f)
        warp.distance(20_000_000L, .3f, .4f)
        assertEquals(a, warp.distance(t, .3f, .4f), 0f)
        // No jump across a kick (eases in): one frame at 60 fps moves less than .05.
        val d0 = warp.distance(1_499_000L, .3f, .4f)
        val d1 = warp.distance(1_516_000L, .3f, .4f)
        assertTrue(d1 - d0 < .05f && d1 >= d0)
    }

    @Test fun withoutAnalysisTheJourneyIsSteady() {
        assertEquals(1.5f, CoverWarp.EMPTY.distance(5_000_000L, .3f, .4f), 1e-5f)
        assertEquals(0f, CoverWarp.EMPTY.distance(-1_000L, .3f, .4f), 0f)
        // Wrapped into 0..16.
        val far = CoverWarp.EMPTY.distance(3_600_000_000L, .5f, 0f)
        assertTrue(far >= 0f && far < CoverWarp.WRAP.toFloat())
    }

    @Test fun settingsSanitizeRoundTripAndTurnTheStageOnOverBlack() {
        val fx = CoverStageFx(hyperspace = 2f, tunnel = Float.NaN, lasers = -1f).sanitized()
        assertEquals(1f, fx.hyperspace, 0f)
        assertEquals(0f, fx.tunnel, 0f)
        assertEquals(0f, fx.lasers, 0f)
        assertFalse(CoverStageFx().on)
        val c = CoverStageControls.spotlight().copy(stageFx = CoverStageFx(hyperspace = .7f, tunnel = .2f,
            lasers = .4f, warpKick = .1f, warpSpeed = .9f))
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        assertTrue(CoverExtras.stageOnBlack(CoverStageControls.shortPreview().copy(stageFx = CoverStageFx(lasers = .5f))))
    }

    @Test fun oldProjectsReadWithoutTravelBackgrounds() {
        val c = CoverStageControls.spotlight()
        val json = CoverStageJson.write(c)
        listOf("sfxHyper", "sfxTunnel", "sfxLasers", "sfxWarpKick", "sfxWarpSpeed").forEach { json.remove(it) }
        assertEquals(CoverStageFx(), CoverStageJson.read(json).stageFx)
    }

    @Test fun laserBeamsComeFromMediaTimeAndCrossTowardsTheMiddle() {
        val a = FloatArray(CoverLasers.BEAMS * 4)
        val b = FloatArray(CoverLasers.BEAMS * 4)
        CoverLasers.beams(16f / 9f, 12.5f, a)
        CoverLasers.beams(16f / 9f, 12.5f, b)
        assertTrue(a.contentEquals(b))
        for (i in 0 until CoverLasers.BEAMS) {
            val dx = a[i * 4]; val dy = a[i * 4 + 1]; val ox = a[i * 4 + 2]
            assertEquals(1f, dx * dx + dy * dy, 1e-4f)
            assertTrue("beam $i goes up", dy > 0f)
            assertTrue("hue in 0..1", a[i * 4 + 3] in 0f..1f)
            // Left fan origin on the left, right fan on the right.
            assertTrue(if (i < 4) ox < 0f else ox > 0f)
        }
        // Shorts: every beam reaches the frame's middle height still inside the frame.
        val aspect = 9f / 16f
        CoverLasers.beams(aspect, 3f, a)
        for (i in 0 until CoverLasers.BEAMS) {
            val tt = (0f - (-.56f)) / a[i * 4 + 1]
            val x = a[i * 4 + 2] + a[i * 4] * tt
            assertTrue("beam $i at x=$x", kotlin.math.abs(x) <= aspect * .5f)
        }
    }

    @Test fun looksUseTheTravelBackgrounds() {
        val base = CoverStageControls.spotlight()
        assertTrue(CoverLooks.apply(CoverLook.HYPERSPACE, base).stageFx.hyperspace > 0f)
        assertTrue(CoverLooks.apply(CoverLook.LASER_PARTY, base).stageFx.lasers > 0f)
    }

    @Test fun shaderAndRendererAgree() {
        val stage = CoverStageShader.FRAGMENT
        assertTrue(stage.contains("uniform vec4 uWarp;"))
        assertTrue(stage.contains("uniform vec2 uWarp2;"))
        listOf("vec3 hyperspace(", "vec3 tunnel(", "vec3 lasers(").forEach { assertTrue(it, stage.contains(it)) }
        // The tunnel's colour index wraps with the journey (32 frames per wrap of 16).
        assertTrue(stage.contains("ringHue(fract(mod(idx, 32.0) * 0.137))"))
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("\"uWarp\""))
        assertTrue(r.contains("uniform2f(p, \"uWarp2\""))
        assertTrue(r.contains("coverWarp.distance(mediaTimeUs, CoverWarp.speed(sfx), CoverWarp.push(sfx))"))
    }
}
