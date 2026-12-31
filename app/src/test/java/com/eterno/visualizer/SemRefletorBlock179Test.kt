package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 79 (1.79.0-sem-refletor): founder prints 05:04, template at
 * 61% — the "bug" was a reflector on both borders of the whole
 * template, not only the badge: neon lines stretched sideways into
 * the margin when the whole-template size shrank. Cause: the
 * "Brilho desfocado" margin sampled the scene bloom at the clamped
 * edge UV, and CHEIO kept alpha 1 outside the picture, streaking
 * edge pixels across the margin like a mirror. Fix: clean margin,
 * no scene/bloom sampling outside the picture, no edge stretching
 * in any finish; catalog mirror stays an explicit opt-in effect.
 */
class SemRefletorBlock179Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    @Test fun outsidePictureIsMarginInEveryFinish() {
        for (finish in TemplateEdgeFinish.values()
            .filter { it != TemplateEdgeFinish.REFLETOR }) {
            // Outside on every side: picture alpha is 0, so only the
            // clean margin fill can show — never a stretched edge.
            assertEquals(finish.name, 0f,
                TemplateFrameLogic.edgeAlpha(-0.05f, 0.5f, finish), 0f)
            assertEquals(finish.name, 0f,
                TemplateFrameLogic.edgeAlpha(1.05f, 0.5f, finish), 0f)
            assertEquals(finish.name, 0f,
                TemplateFrameLogic.edgeAlpha(0.5f, -0.05f, finish), 0f)
            assertEquals(finish.name, 0f,
                TemplateFrameLogic.edgeAlpha(0.5f, 1.05f, finish), 0f)
            assertEquals(finish.name, 1f,
                TemplateFrameLogic.edgeAlpha(0.5f, 0.5f, finish), 0f)
        }
        // CHEIO keeps its clean hard edge exactly at the border.
        assertEquals(1f, TemplateFrameLogic.edgeAlpha(
            0f, 0.5f, TemplateEdgeFinish.CHEIO), 0f)
    }

    @Test fun marginCleanAtExtremeSizesAndPositions() {
        for (scale in listOf(0.40f, 0.61f, 0.82f, 1f, 1.35f)) {
            for (off in listOf(-0.25f, 0f, 0.25f)) {
                val frame = TemplateFrameCustom(
                    scale = scale, offsetX = off, offsetY = -off)
                // Corners of the output frame map outside the picture
                // whenever the template shrinks; alpha there is 0.
                for (finish in TemplateEdgeFinish.values()
            .filter { it != TemplateEdgeFinish.REFLETOR }) {
                    val (u, v) = TemplateFrameLogic.sourceUv(
                        0.01f, 0.01f, frame, 9f / 16f)
                    if (scale < 1f && off == 0f) assertEquals(
                        "$scale $finish", 0f,
                        TemplateFrameLogic.edgeAlpha(u, v, finish), 0f)
                }
            }
        }
    }

    @Test fun compositeNeverSamplesSceneInMargin() {
        val renderer = src("EternoGpuPreview.kt")
        // The reflector: margin filled from clamped bloom.
        // Reflector sampling exists only behind the explicit option.
        assertTrue(renderer.contains("uEdgeFinish > 2.5"))
        assertTrue(renderer.indexOf("margin = bloom") >
            renderer.indexOf("Explicit Refletor option"))
        assertFalse(renderer.contains("uEdgeFinish > 1.5 ? 1.0"))
        // Clean halo + hard-edge CHEIO in the composite.
        assertTrue(renderer.contains("NO edge stretching / reflector"))
        assertTrue(renderer.contains("step(0.0, edgeDist)"))
        assertTrue(renderer.contains("never sample"))
        // Labels promise no reflection.
        assertTrue(TemplateBackdrop.DESFOCADO.subtitle
            .contains("sem espelhar"))
        assertTrue(TemplateEdgeFinish.CHEIO.subtitle
            .contains("sem reflexo"))
        assertTrue(TemplateEdgeFinish.SUAVE.subtitle
            .contains("sem reflexo"))
    }

    @Test fun catalogMirrorIsExplicitOptInOnly() {
        // Distortion mirror/kaleido exist only when the creator turns
        // them on; defaults are off in the catalog and equivalents.
        assertEquals(CoverMirror.OFF, CoverDistortFx().mirror)
        assertEquals(0f, TemplateFxCustom().background.mirror, 0f)
        assertEquals(0f, TemplateFxCustom().background.kaleido, 0f)
        assertFalse(VisualizerSettings().backgroundMirrored)
        // Reflector is opt-in only and reproduces the old look.
        assertEquals(1f, TemplateFrameLogic.edgeAlpha(
            -0.05f, 0.5f, TemplateEdgeFinish.REFLETOR), 0f)
        assertTrue(TemplateEdgeFinish.REFLETOR.label
            .contains("Refletor"))
        assertTrue(TemplateEdgeFinish.SUAVE.label
            .contains("Tradicional"))
        // Fresh templates start traditional + blurred glow, clean.
        val fresh = TemplateFrameCustom().withNewTemplateFinish()
        assertEquals(TemplateEdgeFinish.SUAVE, fresh.edgeFinish)
        assertEquals(TemplateBackdrop.DESFOCADO, fresh.backdrop)
    }

    @Test fun versionIs1790SemRefletor222() {
        val gradle = (File("app/build.gradle.kts")
            .takeIf { it.exists() } ?: File("build.gradle.kts"))
            .readText()
        assertTrue(gradle.contains("versionCode = 222"))
        assertTrue(gradle.contains(
            "versionName = \"1.79.0-sem-refletor\""))
    }
}
