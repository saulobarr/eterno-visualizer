package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.65.0 Paredão de Som, etapa 1 (MVP visual): speaker wall, crowned SS,
 * series/centre/push controls, YouTube 16:9 + Shorts 9:16 from one scene.
 */
class ParedaoDeSomTest {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun presetsConfigureSceneFormatsAndGallery() {
        val long = StudioPreset.PAREDAO
        val shorts = StudioPreset.SHORT_PAREDAO
        assertEquals(MainScreensLogic.CreateCategory.LONG, MainScreensLogic.categoryOf(long))
        assertEquals(MainScreensLogic.CreateCategory.SHORTS, MainScreensLogic.categoryOf(shorts))
        assertTrue(long in MainScreensLogic.gallery && shorts in MainScreensLogic.gallery)
        assertTrue(long in MainScreensLogic.featured && shorts in MainScreensLogic.featured)
        assertEquals(StudioScene.PAREDAO, long.apply().scene)
        assertEquals(StudioScene.PAREDAO, shorts.apply().scene)
        // The format travels with the preset, even through curatedFor.
        assertEquals(ExportSize.LANDSCAPE_1080, long.apply().exportSize)
        assertEquals(ExportSize.PORTRAIT_1080, shorts.apply().exportSize)
        assertEquals(ExportSize.LANDSCAPE_1080,
            long.curatedFor(VisualizerSettings()).exportSize)
        assertEquals(ExportSize.PORTRAIT_1080,
            shorts.curatedFor(VisualizerSettings(exportSize = ExportSize.LANDSCAPE_1080)).exportSize)
        assertEquals(long, MainScreensLogic.presetFor(StudioScene.PAREDAO))
        // Brand series and SS centre by default; no strong flash.
        listOf(long, shorts).forEach {
            val s = it.apply()
            assertEquals(ParedaoSeries.MARCA, s.paredao.series)
            assertEquals(ParedaoCenterMode.SS, s.paredao.centerMode)
            assertEquals(0f, s.beatFlash, 0f)
            assertFalse(s.impactFrames)
            assertFalse(s.showTimecode)
        }
        // Same scene reframed: 7x4 landscape, 4x6 portrait.
        assertEquals(7, ParedaoFrameLogic.gridColumns(16f / 9f))
        assertEquals(4, ParedaoFrameLogic.gridRows(16f / 9f))
        assertEquals(4, ParedaoFrameLogic.gridColumns(9f / 16f))
        assertEquals(6, ParedaoFrameLogic.gridRows(9f / 16f))
    }

    @Test fun seriesSwapTheWholePalette() {
        assertEquals(Color(0xFFFF2E88), ParedaoSeries.MARCA.primary)
        assertEquals(Color(0xFF7B2FFF), ParedaoSeries.MARCA.support)
        assertEquals(Color(0xFFFF1E1E), ParedaoSeries.HARDTEKK.primary)
        assertEquals(Color(0xFFFF6A00), ParedaoSeries.HARDTEKK.support)
        // Every series is a distinct pair.
        val pairs = ParedaoSeries.values().map { it.primary to it.support }
        assertEquals(pairs.size, pairs.distinct().size)
    }

    @Test fun controlsSanitizeToTheirRanges() {
        val wild = ParedaoControls(conePush = 9f, ledIntensity = -1f,
            dropOpenStrength = Float.NaN).sanitized()
        assertEquals(2f, wild.conePush, 0f)
        assertEquals(0f, wild.ledIntensity, 0f)
        assertEquals(1f, wild.dropOpenStrength, 0f)
        assertEquals(ParedaoControls(), ParedaoControls().sanitized())
    }

    @Test fun kickEnvelopeAndDropOpeningAreMediaTimeOnly() {
        assertEquals(0f, ParedaoFrameLogic.kickEnvelope(-1f, 1f), 0f)
        assertTrue(ParedaoFrameLogic.kickEnvelope(0f, 1f) > 0.9f)
        assertTrue(ParedaoFrameLogic.kickEnvelope(90f, 1f) <
            ParedaoFrameLogic.kickEnvelope(0f, 1f))
        assertEquals(0f, ParedaoFrameLogic.kickEnvelope(900f, 1f), 0f)
        // Opening follows the drop; disabled or zero strength never opens.
        assertTrue(ParedaoFrameLogic.openAmount(1f, ParedaoControls()) > 0.9f)
        assertEquals(0f, ParedaoFrameLogic.openAmount(0f, ParedaoControls()), 0f)
        assertEquals(0f, ParedaoFrameLogic.openAmount(1f,
            ParedaoControls(dropOpen = false)), 0f)
        assertEquals(0f, ParedaoFrameLogic.openAmount(1f,
            ParedaoControls(dropOpenStrength = 0f)), 0f)
    }

    @Test fun settingsRoundTripAndOldProjectsOpenWithDefaults() {
        val original = StudioPreset.PAREDAO.apply().copy(
            paredao = ParedaoControls(series = ParedaoSeries.HARDTEKK,
                centerMode = ParedaoCenterMode.SS_CAPA, conePush = 1.4f,
                ledIntensity = 0.6f, dropOpen = false, dropOpenStrength = 0.5f),
            songTitle = "Teste", songArtist = "Saulo Songs")
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(original))
        assertEquals(StudioScene.PAREDAO, restored.scene)
        assertEquals(original.paredao, restored.paredao)
        assertEquals("Teste", restored.songTitle)
        // A project saved before the paredao field existed opens with defaults.
        val old = VisualizerProjectStore.serialize(StudioPreset.SHORT_PAREDAO.apply())
            .replace(Regex(""""paredao":\{[^}]*\},"""), "")
        assertFalse(old.contains("\"paredao\""))
        val migrated = VisualizerProjectStore.deserialize(old)
        assertEquals(StudioScene.PAREDAO, migrated.scene)
        assertEquals(ParedaoControls(), migrated.paredao)
    }

    @Test fun shaderDeclaresGles30AudioUniformsAndProceduralWall() {
        val fs = ParedaoShader.FRAGMENT
        assertTrue(fs.trimStart().startsWith("#version 300 es"))
        listOf("uniform float uTime;", "uniform float uKick;", "uniform float uKickAge;",
            "uniform float uHat;", "uniform float uDrop;", "uniform float uOpen;",
            "uniform float uConePush;", "uniform float uCenterMode;",
            "uniform sampler2D uBands;", "uniform sampler2D uCover;",
            "uniform vec3 uColor0;", "uniform vec3 uColor1;")
            .forEach { assertTrue(it, fs.contains(it)) }
        // Cabinet/cone/tweeter/LED and the crowned SS are procedural SDFs.
        assertTrue(fs.contains("float sdS(vec2 p)"))
        assertTrue(fs.contains("float sdCrown(vec2 p)"))
        assertTrue(fs.contains("ledLevel"))
        assertTrue(fs.contains("conePulse"))
    }

    @Test fun rendererLazyCompilesWithFallbackAndControlsStayGrouped() {
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("runCatching { link(FULLSCREEN_VS, ParedaoShader.FRAGMENT) }"))
        assertTrue(r.contains("if (paredaoProgram < 0)"))
        assertTrue(r.contains("ParedaoFrameLogic.openAmount(beatFrame.drop, controls)"))
        assertTrue(r.contains("uniform1f(p, \"uTime\", mediaTimeMs / 1000f)"))
        // Controls live in their own holder, never as new CoverStageControls fields.
        val settings = src("VisualizerSettings.kt")
        assertTrue(settings.contains("val paredao: ParedaoControls = ParedaoControls()"))
        assertFalse(src("CoverStage.kt").contains("paredao", ignoreCase = true))
        // The panel group is visible only in this scene.
        assertTrue(src("EternoPersonalizationTabs.kt").contains("if (settings.isParedao)"))
        assertTrue(src("StudioTemplateThumbnail.kt")
            .contains("StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO"))
    }

    @Test fun composableSignaturesStayTiny() {
        // VerifyError lesson (block 62): holders from the start, few parameters.
        val panel = src("ParedaoStudioControls.kt")
        assertTrue(panel.contains("internal fun ParedaoStudioControls(args: ParedaoPanelArgs)"))
        assertTrue(panel.contains("internal class ParedaoPanelArgs("))
        assertTrue(panel.lines().size <= 220)
    }
}
