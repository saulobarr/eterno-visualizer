package com.eterno.visualizer

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/**
 * Manual edit of one phrase: text, entry and exit (trim), song part and its own
 * entrance. Uses the same saved track as preview and export (from PR #86, extended).
 */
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
    val playing = LyricsAnimator.active(track.lines, timeMs)
    fun update(l: LyricLine) = onChange(track.copy(lines = track.lines.toMutableList().also { it[index] = l }))
    fun clock(ms: Long) = StudioTransportLogic.clock(ms) + "." + ((ms % 1000) / 100)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        track.lines.forEachIndexed { i, item ->
            LyricsChip((if (item == playing) "▶ " else "") + "${i + 1} · ${item.text.take(22)}", i == index) {
                selected = i
                if (item.timed) onSeekTo(item.startMs)
            }
        }
    }
    OutlinedTextField(
        value = line.text,
        onValueChange = { typed ->
            val edited = line.copy(text = typed.take(LyricsTrack.MAX_CHARS))
            // Per-word looks are kept by word number: when words are added or removed
            // they would land on a neighbour, so they are dropped (like word times).
            update(if (edited.wordCount != line.wordCount) edited.copy(looks = null) else edited)
        },
        label = { Text("Frase ${index + 1}") },
        modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = line.translation.orEmpty(),
        onValueChange = { typed -> update(line.copy(translation = typed.replace('\n', ' ').take(LyricsTrack.MAX_CHARS).ifEmpty { null })) },
        label = { Text(if (track.translation.enabled) "Tradução" else "Tradução (ligue em Tradução para aparecer)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    if (line.timed) {
        Text("Entrada ${clock(line.startMs)} · Saída ${clock(line.endMs)}", color = EternoColors.Muted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LyricsChip("Ouvir") { onSeekTo(line.startMs) }
            LyricsChip("Entrada aqui") { onChange(track.copy(lines = LyricsParser.trim(track.lines, index, timeMs, line.endMs, songMs))) }
            LyricsChip("Saída aqui") { onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs, timeMs, songMs))) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Entrada", color = EternoColors.Text, fontSize = 12.sp, modifier = Modifier.width(56.dp))
            LyricsChip("−0,1 s") { onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs - 100, line.endMs, songMs))) }
            LyricsChip("+0,1 s") { onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs + 100, line.endMs, songMs))) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Saída", color = EternoColors.Text, fontSize = 12.sp, modifier = Modifier.width(56.dp))
            LyricsChip("−0,1 s") { onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs, line.endMs - 100, songMs))) }
            LyricsChip("+0,1 s") { onChange(track.copy(lines = LyricsParser.trim(track.lines, index, line.startMs, line.endMs + 100, songMs))) }
        }
    } else {
        LyricsChip("Marcar entrada aqui") {
            onChange(track.copy(enabled = true, lines = LyricsParser.mark(track.lines, index, timeMs, songMs)))
        }
    }
    // Word timing: tap each word as it is sung (or keep the estimate / Enhanced LRC times).
    var wordCursor by remember(index) { mutableIntStateOf(0) }
    val words = LyricsTools.words(line.text)
    if (words.size > 1) {
        Text(if (line.hasWordTimes) "Tempo das palavras: marcado" else "Tempo das palavras: estimado",
            color = EternoColors.Muted, fontSize = 11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val starts = LyricsTools.wordStarts(line)
            words.forEachIndexed { k, w ->
                LyricsChip(w.trim('*') + (if (line.hasWordTimes) " " + clock(starts[k]).substringAfterLast(':') else ""),
                    k == wordCursor) { wordCursor = k; if (line.timed) onSeekTo(starts[k]) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                onChange(track.copy(enabled = true, lines = LyricsParser.markWord(track.lines, index, wordCursor, timeMs)))
                wordCursor = (wordCursor + 1).coerceAtMost(words.lastIndex)
            }, colors = ButtonDefaults.buttonColors(containerColor = EternoColors.Accent, contentColor = EternoColors.OnAccent)) {
                Text("MARCAR “${words.getOrElse(wordCursor) { "" }.trim('*').take(14)}”")
            }
            if (line.hasWordTimes) LyricsChip("Voltar ao estimado") {
                onChange(track.copy(lines = LyricsParser.clearWords(track.lines, index))); wordCursor = 0
            }
        }
        Text("Dê play antes da frase e toque MARCAR no início de cada palavra. O karaokê e “Seguir as palavras cantadas” passam a usar esses tempos.",
            color = EternoColors.Muted, fontSize = 11.sp)
    }
    Text("Parte da música", color = EternoColors.Muted, fontSize = 11.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LyricRole.values().forEach { r -> LyricsChip(r.label, track.roleOf(line) == r) { update(line.copy(role = r)) } }
    }
    Text("Entrada desta frase", color = EternoColors.Muted, fontSize = 11.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LyricsChip("Igual às outras", line.move == null) { update(line.copy(move = null)) }
        LyricMove.values().filter { it != LyricMove.NONE }.forEach { m -> LyricsChip(m.label, line.move == m) { update(line.copy(move = m)) } }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LyricsChip("Apagar esta frase") {
            onChange(track.copy(lines = track.lines.filterIndexed { i, _ -> i != index })); selected = (index - 1).coerceAtLeast(0)
        }
        LyricsChip("Nova frase depois") {
            val start = if (line.timed) line.endMs else -1L
            val added = LyricLine(start, if (start >= 0) start + 2000 else -1L, "Nova frase")
            onChange(track.copy(lines = track.lines.toMutableList().also { it.add(index + 1, added) })); selected = index + 1
        }
    }
}
