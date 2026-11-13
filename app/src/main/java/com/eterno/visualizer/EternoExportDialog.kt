package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoSpacing
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal data class EternoExportStatus(
    val running: Boolean = false,
    val percent: Int = 0,
    val message: String = "",
    val completed: Boolean = false
)

private val ExportBg = EternoColors.Background
private val ExportCard = EternoColors.Surface
private val ExportAccent = EternoColors.Accent
private val ExportDim = EternoColors.Muted

@Composable
internal fun EternoExportScreen(
    durationMs: Long,
    settings: VisualizerSettings,
    beatSyncReady: Boolean,
    status: EternoExportStatus,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
    onExport: (EternoExportOptions) -> Unit
) {
    var size by remember { mutableStateOf(settings.exportSize) }
    var layout by remember { mutableStateOf(settings.exportSize.layout) }
    var fps by remember { mutableIntStateOf(settings.exportFps) }
    var codec by remember { mutableStateOf(ExportCodec.AVC) }
    var quality by remember { mutableStateOf(ExportQuality.HIGH) }
    var manualBitrate by remember { mutableStateOf<Int?>(null) }
    var audio by remember { mutableStateOf(true) }
    var rateMode by remember { mutableStateOf<ExportRateMode?>(null) }
    var gopSeconds by remember { mutableIntStateOf(1) }
    var customResolution by remember { mutableStateOf(false) }
    var customWidthText by remember { mutableStateOf(settings.exportSize.width.toString()) }
    var customHeightText by remember { mutableStateOf(settings.exportSize.height.toString()) }
    val customWidth = if (customResolution) customWidthText.toIntOrNull() else null
    val customHeight = if (customResolution) customHeightText.toIntOrNull() else null
    val dimensionProblem = if (customResolution)
        EternoCustomDimensions.problem(customWidth, customHeight) else null
    val outputWidth = if (customResolution) customWidth ?: size.width else size.width
    val outputHeight = if (customResolution) customHeight ?: size.height else size.height
    val bitrate = manualBitrate ?: EternoBitratePlanner.recommend(
        outputWidth,outputHeight,fps,quality,codec)
    var encoderName by remember { mutableStateOf<String?>(null) }
    val encoderEntries = remember(codec,outputWidth,outputHeight,fps) {
        EternoEncoderSupport.entries(codec,outputWidth,outputHeight,fps)
    }
    val firstEncoder = remember(codec,outputWidth,outputHeight,fps,encoderName,dimensionProblem) {
        if (dimensionProblem != null) null else
            EternoEncoderSupport.find(codec,outputWidth,outputHeight,fps,null,encoderName)
    }
    val encoderSupported = dimensionProblem == null && firstEncoder != null &&
        codec.allowedOnAndroid(android.os.Build.VERSION.SDK_INT,audio)
    val effectiveMbps = firstEncoder?.let {
        EternoEncoderSupport.clampBitrate(it,codec,bitrate * 1_000_000) / 1_000_000.0
    }
    val sizeSuggestion = remember(codec,outputWidth,outputHeight,fps,encoderSupported) {
        if (encoderSupported) null
        else EternoEncoderSupport.suggestSize(codec,outputWidth,outputHeight,fps)
    }
    var audioKbps by remember { mutableIntStateOf(192) }
    var fileName by remember { mutableStateOf("Eterno_Studio.mp4") }
    val outputName = fileName.trim().substringBeforeLast('.')
        .ifBlank { "Eterno_Studio" } + codec.extension
    var start by remember { mutableStateOf("0") }
    var end by remember(durationMs) { mutableStateOf((durationMs / 1000L).toString()) }
    var advanced by remember { mutableStateOf(false) }
    val startSec = start.toLongOrNull()
    val endSec = end.toLongOrNull()
    val validRange = startSec != null && endSec != null && startSec >= 0 && endSec > startSec &&
        endSec * 1000L <= durationMs && endSec - startSec <= 600L

    Box(Modifier.fillMaxSize().background(ExportBg)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(0.dp), color = ExportBg,
            border = BorderStroke(1.dp, Color(0xFF38405A)),
            tonalElevation = 8.dp
        ) {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(3.dp))
                Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(ExportCard, RoundedCornerShape(13.dp)),
                        contentAlignment = Alignment.Center) {
                        Icon(painter = painterResource(R.drawable.ic_eterno_export),
                            contentDescription = "Exportar", tint = ExportAccent,
                            modifier = Modifier.size(25.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Exportar vídeo", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        Text("Qualidade e formato do arquivo", color = ExportDim, fontSize = 10.sp,
                            letterSpacing = 1.sp)
                    }
                    if(status.running) TextButton(onClick=onDismiss) {
                        Text("Continuar em segundo plano",fontSize=11.sp,color=ExportAccent)
                    }
                    TextButton(onClick = onDismiss, enabled = !status.running) {
                        Text("✕", fontSize = 19.sp, color = ExportDim)
                    }
                }
                HorizontalDivider(color = Color(0xFF2C3448))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 15.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (status.message.isNotEmpty()) {
                        Surface(color = if (status.completed) Color(0xFF123A30) else ExportCard,
                            shape = RoundedCornerShape(14.dp)) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(status.message, color = Color.White, fontSize = 13.sp)
                                if (status.running) {
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(progress = { status.percent / 100f },
                                        modifier = Modifier.fillMaxWidth(), color = ExportAccent)
                                    Text("${status.percent}%", color = ExportDim, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    Text("FORMATO DO VÍDEO", fontSize = 11.sp, color = ExportAccent,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("PROPORÇÃO", fontSize = 11.sp, color = ExportDim)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ExportLayout.values().forEach { candidate ->
                            EternoOptionChip(candidate.label, layout == candidate, !status.running) {
                                layout = candidate
                                size = ExportSize.values().firstOrNull {
                                    it.layout == candidate && it.label == size.label
                                } ?: ExportSize.values().first { it.layout == candidate }
                            }
                        }
                    }
                    Text("RESOLUÇÃO", fontSize = 11.sp, color = ExportDim)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ExportSize.values().filter { it.layout == layout }.forEach { candidate ->
                            EternoOptionChip(candidate.label, size == candidate, !status.running) {
                                size = candidate
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Text("MEDIDAS PERSONALIZADAS",fontSize=11.sp,color=ExportDim,
                            modifier=Modifier.weight(1f))
                        Switch(checked=customResolution,onCheckedChange={
                            if (!status.running) customResolution=it
                        },enabled=!status.running)
                    }
                    if (customResolution) {
                        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value=customWidthText,
                                onValueChange={customWidthText=it.filter(Char::isDigit).take(5)},
                                label={Text("Largura (px)")},
                                modifier=Modifier.weight(1f),singleLine=true,
                                enabled=!status.running,
                                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number)
                            )
                            OutlinedTextField(
                                value=customHeightText,
                                onValueChange={customHeightText=it.filter(Char::isDigit).take(5)},
                                label={Text("Altura (px)")},
                                modifier=Modifier.weight(1f),singleLine=true,
                                enabled=!status.running,
                                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number)
                            )
                        }
                        Text("O resultado será renderizado exatamente nessas dimensões, " +
                            "se a GPU e o encoder permitirem. Sem ampliação artificial.",
                            fontSize=11.sp,color=ExportDim)
                        if (dimensionProblem != null) {
                            Text(dimensionProblem,color=Color(0xFFFFB0A3),fontSize=12.sp)
                        }
                    }
                    Text("FORMATO DE COMPRESSÃO", fontSize = 11.sp, color = ExportAccent)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ExportCodec.values().forEach { candidate ->
                            // Enabled whenever the device HAS an encoder for it;
                            // size problems are explained below with a fix.
                            EternoOptionChip(candidate.label, codec == candidate, !status.running &&
                                EternoEncoderSupport.encodersFor(candidate).isNotEmpty() &&
                                    candidate.allowedOnAndroid(android.os.Build.VERSION.SDK_INT,false)) {
                                codec = candidate
                                encoderName = null
                                if (!candidate.supportsAac) audio = false
                            }
                        }
                    }
                    Text("CODIFICADOR", fontSize = 11.sp, color = ExportDim)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        EternoOptionChip("Automático", encoderName == null, !status.running) {
                            encoderName = null
                        }
                        encoderEntries.forEach { entry ->
                            val note = when (entry.fit) {
                                EncoderFit.EXACT -> ""
                                EncoderFit.LIKELY -> " · tentar"
                                EncoderFit.NONE -> " · não declara"
                            }
                            EternoOptionChip(entry.label + note, encoderName == entry.name,
                                !status.running) { encoderName = entry.name }
                        }
                    }
                    firstEncoder?.let { used ->
                        Text("Será usado: ${used.name}" +
                            (if (encoderName == null) " (automático)" else "") +
                            ". Se ele recusar, o próximo compatível é tentado.",
                            fontSize = 11.sp, color = ExportDim)
                    }
                    Text("${outputWidth} × ${outputHeight} · ${codec.label} · ${codec.container.uppercase()}",
                        fontSize = 12.sp,
                        color = ExportDim)
                    Text("FLUIDEZ", fontSize = 11.sp, color = ExportAccent,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        listOf(24,25,30,48,50,60).forEach { value ->
                            EternoOptionChip("$value FPS", fps == value, !status.running) { fps = value }
                        }
                    }
                    Text("QUALIDADE DO VÍDEO", fontSize = 11.sp, color = ExportAccent)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        ExportQuality.values().forEach { candidate ->
                            EternoOptionChip(candidate.label, quality == candidate && manualBitrate == null,
                                !status.running) {
                                quality = candidate
                                manualBitrate = null
                            }
                        }
                    }
                    Text("Bitrate previsto: ${bitrate} Mbps · aproximadamente " +
                        "${EternoBitratePlanner.estimatedMiBPerMinute(bitrate)} MiB/min (vídeo)",
                        fontSize = 11.sp, color = ExportDim)
                    if (effectiveMbps != null && effectiveMbps < bitrate - 0.05) {
                        Text("O codificador aceita no máximo " +
                            String.format(java.util.Locale.US, "%.1f", effectiveMbps) +
                            " Mbps; o vídeo será gravado nesse limite.",
                            fontSize = 11.sp, color = ExportDim)
                    }
                    if (!encoderSupported && dimensionProblem == null) {
                        Text("Nenhum codificador ${codec.label} deste aparelho aceita " +
                            "${outputWidth} × ${outputHeight}.",
                            color = Color(0xFFFFB6A5), fontSize = 12.sp)
                        sizeSuggestion?.let { (w, h) ->
                            EternoOptionChip("Ajustar para $w × $h", false, !status.running) {
                                customResolution = true
                                customWidthText = w.toString()
                                customHeightText = h.toString()
                            }
                        }
                    }
                    Text("ÁUDIO", fontSize = 11.sp, color = ExportAccent,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Row(Modifier.fillMaxWidth().background(ExportCard, RoundedCornerShape(14.dp))
                        .clickable(enabled = !status.running && codec.supportsAac) { audio = !audio }.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = audio, onCheckedChange = { audio = it },
                            enabled = !status.running && codec.supportsAac)
                        Column(Modifier.weight(1f)) {
                            Text("Incluir música no vídeo", color = Color.White, fontSize = 13.sp)
                            Text("AAC estéreo quando compatível; mono para fontes mono",
                                color = ExportDim, fontSize = 10.sp)
                        }
                    }
                    Text("INTERVALO", fontSize = 11.sp, color = ExportAccent,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = start, onValueChange = { start = it.filter(Char::isDigit).take(5) },
                            label = { Text("Início (s)") }, singleLine = true,
                            modifier = Modifier.weight(1f), enabled = !status.running,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(value = end, onValueChange = { end = it.filter(Char::isDigit).take(5) },
                            label = { Text("Fim (s)") }, singleLine = true,
                            modifier = Modifier.weight(1f), enabled = !status.running,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    Text("Duração da música: ${StudioTransportLogic.clock(durationMs)}  •  Máximo por vídeo: 10 min.",
                        color = ExportDim, fontSize = 11.sp)
                    if (!validRange) Text("Selecione um intervalo válido.", color = Color(0xFFFFA7AE), fontSize = 11.sp)
                    Surface(color = ExportCard, shape = RoundedCornerShape(13.dp)) {
                        Row(Modifier.fillMaxWidth().clickable(enabled = !status.running) { advanced = !advanced }
                            .padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Configurações avançadas", color = Color.White, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f))
                            Text(if (advanced) "⌃" else "⌄", color = ExportAccent, fontSize = 18.sp)
                        }
                    }
                    if (advanced) {
                        Text("MODO DE BITRATE",fontSize=11.sp,color=ExportAccent)
                        val modes=remember(codec,outputWidth,outputHeight,fps,encoderName) {
                            EternoEncoderSupport.supportedRateModes(codec,outputWidth,outputHeight,fps,
                                encoderName)
                        }
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            EternoOptionChip("Auto",rateMode==null,!status.running) { rateMode=null }
                            ExportRateMode.values().forEach { mode ->
                                EternoOptionChip(mode.label,rateMode==mode,
                                    !status.running && mode in modes) { rateMode=mode }
                            }
                        }
                        Text("QUADRO-CHAVE A CADA",fontSize=11.sp,color=ExportAccent)
                        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                            listOf(1,2,5).forEach { gop ->
                                EternoOptionChip("$gop s",gopSeconds==gop,!status.running) {
                                    gopSeconds=gop
                                }
                            }
                        }
                        Text("BITRATE DO VÍDEO", fontSize = 11.sp, color = ExportAccent)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EternoOptionChip("Auto", manualBitrate == null, !status.running) {
                                manualBitrate = null
                            }
                            listOf(6, 12, 20, 36, 60, 90).forEach { value ->
                                EternoOptionChip("$value Mbps", manualBitrate == value, !status.running) {
                                    manualBitrate = value
                                }
                            }
                        }
                        if (audio) {
                            Text("QUALIDADE DO ÁUDIO", fontSize = 11.sp, color = ExportAccent)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(128, 192, 256).forEach { value ->
                                    EternoOptionChip("$value kbps", audioKbps == value, !status.running) {
                                        audioKbps = value
                                    }
                                }
                            }
                        }
                        OutlinedTextField(value = fileName,
                            onValueChange = { fileName = it.take(65).replace("/", "_") },
                            label = { Text("Nome sugerido do arquivo") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), enabled = !status.running)
                        Text("O áudio AAC original pode ser preservado; qualidade em kbps é aplicada ao áudio convertido. Resoluções altas, HEVC e 60 FPS dependem do aparelho; use a prévia rápida para validar qualidade e aquecimento.",
                            color = ExportDim, fontSize = 11.sp)
                    }
                    if (!beatSyncReady) {
                        Text("Aguardando análise BeatSync. Exportação determinística fica disponível quando a música estiver pronta.",
                            color = Color(0xFFFFD59A), fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = Color(0xFF2C3448))
                if (validRange && beatSyncReady && encoderSupported &&
                    !status.running && !status.completed) {
                    TextButton(onClick = {
                        val startMs = requireNotNull(startSec) * 1000L
                        val clipEndMs = minOf(requireNotNull(endSec) * 1000L, startMs + 5_000L)
                        onExport(EternoExportOptions(size, fps, bitrate, audio, audioKbps,
                            startMs, clipEndMs, "Eterno_Preview_5s" + codec.extension, codec,
                            customWidth, customHeight,rateMode,gopSeconds,encoderName))
                    }, modifier = Modifier.fillMaxWidth()) {
                        Text("↗  Exportar prévia rápida (até 5s)", color = ExportAccent, fontSize = 12.sp)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    OutlinedButton(onClick = { if (status.running) onCancel() else onDismiss() },
                        modifier = Modifier.weight(1f)) {
                        Text(if (status.running) "Cancelar" else "Fechar")
                    }
                    Button(
                        onClick = {
                            onExport(EternoExportOptions(size, fps, bitrate, audio, audioKbps,
                                requireNotNull(startSec) * 1000L, requireNotNull(endSec) * 1000L,
                                outputName, codec, customWidth, customHeight,rateMode,gopSeconds,encoderName))
                        },
                        enabled = validRange && beatSyncReady && encoderSupported &&
                            !status.running && !status.completed,
                        modifier = Modifier.weight(1.35f),
                        colors = ButtonDefaults.buttonColors(containerColor = ExportAccent)
                    ) {
                        Text(if (status.completed) "Concluído" else "Exportar ${codec.container.uppercase()}", color = ExportBg,
                            fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun EternoOptionChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(11.dp),
        color = if (selected) ExportAccent else ExportCard,
        border = BorderStroke(1.dp, if (selected) ExportAccent else Color(0xFF3D455A)),
        modifier = Modifier.defaultMinSize(minHeight = EternoSpacing.TouchTarget)
            .clickable(enabled = enabled, onClick = onClick)) {
        Text(label, modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            color = if (selected) ExportBg else Color.White,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp)
    }
}
