package com.eterno.visualizer

import android.content.ClipData
import com.eterno.visualizer.ui.theme.EternoColors
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val VizSurface = EternoColors.Card
private val VizBorder = EternoColors.Border
private val VizText = EternoColors.Text
private val VizDim = EternoColors.Muted
private val VizAccent = EternoColors.Accent

/**
 * Original v10 scene tree, not the 5-layer legacy editor.
 *
 * Every composition, every element kind (including unrecognized kinds) and
 * every nested property with an Avee 'v' value is discoverable and editable.
 * All edits create immutable scene snapshots; no source file is overwritten.
 */
@Composable
internal fun AveeCompositionsPanel(
    graph: AveeCompositionGraph?,
    isLoading: Boolean,
    error: String,
    isSaving: Boolean,
    nativePreviewEnabled: Boolean,
    selectedPreviewComposition: Int,
    scenePath: String,
    debugMode: Int,
    onDebugModeChange: (Int) -> Unit,
    onPreviewCompositionChange: (Int) -> Unit,
    onNativePreviewChange: (Boolean) -> Unit,
    onImport: () -> Unit,
    onEdit: (Int, Int, List<String>, String) -> Unit,
    /** Kept here, not in VisualizerEditor: that composable is near the dex register limit. */
    vizSettings: VisualizerSettings? = null,
    onVizSettingsChange: (VisualizerSettings) -> Unit = {}
) {
    var selectedComp by rememberSaveable { mutableIntStateOf(-1) }
    var selectedElement by rememberSaveable { mutableIntStateOf(-1) }
    var propertySearch by rememberSaveable { mutableStateOf("") }
    var expandedProperties by rememberSaveable { mutableStateOf(false) }
    var showCompositionSelector by remember { mutableStateOf(false) }
    var showDebugModes by remember { mutableStateOf(false) }
    val captured by AveeVizDebugStore.snapshot.collectAsState()
    val androidContext=LocalContext.current
    if (vizSettings != null) {
        StudioSwitch("Correção de transparência (.viz)",
            "Camadas 'Alpha' não escurecem a cada composição. Desligue para comparar com o Avee.",
            vizSettings.vizAlphaFix) { checked ->
            onVizSettingsChange(vizSettings.copy(vizAlphaFix = checked))
        }
        StudioSwitch("Blur igual ao Avee (teste)",
            "Liga o Blur portado do Avee (bloom somado, camadas ampliadas). Desligado: o blur antigo do Eterno.",
            vizSettings.vizAveeBlur) { checked ->
            AveeGlesBlurPass.enabled = checked
            onVizSettingsChange(vizSettings.copy(vizAveeBlur = checked))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.studio_compositions), color=VizText, fontSize=23.sp,
                    fontWeight=FontWeight.SemiBold)
                Text(stringResource(R.string.studio_original_layer_parameters),
                    fontSize=12.sp,color=VizDim)
            }
            OutlinedButton(onClick=onImport,enabled=!isSaving) {
                Text(if(graph == null) stringResource(R.string.studio_import_viz)
                    else stringResource(R.string.studio_import_other_viz),
                    fontSize=12.sp)
            }
        }
        when {
            isLoading -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(stringResource(R.string.studio_import_progress),color=VizDim,fontSize=12.sp)
            }
            graph == null -> {
                Text(if (error.isNotEmpty()) error
                    else stringResource(R.string.studio_import_hint),
                    color=if(error.isNotEmpty()) EternoColors.Error else VizDim,
                    fontSize=12.sp)
            }
            else -> {
                Text(stringResource(R.string.studio_composition_summary,
                    graph.compositions.size, graph.elements.size, graph.countByType().size),
                    color=VizAccent,fontSize=12.sp,fontWeight=FontWeight.Medium)
                val previewIndex = selectedPreviewComposition.coerceIn(0,
                    graph.compositions.size - 1)
                val nativePlan = remember(graph, previewIndex) {
                    AveeRenderPlanner.compile(graph, root = previewIndex)
                }
                val panelContext = androidx.compose.ui.platform.LocalContext.current
                val uncovered = remember(nativePlan) {
                    AveeDummyEffects.load(panelContext)
                    AveeRenderCoverage.unimplementedByType(nativePlan)
                }
                Surface(color=EternoColors.Card,shape=RoundedCornerShape(13.dp),
                    border=BorderStroke(1.dp,VizBorder)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.studio_render_experimental),color=VizText,
                                    fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                                Text("Desenha imagens originais e Bars circulares " +
                                    "pela estrutura importada, não pelo shader genérico.",
                                    color=VizDim,fontSize=11.sp)
                            }
                            Switch(checked=nativePreviewEnabled,
                                enabled=!isSaving,
                                onCheckedChange=onNativePreviewChange)
                        }
                        Text("Ainda aproximado ou sem desenho: " +
                            if(uncovered.isEmpty()) "nada nesta cena"
                            else uncovered.entries.joinToString(" · ") {
                                "${it.key} (${it.value})"
                            },color=EternoColors.Caution,fontSize=11.sp)
                        Row(verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text("Prévia da composição:",color=VizDim,fontSize=11.sp)
                            Box {
                                OutlinedButton(onClick={showCompositionSelector=true},
                                    enabled=!isSaving) {
                                    Text(if (previewIndex==0) "Final (1)" else
                                        "Composição ${previewIndex+1}",fontSize=11.sp)
                                }
                                DropdownMenu(expanded=showCompositionSelector,
                                    onDismissRequest={showCompositionSelector=false}) {
                                    graph.compositions.forEach { comp ->
                                        DropdownMenuItem(
                                            text={Text(
                                                if(comp.index==0) "Final / Composição 1"
                                                else "Composição ${comp.index+1} · ${comp.elements.size} elementos",
                                                fontSize=12.sp)},
                                            onClick={
                                                onPreviewCompositionChange(comp.index)
                                                showCompositionSelector=false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Text("Use uma composição isolada para testar imagens, " +
                            "espectros e efeitos separadamente; a opção Final monta " +
                            "a cadeia completa.",color=VizDim,fontSize=11.sp)
                        HorizontalDivider(color=VizBorder)
                        Text("Renderização e diagnóstico GPU",
                            color=VizText,fontSize=12.sp,
                            fontWeight=FontWeight.SemiBold)
                        Text("Original usa o compositor .viz. A opção Recriar " +
                            "usa as camadas originais para uma prévia alternativa. " +
                            "Nenhuma opção altera seu arquivo .viz.",
                            color=VizDim,fontSize=11.sp)
                        Box {
                            OutlinedButton(onClick={showDebugModes=true},
                                enabled=nativePreviewEnabled && !isSaving) {
                                Text(AveeVizDebugMode.of(debugMode).label,
                                    fontSize=11.sp,maxLines=1)
                            }
                            DropdownMenu(expanded=showDebugModes,
                                onDismissRequest={showDebugModes=false}) {
                                AveeVizDebugMode.entries.forEach { mode ->
                                    DropdownMenuItem(text={
                                        Text(mode.label,fontSize=12.sp)
                                    },onClick={
                                        onDebugModeChange(mode.ordinal)
                                        showDebugModes=false
                                    })
                                }
                            }
                        }
                        if(debugMode==AveeVizDebugMode.SOURCE_RECONSTRUCTION.ordinal) {
                            Text("Reconstrução aproximada: usa imagens do seu .viz, " +
                                "Bars, partículas, texto e cores de glow; ignora " +
                                "máscaras e pós-efeitos que ainda não têm suporte " +
                                "completo. Não é fidelidade idêntica ao Avee.",
                                color=EternoColors.Caution,fontSize=11.sp)
                        }
                        Row(verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            Button(onClick={ AveeVizDebugStore.request() },
                                enabled=nativePreviewEnabled && !isSaving) {
                                Text(stringResource(R.string.studio_frame_inspector),fontSize=11.sp)
                            }
                            Text("Captura brilho e transparência das composições " +
                                "num único frame, sem gravar vídeo.",
                                modifier=Modifier.weight(1f),
                                color=VizDim,fontSize=10.sp)
                        }
                        val frame=captured
                        if(frame!=null && frame.scenePath==scenePath &&
                            frame.selectedComposition==previewIndex &&
                            frame.mode==AveeVizDebugMode.of(debugMode)) {
                            Text("Quadro em ${frame.timeSeconds.toInt()}s · " +
                                "${frame.stats.size} composições medidas · " +
                                "${frame.emptyCount} quase pretas",
                                color=VizAccent,fontSize=11.sp,
                                fontWeight=FontWeight.SemiBold)
                            if(frame.stats.isEmpty())
                                Text("A GPU não entregou estatísticas. Verifique " +
                                    "os avisos abaixo ou a mensagem da prévia.",
                                    color=EternoColors.Error,fontSize=11.sp)
                            frame.stats.forEach { stats ->
                                Text(stats.description(),fontSize=10.sp,
                                    color=if(stats.likelyBlack) EternoColors.Caution
                                        else VizDim)
                            }
                            frame.biggestDrop?.let { (before,after) ->
                                Text("Sinal visível em C${before+1}, " +
                                    "mas quase ausente em C${after+1}. " +
                                    "Compare os modos de teste acima.",
                                    color=EternoColors.Caution,fontSize=11.sp)
                            }
                            frame.problems.forEach { problem ->
                                Text(problem,color=EternoColors.Error,
                                    fontSize=10.sp)
                            }
                            OutlinedButton(onClick={
                                val manager=androidContext.getSystemService(
                                    Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                manager?.setPrimaryClip(ClipData.newPlainText(
                                    "Eterno GPU",frame.asText()))
                            }) {
                                Text("Copiar diagnóstico completo",fontSize=11.sp)
                            }
                        } else if (nativePreviewEnabled) {
                            Text("Toque em Analisar quadro para medir o resultado " +
                                "real da GPU. O contador antigo só media draw calls.",
                                color=VizDim,fontSize=10.sp)
                        }
                        Text("O projeto permanece 100% preservado. " +
                            "Este modo visual não reproduz máscaras e " +
                            "efeitos avançados integralmente; use-o apenas para testes.",
                            color=VizDim,fontSize=11.sp)
                        if(nativePlan.feedbackReferences.isNotEmpty())
                            Text("Referências circulares isoladas: " +
                                nativePlan.feedbackReferences.take(2).joinToString() +
                                ". O Eterno não bloqueia o restante da cena.",
                                color=EternoColors.Warning,fontSize=11.sp)
                        if(nativePlan.unresolvedReferences.isNotEmpty())
                            Text("Recursos não encontrados: " +
                                nativePlan.unresolvedReferences.take(2).joinToString() +
                                ". Outras camadas continuam renderizando.",
                                color=EternoColors.Error,fontSize=11.sp)
                    }
                }
                if (isSaving) LinearProgressIndicator(Modifier.fillMaxWidth())
                graph.compositions.forEach { comp ->
                    val expanded = selectedComp == comp.index
                    Surface(color=VizSurface,shape=RoundedCornerShape(14.dp),
                        border=BorderStroke(1.dp,
                            if(expanded) VizAccent else VizBorder)) {
                        Column {
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        if (expanded) {
                                            selectedComp = -1
                                            selectedElement = -1
                                        } else {
                                            selectedComp = comp.index
                                            selectedElement = -1
                                            propertySearch = ""
                                        }
                                    }.padding(horizontal=13.dp, vertical=13.dp),
                                verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(10.dp)
                            ) {
                                Text((comp.index+1).toString().padStart(2,'0'),
                                    color=VizAccent,fontSize=13.sp,
                                    fontWeight=FontWeight.Bold)
                                Column(Modifier.weight(1f)) {
                                    Text("Composição ${comp.index+1}",fontSize=14.sp,
                                        color=VizText,fontWeight=FontWeight.Medium)
                                    Text("${comp.elements.size} elementos · " +
                                        if(comp.elements.isEmpty()) "Vazia" else
                                            comp.elements.groupingBy { it.type }.eachCount()
                                                .entries.take(3).joinToString(" · ") {
                                                    "${it.key} ${it.value}"
                                                },
                                        fontSize=10.sp,color=VizDim,
                                        maxLines=1,overflow=TextOverflow.Ellipsis)
                                }
                                Text(if (expanded) "−" else "+",color=VizDim,fontSize=20.sp)
                            }
                            if(expanded){
                                HorizontalDivider(color=VizBorder)
                                if(comp.elements.isEmpty()){
                                    Text("Composição vazia no projeto original.",
                                        color=VizDim,fontSize=11.sp,
                                        modifier=Modifier.padding(14.dp))
                                }
                                comp.elements.forEach { node ->
                                    val open = selectedElement == node.elementIndex
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable {
                                                selectedElement =
                                                    if(open) -1 else node.elementIndex
                                                propertySearch = ""
                                                expandedProperties = false
                                            }.padding(start=14.dp,end=10.dp,top=8.dp,bottom=8.dp),
                                        verticalAlignment=Alignment.CenterVertically,
                                        horizontalArrangement=Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text("${node.elementIndex+1}.",color=VizDim,fontSize=11.sp)
                                        Column(Modifier.weight(1f)) {
                                            Text(node.type,color=if(open) VizAccent else VizText,
                                                fontSize=12.sp,fontWeight=FontWeight.Medium)
                                            val tag = node.propertyValue("tag")
                                                ?.takeIf { it.isNotBlank() }
                                            if (tag != null)
                                                Text(tag,color=VizDim,fontSize=10.sp,maxLines=1)
                                        }
                                        Switch(
                                            checked=node.visible,
                                            enabled=!isSaving && node.rawProperty("visible") != null,
                                            onCheckedChange={
                                                onEdit(node.compositionIndex,node.elementIndex,
                                                    listOf("visible"),if(it) "1" else "0")
                                            },
                                            modifier=Modifier.height(28.dp)
                                        )
                                    }
                                    if(open) {
                                        val props=remember(node.properties) {
                                            AveePropertyInspector.properties(node)
                                        }
                                        Column(Modifier.fillMaxWidth()
                                                .padding(start=18.dp,end=12.dp,bottom=16.dp),
                                            verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                            Text("PARÂMETROS · ${props.size}",
                                                color=VizAccent,fontSize=11.sp,
                                                fontWeight=FontWeight.SemiBold)
                                            OutlinedTextField(value=propertySearch,
                                                onValueChange={propertySearch=it.take(70)},
                                                label={Text("Buscar parâmetro")},
                                                singleLine=true,
                                                modifier=Modifier.fillMaxWidth())
                                            val matching=props.filter {
                                                propertySearch.isBlank() ||
                                                it.label.contains(propertySearch,true)
                                            }
                                            val visibleProps=if(expandedProperties || propertySearch.isNotBlank())
                                                matching else matching.take(16)
                                            visibleProps.forEach { property ->
                                                VizPropertyEditor(
                                                    property=property,enabled=!isSaving,
                                                    onApply={ value ->
                                                        onEdit(node.compositionIndex,
                                                            node.elementIndex,
                                                            property.path,value)
                                                    })
                                            }
                                            if(matching.size>visibleProps.size){
                                                TextButton(onClick={expandedProperties=true}){
                                                    Text("Mostrar os outros ${matching.size-visibleProps.size} parâmetros")
                                                }
                                            }
                                            if(matching.isEmpty()) {
                                                Text("Nenhum parâmetro com esse nome.",
                                                    color=VizDim,fontSize=12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if(error.isNotBlank() && graph != null){
            Text(error,color=EternoColors.Error,fontSize=12.sp)
        }
    }
}

@Composable
private fun VizPropertyEditor(
    property: AveeEditableProperty,
    enabled: Boolean,
    onApply: (String) -> Unit
) {
    var draft by remember(property.path, property.value) {
        mutableStateOf(property.value)
    }
    val boolean = property.dataType.trim() == "b"
    Surface(color=EternoColors.Card,shape=RoundedCornerShape(9.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(property.label,fontSize=11.sp,color=VizDim,
                maxLines=2,overflow=TextOverflow.Ellipsis)
            if (boolean) {
                val value = draft == "1" || draft.equals("true",true)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(if(value) "Ativado" else "Desativado",
                        fontSize=12.sp,color=VizText,modifier=Modifier.weight(1f))
                    Switch(checked=value,enabled=enabled,onCheckedChange={
                        draft=if(it)"1" else "0"
                        onApply(draft)
                    })
                }
            } else {
                Row(horizontalArrangement=Arrangement.spacedBy(7.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    OutlinedTextField(
                        value=draft,
                        onValueChange={draft=it.take(1024)},
                        singleLine=true,
                        modifier=Modifier.weight(1f),
                        enabled=enabled
                    )
                    TextButton(onClick={onApply(draft)},
                        enabled=enabled && draft != property.value) {
                        Text("Aplicar",fontSize=12.sp)
                    }
                }
            }
        }
    }
}
