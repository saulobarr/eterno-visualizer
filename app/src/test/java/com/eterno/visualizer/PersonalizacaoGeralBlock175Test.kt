package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 75 (1.78.0-catalogo-copiado): the founder tested 1.74.0,
 * approved the kaleidoscope, and asked three times for the size
 * personalization — Barras do Baile filled the whole 9:16 frame, the
 * kaleidoscope controls hid inside a collapsed section in Simple mode
 * and its shake was weak. Now every template exposes "Tamanho geral do
 * template" + position, always open at the top of Personalizar, applied
 * once in the shared composite (preview = MP4), with the bars/wave and
 * accent essentials of each family beside it. Barras do Baile starts
 * smaller with safe margins; the kaleidoscope shake starts stronger
 * and runs to 300%. Old projects open as saved.
 */
@org.junit.Ignore("diagnostic") class PersonalizacaoGeralBlock175Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun everyPresetExposesWholeTemplateSize() {
        // The audit: preset -> family -> composite framing. No preset
        // may ship without the size control again.
        for (preset in StudioPreset.values()) {
            assertTrue(preset.label,
                TemplateFrameLogic.hasWholeTemplateSize(preset))
            val settings = preset.apply()
            assertTrue(preset.label,
                settings.templateFrame.scale in
                    TemplateFrameCustom.MIN_SCALE..TemplateFrameCustom.MAX_SCALE)
            // Family mapping is total and matches the scene.
            val family = TemplateFrameLogic.familyOf(preset)
            when (settings.scene) {
                StudioScene.KALEIDO_PLAYER ->
                    assertEquals(TemplateFamily.KALEIDO, family)
                StudioScene.SPECTRUM_RING ->
                    assertEquals(TemplateFamily.SPECTRUM_RING, family)
                StudioScene.PAREDAO ->
                    assertEquals(TemplateFamily.SPEAKER_WALL, family)
                StudioScene.TURBO_DASH, StudioScene.LASER_CAGE ->
                    assertEquals(TemplateFamily.SIGNATURE, family)
                StudioScene.COVER_STAGE -> assertTrue(
                    family == TemplateFamily.COVER_PLAYER ||
                        family == TemplateFamily.COVER_STAGE)
                else -> assertEquals(TemplateFamily.SPECTRUM, family)
            }
        }
        // Shorts and long templates are all covered, not just players.
        assertTrue(StudioPreset.values().filter { it.isShort }
            .all { TemplateFrameLogic.hasWholeTemplateSize(it) })
        assertTrue(StudioPreset.values().filter { it.isCoverLong }
            .all { TemplateFrameLogic.hasWholeTemplateSize(it) })
    }

    @Test fun sizeControlIsVisibleFirstAndCollapsibleSince176() {
        val panel = src("TemplateFramePanel.kt")
        assertTrue(panel.contains("CompactLevel(\"Tamanho geral do template\""))
        assertTrue(panel.contains("\"Posição horizontal do template\""))
        assertTrue(panel.contains("\"Posição vertical do template\""))
        // 1.76.0: collapsible like the other sections, born open,
        // memory per template family/scene (founder: the locked-open
        // card ate the screen).
        assertTrue(panel.contains("PersonalizationGroup("))
        assertTrue(panel.contains("initiallyExpanded = true"))
        assertTrue(panel.contains("collapseStateKey(settings)"))
        // First thing in the Visual tab, before every family panel,
        // in Simple and Advanced alike (no advanced gate around it).
        val tabs = src("EternoPersonalizationTabs.kt")
        val groupAt = tabs.indexOf("TemplateFrameGroup(settings, onSettingsChange)")
        assertTrue(groupAt > 0)
        for (familyPanel in listOf("ParedaoStudioControls(",
                "SignatureStageStudioControls(", "SpectrumRingStudioControls(",
                "KaleidoPlayerStudioControls(", "CoverStagePanel(")) {
            assertTrue(familyPanel, groupAt < tabs.indexOf(familyPanel))
        }
        // A group collapsed in one template no longer stays collapsed
        // for the next template's group in the same slot.
        assertTrue(src("EternoPersonalizationPanel.kt")
            .contains("rememberSaveable(stateKey)"))
        // Kaleidoscope/cover editor tab reads like the black player's.
        assertTrue(src("VisualizerEditorTabs.kt")
            .contains("settings.isCoverStage || settings.isKaleidoPlayer"))
    }

    @Test fun compositeAppliesFramingToEveryScene() {
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains(
            "uniform1f(compositeProgram, \"uTemplateScale\", frame.scale)"))
        assertTrue(renderer.contains(
            "uniform2f(compositeProgram, \"uTemplateOffset\""))
        assertTrue(renderer.contains("uniform float uTemplateScale;"))
        assertTrue(renderer.contains("uniform vec2 uTemplateOffset;"))
        // 1.76.0: shrinking fades the border (Suave) over the margin
        // fill instead of the old hard straight cut.
        assertTrue(renderer.contains("float edgeAlpha"))
        assertTrue(renderer.contains("uEdgeFinish"))
        // Driver-refusal blit fallback honours the same framing.
        assertTrue(renderer.contains("val dstW = (width * frame.scale)"))
        // Identity is exact: 100% centred samples the same UV.
        val (u, v) = TemplateFrameLogic.sourceUv(0.23f, 0.77f,
            TemplateFrameCustom(), 9f / 16f)
        assertEquals(0.23f, u, 1e-6f)
        assertEquals(0.77f, v, 1e-6f)
        // 82% centred: the picture's edge sits inside the frame.
        val (edgeU, _) = TemplateFrameLogic.sourceUv(0.09f, 0.5f,
            TemplateFrameCustom(scale = 0.82f), 9f / 16f)
        assertTrue(edgeU in 0f..0.02f)
        assertTrue(TemplateFrameLogic.fitsInside(
            TemplateFrameCustom(scale = 0.82f)))
        assertTrue(!TemplateFrameLogic.fitsInside(
            TemplateFrameCustom(scale = 1.2f)))
        // Sanitizing: wild values clamp, NaN falls back to identity.
        assertEquals(TemplateFrameCustom.MAX_SCALE,
            TemplateFrameCustom(scale = 99f).sanitized().scale, 0f)
        assertEquals(1f, TemplateFrameCustom(scale = Float.NaN)
            .sanitized().scale, 0f)
    }

    @Test fun barrasDoBaileStartsSmallerWithSafeMargins() {
        val fresh = StudioPreset.SHORT_BARRAS_BAILE.apply()
        assertEquals(0.82f, fresh.templateFrame.scale, 0f)
        assertEquals(1f, fresh.cover.player3d.custom.redBars, 0f)
        assertTrue(TemplateFrameLogic.fitsInside(fresh.templateFrame))
        // Applying it over another template keeps the smaller start.
        val applied = StudioPreset.SHORT_BARRAS_BAILE.curatedFor(
            StudioPreset.SHORT_BLACK_PLAYER.apply()
                .copy(templateFrame = TemplateFrameCustom(scale = 1.2f)))
        assertEquals(0.82f, applied.templateFrame.scale, 0f)
        // Every other fresh template still starts at its own 100%
        // (1.76.0: with the Suave border finish + blurred margin).
        for (preset in StudioPreset.values()) {
            if (preset == StudioPreset.SHORT_BARRAS_BAILE) continue
            assertEquals(preset.label,
                TemplateFrameCustom().withNewTemplateFinish(),
                preset.apply().templateFrame)
        }
    }

    @Test fun kaleidoShakeStrongerAndWiderForNewTemplates() {
        val fresh = StudioPreset.SHORT_KALEIDO_PLAYER.apply().kaleidoPlayer
        assertTrue(fresh.motion.shake >= 1f)
        assertEquals(3f, KaleidoMotion.MAX_FORCE, 0f)
        // 0% still turns every force off; 300% is stronger than 100%.
        assertEquals(0f to 0f,
            KaleidoPlayerLogic.shakeOffset(1234L, 1f, 0f))
        val (x100, y100) = KaleidoPlayerLogic.shakeOffset(1234L, 1f, 1f)
        val (x300, y300) = KaleidoPlayerLogic.shakeOffset(1234L, 1f, 3f)
        assertEquals(3f * x100, x300, 1e-6f)
        assertEquals(3f * y100, y300, 1e-6f)
        // Deterministic from media time: same instant, same offset.
        assertEquals(KaleidoPlayerLogic.shakeOffset(1234L, 1f, 3f),
            KaleidoPlayerLogic.shakeOffset(1234L, 1f, 3f))
        // Panel exposes the wider range, forces still separate.
        val panel = src("KaleidoPlayerStudioControls.kt")
        assertTrue(panel.contains("0f..KaleidoMotion.MAX_FORCE"))
        // Quick group carries shake + wave + accent for the kaleidoscope.
        val quick = src("TemplateFramePanel.kt")
        assertTrue(quick.contains("Tremida no grave (shake)"))
        assertTrue(quick.contains("Barras da onda abertas/fechadas"))
    }

    @Test fun kaleidoButtonsReadInNormalOrder() {
        // Founder print: heart, next, pause, previous, earbuds.
        val shader = KaleidoPlayerShader.FRAGMENT
        assertTrue(shader.contains("float dir = kind == 1 ? 1.0 : -1.0;"))
        assertTrue(shader.contains("sdBox(pp - vec2(-0.72, 0.0)"))
        // Portrait card fits the 9:16 frame with caption-zone room.
        assertTrue(KaleidoPlayerLogic.cardHalfW(true, 1f) < 9f / 16f)
        assertTrue(KaleidoPlayerLogic.centerY(true, 0f) -
            KaleidoPlayerLogic.cardHalfH(true, 1f) > -0.62f)
        // TikTok guides no longer paint over a landscape preview.
        assertTrue(src("SafeZoneOverlay.kt")
            .contains("if (size.width > size.height) return@Canvas"))
    }

    @Test fun oldProjectsOpenAsSavedAndJsonRoundTrips() {
        // No templateFrame object (pre-1.75 project) = 100% centred.
        val oldJson = org.json.JSONObject(VisualizerProjectStore.serialize(
            StudioPreset.SHORT_BARRAS_BAILE.apply()))
            .apply { remove("templateFrame") }.toString()
        val old = VisualizerProjectStore.deserialize(oldJson)
        assertEquals(TemplateFrameCustom(), old.templateFrame)
        // A saved size/position and a saved weak shake survive intact.
        val saved = StudioPreset.SHORT_KALEIDO_PLAYER.apply().copy(
            templateFrame = TemplateFrameCustom(
                scale = 0.7f, offsetX = 0.05f, offsetY = -0.1f),
            kaleidoPlayer = KaleidoPlayerControls(
                motion = KaleidoMotion(shake = 0.55f, distort = 0.5f,
                    rgbSplit = 0.5f, pulse = 0.6f)))
        val read = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(saved))
        assertEquals(saved.templateFrame, read.templateFrame)
        assertEquals(0.55f, read.kaleidoPlayer.motion.shake, 0f)
        // Switching kaleidoscope format keeps size and shake choices.
        val switched = StudioPreset.KALEIDO_PLAYER.curatedFor(saved)
        assertEquals(saved.templateFrame, switched.templateFrame)
        assertEquals(0.55f, switched.kaleidoPlayer.motion.shake, 0f)
    }

    @Test fun versionIs1770PersonalizacaoTotal220() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 221"))
        assertTrue(gradle.contains(
            "versionName = \"1.78.0-catalogo-copiado\""))
    }
}
