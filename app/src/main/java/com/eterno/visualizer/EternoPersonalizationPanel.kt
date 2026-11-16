package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.eterno.visualizer.ui.theme.EternoColors
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val PanelBg = EternoColors.Surface
private val DefaultSettings = VisualizerSettings()
private val DefaultCrimson = CrimsonControls()
private val PanelEdge = EternoColors.Divider
private val PanelText = EternoColors.Text
private val PanelSecondary = EternoColors.Muted
private val PanelAccent = EternoColors.Accent

/**
 * One discoverable home for project-wide art customization.
 *
 * No controls are repeated in header or bottom bar. Simple mode = essentials;
 * advanced mode = an additional section in each relevant group.
 *
 * This component only edits VisualizerSettings. OpenGL and offline MP4 consume
 * the exact same persisted settings, so no decorative / disconnected sliders.
 */
@Composable
internal fun EternoPersonalizationPanel(
    settings: VisualizerSettings,
    advanced: Boolean,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onPickLogo: () -> Unit,
    onImportViz: () -> Unit,
    onPickNameArt: () -> Unit = {},
    onPickBackground: () -> Unit = {},
    musicName: String = "",
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onStyles: () -> Unit = {},
    onAdvancedChange: ((Boolean) -> Unit)? = null,
    /** Playhead, for keyframes (◆) and Tap-to-Sync. */
    timeMs: Long = 0L,
    songMs: Long = 0L,
    beatGridUs: () -> LongArray = { LongArray(0) }
) {
    var tab by rememberSaveable { mutableIntStateOf(PanelTab.VISUAL.ordinal) }
    val isSource = settings.scene == StudioScene.REFERENCE
    val isCrimson = settings.scene == StudioScene.CRIMSON
    val isPremium = settings.templateId.isNotBlank()
    val isFeline = settings.scene == StudioScene.FELINE || settings.scene == StudioScene.PHONK_PULSE
    val c = settings.crimson
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelTopBar(tab, onTab = { tab = it }, canUndo = canUndo, canRedo = canRedo,
            onUndo = onUndo, onRedo = onRedo, onStyles = onStyles)
        if (onAdvancedChange != null) {
            // Simple and Advanced are two views of the same saved settings.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(false to "Simples", true to "Avançado").forEach { (adv, label) ->
                    val on = advanced == adv
                    Surface(shape = RoundedCornerShape(10.dp),
                        color = if (on) PanelAccent else PanelBg,
                        border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                        modifier = Modifier.clickable { haptics.tick(); onAdvancedChange(adv) }) {
                        Text(label, color = if (on) EternoColors.OnAccent else PanelText,
                            fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                }
            }
        }
        if (!advanced) {
            Text("Modo Simples: o essencial para um vídeo bom. O resto está no Avançado; nada se perde ao trocar.",
                color = PanelSecondary, fontSize = 11.sp)
        }
        when (PanelTab.values()[tab]) {
            // VISUAL: base look and geometry, no camera effects.
            PanelTab.VISUAL -> {
                PersonalizationGroup("01","Cores","Uma identidade aplicada a toda a composição",true) {
                    val active=settings.artPalette()
                    Box(Modifier.fillMaxWidth().height(12.dp).background(
                        Brush.horizontalGradient(listOf(active.top,active.middle,active.bottom)),
                        RoundedCornerShape(6.dp)))
                    Text("Prontas · um toque", color = PanelText, fontSize = 12.sp)
                    val quick = StudioQuickPalettes.selected(settings)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioQuickPalettes.all.forEach { candidate ->
                            val selected = quick?.id == candidate.id
                            Surface(
                                Modifier.clickable {
                                    onSettingsChange(StudioQuickPalettes.apply(settings, candidate))
                                },
                                color = if (selected) EternoColors.Selected else PanelBg,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, if (selected) PanelAccent else PanelEdge)
                            ) {
                                Column(Modifier.padding(9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Box(Modifier.width(54.dp).height(26.dp).background(
                                        Brush.verticalGradient(listOf(
                                            StudioHex.color(candidate.top, Color.White),
                                            StudioHex.color(candidate.middle, Color.Red),
                                            StudioHex.color(candidate.bottom, Color.Black))),
                                        RoundedCornerShape(7.dp)))
                                    Text(candidate.label, color = PanelText, fontSize = 10.sp)
                                }
                            }
                        }
                    }
                    Text("Ou monte a sua:", color = PanelSecondary, fontSize = 11.sp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Paleta" to StudioColorMode.PRESET,
                            "Uma cor" to StudioColorMode.SOLID,
                            "Gradiente" to StudioColorMode.GRADIENT
                        ).forEach { (label,mode) ->
                            FilterChip(
                                selected=settings.colorMode==mode,
                                onClick={
                                    when(mode){
                                        StudioColorMode.PRESET ->
                                            onSettingsChange(settings.copy(colorMode=mode))
                                        StudioColorMode.SOLID ->
                                            onSettingsChange(settings.copy(colorMode=mode,
                                                customColorMiddle=StudioHex.encode(active.middle)))
                                        StudioColorMode.GRADIENT ->
                                            onSettingsChange(settings.copy(colorMode=mode,
                                                customColorTop=StudioHex.encode(active.top),
                                                customColorMiddle=StudioHex.encode(active.middle),
                                                customColorBottom=StudioHex.encode(active.bottom)))
                                    }
                                },
                                label={Text(label)}
                            )
                        }
                    }
                    if(settings.colorMode==StudioColorMode.PRESET){
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            SpectrumPalette.values().forEach { candidate ->
                                val selected = settings.palette==candidate
                                Surface(
                                    Modifier.clickable {
                                        onSettingsChange(settings.copy(palette=candidate))
                                    },
                                    color=if(selected) EternoColors.Selected else PanelBg,
                                    shape=RoundedCornerShape(10.dp),
                                    border=BorderStroke(1.dp,if(selected) PanelAccent else PanelEdge)
                                ){
                                    Column(Modifier.padding(9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                        Box(Modifier.width(50.dp).height(13.dp).background(
                                            Brush.horizontalGradient(listOf(candidate.top,candidate.middle,candidate.bottom)),
                                            RoundedCornerShape(5.dp)))
                                        Text(candidate.label,color=PanelText,fontSize=10.sp)
                                    }
                                }
                            }
                        }
                    }else{
                        if(settings.colorMode==StudioColorMode.GRADIENT && advanced){
                            HexSetting("Primeira cor",settings.customColorTop) {
                                onSettingsChange(settings.copy(customColorTop=it))
                            }
                        }
                        HexSetting(if(settings.colorMode==StudioColorMode.SOLID) "Cor principal"
                                   else "Cor central",settings.customColorMiddle) {
                            onSettingsChange(settings.copy(customColorMiddle=it))
                        }
                        if(settings.colorMode==StudioColorMode.GRADIENT && advanced){
                            HexSetting("Última cor",settings.customColorBottom) {
                                onSettingsChange(settings.copy(customColorBottom=it))
                            }
                        }
                        Text("As imagens, o espectro, os rastros e o contador usam esta paleta.",
                            fontSize=11.sp,color=PanelSecondary)
                    }
                }
                PersonalizationGroup("02","Forma",
                    "Tamanho, brilho e fluxo",false) {
                    if(settings.scene != StudioScene.CLASSIC){
                        AnimLevel(AnimatableParam.SIZE, settings, timeMs, onSettingsChange,
                            display = { "${(it/.39f*100f).roundToInt()}%" })
                    }
                    AnimLevel(AnimatableParam.GLOW, settings, timeMs, onSettingsChange,
                        default = DefaultSettings.glowStrength)
                    // Only in templates whose renderer uses them (docs/EDITOR_CONTROLS.md).
                    if(!isFeline){
                        CompactLevel("Movimento das ondas",settings.fluidStrength,0f..1.5f, default = DefaultSettings.fluidStrength) {
                            onSettingsChange(settings.copy(fluidStrength=it))
                        }
                    }
                    if(advanced){
                        if(!isFeline){
                            CompactLevel("Espessura",settings.thickness,.15f..1f, default = DefaultSettings.thickness) {
                                onSettingsChange(settings.copy(thickness=it))
                            }
                        }
                        CompactLevel("Velocidade",settings.sceneSpeed,.2f..2.5f, default = DefaultSettings.sceneSpeed) {
                            onSettingsChange(settings.copy(sceneSpeed=it))
                        }
                        if(isFeline){
                            CompactLevel("Movimento aleatório",c.motionLevel,0f..2f, default = DefaultCrimson.motionLevel) {
                                onSettingsChange(settings.copy(crimson=c.copy(motionLevel=it).sanitized()))
                            }
                        }
                    }
                }
                if(isSource || isCrimson){
                if(isSource || isCrimson){
                    PersonalizationGroup("02","Elementos do visual",
                        "Controle os seis anéis, os fluxos e o ambiente separadamente",true){
                        CrimsonStudioControls(settings.crimson,advanced) {
                            onSettingsChange(settings.copy(crimson=it.sanitized()))
                        }
                        Text("Os anéis usam seis camadas circulares; os fluxos externos " +
                            "são formados pelas curvas importadas do arquivo de referência.",
                            color=PanelSecondary,fontSize=11.sp)
                    }
                }
                }
            }
            // RITMO: how the visual reacts to the music and the kick.
            PanelTab.RHYTHM -> {
                PersonalizationGroup("01","Reação à música",
                    "Como o visual responde aos graves e ao kick",true) {
                    if(isFeline){
                        AnimLevel(AnimatableParam.BARS, settings, timeMs, onSettingsChange,
                            default = DefaultCrimson.ringLevel)
                        AnimLevel(AnimatableParam.KICK_PULSE, settings, timeMs, onSettingsChange,
                            default = DefaultCrimson.kickRippleLevel)
                        Text("Pulso no kick deixa todos os efeitos do kick mais fortes ou mais fracos de uma vez. " +
                            "Cada efeito tem a própria intensidade em Efeitos.", color = PanelSecondary, fontSize = 11.sp)
                    } else {
                        CompactLevel("Resposta aos graves",settings.bassStrength,0f..1f, default = DefaultSettings.bassStrength) {
                            onSettingsChange(settings.copy(bassStrength=it))
                        }
                    }
                    if(advanced){
                        CompactLevel("Força do kick detectado",settings.beatSyncImpact,0f..1.6f, default = DefaultSettings.beatSyncImpact) {
                            onSettingsChange(settings.copy(beatSyncImpact=it))
                        }
                        if(!isFeline){
                            CompactLevel("Zoom no kick",settings.zoomStrength,0f..1f, default = DefaultSettings.zoomStrength) {
                                onSettingsChange(settings.copy(zoomStrength=it))
                            }
                        }
                    }
                }
            }
            // EFEITOS: camera, atmosphere and post-processing.
            PanelTab.EFFECTS -> {
                PersonalizationGroup("01","Câmera e atmosfera",
                    "Câmera, partículas, chuva, fumaça e luz",true){
                    CompactToggle("Partículas",settings.particlesEnabled) {
                        onSettingsChange(settings.copy(particlesEnabled=it))
                    }
                    if (isFeline) {
                        // 529: camera presets (Feline / Phonk Pulse)
                        Text("Câmera", color = PanelText, fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CameraShakePreset.values().forEach { preset ->
                                val on = settings.cameraPreset == preset
                                Surface(shape = RoundedCornerShape(10.dp),
                                    color = if (on) PanelAccent else PanelBg,
                                    border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                                    modifier = Modifier.clickable { haptics.tick(); onSettingsChange(settings.copy(cameraPreset = preset)) }) {
                                    Text(preset.label, color = if (on) EternoColors.OnAccent else PanelText,
                                        fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                                }
                            }
                        }
                        Text(settings.cameraPreset.subtitle, color = PanelSecondary, fontSize = 11.sp)
                        if (settings.cameraPreset != CameraShakePreset.OFF && settings.effectStack.cameraCustomized()) {
                            Text("Personalizado: a pilha de efeitos mudou tranco, zoom, RGB split ou motion blur.",
                                color = PanelAccent, fontSize = 11.sp)
                        }
                        AnimLevel(AnimatableParam.RAIN, settings, timeMs, onSettingsChange,
                            default = DefaultCrimson.particleLevel)
                        AnimLevel(AnimatableParam.SMOKE, settings, timeMs, onSettingsChange,
                            default = DefaultCrimson.atmosphereLevel)
                    }
                    if (isFeline && advanced) {
                        // 534: spark bursts on the kick
                        Text("Faíscas no kick", color = PanelText, fontSize = 13.sp)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SparkEmitter.values().forEach { emitter ->
                                val on = settings.sparkEmitter == emitter
                                Surface(shape = RoundedCornerShape(10.dp),
                                    color = if (on) PanelAccent else PanelBg,
                                    border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                                    modifier = Modifier.clickable { haptics.tick(); onSettingsChange(settings.copy(sparkEmitter = emitter)) }) {
                                    Text(emitter.label, color = if (on) EternoColors.OnAccent else PanelText,
                                        fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                                }
                            }
                        }
                        Text(settings.sparkEmitter.subtitle, color = PanelSecondary, fontSize = 11.sp)
                        if (settings.sparkEmitter != SparkEmitter.OFF) {
                            CompactLevel("Quantidade de faíscas", settings.sparkDensity, 0f..2f, default = DefaultSettings.sparkDensity) { v ->
                                onSettingsChange(settings.copy(sparkDensity = v))
                            }
                        }
                        // 526: flash on the beat, with a one-time photosensitivity warning
                        val context = androidx.compose.ui.platform.LocalContext.current
                        val prefs = remember(context) {
                            context.getSharedPreferences("eterno_creative_editor_ui_v1", android.content.Context.MODE_PRIVATE)
                        }
                        var pendingFlash by remember { mutableStateOf(0f) }
                        var pendingImpact by remember { mutableStateOf(false) }
                        CompactLevel("Flash no beat", settings.beatFlash, 0f..1f, default = DefaultSettings.beatFlash) { v ->
                            if (v > 0f && settings.beatFlash <= 0f && !prefs.getBoolean("flashWarningAccepted", false))
                                pendingFlash = v
                            else onSettingsChange(settings.copy(beatFlash = v))
                        }
                        Text("Só kicks médios/fortes, no máximo 3 por segundo, nunca branco total.",
                            color = PanelSecondary, fontSize = 11.sp)
                        CompactToggle("Quadro de impacto", settings.impactFrames) { on ->
                            if (on && !prefs.getBoolean("flashWarningAccepted", false)) pendingImpact = true
                            else onSettingsChange(settings.copy(impactFrames = on))
                        }
                        Text("Nos kicks mais fortes, 2 quadros invertidos e de alto contraste; no máximo 1 a cada 1,5 s.",
                            color = PanelSecondary, fontSize = 11.sp)
                        if (pendingFlash > 0f || pendingImpact) {
                            AlertDialog(
                                onDismissRequest = { pendingFlash = 0f; pendingImpact = false },
                                title = { Text("Aviso de fotossensibilidade") },
                                text = { Text("O flash no beat e o quadro de impacto produzem luz piscando. Pode causar desconforto e, " +
                                    "em pessoas com epilepsia fotossensível, crises. O app limita a 3 flashes " +
                                    "por segundo e a intensidade máxima, mas use com cuidado e avise quem for assistir.") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        prefs.edit().putBoolean("flashWarningAccepted", true).apply()
                                        onSettingsChange(if (pendingImpact) settings.copy(impactFrames = true)
                                            else settings.copy(beatFlash = pendingFlash))
                                        pendingFlash = 0f; pendingImpact = false
                                    }) { Text("Entendi, ativar") }
                                },
                                dismissButton = { TextButton(onClick = { pendingFlash = 0f; pendingImpact = false }) { Text("Cancelar") } })
                        }
                    }
                    if(advanced){
                        CompactLevel("Movimento da câmera",settings.shakeStrength,0f..3f, default = DefaultSettings.shakeStrength) {
                            onSettingsChange(settings.copy(shakeStrength=it))
                        }
                        CompactLevel("Vinheta",settings.vignetteStrength,0f..1f, default = DefaultSettings.vignetteStrength) {
                            onSettingsChange(settings.copy(vignetteStrength=it))
                        }
                        CompactLevel("Flash da câmera",settings.flashStrength,0f..1f, default = DefaultSettings.flashStrength) {
                            onSettingsChange(settings.copy(flashStrength=it))
                        }
                    }
                }
                if (isFeline && advanced) {
                    // 540: effect stack — on/off, solo and amount per effect
                    // 540: effect stack — on/off, solo and amount per effect
                    PersonalizationGroup("04", "Pilha de efeitos",
                        "Liga, desliga, solo e intensidade de cada efeito", false) {
                        val stack = settings.effectStack
                        if (stack.solo != null) {
                            Text("Solo: só \"${stack.solo.label}\" aparece. Toque em Solo de novo para voltar.",
                                color = PanelAccent, fontSize = 11.sp)
                        }
                        StackEffect.values().forEach { e ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(e.label, color = PanelText, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                val soloOn = stack.solo == e
                                Surface(shape = RoundedCornerShape(8.dp),
                                    color = if (soloOn) PanelAccent else PanelBg,
                                    border = BorderStroke(1.dp, if (soloOn) PanelAccent else PanelEdge),
                                    modifier = Modifier.clickable {
                                        onSettingsChange(settings.copy(effectStack = stack.toggleSolo(e)))
                                    }) {
                                    Text("Solo", color = if (soloOn) EternoColors.OnAccent else PanelText,
                                        fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                                Switch(checked = e !in stack.muted, onCheckedChange = { on ->
                                    onSettingsChange(settings.copy(effectStack = stack.withMuted(e, !on)))
                                })
                            }
                            if (e !in stack.muted) when (e) {
                                // One value, two places: these rows edit the effect's own setting.
                                StackEffect.SPARKS -> if (settings.sparkEmitter == SparkEmitter.OFF)
                                    Text("Escolha Disco ou Base em Faíscas no kick para usar.",
                                        color = PanelSecondary, fontSize = 11.sp)
                                    else CompactLevel("Quantidade", settings.sparkDensity, 0f..2f,
                                        default = DefaultSettings.sparkDensity) { v ->
                                        onSettingsChange(settings.copy(sparkDensity = v))
                                    }
                                StackEffect.FLASH -> if (settings.beatFlash <= 0f)
                                    Text("Ative o Flash no beat em Câmera e atmosfera para usar.",
                                        color = PanelSecondary, fontSize = 11.sp)
                                    else CompactLevel("Intensidade", settings.beatFlash, .05f..1f) { v ->
                                        onSettingsChange(settings.copy(beatFlash = v))
                                    }
                                StackEffect.IMPACT -> if (!settings.impactFrames)
                                    Text("Ligue o Quadro de impacto em Câmera e atmosfera para usar.",
                                        color = PanelSecondary, fontSize = 11.sp)
                                    else CompactLevel("Força", stack.level(e), 0f..e.maxLevel, default = 1f) { v ->
                                        onSettingsChange(settings.copy(effectStack = stack.withLevel(e, v)))
                                    }
                                else -> Automation.forStack(e)?.let { param ->
                                    AnimLevel(param, settings, timeMs, onSettingsChange, default = 1f)
                                } ?: CompactLevel("Intensidade", stack.level(e), 0f..e.maxLevel, default = 1f) { v ->
                                    onSettingsChange(settings.copy(effectStack = stack.withLevel(e, v)))
                                }
                            }
                        }
                        Text("Desligar aqui guarda o valor; ligar de novo volta ao mesmo ponto. " +
                            "Faíscas e flash usam o mesmo valor daqui e de Câmera e atmosfera.",
                            color = PanelSecondary, fontSize = 11.sp)
                    }
                }
            }
            // CONTEÚDO: what appears inside the composition.
            PanelTab.CONTENT -> {
                LyricsGroup(settings, timeMs, songMs, beatGridUs, onSettingsChange)
                PersonalizationGroup("01", "Textos", "Nome, contador e nome da música", true) {
                    CompactToggle("Mostrar nome ou logo", settings.centerTextEnabled) {
                        val project = settings.composition
                        onSettingsChange(settings.copy(centerTextEnabled = it,
                            composition = project.withLayer(project.layer(LayerId.TITLE).copy(visible = it))))
                    }
                    if (settings.centerTextEnabled) {
                        OutlinedTextField(
                            value = settings.centerText,
                            onValueChange = {
                                onSettingsChange(settings.copy(centerText = it.take(24),
                                    profileNameImageUri = if (it != settings.centerText) "" else
                                        settings.profileNameImageUri))
                            },
                            label = { Text("Nome artístico / texto") },
                            singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (isSource || isCrimson || isPremium || isFeline) {
                        CompactToggle("Contador de tempo",settings.showTimecode) {
                            onSettingsChange(settings.copy(showTimecode = it))
                        }
                        if (settings.showTimecode) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TimerStyle.values().forEach { style ->
                                    FilterChip(selected = settings.timerStyle == style,
                                        onClick = { onSettingsChange(settings.copy(timerStyle = style)) },
                                        label = { Text(style.label, fontSize = 11.sp) })
                                }
                            }
                        }
                    }
                    CompactToggle("Nome da música na tela", settings.songCardEnabled) { on ->
                        val fromFile = musicName.substringBeforeLast('.').trim()
                        onSettingsChange(if (on && settings.songTitle.isBlank() && settings.songArtist.isBlank())
                            settings.copy(songCardEnabled = true, songTitle = fromFile.take(40))
                        else settings.copy(songCardEnabled = on))
                    }
                    if (settings.songCardEnabled) {
                        OutlinedTextField(value = settings.songTitle,
                            onValueChange = { onSettingsChange(settings.copy(songTitle = it.take(40))) },
                            label = { Text("Música") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = settings.songArtist,
                            onValueChange = { onSettingsChange(settings.copy(songArtist = it.take(40))) },
                            label = { Text("Artista") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SongCardMode.values().forEach { mode ->
                                FilterChip(selected = settings.songCardMode == mode,
                                    onClick = { onSettingsChange(settings.copy(songCardMode = mode)) },
                                    label = { Text(mode.label, fontSize = 11.sp) })
                            }
                        }
                        Text("Aparece no topo com uma entrada suave e some sozinho. " +
                            "No final, volta para fechar o vídeo se você escolher \"Entrada e final\".",
                            color = PanelSecondary, fontSize = 11.sp)
                    }
                }
                PersonalizationGroup("01", "Imagens", "Logos, fundo e alternância", true) {
                    if (!(isSource || isCrimson || isPremium || isFeline)) {
                        Text("Este template não usa imagens. Escolha o Feline ou o Phonk Pulse " +
                            "para usar logos e imagem de fundo.", color = PanelSecondary, fontSize = 12.sp)
                    }
                    if (isSource) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onImportViz,
                                colors = ButtonDefaults.buttonColors(containerColor = EternoColors.Selected)
                            ) { Text("Importar artes .viz", color = PanelText, fontSize = 12.sp) }
                        }
                        Text("Use o .viz original para carregar as duas artes e alterná-las. " +
                            "A importação é local; não modifica o arquivo original.",
                            color = PanelSecondary, fontSize = 11.sp)
                    }
                    if (isFeline) {
                        FelineImageRow("Logo 1", settings.centerLogoUri, onPickLogo) {
                            onSettingsChange(settings.copy(centerLogoUri = ""))
                        }
                        if (advanced) FelineImageRow("Logo 2", settings.profileNameImageUri, onPickNameArt) {
                            onSettingsChange(settings.copy(profileNameImageUri = ""))
                        }
                        Text("Os dois logos alternam com um corte diagonal. Sem o Logo 2, " +
                            "o nome digitado abaixo entra no lugar. PNG com fundo transparente fica melhor.",
                            color = PanelSecondary, fontSize = 11.sp)
                        FelineImageRow("Imagem de fundo", settings.backgroundImageUri, onPickBackground) {
                            onSettingsChange(settings.copy(backgroundImageUri = ""))
                        }
                        if (settings.backgroundImageUri.isNotBlank() && advanced) {
                            Text("Formato do fundo", color = PanelText, fontSize = 13.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(false to "Imagem inteira", true to "Espelhada").forEach { (mirror, label) ->
                                    val on = settings.backgroundMirrored == mirror
                                    Surface(shape = RoundedCornerShape(10.dp),
                                        color = if (on) PanelAccent else PanelBg,
                                        border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                                        modifier = Modifier.clickable { onSettingsChange(settings.copy(backgroundMirrored = mirror)) }) {
                                        Text(label, color = if (on) EternoColors.OnAccent else PanelText,
                                            fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                                    }
                                }
                            }
                        }
                    }
                    if (isSource || isCrimson || isPremium) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onPickLogo) {
                                Text(if (settings.centerLogoUri.isEmpty()) "Escolher imagem" else "Trocar imagem",
                                    fontSize = 12.sp)
                            }
                            if (settings.centerLogoUri.isNotEmpty()) {
                                TextButton(onClick = {
                                    onSettingsChange(settings.copy(centerLogoUri = ""))
                                }) { Text("Remover",fontSize=12.sp) }
                            }
                        }
                        if (settings.profileNameImageUri.isNotBlank() && isSource) {
                            Text("Arte original do nome carregada do .viz", fontSize = 11.sp,
                                color = EternoColors.Success)
                            TextButton(onClick = {
                                onSettingsChange(settings.copy(profileNameImageUri = ""))
                            }) { Text("Voltar ao texto editável",fontSize=12.sp) }
                        }
                    }
                    if (isFeline && advanced) {
                        CompactLevel("Tamanho do Logo 1",c.logoScale,.4f..1.7f, default = DefaultCrimson.logoScale) {
                            onSettingsChange(settings.copy(crimson=c.copy(logoScale=it).sanitized()))
                        }
                        CompactLevel("Tamanho do Logo 2 / nome",c.secondLogoScale,.4f..1.7f, default = DefaultCrimson.secondLogoScale) {
                            onSettingsChange(settings.copy(crimson=c.copy(secondLogoScale=it).sanitized()))
                        }
                    }
                    if ((isSource || isCrimson || isPremium || isFeline) && advanced) {
                        CompactLevel("Troca entre logo e nome",settings.logoPeriodSeconds,2f..20f,
                            "${settings.logoPeriodSeconds.roundToInt()} s") {
                            onSettingsChange(settings.copy(logoPeriodSeconds = it))
                        }
                        if (isPremium) {
                            Text(stringResource(R.string.studio_transition_mode),
                                color=PanelText,fontSize=12.sp)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                StudioTransitionKind.values().forEach { mode ->
                                    FilterChip(selected=settings.templateTransition==mode,
                                        onClick={onSettingsChange(settings.copy(templateTransition=mode))},
                                        label={Text(mode.label,fontSize=10.sp)})
                                }
                            }
                            CompactLevel(stringResource(R.string.studio_transition_duration),
                                settings.templateTransitionDurationMs.toFloat(),200f..2500f,
                                "${settings.templateTransitionDurationMs} ms") {
                                onSettingsChange(settings.copy(templateTransitionDurationMs=it.toInt()))
                            }
                            Text(stringResource(R.string.studio_transition_easing),
                                color=PanelText,fontSize=12.sp)
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                StudioTransitionEasing.values().forEach { easing ->
                                    FilterChip(selected=settings.templateTransitionEasing==easing,
                                        onClick={onSettingsChange(settings.copy(templateTransitionEasing=easing))},
                                        label={Text(easing.label,fontSize=10.sp)})
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("Parâmetros avançados de cada camada e keyframes ficam em Camadas.",
            fontSize=11.sp,color=PanelSecondary,modifier=Modifier.padding(bottom=12.dp))
    }
}

@Composable
private fun PersonalizationGroup(
    number:String,
    title:String,
    description:String,
    initiallyExpanded:Boolean=false,
    content:@Composable ColumnScope.()->Unit
){
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Surface(shape=RoundedCornerShape(16.dp),color=PanelBg,
        border=BorderStroke(1.dp,PanelEdge)){
        Column(Modifier.fillMaxWidth()){
            Row(Modifier.fillMaxWidth().clickable{expanded=!expanded}.padding(14.dp),
                verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Text(number,color=PanelAccent,fontSize=12.sp,fontWeight=FontWeight.Bold)
                Column(Modifier.weight(1f)){
                    Text(title,color=PanelText,fontWeight=FontWeight.SemiBold,fontSize=15.sp)
                    Text(description,color=PanelSecondary,fontSize=11.sp)
                }
                Text(if(expanded) "−" else "+",color=PanelSecondary,fontSize=22.sp)
            }
            if(expanded){
                Column(Modifier.fillMaxWidth().padding(start=14.dp,end=14.dp,bottom=15.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
            }
        }
    }
}

/** Lyrics Studio etapa 1: paste/import, Tap-to-Sync, 10 effects, safe-zone position. */
@Composable
private fun LyricsGroup(settings: VisualizerSettings, timeMs: Long, songMs: Long, beatGridUs: () -> LongArray,
                        onSettingsChange: (VisualizerSettings) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val track = settings.lyrics
    fun set(t: LyricsTrack) = onSettingsChange(settings.copy(lyrics = t.sanitized()))
    var pasting by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var lastMarked by remember { mutableStateOf(-1) }
    val importer = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().take(200_000).toByteArray().decodeToString() }
            }.getOrNull()
            if (text != null) {
                val lines = LyricsParser.parse(text, songMs)
                if (lines.isNotEmpty()) set(track.copy(enabled = true, lines = lines))
                else android.widget.Toast.makeText(context, "Nenhuma linha encontrada no arquivo.", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    PersonalizationGroup("L", "Letra da música", "Colar ou importar, sincronizar tocando e animar", track.lines.isNotEmpty()) {
        if (track.lines.isNotEmpty()) CompactToggle("Mostrar letra no vídeo", track.enabled) { set(track.copy(enabled = it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pasteText = ""; pasting = true }) { Text("Colar letra", fontSize = 12.sp) }
            OutlinedButton(onClick = { importer.launch(arrayOf("text/*", "application/octet-stream")) }) {
                Text("Importar .lrc/.srt/.txt", fontSize = 12.sp)
            }
        }
        if (track.lines.isEmpty()) {
            Text("Cole a letra (texto simples ou LRC com tempos). Sem tempos, você sincroniza tocando MARCAR no ritmo.",
                color = PanelSecondary, fontSize = 11.sp)
        } else {
            Text("${track.lines.size} linhas · ${track.timedCount} sincronizadas", color = PanelSecondary, fontSize = 11.sp)
            val next = LyricsParser.nextToMark(track.lines)
            if (next < track.lines.size) {
                // Tap-to-Sync (item 514): play the song and tap when each line starts.
                Text("Próxima linha: “" + track.lines[next].text + "”", color = PanelText, fontSize = 13.sp,
                    maxLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        val at = if (track.snapToBeat) LyricsParser.snap(timeMs, beatGridUs()) else timeMs
                        set(track.copy(lines = LyricsParser.mark(track.lines, next, at, songMs)))
                        lastMarked = next
                    }, colors = ButtonDefaults.buttonColors(containerColor = PanelAccent),
                        modifier = Modifier.height(52.dp)) {
                        Text("MARCAR", color = EternoColors.OnAccent, fontWeight = FontWeight.Bold)
                    }
                    if (lastMarked >= 0) TextButton(onClick = {
                        set(track.copy(lines = LyricsParser.unmark(track.lines, lastMarked)))
                        lastMarked = (lastMarked - 1).coerceAtLeast(-1)
                    }) { Text("Desfazer", color = PanelSecondary, fontSize = 12.sp) }
                }
                Text("Dê play e toque MARCAR quando cada linha começar.", color = PanelSecondary, fontSize = 11.sp)
                CompactToggle("Encaixar na batida", track.snapToBeat) { set(track.copy(snapToBeat = it)) }
            } else {
                TextButton(onClick = {
                    set(track.copy(lines = track.lines.map { it.copy(startMs = -1, endMs = -1) })); lastMarked = -1
                }) { Text("Sincronizar de novo", color = PanelSecondary, fontSize = 12.sp) }
            }
            Text("Efeito", color = PanelText, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricEffect.values().forEach { e ->
                    val on = track.effect == e
                    Surface(shape = RoundedCornerShape(10.dp), color = if (on) PanelAccent else PanelBg,
                        border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                        modifier = Modifier.clickable { set(track.copy(effect = e)) }) {
                        Text(e.label, color = if (on) EternoColors.OnAccent else PanelText, fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
            Text("Posição", color = PanelText, fontSize = 13.sp)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricPosition.values().forEach { pos ->
                    val on = track.position == pos
                    Surface(shape = RoundedCornerShape(10.dp), color = if (on) PanelAccent else PanelBg,
                        border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                        modifier = Modifier.clickable { set(track.copy(position = pos)) }) {
                        Text(pos.label, color = if (on) EternoColors.OnAccent else PanelText, fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                    }
                }
            }
            CompactLevel("Tamanho do texto", track.size, .6f..1.6f, default = 1f) { set(track.copy(size = it)) }
            if (track.timedCount > 0) {
                // Fine edit per line: nudge the start ±0.1 s (the playing line is highlighted).
                var showLines by remember { mutableStateOf(false) }
                TextButton(onClick = { showLines = !showLines }) {
                    Text(if (showLines) "Ocultar linhas" else "Ajustar linhas (${track.timedCount})", color = PanelAccent, fontSize = 12.sp)
                }
                if (showLines) {
                    val playing = LyricsAnimator.active(track.lines, timeMs)
                    track.lines.forEachIndexed { i, l ->
                        if (!l.timed) return@forEachIndexed
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(StudioTransportLogic.clock(l.startMs) + "." + ((l.startMs % 1000) / 100),
                                color = PanelSecondary, fontSize = 11.sp, modifier = Modifier.width(52.dp))
                            Text(l.text, color = if (l == playing) PanelAccent else PanelText, fontSize = 12.sp,
                                maxLines = 1, modifier = Modifier.weight(1f))
                            TextButton(onClick = { set(track.copy(lines = LyricsParser.nudge(track.lines, i, -100))) },
                                contentPadding = PaddingValues(horizontal = 6.dp)) { Text("−0,1", fontSize = 11.sp, color = PanelText) }
                            TextButton(onClick = { set(track.copy(lines = LyricsParser.nudge(track.lines, i, 100))) },
                                contentPadding = PaddingValues(horizontal = 6.dp)) { Text("+0,1", fontSize = 11.sp, color = PanelText) }
                        }
                    }
                }
            }
            TextButton(onClick = { set(LyricsTrack()); lastMarked = -1 }) {
                Text("Remover letra", color = EternoColors.Error, fontSize = 12.sp)
            }
        }
    }
    if (pasting) {
        AlertDialog(onDismissRequest = { pasting = false }, title = { Text("Colar letra") },
            text = {
                OutlinedTextField(value = pasteText, onValueChange = { pasteText = it.take(40_000) },
                    placeholder = { Text("Uma linha por frase. LRC com [00:12.50] também funciona.") },
                    modifier = Modifier.fillMaxWidth().height(260.dp))
            },
            confirmButton = { TextButton(onClick = {
                val lines = LyricsParser.parse(pasteText, songMs)
                if (lines.isNotEmpty()) { set(track.copy(enabled = true, lines = lines)); lastMarked = -1 }
                pasting = false
            }) { Text("Usar") } },
            dismissButton = { TextButton(onClick = { pasting = false }) { Text("Cancelar") } })
    }
}

/**
 * Etapa 1: a slider that can be animated. ◆ adds/removes a keyframe at the
 * playhead; with keyframes, moving the slider writes the key at the playhead.
 */
@Composable
private fun AnimLevel(
    param: AnimatableParam, settings: VisualizerSettings, timeMs: Long,
    onSettingsChange: (VisualizerSettings) -> Unit,
    display: ((Float) -> String)? = null, default: Float? = null,
) {
    val keys = settings.automation[param.id].orEmpty()
    val animated = keys.isNotEmpty()
    val value = if (animated) Automation.valueAt(keys, timeMs) ?: param.read(settings) else param.read(settings)
    val here = Automation.keyNear(keys, timeMs)
    fun withKeys(k: List<ParamKey>) = settings.copy(automation =
        if (k.isEmpty()) settings.automation - param.id else settings.automation + (param.id to k))
    CompactLevel(param.label + if (animated) " · animado" else "", value, param.min..param.max,
        display?.invoke(value) ?: "${(value*100f).roundToInt()}%",
        default = if (animated) null else default,
        trailing = {
            Text(if (here != null) "◆" else "◇", color = if (here != null || animated) PanelAccent else PanelSecondary,
                fontSize = 18.sp, modifier = Modifier
                    .clickable {
                        onSettingsChange(withKeys(if (here != null) Automation.removeKey(keys, timeMs)
                            else Automation.setKey(keys, timeMs, value)))
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .semantics { contentDescription = if (here != null) "Remover keyframe" else "Adicionar keyframe aqui" })
        }) { v ->
        onSettingsChange(if (animated) withKeys(Automation.setKey(keys, timeMs, v)) else param.write(settings, v))
    }
    if (here != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Curva até o próximo:", color = PanelSecondary, fontSize = 11.sp)
            KeyEase.values().forEach { e ->
                val on = here.ease == e
                Surface(shape = RoundedCornerShape(8.dp), color = if (on) EternoColors.Selected else PanelBg,
                    border = BorderStroke(1.dp, if (on) PanelAccent else PanelEdge),
                    modifier = Modifier.clickable {
                        onSettingsChange(withKeys(Automation.setKey(keys, here.timeMs, here.value, e)))
                    }) {
                    Text(e.label, color = if (on) PanelAccent else PanelText, fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun CompactLevel(
    label:String,value:Float,range:ClosedFloatingPointRange<Float>,
    display:String="${(value*100f).roundToInt()}%",
    default:Float?=null,
    trailing:(@Composable ()->Unit)?=null,
    change:(Float)->Unit
){
    // Phase 3 (review): tap the value to type it; double-tap the name or ↺ restores the default.
    var typing by remember { mutableStateOf(false) }
    val percent = display.endsWith("%")
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),
        verticalAlignment=Alignment.CenterVertically){
        Text(label,color=PanelText,fontSize=12.sp,modifier=Modifier.weight(1f).then(
            if (default != null) Modifier.pointerInput(default) {
                detectTapGestures(onDoubleTap = { change(default) }) } else Modifier))
        if (default != null && kotlin.math.abs(value - default) > 1e-3f) {
            Text("↺",color=PanelAccent,fontSize=14.sp,modifier=Modifier
                .clickable { change(default) }.padding(horizontal = 6.dp)
                .semantics { contentDescription = "Restaurar padrão de " + label })
        }
        Text(display,color=PanelAccent,fontSize=11.sp,modifier=Modifier
            .clickable { typing = true }.padding(horizontal = 6.dp, vertical = 4.dp)
            .semantics { contentDescription = "Digitar valor de " + label })
        trailing?.invoke()
    }
    Slider(value=value.coerceIn(range.start,range.endInclusive),
        onValueChange=change,valueRange=range,modifier=Modifier.fillMaxWidth())
    if (typing) {
        var text by remember { mutableStateOf(
            if (percent) (value * 100f).roundToInt().toString() else "%.2f".format(value)) }
        AlertDialog(onDismissRequest = { typing = false }, title = { Text(label) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it.take(8) },
                singleLine = true, suffix = { if (percent) Text("%") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)) },
            confirmButton = { TextButton(onClick = {
                CompactLevelInput.parse(text, percent, range)?.let(change); typing = false
            }) { Text("Aplicar") } },
            dismissButton = { TextButton(onClick = { typing = false }) { Text("Cancelar") } })
    }
}

@Composable
private fun CompactToggle(label:String,checked:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,color=PanelText,fontSize=12.sp,modifier=Modifier.weight(1f))
        Switch(checked=checked,onCheckedChange=change)
    }
}

@Composable
private fun HexSetting(label:String,value:String,onChange:(String)->Unit){
    OutlinedTextField(value=value,onValueChange={ onChange(it.take(9)) },
        label={Text(label)},singleLine=true,modifier=Modifier.fillMaxWidth())
}

@Composable
private fun FelineImageRow(label: String, uri: String, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(label, color = PanelText, fontSize = 13.sp)
            Text(if (uri.isBlank()) "Nenhuma imagem" else "Imagem escolhida",
                color = if (uri.isBlank()) PanelSecondary else EternoColors.Success, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onPick) {
            Text(if (uri.isBlank()) "Escolher" else "Trocar", fontSize = 12.sp)
        }
        if (uri.isNotBlank()) TextButton(onClick = onRemove) { Text("Remover", fontSize = 12.sp) }
    }
}

internal enum class PanelTab(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    VISUAL("Visual", com.eterno.visualizer.ui.theme.EternoIcons.Visual),
    RHYTHM("Ritmo", com.eterno.visualizer.ui.theme.EternoIcons.Rhythm),
    EFFECTS("Efeitos", com.eterno.visualizer.ui.theme.EternoIcons.Effects),
    CONTENT("Conteúdo", com.eterno.visualizer.ui.theme.EternoIcons.Content)
}

@Composable
private fun PanelTopBar(
    tab: Int, onTab: (Int) -> Unit,
    canUndo: Boolean, canRedo: Boolean,
    onUndo: () -> Unit, onRedo: () -> Unit, onStyles: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Personalizar", color = PanelText, fontSize = 23.sp,
                fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconTextButton(com.eterno.visualizer.ui.theme.EternoIcons.Undo, "Desfazer", canUndo, onUndo)
            IconTextButton(com.eterno.visualizer.ui.theme.EternoIcons.Redo, "Refazer", canRedo, onRedo)
            Spacer(Modifier.width(4.dp))
            OutlinedButton(onClick = onStyles, contentPadding = PaddingValues(horizontal = 12.dp),
                border = BorderStroke(1.dp, EternoColors.Border)) {
                androidx.compose.material3.Icon(com.eterno.visualizer.ui.theme.EternoIcons.Styles, contentDescription = null,
                    tint = PanelAccent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Estilos", color = PanelText, fontSize = 12.sp)
            }
        }
        // Redesign: icon + label tabs with an underline, like a pro tool (no filled pills).
        Row(Modifier.fillMaxWidth()) {
            PanelTab.values().forEach { item ->
                val selected = item.ordinal == tab
                Column(Modifier.weight(1f).clickable { onTab(item.ordinal) }.padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Icon(item.icon, contentDescription = null,
                        tint = if (selected) PanelAccent else PanelSecondary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(item.label, color = if (selected) PanelText else PanelSecondary,
                        fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(.7f).height(2.dp)
                        .background(if (selected) PanelAccent else Color.Transparent, RoundedCornerShape(1.dp)))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(EternoColors.Divider))
    }
}

@Composable
private fun IconTextButton(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String,
                           enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(enabled = enabled, onClickLabel = description, onClick = onClick),
        contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(icon, contentDescription = description,
            tint = if (enabled) PanelText else PanelSecondary.copy(alpha = .35f), modifier = Modifier.size(22.dp))
    }
}
