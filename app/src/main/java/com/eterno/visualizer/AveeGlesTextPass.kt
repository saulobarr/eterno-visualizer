package com.eterno.visualizer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import kotlin.math.max
import kotlin.math.min

/**
 * Draws imported Avee Text nodes in the real composition DAG. Supports literal
 * text and TimeCurrent / TimeTotal / TimeRemaining dynamic placeholders.
 *
 * Font assets not included in the .viz archive use an explicit Android fallback
 * instead of suppressing the node. Not pixel-identical to Avee custom typeface.
 */
internal class AveeGlesTextPass {
    private var program=0
    private var texture=0
    private var lastLabel=""
    private var cachedWidth=1
    private var cachedHeight=1
    private var lastColor=0
    private var cachedSize=0f

    fun resetContext() { program=0;texture=0;lastLabel="" }
    fun release() {
        if(program>0) GLES30.glDeleteProgram(program)
        if(texture>0) GLES30.glDeleteTextures(1,intArrayOf(texture),0)
        program=0;texture=0;lastLabel=""
    }
    private fun formatSeconds(seconds:Float):String {
        val s=seconds.takeIf { it.isFinite() }?.toInt()?.coerceAtLeast(0) ?: 0
        return "${s/60}:${(s%60).toString().padStart(2,'0')}"
    }

    internal fun resolve(node:AveeGraphNode,time:Float,duration:Float):String {
        val label=node.propertyValue("text").orEmpty()
        if(label.isEmpty())return ""
        return label.replace("{TimeCurrent}",formatSeconds(time))
            .replace("{TimeTotal}",formatSeconds(duration))
            .replace("{TimeRemaining}",formatSeconds((duration-time).coerceAtLeast(0f)))
    }

    fun draw(node:AveeGraphNode,w:Int,h:Int,time:Float,duration:Float):Boolean {
        if(node.type!="Text" || !node.visible)return false
        val label=resolve(node,time,duration)
        if(label.isEmpty())return false
        if(program==0)program=createProgram()
        if(program<=0)return false
        val color=(node.propertyValue("color")?.toLongOrNull() ?: -1L).toInt()
        val fromSize=node.propertyValue("fontSize")?.toFloatOrNull()
            ?.takeIf { it.isFinite() }?.coerceIn(8f,256f) ?: 48f
        val scale=AveeVizAnimation.pair(node.propertyValue("scale"),1f,1f)
        val pointSize=(fromSize*(h/1080f)*max(.05f,scale[1])).coerceIn(8f,256f)
        if(texture==0 || lastLabel!=label || color!=lastColor ||
            kotlin.math.abs(pointSize-cachedSize)>.5f){
            if(!upload(label,color,pointSize))return false
            lastLabel=label;lastColor=color;cachedSize=pointSize
        }
        val pos=AveeVizAnimation.pair(node.propertyValue("position"),.5f,.5f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA,
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(program)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uText"),0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uPosition"),
            pos[0],pos[1])
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uCanvas"),
            w.toFloat(),h.toFloat())
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uTextSize"),
            cachedWidth.toFloat(),cachedHeight.toFloat())
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true
    }

    private fun upload(label:String,color:Int,size:Float):Boolean {
        val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.color=color
            this.textSize=size
            typeface=Typeface.create(Typeface.SANS_SERIF,Typeface.BOLD_ITALIC)
        }
        val width=(paint.measureText(label)+24f).toInt().coerceIn(64,2048)
        val height=(size*1.75f).toInt().coerceIn(32,512)
        val bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).apply {
                drawColor(Color.TRANSPARENT,android.graphics.PorterDuff.Mode.CLEAR)
                val metrics=paint.fontMetrics
                val baseline=(height-metrics.ascent-metrics.descent)*.5f
                drawText(label,(width-paint.measureText(label))*.5f,
                    baseline,paint)
            }
            if(texture==0) {
                val ids=IntArray(1)
                GLES30.glGenTextures(1,ids,0)
                texture=ids[0]
                if(texture==0)return false
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
            } else GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D,0,bitmap,0)
            cachedWidth=width;cachedHeight=height
            return GLES30.glGetError()==GLES30.GL_NO_ERROR
        } finally { bitmap.recycle() }
    }
    private fun createProgram():Int {
        fun shader(type:Int,code:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,code)
            GLES30.glCompileShader(id)
            val ok=IntArray(1)
            GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return id
            Log.e("EternoVizText",GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id);return 0
        }
        val v=shader(GLES30.GL_VERTEX_SHADER,VERT);if(v<=0)return -1
        val f=shader(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(f<=0){GLES30.glDeleteShader(v);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,v);GLES30.glAttachShader(p,f)
        GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(v);GLES30.glDeleteShader(f)
        val ok=IntArray(1)
        GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoVizText",GLES30.glGetProgramInfoLog(p))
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
uniform sampler2D uText;
uniform vec2 uCanvas,uPosition,uTextSize;
void main(){
vec2 pixels=(vUv-vec2(uPosition.x,1.-uPosition.y))*uCanvas;
vec2 uv=pixels/uTextSize+.5;
if(any(lessThan(uv,vec2(0.)))||any(greaterThan(uv,vec2(1.)))){
  frag=vec4(0.);return;
}
frag=texture(uText,vec2(uv.x,1.-uv.y));
}"""
    }
}
