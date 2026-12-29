package com.eterno.visualizer

import com.eterno.visualizer.ui.components.EternoChip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoSpacing
import java.util.Locale

internal data class EternoExportStatus(
    val running: Boolean = false,
    val percent: Int = 0,
    val message: String = "",
    val completed: Boolean = false,
    /** E2.1: videos waiting behind this one in the export queue. */
    val queued: Int = 0
)

private val ExportBg = EternoColors.Background
private val ExportCard = EternoColors.Surface
private val ExportAccent = EternoColors.Accent
private val ExportDim = EternoColors.Muted
private val ExportLine = EternoColors.Border
private val ExportOk = EternoColors.Success
private val ExportWarn = EternoColors.Warning
private val ExportBad = EternoColors.Error

private enum class ExportTab(val label: String) { PRESETS("Modelos"), CUSTOM("Avançado") }

@Composable
internal fun EternoExportScreen(
    durationMs: Long,
    settings: VisualizerSettings,
    beatSyncReady: Boolean,
    status: EternoExportStatus,
    onDismiss: () -> Unit,
    onCancel: () -> Unit,
    onExport: (EternoExportOptions) -> Unit,
    musicName: String = "",
    /** Last saved video, for the Share / Open buttons once the export is done. */
    exportedUri: android.net.Uri? = null,
    onBatchExport: ((List<android.net.Uri>, android.net.Uri, EternoExportOptions) -> Unit)? = null,
    /** 1.54.0: several Shorts of this song (count, clip ms, folder, options); null hides it. */
    onMomentsExport: ((Int, Long, android.net.Uri, EternoExportOptions) -> Unit)? = null,
    /** Drop window (ms) for a clip length; null when the analysis is not ready. */
    dropWindow: (Long) -> LongRange? = { null },
    /** E2.2: in-app 5 s preview (null hides it: no song or no analysis). */
    quickPreview: (suspend (EternoExportOptions, (Int) -> Unit) -> android.net.Uri)? = null,
    /** Block 8: renders the Cover Stage thumbnail into the chosen file (null hides it). */
    thumbnail: (suspend (android.net.Uri, ThumbOptions) -> Unit)? = null,
    thumbnailName: String = "Eterno_thumb.jpg"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var previewPercent by remember { mutableStateOf<Int?>(null) }
    var previewUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var previewError by remember { mutableStateOf<String?>(null) }
    // E2.1: the settings stay editable while a video renders, so the next one can be queued.
    val idle = true
    val busy = status.running

    // ---- Presets ----
    val recommended = remember { EternoExportPresets.recommended() }
    var userPresets by remember { mutableStateOf(EternoExportPresets.loadUser(context)) }
    val builtInFits = remember {
        EternoExportPresets.builtIn.associate { it.id to EternoExportPresets.fit(it) }
    }
    val startPreset = remember {
        val last = EternoExportPresets.lastUsed(context)
        (userPresets + EternoExportPresets.builtIn).firstOrNull { it.id == last } ?: recommended
    }
    var selectedPresetId by remember { mutableStateOf<String?>(startPreset.id) }
    var tab by remember { mutableStateOf(ExportTab.PRESETS) }

    // ---- Current recipe ----
    var size by remember { mutableStateOf(startPreset.size) }
    var layout by remember { mutableStateOf(startPreset.size.layout) }
    var fps by remember { mutableIntStateOf(startPreset.fps) }
    var codec by remember { mutableStateOf(startPreset.codec) }
    var quality by remember { mutableStateOf(startPreset.quality) }
    var manualBitrate by remember { mutableStateOf(startPreset.manualBitrateMbps) }
    var audio by remember { mutableStateOf(startPreset.audio) }
    var audioKbps by remember { mutableIntStateOf(startPreset.audioKbps) }
    var rateMode by remember { mutableStateOf(startPreset.rateMode) }
    var gopSeconds by remember { mutableIntStateOf(startPreset.gopSeconds) }
    var encoderName by remember { mutableStateOf(startPreset.encoderName) }
    var customResolution by remember { mutableStateOf(startPreset.customWidth != null) }
    var customWidthText by remember { mutableStateOf(startPreset.width.toString()) }
    var customHeightText by remember { mutableStateOf(startPreset.height.toString()) }

    fun applyPreset(p: EternoExportPreset) {
        size = p.size; layout = p.size.layout; fps = p.fps; codec = p.codec
        quality = p.quality; manualBitrate = p.manualBitrateMbps
        audio = p.audio && p.codec.supportsAac; audioKbps = p.audioKbps
        rateMode = p.rateMode; gopSeconds = p.gopSeconds; encoderName = p.encoderName
        customResolution = p.customWidth != null
        customWidthText = p.width.toString(); customHeightText = p.height.toString()
        selectedPresetId = p.id
    }
    /** Any manual change leaves the preset selection. */
    fun edited() { selectedPresetId = null }

    val customWidth = if (customResolution) customWidthText.toIntOrNull() else null
    val customHeight = if (customResolution) customHeightText.toIntOrNull() else null
    val dimensionProblem = if (customResolution)
        EternoCustomDimensions.problem(customWidth, customHeight) else null
    val outputWidth = if (customResolution) customWidth ?: size.width else size.width
    val outputHeight = if (customResolution) customHeight ?: size.height else size.height
    val bitrate = manualBitrate ?: EternoBitratePlanner.recommend(
        outputWidth, outputHeight, fps, quality, codec)

    val currentFit = remember(codec, outputWidth, outputHeight, fps, dimensionProblem) {
        if (dimensionProblem != null) EncoderFit.NONE
        else EternoEncoderSupport.bestFit(codec, outputWidth, outputHeight, fps)
    }
    val firstEncoder = remember(codec, outputWidth, outputHeight, fps, encoderName, dimensionProblem) {
        if (dimensionProblem != null) null
        else EternoEncoderSupport.find(codec, outputWidth, outputHeight, fps, null, encoderName)
    }
    val encoderSupported = dimensionProblem == null && firstEncoder != null &&
        codec.allowedOnAndroid(android.os.Build.VERSION.SDK_INT, audio)
    val effectiveMbps = firstEncoder?.let {
        EternoEncoderSupport.clampBitrate(it, codec, bitrate * 1_000_000) / 1_000_000.0
    }
    val alternatives = remember(codec, outputWidth, outputHeight, fps, currentFit) {
        if (currentFit == EncoderFit.EXACT || dimensionProblem != null) emptyList()
        else EternoEncoderSupport.alternatives(codec, outputWidth, outputHeight, fps)
    }

    val templateLabel = settings.scene.name.lowercase(Locale.ROOT).split('_')
        .joinToString(" ") { it.replaceFirstChar { c -> c.titlecase(Locale.ROOT) } }
    var fileName by remember { mutableStateOf(EternoTikTokExport.autoFileName(templateLabel, musicName)) }
    var clipMode by remember { mutableIntStateOf(0) } // 0 = música toda, else seconds of drop
    val outputName = fileName.trim().substringBeforeLast('.')
        .ifBlank { "Eterno_Studio" } + codec.extension
    var start by remember { mutableStateOf("0") }
    var end by remember(durationMs) { mutableStateOf((durationMs / 1000L).toString()) }
    val startSec = start.toLongOrNull()
    val endSec = end.toLongOrNull()
    val validRange = startSec != null && endSec != null && startSec >= 0 && endSec > startSec &&
        endSec * 1000L <= durationMs && endSec - startSec <= 7200L
    var showSave by remember { mutableStateOf(false) }
    val canExport = validRange && beatSyncReady && encoderSupported && idle && !status.completed

    fun options(startMs: Long, endMs: Long, name: String) = EternoExportOptions(
        size, fps, bitrate, audio, audioKbps, startMs, endMs, name, codec,
        customWidth, customHeight, rateMode, gopSeconds, encoderName)

    fun currentAsPreset(id: String, name: String) = EternoExportPreset(
        id = id, name = name, size = size, customWidth = customWidth, customHeight = customHeight,
        fps = fps, codec = codec, quality = quality, manualBitrateMbps = manualBitrate,
        audio = audio, audioKbps = audioKbps, rateMode = rateMode, gopSeconds = gopSeconds,
        encoderName = encoderName)

    // E2: the keyboard shortens the screen instead of covering "Início (s)", "Fim (s)"
    // and the file name (the app targets 35, so the window itself is not resized).
    Column(Modifier.fillMaxSize().background(ExportBg).imePadding()) {
        // ---- Header ----
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Exportar", color = EternoColors.Text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                Text("Qualidade certa para cada criação.", color = ExportDim, fontSize = 13.sp)
            }
            if (status.running) TextButton(onClick = onDismiss) {
                Text("Segundo plano", fontSize = 13.sp, color = ExportAccent)
            } else TextButton(onClick = onDismiss) {
                Icon(com.eterno.visualizer.ui.theme.EternoIcons.Close, contentDescription = "Fechar",
                    tint = ExportDim, modifier = Modifier.size(22.dp))
            }
        }
        // ---- Tabs ----
        // Redesign: segmented control with a quiet selected state (no big filled blocks).
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp)
            .background(ExportCard, RoundedCornerShape(14.dp)).padding(4.dp)) {
            ExportTab.values().forEach { t ->
                val on = tab == t
                Box(Modifier.weight(1f).defaultMinSize(minHeight = 44.dp)
                    .background(if (on) EternoColors.Selected else Color.Transparent, RoundedCornerShape(11.dp))
                    .clickable { tab = t }, contentAlignment = Alignment.Center) {
                    Text(t.label, color = if (on) ExportAccent else EternoColors.Text,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = ExportLine)

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (status.message.isNotEmpty()) StatusCard(status)

            when (tab) {
                ExportTab.PRESETS -> {
                    val tiktok = remember {
                        EternoExportPresets.builtIn.first { it.id == "social_1080_60" }
                            .takeIf { builtInFits[it.id] == EncoderFit.EXACT }
                            ?: EternoExportPresets.builtIn.first { it.id == "social_1080_30" }
                    }
                    TikTokOneTapCard(tiktok,
                        shareInstead = status.completed && exportedUri != null,
                        onShare = { exportedUri?.let { shareVideo(context, it) } },
                        enabled = !busy && beatSyncReady && !status.completed &&
                            (builtInFits[tiktok.id] ?: EncoderFit.NONE) != EncoderFit.NONE) {
                        val window = dropWindow(EternoTikTokExport.DEFAULT_CLIP_MS)
                            ?: 0L..minOf(durationMs, EternoTikTokExport.DEFAULT_CLIP_MS)
                        val name = EternoTikTokExport.autoFileName(templateLabel, musicName) + "_TikTok"
                        applyPreset(tiktok)
                        start = (window.first / 1000L).toString()
                        end = ((window.last + 999L) / 1000L).coerceAtMost(durationMs / 1000L)
                            .coerceAtLeast(window.first / 1000L + 1L).toString()
                        clipMode = 15; fileName = name
                        EternoExportPresets.rememberLast(context, tiktok.id)
                        onExport(EternoExportOptions(tiktok.size, tiktok.fps, tiktok.bitrateMbps,
                            tiktok.codec.supportsAac, tiktok.audioKbps, window.first, window.last,
                            name + tiktok.codec.extension, tiktok.codec, null, null,
                            tiktok.rateMode, tiktok.gopSeconds, tiktok.encoderName,
                            hideTimecode = true))
                    }
                    if (onMomentsExport != null) {
                        var count by remember { mutableStateOf(3) }
                        var clipSec by remember { mutableStateOf(15) }
                        val momentsFolder = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenDocumentTree()) { folder ->
                            if (folder != null) {
                                EternoExportPresets.rememberLast(context, tiktok.id)
                                onMomentsExport(count, clipSec * 1000L, folder, EternoExportOptions(tiktok.size,
                                    tiktok.fps, tiktok.bitrateMbps, tiktok.codec.supportsAac,
                                    tiktok.audioKbps, 0L, clipSec * 1000L, "momentos" + tiktok.codec.extension,
                                    tiktok.codec, null, null, tiktok.rateMode, tiktok.gopSeconds, tiktok.encoderName,
                                    hideTimecode = true))
                            }
                        }
                        MomentsExportCard(count, clipSec, onCount = { count = it }, onClip = { clipSec = it },
                            enabled = !busy && beatSyncReady && durationMs > 0L &&
                                (builtInFits[tiktok.id] ?: EncoderFit.NONE) != EncoderFit.NONE) {
                            momentsFolder.launch(null)
                        }
                    }
                    if (onBatchExport != null) {
                        var batchSongs by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }
                        val folderPicker = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenDocumentTree()) { folder ->
                            if (folder != null && batchSongs.isNotEmpty()) {
                                EternoExportPresets.rememberLast(context, tiktok.id)
                                onBatchExport(batchSongs, folder, EternoExportOptions(tiktok.size,
                                    tiktok.fps, tiktok.bitrateMbps, tiktok.codec.supportsAac,
                                    tiktok.audioKbps, 0L, EternoTikTokExport.DEFAULT_CLIP_MS, "fila" + tiktok.codec.extension, tiktok.codec, null, null,
                                    tiktok.rateMode, tiktok.gopSeconds, tiktok.encoderName,
                                    hideTimecode = true))
                            }
                        }
                        val songsPicker = rememberLauncherForActivityResult(
                            ActivityResultContracts.OpenMultipleDocuments()) { picked ->
                            batchSongs = picked.take(EternoBatchExport.MAX_SONGS)
                            if (batchSongs.isNotEmpty()) folderPicker.launch(null)
                        }
                        BatchExportCard(enabled = !busy &&
                            (builtInFits[tiktok.id] ?: EncoderFit.NONE) != EncoderFit.NONE) {
                            songsPicker.launch(arrayOf("audio/*"))
                        }
                    }
                    var loud by remember { mutableStateOf(ExportLoudness.enabled(context)) }
                    Surface(shape = RoundedCornerShape(18.dp), color = ExportCard,
                        border = BorderStroke(1.dp, EternoColors.Divider), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Volume no padrão do YouTube", color = Color.White, fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                Switch(checked = loud, enabled = idle, onCheckedChange = {
                                    loud = it; ExportLoudness.setEnabled(context, it)
                                })
                            }
                            Text("Mede o áudio do trecho exportado e acerta o volume para -14 LUFS, o nível " +
                                "em que o YouTube toca música. Música alta é abaixada; música baixa sobe até " +
                                "onde os picos deixam (-1 dB), sem comprimir nem distorcer. Vale para todas as exportações.",
                                color = ExportDim, fontSize = 12.sp)
                        }
                    }
                    SectionLabel("Recomendado para este aparelho")
                    PresetCard(recommended, builtInFits[recommended.id] ?: EncoderFit.EXACT,
                        selectedPresetId == recommended.id, recommendedBadge = true,
                        enabled = idle, onDelete = null) { applyPreset(recommended) }

                    SectionLabel("Presets")
                    EternoExportPresets.builtIn.filter { it.id != recommended.id }
                        .sortedBy { (builtInFits[it.id] ?: EncoderFit.NONE).ordinal }
                        .forEach { p ->
                            val fit = builtInFits[p.id] ?: EncoderFit.NONE
                            PresetCard(p, fit, selectedPresetId == p.id, false,
                                enabled = idle && fit != EncoderFit.NONE, onDelete = null) { applyPreset(p) }
                        }

                    SectionLabel("Meus presets")
                    if (userPresets.isEmpty()) {
                        Text("Monte uma combinação em Personalizado e toque em " +
                            "\"Salvar como preset\" para reutilizar depois.",
                            color = ExportDim, fontSize = 12.sp)
                    }
                    userPresets.forEach { p ->
                        val fit = remember(p) { EternoExportPresets.fit(p) }
                        PresetCard(p, fit, selectedPresetId == p.id, false, enabled = idle,
                            onDelete = {
                                userPresets = userPresets.filter { it.id != p.id }
                                EternoExportPresets.saveUser(context, userPresets)
                                if (selectedPresetId == p.id) selectedPresetId = null
                            }) { applyPreset(p) }
                    }
                    if (selectedPresetId == null) {
                        Text("Combinação personalizada ativa: " +
                            "$outputWidth × $outputHeight · $fps FPS · ${codec.label}",
                            color = ExportAccent, fontSize = 12.sp)
                    }
                }

                ExportTab.CUSTOM -> {
                    // -- Size --
                    Group("Tamanho") {
                        ChipRow {
                            ExportLayout.values().forEach { candidate ->
                                EternoOptionChip(candidate.label, layout == candidate, idle,
                                    badge = if (candidate == ExportLayout.PORTRAIT) "Recomendado" else null) {
                                    layout = candidate
                                    size = ExportSize.values().firstOrNull {
                                        it.layout == candidate && it.label == size.label
                                    } ?: ExportSize.values().first { it.layout == candidate }
                                    edited()
                                }
                            }
                        }
                        val sizeFits = remember(layout, codec, fps) {
                            ExportSize.values().filter { it.layout == layout }.associateWith {
                                EternoEncoderSupport.bestFit(codec, it.width, it.height, fps)
                            }
                        }
                        ChipRow {
                            sizeFits.forEach { (candidate, fit) ->
                                EternoOptionChip(candidate.label,
                                    !customResolution && size == candidate,
                                    idle && fit != EncoderFit.NONE,
                                    badge = if (candidate.width * candidate.height == 1080 * 1920 ||
                                        candidate == ExportSize.SQUARE_1080) "Recomendado" else null,
                                    fit = fit) {
                                    size = candidate; customResolution = false; edited()
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Medidas personalizadas", color = Color.White, fontSize = 13.sp,
                                modifier = Modifier.weight(1f))
                            Switch(checked = customResolution, enabled = idle,
                                onCheckedChange = { customResolution = it; edited() })
                        }
                        if (customResolution) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                NumberField(customWidthText, "Largura (px)", idle, Modifier.weight(1f)) {
                                    customWidthText = it.take(5); edited()
                                }
                                NumberField(customHeightText, "Altura (px)", idle, Modifier.weight(1f)) {
                                    customHeightText = it.take(5); edited()
                                }
                            }
                            dimensionProblem?.let { Text(it, color = ExportBad, fontSize = 12.sp) }
                        }
                    }
                    // -- Format --
                    Group("Formato") {
                        ChipRow {
                            ExportCodec.values().forEach { candidate ->
                                EternoOptionChip(candidate.label.substringBefore(" ·"),
                                    codec == candidate,
                                    idle && EternoEncoderSupport.encodersFor(candidate).isNotEmpty() &&
                                        candidate.allowedOnAndroid(android.os.Build.VERSION.SDK_INT, false),
                                    badge = if (candidate == ExportCodec.AVC) "Recomendado" else null) {
                                    codec = candidate; encoderName = null
                                    if (!candidate.supportsAac) audio = false
                                    edited()
                                }
                            }
                        }
                        Text(codecHint(codec), color = ExportDim, fontSize = 11.sp)
                        Text("Fluidez", color = ExportDim, fontSize = 12.sp)
                        ChipRow {
                            listOf(24, 25, 30, 48, 50, 60).forEach { value ->
                                EternoOptionChip("$value FPS", fps == value, idle,
                                    badge = if (value == 30) "Recomendado" else null) {
                                    fps = value; edited()
                                }
                            }
                        }
                    }
                    // -- Quality --
                    Group("Qualidade") {
                        ChipRow {
                            ExportQuality.values().forEach { candidate ->
                                EternoOptionChip(candidate.label,
                                    quality == candidate && manualBitrate == null, idle,
                                    badge = if (candidate == ExportQuality.HIGH) "Recomendado" else null) {
                                    quality = candidate; manualBitrate = null; edited()
                                }
                            }
                        }
                        Text("≈ $bitrate Mbps · ${EternoBitratePlanner.estimatedMiBPerMinute(bitrate)} MiB por minuto",
                            color = ExportDim, fontSize = 11.sp)
                        if (effectiveMbps != null && effectiveMbps < bitrate - 0.05) {
                            Text("O codificador grava no máximo " +
                                String.format(Locale.US, "%.1f", effectiveMbps) + " Mbps.",
                                color = ExportDim, fontSize = 11.sp)
                        }
                    }
                    // -- Advanced --
                    var advanced by remember { mutableStateOf(false) }
                    Surface(color = ExportCard, shape = RoundedCornerShape(13.dp)) {
                        Row(Modifier.fillMaxWidth().clickable { advanced = !advanced }.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Avançado", color = Color.White, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f))
                            Text(if (advanced) "⌃" else "⌄", color = ExportAccent, fontSize = 18.sp)
                        }
                    }
                    if (advanced) Group(null) {
                        Text("Codificador", color = ExportDim, fontSize = 12.sp)
                        val entries = remember(codec, outputWidth, outputHeight, fps) {
                            EternoEncoderSupport.entries(codec, outputWidth, outputHeight, fps)
                        }
                        ChipRow {
                            EternoOptionChip("Automático", encoderName == null, idle,
                                badge = "Recomendado") { encoderName = null; edited() }
                            entries.forEach { entry ->
                                EternoOptionChip(entry.label, encoderName == entry.name, idle,
                                    fit = entry.fit) { encoderName = entry.name; edited() }
                            }
                        }
                        Text("Modo de bitrate", color = ExportDim, fontSize = 12.sp)
                        val modes = remember(codec, outputWidth, outputHeight, fps, encoderName) {
                            EternoEncoderSupport.supportedRateModes(codec, outputWidth, outputHeight,
                                fps, encoderName)
                        }
                        ChipRow {
                            EternoOptionChip("Auto", rateMode == null, idle) { rateMode = null; edited() }
                            ExportRateMode.values().forEach { mode ->
                                EternoOptionChip(mode.label, rateMode == mode, idle && mode in modes) {
                                    rateMode = mode; edited()
                                }
                            }
                        }
                        Text("Bitrate do vídeo", color = ExportDim, fontSize = 12.sp)
                        ChipRow {
                            EternoOptionChip("Auto", manualBitrate == null, idle) {
                                manualBitrate = null; edited()
                            }
                            listOf(6, 12, 20, 36, 60, 90).forEach { value ->
                                EternoOptionChip("$value Mbps", manualBitrate == value, idle) {
                                    manualBitrate = value; edited()
                                }
                            }
                        }
                        Text("Quadro-chave a cada", color = ExportDim, fontSize = 12.sp)
                        ChipRow {
                            listOf(1, 2, 5).forEach { gop ->
                                EternoOptionChip("$gop s", gopSeconds == gop, idle) {
                                    gopSeconds = gop; edited()
                                }
                            }
                        }
                        if (audio) {
                            Text("Qualidade do áudio", color = ExportDim, fontSize = 12.sp)
                            ChipRow {
                                listOf(128, 192, 256).forEach { value ->
                                    EternoOptionChip("$value kbps", audioKbps == value, idle,
                                        badge = if (value == 192) "Recomendado" else null) {
                                        audioKbps = value; edited()
                                    }
                                }
                            }
                        }
                    }
                    OutlinedButton(onClick = { showSave = true }, enabled = idle &&
                        dimensionProblem == null, modifier = Modifier.fillMaxWidth()) {
                        Text("☆  Salvar como preset", color = ExportAccent)
                    }
                }
            }

            // ---- Compatibility for the current recipe (both tabs) ----
            CompatibilityCard(currentFit, encoderSupported, dimensionProblem, alternatives,
                firstEncoder?.name, idle) { alt ->
                if (alt.size != null) {
                    size = alt.size; layout = alt.size.layout; customResolution = false
                } else {
                    customResolution = true
                    customWidthText = alt.width.toString(); customHeightText = alt.height.toString()
                }
                fps = alt.fps
                edited()
            }

            // ---- Audio + range (both tabs) ----
            Group("Música e trecho") {
                Row(Modifier.fillMaxWidth()
                    .clickable(enabled = idle && codec.supportsAac) { audio = !audio },
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = audio, onCheckedChange = { audio = it },
                        enabled = idle && codec.supportsAac)
                    Text(if (codec.supportsAac) "Incluir música no vídeo"
                        else "Este formato (WebM) não leva áudio",
                        color = Color.White, fontSize = 13.sp)
                }
                Text("Trecho", color = ExportDim, fontSize = 12.sp)
                ChipRow {
                    listOf(0 to "Música toda", 15 to "Só o drop · 15 s", 30 to "Só o drop · 30 s")
                        .forEach { (mode, label) ->
                            EternoOptionChip(label, clipMode == mode,
                                idle && (mode == 0 || beatSyncReady),
                                badge = if (mode == 15) "TikTok" else null) {
                                clipMode = mode
                                if (mode == 0) {
                                    start = "0"; end = (durationMs / 1000L).toString()
                                } else {
                                    val w = dropWindow(mode * 1000L)
                                    if (w != null) {
                                        start = (w.first / 1000L).toString()
                                        end = minOf(durationMs / 1000L, w.first / 1000L + mode).toString()
                                    }
                                }
                            }
                        }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    NumberField(start, "Início (s)", idle, Modifier.weight(1f)) { start = it.take(5); clipMode = -1 }
                    NumberField(end, "Fim (s)", idle, Modifier.weight(1f)) { end = it.take(5); clipMode = -1 }
                }
                Text("Música: ${StudioTransportLogic.clock(durationMs)} · máximo 120 min por vídeo",
                    color = ExportDim, fontSize = 11.sp)
                if (!validRange) Text("Selecione um intervalo válido.", color = ExportBad, fontSize = 11.sp)
                OutlinedTextField(value = fileName,
                    onValueChange = { fileName = it.take(65).replace("/", "_") },
                    label = { Text("Nome do arquivo") }, singleLine = true,
                    suffix = { Text(codec.extension, color = ExportDim) },
                    modifier = Modifier.fillMaxWidth(), enabled = idle)
            }
            if (thumbnail != null) ThumbnailGroup(thumbnail, thumbnailName, beatSyncReady)
            if (!beatSyncReady) {
                Text("Aguardando a análise da música (BeatSync) terminar para liberar a exportação.",
                    color = ExportWarn, fontSize = 12.sp)
            }
        }

        // ---- Footer ----
        HorizontalDivider(color = ExportLine)
        Text("$outputWidth × $outputHeight · $fps FPS · ${codec.label.substringBefore(" ·")} · " +
            "${effectiveMbps?.let { String.format(Locale.US, "%.0f", it) } ?: bitrate} Mbps" +
            (if (audio) " · com música" else " · sem áudio") +
            ExportSizeEstimate.label(effectiveMbps ?: bitrate.toDouble(), startSec, endSec),
            color = ExportDim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp))
        if (canExport && !busy && quickPreview != null) {
            val p = previewPercent
            val dropClip = remember(durationMs, beatSyncReady) { dropWindow(QuickPreview.CLIP_MS) }
            fun launchQuickPreview(windowStartMs: Long, windowEndMs: Long) {
                val base = options(windowStartMs, windowEndMs, outputName)
                val opts = QuickPreview.options(base, windowStartMs, minOf(windowEndMs, durationMs))
                previewPercent = 0; previewError = null
                scope.launch {
                    runCatching { quickPreview(opts) { previewPercent = it } }
                        .onSuccess { previewUri = it }
                        .onFailure { previewError = "Prévia não gerada: " + (it.message ?: "erro") }
                    previewPercent = null
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(enabled = p == null, onClick = {
                    val startMs = requireNotNull(startSec) * 1000L
                    launchQuickPreview(startMs, requireNotNull(endSec) * 1000L)
                }, modifier = Modifier.weight(1f)) {
                    Text(if (p != null) "Gerando prévia… $p%" else "Prévia 5 s (início)",
                        color = ExportAccent, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (dropClip != null) {
                    TextButton(enabled = p == null, onClick = {
                        launchQuickPreview(dropClip.first, dropClip.last)
                    }, modifier = Modifier.weight(1f)) {
                        Text(if (p != null) "Aguarde…" else "Testar 5 s do drop",
                            color = ExportAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            previewError?.let { Text(it, color = ExportWarn, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp)) }
        }
        previewUri?.let { QuickPreviewDialog(it) { previewUri = null } }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            val done = status.completed && exportedUri != null
            if (done) {
                OutlinedButton(onClick = { exportedUri?.let { openVideo(context, it) } },
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp)) {
                    Text("Abrir vídeo")
                }
                Button(onClick = { exportedUri?.let { shareVideo(context, it) } },
                    modifier = Modifier.weight(1.4f).defaultMinSize(minHeight = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ExportAccent)) {
                    Text("Compartilhar", color = ExportBg, fontWeight = FontWeight.Bold)
                }
            } else OutlinedButton(onClick = { if (status.running) onCancel() else onDismiss() },
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp)) {
                Text(if (status.running) "Cancelar" else "Fechar")
            }
            if (!done) Button(
                onClick = {
                    selectedPresetId?.let { EternoExportPresets.rememberLast(context, it) }
                    onExport(options(requireNotNull(startSec) * 1000L,
                        requireNotNull(endSec) * 1000L, outputName))
                },
                enabled = canExport,
                modifier = Modifier.weight(1.4f).defaultMinSize(minHeight = 52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ExportAccent)
            ) {
                Text(when {
                    status.completed -> "Concluído"
                    busy -> "Pôr na fila"
                    else -> "Exportar ${codec.container.uppercase()}"
                },
                    color = ExportBg, fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showSave) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSave = false },
            title = { Text("Salvar preset") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("$outputWidth × $outputHeight · $fps FPS · ${codec.label}",
                        fontSize = 12.sp, color = ExportDim)
                    OutlinedTextField(value = name, onValueChange = { name = it.take(40) },
                        label = { Text("Nome") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val preset = currentAsPreset("user_" + System.currentTimeMillis(), name.trim())
                    userPresets = userPresets + preset
                    EternoExportPresets.saveUser(context, userPresets)
                    selectedPresetId = preset.id
                    showSave = false
                    tab = ExportTab.PRESETS
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { showSave = false }) { Text("Cancelar") } }
        )
    }
}

private fun codecHint(codec: ExportCodec): String = when (codec) {
    ExportCodec.AVC -> "Abre em qualquer celular, computador e rede social."
    ExportCodec.HEVC -> "Arquivo menor com a mesma qualidade; alguns apps antigos não abrem."
    ExportCodec.AV1 -> "Muito eficiente, mas poucos aparelhos codificam."
    ExportCodec.VP9 -> "WebM para web; não inclui a música."
    ExportCodec.MPEG4 -> "Formato antigo; normalmente só em tamanhos pequenos."
    ExportCodec.H263 -> "Formato muito antigo; normalmente só 176 × 144 ou 352 × 288."
}

@Composable
private fun StatusCard(status: EternoExportStatus) {
    Surface(color = if (status.completed) EternoColors.SuccessSurface else ExportCard,
        shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Text(status.message, color = Color.White, fontSize = 13.sp)
            if (status.running) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { status.percent / 100f },
                    modifier = Modifier.fillMaxWidth(), color = ExportAccent)
                Text("${status.percent}%" + (if (status.queued > 0)
                    " · ${status.queued} na fila" else ""), color = ExportDim, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun CompatibilityCard(
    fit: EncoderFit, supported: Boolean, dimensionProblem: String?,
    alternatives: List<ExportAlternative>, encoder: String?, enabled: Boolean,
    onPick: (ExportAlternative) -> Unit
) {
    if (dimensionProblem != null) return
    val (color, title, detail) = when {
        fit == EncoderFit.EXACT -> Triple(ExportOk, "✓ Compatível com este aparelho",
            encoder?.let { "Codificador: $it" } ?: "")
        supported -> Triple(ExportWarn, "Experimental",
            "O aparelho não garante esta combinação. Use a prévia de 5 s antes do vídeo inteiro.")
        else -> Triple(ExportBad, "Não suportado neste aparelho",
            "Escolha uma das combinações abaixo.")
    }
    Surface(color = ExportCard, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = .45f))) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = color, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            if (detail.isNotEmpty()) Text(detail, color = ExportDim, fontSize = 11.sp)
            if (alternatives.isNotEmpty()) {
                Text("Funciona neste aparelho:", color = Color.White, fontSize = 12.sp)
                ChipRow {
                    alternatives.forEach { alt ->
                        EternoOptionChip(alt.label + if (alt.fps != 30) " · ${alt.fps} FPS" else "",
                            false, enabled, fit = EncoderFit.EXACT) { onPick(alt) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: EternoExportPreset, fit: EncoderFit, selected: Boolean, recommendedBadge: Boolean,
    enabled: Boolean, onDelete: (() -> Unit)?, onClick: () -> Unit
) {
    Surface(color = if (selected) EternoColors.Selected else ExportCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (selected) 1.5.dp else 1.dp,
            if (selected) ExportAccent else EternoColors.Border),
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(preset.name, color = if (enabled) Color.White else ExportDim,
                        fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        modifier = Modifier.weight(1f, fill = false))
                    if (recommendedBadge) {
                        Spacer(Modifier.width(8.dp)); TagBadge("Recomendado", ExportAccent)
                    }
                }
                if (preset.description.isNotEmpty())
                    Text(preset.description, color = ExportDim, fontSize = 12.sp)
                Text(preset.summary(), color = ExportDim, fontSize = 11.sp)
                Text(when (fit) {
                    EncoderFit.EXACT -> "Ótima compatibilidade"
                    EncoderFit.LIKELY -> "Experimental"
                    EncoderFit.NONE -> "Não suportado neste aparelho"
                }, color = when (fit) {
                    EncoderFit.EXACT -> ExportOk
                    EncoderFit.LIKELY -> ExportWarn
                    EncoderFit.NONE -> ExportBad
                }, fontSize = 11.sp)
            }
            if (onDelete != null) {
                TextButton(onClick = onDelete, enabled = enabled) { Text("Excluir", color = ExportDim) }
            } else if (selected) {
                Icon(com.eterno.visualizer.ui.theme.EternoIcons.Check, contentDescription = "Selecionado",
                    tint = ExportAccent, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@Composable
private fun Group(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(ExportCard.copy(alpha = .55f), RoundedCornerShape(16.dp))
        .padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (title != null) SectionLabel(title)
        content()
    }
}

@Composable
private fun SectionLabel(text: String) {
    // Design 2: sentence case, no tracked caps.
    Text(text, fontSize = 14.sp, color = EternoColors.Text, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
private fun TagBadge(text: String, color: Color) {
    Text(text, color = ExportBg, fontSize = 9.sp, fontWeight = FontWeight.Bold,
        maxLines = 1, softWrap = false,
        modifier = Modifier.background(color, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp))
}

@Composable
private fun NumberField(value: String, label: String, enabled: Boolean, modifier: Modifier,
                        onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = { onChange(it.filter(Char::isDigit)) },
        label = { Text(label) }, singleLine = true, enabled = enabled, modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
}

@Composable
private fun EternoOptionChip(
    label: String, selected: Boolean, enabled: Boolean,
    badge: String? = null, fit: EncoderFit? = null, onClick: () -> Unit
) {
    val border = when {
        selected -> ExportAccent
        fit == EncoderFit.LIKELY -> ExportWarn.copy(alpha = .5f)
        else -> EternoColors.Border
    }
    Surface(shape = RoundedCornerShape(11.dp),
        color = if (selected) ExportAccent else ExportCard,
        border = BorderStroke(1.dp, border),
        modifier = Modifier.defaultMinSize(minHeight = EternoSpacing.TouchTarget)
            .clickable(enabled = enabled, onClick = onClick)) {
        Column(Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, maxLines = 1, softWrap = false,
                color = when {
                    selected -> ExportBg
                    !enabled -> ExportDim.copy(alpha = .55f)
                    else -> Color.White
                },
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 12.sp)
            val sub = badge ?: when (fit) {
                EncoderFit.LIKELY -> "experimental"
                EncoderFit.NONE -> "não suportado"
                else -> null
            }
            if (sub != null) Text(sub, maxLines = 1, softWrap = false, fontSize = 9.sp,
                color = when {
                    selected -> ExportBg.copy(alpha = .8f)
                    badge != null -> ExportAccent
                    fit == EncoderFit.LIKELY -> ExportWarn
                    else -> ExportDim
                })
        }
    }
}

@Composable
private fun TikTokOneTapCard(preset: EternoExportPreset, shareInstead: Boolean,
                             onShare: () -> Unit, enabled: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = ExportCard,
        border = BorderStroke(1.5.dp, ExportAccent),
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("TikTok em 1 toque", color = Color.White, fontSize = 17.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TagBadge("Rápido", ExportAccent)
            }
            Text("${preset.width} × ${preset.height} · ${preset.fps} FPS · só o drop (15 s) · " +
                "nome automático", color = ExportDim, fontSize = 12.sp)
            Button(onClick = if (shareInstead) onShare else onClick,
                enabled = shareInstead || enabled,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ExportAccent)) {
                Text(if (shareInstead) "Compartilhar no TikTok" else "Exportar agora",
                    color = ExportBg, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun shareVideo(context: android.content.Context, uri: android.net.Uri) {
    val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "video/*"
        putExtra(android.content.Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newRawUri("", uri)
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(android.content.Intent.createChooser(send, "Compartilhar vídeo")
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        android.widget.Toast.makeText(context, "Nenhum app para compartilhar o vídeo",
            android.widget.Toast.LENGTH_SHORT).show()
    }
}

private fun openVideo(context: android.content.Context, uri: android.net.Uri) {
    val view = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "video/*")
        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(view) }.onFailure {
        android.widget.Toast.makeText(context, "Nenhum player de vídeo encontrado",
            android.widget.Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun BatchExportCard(enabled: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = ExportCard,
        border = BorderStroke(1.dp, EternoColors.Divider), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Várias músicas → TikTok", color = Color.White, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Text("Escolha até ${EternoBatchExport.MAX_SONGS} músicas e uma pasta. Cada uma vira " +
                "um corte do drop com este mesmo visual. Pode sair do app enquanto exporta.",
                color = ExportDim, fontSize = 12.sp)
            OutlinedButton(onClick = onClick, enabled = enabled,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp),
                border = BorderStroke(1.dp, ExportAccent)) {
                Text("Escolher músicas", color = ExportAccent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** 1.54.0: several Shorts of this song, one per best moment (drops first). */
@Composable
private fun MomentsExportCard(count: Int, clipSec: Int, onCount: (Int) -> Unit, onClip: (Int) -> Unit,
                              enabled: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), color = ExportCard,
        border = BorderStroke(1.dp, EternoColors.Divider), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Vários Shorts desta música", color = Color.White, fontSize = 16.sp,
                fontWeight = FontWeight.Bold)
            Text("Acha os melhores momentos (os drops primeiro, sem repetir trecho) e exporta um Short " +
                "para cada, com este visual, o gancho e o loop. Escolha uma pasta; pode sair do app.",
                color = ExportDim, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (2..EternoTikTokExport.MAX_MOMENTS).forEach { n ->
                    EternoChip(label = "$n Shorts", selected = count == n, onClick = { onCount(n) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15, 30, 60).forEach { s ->
                    EternoChip(label = "$s s", selected = clipSec == s, onClick = { onClip(s) })
                }
            }
            OutlinedButton(onClick = onClick, enabled = enabled,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp),
                border = BorderStroke(1.dp, ExportAccent)) {
                Text("Escolher pasta e exportar", color = ExportAccent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/** Redesign: the footer shows an approximate file size (always as an estimate). */
internal object ExportSizeEstimate {
    /** Megabytes for [mbps] video over the clip, plus ~0.2 Mbps of audio. */
    fun megabytes(mbps: Double, seconds: Long): Double = (mbps + .2) * seconds.coerceAtLeast(0) / 8.0

    fun label(mbps: Double, startSec: Long?, endSec: Long?): String {
        if (startSec == null || endSec == null || endSec <= startSec || !mbps.isFinite() || mbps <= 0) return ""
        val mb = megabytes(mbps, endSec - startSec)
        return if (mb >= 1000) " · ≈ " + String.format(java.util.Locale.US, "%.1f", mb / 1024) + " GB"
            else " · ≈ " + kotlin.math.max(1, kotlin.math.round(mb).toInt()) + " MB"
    }
}

/**
 * Block 8 — the YouTube thumbnail of the Cover Stage: one 1280x720 frame drawn by the
 * same renderer as the video, with the song title on top, saved where the user picks.
 */
@Composable
private fun ThumbnailGroup(render: suspend (android.net.Uri, ThumbOptions) -> Unit, name: String, ready: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf(ThumbOptions()) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<android.net.Uri?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        if (uri != null) {
            working = true; error = null
            scope.launch {
                runCatching { render(uri, options) }
                    .onSuccess { result = uri }
                    .onFailure {
                        runCatching { context.contentResolver.delete(uri, null, null) }
                        error = "Thumbnail não gerada: " + (it.message ?: "erro")
                    }
                working = false
            }
        }
    }
    // 1.56.0: three variants for YouTube's "Test & compare", into one folder.
    var abDone by remember { mutableStateOf<String?>(null) }
    val abFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            working = true; error = null; abDone = null
            scope.launch {
                var saved = 0
                val parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,
                    android.provider.DocumentsContract.getTreeDocumentId(tree))
                for ((suffix, opts) in CoverThumbnailMath.AB_VARIANTS) {
                    val uri = runCatching {
                        android.provider.DocumentsContract.createDocument(context.contentResolver, parent,
                            "image/jpeg", CoverThumbnailMath.variantName(name, suffix))
                    }.getOrNull() ?: continue
                    runCatching { render(uri, opts) }
                        .onSuccess { saved++ }
                        .onFailure {
                            runCatching { android.provider.DocumentsContract.deleteDocument(context.contentResolver, uri) }
                            error = "Versão $suffix não gerada: " + (it.message ?: "erro")
                        }
                }
                abDone = "$saved de ${CoverThumbnailMath.AB_VARIANTS.size} versões salvas na pasta."
                working = false
            }
        }
    }
    Group("Thumbnail do YouTube · 1280×720") {
        Text("Uma imagem da própria cena, no tamanho certo para o YouTube, com o nome da música em destaque.",
            color = ExportDim, fontSize = 11.sp)
        Text("Momento", color = ExportDim, fontSize = 12.sp)
        ChipRow {
            ThumbMoment.values().forEach { m ->
                EternoOptionChip(m.label, options.moment == m, !working) { options = options.copy(moment = m) }
            }
        }
        Text(options.moment.subtitle, color = ExportDim, fontSize = 11.sp)
        Row(Modifier.fillMaxWidth().clickable(enabled = !working) { options = options.copy(title = !options.title) },
            verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = options.title, onCheckedChange = { options = options.copy(title = it) }, enabled = !working)
            Text("Título grande (nome e artista da música)", color = Color.White, fontSize = 13.sp)
        }
        if (options.title) {
            ChipRow {
                ThumbTitlePlace.values().forEach { p ->
                    EternoOptionChip(p.label, options.place == p, !working) { options = options.copy(place = p) }
                }
            }
            ChipRow {
                ThumbFont.values().forEach { f ->
                    EternoOptionChip(f.label, options.font == f, !working) { options = options.copy(font = f) }
                }
            }
        }
        Button(onClick = { saver.launch(name) }, enabled = ready && !working,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ExportAccent)) {
            Text(if (working) "Gerando thumbnail…" else "Gerar thumbnail", color = ExportBg, fontWeight = FontWeight.Bold)
        }
        OutlinedButton(onClick = { abFolder.launch(null) }, enabled = ready && !working,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp),
            border = BorderStroke(1.dp, ExportAccent)) {
            Text("3 versões para o teste A/B", color = ExportAccent, fontWeight = FontWeight.SemiBold)
        }
        Text("Para o \"Testar e comparar\" do YouTube: três thumbnails com momento, posição do título e " +
            "fonte diferentes, salvas na pasta que você escolher.", color = ExportDim, fontSize = 11.sp)
        abDone?.let { Text(it, color = ExportDim, fontSize = 12.sp) }
        if (!ready) Text("Disponível quando a análise da música terminar.", color = ExportWarn, fontSize = 11.sp)
        error?.let { Text(it, color = ExportWarn, fontSize = 12.sp) }
    }
    result?.let { uri -> ThumbnailResultDialog(uri) { result = null } }
}
