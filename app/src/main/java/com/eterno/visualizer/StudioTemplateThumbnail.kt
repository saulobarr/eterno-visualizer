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
            // Estúdio Noturno · Cinema: amber #F8910E Reborn, anamorphic streak & cinemascope bars.
            StudioPreset.REBORN_CINEMA -> {
                drawRect(Color(0xFF100B07))
                val r=unit*.20f
                val bars=56
                for(k in 0 until bars) {
                    val a=PI*k/bars
                    val section=((k*5)%11)/11.0
                    val top=kotlin.math.max(0.0,-cos(a))
                    val len=r*(.10+.78*section+.38*top).toFloat()
                    val dx=sin(a).toFloat(); val dy=-cos(a).toFloat()
                    val tone=if(section>.75) Color(0xFF58E5ED) else Color(0xFFF8910E)
                    drawLine(tone.copy(alpha=.92f),Offset(center.x+dx*r,center.y+dy*r),
                        Offset(center.x+dx*(r+len),center.y+dy*(r+len)),1.4.dp.toPx())
                    drawLine(tone.copy(alpha=.92f),Offset(center.x-dx*r,center.y-dy*r),
                        Offset(center.x-dx*(r+len),center.y-dy*(r+len)),1.4.dp.toPx())
                }
                // Horizontal anamorphic optical flare streak.
                drawLine(Color(0xFFF8910E).copy(alpha=.65f),Offset(w*.05f,center.y),
                    Offset(w*.95f,center.y),2.dp.toPx())
                drawLine(Color(0xFFFFF2DE).copy(alpha=.85f),Offset(w*.22f,center.y),
                    Offset(w*.78f,center.y),1.dp.toPx())
                drawCircle(Color(0xFF100B07),r,center)
                drawCircle(Color(0xFFF8910E),r,center,style=Stroke(width=1.2.dp.toPx()))
                // Cinemascope letterbox bars.
                val barH=h*.085f
                drawRect(Color.Black,Offset.Zero,androidx.compose.ui.geometry.Size(w,barH))
                drawRect(Color.Black,Offset(0f,h-barH),androidx.compose.ui.geometry.Size(w,barH))
            }
            // Feline Reborn: dense mirrored spectrum, kick rays and shockwave.
            StudioPreset.FELINE_REBORN, StudioPreset.CYBER_REACTOR -> {
                drawRect(Color(0xFF07080C))
                val r=unit*.20f
                val bars=56
                for(k in 0 until bars) {
                    val a=PI*k/bars
                    val section=((k*5)%11)/11.0
                    val top=kotlin.math.max(0.0,-cos(a))
                    val len=r*(.08+.75*section+.35*top).toFloat()
                    val dx=sin(a).toFloat(); val dy=-cos(a).toFloat()
                    val tone=if(section>.6) tones.top else tones.middle
                    drawLine(tone.copy(alpha=.9f),Offset(center.x+dx*r,center.y+dy*r),
                        Offset(center.x+dx*(r+len),center.y+dy*(r+len)),1.3.dp.toPx())
                    drawLine(tone.copy(alpha=.9f),Offset(center.x-dx*r,center.y-dy*r),
                        Offset(center.x-dx*(r+len),center.y-dy*(r+len)),1.3.dp.toPx())
                }
                for(i in 0 until 12) {
                    val a=2*PI*i/12
                    drawLine(tones.top.copy(alpha=.20f),center,
                        Offset(center.x+sin(a).toFloat()*r*2.1f,
                            center.y-cos(a).toFloat()*r*2.1f),.7.dp.toPx())
                }
                drawCircle(Color.Black,r,center)
                drawCircle(tones.top.copy(alpha=.6f),r*1.35f,center,
                    style=Stroke(width=.7.dp.toPx()))
                drawCircle(tones.top.copy(alpha=.75f),r,center,
                    style=Stroke(width=1.dp.toPx()))
            }
            // Feline: Avee-style bars around the disc (sharp, white), rain.
            StudioPreset.FELINE -> {
                drawRect(Color(0xFF07080C))
                for(i in 0 until 16) {
                    val x=w*((i*37)%100)/100f
                    val y=h*((i*53)%100)/100f
                    drawLine(Color.White.copy(alpha=.18f),Offset(x,y),
                        Offset(x-unit*.04f,y+unit*.12f),.6.dp.toPx())
                }
                val r=unit*.22f
                val bars=48
                for(k in 0 until bars) {
                    val a=2*PI*k/bars
                    // deterministic "spectrum": tall at the sides of the top half, low below
                    val top=kotlin.math.max(0.0,-cos(a))
                    val side=kotlin.math.exp(-((kotlin.math.abs(sin(a))-.8)/.25).let{it*it})
                    val jitter=((k*7919)%13)/13.0
                    val len=r*(.10+.95*top*side+.18*jitter*top).toFloat()
                    val dx=sin(a).toFloat(); val dy=-cos(a).toFloat()
                    drawLine(Color.White.copy(alpha=.92f),Offset(center.x+dx*r,center.y+dy*r),
                        Offset(center.x+dx*(r+len),center.y+dy*(r+len)),1.4.dp.toPx())
                }
                drawCircle(Color.Black,r,center)
                drawCircle(Color.White.copy(alpha=.55f),r,center,style=Stroke(width=.8.dp.toPx()))
            }
            // Phonk Pulse: liquid halo with deep glow and kick sparks.
            StudioPreset.PHONK_PULSE -> {
                drawRect(Color(0xFF16040A))
                val r=unit*.22f
                val blob=Path()
                val steps=96
                for(k in 0..steps) {
                    val a=2*PI*k/steps
                    val wave=.22*kotlin.math.max(0.0,-cos(a))+.07*sin(a*5+1.0)+.05*sin(a*9)
                    val rr=r*(1.18+wave).toFloat()
                    val px=center.x+rr*sin(a).toFloat()
                    val py=center.y-rr*cos(a).toFloat()
                    if(k==0) blob.moveTo(px,py) else blob.lineTo(px,py)
                }
                blob.close()
                for(g in 3 downTo 1) drawPath(blob,tones.middle.copy(alpha=.10f*g),
                    style=Stroke(width=(4*g).dp.toPx()))
                drawPath(blob,tones.middle.copy(alpha=.95f))
                drawCircle(Color.Black,r,center)
                for(i in 0 until 10) {
                    val a=2*PI*((i*0.137)%1.0)
                    val d=r*(1.6f+((i*31)%7)/7f*.6f)
                    drawCircle(tones.top.copy(alpha=.85f),1.2.dp.toPx(),
                        Offset(center.x+d*sin(a).toFloat(),center.y-d*cos(a).toFloat()))
                }
            }
            else -> {
                drawCircle(tones.middle.copy(alpha=.24f),unit*.27f,center)
                drawCircle(tones.top.copy(alpha=.7f),unit*.27f,center,
                    style=Stroke(width=1.25.dp.toPx()))
            }
        }
    }
}
