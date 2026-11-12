package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Measures the *actual pixels* of each composition FBO on a single requested
 * frame. One 16x16 reduction + 1 KiB readback per composition; zero overhead
 * when a probe was not requested. Must be called on the EGL render thread.
 *
 * A successful draw call is NOT proof of a visible image. The inspector
 * separates mean and peak premultiplied luminance from alpha coverage.
 */
internal class AveeGlesFrameInspector {
    private val grid=16
    private var program=0
    private var fbo=0
    private var resultTexture=0
    private val buffer=ByteBuffer.allocateDirect(16*16*4).order(ByteOrder.nativeOrder())
    var lastFailure:String=""
        private set

    fun resetContext(){
        program=0;fbo=0;resultTexture=0;lastFailure=""
    }

    fun release(){
        if(program>0) GLES30.glDeleteProgram(program)
        if(fbo>0) GLES30.glDeleteFramebuffers(1,intArrayOf(fbo),0)
        if(resultTexture>0) GLES30.glDeleteTextures(1,intArrayOf(resultTexture),0)
        program=0;fbo=0;resultTexture=0;lastFailure=""
    }

    fun scan(index:Int,sourceTexture:Int,sourceWidth:Int,sourceHeight:Int):AveeVizPassStats? {
        if(sourceTexture<=0 || sourceWidth<16 || sourceHeight<16) return null
        val oldFb=IntArray(1)
        val oldVp=IntArray(4)
        val oldProg=IntArray(1)
        val oldUnit=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING,oldFb,0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT,oldVp,0)
        GLES30.glGetIntegerv(GLES30.GL_CURRENT_PROGRAM,oldProg,0)
        GLES30.glGetIntegerv(GLES30.GL_ACTIVE_TEXTURE,oldUnit,0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val oldTexture=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_TEXTURE_BINDING_2D,oldTexture,0)
        val wasBlend=GLES30.glIsEnabled(GLES30.GL_BLEND)
        try {
            // Capture caller's GL state BEFORE the first-time shader/FBO setup.
            if(!initialize()) return null
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,fbo)
            GLES30.glViewport(0,0,grid,grid)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glUseProgram(program)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,sourceTexture)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uSource"),0)
            GLES30.glUniform2i(GLES30.glGetUniformLocation(program,"uSize"),
                sourceWidth,sourceHeight)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
            buffer.clear()
            GLES30.glReadPixels(0,0,grid,grid,
                GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,buffer)
            val error=GLES30.glGetError()
            if(error!=GLES30.GL_NO_ERROR){
                lastFailure="Probe GPU: GL 0x${error.toString(16)} na C${index+1}"
                Log.w("EternoVizProbe",lastFailure)
                return null
            }
            buffer.position(0)
            var lum=0f;var peak=0f;var alpha=0f;var peakAlpha=0f
            var visible=0;var alphaVisible=0
            val count=grid*grid
            repeat(count){
                val mean=(buffer.get().toInt() and 255)/255f
                val maxL=(buffer.get().toInt() and 255)/255f
                val a=(buffer.get().toInt() and 255)/255f
                val maxA=(buffer.get().toInt() and 255)/255f
                lum+=mean
                alpha+=a
                peak=maxOf(peak,maxL)
                peakAlpha=maxOf(peakAlpha,maxA)
                if(maxL>.025f) visible++
                if(maxA>.025f) alphaVisible++
            }
            lastFailure=""
            return AveeVizPassStats(index,lum/count,peak,alpha/count,
                peakAlpha,visible.toFloat()/count,alphaVisible.toFloat()/count)
        } finally {
            GLES30.glUseProgram(oldProg[0])
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,oldTexture[0])
            GLES30.glActiveTexture(oldUnit[0])
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,oldFb[0])
            GLES30.glViewport(oldVp[0],oldVp[1],oldVp[2],oldVp[3])
            if(wasBlend)GLES30.glEnable(GLES30.GL_BLEND)
            else GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun initialize():Boolean {
        if(program>0 && fbo>0 && resultTexture>0)return true
        if(program==0)program=buildProgram()
        if(program<=0){lastFailure="Shader do inspetor indisponível";return false}
        val textures=IntArray(1)
        GLES30.glGenTextures(1,textures,0)
        resultTexture=textures[0]
        if(resultTexture<=0){lastFailure="Textura do inspetor indisponível";return false}
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,resultTexture)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_NEAREST)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGBA8,grid,grid,0,
            GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,null)
        val buffers=IntArray(1)
        val currentFb=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING,currentFb,0)
        GLES30.glGenFramebuffers(1,buffers,0)
        fbo=buffers[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,fbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D,resultTexture,0)
        val status=GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,currentFb[0])
        if(status!=GLES30.GL_FRAMEBUFFER_COMPLETE){
            lastFailure="FBO do inspetor inválido: GL 0x${status.toString(16)}"
            if(fbo>0) GLES30.glDeleteFramebuffers(1,intArrayOf(fbo),0)
            if(resultTexture>0) GLES30.glDeleteTextures(1,intArrayOf(resultTexture),0)
            fbo=0
            resultTexture=0
            return false
        }
        return true
    }

    private fun buildProgram():Int {
        fun compile(type:Int,text:String):Int{
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,text)
            GLES30.glCompileShader(id)
            val ok=IntArray(1)
            GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]==0){
                Log.e("EternoVizProbe",GLES30.glGetShaderInfoLog(id))
                GLES30.glDeleteShader(id)
                return 0
            }
            return id
        }
        val vertex=compile(GLES30.GL_VERTEX_SHADER,VERT)
        if(vertex==0)return -1
        val fragment=compile(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(fragment==0){GLES30.glDeleteShader(vertex);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,vertex)
        GLES30.glAttachShader(p,fragment)
        GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(vertex);GLES30.glDeleteShader(fragment)
        val ok=IntArray(1)
        GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoVizProbe",GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p)
        return -1
    }

    private companion object {
        const val VERT="""#version 300 es
precision highp float;
void main(){
vec2 p=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
gl_Position=vec4(p,0.,1.);
}"""
        const val FRAG="""#version 300 es
precision highp float;
uniform sampler2D uSource;
uniform ivec2 uSize;
layout(location=0) out vec4 frag;
void main(){
ivec2 cell=ivec2(gl_FragCoord.xy);
ivec2 block=max(ivec2(1),uSize/16);
ivec2 base=cell*block;
float avgL=0.,maxL=0.,avgA=0.,maxA=0.;
for(int y=0;y<8;y++)for(int x=0;x<8;x++){
  ivec2 point=clamp(base+ivec2(x,y)*block/8+block/16,
     ivec2(0),uSize-ivec2(1));
  vec4 samplePixel=texelFetch(uSource,point,0);
  float l=dot(samplePixel.rgb,vec3(.2126,.7152,.0722));
  avgL+=l/64.;
  maxL=max(maxL,l);
  avgA+=samplePixel.a/64.;
  maxA=max(maxA,samplePixel.a);
}
frag=vec4(avgL,maxL,avgA,maxA);
}"""
    }
}
