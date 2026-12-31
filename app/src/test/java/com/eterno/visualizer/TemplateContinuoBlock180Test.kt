package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 80 (1.80.0-template-continuo): founder prints 11:29 — the
 * 1.79 fix removed the reflector but left a coloured border around
 * a cut-out black rectangle. His diagnosis: "em vez de deixar o
 * template continuo você pegou a câmera e cortou e colocou um fundo
 * por cima". Correct model: the template is ALWAYS full-bleed;
 * shrinking moves the scene camera back (wider field of view), so
 * the conjunto gets smaller inside a continuous scene and the
 * sides that normally sit outside the phone's limit appear. No
 * cut-out, no margin painted over, no coloured border by default.
 */
class TemplateContinuoBlock180Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    @Test fun cameraZoomsOutAndSceneCoversWholeFrame() {
        for (scale in listOf(0.40f, 0.61f, 0.77f, 0.82f, 1f, 1.35f)) {
            val frame = TemplateFrameCustom(scale = scale)
            assertTrue(frame.continuous)
            assertEquals(scale, frame.cameraScale, 0f)
            // Screen corners see design space beyond 0..1 when
            // zoomed out: real continuous background, alpha 1.
            val (u, v) = TemplateFrameLogic.cameraUv(0f, 0f, frame)
            if (scale < 1f) {
                assertTrue("$scale u=$u", u < 0f)
                assertTrue("$scale v=$v", v < 0f)
            }
            for (finish in TemplateEdgeFinish.values()) {
                assertEquals(1f, TemplateFrameLogic.edgeAlpha(
                    u, v, finish), 0f)
            }
        }
        // Position moves the camera/conjunto, never opens a margin.
        val moved = TemplateFrameCustom(
            scale = 0.61f, offsetX = 0.1f, offsetY = -0.1f)
        assertEquals(0.1f, moved.cameraOffsetX, 0f)
        assertEquals(-0.1f, moved.cameraOffsetY, 0f)
        // Refletor is the only non-continuous, explicit option.
        val refletor = TemplateFrameCustom(
            scale = 0.61f, edgeFinish = TemplateEdgeFinish.REFLETOR)
        assertFalse(refletor.continuous)
        assertEquals(1f, refletor.cameraScale, 0f)
    }

    @Test fun freshAndSavedProjectsOpenFullBleedNoColouredMargin() {
        val fresh = TemplateFrameCustom().withNewTemplateFinish()
        assertEquals(TemplateEdgeFinish.SUAVE, fresh.edgeFinish)
        assertEquals(TemplateBackdrop.PRETO, fresh.backdrop)
        assertTrue(fresh.continuous)
        // Every fresh preset: continuous, no coloured backdrop.
        for (preset in StudioPreset.values()) {
            val frame = preset.apply().templateFrame
            assertTrue(preset.label, frame.continuous)
            assertEquals(preset.label, TemplateBackdrop.PRETO,
                frame.backdrop)
        }
        // Saved 1.79 project (Suave + gradient margin) opens
        // continuous: the coloured border is gone, size kept.
        val saved = TemplateFrameCustom(
            scale = 0.77f, edgeFinish = TemplateEdgeFinish.SUAVE,
            backdrop = TemplateBackdrop.GRADIENTE)
        assertTrue(saved.continuous)
        assertEquals(0.77f, saved.cameraScale, 0f)
    }

    @Test fun rendererMovesCameraNotCutOutPlusMargin() {
        val renderer = src("EternoGpuPreview.kt")
        // Vertex camera expands vUv beyond 0..1 when zoomed out.
        assertTrue(renderer.contains("uniform float uCamScale"))
        assertTrue(renderer.contains(
            "vUv = 0.5 + (uv - 0.5 - uCamOffset) / cs"))
        // Scene passes apply the camera; intermediates/overlays
        // stay identity so nothing shrinks twice.
        assertTrue(renderer.countOccurrences("applyCam(") >= 15)
        assertTrue(renderer.countOccurrences("identityCam(") >= 15)
        // Composite does not shrink/cut in continuous mode.
        assertTrue(renderer.contains("uniform float uContinuous"))
        assertTrue(renderer.contains("if (uContinuous < 0.5)"))
        assertTrue(renderer.contains(
            "float edgeAlpha = uContinuous > 0.5 ? 1.0"))
        // Geometry bars move with the same camera.
        assertTrue(renderer.contains(
            "geometry.clear(width, height, camScale, camOffX, camOffY)"))
        // Panel: backdrop only inside the explicit Refletor option.
        val panel = src("TemplateFramePanel.kt")
        assertTrue(panel.contains(
            "if (frame.edgeFinish == TemplateEdgeFinish.REFLETOR)"))
        assertTrue(panel.contains("estrutura do template"))
        assertTrue(TemplateEdgeFinish.SUAVE.label
            .contains("contínuo"))
    }

    @Test fun versionIs1800TemplateContinuo223() {
        val gradle = (File("app/build.gradle.kts")
            .takeIf { it.exists() } ?: File("build.gradle.kts"))
            .readText()
        assertTrue(gradle.contains("versionCode = 223"))
        assertTrue(gradle.contains(
            "versionName = \"1.80.0-template-continuo\""))
    }

    private fun String.countOccurrences(needle: String): Int =
        split(needle).size - 1
}
