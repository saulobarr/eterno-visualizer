package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.abs

/**
 * One lane per animated parameter: keyframes are diamonds on the song's timeline.
 * Tap the lane to move the playhead, drag a diamond to retime it, and use ◀ ▶ to jump
 * between that parameter's keyframes.
 */
@Composable
internal fun KeyframeLanes(
    settings: VisualizerSettings,
    timeMs: Long,
    songMs: Long,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onSeekTo: (Long) -> Unit,
) {
    val animated = AnimatableParam.values().filter { settings.automation[it.id].orEmpty().isNotEmpty() }
    if (animated.isEmpty()) {
        Text("Toque no ◇ de um ajuste para criar keyframes. Eles aparecem aqui, uma faixa por ajuste.",
            color = EternoColors.Muted, fontSize = 11.sp)
        return
    }
    var selectedId by remember { mutableStateOf(animated.first().id) }
    if (animated.none { it.id == selectedId }) selectedId = animated.first().id
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        animated.forEach { param ->
            val keys = settings.automation[param.id].orEmpty()
            val selected = param.id == selectedId
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(param.label, fontSize = 11.sp, maxLines = 1,
                    color = if (selected) EternoColors.Accent else EternoColors.Text,
                    modifier = Modifier.width(92.dp).clickable { selectedId = param.id })
                KeyLane(param.id, keys, selected, timeMs, songMs, settings, onSettingsChange, onSeekTo,
                    Modifier.weight(1f))
            }
        }
        val selected = animated.first { it.id == selectedId }
        val keys = settings.automation[selected.id].orEmpty()
        val prev = Automation.previousKeyTimeOf(keys, timeMs)
        val next = Automation.nextKeyTimeOf(keys, timeMs)
        SegmentEasingEditor(keys, timeMs) { changed ->
            onSettingsChange(settings.copy(automation = settings.automation + (selected.id to changed)))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NavButton("◀ anterior", enabled = prev != null) { prev?.let(onSeekTo) }
            Text("${keys.size} keyframes · ${selected.label}", color = EternoColors.Muted, fontSize = 11.sp,
                modifier = Modifier.weight(1f), maxLines = 1)
            NavButton("próximo ▶", enabled = next != null) { next?.let(onSeekTo) }
        }
    }
}

@Composable
private fun KeyLane(
    id: String,
    keys: List<ParamKey>,
    selected: Boolean,
    timeMs: Long,
    songMs: Long,
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier,
) {
    val latest by rememberUpdatedState(settings)
    val latestChange by rememberUpdatedState(onSettingsChange)
    val latestSeek by rememberUpdatedState(onSeekTo)
    var widthPx by remember { mutableStateOf(1f) }
    var dragFrom by remember(id) { mutableStateOf<Long?>(null) }
    fun msAt(x: Float): Long = if (widthPx <= 0f) 0L else (x / widthPx * songMs).toLong().coerceIn(0L, songMs)
    fun xOf(ms: Long): Float = if (songMs <= 0L) 0f else ms.toFloat() / songMs * widthPx
    val nearPx = 26f
    Canvas(modifier.height(44.dp)
        .background(EternoColors.Track, RoundedCornerShape(6.dp))
        .onSizeChanged { widthPx = it.width.toFloat() }
        .semantics { contentDescription = "Faixa de keyframes de $id" }
        .pointerInput(id, songMs) {
            detectTapGestures(onTap = { latestSeek(msAt(it.x)) })
        }
        .pointerInput(id, songMs) {
            detectDragGestures(
                onDragStart = { start ->
                    val current = latest.automation[id].orEmpty()
                    dragFrom = current.minByOrNull { abs(xOf(it.timeMs) - start.x) }
                        ?.takeIf { abs(xOf(it.timeMs) - start.x) <= nearPx }?.timeMs
                },
                onDragEnd = { dragFrom = null },
                onDragCancel = { dragFrom = null },
            ) { change, _ ->
                change.consume()
                val from = dragFrom ?: return@detectDragGestures
                val to = msAt(change.position.x)
                if (to != from) {
                    val moved = Automation.moveKey(latest.automation[id].orEmpty(), from, to)
                    latestChange(latest.copy(automation = latest.automation + (id to moved)))
                    dragFrom = to
                }
            }
        }) {
        val h = size.height
        val playX = xOf(timeMs.coerceIn(0L, songMs))
        drawLine(EternoColors.Accent, Offset(playX, 0f), Offset(playX, h), 2.dp.toPx())
        val color = if (selected) EternoColors.Accent else EternoColors.Muted
        val r = 9.dp.toPx()
        keys.forEach { key ->
            val cx = xOf(key.timeMs)
            val cy = h / 2f
            val path = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
            }
            drawPath(path, color)
        }
    }
}

@Composable
private fun NavButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(8.dp),
        color = if (enabled) EternoColors.Track else EternoColors.Track.copy(alpha = 0.4f),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)) {
        Text(label, color = if (enabled) EternoColors.Text else EternoColors.Muted, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
    }
}

/**
 * Easing and curve for the segment the playhead is in (from its start key to the next key).
 * Works anywhere between two keys, not only on a key.
 */
@Composable
internal fun SegmentEasingEditor(keys: List<ParamKey>, timeMs: Long, onKeys: (List<ParamKey>) -> Unit) {
    val segment = Automation.segmentAt(keys, timeMs)
    if (segment == null) {
        Text("Coloque o cursor entre dois keyframes para escolher o efeito desse trecho.",
            color = EternoColors.Muted, fontSize = 11.sp)
        return
    }
    val (from, to) = segment
    Text("Trecho ${"%.1f".format(java.util.Locale.US, from.timeMs / 1000.0)} s → " +
        "${"%.1f".format(java.util.Locale.US, to.timeMs / 1000.0)} s",
        color = EternoColors.Muted, fontSize = 11.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        KeyEase.values().forEach { e ->
            val on = from.ease == e
            Surface(shape = RoundedCornerShape(8.dp),
                color = if (on) EternoColors.Selected else EternoColors.Track,
                modifier = Modifier.clickable {
                    onKeys(Automation.setKey(keys, from.timeMs, from.value, e))
                }) {
                Text(e.label, color = if (on) EternoColors.Accent else EternoColors.Text, fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            }
        }
    }
    if (from.ease == KeyEase.CUSTOM) {
        val curve = from.bezier ?: CurvePresets.entryExit
        fun setCurve(c: Bezier) = onKeys(Automation.setKey(keys, from.timeMs, from.value, KeyEase.CUSTOM, c))
        CurvePresetRow(curve) { setCurve(it) }
        BezierEditor(curve, onChange = { setCurve(it) })
    }
}
