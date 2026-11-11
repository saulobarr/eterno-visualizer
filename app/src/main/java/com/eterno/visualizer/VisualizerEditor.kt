package com.eterno.visualizer

import android.app.ActivityManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow

private val Ink = Color(0xFF080B12)
private val Panel = Color(0xFF111722)
private val Line = Color(0xFF263042)
private val Accent = Color(0xFFB5A1FF)
private val TextColor = Color(0xFFEFF1FA)
private val Secondary = Color(0xFF9DA9BE)

@Composable
internal fun VisualizerEditor(
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    musicName: String,
    beatSync: BeatSyncBridge,
    beatSyncStatus: BeatSyncStatus,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Boolean = { false }
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var fullscreen by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf("") }

    if (fullscreen) {
        Box(Modifier.fillMaxSize().background(Ink)) {
            StudioPreview(modifier = Modifier.fillMaxSize(), levelsFlow = levelsFlow, settings = settings, beatSync = beatSync)
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("ETERNO  /  LIVE", color = TextColor, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.7.sp)
                    Text("Prévia sem controles", color = Secondary, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { fullscreen = false },
                    border = BorderStroke(1.dp, Line)) {
                    Text("Fechar prévia", color = TextColor, fontSize = 12.sp)
                }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxSize().background(Ink).padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(62.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) {
                    Text("‹  Voltar", color = Secondary, fontSize = 14.sp)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ETERNO", fontSize = 17.sp, fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp, color = TextColor)
                    Text("S T U D I O", fontSize = 9.sp, letterSpacing = 2.2.sp,
                        color = Accent)
                }
                Text("05.1 / CHROME LAB", fontSize = 10.sp, color = Secondary,
                    fontWeight = FontWeight.SemiBold)
            }

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(0.92f),
                contentAlignment = Alignment.Center
            ) {
                val previewSide = maxWidth.coerceAtMost(maxHeight)
                Box(
                    modifier = Modifier.size(previewSide)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Panel)
                ) {
                    StudioPreview(
                        modifier = Modifier.fillMaxSize(), levelsFlow = levelsFlow, settings = settings, beatSync = beatSync
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column {
                            Text("LIVE PREVIEW", color = TextColor.copy(alpha = .72f),
                                fontSize = 9.sp, letterSpacing = 1.5.sp,
                                fontWeight = FontWeight.Bold)
                            Text(if (settings.gpuPreviewEnabled) "GPU / OpenGL ES 3.0" else "1:1  •  áudio reativo", color = Secondary.copy(alpha = .75f), fontSize = 9.sp)
                        }
                        Surface(
                            modifier = Modifier.clickable { fullscreen = true },
                            color = Color(0xB9141A29), shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, Line)
                        ) {
                            Text("⛶", modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                color = TextColor, fontSize = 19.sp)
                        }
                    }
                    Text(
                        "ETERNO  /  VISUAL ENGINE",
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 13.dp),
                        color = TextColor.copy(alpha = 0.40f), fontSize = 9.sp, letterSpacing = 1.6.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(7.dp).background(Color(0xFF80DEAA), RoundedCornerShape(5.dp)))
                Spacer(Modifier.width(9.dp))
                Text(musicName, color = Secondary, fontSize = 12.sp,
                    overflow = TextOverflow.Ellipsis, maxLines = 1,
                    modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text("EDITANDO", fontSize = 9.sp, color = Accent, letterSpacing = 1.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                listOf("Forma", "Dinâmica", "FX", "Cores", "Projeto")
                    .forEachIndexed { index, name ->
                        StudioTab(name, selectedTab == index) { selectedTab = index }
                    }
            }

            Column(
                modifier = Modifier.fillMaxWidth().weight(1.05f)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                    .background(Panel)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        StudioTitle("Geometria", "Escolha como a música toma forma")
                        SpectrumStyle.values().toList().chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { style ->
                                    ChoiceTile(
                                        modifier = Modifier.weight(1f),
                                        label = style.label,
                                        subtitle = style.subtitle,
                                        selected = settings.style == style,
                                        onClick = { onSettingsChange(settings.copy(style = style)) }
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        StudioSlider("Elementos", settings.barCount.toFloat(), 16f..192f,
                            "${settings.barCount}") {
                            onSettingsChange(settings.copy(barCount = ((it / 8f).roundToInt() * 8).coerceIn(16, 192)))
                        }
                        StudioSlider("Espessura", settings.thickness, .15f..1f,
                            percent(settings.thickness)) {
                            onSettingsChange(settings.copy(thickness = it))
                        }
                        if (settings.style != SpectrumStyle.LINEAR && settings.style != SpectrumStyle.MIRROR) {
                            StudioSlider("Raio", settings.radius, .22f..0.70f,
                                percent(settings.radius)) {
                                onSettingsChange(settings.copy(radius = it))
                            }
                        }
                    }
                    1 -> {
                        StudioTitle("Resposta sonora", "Ajuste o comportamento da energia")
                        StudioSlider("Sensibilidade", settings.sensitivity, .25f..2.5f,
                            "${(settings.sensitivity * 100f).roundToInt()}%") {
                            onSettingsChange(settings.copy(sensitivity = it))
                        }
                        StudioSlider("Força dos graves", settings.bassStrength, 0f..1f,
                            percent(settings.bassStrength)) {
                            onSettingsChange(settings.copy(bassStrength = it))
                        }
                        StudioSlider("Ataque", settings.attack, 0f..1f, percent(settings.attack)) {
                            onSettingsChange(settings.copy(attack = it))
                        }
                        StudioSlider("Decaimento", settings.release, 0f..1f,
                            percent(settings.release)) {
                            onSettingsChange(settings.copy(release = it))
                        }
                        StudioSlider("Movimento mínimo", settings.floorLevel, 0f..1f,
                            percent(settings.floorLevel)) {
                            onSettingsChange(settings.copy(floorLevel = it))
                        }
                        Spacer(Modifier.height(13.dp))
                        StudioLabel("BEATSYNC 5.1 ALPHA")
                        StudioSwitch(
                            "Kick independente (PCM)",
                            "Se a análise estiver pronta, o kick controla os impactos e o bass alimenta os movimentos contínuos. Se indisponível, volta ao motor 5.0.",
                            settings.beatSyncEnabled
                        ) { onSettingsChange(settings.copy(beatSyncEnabled = it)) }
                        Text(
                            when (beatSyncStatus.phase) {
                                BeatSyncPhase.IDLE -> "BeatSync: selecione uma música"
                                BeatSyncPhase.ANALYZING -> "Analisando música... ${beatSyncStatus.progress}%"
                                BeatSyncPhase.READY -> "✓ ${beatSyncStatus.detail}"
                                BeatSyncPhase.FALLBACK -> "⚠ ${beatSyncStatus.detail}"
                            },
                            color = if (beatSyncStatus.phase == BeatSyncPhase.READY) Color(0xFF80DEAA) else Secondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        StudioSlider("Detecção de kick", settings.beatSyncSensitivity, .5f..2f,
                            "${(settings.beatSyncSensitivity * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(beatSyncSensitivity = it))
                        }
                        StudioSlider("Impacto do kick", settings.beatSyncImpact, 0f..1.6f,
                            "${(settings.beatSyncImpact * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(beatSyncImpact = it))
                        }
                        StudioSlider("Ajuste de sincronia", settings.beatSyncOffsetMs.toFloat(), -250f..350f,
                            "${if (settings.beatSyncOffsetMs > 0) "+" else ""}${settings.beatSyncOffsetMs} ms") {
                            onSettingsChange(settings.copy(beatSyncOffsetMs = ((it / 5f).roundToInt() * 5).coerceIn(-250, 350)))
                        }
                        Hint("Offset positivo atrasa a imagem; negativo antecipa. A análise offline só controla o motor GPU. A visualização de barras permanece no analisador antigo nesta Alpha.")
                    }
                    2 -> {
                        StudioTitle("Efeitos", "Movimento e profundidade, sob seu controle")
                        StudioLabel("SHAKE PRO · GPU")
                        StudioSlider("Intensidade do shake", settings.shakeStrength, 0f..3f,
                            "${(settings.shakeStrength * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(shakeStrength = it))
                        }
                        ShakeMode.values().forEach { mode ->
                            StudioSwitch(mode.label, mode.subtitle, settings.shakeMode == mode) { checked ->
                                if (checked) onSettingsChange(settings.copy(shakeMode = mode))
                            }
                        }
                        Hint("Impacto e Terremoto movem a imagem inteira na GPU. O modo Clássico mantém o shake anterior. Intensidade acima de 100% pode causar tremores fortes.")
                        StudioSlider("Zoom no grave", settings.zoomStrength, 0f..1f,
                            percent(settings.zoomStrength)) {
                            onSettingsChange(settings.copy(zoomStrength = it))
                        }
                        StudioSlider("Glow", settings.glowStrength, 0f..1f,
                            percent(settings.glowStrength)) {
                            onSettingsChange(settings.copy(glowStrength = it))
                        }
                        StudioSlider("Rastro", settings.trailStrength, 0f..1f,
                            percent(settings.trailStrength)) {
                            onSettingsChange(settings.copy(trailStrength = it))
                        }
                        StudioSlider("Separação RGB", settings.chromaticStrength, 0f..1f,
                            percent(settings.chromaticStrength)) {
                            onSettingsChange(settings.copy(chromaticStrength = it))
                        }
                        StudioSlider("Flash no beat", settings.flashStrength, 0f..1f,
                            percent(settings.flashStrength)) {
                            onSettingsChange(settings.copy(flashStrength = it))
                        }
                        StudioSlider("Vinheta", settings.vignetteStrength, 0f..1f,
                            percent(settings.vignetteStrength)) {
                            onSettingsChange(settings.copy(vignetteStrength = it))
                        }
                        StudioSwitch("Partículas", "Pontos em movimento no fundo",
                            settings.particlesEnabled) {
                            onSettingsChange(settings.copy(particlesEnabled = it))
                        }
                        if (settings.particlesEnabled) {
                            StudioSlider("Quantidade", settings.particleCount.toFloat(), 0f..96f,
                                "${settings.particleCount}") {
                                onSettingsChange(settings.copy(particleCount = it.roundToInt()))
                            }
                        }
                        Hint("Glow e rastro são aproximações leves, sem desfoque gaussiano. O flash vem desligado por padrão.")
                    }
                    3 -> {
                        StudioTitle("Direção de arte", "Paletas pensadas para diferentes atmosferas")
                        SpectrumPalette.values().toList().chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { palette ->
                                    Surface(
                                        modifier = Modifier.weight(1f).clickable {
                                            onSettingsChange(settings.copy(palette = palette))
                                        },
                                        shape = RoundedCornerShape(13.dp),
                                        color = if (settings.palette == palette) Color(0xFF25203F) else Color(0xFF1B2330),
                                        border = BorderStroke(1.dp, if (settings.palette == palette) Accent else Line)
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Box(
                                                Modifier.fillMaxWidth().height(27.dp)
                                                    .clip(RoundedCornerShape(7.dp))
                                                    .background(Brush.horizontalGradient(
                                                        listOf(palette.top, palette.middle, palette.bottom)))
                                            )
                                            Spacer(Modifier.height(8.dp))
                                            Text(palette.label, color = TextColor, fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    else -> {
                        StudioTitle("Seu projeto", "Comece com uma base. Depois faça do seu jeito.")
                        StudioLabel("PRESETS")
                        StudioPreset.values().forEach { preset ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                    .clickable { onSettingsChange(preset.apply().copy(
                                        gpuPreviewEnabled = if (preset == StudioPreset.CHROME_PULSE) true else settings.gpuPreviewEnabled,
                                        showPerformanceHud = if (preset == StudioPreset.CHROME_PULSE) false else settings.showPerformanceHud,
                                        quality = settings.quality,
                                        beatSyncEnabled = settings.beatSyncEnabled,
                                        beatSyncSensitivity = settings.beatSyncSensitivity,
                                        beatSyncImpact = if (preset == StudioPreset.CHROME_PULSE) 1.35f else settings.beatSyncImpact,
                                        beatSyncOffsetMs = settings.beatSyncOffsetMs
                                    )) },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1B2330), border = BorderStroke(1.dp, Line)
                            ) {
                                Row(Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text(preset.label, color = TextColor, fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text(preset.subtitle, color = Secondary, fontSize = 11.sp)
                                    }
                                    Text("Aplicar  ›", color = Accent, fontSize = 11.sp)
                                }
                            }
                        }
                        Hint("Chrome Pulse foi inspirado no vídeo de referência: visual monocromático, metal líquido e impactos fortes. É um preset original do Eterno; não importa arquivos .viz nem reproduz o logotipo do vídeo.")
                        Spacer(Modifier.height(10.dp))
                        StudioLabel("GPU LAB — EXPERIMENTAL")
                        StudioSwitch(
                            "Motor gráfico GPU",
                            "Prévia com OpenGL ES 3.0, shaders e bloom em duas passagens. Desative para voltar ao Canvas 4.1.",
                            settings.gpuPreviewEnabled
                        ) { onSettingsChange(settings.copy(gpuPreviewEnabled = it)) }
                        StudioSwitch(
                            "Mostrar diagnóstico",
                            "FPS e tempo de desenho CPU p95 (não mede tempo da GPU).",
                            settings.showPerformanceHud
                        ) { onSettingsChange(settings.copy(showPerformanceHud = it)) }
                        Hint("O GPU Lab 5.1 recebe Kick/Bass offline quando disponível. O Canvas continua com o detector 5.0. Exportação de vídeo ainda não está disponível.")
                        Spacer(Modifier.height(14.dp))
                        StudioLabel("RENDERIZAÇÃO")
                        RenderQuality.values().forEach { option ->
                            StudioSwitch(option.label,
                                when (option) {
                                    RenderQuality.ECO -> "30 FPS · até 64 elementos · efeitos simplificados"
                                    RenderQuality.BALANCED -> "30 FPS · até 112 elementos · FX completos"
                                    RenderQuality.HIGH -> "Até 60 FPS · até 192 elementos · FX completos"
                                },
                                settings.quality == option
                            ) { checked ->
                                if (checked) onSettingsChange(settings.copy(quality = option))
                            }
                        }
                        Hint("Se o app engasgar, use Equilibrado ou Econômico. A quantidade de elementos escolhida fica salva; o limite afeta apenas a prévia no perfil selecionado.")
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                savedMessage = if (onSave()) "Visual salvo neste aparelho."
                                    else "Não foi possível salvar."
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Accent)
                        ) {
                            Text("Salvar meu visual", color = Ink, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                onSettingsChange(VisualizerSettings())
                                savedMessage = "Configurações restauradas. Salve para manter."
                            },
                            modifier = Modifier.fillMaxWidth(),
                            border = BorderStroke(1.dp, Line)
                        ) {
                            Text("Restaurar padrão", color = Secondary)
                        }
                        if (savedMessage.isNotEmpty()) {
                            Text(savedMessage, modifier = Modifier.padding(top = 8.dp),
                                color = Accent, fontSize = 11.sp)
                        }
                        Hint("Nesta versão o app guarda as configurações do visual. Ainda não armazena a música, não importa .viz e não exporta vídeo.")
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun StudioTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) Accent else Panel,
        border = BorderStroke(1.dp, if (selected) Accent else Line)
    ) {
        Text(label, modifier = Modifier.padding(horizontal = 15.dp, vertical = 11.dp),
            color = if (selected) Ink else Secondary,
            fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun StudioTitle(title: String, detail: String) {
    Text(title, color = TextColor, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(3.dp))
    Text(detail, color = Secondary, fontSize = 11.sp)
    Spacer(Modifier.height(15.dp))
}

@Composable
private fun StudioLabel(label: String) {
    Text(label, color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun ChoiceTile(
    modifier: Modifier, label: String, subtitle: String,
    selected: Boolean, onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        color = if (selected) Color(0xFF25203F) else Color(0xFF1B2330),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (selected) Accent else Line)
    ) {
        Column(Modifier.padding(horizontal = 11.dp, vertical = 12.dp)) {
            Text(label, color = TextColor, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(subtitle, color = Secondary, fontSize = 10.sp, maxLines = 2,
                lineHeight = 13.sp)
        }
    }
}

@Composable
private fun StudioSlider(
    title: String, value: Float, range: ClosedFloatingPointRange<Float>,
    number: String, onChange: (Float) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = TextColor, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(number, color = Accent, fontSize = 12.sp)
    }
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange, valueRange = range,
        modifier = Modifier.fillMaxWidth().height(38.dp),
        colors = SliderDefaults.colors(
            thumbColor = Accent, activeTrackColor = Accent,
            inactiveTrackColor = Color(0xFF374050)
        )
    )
}

@Composable
private fun StudioSwitch(
    title: String, description: String, checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextColor, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(description, color = Secondary, fontSize = 10.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Accent,
                checkedThumbColor = Ink))
    }
}

@Composable
private fun Hint(message: String) {
    Spacer(Modifier.height(11.dp))
    Text(message, color = Secondary, fontSize = 11.sp, lineHeight = 16.sp)
}

private fun percent(value: Float): String = "${(value * 100f).roundToInt()}%"

@Composable
private fun StudioPreview(
    modifier: Modifier,
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    beatSync: BeatSyncBridge
) {
    val context = LocalContext.current
    val gl3Available = remember(context) {
        val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        (manager?.deviceConfigurationInfo?.reqGlEsVersion ?: 0) >= 0x30000
    }
    if (settings.gpuPreviewEnabled && gl3Available) {
        EternoGpuPreview(levelsFlow = levelsFlow, settings = settings, beatSync = beatSync, modifier = modifier)
    } else {
        AudioVisualizer(modifier = modifier, levelsFlow = levelsFlow, settings = settings)
    }
}
