package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@org.junit.Ignore("diagnostic") class CoverEndScreenTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val on = CoverStageControls().copy(endEnabled = true, endSeconds = 12f)

    @Test fun startsAtTheLastSecondsOnlyWhenOnAndTheSongIsLongEnough() {
        assertEquals(-1f, CoverEndScreen.start(CoverStageControls(), 180f), 0f)   // off by default
        assertEquals(168f, CoverEndScreen.start(on, 180f), 1e-4f)
        assertEquals(-1f, CoverEndScreen.start(on, 16f), 0f)                      // 12 s + 5 s lead
        assertEquals(5f, CoverEndScreen.start(on, 17f), 1e-4f)
        assertEquals(-1f, CoverEndScreen.start(on, 0f), 0f)                       // unknown length
    }

    @Test fun elementsComeInOneAfterAnotherFromMediaTime() {
        val f = FloatArray(4)
        assertEquals(0f, CoverEndScreen.fades(on, 167.9f, 180f, f), 0f)
        assertTrue(f.all { it == 0f })
        CoverEndScreen.fades(on, 168.3f, 180f, f)
        assertTrue(f[0] > f[1] && f[1] > f[2] && f[2] >= f[3])
        assertEquals(1f, CoverEndScreen.fades(on, 175f, 180f, f), 0f)
        assertTrue(f.all { it == 1f })
        // Pure: the same instant gives the same frame (preview = MP4).
        val again = FloatArray(4)
        CoverEndScreen.fades(on, 168.3f, 180f, again)
        CoverEndScreen.fades(on, 168.3f, 180f, f)
        assertTrue(f.contentEquals(again))
    }

    @Test fun layoutsStayInsideTheFrameAndDoNotOverlap() {
        val out = FloatArray(16)
        for (aspect in floatArrayOf(16f / 9f, 4f / 3f, 1f, 9f / 16f)) {
            for (layout in CoverEndLayout.values()) {
                CoverEndScreen.layout(layout, aspect, out)
                val boxes = mutableListOf<FloatArray>()
                for (i in intArrayOf(0, 4)) if (out[i + 2] > 0f) {
                    val b = floatArrayOf(out[i] - out[i + 2] / 2, out[i + 1] - out[i + 3] / 2,
                        out[i] + out[i + 2] / 2, out[i + 1] + out[i + 3] / 2)
                    assertTrue("$layout $aspect video inside", b[0] >= 0f && b[1] >= 0f && b[2] <= 1f && b[3] <= 1f)
                    boxes += b
                }
                // Subscribe circle as its bounding box (radius in frame heights).
                val r = out[10]
                assertTrue(r > 0f)
                val rx = r / aspect
                val s = floatArrayOf(out[8] - rx, out[9] - r, out[8] + rx, out[9] + r)
                assertTrue("$layout $aspect circle inside", s[0] >= 0f && s[1] >= 0f && s[2] <= 1f && s[3] <= 1f)
                boxes += s
                for (i in boxes.indices) for (j in i + 1 until boxes.size) {
                    val a = boxes[i]; val b = boxes[j]
                    val overlap = a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]
                    assertFalse("$layout $aspect elements $i and $j overlap", overlap)
                }
                // Texts sit apart from the elements' centres and inside the frame.
                assertTrue(out[12] in 0f..1f && out[14] in 0f..1f && out[13] > 0f && out[15] > 0f)
            }
        }
        // 16:9 videos are 16:9 boxes.
        CoverEndScreen.layout(CoverEndLayout.TWO_VIDEOS, 16f / 9f, out)
        assertEquals(out[2], out[3], 1e-5f)
        assertEquals(0f, out[6] - 0.36f, 1e-5f)
        CoverEndScreen.layout(CoverEndLayout.SUBSCRIBE, 16f / 9f, out)
        assertEquals(0f, out[2], 0f)
        assertEquals(0f, out[6], 0f)
    }

    @Test fun endScreenSurvivesSaveAndOpenAndOldProjectsHaveNone() {
        val c = on.copy(endSeconds = 18f, endLayout = CoverEndLayout.ONE_VIDEO, endText = "Valeu",
            endSubText = "Até a próxima", endGuides = false, endDim = .3f, endAccentHex = "#FF2244")
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val old = CoverStageJson.write(on).apply {
            keys().asSequence().toList().filter { it.startsWith("end") }.forEach { remove(it) }
        }
        assertFalse(CoverStageJson.read(old).endEnabled)
        val bad = c.copy(endSeconds = 90f, endDim = 7f, endAccentHex = "x", endText = "a\nb" + "c".repeat(200)).sanitized()
        assertEquals(CoverEndScreen.MAX_SECONDS, bad.endSeconds, 0f)
        assertEquals(1f, bad.endDim, 0f)
        assertEquals("#FFFFFF", bad.endAccentHex)
        assertEquals(CoverEndScreen.MAX_TEXT, bad.endText.length)
        assertFalse(bad.endText.contains('\n'))
    }

    @Test fun looksKeepTheEndScreen() {
        val c = CoverStageControls.spotlight().copy(endEnabled = true, endLayout = CoverEndLayout.SUBSCRIBE,
            endText = "Fim")
        val looked = CoverLooks.apply(CoverLook.PHONK_DRIFT, c)
        assertTrue(looked.endEnabled)
        assertEquals(CoverEndLayout.SUBSCRIBE, looked.endLayout)
        assertEquals("Fim", looked.endText)
    }

    @Test fun shaderAndRendererContract() {
        val shader = CoverEndScreenShader.FRAGMENT
        assertFalse(shader.contains("fwidth") || shader.contains("dFdx") || shader.contains("dFdy"))
        val r = src("EternoGpuPreview.kt")
        // Last: after the lyrics, the studio layers and the final composite (still on screen).
        val lyrics = r.indexOf("lyricsRenderer.drawOverlay(")
        val layers = r.indexOf("for (key in s.composition.orderedVisualKeys())")
        val composite = r.indexOf("uniform1f(compositeProgram, \"uAspectRatio\"")
        val end = r.indexOf("drawCoverEndScreen(s.cover, 0, width, height)")
        assertTrue(lyrics in 0 until layers && layers < composite && composite < end)
        // The still picture never shows it.
        assertTrue(src("CoverThumbnail.kt").contains("endEnabled = false"))
    }
}
