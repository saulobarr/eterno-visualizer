package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Unique miniature artwork drawn locally, not an unrelated stock image. */
@Composable
internal fun StudioTemplateThumbnail(
    preset: StudioPreset,
    modifier: Modifier=Modifier.width(108.dp).height(76.dp)
) {
    val tones=preset.apply().artPalette()
    Canvas(modifier.clip(RoundedCornerShape(11.dp))
        .background(Color(0xFF0B1020))) {
        val w=size.width;val h=size.height;val unit=min(w,h)
        drawRect(brush=Brush.verticalGradient(listOf(
            Color(0xFF070A13),tones.bottom.copy(alpha=.38f),Color(0xFF0C1120))))
        val center=Offset(w*.5f,h*.52f)
        when(preset) {
            StudioPreset.FELINE, StudioPreset.PHONK_PULSE -> {
                drawRect(Color(0xFF14040A))
                for(i in 0 until 14) {
                    val x=w*((i*37)%100)/100f
                    val y=h*((i*53)%100)/100f
                    drawLine(tones.middle.copy(alpha=.35f),Offset(x,y),
                        Offset(x-unit*.05f,y+unit*.12f),.6.dp.toPx())
                }
                val r=unit*.24f
                val ears=Path()
                val steps=72
                for(k in 0..steps) {
                    val a=-PI+2*PI*k/steps
                    val phi=kotlin.math.abs(a)
                    val ear=kotlin.math.exp(-((phi-.72)/.26).let{it*it})
                    val chin=kotlin.math.exp(-((phi-2.62)/.34).let{it*it})*.25
                    val rr=r*(1f+(.85f*ear+chin).toFloat())
                    val px=center.x+rr*sin(a).toFloat()
                    val py=center.y-rr*cos(a).toFloat()
                    if(k==0) ears.moveTo(px,py) else ears.lineTo(px,py)
                }
                ears.close()
                drawPath(ears,tones.middle.copy(alpha=.9f),style=Stroke(width=1.6.dp.toPx()))
                drawCircle(Color.Black,r,center)
                drawCircle(tones.middle.copy(alpha=.6f),r,center,style=Stroke(width=.8.dp.toPx()))
                drawLine(tones.top,Offset(center.x-r*.45f,center.y+r*.2f),
                    Offset(center.x+r*.45f,center.y-r*.2f),1.4.dp.toPx())
            }
            else -> {
                drawCircle(tones.middle.copy(alpha=.24f),unit*.27f,center)
                drawCircle(tones.top.copy(alpha=.7f),unit*.27f,center,
                    style=Stroke(width=1.25.dp.toPx()))
            }
        }
    }
}
