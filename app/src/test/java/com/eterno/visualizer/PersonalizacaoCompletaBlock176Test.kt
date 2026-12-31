package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 76 (1.76.0-personalizacao-completa): the founder tested
 * 1.75 and said "não mudou nada, tu só colocou tamanho e posição" —
 * he had asked for EVERYTHING customizable in Barras do Baile /
 * Player Preto in every other template. This block audits the
 * categories (capa/centro, fundo, barras/onda, cores, brilho,
 * partículas, reação ao grave, efeitos, textos, tamanho/posição)
 * per family and fills the gaps: shared composite groups (cor da
 * imagem, brilho, escurecer fundo, partículas, tremida/pulso/RGB)
 * in every template, centre/title/bars controls for Paredão and
 * Turbo/Laser, bars in Simple for the classics. "Tamanho e
 * posição" is collapsible with per-template memory, and shrinking
 * no longer cuts edge effects straight ("Acabamento da borda":
 * Suave/Moldura/Cheio, fresh templates start Suave, saved projects
 * open as saved).
 */
class PersonalizacaoCompletaBlock176Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    @Test fun everyPresetCoversEveryPersonalizationCategory() {
        for (preset in StudioPreset.values()) {
            assertTrue(preset.label,
                PersonalizationCoverage.coversEveryCategory(preset))
            assertEquals(preset.label,
                PersonalizationCategory.values().toSet(),
                PersonalizationCoverage.categoriesOf(
                    TemplateFrameLogic.familyOf(preset)))
        }
        // Shorts and long alike, kaleidoscope included.
        assertTrue(StudioPreset.values().filter { it.isShort }
            .all { PersonalizationCoverage.coversEveryCategory(it) })
        assertTrue(StudioPreset.values().filter { it.isCoverLong }
            .all { PersonalizationCoverage.coversEveryCategory(it) })
        assertTrue(PersonalizationCoverage.coversEveryCategory(
            StudioPreset.SHORT_KALEIDO_PLAYER))
    }

    @Test fun sharedGroupsAreInVisualTabForEveryTemplate() {
        val tabs = src("EternoPersonalizationTabs.kt")
        // After the family panels, outside any family branch, no
        // advanced gate: Simple and Advanced both get them.
        val fxAt = tabs.indexOf("TemplateFxGroups(TemplateFxPanelArgs(")
        assertTrue(fxAt > 0)
        for (familyPanel in listOf("ParedaoStudioControls(",
                "SignatureStageStudioControls(",
                "SpectrumRingStudioControls(",
                "KaleidoPlayerStudioControls(", "CoverStagePanel(")) {
            assertTrue(familyPanel, fxAt > tabs.indexOf(familyPanel))
        }
        val panel = src("TemplateFxPanel.kt")
        for (label in listOf("Cores e brilho", "Brilho geral (glow da tela)",
                "Brilho da imagem", "Contraste",
                "Saturação (força das cores)", "Fundo e atmosfera",
                "Escurecer o fundo", "Vinheta", "Grão de filme",
                "Partículas", "Quantidade de partículas",
                "Tamanho das partículas", "Velocidade das partículas",
                "Reação ao grave e efeitos", "Força do grave (kick)",
                "Soco do espectro", "Tremida da tela no grave",
                "Pulso (zoom) no grave", "Separação RGB",
                "Onda de choque (refração)", "Gotas na lente",
                "Lente (olho de peixe)", "Posterizar (tons)")) {
            assertTrue(label, panel.contains(label))
        }
        // Every shared control is wired to the composite or to the
        // flat field that already fed it — no inert sliders.
        val renderer = src("EternoGpuPreview.kt")
        for (uniform in listOf("uGrade", "uBackgroundDim",
                "uParticles", "uPulseZoom", "uAccentColor")) {
            assertTrue(uniform, renderer.contains(
                "uniform3f(compositeProgram, \"$uniform\"") ||
                renderer.contains(
                    "uniform1f(compositeProgram, \"$uniform\""))
            assertTrue(uniform, renderer.contains("uniform vec3 $uniform;") ||
                renderer.contains("uniform float $uniform;"))
        }
        assertTrue(renderer.contains("s.glowStrength * 0.9f"))
        assertTrue(renderer.contains("s.chromaticStrength +"))
        assertTrue(renderer.contains("s.vignetteStrength"))
        assertTrue(renderer.contains("s.filmGrain"))
        // Neutral defaults: fresh template fx changes nothing.
        for (preset in StudioPreset.values()) {
            assertTrue(preset.label, preset.apply().templateFx.isNeutral)
        }
    }

    @Test fun thinFamiliesGainedCentreBarsAndTitleControls() {
        // Paredão: centre size/position + title size.
        val paredaoPanel = src("ParedaoStudioControls.kt")
        assertTrue(paredaoPanel.contains("Tamanho do centro"))
        assertTrue(paredaoPanel.contains("Posição vertical do centro"))
        assertTrue(paredaoPanel.contains("Tamanho do título"))
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains(
            "layout.panelHalfX * controls.centerSize"))
        assertTrue(renderer.contains(
            "layout.panelCenterY + controls.centerY"))
        assertTrue(renderer.contains("titleScale = paredao.titleSize"))
        // Turbo/Laser: centre size/position, bars, title size.
        val stagePanel = src("SignatureStageControls.kt")
        assertTrue(stagePanel.contains("Tamanho do display central"))
        assertTrue(stagePanel.contains("Tamanho do telão"))
        assertTrue(stagePanel.contains("Posição vertical do centro"))
        assertTrue(stagePanel.contains(
            "Barras abertas/fechadas (comprimento)"))
        assertTrue(stagePanel.contains("Tamanho do título"))
        for (shader in listOf(TurboDashShader.FRAGMENT,
                LaserCageShader.FRAGMENT)) {
            assertTrue(shader.contains("uniform float uCenterSize;"))
            assertTrue(shader.contains("uniform float uCenterY;"))
            assertTrue(shader.contains("uniform float uBarsLength;"))
            assertTrue(shader.contains("clamp(uCenterSize"))
            assertTrue(shader.contains("clamp(uBarsLength"))
        }
        assertTrue(renderer.contains(
            "uniform1f(prog, \"uCenterSize\", controls.centerSize)"))
        assertTrue(renderer.contains(
            "uniform1f(prog, \"uBarsLength\", controls.barsLength)"))
        assertTrue(renderer.contains("titleScale = controls.titleSize"))
        // Classics: bars open/closed + count in Simple mode.
        val tabs = src("EternoPersonalizationTabs.kt")
        assertTrue(tabs.contains(
            "Barras abertas/fechadas (espessura)"))
        assertTrue(tabs.contains("Quantidade de barras"))
        // Cover without player: accent shortcuts in the top group.
        val framePanel = src("TemplateFramePanel.kt")
        assertTrue(framePanel.contains(
            "Cor de destaque dos efeitos (#RRGGBB)"))
        assertTrue(framePanel.contains(
            "Cor do anel em volta da capa (#RRGGBB)"))
    }

    @Test fun sizeSectionIsCollapsibleWithPerTemplateMemory() {
        val panel = src("TemplateFramePanel.kt")
        assertTrue(panel.contains("PersonalizationGroup(\"00\", " +
            "\"Tamanho e posição\""))
        assertTrue(panel.contains("initiallyExpanded = true"))
        assertTrue(panel.contains(
            "stateKey = TemplateFrameLogic.collapseStateKey(settings)"))
        // Different templates, different memory keys; same template,
        // same key (reopening remembers).
        val barras = StudioPreset.SHORT_BARRAS_BAILE.apply()
        val paredao = StudioPreset.SHORT_PAREDAO.apply()
        val kaleido = StudioPreset.SHORT_KALEIDO_PLAYER.apply()
        assertNotEquals(TemplateFrameLogic.collapseStateKey(barras),
            TemplateFrameLogic.collapseStateKey(paredao))
        assertNotEquals(TemplateFrameLogic.collapseStateKey(barras),
            TemplateFrameLogic.collapseStateKey(kaleido))
        assertEquals(TemplateFrameLogic.collapseStateKey(barras),
            TemplateFrameLogic.collapseStateKey(
                StudioPreset.SHORT_BARRAS_BAILE.apply()))
        // The group component remembers by that key.
        assertTrue(src("EternoPersonalizationPanel.kt")
            .contains("rememberSaveable(stateKey)"))
    }

    @Test fun edgeFinishFixesTheStraightCut() {
        // Suave/Moldura dissolve at the border; Cheio is the old edge.
        assertEquals(0f, TemplateFrameLogic.edgeAlpha(
            0f, 0.5f, TemplateEdgeFinish.SUAVE), 0f)
        assertEquals(0f, TemplateFrameLogic.edgeAlpha(
            -0.05f, 0.5f, TemplateEdgeFinish.SUAVE), 0f)
        assertTrue(TemplateFrameLogic.edgeAlpha(
            0.02f, 0.5f, TemplateEdgeFinish.SUAVE) in 0.01f..0.99f)
        assertEquals(1f, TemplateFrameLogic.edgeAlpha(
            0.5f, 0.5f, TemplateEdgeFinish.SUAVE), 0f)
        assertEquals(1f, TemplateFrameLogic.edgeAlpha(
            0f, 0.5f, TemplateEdgeFinish.CHEIO), 0f)
        // Fresh templates start Suave + blurred margin; the neutral
        // holder (old project) keeps Cheio + black.
        for (preset in StudioPreset.values()) {
            val frame = preset.apply().templateFrame
            assertEquals(preset.label, TemplateEdgeFinish.SUAVE,
                frame.edgeFinish)
            assertEquals(preset.label, TemplateBackdrop.DESFOCADO,
                frame.backdrop)
        }
        assertEquals(TemplateEdgeFinish.CHEIO,
            TemplateFrameCustom().edgeFinish)
        assertEquals(TemplateBackdrop.PRETO,
            TemplateFrameCustom().backdrop)
        // Panel offers the three finishes + margin fills in PT-BR.
        val panel = src("TemplateFramePanel.kt")
        assertTrue(panel.contains("Acabamento da borda"))
        assertTrue(panel.contains("Fundo ao redor do conjunto"))
        assertEquals("Suave (desvanecer)",
            TemplateEdgeFinish.SUAVE.label)
        assertEquals("Moldura", TemplateEdgeFinish.MOLDURA.label)
        assertEquals("Cheio até a borda",
            TemplateEdgeFinish.CHEIO.label)
        // Shader: feather, margin fill, moldura line, stretched Cheio.
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains("float edgeAlpha"))
        assertTrue(renderer.contains("smoothstep(0.0, feather, edgeDist)"))
        assertTrue(renderer.contains("vec3 margin"))
        assertTrue(renderer.contains("uBackdrop > 0.5"))
        assertTrue(renderer.contains("frameLine"))
        assertTrue(renderer.contains(
            "uniform1f(compositeProgram, \"uEdgeFinish\""))
        assertTrue(renderer.contains(
            "uniform1f(compositeProgram, \"uBackdrop\""))
    }

    @Test fun pulseIsDeterministicAndOffByDefault() {
        assertEquals(0f, TemplateFxLogic.pulseEnvelope(-1f, 1f), 0f)
        assertEquals(0f, TemplateFxLogic.pulseZoomAmount(
            TemplateFxCustom(), 0f, 1f), 0f)
        val fx = TemplateFxCustom(
            reaction = TemplateFxReaction(pulseZoom = 1f))
        val atKick = TemplateFxLogic.pulseZoomAmount(fx, 0f, 1f)
        val later = TemplateFxLogic.pulseZoomAmount(fx, 300f, 1f)
        assertTrue(atKick > later && later >= 0f)
        // Same media time, same zoom (preview = MP4).
        assertEquals(atKick,
            TemplateFxLogic.pulseZoomAmount(fx, 0f, 1f), 0f)
        // Sanitizing clamps wild values, NaN falls back to neutral.
        assertEquals(1f, TemplateFxCustom(particles =
            TemplateFxParticles(amount = 99f)).sanitized()
            .particles.amount, 0f)
        assertTrue(TemplateFxCustom(color = TemplateFxColor(
            brightness = Float.NaN)).sanitized().isNeutral)
    }

    @Test fun oldProjectsOpenAsSavedAndJsonRoundTrips() {
        // Pre-1.76 project: no templateFx, templateFrame without the
        // edge/backdrop fields (or absent) = exactly as saved.
        val saved175 = StudioPreset.SHORT_BARRAS_BAILE.apply().copy(
            templateFrame = TemplateFrameCustom(scale = 0.82f))
        val oldJson = org.json.JSONObject(
            VisualizerProjectStore.serialize(saved175)).apply {
            remove("templateFx")
            getJSONObject("templateFrame").apply {
                remove("edgeFinish"); remove("backdrop")
                remove("backdropHex")
            }
            // Paredão/Turbo fields absent too.
            getJSONObject("paredao").apply {
                remove("centerSize"); remove("centerY")
                remove("titleSize")
            }
            getJSONObject("signatureStage").apply {
                remove("centerSize"); remove("centerY")
                remove("barsLength"); remove("titleSize")
            }
        }.toString()
        val old = VisualizerProjectStore.deserialize(oldJson)
        assertTrue(old.templateFx.isNeutral)
        assertEquals(TemplateFrameCustom(scale = 0.82f),
            old.templateFrame)
        assertEquals(1f, old.paredao.centerSize, 0f)
        assertEquals(1f, old.signatureStage.barsLength, 0f)
        // New choices survive a save/load round trip.
        val dialled = StudioPreset.SHORT_TURBO_REDLINE.apply().copy(
            templateFrame = TemplateFrameCustom(scale = 0.8f,
                edgeFinish = TemplateEdgeFinish.MOLDURA,
                backdrop = TemplateBackdrop.COR,
                backdropHex = "#123456"),
            templateFx = TemplateFxCustom(
                color = TemplateFxColor(brightness = 1.1f,
                    contrast = 1.2f, saturation = 1.4f),
                background = TemplateFxBackground(dim = 0.5f),
                particles = TemplateFxParticles(amount = 0.7f,
                    size = 1.5f, speed = 0.8f),
                reaction = TemplateFxReaction(pulseZoom = 0.9f)),
            signatureStage = SignatureStageControls(
                centerSize = 1.3f, centerY = 0.1f,
                barsLength = 1.6f, titleSize = 1.2f),
            paredao = ParedaoControls(centerSize = 0.8f,
                centerY = -0.05f, titleSize = 1.4f))
        val read = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(dialled))
        assertEquals(dialled.templateFrame, read.templateFrame)
        assertEquals(dialled.templateFx, read.templateFx)
        assertEquals(1.3f, read.signatureStage.centerSize, 0f)
        assertEquals(1.6f, read.signatureStage.barsLength, 0f)
        assertEquals(0.8f, read.paredao.centerSize, 0f)
        assertEquals(1.4f, read.paredao.titleSize, 0f)
        // Same-family format switch keeps frame finish + fx.
        val switched = StudioPreset.TURBO_REDLINE.curatedFor(dialled)
        assertEquals(dialled.templateFrame, switched.templateFrame)
        assertEquals(dialled.templateFx, switched.templateFx)
        assertEquals(1.3f, switched.signatureStage.centerSize, 0f)
    }

    @Test fun accentFollowsTheFamilyPanel() {
        // Moldura/margin/particles paint with the family's accent.
        val paredao = StudioPreset.PAREDAO.apply()
        assertEquals(paredao.paredao.resolvedPrimary(),
            TemplateFxLogic.accentColor(paredao))
        val barras = StudioPreset.SHORT_BARRAS_BAILE.apply()
        assertEquals(
            StudioHex.color(barras.cover.playerAccentHex,
                androidx.compose.ui.graphics.Color.White),
            TemplateFxLogic.accentColor(barras))
        val kaleido = StudioPreset.KALEIDO_PLAYER.apply()
        assertEquals(kaleido.kaleidoPlayer.resolvedAccent(),
            TemplateFxLogic.accentColor(kaleido))
    }

    @Test fun versionIs1760PersonalizacaoCompleta219() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 219"))
        assertTrue(gradle.contains(
            "versionName = \"1.76.0-personalizacao-completa\""))
    }
}
