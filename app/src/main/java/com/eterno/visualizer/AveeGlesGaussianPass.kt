/*
 * Gaussian 9-tap coefficients adapted from:
 * Copyright (C) 2018 CyberAgent, Inc.
 * https://github.com/wasabeef/android-gpuimage/blob/master/library/src/main/java/
 * jp/co/cyberagent/android/gpuimage/filter/GPUImageGaussianBlurFilter.java
 *
 * Original work and adaptation licensed under the Apache License, Version 2.0.
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * This independent GLES 3.0 implementation integrates with the Eterno's native
 * premultiplied-alpha FBOs. It is NOT copied from a proprietary Avee release.
 * See THIRD_PARTY_NOTICES.md.
 */
package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log

/**
 * Actual 2-pass Gaussian blur (horizontal -> vertical) for Avee BlurEffect.
 * Textures are RGBA8 in premultiplied-alpha space. Allocates at most two
 * reusable RGBA8 targets; downsamples very large videos for mobile safety.
 */
internal class AveeGlesGaussianPass {
    private data class Target(val fbo:Int,val texture:Int)
    private var program=0
    private var targetWidth=0
    private var targetHeight=0
    private val targets=arrayOfNulls<Target>(2)
    private var lastError=""

    val error:String get()=lastError

    fun resetContext(){
        // All handles belong to a context that is already gone.
        program=0;targetWidth=0;targetHeight=0
        targets[0]=null;targets[1]=null;lastError=""
    }
    fun release(){
        for(i in 0..1) {
            targets[i]?.let {
                GLES30.glDeleteFramebuffers(1,intArrayOf(it.fbo),0)
                GLES30.glDeleteTextures(1,intArrayOf(it.texture),0)
            }
            targets[i]=null
        }
        if(program>0) GLES30.glDeleteProgram(program)
        program=0;targetWidth=0;targetHeight=0
    }

    /** Must run on the existing EGL GL thread. Does not change its framebuffer. */
    fun blur(source:Int,width:Int,height:Int,radius:Float):Int {
        if(source<=0 || width<8 || height<8)return 0
        // 1080p RGBA allocations are expensive. At >1080p run the Gaussian
        // in half resolution; source sampling still uses existing GPU filtering.
        val factor=if(width.toLong()*height>1920L*1080)2 else 1
        val ww=(width/factor).coerceAtLeast(8)
        val hh=(height/factor).coerceAtLeast(8)
        val stateFb=IntArray(1)
        val stateVp=IntArray(4)
        val stateProgram=IntArray(1)
        val activeTexture=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING,stateFb,0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT,stateVp,0)
        GLES30.glGetIntegerv(GLES30.GL_CURRENT_PROGRAM,stateProgram,0)
        GLES30.glGetIntegerv(GLES30.GL_ACTIVE_TEXTURE,activeTexture,0)
        val wasBlend=GLES30.glIsEnabled(GLES30.GL_BLEND)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        val textureBinding=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_TEXTURE_BINDING_2D,textureBinding,0)
        return try {
            if(program==0)program=compileProgram()
            if(program<=0)return 0
            if(targetWidth!=ww || targetHeight!=hh || targets.any{it==null}){
                releaseTargets()
                if(!createTargets(ww,hh))return 0
            }
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glUseProgram(program)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uSource"),0)
            val offset=GLES30.glGetUniformLocation(program,"uStep")
            val sigma=(radius/factor).coerceIn(.25f,24f)
            var lastTexture=source
            for(pass in 0..1) {
                val target=targets[pass] ?:return 0
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,target.fbo)
                GLES30.glViewport(0,0,ww,hh)
                GLES30.glUniform2f(offset,
                    if(pass==0)sigma/ww else 0f,
                    if(pass==1)sigma/hh else 0f)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,lastTexture)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
                lastTexture=target.texture
            }
            val error=GLES30.glGetError()
            if(error!=GLES30.GL_NO_ERROR){
                lastError="Gaussian GLES 0x${error.toString(16)}"
                Log.w("EternoGaussian",lastError)
                return 0
            }
            lastError=""
            targets[1]?.texture ?: 0
        } finally {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,stateFb[0])
            GLES30.glViewport(stateVp[0],stateVp[1],stateVp[2],stateVp[3])
            GLES30.glUseProgram(stateProgram[0])
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,textureBinding[0])
            GLES30.glActiveTexture(activeTexture[0])
            if(wasBlend) GLES30.glEnable(GLES30.GL_BLEND)
            else GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun releaseTargets(){
        for(i in 0..1){
            targets[i]?.let{
                GLES30.glDeleteFramebuffers(1,intArrayOf(it.fbo),0)
                GLES30.glDeleteTextures(1,intArrayOf(it.texture),0)
            }
            targets[i]=null
        }
        targetWidth=0;targetHeight=0
    }
    private fun createTargets(w:Int,h:Int):Boolean {
        val oldFb=IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING,oldFb,0)
        try {
            for(i in 0..1) {
                val textureArray=IntArray(1)
                GLES30.glGenTextures(1,textureArray,0)
                if(textureArray[0]<=0)return false
                val tex=textureArray[0]
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,tex)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
                    GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,
                    GLES30.GL_RGBA8,w,h,0,GLES30.GL_RGBA,
                    GLES30.GL_UNSIGNED_BYTE,null)
                val ids=IntArray(1)
                GLES30.glGenFramebuffers(1,ids,0)
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,ids[0])
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER,
                    GLES30.GL_COLOR_ATTACHMENT0,GLES30.GL_TEXTURE_2D,tex,0)
                val status=GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
                targets[i]=Target(ids[0],tex)
                if(status!=GLES30.GL_FRAMEBUFFER_COMPLETE){
                    lastError="Framebuffer Gaussian inválido 0x${status.toString(16)}"
                    releaseTargets()
                    return false
                }
            }
            targetWidth=w;targetHeight=h
            return true
        }finally{GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER,oldFb[0])}
    }

    private fun compileProgram():Int {
        fun shader(type:Int,code:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,code);GLES30.glCompileShader(id)
            val ok=IntArray(1)
            GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return id
            Log.e("EternoGaussian",GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id);return 0
        }
        val v=shader(GLES30.GL_VERTEX_SHADER,VERT)
        if(v==0)return -1
        val f=shader(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(f==0){GLES30.glDeleteShader(v);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,v);GLES30.glAttachShader(p,f)
        GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(v);GLES30.glDeleteShader(f)
        val ok=IntArray(1)
        GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoGaussian",GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p);return -1
    }

    private companion object {
        const val VERT="""#version 300 es
precision highp float;
out vec2 vUv;
void main(){
vec2 p=vec2((gl_VertexID&1)==0?-1.:1.,gl_VertexID<2?-1.:1.);
vUv=p*.5+.5;
gl_Position=vec4(p,0.,1.);
}"""
        // 9-tap Gaussian weights from CyberAgent GPUImage (Apache-2.0)
        // applied to RGBA rather than RGB for correct premultiplied alpha.
        const val FRAG="""#version 300 es
precision highp float;
in vec2 vUv;
layout(location=0) out vec4 frag;
uniform sampler2D uSource;
uniform vec2 uStep;
void main(){
  vec4 sum=vec4(0.);
  sum+=texture(uSource,clamp(vUv-4.*uStep,0.,1.))*.05;
  sum+=texture(uSource,clamp(vUv-3.*uStep,0.,1.))*.09;
  sum+=texture(uSource,clamp(vUv-2.*uStep,0.,1.))*.12;
  sum+=texture(uSource,clamp(vUv-uStep,0.,1.))*.15;
  sum+=texture(uSource,vUv)*.18;
  sum+=texture(uSource,clamp(vUv+uStep,0.,1.))*.15;
  sum+=texture(uSource,clamp(vUv+2.*uStep,0.,1.))*.12;
  sum+=texture(uSource,clamp(vUv+3.*uStep,0.,1.))*.09;
  sum+=texture(uSource,clamp(vUv+4.*uStep,0.,1.))*.05;
  frag=clamp(sum,0.,1.);
}"""
    }
}
