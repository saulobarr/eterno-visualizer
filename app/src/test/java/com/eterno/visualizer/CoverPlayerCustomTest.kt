package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 1.64.0: Player Preto personalização. The founder asked to grow/shrink the two
 * red bands (mais aberto / mais fechado) and the whole template, so it is never
 * cut by the screen. The bands are the Prévia player's two accent bands: the
 * progress line (with its spectrum needles) and the waveform tape.
 */
@org.junit.Ignore("diagnostic") class CoverPlayerCustomTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun defaultsAreTheApprovedLookInBothPresets() {
        assertEquals(CoverPlayerCustom(), CoverPlayerCustom(redBars = 1f, templateScale = 1f))
        listOf(StudioPreset.SHORT_BLACK_PLAYER, StudioPreset.COVER_BLACK_PLAYER).forEach {
            assertEquals(CoverPlayerCustom(), it.apply().cover.player3d.custom)
            assertEquals(CoverPlayerStyle.PREVIEW, it.apply().cover.playerStyle)
        }
        // At 1.0 the effective scale is exactly the old fitted scale, both formats.
        for (aspect in floatArrayOf(9f / 16f, 16f / 9f)) {
            assertEquals(
                CoverPlayerMath.scale(CoverPlayerStyle.PREVIEW, aspect, .5f),
                CoverPlayerMath.effectiveScale(CoverPlayerStyle.PREVIEW, aspect, .5f, CoverPlayerCustom()),
                1e-6f
            )
        }
    }

    @Test fun rangesClampAndBadValuesFallBackToOne() {
        val big = CoverPlayerCustom(redBars = 9f, templateScale = 9f).sanitized()
        assertEquals(CoverPlayerCustom.MAX_RED_BARS, big.redBars, 0f)
        assertEquals(CoverPlayerCustom.MAX_TEMPLATE_SCALE, big.templateScale, 0f)
        val small = CoverPlayerCustom(redBars = -1f, templateScale = 0f).sanitized()
        assertEquals(CoverPlayerCustom.MIN_RED_BARS, small.redBars, 0f)
        assertEquals(CoverPlayerCustom.MIN_TEMPLATE_SCALE, small.templateScale, 0f)
        val bad = CoverPlayerCustom(Float.NaN, Float.POSITIVE_INFINITY).sanitized()
        assertEquals(CoverPlayerCustom(), bad)
        assertTrue(CoverPlayerCustom.MIN_RED_BARS < 1f && CoverPlayerCustom.MAX_RED_BARS > 1f)
        assertTrue(CoverPlayerCustom.MIN_TEMPLATE_SCALE < 1f && CoverPlayerCustom.MAX_TEMPLATE_SCALE > 1f)
    }

    @Test fun templateScaleShrinksAndGrowsTheWholePlayerInBothFormats() {
        for (aspect in floatArrayOf(9f / 16f, 16f / 9f)) {
            val base = CoverPlayerMath.effectiveScale(
                CoverPlayerStyle.PREVIEW, aspect, .5f, CoverPlayerCustom())
            val small = CoverPlayerMath.effectiveScale(
                CoverPlayerStyle.PREVIEW, aspect, .5f, CoverPlayerCustom(templateScale = .6f))
            val large = CoverPlayerMath.effectiveScale(
                CoverPlayerStyle.PREVIEW, aspect, .5f, CoverPlayerCustom(templateScale = 1.3f))
            assertEquals(base * .6f, small, 1e-5f)
            assertEquals(base * 1.3f, large, 1e-5f)
            // The ring round the card follows the same scale.
            val boxBase = FloatArray(CoverPlayerMath.BOX_SIZE)
            val boxSmall = FloatArray(CoverPlayerMath.BOX_SIZE)
            CoverPlayerMath.ringBox(CoverPlayerStyle.PREVIEW, aspect, .5f, 0f, 1f, boxBase)
            CoverPlayerMath.ringBox(CoverPlayerStyle.PREVIEW, aspect, .5f, 0f, 1f, boxSmall,
                CoverPlayerCustom(templateScale = .6f))
            assertTrue(boxSmall[CoverPlayerMath.BOX_HW] < boxBase[CoverPlayerMath.BOX_HW])
            assertTrue(boxSmall[CoverPlayerMath.BOX_HH] < boxBase[CoverPlayerMath.BOX_HH])
        }
        // Other styles keep the old card-size slider, untouched by the new control.
        assertEquals(
            CoverPlayerMath.scale(CoverPlayerStyle.GLASS, 9f / 16f, .8f),
            CoverPlayerMath.effectiveScale(CoverPlayerStyle.GLASS, 9f / 16f, .8f,
                CoverPlayerCustom(redBars = 1.6f, templateScale = .4f)),
            1e-6f
        )
    }

    @Test fun survivesSaveAndOpenAndOldProjectsKeepTheirPicture() {
        val base = CoverStageControls.blackPlayer()
        val c = base.copy(player3d = base.player3d.copy(
            custom = CoverPlayerCustom(redBars = 1.4f, templateScale = .7f)))
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        // A look never removes the personalização (player keys are layout).
        assertEquals(c.player3d.custom, CoverLooks.apply(CoverLook.VHS_90, c).player3d.custom)
        // Project saved before 1.64.0: no new keys, old card size becomes the
        // template size, so the picture is the same as before the update.
        val old = CoverStageJson.write(
            CoverStageControls.blackPlayer().copy(playerSize = .8f)).apply {
            remove("playerRedBars"); remove("playerTemplateScale")
        }
        val read = CoverStageJson.read(old)
        assertEquals(1f, read.player3d.custom.redBars, 0f)
        assertEquals(CoverPlayerMath.sizeFactor(.8f), read.player3d.custom.templateScale, 1e-6f)
        assertEquals(
            CoverPlayerMath.scale(CoverPlayerStyle.PREVIEW, 16f / 9f, .8f),
            CoverPlayerMath.effectiveScale(CoverPlayerStyle.PREVIEW, 16f / 9f, .8f, read.player3d.custom),
            1e-5f
        )
        // Empty/ancient JSON opens with the approved defaults.
        assertEquals(CoverPlayerCustom(), CoverStageJson.read(org.json.JSONObject()).player3d.custom)
    }

    @Test fun shaderRendererAndPanelContract() {
        val shader = CoverPlayerShader.FRAGMENT
        assertTrue(shader.contains("uniform float uRedBars;"))
        assertTrue(shader.contains("uniform float uTemplateScale;"))
        // Both red bands follow the control: progress line and waveform tape.
        assertTrue(shader.contains("float rb = clamp(uRedBars, 0.5, 1.6);"))
        assertTrue(shader.contains("0.0028 * rb"))
        assertTrue(shader.contains("0.0062 * rb"))
        // Shrinking the template pulls the tape ends in instead of leaving them cut.
        assertTrue(shader.contains("float tapeHalf = halfW * clamp(uTemplateScale, 0.4, 1.35);"))
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains("uniform1f(p, \"uRedBars\", previewCustom.redBars)"))
        assertTrue(renderer.contains("uniform1f(p, \"uTemplateScale\", previewCustom.templateScale)"))
        assertTrue(renderer.contains(
            "CoverPlayerMath.effectiveScale(style, aspect, c.playerSize, c.player3d.custom)"))
        // UI: clear PT-BR labels, only in the Prévia/Player Preto branch, and the
        // panel composable keeps its small signature (VerifyError lesson, block 62).
        val panel = src("CoverStagePanel.kt")
        assertTrue(panel.contains("\"Barras vermelhas\""))
        // 1.75.0: this is the player element size; the whole-template
        // size lives at the top of Personalizar for every template.
        assertTrue(panel.contains("CompactLevel(\"Tamanho do player (capa, título e onda)\""))
        assertTrue(src("TemplateFramePanel.kt").contains(
            "CompactLevel(\"Tamanho geral do template\""))
        assertTrue(panel.contains("internal fun CoverPlayerGroup(c: CoverStageControls, set: (CoverStageControls) -> Unit)"))
        val previewBranch = panel.indexOf("if (c.playerStyle == CoverPlayerStyle.PREVIEW)")
        assertTrue(previewBranch > 0 && panel.indexOf("\"Barras vermelhas\"") > previewBranch)
        // Grouped holder nested in player3d: CoverStageControls is at the JVM
        // constructor limit, so it must not gain even one more field.
        val stage = src("CoverStage.kt")
        assertTrue(!stage.contains("val playerCustom:"))
        assertTrue(!stage.contains("val playerRedBars:"))
        assertTrue(!stage.contains("val playerTemplateScale:"))
        assertTrue(src("CoverPlayer3d.kt").contains(
            "val custom: CoverPlayerCustom = CoverPlayerCustom()"))
    }
}
