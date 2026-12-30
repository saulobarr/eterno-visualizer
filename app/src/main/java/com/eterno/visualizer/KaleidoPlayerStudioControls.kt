package com.eterno.visualizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.roundToInt

/**
 * Player Caleidoscópio controls (1.74.0): total customization, as the
 * founder asked ("tudo personalizável"). One holder parameter and small
 * section composables, per the VerifyError lesson. Every control writes
 * [KaleidoPlayerControls] (or the song title/artist) and is consumed by
 * the same renderer in preview and MP4 — nothing inert on screen.
 * Sections: one-tap presets, colour, card, background, art, waveform,
 * buttons, texts, kick reaction and fade.
 */
internal class KaleidoPanelArgs(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickCover: () -> Unit,
    val onPickLogo: () -> Unit = {}
)

private class KaleidoSection(
    val args: KaleidoPanelArgs,
    val values: KaleidoPlayerControls
) {
    fun update(next: KaleidoPlayerControls) = args.onSettingsChange(
        args.settings.copy(kaleidoPlayer = next.sanitized()))
}

@Composable
internal fun KaleidoPlayerStudioControls(args: KaleidoPanelArgs) {
    val section = KaleidoSection(args, args.settings.kaleidoPlayer.sanitized())
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KaleidoPresetsSection(section)
        KaleidoColorSection(section)
        KaleidoCardSection(section)
        KaleidoBackgroundSection(section)
        KaleidoArtSection(section)
        KaleidoWaveSection(section)
        KaleidoButtonsSection(section)
        KaleidoTextSection(section)
        KaleidoMotionSection(section)
        KaleidoFadeSection(section)
        Text("Cartão de vidro sobre o caleidoscópio da própria capa, igual na prévia e no MP4. Sem flash forte: no grave o cartão treme, distorce e separa o RGB, tudo ajustável.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun KaleidoSectionTitle(title: String) {
    Text(title, color = EternoColors.Text,
        fontWeight = FontWeight.Bold, fontSize = 12.sp)
}

@Composable
private fun KaleidoPresetsSection(s: KaleidoSection) {
    KaleidoSectionTitle("VISUAL PRONTO (UM TOQUE)")
    KaleidoPreset.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { preset ->
                EternoChip(preset.label, false,
                    { s.update(preset.applyTo(s.values)) })
            }
        }
    }
    Text("Roxo do vídeo, Marca Saulo Songs, Hardtekk pesado e Limpo e calmo montam o visual num toque, sem mexer no tamanho, na posição, nos textos nem nos botões que você ajustou.",
        color = EternoColors.Muted, fontSize = 11.sp)
}

@Composable
private fun KaleidoColorSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("COR DE DESTAQUE")
    KaleidoSeries.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { series ->
                EternoChip(series.label, v.series == series,
                    { s.update(v.copy(series = series)) })
            }
        }
    }
    Text(v.series.subtitle + ". A cor pinta a onda, o equalizador, o progresso e o brilho da borda.",
        color = EternoColors.Muted, fontSize = 11.sp)
    if (v.series == KaleidoSeries.CUSTOM) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KaleidoHexField("Cor de destaque (#HEX)", v.accentHex,
                Modifier.weight(1f)) { s.update(v.copy(accentHex = it)) }
            KaleidoHexField("Cor de apoio (#HEX)", v.supportHex,
                Modifier.weight(1f)) { s.update(v.copy(supportHex = it)) }
        }
    }
}

@Composable
private fun KaleidoCardSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("CARTÃO DE VIDRO")
    KaleidoLevel("Tamanho do cartão", v.card.scale, 0.45f..1.25f) {
        s.update(v.copy(card = v.card.copy(scale = it)))
    }
    KaleidoLevel("Posição horizontal", v.card.offsetX, -0.6f..0.6f) {
        s.update(v.copy(card = v.card.copy(offsetX = it)))
    }
    KaleidoLevel("Posição vertical", v.card.offsetY, -0.45f..0.45f) {
        s.update(v.copy(card = v.card.copy(offsetY = it)))
    }
    KaleidoLevel("Tamanho da capa", v.card.coverScale, 0.45f..1.25f) {
        s.update(v.copy(card = v.card.copy(coverScale = it)))
    }
    KaleidoLevel("Vidro escuro", v.card.glass, 0.25f..1f) {
        s.update(v.copy(card = v.card.copy(glass = it)))
    }
    Text("Menor, o cartão fica mais transparente e o fundo aparece através dele.",
        color = EternoColors.Muted, fontSize = 11.sp)
    KaleidoLevel("Brilho da borda", v.card.borderGlow, 0f..1.6f) {
        s.update(v.copy(card = v.card.copy(borderGlow = it)))
    }
}

@Composable
private fun KaleidoBackgroundSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("FUNDO")
    KaleidoBackground.values().toList().chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { bg ->
                EternoChip(bg.label, v.background == bg,
                    { s.update(v.copy(background = bg)) })
            }
        }
    }
    Text(v.background.subtitle + ".",
        color = EternoColors.Muted, fontSize = 11.sp)
    if (v.background == KaleidoBackground.CALEIDOSCOPIO ||
        v.background == KaleidoBackground.CAPA_DESFOCADA) {
        Button(onClick = s.args.onPickCover) { Text("Escolher a capa do fundo") }
        Text("Sem capa escolhida, entra a capa embutida na música; sem capa nenhuma, o fundo vira o gradiente da marca.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
    KaleidoLevel("Intensidade do fundo", v.backdrop.intensity, 0f..1.8f) {
        s.update(v.copy(backdrop = v.backdrop.copy(intensity = it)))
    }
    if (v.background == KaleidoBackground.CALEIDOSCOPIO) {
        KaleidoLevel("Velocidade do caleidoscópio", v.backdrop.speed, -2f..2f) {
            s.update(v.copy(backdrop = v.backdrop.copy(speed = it)))
        }
        Text("Em 0% o caleidoscópio para de girar; negativo gira para o outro lado.",
            color = EternoColors.Muted, fontSize = 11.sp)
        KaleidoCount("Espelhos do caleidoscópio", v.backdrop.mirrors) {
            s.update(v.copy(backdrop = v.backdrop.copy(mirrors = it)))
        }
    }
    KaleidoLevel("Escurecer o fundo", v.backdrop.darkness, 0f..0.85f) {
        s.update(v.copy(backdrop = v.backdrop.copy(darkness = it)))
    }
}

@Composable
private fun KaleidoArtSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("IMAGEM DO CARTÃO")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        KaleidoArtMode.values().forEach { mode ->
            EternoChip(mode.label, v.artMode == mode,
                { s.update(v.copy(artMode = mode)) })
        }
    }
    Text(v.artMode.subtitle + ".",
        color = EternoColors.Muted, fontSize = 11.sp)
    when (v.artMode) {
        KaleidoArtMode.CAPA ->
            Button(onClick = s.args.onPickCover) { Text("Escolher a capa") }
        KaleidoArtMode.LOGO -> {
            Button(onClick = s.args.onPickLogo) { Text("Escolher logo PNG") }
            Text("Sem logo escolhido, aparece o SS com coroa no lugar.",
                color = EternoColors.Muted, fontSize = 11.sp)
        }
        KaleidoArtMode.SS ->
            Text("O SS coroado do canal, desenhado no cartão.",
                color = EternoColors.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun KaleidoWaveSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("FORMA DE ONDA")
    KaleidoSwitch("Mostrar a forma de onda",
        "A onda real da música, com a parte já tocada colorida.",
        v.wave.show) { s.update(v.copy(wave = v.wave.copy(show = it))) }
    if (v.wave.show) {
        KaleidoLevel("Altura da onda", v.wave.height, 0.25f..2f) {
            s.update(v.copy(wave = v.wave.copy(height = it)))
        }
        KaleidoSwitch("Mostrar o progresso",
            "A parte já tocada na cor de destaque e a linhazinha de progresso embaixo.",
            v.wave.showProgress) {
            s.update(v.copy(wave = v.wave.copy(showProgress = it)))
        }
        KaleidoSwitch("Cor da onda segue o destaque",
            "Desligado, a onda ganha a cor livre abaixo.",
            v.wave.useAccent) {
            s.update(v.copy(wave = v.wave.copy(useAccent = it)))
        }
        if (!v.wave.useAccent) {
            KaleidoHexField("Cor da onda (#HEX)", v.wave.waveHex,
                Modifier.fillMaxWidth()) {
                s.update(v.copy(wave = v.wave.copy(waveHex = it)))
            }
        }
    }
    KaleidoSwitch("Mostrar os tempos",
        "Tempo decorrido e tempo restante dos lados da onda.",
        v.wave.showTimes) {
        s.update(v.copy(wave = v.wave.copy(showTimes = it)))
    }
}

@Composable
private fun KaleidoButtonsSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("BOTÕES E VOLUME")
    KaleidoSwitch("Coração", "O botão de curtir do player.",
        v.buttons.heart) {
        s.update(v.copy(buttons = v.buttons.copy(heart = it)))
    }
    KaleidoSwitch("Voltar", "O botão de voltar a faixa.",
        v.buttons.previous) {
        s.update(v.copy(buttons = v.buttons.copy(previous = it)))
    }
    KaleidoSwitch("Pausar", "O botão de pausa no meio.",
        v.buttons.pause) {
        s.update(v.copy(buttons = v.buttons.copy(pause = it)))
    }
    KaleidoSwitch("Avançar", "O botão de próxima faixa.",
        v.buttons.next) {
        s.update(v.copy(buttons = v.buttons.copy(next = it)))
    }
    KaleidoSwitch("Fone de ouvido", "Os fones no canto da fileira.",
        v.buttons.earbuds) {
        s.update(v.copy(buttons = v.buttons.copy(earbuds = it)))
    }
    KaleidoSwitch("Barra de volume", "A barra com os alto-falantes embaixo.",
        v.buttons.volume) {
        s.update(v.copy(buttons = v.buttons.copy(volume = it)))
    }
    if (v.buttons.volume) {
        KaleidoLevel("Posição do volume", v.buttons.volumeLevel, 0f..1f) {
            s.update(v.copy(buttons = v.buttons.copy(volumeLevel = it)))
        }
    }
}

@Composable
private fun KaleidoTextSection(s: KaleidoSection) {
    val v = s.values
    val settings = s.args.settings
    KaleidoSectionTitle("TEXTOS")
    KaleidoSwitch("Mostrar NOW PLAYING",
        "A linhazinha de cima, com o equalizador do lado.",
        v.text.showNowPlaying) {
        s.update(v.copy(text = v.text.copy(showNowPlaying = it)))
    }
    if (v.text.showNowPlaying) {
        OutlinedTextField(value = v.text.nowPlayingText,
            onValueChange = {
                s.update(v.copy(text = v.text.copy(
                    nowPlayingText = it.take(24))))
            },
            label = { Text("Texto do NOW PLAYING") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        KaleidoSwitch("Equalizadorzinho",
            "As barrinhas que dançam com o espectro do lado do texto.",
            v.text.showEq) {
            s.update(v.copy(text = v.text.copy(showEq = it)))
        }
    }
    KaleidoSwitch("Mostrar título", "O nome da música no cartão.",
        v.text.showTitle) {
        s.update(v.copy(text = v.text.copy(showTitle = it)))
    }
    KaleidoSwitch("Mostrar artista", "O nome do artista embaixo do título.",
        v.text.showArtist) {
        s.update(v.copy(text = v.text.copy(showArtist = it)))
    }
    if (v.text.showTitle || v.text.showArtist) {
        KaleidoLevel("Tamanho dos textos", v.text.titleScale, 0.55f..1.6f) {
            s.update(v.copy(text = v.text.copy(titleScale = it)))
        }
        OutlinedTextField(value = settings.songTitle,
            onValueChange = {
                s.args.onSettingsChange(settings.copy(songTitle = it.take(40)))
            },
            label = { Text("Nome da música") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = settings.songArtist,
            onValueChange = {
                s.args.onSettingsChange(settings.copy(songArtist = it.take(40)))
            },
            label = { Text("Artista") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun KaleidoMotionSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("REAÇÃO AO GRAVE")
    KaleidoLevel("Tremida do cartão (shake)", v.motion.shake, 0f..KaleidoMotion.MAX_FORCE) {
        s.update(v.copy(motion = v.motion.copy(shake = it)))
    }
    KaleidoLevel("Distorção no grave", v.motion.distort, 0f..KaleidoMotion.MAX_FORCE) {
        s.update(v.copy(motion = v.motion.copy(distort = it)))
    }
    KaleidoLevel("RGB split no grave", v.motion.rgbSplit, 0f..KaleidoMotion.MAX_FORCE) {
        s.update(v.copy(motion = v.motion.copy(rgbSplit = it)))
    }
    Text("As cores se separam nas bordas do cartão a cada golpe, como no vídeo. Em 0% cada efeito para sozinho; até 300% para o grave pesado, sem flash.",
        color = EternoColors.Muted, fontSize = 11.sp)
    KaleidoLevel("Pulso do cartão no beat", v.motion.pulse, 0f..KaleidoMotion.MAX_FORCE) {
        s.update(v.copy(motion = v.motion.copy(pulse = it)))
    }
}

@Composable
private fun KaleidoFadeSection(s: KaleidoSection) {
    val v = s.values
    KaleidoSectionTitle("FADE IN / OUT")
    KaleidoSwitch("Fade no começo e no fim",
        "O vídeo abre e fecha suave, como no vídeo de referência.",
        v.fade.enabled) {
        s.update(v.copy(fade = v.fade.copy(enabled = it)))
    }
    if (v.fade.enabled) {
        KaleidoSeconds("Duração do fade in", v.fade.inSeconds) {
            s.update(v.copy(fade = v.fade.copy(inSeconds = it)))
        }
        KaleidoSeconds("Duração do fade out", v.fade.outSeconds) {
            s.update(v.copy(fade = v.fade.copy(outSeconds = it)))
        }
    }
}

@Composable
private fun KaleidoHexField(label: String, value: String, modifier: Modifier,
                            onChange: (String) -> Unit) {
    // Local text while typing: only a complete #RRGGBB reaches the settings.
    var text by remember(value) { mutableStateOf(value) }
    OutlinedTextField(value = text,
        onValueChange = { raw ->
            text = raw.take(7)
            StudioHex.normalize(text)?.let(onChange)
        },
        label = { Text(label) }, singleLine = true, modifier = modifier)
}

@Composable
private fun KaleidoSwitch(title: String, subtitle: String, checked: Boolean,
                          onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f)) {
            Text(title, color = EternoColors.Text, fontSize = 12.sp)
            Text(subtitle, color = EternoColors.Muted, fontSize = 11.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun KaleidoLevel(label: String, value: Float,
                         range: ClosedFloatingPointRange<Float>,
                         update: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("${(value * 100f).roundToInt()}%",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = update, valueRange = range,
        modifier = Modifier.fillMaxWidth())
}

@Composable
private fun KaleidoSeconds(label: String, value: Float,
                           update: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("${(value * 10f).roundToInt() / 10f}s",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.coerceIn(0f, 6f), onValueChange = update,
        valueRange = 0f..6f, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun KaleidoCount(label: String, value: Int, update: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("$value", color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.toFloat(), onValueChange = { update(it.roundToInt()) },
        valueRange = 4f..16f, steps = 11, modifier = Modifier.fillMaxWidth())
}
