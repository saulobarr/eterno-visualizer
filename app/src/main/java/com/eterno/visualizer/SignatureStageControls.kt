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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.roundToInt

/**
 * 1.69.0 — Grouped controls for the new signature stages
 * ([StudioScene.TURBO_DASH] and [StudioScene.LASER_CAGE]).
 * Kept outside [CoverStageControls] (JVM 255-slot constructor limit) and
 * persisted as one JSON object with defaults so old projects open unchanged.
 */
enum class SignatureStagePalette(
    val label: String,
    val subtitle: String,
    val primary: Color,
    val support: Color
) {
    REDLINE("Redline", "Vermelho corte de giro e âmbar quente",
        Color(0xFFFF1E2D), Color(0xFFFF8A00)),
    MARCA("Marca Saulo Songs", "Rosa neon e roxo, identidade do canal",
        Color(0xFFFF2E88), Color(0xFF7B2FFF)),
    NITRO("Nitro", "Ciano elétrico e azul profundo",
        Color(0xFF00E5FF), Color(0xFF2962FF)),
    BAILE("Baile Mandelão", "Verde neon e magenta ácido",
        Color(0xFF00FFA3), Color(0xFFFF2E88)),
    CUSTOM("Personalizada", "Escolha duas cores livres (#HEX)",
        Color(0xFFFF8A00), Color(0xFF00E5FF))
}

data class SignatureStageControls(
    val palette: SignatureStagePalette = SignatureStagePalette.REDLINE,
    val centerMode: ParedaoCenterMode = ParedaoCenterMode.CAPA,
    /** Bass/kick drive: RPM surge on Turbo Dash or LED/kick punch on Laser Cage. */
    val bassDrive: Float = 1f,
    /** Lighting, beams, lasers and shift-lights intensity. */
    val lightLevel: Float = 1f,
    /** Background speed / volumetric fog density. */
    val atmosphere: Float = 1f,
    /** Cold sparks / refraction shockwave intensity on strong kicks and drops. */
    val impactFx: Float = 1f,
    /** Show song title + artist under the stage (off = clean frame). */
    val showTitle: Boolean = true,
    val customPrimaryHex: String = "#FF1E2D",
    val customSupportHex: String = "#FF8A00",
    /** 1.76.0: centre display/screen size (capa/SS/logo), like the cover size of the player templates. */
    val centerSize: Float = 1f,
    /** 1.76.0: centre display/screen vertical shift, fraction of frame height. */
    val centerY: Float = 0f,
    /** 1.76.0: spectrum bars length (Turbo ring / Laser wall bars), open/closed. */
    val barsLength: Float = 1f,
    /** 1.76.0: song title/artist size under the stage. */
    val titleSize: Float = 1f
) {
    fun resolvedPrimary(): Color =
        if (palette == SignatureStagePalette.CUSTOM) StudioHex.color(customPrimaryHex, palette.primary)
        else palette.primary

    fun resolvedSupport(): Color =
        if (palette == SignatureStagePalette.CUSTOM) StudioHex.color(customSupportHex, palette.support)
        else palette.support

    fun sanitized() = copy(
        bassDrive = bassDrive.stageValid(0f, 2f, 1f),
        lightLevel = lightLevel.stageValid(0f, 2f, 1f),
        atmosphere = atmosphere.stageValid(0f, 2f, 1f),
        impactFx = impactFx.stageValid(0f, 2f, 1f),
        customPrimaryHex = StudioHex.safe(customPrimaryHex, "#FF1E2D"),
        customSupportHex = StudioHex.safe(customSupportHex, "#FF8A00"),
        centerSize = centerSize.stageValid(0.5f, 1.6f, 1f),
        centerY = centerY.stageValid(-0.25f, 0.25f, 0f),
        barsLength = barsLength.stageValid(0.3f, 2f, 1f),
        titleSize = titleSize.stageValid(0.6f, 1.6f, 1f)
    )

    companion object {
        fun turboDefault() = SignatureStageControls(
            palette = SignatureStagePalette.REDLINE,
            centerMode = ParedaoCenterMode.CAPA
        )

        fun laserCageDefault() = SignatureStageControls(
            palette = SignatureStagePalette.BAILE,
            centerMode = ParedaoCenterMode.CAPA
        )
    }
}

private fun Float.stageValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/** Single holder parameter for VerifyError safety (block 62 lesson). */
internal class SignatureStagePanelArgs(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickCover: () -> Unit,
    val onPickLogo: () -> Unit = {}
)

@Composable
internal fun SignatureStageStudioControls(args: SignatureStagePanelArgs) {
    val settings = args.settings
    val isTurbo = settings.scene == StudioScene.TURBO_DASH
    val values = settings.signatureStage.sanitized()
    fun update(next: SignatureStageControls) =
        args.onSettingsChange(settings.copy(signatureStage = next.sanitized()))

    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("PALETA DA CENA", color = EternoColors.Text, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        SignatureStagePalette.values().toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { p -> EternoChip(p.label, values.palette == p, { update(values.copy(palette = p)) }) }
            }
        }
        Text(values.palette.subtitle + ".", color = EternoColors.Muted, fontSize = 11.sp)
        if (values.palette == SignatureStagePalette.CUSTOM) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = values.customPrimaryHex,
                    onValueChange = { update(values.copy(customPrimaryHex = it.take(7))) },
                    label = { Text("Cor 1 (#HEX)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(value = values.customSupportHex,
                    onValueChange = { update(values.copy(customSupportHex = it.take(7))) },
                    label = { Text("Cor 2 (#HEX)") }, singleLine = true, modifier = Modifier.weight(1f))
            }
        }
        Text(if (isTurbo) "DISPLAY CENTRAL" else "TELÃO CENTRAL DE LED",
            color = EternoColors.Text, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        ParedaoCenterMode.values().toList().chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { m -> EternoChip(m.label, values.centerMode == m, { update(values.copy(centerMode = m)) }) }
            }
        }
        if (values.centerMode == ParedaoCenterMode.CAPA || values.centerMode == ParedaoCenterMode.SS_CAPA) {
            Button(onClick = args.onPickCover) { Text("Escolher a capa") }
            Text("Sem capa escolhida, entra a capa embutida na música.", color = EternoColors.Muted, fontSize = 11.sp)
        } else if (values.centerMode == ParedaoCenterMode.LOGO) {
            Button(onClick = args.onPickLogo) { Text("Escolher logo PNG") }
            Text("Sem logo escolhido, aparece o SS coroado no centro.", color = EternoColors.Muted, fontSize = 11.sp)
        }
        // 1.76.0: centre size/position, bars open/closed and title
        // size, like the Player Preto / Barras do Baile panel.
        StageSlider(if (isTurbo) "Tamanho do display central (capa, SS ou logo)"
            else "Tamanho do telão (capa, SS ou logo)",
            values.centerSize, 0.5f..1.6f) { update(values.copy(centerSize = it)) }
        StageSlider("Posição vertical do centro",
            values.centerY, -0.25f..0.25f) { update(values.copy(centerY = it)) }
        StageSlider("Barras abertas/fechadas (comprimento)",
            values.barsLength, 0.3f..2f) { update(values.copy(barsLength = it)) }
        StageSlider(if (isTurbo) "Corte de giro (RPM no grave)" else "Pulso do telão no grave",
            values.bassDrive, 0f..2f) { update(values.copy(bassDrive = it)) }
        StageSlider(if (isTurbo) "Neon e shift-lights" else "Lasers e moving heads",
            values.lightLevel, 0f..2f) { update(values.copy(lightLevel = it)) }
        StageSlider(if (isTurbo) "Velocidade do túnel" else "Fumaça volumétrica",
            values.atmosphere, 0f..2f) { update(values.copy(atmosphere = it)) }
        StageSlider(if (isTurbo) "Onda de choque no drop" else "Faíscas frias (cold sparks)",
            values.impactFx, 0f..2f) { update(values.copy(impactFx = it)) }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f)) {
                Text("Mostrar título embaixo", color = EternoColors.Text, fontSize = 12.sp)
                Text("Desligue para deixar a cena limpa sem texto no rodapé.",
                    color = EternoColors.Muted, fontSize = 11.sp)
            }
            Switch(checked = values.showTitle, onCheckedChange = { update(values.copy(showTitle = it)) })
        }
        if (values.showTitle) {
            StageSlider("Tamanho do título", values.titleSize, 0.6f..1.6f) { update(values.copy(titleSize = it)) }
            OutlinedTextField(value = settings.songTitle,
                onValueChange = { args.onSettingsChange(settings.copy(songTitle = it.take(40))) },
                label = { Text("Nome da música") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = settings.songArtist,
                onValueChange = { args.onSettingsChange(settings.copy(songArtist = it.take(40))) },
                label = { Text("Artista") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun StageSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, update: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EternoColors.Text, fontSize = 12.sp)
        Text("${(value * 100f).roundToInt()}%", color = EternoColors.Muted, fontSize = 11.sp)
    }
    Slider(value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = update, valueRange = range, modifier = Modifier.fillMaxWidth())
}
