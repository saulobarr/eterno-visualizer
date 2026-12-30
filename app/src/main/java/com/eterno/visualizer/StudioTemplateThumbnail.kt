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
            // Cover Stage: the cover sharp in the centre over itself, enlarged and blurred.
            StudioPreset.COVER_SPOTLIGHT, StudioPreset.COVER_VITRINE -> {
                val warm=Color(0xFFFF8A5C); val deep=Color(0xFF3A1446); val cold=Color(0xFF36C8FF)
                drawRect(Color(0xFF1B1036))
                drawCircle(Brush.radialGradient(listOf(warm.copy(alpha=.70f),Color.Transparent),
                    Offset(w*.30f,h*.35f),w*.55f),w*.55f,Offset(w*.30f,h*.35f))
                drawCircle(Brush.radialGradient(listOf(cold.copy(alpha=.50f),Color.Transparent),
                    Offset(w*.78f,h*.75f),w*.50f),w*.50f,Offset(w*.78f,h*.75f))
                drawRect(Brush.radialGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.72f)),
                    Offset(w*.5f,h*.5f),w*.62f))
                val vitrine=preset==StudioPreset.COVER_VITRINE
                val side=if(vitrine) h*.50f else h*.72f
                val cx=w*.5f; val cy=if(vitrine) h*.42f else h*.5f
                val tl=Offset(cx-side/2f,cy-side/2f)
                val sz=androidx.compose.ui.geometry.Size(side,side)
                val corner=androidx.compose.ui.geometry.CornerRadius(if(vitrine) side*.08f else 0f)
                val art=Brush.linearGradient(listOf(deep,warm,cold),tl,Offset(tl.x+side,tl.y+side))
                drawRoundRect(Color.Black.copy(alpha=.45f),Offset(tl.x,tl.y+side*.05f),sz,corner)
                if(vitrine) {
                    val floor=cy+side/2f
                    drawRoundRect(warm.copy(alpha=.35f),Offset(tl.x-3.dp.toPx(),tl.y-3.dp.toPx()),
                        androidx.compose.ui.geometry.Size(side+6.dp.toPx(),side+6.dp.toPx()),corner,
                        style=Stroke(1.dp.toPx()))
                    drawRoundRect(Brush.verticalGradient(listOf(warm.copy(alpha=.35f),Color.Transparent),
                        floor,floor+side*.45f),Offset(tl.x,floor+1.dp.toPx()),
                        androidx.compose.ui.geometry.Size(side,side*.45f),corner)
                    for(k in 0 until 9) {
                        val bh=side*(.06f+.22f*(((k*7)%9)/9f))
                        val gap=side*.075f
                        val xr=cx+side/2f+gap*(k+1); val xl=cx-side/2f-gap*(k+1)
                        drawLine(warm.copy(alpha=.9f-k*.07f),Offset(xr,floor),Offset(xr,floor-bh),1.4.dp.toPx())
                        drawLine(warm.copy(alpha=.9f-k*.07f),Offset(xl,floor),Offset(xl,floor-bh),1.4.dp.toPx())
                    }
                }
                drawRoundRect(art,tl,sz,corner)
                drawCircle(Color.White.copy(alpha=.85f),side*.12f,Offset(cx,cy))
                drawCircle(deep,side*.04f,Offset(cx,cy))
            }
            // Shorts players (1.13.0): a sketch of each card. Player Preto (1.61.0) is the
            // same sketch in red on black, with embers.
            StudioPreset.SHORT_PREVIEW, StudioPreset.SHORT_BLACK_PLAYER, StudioPreset.COVER_BLACK_PLAYER -> {
                val preto=preset!=StudioPreset.SHORT_PREVIEW
                val accent=if(preto) Color(0xFFFF2A2A) else Color.White
                drawRect(Color.Black)
                if(preto) for(i in 0 until 14) {
                    val ex=w*((i*37)%100)/100f; val ey=h*((i*53)%100)/100f
                    drawCircle(Color(0xFFFF5A3C).copy(alpha=.35f+.4f*((i*7)%5)/5f),1.1.dp.toPx(),Offset(ex,ey))
                }
                val s=h*.18f
                if(preto) drawRoundRect(accent.copy(alpha=.55f),
                    Offset(w*.5f-s/2f-2.dp.toPx(),h*.10f-2.dp.toPx()),
                    androidx.compose.ui.geometry.Size(s+4.dp.toPx(),s+4.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(s*.14f),style=Stroke(1.2.dp.toPx()))
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF5B5B6B),Color(0xFFD9D9E0))),
                    Offset(w*.5f-s/2f,h*.10f),androidx.compose.ui.geometry.Size(s,s),
                    androidx.compose.ui.geometry.CornerRadius(s*.12f))
                drawLine(Color.White,Offset(w*.36f,h*.40f),Offset(w*.64f,h*.40f),2.dp.toPx())
                drawLine(Color.Gray,Offset(w*.42f,h*.48f),Offset(w*.58f,h*.48f),1.4.dp.toPx())
                drawLine(accent.copy(alpha=.35f),Offset(w*.20f,h*.60f),Offset(w*.80f,h*.60f),1.4.dp.toPx())
                drawLine(accent,Offset(w*.20f,h*.60f),Offset(w*.52f,h*.60f),1.8.dp.toPx())
                drawCircle(Color.White,h*.06f,Offset(w*.14f,h*.60f),style=Stroke(1.dp.toPx()))
                drawCircle(Color.White,h*.06f,Offset(w*.86f,h*.60f))
                val wy=h*.80f
                drawRoundRect(accent,Offset(w*.38f,wy-h*.09f),androidx.compose.ui.geometry.Size(w*.12f,h*.18f),
                    androidx.compose.ui.geometry.CornerRadius(h*.03f))
                var x=w*.03f; var k=0
                while(x<w) {
                    val bh=h*(if(k%2==0) .07f else .035f)
                    val inside=x in w*.38f..w*.50f
                    val inWindow=x in w*.38f..w*.62f
                    drawLine(when { inside -> Color(0xFF202020)
                        preto && inWindow -> accent
                        preto -> accent.copy(alpha=.55f)
                        else -> Color.White },Offset(x,wy-bh),Offset(x,wy+bh),1.5.dp.toPx(),
                        cap=androidx.compose.ui.graphics.StrokeCap.Round)
                    x+=w*.045f; k++
                }
                drawRoundRect(if(preto) accent.copy(alpha=.8f) else Color.Gray,
                    Offset(w*.38f,wy-h*.09f),androidx.compose.ui.geometry.Size(w*.24f,h*.18f),
                    androidx.compose.ui.geometry.CornerRadius(h*.03f),style=Stroke(1.dp.toPx()))
            }
            StudioPreset.SHORT_GLASS -> {
                drawRect(Color(0xFF121214))
                for(i in 1..6) drawCircle(Color.White.copy(alpha=.10f+.04f*i),w*.09f*i,Offset(w*.62f,h*.70f),
                    style=Stroke(1.dp.toPx()))
                val cw=w*.50f; val ch=h*.80f
                drawRoundRect(Color(0xCC26262A),Offset(w*.25f,h*.10f),androidx.compose.ui.geometry.Size(cw,ch),
                    androidx.compose.ui.geometry.CornerRadius(h*.08f))
                val s=h*.28f
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF0E3B2C),Color(0xFF3BF5A6))),
                    Offset(w*.5f-s/2f,h*.17f),androidx.compose.ui.geometry.Size(s,s),
                    androidx.compose.ui.geometry.CornerRadius(s*.08f))
                drawLine(Color.White,Offset(w*.30f,h*.56f),Offset(w*.55f,h*.56f),1.6.dp.toPx())
                drawLine(Color.Gray,Offset(w*.30f,h*.64f),Offset(w*.45f,h*.64f),1.2.dp.toPx())
                drawLine(Color.White.copy(alpha=.4f),Offset(w*.30f,h*.74f),Offset(w*.70f,h*.74f),1.dp.toPx())
                drawLine(Color.White,Offset(w*.30f,h*.74f),Offset(w*.46f,h*.74f),1.dp.toPx())
                drawLine(Color(0xFFFF3B6B).copy(alpha=.7f),Offset(w*.27f,h*.40f),Offset(w*.73f,h*.40f),1.dp.toPx())
                drawLine(Color(0xFF3BC8FF).copy(alpha=.7f),Offset(w*.26f,h*.42f),Offset(w*.72f,h*.42f),1.dp.toPx())
            }
            StudioPreset.SHORT_CAPSULE -> {
                drawRect(Color.Black)
                val pw=w*.84f; val ph=h*.42f; val tl=Offset(w*.08f,h*.18f)
                drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF6FE3F5),Color(0xFF3366FF))),
                    Offset(tl.x-2.dp.toPx(),tl.y-2.dp.toPx()),
                    androidx.compose.ui.geometry.Size(pw+4.dp.toPx(),ph+4.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(ph),style=Stroke(1.4.dp.toPx()))
                drawRoundRect(Color(0xFF05080C),tl,androidx.compose.ui.geometry.Size(pw,ph),
                    androidx.compose.ui.geometry.CornerRadius(ph/2f))
                for(i in 0 until 10) {
                    val path=androidx.compose.ui.graphics.Path()
                    for(j in 0..24) {
                        val x=tl.x+ph*.5f+(pw-ph)*j/24f
                        val y=tl.y+ph*.5f+ph*.25f*sin(j*.45+i*.32).toFloat()*cos(i*.3).toFloat()
                        if(j==0) path.moveTo(x,y) else path.lineTo(x,y)
                    }
                    drawPath(path,Color(0xFFBFD3E6).copy(alpha=.55f),style=Stroke(.6.dp.toPx()))
                }
                drawCircle(Brush.linearGradient(listOf(Color(0xFF1B2A44),Color(0xFFE8A84A))),ph*.38f,
                    Offset(tl.x+ph*.55f,tl.y+ph*.5f))
                drawCircle(Color.White,ph*.12f,Offset(w*.58f,tl.y+ph*.72f))
                drawLine(Color.White.copy(alpha=.8f),Offset(w*.40f,h*.78f),Offset(w*.60f,h*.78f),1.dp.toPx())
            }
            // Templates 3.0 (1.53.0): lasers, hyperspace and the neon tunnel.
            StudioPreset.COVER_MIX, StudioPreset.COVER_HYPER, StudioPreset.SHORT_LASERS, StudioPreset.SHORT_TUNNEL -> {
                fun sz(a: Float, b: Float)=androidx.compose.ui.geometry.Size(a,b)
                fun cr(r: Float)=androidx.compose.ui.geometry.CornerRadius(r)
                val pink=Color(0xFFFF4FD8); val cyan=Color(0xFF36C8FF)
                drawRect(Color(0xFF05060C))
                val mid=Offset(w*.5f,h*.5f)
                fun cover(c: Offset, side: Float) {
                    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF241046),pink,cyan),
                        Offset(c.x-side/2f,c.y-side/2f),Offset(c.x+side/2f,c.y+side/2f)),
                        Offset(c.x-side/2f,c.y-side/2f),sz(side,side),cr(side*.10f))
                }
                fun lasers() {
                    for(i in 0 until 8) {
                        val side=if(i<4) -1f else 1f; val k=i%4
                        val a=PI/2+side*(.18+.20*k)
                        val o=Offset(w*.5f+side*w*.30f,h)
                        drawLine(listOf(pink,cyan,Color(0xFF7CFF6B),Color(0xFFFFD166))[k].copy(alpha=.75f),o,
                            Offset(o.x-cos(a).toFloat()*h*1.4f,o.y-sin(a).toFloat()*h*1.4f),1.1.dp.toPx())
                    }
                }
                fun stars() {
                    for(i in 0 until 40) {
                        val a=i*2.399; val r=(.15f+((i*37)%23)/23f*.85f)*w*.6f
                        val d=Offset(cos(a).toFloat(),sin(a).toFloat())
                        drawLine(Color.White.copy(alpha=.7f),Offset(mid.x+d.x*r*.7f,mid.y+d.y*r*.7f),
                            Offset(mid.x+d.x*r,mid.y+d.y*r),.9.dp.toPx())
                    }
                }
                fun tunnel() {
                    for(i in 0 until 6) {
                        val f=(.25f+i*.16f); val hw=w*.5f*f; val hh=h*.5f*f
                        drawRoundRect(cyan.copy(alpha=.75f-i*.1f),Offset(mid.x-hw,mid.y-hh),sz(hw*2f,hh*2f),
                            cr(hh*.15f),style=Stroke(1.dp.toPx()))
                    }
                }
                when(preset) {
                    StudioPreset.COVER_MIX -> {
                        lasers(); cover(mid,h*.46f)
                        for(i in 0 until 4) drawLine(Color.White.copy(alpha=if(i==1) .95f else .45f),
                            Offset(w*.05f,h*(.12f+i*.07f)),Offset(w*.24f,h*(.12f+i*.07f)),1.4.dp.toPx())
                        drawRoundRect(Color(0xE0101018),Offset(w*.05f,h*.74f),sz(w*.34f,h*.14f),cr(h*.03f))
                        drawRoundRect(Color(0xFFFFD166),Offset(w*.065f,h*.76f),sz(h*.10f,h*.10f),cr(h*.02f))
                        drawLine(Color.White,Offset(w*.14f,h*.81f),Offset(w*.34f,h*.81f),1.4.dp.toPx())
                    }
                    StudioPreset.COVER_HYPER -> { stars(); cover(mid,h*.50f) }
                    StudioPreset.SHORT_LASERS -> {
                        lasers()
                        drawRoundRect(pink,Offset(w*.30f,h*.30f),sz(w*.40f,h*.40f),cr(h*.20f),style=Stroke(1.4.dp.toPx()))
                        drawRoundRect(Color(0xFF05080C),Offset(w*.31f,h*.32f),sz(w*.38f,h*.36f),cr(h*.18f))
                        cover(Offset(w*.40f,h*.5f),h*.24f)
                        drawRoundRect(Color(0xE0101012),Offset(w*.36f,h*.10f),sz(w*.28f,h*.09f),cr(h*.045f))
                    }
                    else -> {
                        tunnel()
                        drawRoundRect(Color(0xB326262A),Offset(w*.30f,h*.12f),sz(w*.40f,h*.76f),cr(h*.08f))
                        cover(Offset(w*.5f,h*.36f),h*.28f)
                        drawRoundRect(Color.White,Offset(w*.38f,h*.66f),sz(w*.24f,h*.10f),cr(h*.03f))
                        for(y in 0 until 12) drawLine(Color.White.copy(alpha=.06f),Offset(0f,h*y/12f),Offset(w,h*y/12f),.6.dp.toPx())
                    }
                }
            }
            // Templates 2.0 (1.19.0): deep colour, neon floor, wave line, cover moved or hidden.
            StudioPreset.COVER_NEON_SIDE, StudioPreset.COVER_HORIZON, StudioPreset.COVER_LIQUID,
            StudioPreset.SHORT_POSTER, StudioPreset.SHORT_AURORA, StudioPreset.SHORT_HORIZON -> {
                val neon=Color(0xFF7FA8FF); val pink=Color(0xFFFF5FA8)
                fun sz(a: Float, b: Float)=androidx.compose.ui.geometry.Size(a,b)
                fun cr(r: Float)=androidx.compose.ui.geometry.CornerRadius(r)
                fun deep() {
                    drawRect(Brush.verticalGradient(listOf(Color(0xFF05060C),Color(0xFF14204A))))
                    drawCircle(Brush.radialGradient(listOf(neon.copy(alpha=.35f),Color.Transparent),
                        Offset(w*.5f,h*.92f),w*.5f),w*.5f,Offset(w*.5f,h*.92f))
                }
                fun grid(horizon: Float) {
                    for(i in -6..6) drawLine(neon.copy(alpha=.35f),Offset(w*.5f+i*w*.02f,horizon),
                        Offset(w*.5f+i*w*.16f,h),.8.dp.toPx())
                    var y=horizon; var g=h*.02f
                    while(y<h) { drawLine(neon.copy(alpha=.30f),Offset(0f,y),Offset(w,y),.7.dp.toPx()); g*=1.45f; y+=g }
                    drawLine(neon.copy(alpha=.8f),Offset(0f,horizon),Offset(w,horizon),1.dp.toPx())
                }
                fun wave(cy: Float, x0: Float, x1: Float, amp: Float) {
                    for(sgn in listOf(1f,-1f)) {
                        val path=Path()
                        for(j in 0..40) {
                            val t=j/40f; val x=x0+(x1-x0)*t
                            val taper=sin(PI*t).toFloat()
                            val y=cy+sgn*amp*taper*sin(t*PI*7).toFloat()
                            if(j==0) path.moveTo(x,y) else path.lineTo(x,y)
                        }
                        drawPath(path,Color.White.copy(alpha=.9f),style=Stroke(1.dp.toPx()))
                    }
                }
                fun cover(tl: Offset, side: Float) {
                    drawRoundRect(neon.copy(alpha=.35f),Offset(tl.x-2.dp.toPx(),tl.y-2.dp.toPx()),
                        sz(side+4.dp.toPx(),side+4.dp.toPx()),cr(side*.12f))
                    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF241046),pink,Color(0xFF36C8FF)),
                        tl,Offset(tl.x+side,tl.y+side)),tl,sz(side,side),cr(side*.10f))
                }
                fun title(x: Float, y: Float, len: Float, center: Boolean) {
                    val x0=if(center) x-len/2f else x
                    drawLine(Color.White,Offset(x0,y),Offset(x0+len,y),3.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                    val l2=len*.6f; val x2=if(center) x-l2/2f else x
                    drawLine(Color.White.copy(alpha=.6f),Offset(x2,y+h*.09f),Offset(x2+l2,y+h*.09f),1.6.dp.toPx(),
                        cap=androidx.compose.ui.graphics.StrokeCap.Round)
                }
                when(preset) {
                    StudioPreset.COVER_NEON_SIDE -> {
                        deep(); grid(h*.56f)
                        cover(Offset(w*.08f,h*.20f),h*.52f)
                        title(w*.50f,h*.38f,w*.40f,false)
                        wave(h*.86f,w*.06f,w*.94f,h*.06f)
                    }
                    StudioPreset.COVER_HORIZON -> {
                        deep()
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0x5532E0C4),Color.Transparent),
                            h*.08f,h*.55f))
                        grid(h*.56f); wave(h*.56f,w*.04f,w*.96f,h*.10f)
                        title(w*.5f,h*.24f,w*.50f,true)
                    }
                    StudioPreset.COVER_LIQUID -> {
                        drawRect(Brush.linearGradient(listOf(Color(0xFF2A1640),Color(0xFF6A2C5C),Color(0xFF203A6A))))
                        val side=h*.54f; val tl=Offset(w*.5f-side/2f,h*.5f-side/2f)
                        val path=Path()
                        for(j in 0..64) {
                            val a=j/64f*2*PI
                            val r=side*.66f+side*.06f*sin(a*3+.6).toFloat()+side*.03f*sin(a*5).toFloat()
                            val x=w*.5f+r*cos(a).toFloat(); val y=h*.5f+r*sin(a).toFloat()
                            if(j==0) path.moveTo(x,y) else path.lineTo(x,y)
                        }
                        drawPath(path,Color.White.copy(alpha=.85f),style=Stroke(1.dp.toPx()))
                        cover(tl,side)
                        for(i in 0..3) drawLine(Color.White.copy(alpha=.10f),Offset(w*.05f,-h*.1f),
                            Offset(w*(.35f+i*.15f),h*1.1f),w*.05f)
                        drawRoundRect(Color.White.copy(alpha=.9f),Offset(w*.05f,h*.07f),sz(h*.14f,h*.14f),cr(h*.03f))
                    }
                    StudioPreset.SHORT_POSTER -> {
                        deep(); grid(h*.70f)
                        val side=h*.42f; cover(Offset(w*.5f-side/2f,h*.08f),side)
                        title(w*.5f,h*.62f,w*.30f,true)
                        wave(h*.86f,w*.20f,w*.80f,h*.05f)
                    }
                    StudioPreset.SHORT_AURORA -> {
                        drawRect(Color(0xFF0D0E18))
                        for(i in 0..2) drawRect(Brush.verticalGradient(listOf(Color.Transparent,
                            listOf(Color(0x6632E0C4),Color(0x557F5CFF),Color(0x44FF5FA8))[i],Color.Transparent),
                            h*(.05f+i*.12f),h*(.45f+i*.12f)))
                        drawRoundRect(Color(0xB326262A),Offset(w*.27f,h*.10f),sz(w*.46f,h*.80f),cr(h*.08f))
                        val side=h*.30f; cover(Offset(w*.5f-side/2f,h*.17f),side)
                        drawRoundRect(Color.White.copy(alpha=.8f),Offset(w*.5f-side/2f-3.dp.toPx(),h*.17f-3.dp.toPx()),
                            sz(side+6.dp.toPx(),side+6.dp.toPx()),cr(side*.14f),style=Stroke(.8.dp.toPx()))
                        drawLine(Color.White,Offset(w*.32f,h*.60f),Offset(w*.56f,h*.60f),1.6.dp.toPx())
                        drawLine(Color.White.copy(alpha=.4f),Offset(w*.32f,h*.74f),Offset(w*.68f,h*.74f),1.dp.toPx())
                    }
                    else -> {
                        deep()
                        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0x5532E0C4),Color.Transparent),
                            h*.05f,h*.60f))
                        grid(h*.66f); wave(h*.52f,w*.20f,w*.80f,h*.09f)
                        title(w*.5f,h*.28f,w*.34f,true)
                    }
                }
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
            // Paredão de Som: speaker wall, crowned SS in the centre, LEDs lit.
            StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO -> {
                val pink=Color(0xFFFF2E88); val purple=Color(0xFF7B2FFF)
                drawRect(Color(0xFF05040C))
                drawCircle(Brush.radialGradient(listOf(purple.copy(alpha=.45f),Color.Transparent),
                    center,w*.55f),w*.55f,center)
                val cols=if(preset==StudioPreset.PAREDAO) 7 else 4
                val rows=if(preset==StudioPreset.PAREDAO) 4 else 6
                val cw=w*.92f/cols; val ch=h*.82f/rows
                val x0=w*.04f; val y0=h*.05f
                for(cx in 0 until cols) for(cy in 0 until rows) {
                    val tl=Offset(x0+cw*cx+cw*.05f,y0+ch*cy+ch*.05f)
                    val sz=androidx.compose.ui.geometry.Size(cw*.90f,ch*.90f)
                    drawRoundRect(Color(0xFF14161F),tl,sz,
                        androidx.compose.ui.geometry.CornerRadius(ch*.08f))
                    val cc=Offset(tl.x+sz.width/2f,tl.y+sz.height*.44f)
                    val r=min(sz.width,sz.height)*.30f
                    drawCircle(Color(0xFF262A38),r,cc)
                    drawCircle(pink.copy(alpha=.55f),r,cc,style=Stroke(1.dp.toPx()))
                    drawCircle(Color(0xFF0B0C12),r*.38f,cc)
                    drawLine(if((cx+cy)%2==0) pink else purple,
                        Offset(tl.x+sz.width*.18f,tl.y+sz.height*.86f),
                        Offset(tl.x+sz.width*.82f,tl.y+sz.height*.86f),1.6.dp.toPx(),
                        cap=androidx.compose.ui.graphics.StrokeCap.Round)
                }
                val pw=w*.34f; val ph=h*.46f
                val ptl=Offset(w*.5f-pw/2f,h*.5f-ph/2f)
                drawRoundRect(Color(0xFF0A0616),ptl,androidx.compose.ui.geometry.Size(pw,ph),
                    androidx.compose.ui.geometry.CornerRadius(ph*.10f))
                drawRoundRect(pink,ptl,androidx.compose.ui.geometry.Size(pw,ph),
                    androidx.compose.ui.geometry.CornerRadius(ph*.10f),style=Stroke(1.4.dp.toPx()))
                // Crown over two S arcs.
                val crown=Path()
                val kx=w*.5f; val ky=h*.5f-ph*.30f; val kw=pw*.26f; val kh=ph*.16f
                crown.moveTo(kx-kw,ky+kh); crown.lineTo(kx-kw,ky-kh*.4f)
                crown.lineTo(kx-kw*.45f,ky+kh*.25f); crown.lineTo(kx,ky-kh)
                crown.lineTo(kx+kw*.45f,ky+kh*.25f); crown.lineTo(kx+kw,ky-kh*.4f)
                crown.lineTo(kx+kw,ky+kh); crown.close()
                drawPath(crown,pink,style=Stroke(1.6.dp.toPx()))
                for(sgn in listOf(-1f,1f)) {
                    val sp=Path(); val sx=w*.5f+sgn*pw*.17f; val sy=h*.56f
                    val sr=pw*.13f
                    sp.moveTo(sx+sr,sy-sr*1.15f)
                    sp.cubicTo(sx-sr*1.3f,sy-sr*1.5f,sx-sr*1.2f,sy-sr*.1f,sx,sy)
                    sp.cubicTo(sx+sr*1.2f,sy+sr*.1f,sx+sr*1.3f,sy+sr*1.4f,sx-sr,sy+sr*1.25f)
                    drawPath(sp,Brush.linearGradient(listOf(pink,purple),
                        Offset(sx,sy-sr*1.5f),Offset(sx,sy+sr*1.5f)),
                        style=Stroke(2.2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round))
                }
                drawLine(Color.White,Offset(w*.36f,h*.90f),Offset(w*.64f,h*.90f),2.dp.toPx(),
                    cap=androidx.compose.ui.graphics.StrokeCap.Round)
            }
            // 1.69.0 — Painel Turbo / Redline: instrument cluster with RPM dials & shift-light bar.
            StudioPreset.TURBO_REDLINE, StudioPreset.SHORT_TURBO_REDLINE -> {
                val red = Color(0xFFFF1E2D); val amber = Color(0xFFFF8A00)
                drawRect(Color(0xFF06070C))
                // Shift-light bar at top.
                for (i in 0 until 7) {
                    val x = w * (.20f + .60f * i / 6f)
                    val c = if (i in 2..4) red else amber
                    drawCircle(c, 2.dp.toPx(), Offset(x, h * .14f))
                }
                // Dual dials in landscape or big dial + OLED in portrait.
                val r = unit * .25f
                if (preset == StudioPreset.TURBO_REDLINE) {
                    for (side in listOf(-1f, 1f)) {
                        val dc = Offset(w * .5f + side * w * .28f, h * .54f)
                        drawCircle(Color(0xFF131620), r, dc)
                        drawCircle(if (side < 0f) red else amber, r, dc, style = Stroke(1.6.dp.toPx()))
                        drawLine(Color.White, dc, Offset(dc.x + r * .68f, dc.y - r * .48f), 1.6.dp.toPx())
                    }
                    val box = unit * .28f
                    drawRoundRect(Color(0xFF0D1019), Offset(w * .5f - box / 2f, h * .54f - box / 2f),
                        androidx.compose.ui.geometry.Size(box, box), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                    drawRoundRect(red, Offset(w * .5f - box / 2f, h * .54f - box / 2f),
                        androidx.compose.ui.geometry.Size(box, box), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                        style = Stroke(1.2.dp.toPx()))
                } else {
                    val dc = Offset(w * .5f, h * .46f)
                    drawCircle(Color(0xFF131620), r * 1.15f, dc)
                    drawCircle(red, r * 1.15f, dc, style = Stroke(2.dp.toPx()))
                    drawLine(Color.White, dc, Offset(dc.x + r * .8f, dc.y - r * .4f), 1.8.dp.toPx())
                    drawLine(amber, Offset(w * .32f, h * .82f), Offset(w * .68f, h * .82f), 2.dp.toPx())
                }
            }
            // 1.69.0 — Gaiola de Lasers: metallic truss, crossing beams, P3 LED jumbotron & cold sparks.
            StudioPreset.LASER_CAGE, StudioPreset.SHORT_LASER_CAGE -> {
                val neon = Color(0xFF00FFA3); val pink = Color(0xFFFF2E88)
                drawRect(Color(0xFF05060D))
                for (i in 0 until 4) {
                    val ox = if (i < 2) w * .12f else w * .88f
                    val tx = w * (.20f + .60f * i / 3f)
                    drawLine((if (i % 2 == 0) neon else pink).copy(alpha = .55f),
                        Offset(ox, h * .10f), Offset(tx, h * .92f), 2.2.dp.toPx())
                }
                // Truss frame.
                drawRect(Color(0xFF282D3B), Offset(w * .08f, h * .08f),
                    androidx.compose.ui.geometry.Size(w * .84f, h * .76f), style = Stroke(2.2.dp.toPx()))
                // Central P3 LED matrix screen.
                val sw = w * .44f; val sh = h * .40f
                val tl = Offset(w * .5f - sw / 2f, h * .46f - sh / 2f)
                drawRoundRect(Color(0xFF0B101C), tl, androidx.compose.ui.geometry.Size(sw, sh),
                    androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                drawRoundRect(neon, tl, androidx.compose.ui.geometry.Size(sw, sh),
                    androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = Stroke(1.4.dp.toPx()))
                // Cold spark dots at the stage base.
                for (s in listOf(.22f, .78f)) {
                    for (k in 0 until 5) {
                        drawCircle(Color(0xFFFFDF8E), 1.3.dp.toPx(),
                            Offset(w * s + ((k - 2) * 2.5f), h * (.84f - k * .05f)))
                    }
                }
            }
            // 1.69.0 — Player Brutalista OLED: pure black with Estúdio Noturno amber accents.
            StudioPreset.COVER_BRUTAL_OLED, StudioPreset.SHORT_BRUTAL_OLED -> {
                val amber = Color(0xFFF8910E)
                drawRect(Color.Black)
                val s = h * .22f
                drawRoundRect(amber.copy(alpha = .85f), Offset(w * .5f - s / 2f - 2.dp.toPx(), h * .11f - 2.dp.toPx()),
                    androidx.compose.ui.geometry.Size(s + 4.dp.toPx(), s + 4.dp.toPx()),
                    androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = Stroke(1.3.dp.toPx()))
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF1F1914), amber.copy(alpha = .65f))),
                    Offset(w * .5f - s / 2f, h * .11f), androidx.compose.ui.geometry.Size(s, s),
                    androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                drawLine(Color.White, Offset(w * .34f, h * .44f), Offset(w * .66f, h * .44f), 2.dp.toPx())
                drawLine(amber, Offset(w * .20f, h * .60f), Offset(w * .56f, h * .60f), 1.8.dp.toPx())
                drawLine(amber.copy(alpha = .35f), Offset(w * .56f, h * .60f), Offset(w * .80f, h * .60f), 1.4.dp.toPx())
                val wy = h * .79f
                for (i in 0 until 15) {
                    val x = w * (.10f + .80f * i / 14f)
                    val bh = h * (.03f + .06f * ((i * 5) % 4) / 3f)
                    drawLine(if (i in 5..9) amber else Color.White.copy(alpha = .55f),
                        Offset(x, wy - bh), Offset(x, wy + bh), 1.4.dp.toPx())
                }
            }
            // 1.73.0 — Spectrum Circular: solid mirrored ring around the disc.
            StudioPreset.SPECTRUM_RING, StudioPreset.SHORT_SPECTRUM_RING -> {
                drawRect(Color(0xFF07060F))
                val r = unit * .20f
                val bars = 36
                for (k in 0 until bars) {
                    val a = PI * k / bars
                    val amp = .22f + .70f * ((k * 11) % 7) / 6f
                    val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
                    val r1 = r * (1f + amp)
                    val tone = if (amp > .65f) Color(0xFFFF2E88) else Color(0xFF7B2FFF)
                    drawLine(tone.copy(alpha = .92f),
                        Offset(center.x + dx * r, center.y + dy * r),
                        Offset(center.x + dx * r1, center.y + dy * r1), 3.4.dp.toPx())
                    drawLine(tone.copy(alpha = .92f),
                        Offset(center.x - dx * r, center.y + dy * r),
                        Offset(center.x - dx * r1, center.y + dy * r1), 3.4.dp.toPx())
                }
                drawCircle(Color(0xFF14101F), r, center)
                drawCircle(Color(0xFFFF2E88), r, center, style = Stroke(1.1.dp.toPx()))
                drawCircle(Color.White.copy(alpha = .75f), r * .34f, center)
            }
            // 1.73.0 — Saulo Songs Spectrum: solid white ring, red tips, black disc.
            StudioPreset.SAULO_SONGS -> {
                val red = Color(0xFFFF2236)
                drawRect(Color(0xFF0A0306))
                val r = unit * .21f
                val bars = 40
                for (k in 0 until bars) {
                    val a = 2 * PI * k / bars
                    val amp = .18f + .65f * ((k * 13) % 7) / 6f
                    val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
                    val r1 = r * (1f + amp)
                    drawLine(Color.White.copy(alpha = .92f),
                        Offset(center.x + dx * r, center.y + dy * r),
                        Offset(center.x + dx * r1, center.y + dy * r1), 3.6.dp.toPx())
                    drawCircle(red, 1.3.dp.toPx(), Offset(center.x + dx * r1, center.y + dy * r1))
                }
                drawCircle(Color.Black, r, center)
                drawCircle(red, r, center, style = Stroke(1.2.dp.toPx()))
            }
            // 1.71.0 — Shorts neon: the black player's card in the channel colours.
            StudioPreset.SHORT_COROA_NEON -> {
                val pink = Color(0xFFFF4FD8); val purple = Color(0xFF9D6BFF)
                drawRect(Color.Black)
                for (i in 0 until 3) {
                    val inset = w * (.10f + .09f * i)
                    drawRoundRect(if (i % 2 == 0) pink else purple,
                        Offset(inset, h * (.08f + .07f * i)),
                        androidx.compose.ui.geometry.Size(w - 2 * inset, h * (.84f - .14f * i)),
                        androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                        style = Stroke((1.6f - .4f * i).dp.toPx()))
                }
                val s = h * .20f
                drawRoundRect(Brush.linearGradient(listOf(purple, pink)),
                    Offset(w * .5f - s / 2f, h * .16f),
                    androidx.compose.ui.geometry.Size(s, s),
                    androidx.compose.ui.geometry.CornerRadius(s * .12f))
                drawLine(Color.White, Offset(w * .36f, h * .48f), Offset(w * .64f, h * .48f), 2.dp.toPx())
                drawLine(pink, Offset(w * .22f, h * .62f), Offset(w * .58f, h * .62f), 1.8.dp.toPx())
                drawLine(pink.copy(alpha = .35f), Offset(w * .58f, h * .62f), Offset(w * .78f, h * .62f), 1.4.dp.toPx())
            }
            StudioPreset.SHORT_CAPA_ORBITA -> {
                val purple = Color(0xFFB06BFF); val pink = Color(0xFFFF4FD8)
                drawRect(Color.Black)
                val r = unit * .30f
                for (k in 0 until 28) {
                    val a = 2 * PI * k / 28
                    val amp = .10f + .30f * ((k * 7) % 5) / 4f
                    val dx = sin(a).toFloat(); val dy = -cos(a).toFloat()
                    drawLine(pink.copy(alpha = .85f),
                        Offset(center.x + dx * r, center.y + dy * r),
                        Offset(center.x + dx * r * (1f + amp), center.y + dy * r * (1f + amp)),
                        1.3.dp.toPx())
                }
                val s = h * .34f
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF241536), purple)),
                    Offset(w * .5f - s / 2f, h * .5f - s / 2f),
                    androidx.compose.ui.geometry.Size(s, s),
                    androidx.compose.ui.geometry.CornerRadius(s * .10f))
                drawLine(Color.White, Offset(w * .36f, h * .86f), Offset(w * .64f, h * .86f), 2.dp.toPx())
            }
            StudioPreset.SHORT_BARRAS_BAILE -> {
                val pink = Color(0xFFFF2E88); val purple = Color(0xFF9D6BFF)
                drawRect(Color.Black)
                for (i in 0 until 9) {
                    val y = h * (.10f + .10f * i)
                    val len = w * (.06f + .16f * ((i * 5) % 4) / 3f)
                    drawLine(purple, Offset(0f, y), Offset(len, y), 2.4.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(pink, Offset(w - len, y), Offset(w, y), 2.4.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
                val s = h * .22f
                drawRoundRect(Brush.linearGradient(listOf(Color(0xFF2A0B1E), pink)),
                    Offset(w * .5f - s / 2f, h * .14f),
                    androidx.compose.ui.geometry.Size(s, s),
                    androidx.compose.ui.geometry.CornerRadius(s * .12f))
                drawLine(Color.White, Offset(w * .36f, h * .50f), Offset(w * .64f, h * .50f), 2.dp.toPx())
                drawLine(pink, Offset(w * .24f, h * .64f), Offset(w * .60f, h * .64f), 1.8.dp.toPx())
                drawLine(pink.copy(alpha = .35f), Offset(w * .60f, h * .64f), Offset(w * .76f, h * .64f), 1.4.dp.toPx())
            }
            // 1.74.0 — Player Caleidoscópio: mirrored cover wedges behind
            // the dark glass card, cover left, player column right.
            StudioPreset.KALEIDO_PLAYER, StudioPreset.SHORT_KALEIDO_PLAYER -> {
                val pink=Color(0xFFFF2E88); val purple=Color(0xFF7B2FFF)
                drawRect(Color(0xFF150826))
                // Kaleidoscope wedges: mirrored triangles in brand tones.
                for(k in 0 until 8) {
                    val a0=PI*k/4.0; val a1=PI*(k+1)/4.0
                    val wedge=Path()
                    wedge.moveTo(center.x,center.y)
                    wedge.lineTo(center.x+(w*.75f*sin(a0)).toFloat(),
                        center.y-(h*.85f*cos(a0)).toFloat())
                    wedge.lineTo(center.x+(w*.75f*sin(a1)).toFloat(),
                        center.y-(h*.85f*cos(a1)).toFloat())
                    wedge.close()
                    drawPath(wedge,if(k%2==0) purple.copy(alpha=.55f)
                        else pink.copy(alpha=.38f))
                }
                drawCircle(Brush.radialGradient(
                    listOf(Color.Transparent,Color.Black.copy(alpha=.55f)),
                    center,w*.62f),w*.62f,center)
                // Glass card.
                val cw=w*.80f; val ch=h*.72f
                val ctl=Offset(w*.5f-cw/2f,h*.5f-ch/2f)
                drawRoundRect(Color(0xE61A1226),ctl,
                    androidx.compose.ui.geometry.Size(cw,ch),
                    androidx.compose.ui.geometry.CornerRadius(h*.09f))
                drawRoundRect(pink.copy(alpha=.75f),ctl,
                    androidx.compose.ui.geometry.Size(cw,ch),
                    androidx.compose.ui.geometry.CornerRadius(h*.09f),
                    style=Stroke(1.2.dp.toPx()))
                // Cover square on the left.
                val side=ch*.78f
                val atl=Offset(ctl.x+cw*.05f,h*.5f-side/2f)
                drawRoundRect(Brush.linearGradient(listOf(purple,pink),
                    atl,Offset(atl.x+side,atl.y+side)),atl,
                    androidx.compose.ui.geometry.Size(side,side),
                    androidx.compose.ui.geometry.CornerRadius(side*.10f))
                drawCircle(Color.White.copy(alpha=.8f),side*.13f,
                    Offset(atl.x+side/2f,atl.y+side/2f))
                // Player column: kicker, title, waveform, buttons, volume.
                val x0=atl.x+side+cw*.06f; val x1=ctl.x+cw*.94f
                drawLine(pink,Offset(x0,ctl.y+ch*.20f),
                    Offset(x0+(x1-x0)*.45f,ctl.y+ch*.20f),1.6.dp.toPx(),
                    cap=androidx.compose.ui.graphics.StrokeCap.Round)
                for(i in 0 until 4) {
                    val bx=x0+(x1-x0)*.55f+i*(x1-x0)*.07f
                    val bh=ch*(.05f+.05f*((i*3)%3)/2f)
                    drawLine(Color.White,Offset(bx,ctl.y+ch*.20f-bh),
                        Offset(bx,ctl.y+ch*.20f+bh),1.4.dp.toPx(),
                        cap=androidx.compose.ui.graphics.StrokeCap.Round)
                }
                drawLine(Color.White,Offset(x0,ctl.y+ch*.38f),
                    Offset(x0+(x1-x0)*.80f,ctl.y+ch*.38f),2.dp.toPx(),
                    cap=androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(Color.Gray,Offset(x0,ctl.y+ch*.50f),
                    Offset(x0+(x1-x0)*.50f,ctl.y+ch*.50f),1.4.dp.toPx(),
                    cap=androidx.compose.ui.graphics.StrokeCap.Round)
                val wy=ctl.y+ch*.66f
                for(i in 0 until 12) {
                    val bx=x0+(x1-x0)*i/11f
                    val bh=ch*(.03f+.07f*((i*5)%4)/3f)
                    drawLine(if(i<6) pink else Color.White.copy(alpha=.55f),
                        Offset(bx,wy-bh),Offset(bx,wy+bh),1.4.dp.toPx(),
                        cap=androidx.compose.ui.graphics.StrokeCap.Round)
                }
                for(i in 0 until 5) {
                    val bx=x0+(x1-x0)*(.08f+.21f*i)
                    drawCircle(if(i==2) Color.White else Color.LightGray,
                        ch*.045f,Offset(bx,ctl.y+ch*.84f))
                }
                drawLine(Color.White.copy(alpha=.8f),
                    Offset(x0,ctl.y+ch*.94f),Offset(x1,ctl.y+ch*.94f),
                    1.2.dp.toPx(),cap=androidx.compose.ui.graphics.StrokeCap.Round)
                drawCircle(Color.White,ch*.04f,
                    Offset(x0+(x1-x0)*.78f,ctl.y+ch*.94f))
            }
            else -> {
                drawCircle(tones.middle.copy(alpha=.24f),unit*.27f,center)
                drawCircle(tones.top.copy(alpha=.7f),unit*.27f,center,
                    style=Stroke(width=1.25.dp.toPx()))
            }
        }
    }
}
