package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.LyricsTimeline.Snap
import com.eterno.visualizer.ui.components.EternoBrush
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.rememberEternoHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragMode { NONE, MOVE, TRIM_START, TRIM_END, WORD, PAN }

/**
 * L2.1 — every phrase is a block on the song's timeline: drag to move, drag an edge
 * to trim (both snap to beat, half beat or bar), pinch to zoom, tap a selected block
 * to open its words and drag them. Long-press adds blocks to the selection.
 * Every edit goes through [set] (same history, autosave and renderer as the rest).
 */
@Composable
internal fun LyricsBlockTimeline(
    track: LyricsTrack, timeMs: Long, songMs: Long, beatGridUs: () -> LongArray,
    onSeekTo: (Long) -> Unit, set: (LyricsTrack) -> Unit,
) {
    val haptics = rememberEternoHaptics()
    // Interaction design: the gesture tip disappears after the first real drag (kept on this phone).
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("lyrics_studio", android.content.Context.MODE_PRIVATE) }
    var tipSeen by remember { mutableStateOf(prefs.getBoolean("timelineTipSeen", false)) }
    val measurer = rememberTextMeasurer()
    val touchSlop = LocalViewConfiguration.current.touchSlop
    var view by remember(songMs) { mutableStateOf(LyricsTimeline.initialView(timeMs, songMs)) }
    var selected by remember { mutableStateOf(emptySet<Int>()) }
    var open by remember { mutableIntStateOf(-1) }
    // L2.4: the word picked inside the open phrase (its own colour/size).
    var pickedWord by remember { mutableIntStateOf(-1) }
    var snap by remember { mutableStateOf(Snap.BEAT) }
    var multi by remember { mutableStateOf(false) }
    var interacting by remember { mutableStateOf(false) }
    val grid = remember(songMs, track.lines.size) { beatGridUs() }

    // Selection indices may go stale when lines are removed elsewhere.
    val lines = track.lines
    if (selected.any { it !in lines.indices }) selected = selected.filter { it in lines.indices }.toSet()
    if (open !in lines.indices) open = -1
    if (open < 0 || pickedWord >= (lines.getOrNull(open)?.wordCount ?: 0)) pickedWord = -1

    // Follow the playhead while playing and not touching.
    LaunchedEffect(timeMs) { if (!interacting) view = LyricsTimeline.follow(view, timeMs, songMs) }

    val cur by rememberUpdatedState(track)
    val curTime by rememberUpdatedState(timeMs)
    val curSnap by rememberUpdatedState(snap)
    val curGrid by rememberUpdatedState(grid)
    val curSelected by rememberUpdatedState(selected)
    val curOpen by rememberUpdatedState(open)
    val curMulti by rememberUpdatedState(multi)
    val lanes = remember(lines) { LyricsTimeline.lanes(lines) }
    val curLanes by rememberUpdatedState(lanes)

    val accent = EternoColors.Accent; val live = EternoColors.Live; val soft = EternoColors.AccentSoft
    val textColor = EternoColors.Text; val muted = EternoColors.Muted
    val chorusFill = EternoColors.Accent.copy(alpha = .30f); val verseFill = EternoColors.Elevated

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Encaixe", color = muted, fontSize = 11.sp)
            Snap.values().forEach { s -> EternoChip(s.label, snap == s, { snap = s }) }
            Box(Modifier.size(1.dp, 20.dp).background(EternoColors.Border))
            EternoChip("Selecionar vários", multi, { multi = !multi; if (!multi && selected.size > 1) selected = selected.take(1).toSet() })
        }
        Box(Modifier.fillMaxWidth().height(136.dp).clip(RoundedCornerShape(14.dp))
            .background(EternoColors.Surface).border(1.dp, EternoColors.Border, RoundedCornerShape(14.dp))
            .semantics { contentDescription = "Linha do tempo da letra" }
            .pointerInput(songMs) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // The zoom icons own the top-right corner: leave those touches to them.
                    if (down.position.x > size.width - 132 * density && down.position.y < 48 * density) return@awaitEachGesture
                    interacting = true
                    val w = size.width.toFloat()
                    val v0 = view
                    val snapshot = cur.lines
                    val ls = curLanes
                    val dp = density
                    val laneOf = { y: Float -> if (y > 82 * dp) 1 else 0 }
                    val downMs = v0.timeAt(down.position.x, w)
                    val slopMs = (10 * dp / w * v0.spanMs).toLong()
                    val edgeMs = (16 * dp / w * v0.spanMs).toLong()
                    // The selected block's handles win over everything else (no grabbing the neighbour).
                    val edge = if (curOpen < 0) LyricsTimeline.edgeAt(snapshot, curSelected.filter { ls.getOrElse(it) { 0 } == laneOf(down.position.y) }.toSet(), downMs, edgeMs) else null
                    val hit = edge?.first ?: LyricsTimeline.blockAt(snapshot, ls, downMs, laneOf(down.position.y), slopMs)
                    var wordIndex = -1
                    var mode = when {
                        edge != null -> if (edge.second) DragMode.TRIM_START else DragMode.TRIM_END
                        hit < 0 -> DragMode.PAN
                        hit == curOpen -> {
                            val starts = LyricsTools.wordStarts(snapshot[hit])
                            wordIndex = starts.indices.minByOrNull { abs(starts[it] - downMs) } ?: -1
                            if (wordIndex > 0 && abs(starts[wordIndex] - downMs) <= edgeMs) DragMode.WORD else DragMode.MOVE
                        }
                        hit in curSelected && abs(downMs - snapshot[hit].startMs) <= edgeMs -> DragMode.TRIM_START
                        hit in curSelected && abs(downMs - snapshot[hit].endMs) <= edgeMs -> DragMode.TRIM_END
                        else -> DragMode.MOVE
                    }
                    val toleranceMs = (14 * dp / w * v0.spanMs).toLong()
                    val dragSel = if (hit in curSelected) curSelected else setOf(hit)
                    var moved = false
                    var lastSnapped = Long.MIN_VALUE
                    val startedAt = down.uptimeMillis
                    var pinch = false
                    var lastUptime = startedAt
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.let { lastUptime = it.uptimeMillis }
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            // Pinch: zoom around the fingers, never edit at the same time.
                            pinch = true
                            val z = event.calculateZoom()
                            val c = event.calculateCentroid(useCurrent = true)
                            if (z != 1f && c != Offset.Unspecified) {
                                view = LyricsTimeline.zoom(view, view.timeAt(c.x, w), z, songMs)
                            }
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        if (pinch) { event.changes.forEach { it.consume() }; continue }
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        val dx = ch.position.x - down.position.x
                        if (!moved && abs(dx) > touchSlop) {
                            moved = true
                            if (!tipSeen && mode != DragMode.PAN) { tipSeen = true; prefs.edit().putBoolean("timelineTipSeen", true).apply() }
                        }
                        if (moved) {
                            val deltaMs = (dx / w * v0.spanMs).toLong()
                            val edited = when (mode) {
                                DragMode.MOVE -> LyricsTimeline.move(snapshot, dragSel, hit, deltaMs, songMs, curGrid, curSnap, toleranceMs)
                                DragMode.TRIM_START -> LyricsTimeline.trimStart(snapshot, hit, snapshot[hit].startMs + deltaMs, curGrid, curSnap, toleranceMs)
                                DragMode.TRIM_END -> LyricsTimeline.trimEnd(snapshot, hit, snapshot[hit].endMs + deltaMs, songMs, curGrid, curSnap, toleranceMs)
                                DragMode.WORD -> LyricsTimeline.moveWord(snapshot, hit, wordIndex, downMs + deltaMs)
                                DragMode.PAN -> { view = LyricsTimeline.pan(v0, -deltaMs, songMs); null }
                                DragMode.NONE -> null
                            }
                            if (edited != null) {
                                if (mode == DragMode.MOVE && hit !in curSelected) selected = dragSel
                                val probe = edited[hit].let { if (mode == DragMode.TRIM_END) it.endMs else it.startMs }
                                // A light tick each time the block clicks onto a new grid line.
                                if (curSnap != Snap.OFF && probe != lastSnapped &&
                                    LyricsTimeline.candidates(probe, curGrid, curSnap).any { it == probe }) haptics.tick()
                                lastSnapped = probe
                                set(cur.copy(lines = edited))
                            }
                        }
                        ch.consume()
                    }
                    if (!moved && !pinch) {
                        val held = lastUptime - startedAt > 450L
                        when {
                            hit < 0 -> { selected = emptySet(); open = -1; onSeekTo(downMs.coerceAtLeast(0L)) }
                            curMulti || held -> {
                                haptics.tick()
                                selected = if (hit in curSelected) curSelected - hit else curSelected + hit
                                open = -1
                            }
                            curSelected == setOf(hit) -> {
                                haptics.tick()
                                if (curOpen == hit) {
                                    // Open phrase: a tap picks the word under the finger (L2.4).
                                    val w = LyricsTimeline.wordAt(snapshot[hit], downMs)
                                    pickedWord = if (w == pickedWord) -1 else w
                                } else { open = hit; pickedWord = -1; view = LyricsTimeline.fit(snapshot[hit], songMs) }
                            }
                            else -> { selected = setOf(hit); open = -1; onSeekTo(snapshot[hit].startMs) }
                        }
                    }
                    mode = DragMode.NONE
                    interacting = false
                }
            }) {
            Canvas(Modifier.fillMaxWidth().height(136.dp)) {
                val w = size.width
                val v = view
                val rulerH = 20.dp.toPx()
                val lane0Top = 26.dp.toPx(); val lane0H = 52.dp.toPx()
                val lane1Top = 86.dp.toPx(); val lane1H = 30.dp.toPx()
                // Beat grid: bars brighter; thin beats only when there is room.
                if (grid.size > 1) {
                    val beatPx = (grid[1] - grid[0]) / 1000f / v.spanMs * w
                    for (k in grid.indices) {
                        val t = grid[k] / 1000L
                        if (t < v.startMs || t > v.endMs) continue
                        val bar = k % 4 == 0
                        if (!bar && beatPx < 7.dp.toPx()) continue
                        val x = v.xOf(t, w)
                        drawLine(if (bar) EternoColors.Border else EternoColors.Divider, Offset(x, if (bar) 4.dp.toPx() else rulerH - 6.dp.toPx()),
                            Offset(x, size.height), strokeWidth = if (bar) 1.2f else .8f)
                    }
                }
                // Second labels on the ruler.
                val steps = longArrayOf(1_000, 2_000, 5_000, 10_000, 15_000, 30_000, 60_000)
                val step = steps.firstOrNull { it / v.spanMs.toFloat() * w >= 56.dp.toPx() } ?: 60_000
                var t = (v.startMs / step) * step
                while (t <= v.endMs) {
                    if (t >= v.startMs) {
                        val label = measurer.measure("%d:%02d".format(t / 60_000, (t / 1000) % 60),
                            TextStyle(color = muted, fontSize = 9.sp))
                        drawText(label, topLeft = Offset(v.xOf(t, w) + 3.dp.toPx(), 3.dp.toPx()))
                    }
                    t += step
                }
                // Blocks.
                val r = CornerRadius(8.dp.toPx())
                for (i in lines.indices) {
                    val l = lines[i]
                    if (!l.timed || l.endMs < v.startMs || l.startMs > v.endMs) continue
                    val x0 = v.xOf(l.startMs, w); val x1 = v.xOf(l.endMs, w)
                    val top = if (lanes[i] == 1) lane1Top else lane0Top
                    val h = if (lanes[i] == 1) lane1H else lane0H
                    val bw = (x1 - x0).coerceAtLeast(3f)
                    val sel = i in selected
                    val fill = if (track.roleOf(l) == LyricRole.CHORUS) chorusFill else verseFill
                    drawRoundRect(fill, Offset(x0, top), Size(bw, h), r)
                    if (sel) drawRoundRect(EternoBrush.Signature, Offset(x0, top), Size(bw, h), r, style = Stroke(2.dp.toPx()))
                    else drawRoundRect(EternoColors.Border, Offset(x0, top), Size(bw, h), r, style = Stroke(1f))
                    if (sel && i != open) {
                        // Trim handles.
                        val hh = h * .5f
                        drawRoundRect(soft, Offset(x0 + 2.dp.toPx(), top + (h - hh) / 2), Size(3.dp.toPx(), hh), CornerRadius(2f))
                        drawRoundRect(soft, Offset(x1 - 5.dp.toPx(), top + (h - hh) / 2), Size(3.dp.toPx(), hh), CornerRadius(2f))
                    }
                    clipRect(x0 + 6.dp.toPx(), top, x1 - 6.dp.toPx(), top + h) {
                        if (i == open) {
                            // Open phrase: each word at its own start, with a cyan tick to drag.
                            val ws = l.text.split(' ').filter { it.isNotEmpty() }
                            val starts = LyricsTools.wordStarts(l)
                            for (k in ws.indices) {
                                val wx = v.xOf(starts.getOrElse(k) { l.startMs }, w)
                                val next = if (k + 1 < ws.size) v.xOf(starts.getOrElse(k + 1) { l.endMs }, w) else x1
                                if (k == pickedWord) drawRoundRect(accent.copy(alpha = .35f), Offset(wx + 1.dp.toPx(), top + 4.dp.toPx()),
                                    Size((next - wx - 2.dp.toPx()).coerceAtLeast(2f), h - 8.dp.toPx()), CornerRadius(5.dp.toPx()))
                                if (k > 0) drawLine(live, Offset(wx, top + 3.dp.toPx()), Offset(wx, top + h - 3.dp.toPx()), 2.dp.toPx())
                                val tx = maxOf(wx + 4.dp.toPx(), x0 + 8.dp.toPx())   // first word clears the block edge
                                val maxW = (next - tx - 2.dp.toPx()).roundToInt()
                                val own = l.looks?.get(k)?.takeIf { it.color != 0 }?.let { Color(it.color) } ?: textColor
                                if (maxW > 8) drawText(measurer.measure(ws[k], TextStyle(color = own, fontSize = 11.sp,
                                    fontWeight = if (l.looks?.containsKey(k) == true) FontWeight.Bold else FontWeight.Normal),
                                    overflow = TextOverflow.Clip, maxLines = 1, constraints = Constraints(maxWidth = maxW)),
                                    topLeft = Offset(tx, top + h / 2 - 7.dp.toPx()))
                            }
                        } else if (bw > (if (lanes[i] == 1) 14 else 24).dp.toPx()) {
                            val label = measurer.measure(l.text, TextStyle(color = textColor, fontSize = if (lanes[i] == 1) 10.sp else 12.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal),
                                overflow = TextOverflow.Ellipsis, maxLines = if (lanes[i] == 1) 1 else 2,
                                constraints = Constraints(maxWidth = (bw - 14.dp.toPx()).roundToInt().coerceAtLeast(1)))
                            drawText(label, topLeft = Offset(x0 + 7.dp.toPx(), top + (h - label.size.height) / 2))
                        }
                    }
                }
                // Playhead.
                if (timeMs in v.startMs..v.endMs) {
                    val x = v.xOf(timeMs, w)
                    drawLine(live, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
                    drawPath(Path().apply { moveTo(x - 5.dp.toPx(), 0f); lineTo(x + 5.dp.toPx(), 0f); lineTo(x, 7.dp.toPx()); close() }, live)
                }
            }
            // Zoom close to the gesture (alternative to the pinch), top-right corner.
            Row(Modifier.align(Alignment.TopEnd).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                TimelineIcon("−", "Afastar") { view = LyricsTimeline.zoom(view, timeMs, .6f, songMs) }
                TimelineIcon("+", "Aproximar") { view = LyricsTimeline.zoom(view, timeMs, 1.6f, songMs) }
                TimelineIcon("⌖", "Ir para o cursor") {
                    view = LyricsTimeline.clampView(LyricsTimeline.View(timeMs - view.spanMs / 3, timeMs - view.spanMs / 3 + view.spanMs), songMs)
                }
            }
        }
        // Selection details and actions.
        val single = selected.singleOrNull()?.let { lines.getOrNull(it) }
        if (selected.isEmpty()) {
            val untimed = lines.count { !it.timed }
            Text((if (untimed == 1) "1 linha ainda sem tempo: marque com MARCAR abaixo. "
                else if (untimed > 1) "$untimed linhas ainda sem tempo: marque com MARCAR abaixo. " else "") +
                (if (tipSeen) "Toque num bloco para editar." else
                "Arraste um bloco para mover, a borda para aparar. Toque duas vezes para abrir as palavras."),
                color = muted, fontSize = 12.sp, lineHeight = 17.sp)
        } else {
            if (single != null) Text("Início " + clock(single.startMs) + " · Fim " + clock(single.endMs) +
                " · " + "%.2f s".format((single.endMs - single.startMs) / 1000f) +
                if (open >= 0) " · arraste as marcas ciano para o tempo, toque numa palavra para a cor e o tamanho" else "",
                color = soft, fontSize = 11.sp)
            else Text("${selected.size} blocos selecionados: movem juntos", color = soft, fontSize = 11.sp)
            val wordLine = lines.getOrNull(open)
            if (wordLine != null && pickedWord >= 0) {
                val words = wordLine.text.split(' ').filter { it.isNotEmpty() }
                val current = wordLine.looks?.get(pickedWord) ?: WordLook()
                fun setLook(l: WordLook) = set(track.copy(lines = LyricsTimeline.setWordLook(lines, open, pickedWord, l)))
                Text("Palavra “" + words.getOrElse(pickedWord) { "" } + "”: cor e tamanho só dela", color = textColor, fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    WORD_COLORS.forEach { c ->
                        val on = current.color == c
                        Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp))
                            .background(if (c == 0) EternoColors.Surface else Color(c))
                            .border(if (on) 2.dp else 1.dp, if (on) live else EternoColors.Border, RoundedCornerShape(15.dp))
                            .clickable { haptics.tick(); setLook(current.copy(color = c)) }
                            .semantics { contentDescription = if (c == 0) "Cor da linha" else "Cor da palavra" },
                            contentAlignment = Alignment.Center) {
                            if (c == 0) Text("—", color = muted, fontSize = 12.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(.8f, 1f, 1.25f, 1.5f).forEach { z ->
                        EternoChip("×" + (if (z == 1f) "1" else z.toString().replace('.', ',')), kotlin.math.abs(current.size - z) < .01f,
                            { setLook(current.copy(size = z)) })
                    }
                    if (!current.isDefault) EternoChip("Limpar", false, { setLook(WordLook()) })
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                fun apply(newLines: List<LyricLine>) { set(track.copy(lines = newLines)) }
                listOf(-50L, -10L, 10L, 50L).forEach { d ->
                    ActionChip((if (d > 0) "+" else "−") + abs(d) + " ms") { apply(LyricsTimeline.nudge(lines, selected, d, songMs)) }
                }
                if (single != null) {
                    val i = selected.first()
                    val canSplit = timeMs > single.startMs && timeMs < single.endMs && single.wordCount > 1
                    ActionChip("Dividir no cursor", canSplit) {
                        apply(LyricsTimeline.split(lines, i, timeMs)); selected = setOf(i); open = -1
                    }
                }
                if (open >= 0) ActionChip("Fechar palavras") {
                    view = LyricsTimeline.zoom(view, lines.getOrNull(open)?.startMs ?: timeMs, .5f, songMs); open = -1; pickedWord = -1
                }
                ActionChip("Duplicar") {
                    val (out, copies) = LyricsTimeline.duplicate(lines, selected, songMs)
                    apply(out); selected = copies; open = -1
                }
                ActionChip("Apagar", danger = true) {
                    apply(LyricsTimeline.delete(lines, selected)); selected = emptySet(); open = -1
                }
            }
        }
    }
}

/** L2.4 palette: 0 = the line's own colour, then white, iris, cyan, gold, coral, lime. */
private val WORD_COLORS = listOf(0, 0xFFFFFFFF.toInt(), 0xFFAC94FF.toInt(), 0xFF70E7EC.toInt(), 0xFFFFC978.toInt(),
    0xFFFF7A7A.toInt(), 0xFFB8F27C.toInt())

@Composable
private fun TimelineIcon(symbol: String, description: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clickable(onClickLabel = description, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(EternoColors.Elevated.copy(alpha = .92f)),
            contentAlignment = Alignment.Center) { Text(symbol, color = EternoColors.Text, fontSize = 15.sp) }
    }
}

private fun clock(ms: Long) = "%d:%02d.%03d".format(ms / 60_000, (ms / 1000) % 60, ms % 1000)

@Composable
private fun ActionChip(label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = EternoColors.Surface,
        border = BorderStroke(1.dp, EternoColors.Border),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)) {
        Text(label, color = when { !enabled -> EternoColors.Muted.copy(alpha = .45f); danger -> EternoColors.Error; else -> EternoColors.Text },
            fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}
