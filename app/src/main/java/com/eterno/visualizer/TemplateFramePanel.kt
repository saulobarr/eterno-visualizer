package com.eterno.visualizer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import kotlin.math.roundToInt

/**
 * Block 75: "Tamanho e posição" at the top of Personalizar → Visual,
 * in Simple and Advanced alike, for every template. Block 76: it is
 * collapsible like every other section (the founder found the
 * locked-open card eating the screen) — born open the first time,
 * and the open/closed memory is per template family/scene, so
 * collapsing it in one template does not hide it in the next. Below
 * the framing, the shortcuts each family really uses (bars
 * open/closed, wave height, accent HEX, kaleidoscope shake); the
 * full panel of the template follows underneath.
 */
@Composable
internal fun TemplateFrameGroup(
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit
) {
    val frame = settings.templateFrame.sanitized()
    fun set(next: TemplateFrameCustom) =
        onSettingsChange(settings.copy(templateFrame = next.sanitized()))
    PersonalizationGroup("00", "Tamanho e posição",
        "O conjunto inteiro: capa, título, barras e onda juntos, " +
            "sem cortar nas bordas nem nas zonas do TikTok",
        initiallyExpanded = true,
        stateKey = TemplateFrameLogic.collapseStateKey(settings)) {
            CompactLevel("Tamanho geral do template", frame.scale,
                TemplateFrameCustom.MIN_SCALE..TemplateFrameCustom.MAX_SCALE,
                display = "${(frame.scale * 100).roundToInt()}%",
                default = 1f) { set(frame.copy(scale = it)) }
            Text("Diminuir encolhe a estrutura do template (capa, " +
                "título, barras e onda) dentro do quadro, que continua " +
                "cheio com o fundo contínuo até as bordas da tela, sem " +
                "margem colorida. 100% é o tamanho normal da estrutura.",
                color = PanelSecondary, fontSize = 11.sp)
            CompactLevel("Posição horizontal do template", frame.offsetX,
                -TemplateFrameCustom.MAX_OFFSET..TemplateFrameCustom.MAX_OFFSET,
                display = when {
                    frame.offsetX > .005f -> "→ ${(frame.offsetX * 100).roundToInt()}%"
                    frame.offsetX < -.005f -> "← ${(-frame.offsetX * 100).roundToInt()}%"
                    else -> "Centro"
                }, default = 0f) { set(frame.copy(offsetX = it)) }
            CompactLevel("Posição vertical do template", frame.offsetY,
                -TemplateFrameCustom.MAX_OFFSET..TemplateFrameCustom.MAX_OFFSET,
                display = when {
                    frame.offsetY > .005f -> "↑ ${(frame.offsetY * 100).roundToInt()}%"
                    frame.offsetY < -.005f -> "↓ ${(-frame.offsetY * 100).roundToInt()}%"
                    else -> "Centro"
                }, default = 0f) { set(frame.copy(offsetY = it)) }
            // Block 76: shrinking must not cut edge effects straight
            // (the golden lines of Barras do Baile). Fresh templates
            // start Suave; saved projects keep what they had.
            Text("Acabamento da borda", color = PanelText, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TemplateEdgeFinish.values().forEach { finish ->
                    EternoChip(finish.label, frame.edgeFinish == finish,
                        { set(frame.copy(edgeFinish = finish)) })
                }
            }
            Text(frame.edgeFinish.subtitle + ".",
                color = PanelSecondary, fontSize = 11.sp)
            if (frame.edgeFinish == TemplateEdgeFinish.REFLETOR) {
            Text("Fundo ao redor do conjunto (só no Refletor)",
                color = PanelText, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TemplateBackdrop.values().forEach { backdrop ->
                    EternoChip(backdrop.label, frame.backdrop == backdrop,
                        { set(frame.copy(backdrop = backdrop)) })
                }
            }
            Text(frame.backdrop.subtitle +
                ". Aparece na margem quando o tamanho geral diminui.",
                color = PanelSecondary, fontSize = 11.sp)
            if (frame.backdrop == TemplateBackdrop.COR) {
                QuickHexSetting("Cor do fundo ao redor (#RRGGBB)",
                    frame.backdropHex) {
                    set(frame.copy(backdropHex = it))
                }
            }
            }
            TemplateFrameShortcuts(settings, onSettingsChange)
    }
}

/** The bars/wave + accent essentials of each family, all functional. */
@Composable
private fun TemplateFrameShortcuts(
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit
) {
    when {
        settings.isKaleidoPlayer -> {
            val v = settings.kaleidoPlayer.sanitized()
            fun update(next: KaleidoPlayerControls) = onSettingsChange(
                settings.copy(kaleidoPlayer = next.sanitized()))
            CompactLevel("Tremida no grave (shake)", v.motion.shake,
                0f..KaleidoMotion.MAX_FORCE,
                display = "${(v.motion.shake * 100).roundToInt()}%",
                default = KaleidoMotion().shake) {
                update(v.copy(motion = v.motion.copy(shake = it)))
            }
            Text("0% desliga a tremida. Sem flash: é só o cartão " +
                "sacudindo no grave e no drop.",
                color = PanelSecondary, fontSize = 11.sp)
            CompactLevel("Barras da onda abertas/fechadas", v.wave.height,
                0.25f..2f,
                display = "${(v.wave.height * 100).roundToInt()}%",
                default = 1f) {
                update(v.copy(wave = v.wave.copy(height = it)))
            }
            QuickHexSetting("Cor de destaque (#RRGGBB)",
                StudioHex.encode(v.resolvedAccent())) {
                update(v.copy(series = KaleidoSeries.CUSTOM,
                    accentHex = it,
                    supportHex = StudioHex.encode(v.resolvedSupport())))
            }
        }
        settings.isCoverStage && settings.cover.playerOn -> {
            val c = settings.cover
            fun update(next: CoverStageControls) =
                onSettingsChange(settings.copy(cover = next))
            if (c.playerStyle == CoverPlayerStyle.PREVIEW) {
                CompactLevel("Barras do progresso e da onda abertas/fechadas",
                    c.player3d.custom.redBars,
                    CoverPlayerCustom.MIN_RED_BARS..CoverPlayerCustom.MAX_RED_BARS,
                    display = "${(c.player3d.custom.redBars * 100).roundToInt()}%",
                    default = 1f) {
                    update(c.copy(player3d = c.player3d.copy(
                        custom = c.player3d.custom.copy(redBars = it))))
                }
                Text("Maior = barras mais grossas e abertas; menor = " +
                    "mais finas e fechadas.",
                    color = PanelSecondary, fontSize = 11.sp)
            } else {
                CompactLevel("Tamanho do cartão do player", c.playerSize,
                    -.5f..1f,
                    display = "${(CoverPlayerMath.sizeFactor(c.playerSize) * 100).roundToInt()}%",
                    default = 0.5f) { update(c.copy(playerSize = it)) }
            }
            QuickHexSetting("Cor de destaque (#RRGGBB)", c.playerAccentHex) {
                update(c.copy(playerAccentHex = it))
            }
        }
        settings.isSpectrumRing -> {
            val v = settings.spectrumRing.sanitized()
            fun update(next: SpectrumRingControls) = onSettingsChange(
                settings.copy(spectrumRing = next.sanitized()))
            CompactLevel("Barras abertas/fechadas (comprimento)",
                v.barLength, 0.4f..1.8f,
                display = "${(v.barLength * 100).roundToInt()}%",
                default = 1f) { update(v.copy(barLength = it)) }
            QuickHexSetting("Cor de destaque das barras (#RRGGBB)",
                StudioHex.encode(v.resolvedPrimary())) {
                update(v.copy(series = SpectrumRingSeries.CUSTOM,
                    customPrimaryHex = it,
                    customSupportHex = StudioHex.encode(v.resolvedSupport()),
                    colors = v.colors.copy(
                        customTipHex = StudioHex.encode(v.resolvedTip()),
                        customGlowHex = StudioHex.encode(v.resolvedGlow()))))
            }
        }
        settings.isParedao -> {
            val v = settings.paredao.sanitized()
            fun update(next: ParedaoControls) = onSettingsChange(
                settings.copy(paredao = next.sanitized()))
            CompactLevel("Luz de baile (LEDs e feixes)", v.ledIntensity,
                0f..2f,
                display = "${(v.ledIntensity * 100).roundToInt()}%",
                default = ParedaoControls().ledIntensity) {
                update(v.copy(ledIntensity = it))
            }
            QuickHexSetting("Cor de destaque do paredão (#RRGGBB)",
                StudioHex.encode(v.resolvedPrimary())) {
                update(v.copy(series = ParedaoSeries.CUSTOM,
                    customPrimaryHex = it,
                    customSupportHex = StudioHex.encode(v.resolvedSupport())))
            }
        }
        settings.isSignatureStage -> {
            val v = settings.signatureStage.sanitized()
            fun update(next: SignatureStageControls) = onSettingsChange(
                settings.copy(signatureStage = next.sanitized()))
            CompactLevel("Luz da cena", v.lightLevel, 0f..2f,
                display = "${(v.lightLevel * 100).roundToInt()}%",
                default = SignatureStageControls().lightLevel) {
                update(v.copy(lightLevel = it))
            }
            QuickHexSetting("Cor de destaque da cena (#RRGGBB)",
                StudioHex.encode(v.resolvedPrimary())) {
                update(v.copy(palette = SignatureStagePalette.CUSTOM,
                    customPrimaryHex = it,
                    customSupportHex = StudioHex.encode(v.resolvedSupport())))
            }
        }
        settings.isCoverStage -> {
            // Block 76: cover layouts without a player get the accent
            // shortcuts too (effects colour + ring colour, the same
            // fields the full cover panel below edits).
            val c = settings.cover
            fun update(next: CoverStageControls) =
                onSettingsChange(settings.copy(cover = next))
            QuickHexSetting("Cor de destaque dos efeitos (#RRGGBB)",
                c.extrasColorHex) {
                update(c.copy(extrasColor = CoverFxColor.CUSTOM,
                    extrasColorHex = it))
            }
            QuickHexSetting("Cor do anel em volta da capa (#RRGGBB)",
                c.ringColorHex) {
                update(c.copy(ringColor = CoverFxColor.CUSTOM,
                    ringColorHex = it))
            }
            Text("Capa, fundo, anel e partículas continuam no painel " +
                "completo logo abaixo.",
                color = PanelSecondary, fontSize = 11.sp)
        }
        else -> {
            // Classic/Feline spectrum: bar thickness + free accent colour.
            CompactLevel("Barras abertas/fechadas (espessura)",
                settings.thickness, .15f..1f,
                display = "${(settings.thickness * 100).roundToInt()}%",
                default = DefaultSettings.thickness) {
                onSettingsChange(settings.copy(thickness = it))
            }
            QuickHexSetting("Cor de destaque (#RRGGBB)",
                settings.customColorMiddle) {
                onSettingsChange(settings.copy(
                    colorMode = StudioColorMode.SOLID,
                    customColorMiddle = it))
            }
        }
    }
}

/**
 * HEX field that only propagates a complete #RRGGBB: typing a partial
 * code must not snap the field back or flip the template to its custom
 * series with a fallback colour mid-keystroke.
 */
@Composable
internal fun QuickHexSetting(label: String, currentHex: String,
                            onValid: (String) -> Unit) {
    var text by remember(currentHex) { mutableStateOf(currentHex) }
    HexSetting(label, text) { typed ->
        text = typed
        StudioHex.normalize(typed)?.let(onValid)
    }
}
