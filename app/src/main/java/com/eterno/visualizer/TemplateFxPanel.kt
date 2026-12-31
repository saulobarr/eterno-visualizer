package com.eterno.visualizer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * Block 76 (1.76.0-personalizacao-completa): the Player Preto /
 * Barras do Baile categories — cor da imagem, brilho, fundo,
 * partículas, reação ao grave e efeitos — in EVERY template,
 * Shorts and long, wired to the shared composite pass (and to the
 * flat settings that already fed it), so every visible control
 * really moves the picture of whichever scene is on screen.
 * Family-specific controls (capa/centro, barras/onda, textos,
 * cores da série) stay in each family's own panel right above;
 * together they cover the whole audit table
 * ([PersonalizationCoverage]).
 *
 * Small composables, one holder each — the VerifyError lesson.
 */
internal class TemplateFxPanelArgs(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit
)

@Composable
internal fun TemplateFxGroups(args: TemplateFxPanelArgs) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TemplateFxColorGroup(args)
        TemplateFxBackgroundGroup(args)
        TemplateFxParticlesGroup(args)
        TemplateFxReactionGroup(args)
    }
}

private fun pct(value: Float): String = "${(value * 100).roundToInt()}%"

@Composable
private fun TemplateFxColorGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("76", "Cores e brilho",
        "Cor da imagem e brilho neon, em qualquer template", true,
        stateKey = "Cores e brilho|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Brilho geral (glow da tela)", settings.glowStrength, 0f..1f,
            display = pct(settings.glowStrength),
            default = DefaultSettings.glowStrength) {
            args.onSettingsChange(settings.copy(glowStrength = it))
        }
        Text("O halo neon em volta das partes claras. Sobe para o " +
            "visual estourar de brilho; desce para o visual limpo.",
            color = PanelSecondary, fontSize = 11.sp)
        CompactLevel("Brilho da imagem", fx.color.brightness, 0.5f..1.5f,
            display = pct(fx.color.brightness), default = 1f) {
            setFx(fx.copy(color = fx.color.copy(brightness = it)))
        }
        CompactLevel("Contraste", fx.color.contrast, 0.5f..1.6f,
            display = pct(fx.color.contrast), default = 1f) {
            setFx(fx.copy(color = fx.color.copy(contrast = it)))
        }
        CompactLevel("Saturação (força das cores)", fx.color.saturation,
            0f..2f, display = pct(fx.color.saturation), default = 1f) {
            setFx(fx.copy(color = fx.color.copy(saturation = it)))
        }
        Text("100% é a cor de sempre. Saturação em 0% deixa preto e branco.",
            color = PanelSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun TemplateFxBackgroundGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("76", "Fundo e atmosfera",
        "Escurecer o fundo, vinheta e grão de filme", true,
        stateKey = "Fundo e atmosfera|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Escurecer o fundo", fx.background.dim, 0f..1f,
            display = pct(fx.background.dim), default = 0f) {
            setFx(fx.copy(background = fx.background.copy(dim = it)))
        }
        Text("Apaga as partes escuras da cena e deixa capa, barras e " +
            "luzes saltando. Em 0% o fundo fica como o template fez.",
            color = PanelSecondary, fontSize = 11.sp)
        CompactLevel("Vinheta", settings.vignetteStrength, 0f..1f,
            display = pct(settings.vignetteStrength),
            default = DefaultSettings.vignetteStrength) {
            args.onSettingsChange(settings.copy(vignetteStrength = it))
        }
        CompactLevel("Grão de filme", settings.filmGrain, 0f..1f,
            display = pct(settings.filmGrain), default = 0f) {
            args.onSettingsChange(settings.copy(filmGrain = it))
        }
    }
}

@Composable
private fun TemplateFxParticlesGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("76", "Partículas",
        "Poeira de luz subindo, na cor de destaque do template", true,
        stateKey = "Partículas|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Quantidade de partículas", fx.particles.amount,
            0f..1f, display = pct(fx.particles.amount), default = 0f) {
            setFx(fx.copy(particles = fx.particles.copy(amount = it)))
        }
        Text("Em 0% desligadas. As partículas do próprio template " +
            "(brasas, poeira, faíscas) continuam no painel dele, acima.",
            color = PanelSecondary, fontSize = 11.sp)
        if (fx.particles.amount > 0.001f) {
            CompactLevel("Tamanho das partículas", fx.particles.size,
                0.4f..2.5f, display = pct(fx.particles.size),
                default = 1f) {
                setFx(fx.copy(particles = fx.particles.copy(size = it)))
            }
            CompactLevel("Velocidade das partículas", fx.particles.speed,
                0.2f..3f, display = pct(fx.particles.speed),
                default = 1f) {
                setFx(fx.copy(particles = fx.particles.copy(speed = it)))
            }
        }
    }
}

@Composable
private fun TemplateFxReactionGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    // Feline/Phonk/Reborn/Cyber own their camera (presets + stack in
    // Efeitos); the whole-frame shake below would fight it, so it is
    // hidden there — the category is covered by their own controls.
    val felineCamera = settings.scene == StudioScene.FELINE ||
        settings.scene == StudioScene.PHONK_PULSE ||
        settings.scene == StudioScene.FELINE_REBORN ||
        settings.scene == StudioScene.CYBER_REACTOR ||
        settings.scene == StudioScene.GENERATIVE_WORLD
    PersonalizationGroup("76", "Reação ao grave e efeitos",
        "Tremida, pulso, RGB e efeitos de lente no kick", true,
        stateKey = "Reação ao grave e efeitos|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Força do grave (kick)", settings.beatSyncImpact,
            0f..1.6f, display = pct(settings.beatSyncImpact),
            default = DefaultSettings.beatSyncImpact) {
            args.onSettingsChange(settings.copy(beatSyncImpact = it))
        }
        CompactLevel("Soco do espectro", settings.spectrumPunch,
            0f..2.5f, display = pct(settings.spectrumPunch),
            default = DefaultSettings.spectrumPunch) {
            args.onSettingsChange(settings.copy(spectrumPunch = it))
        }
        if (!felineCamera) {
            // CLASSIC mode shakes only the spectrum bars (its own
            // control); the whole-frame shake shown here starts at 0
            // until the creator moves it, which switches to IMPACT.
            val frameShake = if (settings.shakeMode == ShakeMode.CLASSIC)
                0f else settings.shakeStrength
            CompactLevel("Tremida da tela no grave", frameShake,
                0f..3f, display = pct(frameShake),
                default = 0f) { value ->
                args.onSettingsChange(settings.copy(
                    shakeStrength = value,
                    shakeMode = if (value > 0.001f) ShakeMode.IMPACT
                        else settings.shakeMode))
            }
            Text("A tela inteira sacode no kick. Sem flash: é só " +
                "movimento. Em 0% fica parada.",
                color = PanelSecondary, fontSize = 11.sp)
        }
        CompactLevel("Pulso (zoom) no grave", fx.reaction.pulseZoom,
            0f..1.5f, display = pct(fx.reaction.pulseZoom),
            default = 0f) {
            setFx(fx.copy(reaction = fx.reaction.copy(pulseZoom = it)))
        }
        CompactLevel("Separação RGB", settings.chromaticStrength,
            0f..1f, display = pct(settings.chromaticStrength),
            default = 0f) {
            args.onSettingsChange(settings.copy(chromaticStrength = it))
        }
        CompactLevel("Onda de choque (refração)", settings.postShockwave,
            0f..1.5f, display = pct(settings.postShockwave),
            default = 0f) {
            args.onSettingsChange(settings.copy(postShockwave = it))
        }
        CompactLevel("Gotas na lente", settings.postLensRain,
            0f..1.5f, display = pct(settings.postLensRain),
            default = 0f) {
            args.onSettingsChange(settings.copy(postLensRain = it))
        }
        CompactLevel("Lente (olho de peixe)", settings.lensBarrel,
            0f..1f, display = pct(settings.lensBarrel), default = 0f) {
            args.onSettingsChange(settings.copy(lensBarrel = it))
        }
        CompactLevel("Posterizar (tons)", settings.posterize,
            0f..1f, display = pct(settings.posterize), default = 0f) {
            args.onSettingsChange(settings.copy(posterize = it))
        }
    }
}
