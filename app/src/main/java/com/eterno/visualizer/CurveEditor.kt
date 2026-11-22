package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/**
 * Graph for one segment's easing: the curve from (0,0) to (1,1) with two draggable handles.
 * X is time (0..1), Y is progress; Y is shown from -0.5 to 1.5 so the spring can overshoot.
 */
@Composable
internal fun BezierEditor(curve: Bezier, onChange: (Bezier) -> Unit, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(curve)
    var widthPx by remember { mutableStateOf(1f) }
    var heightPx by remember { mutableStateOf(1f) }
    var dragHandle by remember { mutableStateOf(1) }
    fun toX(x: Float) = x * widthPx
    fun toY(y: Float) = (1.5f - y) / 2f * heightPx
    fun fromX(px: Float) = (px / widthPx).coerceIn(0f, 1f)
    fun fromY(py: Float) = (1.5f - py / heightPx * 2f).coerceIn(-0.5f, 1.5f)
    Canvas(modifier.fillMaxWidth().height(160.dp)
        .background(EternoColors.Track, RoundedCornerShape(10.dp))
        .onSizeChanged { widthPx = it.width.toFloat(); heightPx = it.height.toFloat() }
        .semantics { contentDescription = "Editor de curva: arraste as alças" }
        .pointerInput(Unit) {
            detectDragGestures(onDragStart = { start ->
                val d1 = Offset(toX(current.x1), toY(current.y1)) - start
                val d2 = Offset(toX(current.x2), toY(current.y2)) - start
                dragHandle = if (d1.getDistance() <= d2.getDistance()) 1 else 2
            }) { change, _ ->
                change.consume()
                val c = current
                val nx = fromX(change.position.x)
                val ny = fromY(change.position.y)
                onChange(if (dragHandle == 1) c.copy(x1 = nx, y1 = ny).sanitized()
                    else c.copy(x2 = nx, y2 = ny).sanitized())
            }
        }) {
        val w = size.width
        val h = size.height
        widthPx = w
        heightPx = h
        drawLine(EternoColors.Muted.copy(alpha = 0.25f), Offset(0f, toY(0f)), Offset(w, toY(0f)), 1.dp.toPx())
        drawLine(EternoColors.Muted.copy(alpha = 0.25f), Offset(0f, toY(1f)), Offset(w, toY(1f)), 1.dp.toPx())
        val path = Path().apply {
            moveTo(toX(0f), toY(0f))
            for (i in 1..60) {
                val t = i / 60f
                lineTo(toX(t), toY(current.at(t)))
            }
        }
        drawPath(path, EternoColors.Accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        drawLine(EternoColors.Muted, Offset(toX(0f), toY(0f)), Offset(toX(current.x1), toY(current.y1)), 1.dp.toPx())
        drawLine(EternoColors.Muted, Offset(toX(1f), toY(1f)), Offset(toX(current.x2), toY(current.y2)), 1.dp.toPx())
        drawCircle(EternoColors.Text, 7.dp.toPx(), Offset(toX(current.x1), toY(current.y1)))
        drawCircle(EternoColors.Text, 7.dp.toPx(), Offset(toX(current.x2), toY(current.y2)))
    }
}

@Composable
internal fun CurvePresetRow(current: Bezier, onPick: (Bezier) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        CurvePresets.all.forEach { (label, preset) ->
            val on = current.sanitized() == preset.sanitized()
            Surface(shape = RoundedCornerShape(8.dp),
                color = if (on) EternoColors.Selected else EternoColors.Track,
                modifier = Modifier.clickable { onPick(preset) }) {
                Text(label, fontSize = 11.sp, color = EternoColors.Text,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}
