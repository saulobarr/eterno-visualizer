package com.eterno.visualizer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.roundToInt

/**
 * Every Cover Stage control, grouped the way a creator thinks about the picture:
 * the cover, the blurred background, the beat, the drift, the distortions and the
 * extras. Each value is read by the same shader in the preview and in the MP4.
 */
@Composable
internal fun CoverStagePanel(
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onPickImage: () -> Unit,
    musicName: String = "",
    onPickLogo: () -> Unit = {},
    safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
    onSafeZone: (SafeZones.Platform) -> Unit = {},
    portrait: Boolean = false
) {
    val context = LocalContext.current
    val hasKitState = remember { mutableStateOf(CoverChannelKit.load(context) != null) }
    val c = settings.cover
    // Double-tap / ↺ restores the value of the current style, not a global default.
    val d = if (c.layout == CoverLayout.VITRINE) CoverStageControls.vitrine() else CoverStageControls.spotlight()
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    // Sliders are range-bound; the renderer and the project store sanitize the rest.
    fun set(next: CoverStageControls) = onSettingsChange(settings.copy(cover = next))
    val muted = EternoColors.Muted

    val ctx = CoverPanelContext(
        settings = settings, onSettingsChange = onSettingsChange, onPickImage = onPickImage,
        musicName = musicName, onPickLogo = onPickLogo, safeZone = safeZone,
        onSafeZone = onSafeZone, portrait = portrait, context = context,
        hasKitState = hasKitState, c = c, d = d, haptics = haptics, muted = muted,
        set = ::set
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CoverPanelSectionA(ctx)
        CoverPanelSectionB(ctx)
        CoverPanelSectionC(ctx)
    }
}

/**
 * Free position from the chosen corner: two sliders that only move away from it
 * (0% = the corner, 100% = the far side of the frame). The item never leaves the frame.
 */
@Composable
internal fun PositionLevels(corner: CoverCorner, x: Float, y: Float, onChange: (Float, Float) -> Unit) {
    fun shown(v: Float) = CoverStageMath.offsetLabel(v)
    CompactLevel("Posição horizontal (← →)", x, CoverStageMath.offsetRangeX(corner), display = shown(x), default = 0f) {
        onChange(it, y)
    }
    CompactLevel("Posição vertical (↓ ↑)", y, CoverStageMath.offsetRangeY(corner), display = shown(y), default = 0f) {
        onChange(x, it)
    }
    if (x != 0f || y != 0f) {
        TextButton(onClick = { onChange(0f, 0f) }) { Text("Voltar ao canto", fontSize = 12.sp) }
    }
}

@Composable
internal fun CornerChips(selected: CoverCorner, onPick: (CoverCorner) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Text("Canto", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CoverCorner.values().forEach { corner ->
            EternoChip(label = corner.label, selected = selected == corner,
                onClick = { haptics.tick(); onPick(corner) })
        }
    }
}

@Composable
internal fun FxChips(selected: CoverTextFx, options: List<CoverTextFx>, onPick: (CoverTextFx) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Text("Efeito", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { fx ->
            EternoChip(label = fx.label, selected = selected == fx,
                onClick = { haptics.tick(); onPick(fx) })
        }
    }
}

@Composable
internal fun TimingChips(selected: CoverTextTiming, onPick: (CoverTextTiming) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Text("Quando aparece", color = EternoColors.Text, fontSize = 12.sp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CoverTextTiming.values().forEach { timing ->
            EternoChip(label = timing.label, selected = selected == timing,
                onClick = { haptics.tick(); onPick(timing) })
        }
    }
}

/** 95 -> "1:35". */
internal fun coverClock(seconds: Float): String {
    val s = seconds.toInt().coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/**
 * Block 9: Personalizar of the Cover Stage holds two editors, the cover itself and
 * its lyrics (the Lyrics Studio panel without its background).
 */
@Composable
internal fun CoverEditorSwitch(
    lyrics: Boolean,
    lyricsOn: Boolean,
    stageLabel: String = "Capa e efeitos",
    onChange: (Boolean) -> Unit
) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false to stageLabel, true to if (lyricsOn) "Letra · ligada" else "Letra").forEach { (mode, label) ->
            EternoChip(label = label, selected = lyrics == mode, onClick = { haptics.tick(); onChange(mode) })
        }
    }
}


/** Shorts player (1.13.0): the song as a player card over the stage. */
@Composable
internal fun CoverMediaGroup(c: CoverStageControls, d: CoverStageControls, set: (CoverStageControls) -> Unit) {
    val context = LocalContext.current
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    val muted = EternoColors.Muted
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val video = CoverBgMedia.isVideo(context.contentResolver.getType(uri))
            set(c.copy(bgMediaEnabled = true, bgMediaUri = uri.toString(), bgMediaVideo = video))
        }
    }
    val has = c.bgMediaUri.isNotBlank()
    PersonalizationGroup("🎞", "Vídeo ou imagem no fundo",
        if (c.bgMediaEnabled && has) (if (c.bgMediaVideo) "Vídeo em loop" else "Imagem") + " · " + c.bgMediaWhen.label
        else "O seu clipe em loop ou uma foto, com tamanho, cor e desfoque", c.bgMediaEnabled && has) {
        Text("Escolha um vídeo curto (ele repete em loop, no ritmo do tempo da música) ou uma imagem. " +
            "Os efeitos do fundo (zoom na batida, tremida, distorções, profundidade) também agem sobre ele.",
            color = muted, fontSize = 11.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { haptics.tick(); picker.launch(arrayOf("video/*", "image/*")) }) {
                Text(if (has) "Trocar vídeo ou imagem" else "Escolher vídeo ou imagem")
            }
            if (has) TextButton(onClick = {
                haptics.tick(); set(c.copy(bgMediaEnabled = false, bgMediaUri = "", bgMediaVideo = false))
            }) { Text("Tirar do fundo") }
        }
        if (has) {
            CompactToggle("Mostrar no fundo", c.bgMediaEnabled) { set(c.copy(bgMediaEnabled = it)) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CoverMediaWhen.values().forEach { w ->
                    EternoChip(label = w.label, selected = c.bgMediaWhen == w, onClick = {
                        haptics.tick(); set(c.copy(bgMediaWhen = w))
                    })
                }
            }
            Text(c.bgMediaWhen.subtitle, color = muted, fontSize = 11.sp)
            CompactLevel("Cobertura", c.bgMediaOpacity, 0f..1f, default = d.bgMediaOpacity) {
                set(c.copy(bgMediaOpacity = it))
            }
            CompactLevel("Tamanho", c.bgMediaZoom, CoverBgMedia.MIN_ZOOM..CoverBgMedia.MAX_ZOOM,
                display = "×" + "%.2f".format(c.bgMediaZoom), default = d.bgMediaZoom) { set(c.copy(bgMediaZoom = it)) }
            CompactLevel("Enquadrar (horizontal)", c.bgMediaX, -1f..1f,
                display = "${(c.bgMediaX * 100f).roundToInt()}", default = 0f) { set(c.copy(bgMediaX = it)) }
            CompactLevel("Enquadrar (vertical)", c.bgMediaY, -1f..1f,
                display = "${(c.bgMediaY * 100f).roundToInt()}", default = 0f) { set(c.copy(bgMediaY = it)) }
            CompactLevel("Desfoque", c.bgMediaBlur, 0f..1f, default = d.bgMediaBlur) { set(c.copy(bgMediaBlur = it)) }
            CompactLevel("Brilho", c.bgMediaBright, 0f..1.5f, default = d.bgMediaBright) { set(c.copy(bgMediaBright = it)) }
            CompactLevel("Contraste", c.bgMediaContrast, 0f..2f, default = d.bgMediaContrast) {
                set(c.copy(bgMediaContrast = it))
            }
            CompactLevel("Saturação", c.bgMediaSat, 0f..2f, default = d.bgMediaSat) { set(c.copy(bgMediaSat = it)) }
            if (c.bgMediaVideo) {
                CompactLevel("Velocidade do loop", c.bgMediaSpeed, CoverBgMedia.MIN_SPEED..CoverBgMedia.MAX_SPEED,
                    display = "×" + "%.2f".format(c.bgMediaSpeed), default = d.bgMediaSpeed) {
                    set(c.copy(bgMediaSpeed = it))
                }
            }
            CompactToggle("Espelhar", c.bgMediaMirror) { set(c.copy(bgMediaMirror = it)) }
            Text("Enquadrar só muda algo quando o vídeo ou a imagem passa da tela (formato diferente ou tamanho maior).",
                color = muted, fontSize = 11.sp)
        }
    }
}

@Composable
internal fun CoverPlayerGroup(c: CoverStageControls, set: (CoverStageControls) -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    val muted = EternoColors.Muted
    val d = when (c.playerStyle) {
        CoverPlayerStyle.GLASS -> CoverStageControls.shortGlass()
        CoverPlayerStyle.CAPSULE -> CoverStageControls.shortCapsule()
        else -> CoverStageControls.shortPreview()
    }
    PersonalizationGroup("▶", "Player · Shorts",
        if (c.playerOn) c.playerStyle.label else "Mostra a música como um player de celular", c.playerOn) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CoverPlayerStyle.values().forEach { style ->
                EternoChip(label = style.label, selected = c.playerStyle == style, onClick = {
                    haptics.tick()
                    // A new style starts with its own backdrop and accent; sizes stay.
                    val base = when (style) {
                        CoverPlayerStyle.GLASS -> CoverStageControls.shortGlass()
                        CoverPlayerStyle.CAPSULE -> CoverStageControls.shortCapsule()
                        else -> CoverStageControls.shortPreview()
                    }
                    set(if (style == CoverPlayerStyle.OFF) c.copy(playerStyle = style)
                        else c.copy(playerStyle = style, playerBackdrop = base.playerBackdrop,
                            playerAccentHex = style.defaultAccent()))
                })
            }
        }
        Text(c.playerStyle.subtitle, color = muted, fontSize = 11.sp)
        if (c.playerOn) {
            Text("O player usa a capa, o nome da música, o artista e a assinatura do canal. " +
                "Para Shorts, exporte em 9:16 e escolha o trecho na exportação.", color = muted, fontSize = 11.sp)
            CompactToggle("Fundo preto", c.playerBackdrop) { set(c.copy(playerBackdrop = it)) }
            Text(if (c.playerBackdrop) "Com o fundo preto, a capa desfocada some. Os efeitos de fundo do grupo " +
                    "Efeitos 2.0, a poeira, a luz vazada, o grão, o logo e as partículas aparecem sobre o preto."
                else "Sem o fundo preto, o fundo é a capa desfocada (ajuste no grupo Fundo).",
                color = muted, fontSize = 11.sp)
            CompactToggle("Botões, progresso e tempo", c.playerControls) { set(c.copy(playerControls = it)) }
            CompactToggle("Abrir e fechar animado", c.playerIntro) { set(c.copy(playerIntro = it)) }
            if (c.playerStyle == CoverPlayerStyle.PREVIEW) {
                CompactToggle("Barras da música", c.playerBars) { set(c.copy(playerBars = it)) }
                CompactToggle("Selo no círculo (número)", c.player3d.custom.badge30) {
                    set(c.copy(player3d = c.player3d.copy(
                        custom = c.player3d.custom.copy(badge30 = it))))
                }
                if (c.player3d.custom.badge30) {
                    CompactLevel("Número do selo",
                        c.player3d.custom.badgeNumber.toFloat(), 0f..999f,
                        display = c.player3d.custom.badgeNumber.toString(),
                        default = 30f) {
                        set(c.copy(player3d = c.player3d.copy(
                            custom = c.player3d.custom.copy(
                                badgeNumber = it.roundToInt()))))
                    }
                    CompactLevel("Tamanho do selo", c.player3d.custom.badgeSize,
                        0.5f..1.6f,
                        display = "${(c.player3d.custom.badgeSize * 100).roundToInt()}%",
                        default = 1f) {
                        set(c.copy(player3d = c.player3d.copy(
                            custom = c.player3d.custom.copy(badgeSize = it))))
                    }
                    Text("Cor do selo", color = muted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((label, hex) in listOf("Branco" to "",
                                "Vermelho" to "#FF2A2A", "Rosa" to "#FF2E88",
                                "Roxo" to "#8B3DFF", "Dourado" to "#FFC93D",
                                "Ciano" to "#00E5FF")) {
                            EternoChip(label = label, selected =
                                c.player3d.custom.badgeColorHex == hex, onClick = {
                                set(c.copy(player3d = c.player3d.copy(
                                    custom = c.player3d.custom.copy(
                                        badgeColorHex = hex))))
                            })
                        }
                    }
                }
                Text("O número fica fixo no círculo, sem piscar, em qualquer tamanho. " +
                    "Padrão 30; troque pelo número que quiser. " +
                    "Desligue se quiser só o progresso da música no círculo.",
                    color = muted, fontSize = 11.sp)
                if (!c.playerBars) Text("Sem as barras, fica só o quadro enchendo com o progresso.",
                    color = muted, fontSize = 11.sp)
                // 1.64.0: Player Preto personalização. The two red bands and the
                // size of the whole template (Shorts 9:16 and YouTube 16:9).
                val red = c.playerAccentHex.equals("#FF2A2A", ignoreCase = true)
                CompactLevel(if (red) "Barras vermelhas" else "Barras do progresso e da onda",
                    c.player3d.custom.redBars,
                    CoverPlayerCustom.MIN_RED_BARS..CoverPlayerCustom.MAX_RED_BARS,
                    display = "${(c.player3d.custom.redBars * 100).roundToInt()}%", default = 1f) {
                    set(c.copy(player3d = c.player3d.copy(custom = c.player3d.custom.copy(redBars = it))))
                }
                Text("Aumenta as duas barras (a do progresso e a da onda): mais grossas " +
                    "e mais abertas. Diminui para deixar mais finas e fechadas. 100% é o visual de sempre.",
                    color = muted, fontSize = 11.sp)
                CompactLevel("Tamanho do player (capa, título e onda)", c.player3d.custom.templateScale,
                    CoverPlayerCustom.MIN_TEMPLATE_SCALE..CoverPlayerCustom.MAX_TEMPLATE_SCALE,
                    display = "${(c.player3d.custom.templateScale * 100).roundToInt()}%", default = 1f) {
                    set(c.copy(player3d = c.player3d.copy(custom = c.player3d.custom.copy(templateScale = it))))
                }
                Text("Só o player, sem o anel e as partículas. Para diminuir o " +
                    "conjunto inteiro com margem segura, use o Tamanho geral do " +
                    "template no topo do Personalizar. 100% é o visual de sempre.",
                    color = muted, fontSize = 11.sp)
            } else {
                CompactLevel("Tamanho do cartão do player", c.playerSize, -.5f..1f,
                    display = "${(CoverPlayerMath.sizeFactor(c.playerSize) * 100).toInt()}%", default = d.playerSize) {
                    set(c.copy(playerSize = it))
                }
            }
            CompactLevel("Altura na tela", c.playerY, -1f..1f, default = d.playerY,
                display = when {
                    c.playerY > .02f -> "↑ ${(c.playerY * 100).toInt()}%"
                    c.playerY < -.02f -> "↓ ${(-c.playerY * 100).toInt()}%"
                    else -> "Centro"
                }) { set(c.copy(playerY = it)) }
            CompactLevel("Movimento das ondas", c.playerMotion, 0f..1f, default = d.playerMotion) {
                set(c.copy(playerMotion = it))
            }
            if (c.playerStyle == CoverPlayerStyle.GLASS) {
                CompactLevel("Glitch no kick", c.playerGlitch, 0f..1f, default = d.playerGlitch) {
                    set(c.copy(playerGlitch = it))
                }
            }
            HexSetting("Cor de destaque (#RRGGBB)", c.playerAccentHex) { set(c.copy(playerAccentHex = it)) }
        }
    }
}

/** "0:08" style time for the subscribe button sliders. */
internal fun formatSubTime(sec: Float): String {
    val t = sec.coerceAtLeast(0f).toInt()
    return "%d:%02d".format(t / 60, t % 60)
}
