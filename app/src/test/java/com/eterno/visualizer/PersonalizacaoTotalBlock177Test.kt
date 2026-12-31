package com.eterno.visualizer

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 77 (1.77.0-personalizacao-total): founder tested 1.76 —
 * the "30" badge in the circle kept appearing ("não deveria
 * aparecer, está aparecendo de vez em quando") and the other
 * templates still lacked the Barras do Baile personalization
 * power ("TUDO que tem nesse template coloca nos outros, sem
 * exceção"). Badge digits are now off by default with their own
 * toggle; the rest of the Barras panel (centro/anel, fundo e
 * distorção, vinheta e cor no beat, Efeitos 2.0, câmera de
 * cinema, diretor do drop, VHS, entrada e saída) is shared
 * composite groups in every template, neutral by default.
 */
class PersonalizacaoTotalBlock177Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name"))
            .readText()

    @Test fun badge30IsOffByDefaultEverywhere() {
        assertFalse(CoverPlayerCustom().badge30)
        for (factory in listOf(
                CoverStageControls.blackPlayer(),
                CoverStageControls.shortBlackPlayer(),
                CoverStageControls.shortBarrasBaile(),
                CoverStageControls.shortCoroaNeon(),
                CoverStageControls.shortCapaOrbita(),
                CoverStageControls.brutalOled(),
                CoverStageControls.shortPreview())) {
            assertFalse(factory.player3d.custom.badge30)
        }
        // Old project JSON without the field: digits off, rest as saved.
        val restored = CoverStageJson.read(JSONObject("{}"))
        assertFalse(restored.player3d.custom.badge30)
        // Explicit opt-in survives the round trip.
        val on = CoverStageControls.shortBarrasBaile().let {
            it.copy(player3d = it.player3d.copy(
                custom = it.player3d.custom.copy(badge30 = true)))
        }
        assertTrue(CoverStageJson.read(CoverStageJson.write(on))
            .player3d.custom.badge30)
    }

    @Test fun badge30ShaderIsGatedAndSteady() {
        val shader = src("CoverPlayerShader.kt")
        assertTrue(shader.contains("uniform float uBadge30"))
        assertTrue(shader.contains("if (uBadge30 > 0.5)"))
        // Ring and progress arc stay regardless of the digits.
        assertTrue(shader.contains("strokeq(lr - 0.058"))
        assertTrue(shader.contains("step(ang, uProgress)"))
        val renderer = src("EternoGpuPreview.kt")
        assertTrue(renderer.contains(
            "uniform1f(p, \"uBadge30\", if (c.player3d.custom.badge30) 1f else 0f)"))
        assertTrue(src("CoverStagePanel.kt")
            .contains("Selo 30 no círculo"))
    }

    @Test fun everyPresetCoversEveryCategoryNoExceptions() {
        assertEquals(19, PersonalizationCategory.values().size)
        for (preset in StudioPreset.values()) {
            assertTrue(preset.label,
                PersonalizationCoverage.coversEveryCategory(preset))
        }
    }

    @Test fun fullGroupsInVisualTabForEveryTemplate() {
        val tabs = src("EternoPersonalizationTabs.kt")
        val fullAt = tabs.indexOf("TemplateFxFullGroups(")
        assertTrue(fullAt > tabs.indexOf("TemplateFxGroups("))
        val panel = src("TemplateFxPanel.kt")
        for (label in listOf(
                "Centro, capa e anel", "Tamanho do centro",
                "Posição horizontal do centro",
                "Posição vertical do centro", "Cantos arredondados",
                "Anel neon em volta do centro", "Tamanho do anel",
                "Giro do anel",
                "Fundo e distorção", "Desfoque do fundo",
                "Espelho (lados)", "Caleidoscópio",
                "Redemoinho / líquido", "Ondulação (água)",
                "Vinheta, cor no beat e drop", "Vinheta no beat",
                "Cor no beat", "Cor da imagem (tinta geral)",
                "Diretor do drop (soco no kick)",
                "Glitch em fatias no kick", "Brilho passando (sheen)",
                "Efeitos 2.0", "Grade neon", "Aurora", "Túnel neon",
                "Raios de luz", "Bokeh", "Linha de onda",
                "Velocidade dos efeitos", "Estilo das partículas",
                "Cor das partículas",
                "Câmera de cinema, VHS e entrada",
                "Câmera de cinema (aproximação)",
                "Movimento aleatório (deriva)",
                "Faixas pretas de cinema",
                "VHS · linhas de varredura", "VHS · faixa de tracking",
                "VHS · linhas tremendo", "VHS · chuvisco da fita",
                "Tela de tubo (CRT)", "Duotone",
                "Entrada suave (fade in)", "Saída suave (fade out)",
                "Gancho no começo (zoom)")) {
            assertTrue(label, panel.contains(label))
        }
    }

    @Test fun everyFullControlWiredToComposite() {
        val renderer = src("EternoGpuPreview.kt")
        for (uniform in listOf("uFxCenter", "uFxRing", "uFxBg",
                "uFxRipple", "uFxBeat", "uFxGlitchSheen", "uFxStage",
                "uFxStage2", "uFxScreen", "uFxVhs", "uFxDuoHook",
                "uFxFade", "uFxParticleStyle")) {
            assertTrue(uniform, renderer.contains("uniform $uniform") ||
                renderer.contains("uniform vec") &&
                renderer.contains(uniform))
            assertTrue(uniform, renderer.contains("\"$uniform\""))
        }
    }

    @Test fun neutralDefaultsAndJsonRoundTrip() {
        assertTrue(TemplateFxCustom().isNeutral)
        val fx = TemplateFxCustom(
            center = TemplateFxCenter(scale = 1.2f, ring = 0.8f),
            beat = TemplateFxBeat(vignetteBeat = 0.5f, dropPunch = 1f),
            stage = TemplateFxStage(grid = 0.4f, tunnel = 0.6f),
            screen = TemplateFxScreen(scanlines = 0.7f, fadeInSec = 1.5f),
            particles = TemplateFxParticles(amount = 0.5f, style = 2,
                colorMode = 1),
            background = TemplateFxBackground(swirl = 0.3f))
        assertEquals(fx.sanitized(),
            TemplateFxJson.read(TemplateFxJson.write(fx)))
        // Pre-1.77 templateFx object: new groups neutral.
        val old = TemplateFxJson.read(JSONObject(
            """{"color":{"brightness":1.1}}"""))
        assertEquals(TemplateFxCenter(), old.center)
        assertEquals(TemplateFxScreen(), old.screen)
        assertEquals(1.1f, old.color.brightness, 0.001f)
    }

    @Test fun entranceFadeIsDeterministicFromMediaTime() {
        val fx = TemplateFxCustom(screen = TemplateFxScreen(
            fadeInSec = 2f, fadeOutSec = 1f))
        assertEquals(0f, TemplateFxLogic.entranceFade(fx, 0f, 30f), 0.001f)
        assertEquals(0.5f, TemplateFxLogic.entranceFade(fx, 1f, 30f), 0.001f)
        assertEquals(1f, TemplateFxLogic.entranceFade(fx, 10f, 30f), 0.001f)
        assertEquals(0.5f, TemplateFxLogic.entranceFade(fx, 29.5f, 30f), 0.001f)
        assertEquals(1f, TemplateFxLogic.entranceFade(
            TemplateFxCustom(), 0f, 30f), 0.001f)
    }

    @Test fun versionIs1770PersonalizacaoTotal220() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 220"))
        assertTrue(gradle.contains(
            "versionName = \"1.77.0-personalizacao-total\""))
    }
}
