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

/**
 * Block 77 (1.77.0): the rest of the Barras do Baile / Player Preto
 * panel — centro e anel, fundo e distorção, vinheta e cor no beat,
 * Efeitos 2.0, câmera de cinema, diretor do drop, VHS e entrada e
 * saída — as shared groups in EVERY template, Shorts and long,
 * wired to the composite. Neutral defaults keep the approved look.
 */
@Composable
internal fun TemplateFxFullGroups(args: TemplateFxPanelArgs) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TemplateFxCenterGroup(args)
        TemplateFxDistortGroup(args)
        TemplateFxBeatGroup(args)
        TemplateFxStageGroup(args)
        TemplateFxScreenGroup(args)
    }
}

@Composable
private fun TemplateFxCenterGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("77", "Centro, capa e anel",
        "Tamanho, posição, cantos e anel neon em qualquer template", true,
        stateKey = "Centro, capa e anel|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Tamanho do centro", fx.center.scale, 0.6f..1.6f,
            display = pct(fx.center.scale), default = 1f) {
            setFx(fx.copy(center = fx.center.copy(scale = it))) }
        CompactLevel("Posição horizontal do centro", fx.center.offsetX,
            -0.4f..0.4f, display = pct(fx.center.offsetX), default = 0f) {
            setFx(fx.copy(center = fx.center.copy(offsetX = it))) }
        CompactLevel("Posição vertical do centro", fx.center.offsetY,
            -0.4f..0.4f, display = pct(fx.center.offsetY), default = 0f) {
            setFx(fx.copy(center = fx.center.copy(offsetY = it))) }
        CompactLevel("Cantos arredondados", fx.center.corner, 0f..1f,
            display = pct(fx.center.corner), default = 0f) {
            setFx(fx.copy(center = fx.center.copy(corner = it))) }
        CompactLevel("Anel neon em volta do centro", fx.center.ring,
            0f..1.5f, display = pct(fx.center.ring), default = 0f) {
            setFx(fx.copy(center = fx.center.copy(ring = it))) }
        if (fx.center.ring > 0.001f) {
            CompactLevel("Tamanho do anel", fx.center.ringSize, 0.4f..1.8f,
                display = pct(fx.center.ringSize), default = 1f) {
                setFx(fx.copy(center = fx.center.copy(ringSize = it))) }
            CompactLevel("Giro do anel", fx.center.ringSpin, -2f..2f,
                display = pct(fx.center.ringSpin), default = 0f) {
                setFx(fx.copy(center = fx.center.copy(ringSpin = it))) }
        }
        Text("100% e centro é o visual de sempre. O anel usa a cor " +
            "de destaque do template e pulsa no grave.",
            color = PanelSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun TemplateFxDistortGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("77", "Fundo e distorção",
        "Desfoque, espelho, caleidoscópio, redemoinho e ondulação", true,
        stateKey = "Fundo e distorção|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Desfoque do fundo", fx.background.blur, 0f..1f,
            display = pct(fx.background.blur), default = 0f) {
            setFx(fx.copy(background = fx.background.copy(blur = it))) }
        CompactLevel("Espelho (lados)", fx.background.mirror, 0f..1f,
            display = pct(fx.background.mirror), default = 0f) {
            setFx(fx.copy(background = fx.background.copy(mirror = it))) }
        CompactLevel("Caleidoscópio", fx.background.kaleido, 0f..1f,
            display = pct(fx.background.kaleido), default = 0f) {
            setFx(fx.copy(background = fx.background.copy(kaleido = it))) }
        CompactLevel("Redemoinho / líquido", fx.background.swirl, 0f..1f,
            display = pct(fx.background.swirl), default = 0f) {
            setFx(fx.copy(background = fx.background.copy(swirl = it))) }
        CompactLevel("Ondulação (água)", fx.background.ripple, 0f..1f,
            display = pct(fx.background.ripple), default = 0f) {
            setFx(fx.copy(background = fx.background.copy(ripple = it))) }
    }
}

@Composable
private fun TemplateFxBeatGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("77", "Vinheta, cor no beat e drop",
        "Vinheta no beat, cor no beat, diretor do drop e glitch", true,
        stateKey = "Vinheta, cor no beat e drop|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Vinheta no beat", fx.beat.vignetteBeat, 0f..1.5f,
            display = pct(fx.beat.vignetteBeat), default = 0f) {
            setFx(fx.copy(beat = fx.beat.copy(vignetteBeat = it))) }
        CompactLevel("Cor no beat", fx.beat.beatColor, 0f..1.5f,
            display = pct(fx.beat.beatColor), default = 0f) {
            setFx(fx.copy(beat = fx.beat.copy(beatColor = it))) }
        CompactLevel("Cor da imagem (tinta geral)", fx.beat.tint, 0f..1f,
            display = pct(fx.beat.tint), default = 0f) {
            setFx(fx.copy(beat = fx.beat.copy(tint = it))) }
        CompactLevel("Diretor do drop (soco no kick)", fx.beat.dropPunch,
            0f..1.5f, display = pct(fx.beat.dropPunch), default = 0f) {
            setFx(fx.copy(beat = fx.beat.copy(dropPunch = it))) }
        CompactLevel("Glitch em fatias no kick", fx.beat.glitchSlice,
            0f..1f, display = pct(fx.beat.glitchSlice), default = 0f) {
            setFx(fx.copy(beat = fx.beat.copy(glitchSlice = it))) }
        CompactLevel("Brilho passando (sheen)", fx.beat.sheen, 0f..1f,
            display = pct(fx.beat.sheen), default = 0f) {
            setFx(fx.copy(beat = fx.beat.copy(sheen = it))) }
        Text("Tudo em 0% fica desligado, sem flash nem estrobo.",
            color = PanelSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun TemplateFxStageGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("77", "Efeitos 2.0",
        "Grade neon, aurora, túnel, raios, bokeh e linha de onda", true,
        stateKey = "Efeitos 2.0|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Grade neon", fx.stage.grid, 0f..1f,
            display = pct(fx.stage.grid), default = 0f) {
            setFx(fx.copy(stage = fx.stage.copy(grid = it))) }
        CompactLevel("Aurora", fx.stage.aurora, 0f..1f,
            display = pct(fx.stage.aurora), default = 0f) {
            setFx(fx.copy(stage = fx.stage.copy(aurora = it))) }
        CompactLevel("Túnel neon", fx.stage.tunnel, 0f..1f,
            display = pct(fx.stage.tunnel), default = 0f) {
            setFx(fx.copy(stage = fx.stage.copy(tunnel = it))) }
        CompactLevel("Raios de luz", fx.stage.rays, 0f..1f,
            display = pct(fx.stage.rays), default = 0f) {
            setFx(fx.copy(stage = fx.stage.copy(rays = it))) }
        CompactLevel("Bokeh", fx.stage.bokeh, 0f..1f,
            display = pct(fx.stage.bokeh), default = 0f) {
            setFx(fx.copy(stage = fx.stage.copy(bokeh = it))) }
        CompactLevel("Linha de onda", fx.stage.waveLine, 0f..1f,
            display = pct(fx.stage.waveLine), default = 0f) {
            setFx(fx.copy(stage = fx.stage.copy(waveLine = it))) }
        CompactLevel("Velocidade dos efeitos", fx.stage.speed, 0.2f..3f,
            display = pct(fx.stage.speed), default = 1f) {
            setFx(fx.copy(stage = fx.stage.copy(speed = it))) }
        // Particle style/colour (the amount lives in Partículas above).
        Text("Estilo das partículas", color = PanelText, fontSize = 12.sp)
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Poeira", "Faíscas", "Brasas", "Neve", "Purpurina")
                .forEachIndexed { index, label ->
                    com.eterno.visualizer.ui.components.EternoChip(label,
                        fx.particles.style == index, onClick = {
                        setFx(fx.copy(particles =
                            fx.particles.copy(style = index)))
                    })
                }
        }
        Text("Cor das partículas", color = PanelText, fontSize = 12.sp)
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Destaque", "Branco", "Apoio").forEachIndexed { index, label ->
                com.eterno.visualizer.ui.components.EternoChip(label,
                    fx.particles.colorMode == index, onClick = {
                    setFx(fx.copy(particles =
                        fx.particles.copy(colorMode = index)))
                })
            }
        }
    }
}

@Composable
private fun TemplateFxScreenGroup(args: TemplateFxPanelArgs) {
    val settings = args.settings
    val fx = settings.templateFx.sanitized()
    fun setFx(next: TemplateFxCustom) = args.onSettingsChange(
        settings.copy(templateFx = next.sanitized()))
    PersonalizationGroup("77", "Câmera de cinema, VHS e entrada",
        "Dolly, deriva, faixas de cinema, VHS, fade e gancho", true,
        stateKey = "Câmera de cinema, VHS e entrada|" +
            TemplateFrameLogic.familyOf(settings).name) {
        CompactLevel("Câmera de cinema (aproximação)", fx.screen.dolly,
            0f..1f, display = pct(fx.screen.dolly), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(dolly = it))) }
        CompactLevel("Movimento aleatório (deriva)", fx.screen.drift,
            0f..1f, display = pct(fx.screen.drift), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(drift = it))) }
        CompactLevel("Faixas pretas de cinema", fx.screen.letterbox,
            0f..1f, display = pct(fx.screen.letterbox), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(letterbox = it))) }
        CompactLevel("VHS · linhas de varredura", fx.screen.scanlines,
            0f..1f, display = pct(fx.screen.scanlines), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(scanlines = it))) }
        CompactLevel("VHS · faixa de tracking", fx.screen.tracking,
            0f..1f, display = pct(fx.screen.tracking), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(tracking = it))) }
        CompactLevel("VHS · linhas tremendo", fx.screen.jitter,
            0f..1f, display = pct(fx.screen.jitter), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(jitter = it))) }
        CompactLevel("VHS · chuvisco da fita", fx.screen.tapeNoise,
            0f..1f, display = pct(fx.screen.tapeNoise), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(tapeNoise = it))) }
        CompactLevel("Tela de tubo (CRT)", fx.screen.crt,
            0f..1f, display = pct(fx.screen.crt), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(crt = it))) }
        CompactLevel("Duotone", fx.screen.duotone,
            0f..1f, display = pct(fx.screen.duotone), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(duotone = it))) }
        CompactLevel("Entrada suave (fade in)", fx.screen.fadeInSec,
            0f..4f, display = "${fx.screen.fadeInSec}s", default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(fadeInSec = it))) }
        CompactLevel("Saída suave (fade out)", fx.screen.fadeOutSec,
            0f..4f, display = "${fx.screen.fadeOutSec}s", default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(fadeOutSec = it))) }
        CompactLevel("Gancho no começo (zoom)", fx.screen.hookZoom,
            0f..1f, display = pct(fx.screen.hookZoom), default = 0f) {
            setFx(fx.copy(screen = fx.screen.copy(hookZoom = it))) }
    }
}
