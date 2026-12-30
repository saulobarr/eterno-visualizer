package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/** L2.5: the platform's covered areas over the preview (Compose only: never reaches the MP4). */
@Composable
internal fun SafeZoneOverlay(platform: SafeZones.Platform, modifier: Modifier = Modifier) {
    if (platform == SafeZones.Platform.NONE) return
    val measurer = rememberTextMeasurer()
    val fill = EternoColors.Error.copy(alpha = .16f)
    val edge = EternoColors.Error.copy(alpha = .75f)
    val ink = EternoColors.Text
    Canvas(modifier.semantics { contentDescription = "Guia de área segura do " + platform.label }) {
        // 1.75.0: vertical-platform guides on a landscape preview only
        // confuse; the guide returns by itself in the 9:16 preview.
        if (size.width > size.height) return@Canvas
        for (z in platform.zones) {
            val tl = Offset(z.left * size.width, z.top * size.height)
            val sz = Size((z.right - z.left) * size.width, (z.bottom - z.top) * size.height)
            drawRect(fill, tl, sz)
            // Diagonal hatching so the guide reads as "covered" without hiding the picture.
            clipRect(tl.x, tl.y, tl.x + sz.width, tl.y + sz.height) {
                val step = 12.dp.toPx()
                var x = tl.x - sz.height
                while (x < tl.x + sz.width) {
                    drawLine(edge.copy(alpha = .25f), Offset(x, tl.y + sz.height), Offset(x + sz.height, tl.y), 1f)
                    x += step
                }
            }
            drawRect(edge, tl, sz, style = Stroke(1.dp.toPx()))
            val label = measurer.measure(platform.label + " · " + z.label, TextStyle(color = ink, fontSize = 8.sp, fontWeight = FontWeight.SemiBold))
            if (label.size.width < sz.width - 4 && label.size.height < sz.height - 2)
                drawText(label, topLeft = Offset(tl.x + 4.dp.toPx(), tl.y + 2.dp.toPx()))
        }
    }
}
