package com.eterno.visualizer

import com.eterno.visualizer.render.AveeVizCircleGeometry

import android.opengl.GLES30
import android.util.Log
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * First per-node Bars pass (ShapePath Circle + Segment1 Line) with actual
 * position, scale, radius, gap, provider index, height scale, minimum height,
 * colors and visibility from the .viz. PCM FFT comes from the Eterno timeline.
 *
 * Provider-specific Avee smoothing/normalization and mirror effects are
 * incomplete; do not claim pixel-parity with Avee yet.
 */
internal class AveeGlesBarsPass {
    private var program=0
    private var bandsTexture=0
    private val bytes=ByteBuffer.allocateDirect(64)

    fun resetContext() { program=0; bandsTexture=0 }
    fun release() {
        if(bandsTexture>0)GLES30.glDeleteTextures(1,intArrayOf(bandsTexture),0)
        if(program>0)GLES30.glDeleteProgram(program)
        bandsTexture=0;program=0
    }
    fun setBands(bands: FloatArray) {
        if(bandsTexture==0) {
            val ids=IntArray(1);GLES30.glGenTextures(1,ids,0)
            bandsTexture=ids[0]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,bandsTexture)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_R8,64,1,0,
                GLES30.GL_RED,GLES30.GL_UNSIGNED_BYTE,null)
        }
        bytes.clear()
        for(i in 0 until 64) {
            val v=bands.getOrElse(i){0f}
            bytes.put(((if(v.isFinite()) v.coerceIn(0f,1f) else 0f)*255f).toInt().toByte())
        }
        bytes.flip()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,bandsTexture)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT,1)
        GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D,0,0,0,64,1,
            GLES30.GL_RED,GLES30.GL_UNSIGNED_BYTE,bytes)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT,4)
    }
    fun draw(node:AveeGraphNode,width:Int,height:Int,kick:Float,
        sampleOutCount:Int=64):Boolean {
        if(!node.visible || node.type!="Bars" ||
            node.propertyValue("ShapePath")!="Circle" ||
            node.propertyValue("Segment1")!="Line") return false
        if(program==0)program=buildProgram()
        if(program<=0 || bandsTexture<=0)return false
        val pos=pair(node.propertyValue("position"),.5f,.5f)
        val scale=pair(node.propertyValue("scale"),.37f,.37f)
        val shape=node.rawProperty("ShapePath")
        val radius=shape?.optJSONObject("radius")?.optDouble("v",1.0)?.toFloat()
            ?.takeIf{it.isFinite()}?.coerceIn(.2f,5f) ?: 1f
        val gap=shape?.optJSONObject("gap")?.optDouble("v",0.0)?.toFloat()
            ?.takeIf{it.isFinite()}?.coerceIn(0f,.99f) ?: 0f
        val segment=node.rawProperty("Segment1")
        val from=segment?.optJSONObject("colorFrom")?.optInt("v",-1) ?: -1
        val to=segment?.optJSONObject("colorTo")?.optInt("v",-1) ?: -1
        val minHeight=node.propertyValue("minHeightScale")?.toFloatOrNull()
            ?.coerceIn(0f,1f) ?: .009f
        val heightScale=node.propertyValue("heightScale")?.toFloatOrNull()
            ?.coerceIn(-2f,4f) ?: .85f
        val amp=segment?.optJSONObject("barHeightMultiplier")?.optDouble("v",1.0)
            ?.toFloat()?.coerceIn(-3f,3f) ?: 1f
        val fixed=segment?.optJSONObject("fixedHeight")?.optDouble("v",0.0)
            ?.toFloat()?.coerceIn(-10f,10f) ?: 0f
        val mirror=segment?.optJSONObject("mirror")?.optInt("v",0)==1
        val alternate=segment?.optJSONObject("flipEveryOther")?.optInt("v",0)==1
        AveeVizBlendModes.apply(node.blendMode)
        GLES30.glUseProgram(program)
        fun u1(name:String,v:Float)=GLES30.glUniform1f(
            GLES30.glGetUniformLocation(program,name),v)
        fun u2(name:String,x:Float,y:Float)=GLES30.glUniform2f(
            GLES30.glGetUniformLocation(program,name),x,y)
        fun color(name:String,argb:Int) {
            GLES30.glUniform4f(GLES30.glGetUniformLocation(program,name),
                ((argb ushr 16) and 255)/255f,((argb ushr 8) and 255)/255f,
                (argb and 255)/255f,((argb ushr 24) and 255)/255f)
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,bandsTexture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uBands"),0)
        u2("uSize",width.toFloat(),height.toFloat())
        u2("uPosition",pos[0],pos[1])
        u2("uScale",scale[0],scale[1])
        u1("uRadius",AveeVizCircleGeometry.normalizedRadius(
            width,height,scale[0],scale[1],radius))
        u1("uGap",gap)
        u1("uMinHeight",AveeVizCircleGeometry.normalizedMinBarHeight(
            width,height,minHeight))
        u1("uHeightScale",heightScale*amp)
        u1("uFixedHeight",fixed)
        u1("uSampleCount",sampleOutCount.toFloat().coerceIn(16f,512f))
        u1("uMirror",if(mirror)1f else 0f)
        u1("uAlternate",if(alternate)1f else 0f)
        u1("uKick",kick.coerceIn(0f,1f))
        color("uColorFrom",from);color("uColorTo",to)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true
    }
    private fun pair(text:String?,a:Float,b:Float):FloatArray {
        val s=text.orEmpty().trim().split(Regex("\\s+"))
        return floatArrayOf(
            s.getOrNull(0)?.toFloatOrNull()?.takeIf{it.isFinite()} ?: a,
            s.getOrNull(1)?.toFloatOrNull()?.takeIf{it.isFinite()} ?: b)
    }
    private fun buildProgram():Int {
        fun shader(type:Int,source:String):Int {
            val s=GLES30.glCreateShader(type)
            GLES30.glShaderSource(s,source);GLES30.glCompileShader(s)
            val ok=IntArray(1);GLES30.glGetShaderiv(s,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return s
            Log.e("EternoViz","Bars shader: "+GLES30.glGetShaderInfoLog(s))
            GLES30.glDeleteShader(s);return 0
        }
        val v=shader(GLES30.GL_VERTEX_SHADER,VERT);if(v==0)return -1
        val f=shader(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(f==0){GLES30.glDeleteShader(v);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,v);GLES30.glAttachShader(p,f);GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(v);GLES30.glDeleteShader(f)
        val ok=IntArray(1);GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoViz","Bars link: "+GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p);return -1
    }
    private companion object {
        const val VERT="""#version 300 es
precision highp float;
out vec2 vUv;
void main(){
vec2 p=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
vUv=p*.5+.5;gl_Position=vec4(p,0.,1.);
}"""
        const val FRAG="""#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;
uniform vec2 uSize,uPosition,uScale;
uniform float uRadius,uGap,uMinHeight,uHeightScale,uFixedHeight,uSampleCount,uMirror,uAlternate,uKick;
uniform vec4 uColorFrom,uColorTo;
const float PI=3.141592653589793;
void main(){
vec2 delta=vUv-vec2(uPosition.x,1.-uPosition.y);
float ar=uSize.x/max(uSize.y,1.);
delta.x*=ar;
float angle=atan(delta.y,delta.x);
float q=fract((angle+PI)/(2.*PI));
// Draw actual angular segments rather than a single smooth wavering ring.
float segment=q*uSampleCount;
float segmentIndex=floor(segment);
float within=fract(segment);
float sourceIndex=(segmentIndex+.5)/uSampleCount;
float strength=texture(uBands,vec2(sourceIndex,.5)).r;
// Ported from Avee SegmentPathCircle: the radius is the minimum
// measured screen dimension / 2, supplied in normalized viewport height.
float radius=uRadius;
float distanceToCenter=length(delta);
float pixel=max(.0006,1.5/uSize.y);
float minimum=max(pixel*1.1,uMinHeight);
float amplitude=max(minimum,.048*max(0.,uHeightScale)*strength
  +max(0.,uFixedHeight)*.001+uKick*.0025);
float signedDistance=distanceToCenter-radius;
if(uAlternate>.5 && mod(segmentIndex,2.)>.5)
  signedDistance=-signedDistance;
float outside=smoothstep(-pixel,0.,signedDistance)*
  (1.-smoothstep(amplitude,amplitude+pixel,signedDistance));
if(uMirror>.5) {
  float inside=smoothstep(-amplitude-pixel,-amplitude,signedDistance)*
    (1.-smoothstep(0.,pixel,signedDistance));
  outside=max(outside,inside);
}
float wedge=smoothstep(0.,.11,within)*
  (1.-smoothstep(.89,1.,within));
float gapWindow=1.-step(1.-uGap,q);
vec4 ink=mix(uColorFrom,uColorTo,clamp(strength,0.,1.));
float alpha=ink.a*outside*wedge*gapWindow;
frag=vec4(ink.rgb*alpha,alpha);
}"""
    }
}
