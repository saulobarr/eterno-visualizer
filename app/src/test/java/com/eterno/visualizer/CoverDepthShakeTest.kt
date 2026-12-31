package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/** Shakes with depth (1.22.0): six new styles, 3D lean of the cover and layer parallax. */
@org.junit.Ignore("diagnostic") class CoverDepthShakeTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val hits = CoverShakeHits(longArrayOf(1_000_000, 3_000_000), floatArrayOf(1f, .8f))
    private val on = CoverStageControls(shakeTrigger = CoverShakeTrigger.KICK, shakeStrength = 1f)
    private val newStyles = listOf(CoverShakeStyle.SLAM, CoverShakeStyle.SWING, CoverShakeStyle.PARALLAX,
        CoverShakeStyle.QUAKE, CoverShakeStyle.DOLLY, CoverShakeStyle.SPIRAL,
        // 1.33.0
        CoverShakeStyle.HEADBANG, CoverShakeStyle.JELLY, CoverShakeStyle.IMPACT)

    private fun eval(c: CoverStageControls, t: Long) = FloatArray(CoverShake.SIZE).also { CoverShake.evaluate(c, hits, t, it) }

    @Test fun depthZeroKeepsEveryShakeFlatAsBefore() {
        assertEquals(0f, CoverStageControls().shakeDepth)
        val old = CoverStageJson.write(on.copy(shakeDepth = .7f)).apply { remove("shakeDepth") }
        assertEquals(0f, CoverStageJson.read(old).shakeDepth)
        for (style in CoverShakeStyle.values()) for (t in listOf(1_030_000L, 1_120_000L, 1_400_000L)) {
            val o = eval(on.copy(shakeStyle = style), t)
            assertEquals("$style yaw", 0f, o[7], 0f); assertEquals("$style pitch", 0f, o[8], 0f)
            assertEquals("$style parallax", 0f, o[9], 0f)
        }
    }

    @Test fun newStylesMoveInDepthAndSettle() {
        assertEquals(newStyles, CoverShakeStyle.values().filter { it.depth3d })
        for (style in newStyles) {
            val c = on.copy(shakeStyle = style, shakeDepth = 1f)
            assertTrue("$style antes", eval(c, 990_000).all { it == 0f })
            val mid = eval(c, 1_060_000)
            assertTrue("$style 3D", abs(mid[7]) + abs(mid[8]) > 1e-3f || mid[9] > .05f)
            assertTrue("$style tilt bounded", abs(mid[7]) <= CoverShake.maxTilt(c) + 1e-6f &&
                abs(mid[8]) <= CoverShake.maxTilt(c) + 1e-6f)
            assertTrue("$style parallax bounded", mid[9] in 0f..1.6f)
            val late = eval(c, 2_500_000)
            assertTrue("$style assentou", abs(late[0]) + abs(late[1]) + abs(late[3]) + abs(late[7]) + abs(late[8]) < 6e-3f)
        }
    }

    @Test fun flatStylesLeanWithTheirPushWhenDepthIsUp() {
        val c = on.copy(shakeStyle = CoverShakeStyle.PUNCH, shakeDepth = 1f)
        val o = eval(c, 1_040_000)
        assertTrue(abs(o[7]) + abs(o[8]) > 1e-3f)
        assertTrue(o[9] > 0f)
    }

    @Test fun sameTimeSameShake() {
        for (style in CoverShakeStyle.values()) {
            val c = on.copy(shakeStyle = style, shakeDepth = .6f)
            assertArrayEquals(eval(c, 1_234_567), eval(c, 1_234_567), 0f)
        }
    }

    @Test fun depthReachesTheRendererAndThePanel() {
        // 1.33.0: up to 200%.
        val bad = on.copy(shakeDepth = 9f).sanitized()
        assertEquals(CoverStageControls.MAX_SHAKE_DEPTH, bad.shakeDepth)
        assertEquals(on.copy(shakeDepth = .4f).sanitized(),
            CoverStageJson.read(CoverStageJson.write(on.copy(shakeDepth = .4f))))
        val gpu = src("EternoGpuPreview.kt")
        assertTrue(gpu.contains("coverMotion[3] += coverShake[7]; coverMotion[4] += coverShake[8]"))
        assertTrue(gpu.contains("val par = coverShake[9]"))
        assertTrue(src("CoverStagePanelSections.kt").contains("\"Profundidade 3D\""))
    }
}
