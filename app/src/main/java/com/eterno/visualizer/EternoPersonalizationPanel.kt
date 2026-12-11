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
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.draw.clip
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
    beatGridUs: () -> LongArray = { LongArray(0) },
    onSeekTo: (Long) -> Unit = {},
    /** 1.24.0: safe-zone guide of the preview, shared with the Lyrics Studio. */
    safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
    onSafeZone: (SafeZones.Platform) -> Unit = {},
    previewPortrait: Boolean = false
) {
    var tab by rememberSaveable { mutableIntStateOf(PanelTab.VISUAL.ordinal) }
    val isSource = settings.scene == StudioScene.REFERENCE
    val isCrimson = settings.scene == StudioScene.CRIMSON
    val isPremium = settings.templateId.isNotBlank()
    val isFeline = settings.scene == StudioScene.FELINE || settings.scene == StudioScene.PHONK_PULSE ||
        settings.scene == StudioScene.FELINE_REBORN || settings.scene == StudioScene.CYBER_REACTOR ||
        settings.scene == StudioScene.GENERATIVE_WORLD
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
        CompositionLocalProvider(LocalKeyframeTiming provides KeyframeTiming(timeMs, songMs, onSeekTo)) {
        when (PanelTab.values()[tab]) {
            // VISUAL: base look and geometry, no camera effects.
            PanelTab.VISUAL -> if (settings.isCoverStage) {
                // Cover Stage: the cover is the palette; every control lives here.
                CoverStagePanel(settings, onSettingsChange, onPickBackground, musicName, onPickLogo,
                    safeZone = safeZone, onSafeZone = onSafeZone, portrait = previewPortrait)
            } else {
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
                PersonalizationGroup("03", "Fundo REBORN", "VHS e espelho, só no fundo", true) {
                    if (settings.scene != StudioScene.FELINE_REBORN && settings.scene != StudioScene.CYBER_REACTOR) {
                        Text("Ative Feline Reborn ou Cyber Reactor para usar estes efeitos.", color = PanelSecondary, fontSize = 12.sp)
                    } else {
                        CompactLevel("VHS no fundo", settings.rebornScan, 0f..1f) {
                            onSettingsChange(settings.copy(rebornScan = it))
                        }
                        CompactLevel("Espelho no fundo (caleidoscópio)", settings.rebornMirror, 0f..1f) {
                            onSettingsChange(settings.copy(rebornMirror = it))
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
                        if (settings.scene == StudioScene.FELINE) {
                            // P0 (0.9.9.1): how the ears move on the kick. Classic stays the default.
                            Text("Orelhas", color = PanelText, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FelineEarStyle.values().forEach { style ->
                                    com.eterno.visualizer.ui.components.EternoChip(style.label,
                                        settings.felineEarStyle == style,
                                        { onSettingsChange(settings.copy(felineEarStyle = style)) })
                                }
                            }
                            Text(settings.felineEarStyle.subtitle +
                                if (settings.felineEarStyle == FelineEarStyle.ORGANIC) ". Kick mais forte, orelha maior e mais pontuda." else ".",
                                color = PanelSecondary, fontSize = 11.sp)
                        }
                    } else {
                        CompactLevel("Resposta aos graves",settings.bassStrength,0f..1f, default = DefaultSettings.bassStrength) {
                            onSettingsChange(settings.copy(bassStrength=it))
                        }
                    }
                    // E2 (doc do cofundador): macro do modo Simples que move os impactos juntos.
                    if(!advanced){
                        CompactLevel("Intensidade dos impactos",
                            ImpactMacro.level(settings.effectStack), 0f..EffectStack.MAX_LEVEL,
                            default = 1f) {
                            onSettingsChange(settings.copy(
                                effectStack = ImpactMacro.apply(settings.effectStack, it)))
                        }
                        Text("Move tranco, zoom, RGB split e motion blur juntos — um valor só para os " +
                            "quatro. Flash e quadro de impacto continuam com a força própria; a pilha " +
                            "completa (liga/desliga, solo e cada intensidade) fica no modo Avançado." +
                            if (!ImpactMacro.isUniform(settings.effectStack))
                                " Agora os quatro estão diferentes: arrastar aqui iguala os quatro." else "",
                            color = PanelSecondary, fontSize = 11.sp)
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
                if (settings.scene == StudioScene.GENERATIVE_WORLD) {
                    PersonalizationGroup("00", "Universo Generativo · Pad XY",
                        "Escolha o motor SDF e esculpa Energia × Caos com um dedo", true) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GenerativeWorld.values().forEach { world ->
                                com.eterno.visualizer.ui.components.EternoChip(
                                    label = world.label,
                                    selected = settings.generativeWorld == world,
                                    onClick = {
                                        haptics.tick()
                                        onSettingsChange(settings.copy(generativeWorld = world))
                                    }
                                )
                            }
                        }
                        Text(settings.generativeWorld.subtitle, color = PanelSecondary, fontSize = 11.sp)
                        com.eterno.visualizer.ui.components.StudioXyPad(
                            x = settings.worldEnergy,
                            y = settings.worldChaos,
                            onChange = { energy, chaos ->
                                onSettingsChange(settings.copy(worldEnergy = energy, worldChaos = chaos))
                            }
                        )
                    }
                }
                if (isFeline) {
                    PersonalizationGroup("00", "Cinema · Phonk / EDM",
                        "Flare anamórfico, filme ACES, micro-shake de sub-grave e cinemascope", true) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CinemaMode.values().forEach { mode ->
                                com.eterno.visualizer.ui.components.EternoChip(
                                    label = mode.label,
                                    selected = settings.cinemaMode == mode,
                                    onClick = {
                                        haptics.tick()
                                        val autoFlare = if (mode != CinemaMode.OFF && settings.cinemaFlare <= 0.01f)
                                            0.80f else settings.cinemaFlare
                                        onSettingsChange(settings.copy(cinemaMode = mode, cinemaFlare = autoFlare))
                                    }
                                )
                            }
                        }
                        Text(settings.cinemaMode.subtitle, color = PanelSecondary, fontSize = 11.sp)
                        if (settings.cinemaMode != CinemaMode.OFF) {
                            CompactLevel("Flare anamórfico", settings.cinemaFlare, 0f..1.5f, default = 0.85f) {
                                onSettingsChange(settings.copy(cinemaFlare = it))
                            }
                            CompactToggle("Barras Cinemascope (2.35:1)", settings.cinemaBars) {
                                onSettingsChange(settings.copy(cinemaBars = it))
                            }
                        }
                    }
                }
                PersonalizationGroup("02", "Efeitos REBORN", "Glitch, distorção e brasas", true) {
                    if (settings.scene != StudioScene.FELINE_REBORN && settings.scene != StudioScene.CYBER_REACTOR) {
                        Text("Ative Feline Reborn ou Cyber Reactor para usar estes efeitos.", color = PanelSecondary, fontSize = 12.sp)
                    } else {
                        CompactLevel("Glitch", settings.rebornGlitch, 0f..1f) {
                            onSettingsChange(settings.copy(rebornGlitch = it))
                        }
                        CompactLevel("Distorção vítrea", settings.rebornDistortion, 0f..1f) {
                            onSettingsChange(settings.copy(rebornDistortion = it))
                        }
                        CompactLevel("Brasas", settings.rebornEmbers, 0f..1f) {
                            onSettingsChange(settings.copy(rebornEmbers = it))
                        }
                    }
                }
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
                        CompactLevel("Lente (barril)",settings.lensBarrel,0f..1f, default = 0f) {
                            onSettingsChange(settings.copy(lensBarrel=it))
                        }
                        CompactLevel("Grão de filme",settings.filmGrain,0f..1f, default = 0f) {
                            onSettingsChange(settings.copy(filmGrain=it))
                        }
                        CompactLevel("Posterizar (tons)",settings.posterize,0f..1f, default = 0f) {
                            onSettingsChange(settings.copy(posterize=it))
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
                PersonalizationGroup("03", "Logo REBORN", "Luz que varre só a logo e o nome", true) {
                    if (settings.scene != StudioScene.FELINE_REBORN && settings.scene != StudioScene.CYBER_REACTOR) {
                        Text("Ative Feline Reborn ou Cyber Reactor para usar estes efeitos.", color = PanelSecondary, fontSize = 12.sp)
                    } else {
                        CompactLevel("Luz varrendo na logo e no nome", settings.rebornSweep, 0f..1f) {
                            onSettingsChange(settings.copy(rebornSweep = it))
                        }
                    }
                }
                PersonalizationGroup("01", "Textos", "Nome, contador e nome da música", true) {
                    CompactToggle("Mostrar nome ou logo", settings.centerTextEnabled) {
                        val project = settings.composition
                        onSettingsChange(settings.copy(centerTextEnabled = it,
                            composition = project.withLayer(project.layer(LayerId.TITLE).copy(visible = it))))
                    }
                    if (settings.centerTextEnabled) {
                        CompactToggle("Mostrar texto / nome", settings.centerNameTextEnabled) {
                            onSettingsChange(settings.copy(centerNameTextEnabled = it))
                        }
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
                        if (!settings.centerNameTextEnabled)
                            Text("Texto desligado: só a imagem de logo aparece (se houver).",
                                color = PanelSecondary, fontSize = 11.sp)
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
                            // 0.9.22.0: effect on the timer (Clássico = the approved look).
                            Text("Efeito do contador", color = PanelText, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TimerFx.values().forEach { fx ->
                                    com.eterno.visualizer.ui.components.EternoChip(fx.label, settings.timerFx == fx,
                                        { onSettingsChange(settings.copy(timerFx = fx)) })
                                }
                            }
                            Text(settings.timerFx.subtitle + ".", color = PanelSecondary, fontSize = 11.sp)
                            CompactToggle("Barra de progresso da música", settings.timerProgress) {
                                onSettingsChange(settings.copy(timerProgress = it))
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
                        CompactToggle("Mostrar logo (imagem)", settings.centerLogoEnabled) {
                            onSettingsChange(settings.copy(centerLogoEnabled = it))
                        }
                        if (!settings.centerLogoEnabled && settings.centerTextEnabled)
                            Text("Logo desligada: só o nome/texto aparece.",
                                color = PanelSecondary, fontSize = 11.sp)
                        FelineImageRow("Logo 1", settings.centerLogoUri, onPickLogo) {
                            onSettingsChange(settings.copy(centerLogoUri = ""))
                        }
                        if (advanced) FelineImageRow("Logo 2", settings.profileNameImageUri, onPickNameArt) {
                            onSettingsChange(settings.copy(profileNameImageUri = ""))
                        }
                        Text("Os dois logos alternam com um corte diagonal. Sem o Logo 2, " +
                            "o nome digitado entra no lugar. Logo e texto podem ser desligados " +
                            "separadamente nos controles acima e em Textos. PNG com fundo transparente fica melhor.",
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
                        if (!isFeline) {
                            CompactToggle("Mostrar logo (imagem)", settings.centerLogoEnabled) {
                                onSettingsChange(settings.copy(centerLogoEnabled = it))
                            }
                        }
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
        }
        Text("Parâmetros avançados de cada camada e keyframes ficam em Camadas.",
            fontSize=11.sp,color=PanelSecondary,modifier=Modifier.padding(bottom=12.dp))
    }
}

@Composable
internal fun PersonalizationGroup(
    number:String,
    title:String,
    description:String,
    initiallyExpanded:Boolean=false,
    content:@Composable ColumnScope.()->Unit
){
    // Same card as the Lyrics Studio: gradient edge and numbered badge when open.
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    Surface(shape=RoundedCornerShape(20.dp),color=PanelBg,
        border=BorderStroke(1.dp, if (expanded) com.eterno.visualizer.ui.components.EternoBrush.Edge else androidx.compose.ui.graphics.SolidColor(PanelEdge)),
        modifier=Modifier.animateContentSize(androidx.compose.animation.core.tween(
            com.eterno.visualizer.ui.theme.EternoMotion.MediumMs, easing = com.eterno.visualizer.ui.theme.EternoMotion.Standard))){
        Column(Modifier.fillMaxWidth()){
            Row(Modifier.fillMaxWidth().clickable{ haptics.tick(); expanded=!expanded }.padding(14.dp),
                verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)){
                // Design 1: no "01/02" badge (groups are not a sequence).
                Column(Modifier.weight(1f)){
                    Text(title,color=PanelText,fontWeight=FontWeight.SemiBold,fontSize=15.sp)
                    Text(description,color=PanelSecondary,fontSize=11.sp)
                }
                Text(if(expanded) "−" else "+",color=if (expanded) PanelAccent else PanelSecondary,fontSize=22.sp)
            }
            if(expanded){
                Column(Modifier.fillMaxWidth().padding(start=14.dp,end=14.dp,bottom=15.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
            }
        }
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
    if (animated) ParamKeyEditor(param, settings, onSettingsChange)
}

@Composable
internal fun CompactLevel(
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
        onValueChange=change,valueRange=range,modifier=Modifier.fillMaxWidth(),colors=com.eterno.visualizer.ui.components.eternoSliderColors())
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
internal fun CompactToggle(label:String,checked:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(label,color=PanelText,fontSize=12.sp,modifier=Modifier.weight(1f))
        Switch(checked=checked,onCheckedChange=change,colors=com.eterno.visualizer.ui.components.eternoSwitchColors())
    }
}

@Composable
internal fun HexSetting(label:String,value:String,onChange:(String)->Unit){
    OutlinedTextField(value=value,onValueChange={ onChange(it.take(9)) },
        label={Text(label)},singleLine=true,modifier=Modifier.fillMaxWidth())
}

@Composable
internal fun FelineImageRow(label: String, uri: String, onPick: () -> Unit, onRemove: () -> Unit) {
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
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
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
                Column(Modifier.weight(1f).clickable { haptics.tick(); onTab(item.ordinal) }.padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Icon(item.icon, contentDescription = null,
                        tint = if (selected) PanelAccent else PanelSecondary, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(item.label, color = if (selected) PanelText else PanelSecondary,
                        fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    // Underline grows from the centre in the brand gradient.
                    val line by androidx.compose.animation.core.animateFloatAsState(if (selected) .7f else 0f,
                        androidx.compose.animation.core.spring(dampingRatio = .7f, stiffness = 500f), label = "tabLine")
                    Box(Modifier.fillMaxWidth().height(2.dp), contentAlignment = Alignment.Center) {
                        if (line > .01f) Box(Modifier.fillMaxWidth(line).height(2.dp)
                            .background(com.eterno.visualizer.ui.components.EternoBrush.Signature, RoundedCornerShape(1.dp)))
                    }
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
