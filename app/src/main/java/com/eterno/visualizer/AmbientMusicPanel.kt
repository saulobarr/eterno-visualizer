package com.eterno.visualizer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Collapsible section used by every Ambient tab (keeps each screen short). */
@Composable
internal fun AmbientSection(title: String, initiallyOpen: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var open by rememberSaveable(title) { mutableStateOf(initiallyOpen) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(EternoColors.Card)
        .border(1.dp, EternoColors.Border, RoundedCornerShape(12.dp))) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = EternoColors.Text)
            Text(if (open) "–" else "+", fontSize = 20.sp, color = EternoColors.Muted)
        }
        if (open) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Waveform(peaks: FloatArray?, progress: Float, trimStart: Float, trimEnd: Float, onSeek: (Float) -> Unit) {
    val accent = EternoColors.Accent; val muted = EternoColors.Muted; val track = EternoColors.Track
    Box(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(8.dp)).background(EternoColors.Elevated)) {
        Canvas(Modifier.fillMaxSize().pointerSeek(onSeek)) {
            val n = peaks?.size ?: 0
            drawRect(track.copy(alpha = .35f), topLeft = Offset(0f, 0f),
                size = androidx.compose.ui.geometry.Size(size.width * trimStart, size.height))
            drawRect(track.copy(alpha = .35f), topLeft = Offset(size.width * trimEnd, 0f),
                size = androidx.compose.ui.geometry.Size(size.width * (1f - trimEnd), size.height))
            if (n > 0) {
                val bw = size.width / n
                for (i in 0 until n) {
                    val h = (peaks!![i] * size.height * .9f).coerceAtLeast(1.5f)
                    val x = i * bw
                    val inside = x / size.width in trimStart..trimEnd
                    drawRect(if (x / size.width <= progress && inside) accent else if (inside) muted else muted.copy(alpha = .35f),
                        topLeft = Offset(x, (size.height - h) / 2f), size = androidx.compose.ui.geometry.Size(maxOf(1f, bw * .7f), h))
                }
            }
            drawLine(androidx.compose.ui.graphics.Color.White, Offset(size.width * progress, 0f), Offset(size.width * progress, size.height), 2f)
        }
        if (peaks == null) Text("Lendo forma de onda…", Modifier.align(Alignment.Center), fontSize = 12.sp, color = EternoColors.Muted)
    }
}

/** Tap or drag on the waveform seeks (fraction 0..1 of the file). */
private fun Modifier.pointerSeek(onSeek: (Float) -> Unit): Modifier = this.pointerInput(Unit) {
    detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) }
}.pointerInput("drag") {
    detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / size.width).coerceIn(0f, 1f)) }
}

private fun Modifier.verticalScrollCompat(): Modifier = composed { verticalScroll(rememberScrollState()) }

@Composable
private fun TrackRow(index: Int, t: AmbientTrack, selected: Boolean, checked: Boolean, active: Boolean,
                     onSelect: () -> Unit, onCheck: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
        .background(if (selected) EternoColors.Selected else EternoColors.Surface)
        .border(1.dp, if (active) EternoColors.Accent else EternoColors.Border, RoundedCornerShape(8.dp))
        .clickable(onClick = onSelect).padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onCheck)
        Text("%02d".format(index + 1), fontSize = 12.sp, color = if (active) EternoColors.Accent else EternoColors.Muted)
        Spacer(Modifier.width(8.dp))
        Text(t.title, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = EternoColors.Text)
        Text(if (t.durationUs > 0) AmbientPlaylistPlan.clock(t.durationUs) else "…", fontSize = 12.sp, color = EternoColors.Muted)
        Spacer(Modifier.width(6.dp))
    }
}

/**
 * The Música tab: playlist (many files or one pre-mixed file with chapters),
 * per-song trim/volume/fades, waveform navigation, YouTube timestamps.
 */
@Composable
internal fun AmbientMusicPanel(cfg: AmbientConfig, onChange: (AmbientConfig) -> Unit, playback: AmbientPlayback,
                               positionUs: Long, onAddFiles: () -> Unit, onReplace: (String) -> Unit) {
    val ctx = LocalContext.current
    var selectedId by remember { mutableStateOf(cfg.playlist.firstOrNull()?.id) }
    var checked by remember { mutableStateOf(setOf<String>()) }
    var library by remember { mutableStateOf<List<LocalTrack>?>(null) }
    var libraryPick by remember { mutableStateOf(setOf<Long>()) }
    var libraryMessage by remember { mutableStateOf("") }
    val segments = remember(cfg.playlist, cfg.markers, cfg.gapMs) { AmbientPlaylistPlan.segments(cfg.playlist, cfg.markers, cfg.gapMs) }
    val total = if (cfg.playlist.size == 1) cfg.playlist[0].durationUs else AmbientPlaylistPlan.totalUs(cfg.playlist, cfg.gapMs)
    val active = AmbientPlaylistPlan.activeIndex(segments, positionUs)
    fun set(list: List<AmbientTrack>) = onChange(cfg.copy(playlist = list))

    AmbientSection("Playlist · ${cfg.playlist.size} música(s) · ${AmbientPlaylistPlan.clock(total)}", initiallyOpen = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onAddFiles) { Text("Adicionar arquivos") }
            OutlinedButton(onClick = { libraryMessage = "Carregando biblioteca…"; library = emptyList() }) { Text("Biblioteca do celular") }
        }
        if (library != null) {
            LaunchedEffect(Unit) {
                val found = withContext(Dispatchers.IO) { runCatching { MusicLibrary.query(ctx) }.getOrNull() }
                library = found ?: emptyList()
                libraryMessage = if (found == null) "Sem permissão para ler a biblioteca. Abra a aba Músicas do app uma vez para conceder."
                    else "${found.size} músicas encontradas. Marque e toque em Adicionar."
            }
            Text(libraryMessage, fontSize = 12.sp, color = EternoColors.Muted)
            Column(Modifier.heightIn(max = 260.dp).verticalScrollCompat()) {
                library!!.take(500).forEach { lt ->
                    Row(Modifier.fillMaxWidth().clickable {
                        libraryPick = if (lt.id in libraryPick) libraryPick - lt.id else libraryPick + lt.id
                    }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = lt.id in libraryPick, onCheckedChange = { on -> libraryPick = if (on) libraryPick + lt.id else libraryPick - lt.id })
                        Column(Modifier.weight(1f)) {
                            Text(lt.title, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = EternoColors.Text)
                            Text(lt.artist, fontSize = 11.sp, color = EternoColors.Muted, maxLines = 1)
                        }
                        Text(AmbientPlaylistPlan.clock(lt.durationMs * 1000), fontSize = 11.sp, color = EternoColors.Muted)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = libraryPick.isNotEmpty(), onClick = {
                    val picked = library!!.filter { it.id in libraryPick }
                    val durations = picked.associate { it.uriString to it.durationMs * 1000 }
                    set(AmbientPlaylistEdit.add(cfg.playlist, picked.map { it.uriString to it.title }) { durations[it] ?: 0L })
                    libraryPick = emptySet(); library = null
                }) { Text("Adicionar ${libraryPick.size}") }
                OutlinedButton(onClick = { library = null; libraryPick = emptySet() }) { Text("Fechar") }
            }
        }
        if (cfg.playlist.isEmpty()) Text("Adicione várias músicas, ou um único arquivo já mixado (depois marque os capítulos abaixo).",
            fontSize = 12.sp, color = EternoColors.Muted)
        cfg.playlist.forEachIndexed { i, t ->
            TrackRow(i, t, t.id == selectedId, t.id in checked, playback.playing && i == active,
                onSelect = { selectedId = t.id }, onCheck = { on -> checked = if (on) checked + t.id else checked - t.id })
        }
        if (checked.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { set(AmbientPlaylistEdit.remove(cfg.playlist, checked)); checked = emptySet() }) {
                Text("Remover ${checked.size} selecionada(s)") }
            TextButton(onClick = { checked = emptySet() }) { Text("Limpar seleção") }
        }
        if (cfg.playlist.size > 1) {
            AmbientSlider("Intervalo entre músicas (s)", cfg.gapMs / 1000f, 0f..5f) { onChange(cfg.copy(gapMs = (it * 1000).roundToInt())) }
        }
    }

    val t = cfg.playlist.firstOrNull { it.id == selectedId } ?: cfg.playlist.firstOrNull()
    if (t != null) AmbientSection("Editar: ${t.title}", initiallyOpen = true) {
        val i = cfg.playlist.indexOf(t)
        var peaks by remember(t.uri) { mutableStateOf<FloatArray?>(null) }
        LaunchedEffect(t.uri) { peaks = withContext(Dispatchers.IO) { AmbientWaveform.peaks(ctx, t.uri) } }
        val dur = t.sourceDurationUs.coerceAtLeast(1L)
        val local = if (i == active && positionUs > 0) (segments.getOrNull(i)?.let { positionUs - it.startUs } ?: 0L) + t.startUs else t.startUs
        Waveform(peaks, local.toFloat() / dur, t.startUs.toFloat() / dur, (t.effectiveEndUs.toFloat() / dur).coerceIn(0f, 1f)) { f ->
            val target = (f * dur).toLong().coerceIn(t.startUs, t.effectiveEndUs)
            val seg = segments.getOrNull(i); if (seg != null) playback.seekGlobal(seg.startUs + target - t.startUs)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = { playback.playTrack(i) }) { Text("Ouvir esta") }
            OutlinedButton(enabled = i > 0, onClick = { set(AmbientPlaylistEdit.move(cfg.playlist, t.id, -1)) }) { Text("Subir") }
            OutlinedButton(enabled = i < cfg.playlist.lastIndex, onClick = { set(AmbientPlaylistEdit.move(cfg.playlist, t.id, +1)) }) { Text("Descer") }
        }
        AmbientField("Nome na lista", t.title) { set(AmbientPlaylistEdit.update(cfg.playlist, t.copy(title = it.take(120)))) }
        if (t.sourceDurationUs > 0) {
            val sec = t.sourceDurationUs / 1e6f
            Text("Corte: ${AmbientPlaylistPlan.clock(t.startUs)} – ${AmbientPlaylistPlan.clock(t.effectiveEndUs)} (${AmbientPlaylistPlan.clock(t.durationUs)})",
                fontSize = 12.sp, color = EternoColors.Text)
            RangeSlider(value = (t.startUs / 1e6f)..(t.effectiveEndUs / 1e6f), valueRange = 0f..sec, onValueChange = { r ->
                val s = (r.start * 1e6).toLong(); val e = (r.endInclusive * 1e6).toLong()
                if (e - s >= 1_000_000L) set(AmbientPlaylistEdit.update(cfg.playlist, t.copy(startUs = s, endUs = if (e >= t.sourceDurationUs - 50_000) 0L else e)))
            })
        }
        AmbientSlider("Volume", t.volume, 0f..2f) { set(AmbientPlaylistEdit.update(cfg.playlist, t.copy(volume = it))) }
        AmbientSlider("Fade in (s)", t.fadeInMs / 1000f, 0f..10f) { set(AmbientPlaylistEdit.update(cfg.playlist, t.copy(fadeInMs = (it * 1000).roundToInt()))) }
        AmbientSlider("Fade out (s)", t.fadeOutMs / 1000f, 0f..10f) { set(AmbientPlaylistEdit.update(cfg.playlist, t.copy(fadeOutMs = (it * 1000).roundToInt()))) }
        Text("Volume acima de 100% e fades valem no MP4; a prévia toca no máximo em 100% e sem fades.", fontSize = 11.sp, color = EternoColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onReplace(t.id) }) { Text("Substituir arquivo") }
            OutlinedButton(onClick = { set(AmbientPlaylistEdit.remove(cfg.playlist, setOf(t.id))); selectedId = null }) { Text("Remover") }
        }
    }

    if (cfg.playlist.size == 1) AmbientSection("Capítulos do arquivo mixado") {
        Text("Uma linha por música: \"0:00 Título\". Elas viram a lista do vídeo, o destaque e os timestamps.", fontSize = 12.sp, color = EternoColors.Muted)
        var text by remember { mutableStateOf(cfg.markers.joinToString("\n") { AmbientPlaylistPlan.clock(it.startMs * 1000) + " " + it.title }) }
        AmbientField("Capítulos", text, false) { text = it; onChange(cfg.copy(markers = AmbientPlaylistPlan.parseMarkers(it))) }
    }

    AmbientSection("Lista do vídeo e timestamps do YouTube") {
        AmbientToggle("A lista do vídeo segue a playlist", cfg.autoTracklist) { onChange(cfg.copy(autoTracklist = it)) }
        val stamps = AmbientPlaylistPlan.youtubeTimestamps(segments)
        if (stamps.isBlank()) Text("Adicione músicas para gerar os timestamps.", fontSize = 12.sp, color = EternoColors.Muted)
        else {
            Text(stamps, fontSize = 12.sp, color = EternoColors.Text)
            Button(onClick = {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Timestamps", stamps))
            }) { Text("Copiar timestamps") }
        }
    }
}
