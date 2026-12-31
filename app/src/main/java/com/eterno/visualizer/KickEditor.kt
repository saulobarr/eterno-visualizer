package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.abs

/** B2.1 — pure helpers of the kick editor (window, hit test, snap). */
internal object KickEditorLogic {
    val SPANS_MS = listOf(2_000L, 4_000L, 8_000L)

    /** Visible window [start, end) in µs: the cursor at 35% of the width, clamped to the song. */
    fun window(positionUs: Long, spanUs: Long, durationUs: Long): LongRange {
        val start = (positionUs - spanUs * 35 / 100).coerceIn(0L, (durationUs - spanUs).coerceAtLeast(0L))
        return start until start + spanUs
    }

    /** Nearest kick to [us] within [toleranceUs], or null. */
    fun nearest(kicks: LongArray, us: Long, toleranceUs: Long): Long? =
        kicks.minByOrNull { abs(it - us) }?.takeIf { abs(it - us) <= toleranceUs }

    /** Snaps [us] to the closest beat of [grid] (16ths between beats when [fine]). */
    fun snap(us: Long, grid: LongArray, fine: Boolean = true): Long {
        if (grid.size < 2) return us
        var i = grid.indexOfLast { it <= us }.coerceIn(0, grid.size - 2)
        val a = grid[i]; val b = grid[i + 1]
        if (us > b) { i = grid.lastIndex; return grid[i] }
        val steps = if (fine) 4 else 1
        val step = (b - a).toDouble() / steps
        val k = Math.round((us - a) / step).coerceIn(0, steps.toLong())
        return a + (k * step).toLong()
    }
}

/**
 * Zoomed strip around the cursor: energy, beat grid and the kicks. Detected kicks are
 * cyan, added ones amber, hidden ones a faint red ring. Tap a kick to select it, drag
 * it to move, double-tap empty space to add one there, tap empty space to seek.
 */
@Composable
internal fun KickEditorCard(
    bridge: BeatSyncBridge,
    ready: Boolean,
    positionMs: Long,
    durationMs: Long,
    editsRaw: String,
    onEdits: (String) -> Unit,
    onSeekTo: (Long) -> Unit,
    analyzing: Boolean = false,
    onReanalyze: () -> Unit = {},
) {
    val edits = remember(editsRaw) { KickEdits.decode(editsRaw) }
    val detected = remember(ready) { bridge.detectedTimeline() }
    // Keyed on the bridge's version too: the grid lock rebuilds the kicks without an edit.
    val played = remember(ready, editsRaw, bridge.timelineVersion) { bridge.editedTimeline() }
    var spanIndex by remember { mutableStateOf(1) }
    var snap by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<Long?>(null) }
    var dragUs by remember { mutableStateOf<Long?>(null) }
    val history = remember { mutableStateListOf<String>() }
    fun commit(next: KickEdits) {
        if (next.encode() == editsRaw) return
        history.add(editsRaw); if (history.size > 40) history.removeAt(0)
        bridge.setKickEdits(next) // before the state change, so the strips redraw with it
        onEdits(next.encode())
    }

    Surface(color = EternoColors.Card, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EternoColors.Divider), modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Kicks", color = EternoColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
                    Text(if (!ready || detected == null) "Escolha uma música e espere a análise"
                        else "${played?.kickTimesUs?.size ?: 0} kicks" +
                            (if (edits.isEmpty) " · detectados" else " · ${edits.count} ajuste(s) seus"),
                        color = EternoColors.Muted, fontSize = 11.sp)
                }
                KickEditorLogic.SPANS_MS.forEachIndexed { i, ms ->
                    FilterChip(selected = spanIndex == i, onClick = { spanIndex = i },
                        label = { Text("${ms / 1000} s", fontSize = 11.sp) },
                        modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (ready && detected != null) {
                val quality = remember(detected) { KickSyncQuality.of(detected) }
                Text("Sincronia: ${quality.label}" +
                    (if (quality.bpm > 0f) " · ${quality.bpm.toInt()} BPM" else "") +
                    (if (quality.firmKicks >= 8)
                        " · ${(quality.onGridShare * 100).toInt()}% dos kicks firmes na grade" else ""),
                    color = EternoColors.Muted, fontSize = 11.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(enabled = !analyzing, onClick = onReanalyze,
                    contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Text(if (analyzing) "Analisando…" else "Reanalisar kicks", fontSize = 12.sp)
                }
                Text("Refaz a detecção desta música; seus ajustes manuais ficam.",
                    color = EternoColors.Muted, fontSize = 11.sp,
                    modifier = Modifier.padding(start = 8.dp))
            }
            if (!ready || detected == null || durationMs <= 0L) return@Column
            val durationUs = durationMs * 1000L
            val spanUs = KickEditorLogic.SPANS_MS[spanIndex] * 1000L
            val win = KickEditorLogic.window(positionMs * 1000L, spanUs, durationUs)
            val kicks = played?.kickTimesUs ?: LongArray(0)
            val grid = detected.rhythm.beatGridUs
            val energy = if (detected.intensity.size == detected.timesUs.size) detected.intensity else detected.bass
            val cyan = EternoColors.Live; val amber = EternoColors.Accent; val red = EternoColors.Error
            val dim = EternoColors.Track; val head = EternoColors.Text
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().height(104.dp)
                .semantics { contentDescription = "Editor de kicks. Toque num kick para selecionar, arraste para mover, toque duas vezes para adicionar." }
                .pointerInput(win.first, spanUs, kicks.size, editsRaw) {
                    fun usAt(x: Float) = win.first + (x / size.width * spanUs).toLong()
                    val tol = (24.dp.toPx() / size.width * spanUs).toLong()
                    detectTapGestures(
                        onTap = { p ->
                            val hit = KickEditorLogic.nearest(kicks, usAt(p.x), tol)
                            if (hit != null) selected = hit
                            else { selected = null; onSeekTo(usAt(p.x).coerceIn(0L, durationUs) / 1000L) }
                        },
                        onDoubleTap = { p ->
                            var at = usAt(p.x).coerceIn(0L, durationUs)
                            if (snap) at = KickEditorLogic.snap(at, grid)
                            commit(edits.add(at)); selected = at
                        })
                }
                .pointerInput(win.first, spanUs, kicks.size, editsRaw, snap) {
                    fun usAt(x: Float) = win.first + (x / size.width * spanUs).toLong()
                    val tol = (24.dp.toPx() / size.width * spanUs).toLong()
                    var from: Long? = null
                    detectDragGestures(
                        onDragStart = { p ->
                            from = KickEditorLogic.nearest(kicks, usAt(p.x), tol)
                            from?.let { selected = it; dragUs = it }
                        },
                        onDragEnd = {
                            val f = from; val t = dragUs
                            if (f != null && t != null) { commit(edits.move(f, t)); selected = t }
                            from = null; dragUs = null
                        },
                        onDragCancel = { from = null; dragUs = null },
                        onDrag = { change, _ ->
                            if (from != null) {
                                change.consume()
                                var at = usAt(change.position.x).coerceIn(0L, durationUs)
                                if (snap) at = KickEditorLogic.snap(at, grid)
                                dragUs = at
                            }
                        })
                }) {
                val w = size.width; val h = size.height
                fun x(us: Long) = ((us - win.first).toFloat() / spanUs) * w
                // Subtle rhythm guide: thin lines at bar positions (every 4 beats).
                grid.forEachIndexed { i, g ->
                    if (g in win && i % 4 == 0) drawLine(head.copy(alpha = .05f),
                        Offset(x(g), 0f), Offset(x(g), h), 0.5.dp.toPx())
                }
                // Energy as taller mirrored waveform (60 columns, 2× height).
                val cols = 60; val cw = w / cols
                for (c in 0 until cols) {
                    val us = win.first + spanUs * c / cols
                    val i = BeatSyncTimelineIndex.floor(detected.timesUs, us)
                    val v = if (i >= 0) energy.getOrElse(i) { 0f }.coerceIn(0f, 1f) else 0f
                    val amp = (.08f + .92f * v) * h * .36f
                    drawRect(dim, Offset(c * cw + cw * .15f, h * .5f - amp), Size(cw * .7f, amp * 2f))
                }
                // Beat grid overlay: bars brighter than beats.
                grid.forEachIndexed { i, g ->
                    if (g in win) drawLine(head.copy(alpha = if (i % 4 == 0) .18f else .05f),
                        Offset(x(g), 0f), Offset(x(g), h), 1.dp.toPx())
                }
                // Hidden detected kicks.
                edits.removedUs.forEach { r ->
                    if (r in win) drawCircle(red.copy(alpha = .7f), 5.dp.toPx(), Offset(x(r), h * .14f),
                        style = Stroke(1.5.dp.toPx()))
                }
                kicks.forEachIndexed { i, k ->
                    if (k !in win) return@forEachIndexed
                    val moving = dragUs != null && selected == k
                    val sel = selected?.let { abs(it - k) <= KickEdits.MATCH_US } == true
                    val color = if (edits.isAdded(k)) amber else cyan
                    val st = played?.kickStrengths?.getOrElse(i) { .5f } ?: .5f
                    val xx = x(k)
                    drawLine(color.copy(alpha = if (moving) .3f else .55f + .45f * st), Offset(xx, h * .22f), Offset(xx, h),
                        if (sel) 3.dp.toPx() else 2.dp.toPx())
                    drawCircle(color.copy(alpha = if (moving) .3f else 1f), if (sel) 7.dp.toPx() else 5.dp.toPx(), Offset(xx, h * .14f))
                }
                dragUs?.let { d ->
                    drawLine(amber, Offset(x(d), h * .22f), Offset(x(d), h), 3.dp.toPx())
                    drawCircle(amber, 7.dp.toPx(), Offset(x(d), h * .14f))
                }
                val px = x(positionMs * 1000L)
                drawLine(head, Offset(px, 0f), Offset(px, h), 2.dp.toPx())
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    var at = positionMs * 1000L
                    if (snap) at = KickEditorLogic.snap(at, grid)
                    commit(edits.add(at)); selected = at
                }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+ No cursor", fontSize = 12.sp) }
                OutlinedButton(enabled = selected != null, onClick = {
                    selected?.let { commit(edits.remove(it)) }; selected = null
                }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Apagar", fontSize = 12.sp) }
                OutlinedButton(enabled = history.isNotEmpty(), onClick = {
                    val prev = history.removeAt(history.lastIndex)
                    bridge.setKickEdits(KickEdits.decode(prev)); onEdits(prev); selected = null
                }, contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Desfazer", fontSize = 12.sp) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hasPrev = kicks.any { it < positionMs * 1000L - 20_000L }
                val hasNext = kicks.any { it > positionMs * 1000L + 20_000L }
                TextButton(enabled = hasPrev, onClick = {
                    kicks.lastOrNull { it < positionMs * 1000L - 20_000L }?.let { selected = it; onSeekTo(it / 1000L) }
                }) { Text("◀ Kick", fontSize = 12.sp, color = if (hasPrev) EternoColors.Text else EternoColors.Muted) }
                TextButton(enabled = hasNext, onClick = {
                    kicks.firstOrNull { it > positionMs * 1000L + 20_000L }?.let { selected = it; onSeekTo(it / 1000L) }
                }) { Text("Kick ▶", fontSize = 12.sp, color = if (hasNext) EternoColors.Text else EternoColors.Muted) }
                Spacer(Modifier.weight(1f))
                Text(if (snap) "⊧ Encaixado" else "○ Livre", color = EternoColors.AccentSoft, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Switch(checked = snap, onCheckedChange = { snap = it }, modifier = Modifier.padding(start = 8.dp))
            }
            if (!edits.isEmpty) TextButton(onClick = { commit(KickEdits.NONE); selected = null }) {
                Text("Voltar aos kicks detectados", fontSize = 12.sp, color = EternoColors.Error)
            }
            Text("Toque num kick para selecionar e arraste para mover. Toque duas vezes num espaço para criar um. " +
                "Ciano = detectado, âmbar = seu, anel vermelho = apagado. O vídeo exportado usa estes kicks.",
                color = EternoColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

internal object BeatSyncTimelineIndex {
    fun floor(a: LongArray, v: Long): Int {
        var lo = 0; var hi = a.size - 1; var r = -1
        while (lo <= hi) { val m = (lo + hi) ushr 1; if (a[m] <= v) { r = m; lo = m + 1 } else hi = m - 1 }
        return r
    }
}
