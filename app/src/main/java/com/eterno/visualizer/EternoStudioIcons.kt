package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.eterno.visualizer.ui.theme.EternoColors
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Small original vector icons for the five primary destinations.
 * Uniform 24dp stroke system; no bitmaps, fonts, emoji or external dependency.
 */
internal enum class EternoTabIcon { CREATE, CUSTOMIZE, AUDIO, LAYERS, PROJECT, PARTICLES }

@Composable
internal fun EternoStudioIcon(kind: EternoTabIcon, tint: Color) {
    Canvas(modifier = Modifier.size(23.dp)) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val line = 1.75f * sx
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)
        fun stroke(a: Offset, b: Offset) {
            drawLine(tint, a, b, strokeWidth = line, cap = StrokeCap.Round)
        }
        when (kind) {
            EternoTabIcon.CREATE -> {
                drawCircle(tint, radius = 7.4f*sx, center=p(12f,12f),
                    style=Stroke(width=line))
                stroke(p(12f,7f), p(12f,17f))
                stroke(p(7f,12f), p(17f,12f))
            }
            EternoTabIcon.CUSTOMIZE -> {
                for (x in listOf(5f,12f,19f))
                    stroke(p(x,4f),p(x,20f))
                drawCircle(EternoColors.Surface,radius=2.6f*sx,center=p(5f,9f))
                drawCircle(EternoColors.Surface,radius=2.6f*sx,center=p(12f,15f))
                drawCircle(EternoColors.Surface,radius=2.6f*sx,center=p(19f,9f))
                drawCircle(tint,radius=2.6f*sx,center=p(5f,9f),style=Stroke(width=line))
                drawCircle(tint,radius=2.6f*sx,center=p(12f,15f),style=Stroke(width=line))
                drawCircle(tint,radius=2.6f*sx,center=p(19f,9f),style=Stroke(width=line))
            }
            EternoTabIcon.AUDIO -> {
                val note = Path().apply {
                    moveTo(11*sx,17*sy)
                    lineTo(11*sx,5*sy)
                    lineTo(20*sx,3.5f*sy)
                    lineTo(20*sx,15.5f*sy)
                }
                drawPath(note,tint,style=Stroke(width=line,cap=StrokeCap.Round))
                drawCircle(tint,radius=2.5f*sx,center=p(8.8f,18f))
                drawCircle(tint,radius=2.5f*sx,center=p(17.5f,16.5f))
                stroke(p(11f,8f),p(20f,6.5f))
            }
            EternoTabIcon.LAYERS -> {
                fun diamond(y: Float){
                    val diamond=Path().apply {
                        moveTo(12*sx,(y-5)*sy)
                        lineTo(21*sx,y*sy)
                        lineTo(12*sx,(y+5)*sy)
                        lineTo(3*sx,y*sy)
                        close()
                    }
                    drawPath(diamond,tint,style=Stroke(width=line,cap=StrokeCap.Round))
                }
                diamond(9f)
                stroke(p(3f,14.5f),p(12f,19.5f))
                stroke(p(21f,14.5f),p(12f,19.5f))
            }
            EternoTabIcon.PROJECT -> {
                val folder=Path().apply {
                    moveTo(3*sx,8*sy)
                    lineTo(3*sx,19*sy)
                    lineTo(21*sx,19*sy)
                    lineTo(21*sx,8*sy)
                    lineTo(11*sx,8*sy)
                    lineTo(8.6f*sx,5.2f*sy)
                    lineTo(3*sx,5.2f*sy)
                    close()
                }
                drawPath(folder,tint,style=Stroke(width=line,cap=StrokeCap.Round))
            }
            EternoTabIcon.PARTICLES -> {
                // Sparkles: 4 stars radiating from center
                fun star(cx:Float,cy:Float,r:Float){
                    stroke(p(cx,cy-r),p(cx,cy+r))
                    stroke(p(cx-r,cy),p(cx+r,cy))
                    stroke(p(cx-r*0.7f,cy-r*0.7f),p(cx+r*0.7f,cy+r*0.7f))
                    stroke(p(cx+r*0.7f,cy-r*0.7f),p(cx-r*0.7f,cy+r*0.7f))
                }
                star(12f,12f,3.5f)
                drawCircle(tint,radius=0.9f*sx,center=p(5f,6f))
                drawCircle(tint,radius=0.9f*sx,center=p(19f,8f))
                drawCircle(tint,radius=1.2f*sx,center=p(7f,18f))
                drawCircle(tint,radius=0.8f*sx,center=p(18f,17f))
            }
        }
    }
}
