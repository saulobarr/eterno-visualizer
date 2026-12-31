package com.eterno.visualizer

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 81 (1.84.0-shake-no-tempo): founder print 12:38 at 59% —
 * the border closed into a wavy square around the structure.
 * He asked for two straight infinite lines, then for the choice:
 * "Adicione opção de infinito ou circular". Infinito is the
 * default (two straight lines edge to edge, same at any size or
 * position); Circular keeps the closed wavy outline. Same block:
 * "Coloca o número 30 de novo personalizável, sumiu do template"
 * — badge back visible by default at every size, 0..999, size
 * and colour, show/hide.
 */
class BordaInfinitaBlock181Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    @Test fun infinitoIsDefaultAndCircularIsExplicitChoice() {
        assertEquals(CoverBorderLineMode.INFINITO,
            CoverStageControls().borderLineMode)
        assertEquals("Infinito", CoverBorderLineMode.INFINITO.label)
        assertEquals("Circular", CoverBorderLineMode.CIRCULAR.label)
        // Every fresh preset starts Infinito.
        for (preset in StudioPreset.values()) {
            assertEquals(preset.label, CoverBorderLineMode.INFINITO,
                preset.apply().cover.borderLineMode)
        }
        // Panel chips in PT-BR, in the copied catalog panel.
        val panel = src("CoverStagePanelSections.kt")
        assertTrue(panel.contains("\"Formato da borda\""))
        assertTrue(panel.contains("CoverBorderLineMode.values()"))
    }

    @Test fun borderModeJsonDefaultsInfinitoAndRoundTrips() {
        // Old project without the field opens Infinito.
        val old = CoverStageJson.read(JSONObject("{}"))
        assertEquals(CoverBorderLineMode.INFINITO, old.borderLineMode)
        for (mode in CoverBorderLineMode.values()) {
            val json = CoverStageJson.write(
                CoverStageControls(player3d = CoverPlayer3dFx(custom =
                CoverPlayerCustom(borderLineMode = mode))))
            val back = CoverStageJson.read(json)
            assertEquals(mode, back.borderLineMode)
        }
    }

    @Test fun shadersDrawStraightInfiniteLinesOrClosedCircular() {
        val stage = src("CoverStageShader.kt")
        // Infinito: distance to the two horizontal lines only,
        // spectrum repeats along x — never closes at the sides.
        assertTrue(stage.contains("uniform float uBorderMode"))
        assertTrue(stage.contains(
            "ringO = abs(Pc.y - bc.y) - bh2.y"))
        assertTrue(stage.contains(
            "float dy = abs(Pc.y - C.y) - (0.5 * S + off)"))
        val player = src("CoverPlayerShader.kt")
        assertTrue(player.contains("uniform float uBorderMode"))
        assertTrue(player.contains(
            "abs(p.y) - (side * 0.5 + off)"))
        // Composite equivalent for non-Cover templates.
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains(
            "abs(abs(pp2.y) - target)"))
        assertTrue(renderer.contains("uBorderMode"))
        // Moldura stays an explicit edge finish only.
        assertTrue(TemplateEdgeFinish.MOLDURA.label == "Moldura")
        assertEquals(TemplateEdgeFinish.SUAVE,
            TemplateFrameCustom().withNewTemplateFinish().edgeFinish)
    }

    @Test fun badgeVisibleByDefaultAtExtremeSizes() {
        // Default on, number 30, customizable 0..999.
        val custom = CoverPlayerCustom()
        assertTrue(custom.badge30)
        assertEquals(30, custom.badgeNumber)
        assertEquals(0, CoverPlayerCustom(badgeNumber = -5)
            .sanitized().badgeNumber)
        assertEquals(999, CoverPlayerCustom(badgeNumber = 5000)
            .sanitized().badgeNumber)
        // Old saved project (incl. 1.77-era badge off, no V2
        // marker) reopens with the number back on.
        val oldJson = JSONObject().put("playerBadge30", false)
        val old = CoverStageJson.read(oldJson)
        assertTrue(old.player3d.custom.badge30)
        assertEquals(30, old.player3d.custom.badgeNumber)
        // Turning it off now is respected via the V2 marker.
        val offJson = CoverStageJson.write(CoverStageControls(
            player3d = CoverPlayer3dFx(custom =
                CoverPlayerCustom(badge30 = false, badgeNumber = 7,
                    badgeSize = 1.2f, badgeColorHex = "#FFC93D"))))
        val off = CoverStageJson.read(offJson)
        assertFalse(off.player3d.custom.badge30)
        assertEquals(7, off.player3d.custom.badgeNumber)
        assertEquals(1.2f, off.player3d.custom.badgeSize, 0f)
        assertEquals("#FFC93D", off.player3d.custom.badgeColorHex)
        // Root fix: continuous camera must not double-compensate
        // the pixel size (that mip-faded digits away at 59%), and
        // the glyph LOD is capped so digits never vanish small.
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains(
            "if (s.templateFrame.continuous) 1f"))
        val player = src("CoverPlayerShader.kt")
        assertTrue(player.contains("clamp(log2(160.0 * pq"))
        assertTrue(player.contains("uBadgeValue"))
        // Panel controls present.
        val panel = src("CoverStagePanel.kt")
        assertTrue(panel.contains("Selo no círculo (número)"))
        assertTrue(panel.contains("Número do selo"))
        assertTrue(panel.contains("Tamanho do selo"))
        assertTrue(panel.contains("Cor do selo"))
        // Extreme sizes keep the continuous full-bleed frame.
        for (scale in listOf(0.40f, 0.59f, 1f, 1.35f)) {
            assertTrue(TemplateFrameCustom(scale = scale).continuous)
        }
    }

    @Test fun versionIs1820LinhaContinua225() {
        val gradle = (File("app/build.gradle.kts")
            .takeIf { it.exists() } ?: File("build.gradle.kts"))
            .readText()
        assertTrue(gradle.contains("versionCode = 227"))
        assertTrue(gradle.contains(
            "versionName = \"1.84.0-shake-no-tempo\""))
    }
}
