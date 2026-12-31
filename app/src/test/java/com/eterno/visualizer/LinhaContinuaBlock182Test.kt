package com.eterno.visualizer

import java.io.File
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 82 (1.83.0-kicks-no-tempo): founder print 13:17 — Infinito
 * worked, but both infinite lines were cut into offset segments:
 * "Tá vendo que a linha infinita os dois estão cortandos em
 * partes?" Root cause: the along-line parameter reused the box
 * perimeter parameter (per = fract(...)), which jumps at the
 * centre of the top line (spectrum value 0.75 -> 1) and at every
 * tile seam (double-wave phase restarted). The fix makes the
 * parameter continuous in x (infU never wraps), so level, phase
 * and hue have no jump at the centre, at the seams, at extreme
 * sizes/positions or at any media time.
 */
class LinhaContinuaBlock182Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    // Mirror of the shader's continuous along-line parameter.
    private fun fract(x: Double) = x - kotlin.math.floor(x)
    private fun sm(infU: Double): Double {
        val absMx = abs(2.0 * fract(infU + 0.5) - 1.0)
        return 1.0 - 0.25 * absMx
    }
    private fun per(infU: Double, side: Double) = infU * 0.25 + side
    // Double-wave second line height factor (phase part).
    private fun wavePhase(infU: Double, side: Double, t: Double) =
        sin(per(infU, side) * 6.2831853 * 6.0 + t * 2.2)

    @Test fun alongLineParameterIsContinuousEverywhere() {
        // Sweep far past the old box on both sides (extreme sizes
        // and positions only change how many tiles are visible),
        // at several media times: no jump in spectrum value or in
        // the double-wave phase between neighbouring samples.
        for (side in listOf(0.0, 0.5)) {
            for (t in listOf(0.0, 0.37, 11.0, 43.0, 600.0)) {
                var u = -6.0
                while (u < 6.0) {
                    val du = 0.0005
                    assertTrue("sm jump at u=$u side=$side",
                        abs(sm(u + du) - sm(u)) < 0.001)
                    assertTrue("phase jump at u=$u side=$side t=$t",
                        abs(wavePhase(u + du, side, t) -
                            wavePhase(u, side, t)) < 0.01)
                    u += du
                }
            }
        }
        // Centre and seams explicitly: same value both sides.
        for (u in listOf(-2.5, -1.5, -0.5, 0.0, 0.5, 1.5, 2.5)) {
            assertEquals(sm(u), sm(u + 1e-9), 1e-6)
            assertEquals(sm(u), sm(u - 1e-9), 1e-6)
        }
        // Seam value (half-integer u) and centre value (integer u).
        for (u in listOf(-2.5, -1.5, -0.5, 0.5, 1.5, 2.5)) {
            assertEquals(0.75, sm(u), 1e-9)
        }
        assertEquals(1.0, sm(0.0), 1e-9) // centre value
    }

    @Test fun shaderUsesContinuousParameterNotPerimeterWrap() {
        val stage = src("CoverStageShader.kt")
        assertTrue(stage.contains("bool infMode = uBorderMode < 0.5"))
        assertTrue(stage.contains(
            "infU = (Pc.x - bc.x) / max(2.0 * bh2.x, 1e-4)"))
        assertTrue(stage.contains(
            "float absMx = abs(2.0 * fract(infU + 0.5) - 1.0)"))
        assertTrue(stage.contains("sm = 1.0 - 0.25 * absMx"))
        assertTrue(stage.contains("per = infU * 0.25 + infSide"))
        // The old tiling that cut the lines is gone.
        assertTrue(!stage.contains(
            "float tx = fract((Pc.x - bc.x)"))
        // Circular keeps the closed ring; Infinito stays default.
        assertEquals(CoverBorderLineMode.INFINITO,
            CoverStageControls().borderLineMode)
        // Selo 30 still visible/customizable by default.
        val custom = CoverPlayerCustom()
        assertTrue(custom.badge30)
        assertEquals(30, custom.badgeNumber)
    }

    @Test fun versionIs1820LinhaContinua225() {
        val gradle = (File("app/build.gradle.kts")
            .takeIf { it.exists() } ?: File("build.gradle.kts"))
            .readText()
        assertTrue(gradle.contains("versionCode = 226"))
        assertTrue(gradle.contains(
            "versionName = \"1.83.0-kicks-no-tempo\""))
    }
}
