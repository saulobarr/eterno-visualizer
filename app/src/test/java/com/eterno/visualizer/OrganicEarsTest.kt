package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** P0 (0.9.9.1): the organic Feline ears, pure motion model. */
class OrganicEarsTest {
    private fun pose(vararg kicks: Pair<Float, Float>): FloatArray {
        val out = FloatArray(OrganicEars.SIZE)
        OrganicEars.compute(kicks.map { it.first }.toFloatArray(), kicks.map { it.second }.toFloatArray(), kicks.size, out)
        return out
    }
    private fun FloatArray.h(layer: Int = 0) = this[layer * OrganicEars.STRIDE + OrganicEars.HEIGHT]
    private fun FloatArray.c(layer: Int = 0) = this[layer * OrganicEars.STRIDE + OrganicEars.CENTRE]
    private fun FloatArray.width(layer: Int = 0) =
        this[layer * OrganicEars.STRIDE + OrganicEars.SIGMA_LEAD] + this[layer * OrganicEars.STRIDE + OrganicEars.SIGMA_TRAIL]

    @Test fun silenceIsRest() {
        val p = pose()
        for (l in 0 until OrganicEars.LAYERS) assertEquals(0f, p.h(l), 0f)
        // A kick below the gate does nothing either.
        assertEquals(0f, pose(80f to .12f).h(), 0f)
    }

    @Test fun strongerKickMakesABiggerEar() {
        val peakWeak = (0..400 step 5).maxOf { pose(it.toFloat() to .5f).h() }
        val peakStrong = (0..400 step 5).maxOf { pose(it.toFloat() to .95f).h() }
        assertTrue("weak $peakWeak strong $peakStrong", peakStrong > peakWeak * 1.6f)
        assertTrue(peakStrong in .9f..1.25f)
        assertTrue(peakWeak > .1f)
    }

    @Test fun earIsBornLowAndClimbsAlongACurve() {
        val early = pose(8f to .95f)
        val later = pose(160f to .95f)
        // Born near the side of the disc, ends up higher (smaller angle from the top).
        assertTrue(early.c() > 1.25f)
        assertTrue(later.c() < 1.05f)
        // Never climbs to the very top, where the mirrored pair would merge.
        for (t in 0..900 step 5) assertTrue(pose(t.toFloat() to 1f).c() > .8f)
        // Full already at birth (not a thin spike), a little wider once it has grown.
        assertTrue(early.width() > .4f)   // was ~.21 in 0.9.9.1
        assertTrue(later.width() > early.width() * 1.25f)
        // Teardrop: the trailing (lower) side is softer than the leading side.
        val o = OrganicEars.SIGMA_LEAD
        assertTrue(later[o + 1] > later[o] * 1.4f)
    }

    @Test fun climbOvershootsThenSettles() {
        val q = (0..800).map { OrganicEars.climb(it / 1000f) }
        val max = q.maxOrNull()!!
        assertTrue("overshoot $max", max in 1.03f..1.2f)
        assertEquals(1f, q.last(), .02f)
        assertEquals(0f, OrganicEars.climb(0f), 0f)
    }

    @Test fun recoversSmoothlyToRest() {
        assertTrue(pose(1400f to 1f).h() < .03f)
        // Gone well before the kick leaves the recent-kick window (no pop at the end).
        assertTrue(pose(BeatSyncFrame.RECENT_WINDOW_US / 1000f to 1f).h() < .012f)
        // The hit itself is instant (sync); after it, no snap: 60 fps steps stay small.
        assertTrue(pose(1000f / 60f to .95f).h() > .5f)
        var prev = pose(60f to .95f).h()
        var t = 60f + 1000f / 60f
        while (t < 1600f) {
            val now = pose(t to .95f).h()
            assertTrue("jump ${abs(now - prev)} at $t ms", abs(now - prev) < .12f)
            prev = now; t += 1000f / 60f
        }
    }

    @Test fun overlappingKickBlendsInsteadOfJumping() {
        // A second kick lands 300 ms after the first: just before and just after must be close.
        val before = pose(299f to .95f)
        val after = pose(0.5f to .6f, 300.5f to .95f)
        for (l in 0 until OrganicEars.LAYERS) {
            assertTrue("height layer $l", abs(after.h(l) - before.h(l)) < .05f)
            assertTrue("centre layer $l", abs(after.c(l) - before.c(l)) < .05f)
        }
        // And overlap never stacks far past a single hit.
        val many = pose(10f to 1f, 60f to 1f, 120f to 1f, 180f to 1f)
        for (l in 0 until OrganicEars.LAYERS) assertTrue(many.h(l) <= 1.2f)
    }

    @Test fun layersFollowThrough() {
        // Each layer starts 22 ms after the previous one: at 30 ms two have started.
        val p = pose(30f to .95f)
        assertTrue(p.h(0) > p.h(1))
        assertTrue(p.h(1) > 0f)
        assertEquals(0f, p.h(3), 0f)
    }

    @Test fun deterministic() {
        assertArrayEquals(pose(123f to .8f, 456f to .6f), pose(123f to .8f, 456f to .6f), 0f)
    }

    @Test fun profileLeansTowardsTheTop() {
        val p = pose(170f to .95f)
        val c = p.c()
        // Further out, the ear's peak sits closer to the top: at e=1 the best angle is smaller.
        val bestAt = { e: Float -> (0..300).map { it / 100f }.maxByOrNull { OrganicEars.profile(p, 0, it, e) }!! }
        assertTrue(bestAt(1f) < bestAt(0f))
        assertEquals(c, bestAt(0f), .02f)
    }

    @Test fun timelineListsRecentKicksNewestFirst() {
        val times = longArrayOf(0L, 1_000_000L, 3_000_000L)
        val tl = BeatSyncTimeline(times, floatArrayOf(0f, 0f, 0f),
            longArrayOf(100_000L, 400_000L, 700_000L, 1_000_000L), floatArrayOf(.9f, .9f, .9f, .9f), 44100, 3_000_000L)
        val f = BeatSyncFrame()
        tl.sample(1_050_000L, 1f, f)
        assertEquals(4, f.recentKickCount)
        assertEquals(50f, f.recentKickAgesMs[0], .01f)
        assertEquals(350f, f.recentKickAgesMs[1], .01f)
        assertTrue(f.recentKickStrengths[0] > 0f)
        // Old kicks fall out of the window.
        tl.sample(2_500_000L, 1f, f)
        assertEquals(1, f.recentKickCount)
    }

    @Test fun earStyleIsSavedAndDefaultsToClassic() {
        assertEquals(FelineEarStyle.CLASSIC, VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(VisualizerSettings())).felineEarStyle)
        assertEquals(FelineEarStyle.ORGANIC, VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(VisualizerSettings(felineEarStyle = FelineEarStyle.ORGANIC))).felineEarStyle)
        // Projects saved before 0.9.9.1 have no field: they open with the classic ears.
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(VisualizerSettings(felineEarStyle = FelineEarStyle.ORGANIC)))
        json.remove("felineEarStyle")
        assertEquals(FelineEarStyle.CLASSIC, VisualizerProjectStore.deserialize(json.toString()).felineEarStyle)
    }
}
