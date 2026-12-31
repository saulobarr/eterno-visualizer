package com.eterno.visualizer

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 78 (1.83.0-kicks-no-tempo): founder, angry — "o número
 * sumiu e ainda aparece o bug visual... quando eu falo que é para
 * colocar tudo, é copiar e colar... tudo deve funcionar, não é
 * para ficar de enfeite... essa merda tá duro igual uma porta".
 * Badge back ON and steady (AA compensated for the composite
 * downscale); the Barras do Baile catalog copied panel-for-panel
 * into every template, every control wired to the composite or
 * the overlay passes; Kaleido reacts to continuous bass too.
 */
class CatalogoCopiadoBlock178Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    @Test fun badgeOnSteadyAndAaCompensated() {
        assertTrue(CoverPlayerCustom().badge30)
        assertTrue(CoverStageJson.read(JSONObject("{}"))
            .player3d.custom.badge30)
        val off = CoverStageControls.shortBarrasBaile().let {
            it.copy(player3d = it.player3d.copy(
                custom = it.player3d.custom.copy(badge30 = false)))
        }
        assertFalse(CoverStageJson.read(CoverStageJson.write(off))
            .player3d.custom.badge30)
        val shader = src("CoverPlayerShader.kt")
        assertTrue(shader.contains("uniform float uFrameScale"))
        assertTrue(shader.contains("clamp(uFrameScale, 0.35, 1.35)"))
        assertTrue(shader.contains("max(0.0065, 2.2 * pq)"))
        // Block 81: continuous camera shrinks in scene space, so
        // the compensation only applies in the explicit Refletor.
        assertTrue(src("EternoGpuPreview.kt").contains(
            "if (s.templateFrame.continuous) 1f"))
        // Root fix in the 1.75 size/position pass itself: the
        // composite downscale samples a 3x3 box over the footprint
        // one output pixel covers, never a single bilinear tap.
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains("clamp(1.0 / frameScale, 1.0, 2.5)"))
        assertTrue(renderer.contains("vec2 foot = uPixel * (downscale - 1.0) * 0.5"))
    }

    @Test fun catalogCopiedExactlyIntoEveryTemplate() {
        val tabs = src("EternoPersonalizationTabs.kt")
        // Same composable the Barras do Baile uses, for non-Cover too.
        assertEquals(2, Regex("CoverStagePanel\\(settings, onSettingsChange")
            .findAll(tabs).count())
        assertFalse(tabs.contains("TemplateFxGroups("))
        assertFalse(tabs.contains("TemplateFxFullGroups("))
        // The catalog groups themselves, in their original order.
        val sections = src("CoverStagePanelSections.kt") +
            src("CoverStagePanel.kt")
        val groups = listOf("Looks prontos e kit do canal", "Capa",
            "Fundo", "Reação ao beat", "Tremida no beat",
            "Vinheta e cor no beat", "Trechos da música",
            "Partículas e anel", "Cor da imagem",
            "Efeitos 2.0 · fundo, capa e frente", "Câmera de cinema",
            "Diretor do drop", "Edição automática", "Player 3D",
            "Gancho e loop", "Efeitos de cinema",
            "Movimento aleatório", "Distorção do fundo",
            "VHS e tela", "Nome da música", "Assinatura",
            "Logo do canal", "Entrada e saída",
            "Etiqueta de BPM e tom", "Tela final · YouTube",
            "Lista de faixas · mix", "Texto para o YouTube",
            "Cartão de abertura", "Botão Inscreva-se",
            "Engajamento · Shorts", "Efeitos extras",
            "Vídeo ou imagem no fundo", "Player · Shorts")
        var at = -1
        for (g in groups) {
            val i = sections.indexOf("\"$g\"")
            assertTrue(g, i > at); at = i
        }
    }

    @Test fun everyCatalogControlMovesThePicture() {
        val base = CoverCatalogFx.merge(TemplateFxCustom(),
            CoverStageControls())
        // Untouched catalog: only the alive beat pulse is added.
        assertTrue(base.reaction.pulseZoom > 0.1f)
        fun changed(c: CoverStageControls) =
            CoverCatalogFx.merge(TemplateFxCustom(), c) != base
        val d = CoverStageControls()
        assertTrue(changed(d.copy(coverSize = 0.5f)))
        assertTrue(changed(d.copy(coverRadius = 0.8f)))
        assertTrue(changed(d.copy(bgBlur = 0.95f)))
        assertTrue(changed(d.copy(bgBrightness = 0.3f)))
        assertTrue(changed(d.copy(bgMode = CoverBgMode.BLACK)))
        assertTrue(changed(d.copy(beatAmount = 1.5f)))
        assertTrue(changed(d.copy(beatTarget = CoverBeatTarget.NONE)))
        assertTrue(changed(d.copy(coverPulse = 1f)))
        assertTrue(changed(d.copy(beatVignette = 0.9f)))
        assertTrue(changed(d.copy(beatColor = 0.9f)))
        assertTrue(changed(d.copy(distortSwirl = 0.9f)))
        assertTrue(changed(d.copy(particleStyle =
            CoverParticleStyle.SPARKS, particleAmount = 0.9f)))
        assertTrue(changed(d.copy(ringStyle = CoverRingStyle.CIRCLE,
            ringAmount = 0.9f)))
        assertTrue(changed(d.copy(fxGrid = 0.9f)))
        assertTrue(changed(d.copy(fxAurora = 0.9f)))
        assertTrue(changed(d.copy(vhsScanlines = 0.9f)))
        assertTrue(changed(d.copy(vhsTracking = 0.9f)))
        assertTrue(changed(d.copy(cineBars = 0.5f)))
        assertTrue(changed(d.copy(introSeconds = 4f)))
        assertTrue(changed(d.copy(tintTarget = CoverTintTarget.BOTH,
            tintAmount = 0.9f)))
        assertTrue(changed(d.copy(waveLine = 0.9f)))
        assertTrue(changed(d.copy(fxSheen = 0.9f)))
        // Tremida no beat: off = still, on = moves on the kick.
        assertEquals(0f, CoverCatalogFx.shake(d, 0f, 1f).x, 0.0001f)
        val on = d.copy(shakeTrigger = CoverShakeTrigger.KICK,
            shakeStrength = 1f)
        val s = CoverCatalogFx.shake(on, 30f, 1f)
        assertTrue(kotlin.math.abs(s.x) + kotlin.math.abs(s.y) +
            kotlin.math.abs(s.zoom) > 0.001f)
        // Renderer actually consumes the catalog + overlays ungated.
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("CoverCatalogFx.merge(s.templateFx, s.cover)"))
        assertTrue(r.contains("CoverCatalogFx.shake(s.cover"))
        assertFalse(r.contains(
            "s.scene == StudioScene.COVER_STAGE && s.cover.endEnabled"))
        assertFalse(r.contains(
            "s.scene == StudioScene.COVER_STAGE && s.cover.subEnabled"))
    }

    @Test fun kaleidoReactsToBassNotOnlyDetectedKick() {
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("bassEnv * 0.85f"))
        val still = KaleidoPlayerLogic.shakeOffset(1000L, 0f, 1.1f)
        val hit = KaleidoPlayerLogic.shakeOffset(1000L, 1f, 1.1f)
        assertEquals(0f, still.first, 0.0001f)
        assertTrue(kotlin.math.abs(hit.first) +
            kotlin.math.abs(hit.second) > 0.01f)
        assertTrue(KaleidoPlayerLogic.pulseScale(1f, 1f, 0.9f) > 1.03f)
    }

    @Test fun versionIs1780CatalogoCopiado221() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 225"))
        assertTrue(gradle.contains(
            "versionName = \"1.83.0-kicks-no-tempo\""))
    }
}
