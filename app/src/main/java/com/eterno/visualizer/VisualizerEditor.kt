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
    durationMs: Long,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Boolean = { false }
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var fullscreen by remember { mutableStateOf(false) }
    var savedMessage by remember { mutableStateOf("") }
    var advancedMode by remember { mutableStateOf(false) }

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
                Text("05.3 / COMPOSE", fontSize = 10.sp, color = Secondary,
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
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioTab("Essencial", !advancedMode) { advancedMode = false }
                StudioTab("Avançado", advancedMode) { advancedMode = true }
                Spacer(Modifier.weight(1f))
                Text(if (advancedMode) "CONTROLES PRO" else "EDIÇÃO RÁPIDA",
                    color = Secondary, fontSize = 9.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                listOf("Forma", "Dinâmica", "FX", "Cores", "Camadas", "Projeto")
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
                        StudioLabel("CENAS PROCEDURAIS · GPU")
                        StudioScene.values().toList().chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { scene ->
                                    ChoiceTile(
                                        modifier = Modifier.weight(1f),
                                        label = when(scene) {
                                            StudioScene.CLASSIC -> "Original"
                                            StudioScene.CHROME_PULSE -> "Chrome Pulse"
                                            StudioScene.FLAME_REACTOR -> "Flame Reactor"
                                            StudioScene.TIDAL_FLOW -> "Tidal Flow"
                                            StudioScene.AURORA_DREAM -> "Aurora Dream"
                                            StudioScene.PRISM_ORB -> "Prism Orb"
                                        },
                                        subtitle = when(scene) {
                                            StudioScene.CLASSIC -> "Espectro clássico"
                                            StudioScene.CHROME_PULSE -> "Metal líquido"
                                            StudioScene.FLAME_REACTOR -> "Fogo orgânico"
                                            StudioScene.TIDAL_FLOW -> "Água luminosa"
                                            StudioScene.AURORA_DREAM -> "Luzes boreais"
                                            StudioScene.PRISM_ORB -> "Esfera prismática"
                                        },
                                        selected = settings.scene == scene,
                                        onClick = { onSettingsChange(settings.copy(scene = scene,
                                            gpuPreviewEnabled = if(scene != StudioScene.CLASSIC) true else settings.gpuPreviewEnabled)) }
                                    )
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        StudioLabel("ESPECTRO")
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
                        if (advancedMode) {
                            StudioSlider("Espessura", settings.thickness, .15f..1f,
                                percent(settings.thickness)) {
                                onSettingsChange(settings.copy(thickness = it))
                            }
                        }
                        if (advancedMode && settings.style != SpectrumStyle.LINEAR && settings.style != SpectrumStyle.MIRROR) {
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
                        if (advancedMode) {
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
                        if (advancedMode) {
                            StudioSlider("Filtro de falsos kicks", settings.beatSyncStrictness, 0f..1f,
                                percent(settings.beatSyncStrictness)) {
                                onSettingsChange(settings.copy(beatSyncStrictness = it))
                            }
                            Hint("Maior rigor = menos disparos falsos, mas pode ignorar kicks sutis. Offset positivo atrasa a imagem; negativo antecipa. As barras ainda usam o analisador de sessão do Android.")
                        } else Hint("Se o shake disparar sem kick, aumente o rigor no modo Avançado.")
                    }
                    2 -> {
                        StudioTitle("Efeitos", "Movimento e profundidade, sob seu controle")
                        StudioLabel("SHAKE PRO · GPU")
                        StudioSlider("Intensidade do shake", settings.shakeStrength, 0f..5f,
                            "${(settings.shakeStrength * 100).roundToInt()}%") {
                            onSettingsChange(settings.copy(shakeStrength = it))
                        }
                        ShakeMode.values().forEach { mode ->
                            StudioSwitch(mode.label, mode.subtitle, settings.shakeMode == mode) { checked ->
                                if (checked) onSettingsChange(settings.copy(shakeMode = mode))
                            }
                        }
                        if (advancedMode) {
                            StudioSlider("Frequência do shake", settings.shakeFrequency, 2f..20f,
                                "${settings.shakeFrequency.roundToInt()} Hz") {
                                onSettingsChange(settings.copy(shakeFrequency = it))
                            }
                            StudioSlider("Duração do impacto", settings.shakeDecayMs, 40f..400f,
                                "${settings.shakeDecayMs.roundToInt()} ms") {
                                onSettingsChange(settings.copy(shakeDecayMs = it))
                            }
                            StudioSlider("Giro de câmera", settings.shakeRotation, 0f..1f,
                                percent(settings.shakeRotation)) {
                                onSettingsChange(settings.copy(shakeRotation = it))
                            }
                        }
                        Hint("O novo shake reinicia sua fase em cada kick detectado. Impacto e Terremoto movem a composição inteira; o Clássico só movimenta o espectro.")
                        StudioSlider("Zoom no grave", settings.zoomStrength, 0f..1f,
                            percent(settings.zoomStrength)) {
                            onSettingsChange(settings.copy(zoomStrength = it))
                        }
                        StudioSlider("Glow", settings.glowStrength, 0f..1f,
                            percent(settings.glowStrength)) {
                            onSettingsChange(settings.copy(glowStrength = it))
                        }
                        if (advancedMode) {
                            StudioSlider("Rastro", settings.trailStrength, 0f..1f,
                                percent(settings.trailStrength)) {
                                onSettingsChange(settings.copy(trailStrength = it))
                            }
                            StudioSlider("Separação RGB", settings.chromaticStrength, 0f..1f,
                                percent(settings.chromaticStrength)) {
                                onSettingsChange(settings.copy(chromaticStrength = it))
                            }
                            StudioLabel("MATERIAIS E SIMULAÇÃO")
                            StudioSlider("Movimento do material", settings.sceneSpeed, .2f..2.5f,
                                "${(settings.sceneSpeed * 100).roundToInt()}%") {
                                onSettingsChange(settings.copy(sceneSpeed = it))
                            }
                            StudioSlider("Fluidez / deformação", settings.fluidStrength, 0f..1.5f,
                                "${(settings.fluidStrength * 100).roundToInt()}%") {
                                onSettingsChange(settings.copy(fluidStrength = it))
                            }
                        }
                        StudioSlider("Flash no beat", settings.flashStrength, 0f..1f,
                            percent(settings.flashStrength)) {
                            onSettingsChange(settings.copy(flashStrength = it))
                        }
                        if (advancedMode) {
                            StudioSlider("Vinheta", settings.vignetteStrength, 0f..1f,
                                percent(settings.vignetteStrength)) {
                                onSettingsChange(settings.copy(vignetteStrength = it))
                            }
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
                    4 -> {
                        StudioTitle("Camadas", "Cada elemento responde à música do seu jeito")
                        if (!settings.gpuPreviewEnabled) {
                            Hint("Ative o motor GPU na aba Projeto para controlar estas camadas na prévia. O Canvas continua com o visual antigo.")
                        }
                        StudioLabel("COMPOSIÇÃO 5.3 · CINCO CAMADAS")
                        LayerId.values().forEach { id ->
                            val layer = settings.composition.layer(id)
                            Column(
                                Modifier.fillMaxWidth().padding(bottom = 11.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF1A2230)).padding(12.dp)
                            ) {
                                StudioSwitch(layer.id.label, layer.id.description, layer.visible) { enabled ->
                                    onSettingsChange(settings.copy(
                                        composition = settings.composition.withLayer(layer.copy(visible = enabled))))
                                }
                                if (layer.visible && advancedMode) {
                                    StudioLabel("ÁUDIO DESTA CAMADA")
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AudioRoute.values().forEach { route ->
                                            StudioTab(route.label, layer.audioRoute == route) {
                                                onSettingsChange(settings.copy(
                                                    composition = settings.composition.withLayer(layer.copy(audioRoute = route))))
                                            }
                                        }
                                    }
                                    StudioSlider("Resposta musical", layer.reactivity, 0f..2f,
                                        "${(layer.reactivity * 100f).roundToInt()}%") {
                                        onSettingsChange(settings.copy(
                                            composition = settings.composition.withLayer(layer.copy(reactivity = it))))
                                    }
                                    StudioSlider("Opacidade", layer.opacity, 0f..1f,
                                        percent(layer.opacity)) {
                                        onSettingsChange(settings.copy(
                                            composition = settings.composition.withLayer(layer.copy(opacity = it))))
                                    }
                                }
                            }
                        }
                        Hint("Primeira etapa: camadas de renderização fixas, cada uma com visibilidade e resposta independente. Reordenar, importar imagens e keyframes chegam nas próximas etapas.")
                    }
                    else -> {
                        StudioTitle("Seu projeto", "Comece com uma base. Depois faça do seu jeito.")
                        StudioLabel("SUA IDENTIDADE")
                        StudioSwitch("Texto no centro", "Personalize o título dos templates GPU.",
                            settings.centerTextEnabled) {
                            onSettingsChange(settings.copy(centerTextEnabled = it))
                        }
                        if (settings.centerTextEnabled) {
                            OutlinedTextField(
                                value = settings.centerText,
                                onValueChange = { onSettingsChange(settings.copy(centerText = it.take(24))) },
                                label = { Text("Nome / palavra", color = Secondary, fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = TextColor,
                                    unfocusedTextColor = TextColor,
                                    focusedBorderColor = Accent,
                                    unfocusedBorderColor = Line
                                )
                            )
                            Spacer(Modifier.height(13.dp))
                        }
                        StudioLabel("PRESETS")
                        StudioPreset.values().forEach { preset ->
                            Surface(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                                    .clickable { onSettingsChange(preset.apply().copy(
                                        gpuPreviewEnabled = if (preset.apply().scene != StudioScene.CLASSIC) true else settings.gpuPreviewEnabled,
                                        showPerformanceHud = if (preset.apply().scene != StudioScene.CLASSIC) false else settings.showPerformanceHud,
                                        quality = settings.quality,
                                        beatSyncEnabled = settings.beatSyncEnabled,
                                        beatSyncImpact = if (preset == StudioPreset.CHROME_PULSE) 1.35f else settings.beatSyncImpact,
                                        beatSyncOffsetMs = settings.beatSyncOffsetMs,
                                        beatSyncSensitivity = settings.beatSyncSensitivity,
                                        beatSyncStrictness = settings.beatSyncStrictness,
                                        centerText = settings.centerText,
                                        centerTextEnabled = settings.centerTextEnabled
                                    )) },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF1B2330), border = BorderStroke(1.dp, Line)
                            ) {
                                Row(Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
                                        .background(Brush.linearGradient(listOf(
                                            preset.apply().palette.top,
                                            preset.apply().palette.middle,
                                            preset.apply().palette.bottom
                                        ))))
                                    Column(Modifier.weight(1f)) {
                                        Text(preset.label, color = TextColor, fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold)
                                        Text(preset.subtitle, color = Secondary, fontSize = 11.sp)
                                    }
                                    Text("Aplicar  ›", color = Accent, fontSize = 11.sp)
                                }
                            }
                        }
                        Hint("Templates originais com materiais gerados por shaders GPU. Inspirados na linguagem visual dos vídeos e nos conceitos dos .viz, sem copiar logos ou recursos protegidos.")
                        Spacer(Modifier.height(10.dp))
                        if (advancedMode) {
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
                        Hint("BeatSync 5.2 sincroniza barras, bass e kick offline no motor GPU. O Canvas continua com o sistema anterior. Exportação ainda não está disponível.")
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
                        }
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
                        StudioLabel("EXPORT FOUNDATION · 5.3")
                        Hint("Configuração do próximo motor de exportação. Ainda não gera MP4 — estamos preparando o relógio de quadros e o pipeline de renderização determinística.")
                        if (advancedMode) {
                            ExportSize.values().forEach { size ->
                                StudioSwitch(size.label, "${size.width} × ${size.height}",
                                    settings.exportSize == size) { checked ->
                                    if (checked) onSettingsChange(settings.copy(exportSize = size))
                                }
                            }
                            listOf(24, 30, 60).forEach { fps ->
                                StudioSwitch("$fps FPS", "Taxa de quadros desejada",
                                    settings.exportFps == fps) { checked ->
                                    if (checked) onSettingsChange(settings.copy(exportFps = fps))
                                }
                            }
                        }
                        val plan = ExportPlan(settings.exportSize, settings.exportFps,
                            durationMs.coerceIn(0L, 86_400_000L) * 1000L)
                        Text("${plan.size.width} × ${plan.size.height} • ${plan.fps} FPS • ${plan.frameCount} quadros previstos",
                            color = Accent, fontSize = 11.sp,
                            modifier = Modifier.padding(top = 8.dp))
                        Hint("5.3 etapa 1: sistema de camadas e áudio individual. MP4, keyframes, assets externos e importação .viz ainda não estão disponíveis.")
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
