package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import kotlin.math.abs

/** Song timing and seek for the keyframe editors inside the panel (provided once at the top). */
internal data class KeyframeTiming(val timeMs: Long, val songMs: Long, val onSeekTo: (Long) -> Unit)

internal val LocalKeyframeTiming: ProvidableCompositionLocal<KeyframeTiming> =
    compositionLocalOf { KeyframeTiming(0L, 0L) {} }

/**
 * Inline keyframe editor for one animated setting: a lane with the keys (tap to select,
 * drag at once to move, a moved key can pass over its neighbours), delete, ◀ ▶ jumps,
 * and the effect of the segment under the playhead.
 */
@Composable
internal fun ParamKeyEditor(
    param: AnimatableParam,
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit,
) {
    val timing = LocalKeyframeTiming.current
    val keys = settings.automation[param.id].orEmpty()
    if (keys.isEmpty()) return
    var selectedMs by remember(param.id) { mutableStateOf<Long?>(null) }
    if (selectedMs != null && keys.none { it.timeMs == selectedMs }) selectedMs = null
    fun commit(next: List<ParamKey>) {
        onSettingsChange(settings.copy(automation =
            if (next.isEmpty()) settings.automation - param.id else settings.automation + (param.id to next)))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyLane(param.id, keys, selectedMs, timing,
            onSelect = { selectedMs = it },
            onKeys = { commit(it) })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val prev = Automation.previousKeyTimeOf(keys, timing.timeMs)
            val next = Automation.nextKeyTimeOf(keys, timing.timeMs)
            NavButton("◀", enabled = prev != null) { prev?.let(timing.onSeekTo) }
            NavButton("▶", enabled = next != null) { next?.let(timing.onSeekTo) }
            Text(selectedMs?.let { "Keyframe ${"%.1f".format(java.util.Locale.US, it / 1000.0)} s" }
                ?: "${keys.size} keyframes · toque num losango",
                color = EternoColors.Muted, fontSize = 11.sp, modifier = Modifier.weight(1f), maxLines = 1)
            selectedMs?.let { sel ->
                NavButton("Apagar") { selectedMs = null; commit(Automation.removeKeyAt(keys, sel)) }
            }
        }
        SegmentEasingEditor(keys, timing.timeMs) { commit(it) }
    }
}

@Composable
private fun KeyLane(
    id: String,
    keys: List<ParamKey>,
    selectedMs: Long?,
    timing: KeyframeTiming,
    onSelect: (Long?) -> Unit,
    onKeys: (List<ParamKey>) -> Unit,
) {
    val latestKeys by rememberUpdatedState(keys)
    val latestSelect by rememberUpdatedState(onSelect)
    val latestKeysOut by rememberUpdatedState(onKeys)
    val latestTiming by rememberUpdatedState(timing)
    var widthPx by remember { mutableStateOf(1f) }
    val songMs = timing.songMs
    val radiusPx = 26f
    fun msAt(x: Float): Long =
        if (widthPx <= 0f || songMs <= 0L) 0L else (x / widthPx * songMs).toLong().coerceIn(0L, songMs)
    fun xOf(ms: Long): Float = if (songMs <= 0L) 0f else ms.toFloat() / songMs * widthPx
    Canvas(Modifier.fillMaxWidth().height(44.dp)
        .background(EternoColors.Track, RoundedCornerShape(6.dp))
        .onSizeChanged { widthPx = it.width.toFloat() }
        .semantics { contentDescription = "Keyframes de $id" }
        .pointerInput(id, songMs) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val current = latestKeys
                val near = current.minByOrNull { abs(xOf(it.timeMs) - down.position.x) }
                    ?.takeIf { abs(xOf(it.timeMs) - down.position.x) <= radiusPx }
                if (near == null) {
                    latestTiming.onSeekTo(msAt(down.position.x))
                    latestSelect(null)
                    return@awaitEachGesture
                }
                latestSelect(near.timeMs)
                var from = near.timeMs
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (change.positionChanged()) {
                        change.consume()
                        val before = latestKeys
                        val to = msAt(change.position.x)
                        val moved = Automation.moveKey(before, from, to)
                        if (moved != before) {
                            val oldTimes = before.map { it.timeMs }.toSet()
                            val newKey = moved.first { it.timeMs !in oldTimes }
                            latestKeysOut(moved)
                            from = newKey.timeMs
                            latestSelect(from)
                        }
                    }
                }
            }
        }) {
        val h = size.height
        val playX = xOf(timing.timeMs.coerceIn(0L, songMs))
        drawLine(EternoColors.Accent, Offset(playX, 0f), Offset(playX, h), 2.dp.toPx())
        val r = 9.dp.toPx()
        keys.forEach { key ->
            val cx = xOf(key.timeMs)
            val cy = h / 2f
            val path = Path().apply {
                moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close()
            }
            val isSelected = key.timeMs == selectedMs
            drawPath(path, if (isSelected) EternoColors.Accent else EternoColors.Muted)
            if (isSelected) {
                drawPath(path, EternoColors.Text, style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}

@Composable
private fun NavButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(8.dp),
        color = if (enabled) EternoColors.Track else EternoColors.Track.copy(alpha = 0.4f),
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick)) {
        Text(label, color = if (enabled) EternoColors.Text else EternoColors.Muted, fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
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
