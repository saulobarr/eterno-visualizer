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

/**
 * Block 62 (1.62.0-editor-fix): the Personalizar tabs in their own file/class,
 * for the same reason as VisualizerEditorTabs.kt - the old editor method was
 * rejected by the Android verifier at class-load time (VerifyError) and both
 * studios closed instantly. This panel had the same shape (22 parameters, two
 * Long, ~740 lines), so its signature now takes one holder and each tab is a
 * small composable here. UI and behaviour are unchanged.
 */
internal class PersonalizationPanelArgs(
    val settings: VisualizerSettings,
    val advanced: Boolean,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val onPickLogo: () -> Unit,
    val onImportViz: () -> Unit,
    val onPickNameArt: () -> Unit = {},
    val onPickBackground: () -> Unit = {},
    val musicName: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val onUndo: () -> Unit = {},
    val onRedo: () -> Unit = {},
    val onStyles: () -> Unit = {},
    val onAdvancedChange: ((Boolean) -> Unit)? = null,
    /** Playhead, for keyframes and Tap-to-Sync. */
    val timeMs: Long = 0L,
    val songMs: Long = 0L,
    val beatGridUs: () -> LongArray = { LongArray(0) },
    val onSeekTo: (Long) -> Unit = {},
    /** Safe-zone guide of the preview, shared with the Lyrics Studio. */
    val safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
    val onSafeZone: (SafeZones.Platform) -> Unit = {},
    val previewPortrait: Boolean = false
)

internal class PersonalizationTabContext(
    val args: PersonalizationPanelArgs,
    val crimson: CrimsonControls,
    val isSource: Boolean,
    val isCrimson: Boolean,
    val isPremium: Boolean,
    val isFeline: Boolean,
    val haptics: com.eterno.visualizer.ui.theme.EternoHapticsHandle
)

@Composable
internal fun PersonalizationVisualTab(ctx: PersonalizationTabContext) {
    val timeMs = ctx.args.timeMs
    val settings = ctx.args.settings
    val advanced = ctx.args.advanced
    val onSettingsChange = ctx.args.onSettingsChange
    val onPickLogo = ctx.args.onPickLogo
    val onPickBackground = ctx.args.onPickBackground
    val musicName = ctx.args.musicName
    val safeZone = ctx.args.safeZone
    val onSafeZone = ctx.args.onSafeZone
    val previewPortrait = ctx.args.previewPortrait
    val c = ctx.crimson
    val isSource = ctx.isSource
    val isCrimson = ctx.isCrimson
    val isFeline = ctx.isFeline
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
// 1.75.0: whole-template size/position first, in Simple and
// Advanced, whatever the template. 1.76.0: collapsible like the
// other sections, born open, memory per template family/scene.
TemplateFrameGroup(settings, onSettingsChange)
if (settings.isParedao) {
    // Paredão de Som: série, centro, empurrão, luz e abertura — só aqui.
    PersonalizationGroup("01","Paredão de Som","Parede de caixas, SS coroado e luz de baile",true) {
        ParedaoStudioControls(ParedaoPanelArgs(settings, onSettingsChange, onPickBackground, onPickLogo))
    }
} else if (settings.isSignatureStage) {
    val title = if (settings.isTurboDash) "Painel Turbo · Redline" else "Gaiola de Lasers · Baile"
    val sub = if (settings.isTurboDash) "Cluster esportivo, corte de giro RPM e display OLED"
        else "Estrutura truss, telão LED P3, lasers e faíscas frias"
    PersonalizationGroup("01", title, sub, true) {
        SignatureStageStudioControls(SignatureStagePanelArgs(settings, onSettingsChange, onPickBackground, onPickLogo))
    }
} else if (settings.isSpectrumRing) {
    // Spectrum Circular: cor, centro, barras e brilho — só aqui.
    PersonalizationGroup("01","Spectrum Circular","Barras espelhadas em volta do disco, um sistema só",true) {
        SpectrumRingStudioControls(SpectrumRingPanelArgs(settings, onSettingsChange, onPickBackground, onPickLogo,
            ctx.args.onPickNameArt))
    }
} else if (settings.isKaleidoPlayer) {
    // Player Caleidoscópio: cor, cartão, fundo, onda, botões e textos.
    PersonalizationGroup("01","Player Caleidoscópio","Cartão de vidro sobre o caleidoscópio da capa",true) {
        KaleidoPlayerStudioControls(KaleidoPanelArgs(settings, onSettingsChange, onPickBackground, onPickLogo))
    }
} else if (settings.isCoverStage) {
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
        "Tamanho, barras, brilho e fluxo",true) {
        if(settings.scene != StudioScene.CLASSIC){
            AnimLevel(AnimatableParam.SIZE, settings, timeMs, onSettingsChange,
                display = { "${(it/.39f*100f).roundToInt()}%" })
        }
        // Block 76: bars open/closed + count in Simple too, like the
        // player templates (they were buried in Advanced / other tabs).
        if(!isFeline && !isSource && !isCrimson){
            CompactLevel("Barras abertas/fechadas (espessura)",
                settings.thickness,.15f..1f,
                display = "${(settings.thickness*100).roundToInt()}%",
                default = DefaultSettings.thickness) {
                onSettingsChange(settings.copy(thickness=it))
            }
            CompactLevel("Quantidade de barras",
                settings.barCount.toFloat(),16f..192f,
                display = "${settings.barCount}",
                default = DefaultSettings.barCount.toFloat()) {
                onSettingsChange(settings.copy(barCount =
                    ((it/8f).roundToInt()*8).coerceIn(16,192)))
            }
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
    // Block 68: REBORN groups only exist where they render (no dead placeholder).
    if (TemplateControlVisibility.showRebornGroups(settings.scene)) {
    PersonalizationGroup("03", "Fundo REBORN", "VHS e espelho, só no fundo", true) {
        CompactLevel("VHS no fundo", settings.rebornScan, 0f..1f) {
            onSettingsChange(settings.copy(rebornScan = it))
        }
        CompactLevel("Espelho no fundo (caleidoscópio)", settings.rebornMirror, 0f..1f) {
            onSettingsChange(settings.copy(rebornMirror = it))
        }
    }
    }
    }
// Block 78: COPIAR E COLAR. The Barras do Baile / Player Preto
// catalog exactly as it is there — same groups, same separation,
// same names, same order — in EVERY other template, Shorts and
// long, right after the family's own panel. Every control drives
// the composite/overlays of the destination scene
// (CoverCatalogFx); nothing is decorative.
if (!settings.isCoverStage) {
    CoverStagePanel(settings, onSettingsChange, onPickBackground, musicName, onPickLogo,
        safeZone = safeZone, onSafeZone = onSafeZone, portrait = previewPortrait)
}
}
}

@Composable
internal fun PersonalizationRhythmTab(ctx: PersonalizationTabContext) {
    val timeMs = ctx.args.timeMs
    val settings = ctx.args.settings
    val advanced = ctx.args.advanced
    val onSettingsChange = ctx.args.onSettingsChange
    val isFeline = ctx.isFeline
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
    } else if (TemplateControlVisibility.showGenericRhythm(settings.scene)) {
        CompactLevel("Resposta aos graves",settings.bassStrength,0f..1f, default = DefaultSettings.bassStrength) {
            onSettingsChange(settings.copy(bassStrength=it))
        }
    }
    if (TemplateControlVisibility.isCoverOrParedao(settings.scene)) {
        Text(TemplateControlVisibility.COVER_PAREDAO_NOTE,
            color = PanelSecondary, fontSize = 11.sp)
    }
    // E2 (doc do cofundador): macro do modo Simples que move os impactos juntos.
    // Block 68: hidden on Cover/Paredão, where its stack gains do not render.
    if(!advanced && TemplateControlVisibility.showImpactMacro(settings.scene)){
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
        if(!isFeline && TemplateControlVisibility.showGenericRhythm(settings.scene)){
            CompactLevel("Zoom no kick",settings.zoomStrength,0f..1f, default = DefaultSettings.zoomStrength) {
                onSettingsChange(settings.copy(zoomStrength=it))
            }
        }
    }
    }
}
}

@Composable
internal fun PersonalizationEffectsTab(ctx: PersonalizationTabContext) {
    val timeMs = ctx.args.timeMs
    val settings = ctx.args.settings
    val advanced = ctx.args.advanced
    val onSettingsChange = ctx.args.onSettingsChange
    val isFeline = ctx.isFeline
    val haptics = ctx.haptics
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
if (TemplateControlVisibility.showRebornGroups(settings.scene)) {
PersonalizationGroup("02", "Efeitos REBORN", "Glitch, distorção e brasas", true) {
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
// Block 68: the group only appears when it holds a working control;
// the generic particles toggle is inert on Cover/Paredão (own controls there).
if (TemplateControlVisibility.showCameraAtmosphere(settings.scene, advanced, isFeline)) {
PersonalizationGroup("01","Câmera e atmosfera",
    "Câmera, partículas, chuva, fumaça e luz",true){
    if (TemplateControlVisibility.showParticlesToggle(settings.scene)) {
    CompactToggle("Partículas",settings.particlesEnabled) {
        onSettingsChange(settings.copy(particlesEnabled=it))
    }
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
        CompactLevel("Onda de choque (refração)",settings.postShockwave,0f..1.5f, default = 0f) {
            onSettingsChange(settings.copy(postShockwave=it))
        }
        CompactLevel("Gotas na lente (refração)",settings.postLensRain,0f..1.5f, default = 0f) {
            onSettingsChange(settings.copy(postLensRain=it))
        }
        CompactLevel("Flash da câmera",settings.flashStrength,0f..1f, default = DefaultSettings.flashStrength) {
            onSettingsChange(settings.copy(flashStrength=it))
        }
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

@Composable
internal fun PersonalizationContentTab(ctx: PersonalizationTabContext) {
    val settings = ctx.args.settings
    val advanced = ctx.args.advanced
    val onSettingsChange = ctx.args.onSettingsChange
    val onPickLogo = ctx.args.onPickLogo
    val onImportViz = ctx.args.onImportViz
    val onPickNameArt = ctx.args.onPickNameArt
    val onPickBackground = ctx.args.onPickBackground
    val musicName = ctx.args.musicName
    val c = ctx.crimson
    val isSource = ctx.isSource
    val isCrimson = ctx.isCrimson
    val isPremium = ctx.isPremium
    val isFeline = ctx.isFeline
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
if (TemplateControlVisibility.showRebornGroups(settings.scene)) {
PersonalizationGroup("03", "Logo REBORN", "Luz que varre só a logo e o nome", true) {
    CompactLevel("Luz varrendo na logo e no nome", settings.rebornSweep, 0f..1f) {
        onSettingsChange(settings.copy(rebornSweep = it))
    }
    }
}
// Block 68: centre text/song card do not render on Cover/Paredão (their
// own title fields live in the Visual tab), so the group is hidden there.
if (TemplateControlVisibility.isCoverOrParedao(settings.scene)) {
    Text(TemplateControlVisibility.COVER_PAREDAO_NOTE,
        color = PanelSecondary, fontSize = 11.sp)
}
if (TemplateControlVisibility.showContentTexts(settings.scene)) {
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
}
if (TemplateControlVisibility.showContentImages(settings.scene,
        isSource || isCrimson || isPremium || isFeline)) {
PersonalizationGroup("01", "Imagens", "Logos, fundo e alternância", true) {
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
