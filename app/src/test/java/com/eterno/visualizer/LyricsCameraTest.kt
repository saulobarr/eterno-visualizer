package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class LyricsCameraTest {
    private val out = FloatArray(LyricCameraMath.SIZE)

    @Test
    fun noCameraMeansIdentity() {
        LyricCameraMath.compute(LyricCamera(), 12_345L, 1f, 1f, longArrayOf(1000L), 9f / 16f, out)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f, 0f), out, 0f)
        assertTrue(!LyricCamera().active)
    }

    @Test
    fun punchFollowsTheKick() {
        val cam = LyricCamera(punch = 1f)
        LyricCameraMath.compute(cam, 1000L, 0f, 0f, LongArray(0), 16f / 9f, out)
        val rest = out[LyricCameraMath.ZOOM]
        LyricCameraMath.compute(cam, 1000L, 1f, 0f, LongArray(0), 16f / 9f, out)
        assertEquals(rest * (1f + LyricCameraMath.MAX_PUNCH), out[LyricCameraMath.ZOOM], 1e-5f)
    }

    /** The output frame's corners, mapped back into the drawn frame, never fall outside it. */
    @Test
    fun theEdgeNeverShows() {
        val cams = LyricCamera.Preset.values().map { it.camera } + LyricCamera(1f, 1f, 1f, 1f)
        val cues = longArrayOf(2_000L, 9_000L, 15_000L)
        for (aspect in listOf(9f / 16f, 1f, 16f / 9f)) for (cam in cams) {
            var t = 0L
            while (t < 20_000L) {
                LyricCameraMath.compute(cam, t, 1f, 1f, cues, aspect, out)
                val z = out[LyricCameraMath.ZOOM]; val r = out[LyricCameraMath.ROT]
                for (cx in listOf(-.5f, .5f)) for (cy in listOf(-.5f, .5f)) {
                    val px = cx * aspect - out[LyricCameraMath.X]; val py = cy - out[LyricCameraMath.Y]
                    val qx = (cos(r) * px - sin(r) * py) / z; val qy = (sin(r) * px + cos(r) * py) / z
                    assertTrue("aspect $aspect cam $cam t $t", abs(qx) <= aspect / 2f + 1e-4f && abs(qy) <= .5f + 1e-4f)
                }
                t += 37L
            }
        }
    }

    @Test
    fun tiltComesOnPartChangesAndSettles() {
        val track = LyricsTrack(lines = listOf(
            LyricLine(1000, 2000, "a", role = LyricRole.VERSE),
            LyricLine(2000, 3000, "b", role = LyricRole.VERSE),
            LyricLine(5000, 6000, "c", role = LyricRole.CHORUS),
            LyricLine(7000, 8000, "d", role = LyricRole.VERSE)))
        val cues = LyricCameraMath.partCues(track)
        assertArrayEquals(longArrayOf(5000L, 7000L), cues)
        val cam = LyricCamera(tilt = 1f)
        LyricCameraMath.compute(cam, 5000L, 0f, 0f, cues, 1f, out)
        assertEquals(LyricCameraMath.MAX_ROLL, out[LyricCameraMath.ROT], 1e-5f)
        LyricCameraMath.compute(cam, 7000L, 0f, 0f, cues, 1f, out)
        assertEquals(-LyricCameraMath.MAX_ROLL, out[LyricCameraMath.ROT], 1e-5f) // alternates sides
        LyricCameraMath.compute(cam, 4000L, 0f, 0f, cues, 1f, out)
        assertEquals(0f, out[LyricCameraMath.ROT], 0f)
    }

    @Test
    fun sameTimeSameFrame() {
        val cam = LyricCamera(.5f, .5f, .5f, .5f)
        val a = FloatArray(LyricCameraMath.SIZE); val b = FloatArray(LyricCameraMath.SIZE)
        LyricCameraMath.compute(cam, 61_234L, .7f, .4f, longArrayOf(60_000L), .5625f, a)
        LyricCameraMath.compute(cam, 61_234L, .7f, .4f, longArrayOf(60_000L), .5625f, b)
        assertArrayEquals(a, b, 0f)
    }

    @Test
    fun cameraSurvivesSaving() {
        val ex = LyricExtras(camera = LyricCamera(.3f, .4f, .5f, .6f, .7f))
        assertEquals(ex, LyricExtras.fromJson(JSONObject(ex.toJson().toString())))
        assertEquals(LyricCamera(), LyricExtras.fromJson(JSONObject("{\"count\":\"OFF\"}")).camera)
        assertEquals(1f, LyricCamera(punch = 9f).sanitized().punch)
    }

    /** Every shake/drift sine stays under 12 Hz (rad/s < 75.4), so 30 fps does not alias it. */
    @Test
    fun shakeStaysUnderTwelveHertz() {
        val src = (java.io.File("src/main/java/com/eterno/visualizer/LyricsCamera.kt").takeIf { it.exists() }
            ?: java.io.File("app/src/main/java/com/eterno/visualizer/LyricsCamera.kt")).readText()
        val rates = Regex("""sin\(t \* ([0-9.]+)""").findAll(src).map { it.groupValues[1].toDouble() }.toList()
        assertTrue(rates.isNotEmpty())
        rates.forEach { assertTrue("$it rad/s", it < 2 * Math.PI * 12) }
    }
}
