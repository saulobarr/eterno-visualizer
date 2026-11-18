package com.eterno.visualizer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eterno.visualizer.ui.theme.EternoColors

/** Phrase selection and trimming use the same saved track as preview and export. */
@Composable
internal fun LyricsLineEditor(
    track: LyricsTrack,
    timeMs: Long,
    songMs: Long,
    onSeekTo: (Long) -> Unit,
    onChange: (LyricsTrack) -> Unit
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val index = selected.coerceIn(0, track.lines.lastIndex.coerceAtLeast(0))
    val line = track.lines.getOrNull(index) ?: return
    Text("Editar frases", color = EternoColors.Text)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        track.lines.forEachIndexed { i, item ->
            FilterChip(
                selected = i == index,
                onClick = {
                    selected = i
                    if (item.timed) onSeekTo(item.startMs)
                },
                label = { Text("${i + 1} · ${item.text.take(24)}") }
            )
        }
    }
    OutlinedTextField(
        value = line.text,
        onValueChange = { text ->
            val lines = track.lines.toMutableList()
            lines[index] = line.copy(text = text.take(LyricsTrack.MAX_CHARS))
            onChange(track.copy(lines = lines))
        },
        label = { Text("Frase ${index + 1}") },
        modifier = Modifier.fillMaxWidth()
    )
    if (line.timed) {
        Text("Entrada ${StudioTransportLogic.clock(line.startMs)} · Saída ${StudioTransportLogic.clock(line.endMs)}",
            color = EternoColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onSeekTo(line.startMs) }) { Text("Ouvir frase") }
            TextButton(onClick = {
                onChange(track.copy(lines = LyricsParser.trim(track.lines, index, timeMs, line.endMs, songMs)))
            }) { Text("Entrada aqui") }
            TextButton(onClick = {
                onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs, timeMs, songMs)))
            }) { Text("Saída aqui") }
        }
        Text("Entrada", color = EternoColors.Muted)
        Row {
            TextButton(onClick = {
                onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs - 100, line.endMs, songMs)))
            }) { Text("−0,1 s") }
            TextButton(onClick = {
                onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs + 100, line.endMs, songMs)))
            }) { Text("+0,1 s") }
        }
        Text("Saída", color = EternoColors.Muted)
        Row {
            TextButton(onClick = {
                onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs, line.endMs - 100, songMs)))
            }) { Text("−0,1 s") }
            TextButton(onClick = {
                onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs, line.endMs + 100, songMs)))
            }) { Text("+0,1 s") }
        }
    } else {
        TextButton(onClick = {
            onChange(track.copy(enabled = true,
                lines = LyricsParser.mark(track.lines, index, timeMs, songMs)))
        }) { Text("Marcar entrada aqui") }
    }
}
