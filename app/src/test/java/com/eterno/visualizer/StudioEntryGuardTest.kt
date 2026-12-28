package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.61.0: opening a studio must never kill the process silently. The renderer
 * guards its surface and frame, base shaders link through runCatching with a
 * recorded diagnostic, and a refused program is skipped instead of drawn.
 */
class StudioEntryGuardTest {
    private fun source(name: String): String {
        val file = java.io.File("src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.isFile }
            ?: java.io.File("app/src/main/java/com/eterno/visualizer/$name")
        return file.readText()
    }

    @Test fun rendererSurfaceAndFrameAreGuarded() {
        val code = source("EternoGpuPreview.kt")
        assertTrue(code.contains("guardRenderer(\"onSurfaceCreated\") { onSurfaceCreatedInner() }"))
        assertTrue(code.contains("guardRenderer(\"onDrawFrame\") { onDrawFrameInner() }"))
        // First failure wins; later frames are the black fallback, no error loop.
        assertTrue(code.contains("if (renderFailure != null)"))
        assertTrue(code.contains("renderFailure = stage"))
        assertTrue(code.contains("EternoDiagnostics.record(appContext, stage, settings.scene.name, error"))
        // A new surface retries instead of staying black forever.
        assertTrue(code.contains("renderFailure = null"))
    }

    @Test fun baseShadersLinkThroughRunCatching() {
        val code = source("EternoGpuPreview.kt")
        listOf("BACKGROUND_FS", "CHROME_FS", "ELEMENTAL_FS", "BARS_FS",
            "TITLE_FS", "TIMER_FX_FS", "BLUR_FS", "COMPOSITE_FS").forEach { name ->
            assertTrue(name, code.contains("linkBase(\"$name\""))
        }
        // No base program is linked bare any more (lazy scene shaders keep
        // their own runCatching blocks further down the file).
        listOf("sceneProgram = link(", "chromeProgram = link(", "elementsProgram = link(",
            "barsProgram = link(", "titleProgram = link(", "blurProgram = link(",
            "compositeProgram = link(").forEach { bare ->
            assertFalse(bare, code.contains(bare))
        }
    }

    @Test fun refusedProgramsAreSkippedNotDrawn() {
        val code = source("EternoGpuPreview.kt")
        assertTrue(code.contains("if (program == 0)"))
        assertTrue(code.contains("if (compositeProgram == 0)"))
        assertTrue(code.contains("glBlitFramebuffer"))
        assertTrue(code.contains("if (blurProgram == 0) return"))
        assertTrue(code.contains("if (titleProgram == 0) return"))
        assertTrue(code.contains("if (barsProgram == 0) return"))
    }

    @Test fun diagnosticEntryCarriesStageSceneAndTrace() {
        val entry = EternoDiagnostics.formatEntry(
            "2026-12-28 20:53:00", "link:COMPOSITE_FS", "COVER_STAGE",
            "etapa do quadro: composite", "java.lang.IllegalStateException: Falha no link GLSL: x")
        assertTrue(entry.contains("Etapa: link:COMPOSITE_FS"))
        assertTrue(entry.contains("Cena: COVER_STAGE"))
        assertTrue(entry.contains("Falha no link GLSL"))
        assertEquals("diagnostico-eterno.txt", EternoDiagnostics.FILE_NAME)
    }

    @Test fun crashRecorderIsInstalledBeforeContent() {
        val code = source("MainActivity.kt")
        val install = code.indexOf("EternoDiagnostics.installCrashRecorder(this)")
        val content = code.indexOf("setContent {")
        assertTrue(install in 0 until content)
    }
}
