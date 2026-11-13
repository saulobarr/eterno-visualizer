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
            StudioPreset.NEBULA_PULSE -> {
                drawCircle(tones.middle.copy(alpha=.19f),unit*.44f,center)
                for(i in 0 until 3)
                    drawCircle(tones.top.copy(alpha=.62f-i*.14f),
                        unit*(.20f+i*.095f),center,style=Stroke(width=1.1.dp.toPx()))
                repeat(32) { i ->
                    val fx=(((i*43+7)%101)/101f)*w
                    val fy=(((i*61+17)%101)/101f)*h
                    drawCircle(tones.top.copy(alpha=.5f),.55.dp.toPx(),Offset(fx,fy))
                }
            }
            StudioPreset.NEON_GRID -> {
                val vanishing=Offset(w*.5f,h*.47f)
                repeat(13) { i ->
                    val bottom=Offset(w*i/12f,h)
                    drawLine(tones.middle.copy(alpha=.48f),vanishing,bottom,
                        strokeWidth=.9.dp.toPx())
                }
                for(i in 1..5) {
                    val y=h*(.49f+i*i*.02f)
                    drawLine(tones.top.copy(alpha=.45f),
                        Offset(0f,y.coerceAtMost(h)),Offset(w,y.coerceAtMost(h)),
                        .8.dp.toPx())
                }
                drawLine(tones.bottom,Offset(0f,h*.48f),Offset(w,h*.48f),
                    1.dp.toPx())
            }
            StudioPreset.LIQUID_AURA -> {
                for(layer in 0..5) {
                    val path=Path()
                    for(step in 0..45) {
                        val x=step*w/45f
                        val wave=sin(step*.20+layer*.72).toFloat()
                        val y=h*(.18f+layer*.11f)+wave*h*.095f
                        if(step==0)path.moveTo(x,y) else path.lineTo(x,y)
                    }
                    drawPath(path,if(layer%2==0)tones.top else tones.middle,
                        alpha=.35f+layer*.06f,style=Stroke(width=(1.2+layer*.18).dp.toPx()))
                }
            }
            StudioPreset.KALEIDO_BLOOM -> {
                for(i in 0 until 12) {
                    val a=i*2.0*PI/12.0
                    val edge=Offset(center.x+cos(a).toFloat()*unit*.47f,
                        center.y+sin(a).toFloat()*unit*.47f)
                    drawLine(if(i%2==0)tones.top else tones.bottom,
                        center,edge,1.8.dp.toPx(),alpha=.65f)
                    drawCircle(tones.middle.copy(alpha=.55f),unit*.10f,
                        Offset(center.x+cos(a).toFloat()*unit*.34f,
                            center.y+sin(a).toFloat()*unit*.34f))
                }
                drawCircle(tones.top.copy(alpha=.6f),unit*.19f,center,
                    style=Stroke(width=1.2.dp.toPx()))
            }
            StudioPreset.CINEMATIC_EQ -> {
                val base=h*.75f
                repeat(36) { i ->
                    val x=w*(i+.5f)/36f
                    val peak=(sin(i*.29)+cos(i*.59)).toFloat()
                    val height=h*(.12f+.12f*peak.coerceAtLeast(0f))
                    drawLine(tones.top.copy(alpha=.78f),Offset(x,base-height),
                        Offset(x,base),.75.dp.toPx())
                }
                drawCircle(tones.middle.copy(alpha=.24f),unit*.27f,
                    Offset(w*.5f,h*.37f))
                drawLine(tones.top.copy(alpha=.35f),Offset(w*.17f,h*.31f),
                    Offset(w*.83f,h*.31f),1.dp.toPx())
            }
            else -> {
                drawCircle(tones.middle.copy(alpha=.24f),unit*.27f,center)
                drawCircle(tones.top.copy(alpha=.7f),unit*.27f,center,
                    style=Stroke(width=1.25.dp.toPx()))
            }
        }
    }
}
