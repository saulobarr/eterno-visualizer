package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import kotlin.math.max

/**
 * True aspect-cropped, audio-reactive image backdrop for native Studio layers.
 * Images are decoded at bounded size and uploaded once on the GL thread.
 * Shader motion is driven exclusively by media time (no wall clock).
 */
internal class StudioImageLayer(private val context: Context?) {
    private var texture=0
    private var imageWidth=1
    private var imageHeight=1
    private var cachedUri=""
    private var program=0

    fun resetContext() {
        // Old names are invalid following an EGL context loss.
        texture=0;program=0;cachedUri=""
    }

    fun draw(uriString: String, width: Int, height: Int, timeMs: Long,
             kick: Float, opacity: Float, tint: FloatArray): Boolean {
        if (uriString.isBlank() || context == null || width<=0 || height<=0) return false
        if (!uriString.startsWith("content://") && !uriString.startsWith("file://"))
            return false
        if (cachedUri!=uriString) {
            if (texture!=0) GLES30.glDeleteTextures(1,intArrayOf(texture),0)
            texture=0
            cachedUri=uriString
            texture=load(uriString)
        }
        if (texture==0) return false
        if(program==0)program=compile()
        if(program<=0)return false
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA,GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program,"uImage"),0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program,"uViewportAspect"),
            width.toFloat()/height)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program,"uImageAspect"),
            imageWidth.toFloat()/imageHeight)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program,"uTime"),
            timeMs.coerceAtLeast(0L)/1000f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program,"uKick"),
            kick.coerceIn(0f,1f))
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program,"uOpacity"),
            opacity.coerceIn(0f,1f))
        GLES30.glUniform3f(GLES30.glGetUniformLocation(program,"uTint"),
            tint[0],tint[1],tint[2])
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
        GLES30.glDisable(GLES30.GL_BLEND)
        return GLES30.glGetError()==GLES30.GL_NO_ERROR
    }

    private fun load(uriString:String):Int {
        val app=context ?: return 0
        return runCatching {
            val uri=Uri.parse(uriString)
            val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            app.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it,null,bounds)
            }
            if(bounds.outWidth<=0 || bounds.outHeight<=0) return@runCatching 0
            val options=BitmapFactory.Options()
            var sample=1
            while(max(bounds.outWidth/sample,bounds.outHeight/sample)>2048)
                sample*=2
            options.inSampleSize=sample
            val source=app.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it,null,options)
            } ?: return@runCatching 0
            val orientation=runCatching {
                app.contentResolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val angle=when(orientation){
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val bitmap=if(angle!=0f){
                val rotate=Matrix().apply { postRotate(angle) }
                Bitmap.createBitmap(source,0,0,source.width,source.height,rotate,true)
                    .also { if(it!==source)source.recycle() }
            } else source
            imageWidth=bitmap.width
            imageHeight=bitmap.height
            val ids=IntArray(1)
            GLES30.glGenTextures(1,ids,0)
            val id=ids[0]
            if(id<=0){bitmap.recycle();return@runCatching 0}
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,id)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,
                GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,
                GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,
                GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,
                GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D,0,bitmap,0)
            bitmap.recycle()
            if(GLES30.glGetError()!=GLES30.GL_NO_ERROR){
                GLES30.glDeleteTextures(1,ids,0)
                return@runCatching 0
            }
            id
        }.onFailure { Log.w("EternoBackdrop","Imagem inválida ou inacessível",it) }
            .getOrDefault(0)
    }

    private fun compile():Int {
        fun shader(type:Int,text:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,text)
            GLES30.glCompileShader(id)
            val ok=IntArray(1)
            GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return id
            Log.e("EternoBackdrop","Shader: "+GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id);return 0
        }
        val vs=shader(GLES30.GL_VERTEX_SHADER,VERTEX)
        if(vs==0)return -1
        val fs=shader(GLES30.GL_FRAGMENT_SHADER,FRAGMENT)
        if(fs==0){GLES30.glDeleteShader(vs);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,vs)
        GLES30.glAttachShader(p,fs)
        GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(vs);GLES30.glDeleteShader(fs)
        val ok=IntArray(1)
        GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoBackdrop","Link: "+GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p);return -1
    }

    companion object {
        private const val VERTEX="""#version 300 es
precision highp float;
out vec2 vUv;
void main(){
    vec2 p=vec2((gl_VertexID&1)==0?-1.0:1.0, gl_VertexID<2?-1.0:1.0);
    vUv=p*.5+.5;
    gl_Position=vec4(p,0.0,1.0);
}
"""
        internal const val FRAGMENT="""#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform sampler2D uImage;
uniform float uViewportAspect,uImageAspect,uTime,uKick,uOpacity;
uniform vec3 uTint;
void main(){
    vec2 crop=vec2(1.0);
    if(uImageAspect>uViewportAspect)crop.x=uViewportAspect/uImageAspect;
    else crop.y=uImageAspect/uViewportAspect;
    float zoom=1.035+uKick*.09+sin(uTime*.23)*.018;
    vec2 parallax=vec2(sin(uTime*.15),cos(uTime*.11))*.010;
    vec2 uv=(vUv-.5)*crop/zoom+.5+parallax;
    vec4 tex=texture(uImage,clamp(uv,vec2(.001),vec2(.999)));
    float vignette=1.0-.23*smoothstep(.35,.85,length((vUv-.5)*1.5));
    vec3 color=mix(tex.rgb,tex.rgb*uTint*1.8,.12);
    fragColor=vec4(clamp(color*vignette,0.0,1.0),tex.a*uOpacity);
}
"""
    }
}
