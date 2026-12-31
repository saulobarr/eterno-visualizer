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

internal val PanelBg = EternoColors.Surface
internal val DefaultSettings = VisualizerSettings()
internal val DefaultCrimson = CrimsonControls()
internal val PanelEdge = EternoColors.Divider
internal val PanelText = EternoColors.Text
internal val PanelSecondary = EternoColors.Muted
internal val PanelAccent = EternoColors.Accent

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
internal fun EternoPersonalizationPanel(args: PersonalizationPanelArgs) {
    val settings = args.settings
    val advanced = args.advanced
    val onSettingsChange = args.onSettingsChange
    val onPickLogo = args.onPickLogo
    val onImportViz = args.onImportViz
    val onPickNameArt = args.onPickNameArt
    val onPickBackground = args.onPickBackground
    val musicName = args.musicName
    val canUndo = args.canUndo
    val canRedo = args.canRedo
    val onUndo = args.onUndo
    val onRedo = args.onRedo
    val onStyles = args.onStyles
    val onAdvancedChange = args.onAdvancedChange
    val timeMs = args.timeMs
    val songMs = args.songMs
    val beatGridUs = args.beatGridUs
    val onSeekTo = args.onSeekTo
    val safeZone = args.safeZone
    val onSafeZone = args.onSafeZone
    val previewPortrait = args.previewPortrait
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
        val tabContext = PersonalizationTabContext(
            args = args, crimson = c, isSource = isSource, isCrimson = isCrimson,
            isPremium = isPremium, isFeline = isFeline, haptics = haptics
        )
        when (PanelTab.values()[tab]) {
            // VISUAL: base look and geometry, no camera effects.
            PanelTab.VISUAL -> PersonalizationVisualTab(tabContext)
            // RITMO: how the visual reacts to the music and the kick.
            PanelTab.RHYTHM -> PersonalizationRhythmTab(tabContext)
            // EFEITOS: camera, atmosphere and post-processing.
            PanelTab.EFFECTS -> PersonalizationEffectsTab(tabContext)
            // CONTEÚDO: what appears inside the composition.
            PanelTab.CONTENT -> PersonalizationContentTab(tabContext)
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
    // Block 76: sections whose memory must not leak between templates
    // pass their own key (family/scene); the rest keep remembering by
    // title, as since block 75.
    stateKey:String=title,
    content:@Composable ColumnScope.()->Unit
){
    // Same card as the Lyrics Studio: gradient edge and numbered badge when open.
    var expanded by rememberSaveable(stateKey) { mutableStateOf(initiallyExpanded) }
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
internal fun AnimLevel(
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
