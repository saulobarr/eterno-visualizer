package com.eterno.visualizer

import android.content.Context
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import kotlin.math.max

/**
 * Real embedded image pass: original VIZ asset, v10 transform, HSLA tint,
 * alpha/screen/add blending and a referenced composition mask.
 * Never substitutes a generic curve for a missing asset.
 * All functions run on the same EGL thread as the offline MP4 renderer.
 */
internal class AveeGlesImagePass(private val context: Context) {
    private data class Tex(val id: Int, val width: Int, val height: Int)
    private val images = mutableMapOf<String,Tex>()
    private val missing = mutableSetOf<String>()
    private var program = 0

    private var album: Tex? = null
    private var albumVersion = -1

    fun resetContext() { program=0; images.clear(); missing.clear(); album=null; albumVersion=-1 }

    private fun albumArt(): Tex? {
        if(albumVersion==AlbumArtStore.version) return album
        album?.let { GLES30.glDeleteTextures(1,intArrayOf(it.id),0) }
        album=null
        albumVersion=AlbumArtStore.version
        val bytes=AlbumArtStore.picture ?: return null
        val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeByteArray(bytes,0,bytes.size,opts)
        if(opts.outWidth<=0 || opts.outHeight<=0) return null
        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply {
            inSampleSize=(max(opts.outWidth,opts.outHeight)/1024).coerceAtLeast(1)
        }) ?: return null
        try {
            val ids=IntArray(1); GLES30.glGenTextures(1,ids,0)
            if(ids[0]<=0) return null
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D,0,bitmap,0)
            return Tex(ids[0],bitmap.width,bitmap.height).also { album=it }
        } finally { bitmap.recycle() }
    }
    fun release() {
        album?.let { GLES30.glDeleteTextures(1,intArrayOf(it.id),0) }
        album=null; albumVersion=-1
        val ids=images.values.map { it.id }.toIntArray()
        if(ids.isNotEmpty()) GLES30.glDeleteTextures(ids.size,ids,0)
        images.clear(); missing.clear()
        if(program>0) GLES30.glDeleteProgram(program)
        program=0
    }

    fun draw(
        node: AveeGraphNode, scenePath: String, referenced: (Int)->Int,
        width: Int, height: Int,
        timeSeconds: Float, durationSeconds: Float,
        kick: Float, spectrum: FloatArray,
        debugMode: AveeVizDebugMode = AveeVizDebugMode.NORMAL,
        neutralMaskCompositions: Set<Int> = emptySet(),
        /** Avee measures (shake, beat scale, TrackPosition...); null = static transform. */
        meter: AveeMeter? = null
    ): Boolean {
        if(!node.visible || node.type!="Image") return false
        if(AveeVizDebugRules.skipImage(node,debugMode)) return false
        val src=node.propertyValue("customImage").orEmpty()
        var texture: Tex?=null
        val kind=when {
            src.startsWith("local:") -> {
                texture=load(scenePath,src.removePrefix("local:"),AveeColorKey.from(node)) ?: return false
                1
            }
            src.startsWith("composition:") -> {
                val i=src.removePrefix("composition:").toIntOrNull() ?: return false
                val id=referenced(i)
                if(id<=0) return false
                texture=Tex(id,width,height)
                1
            }
            src.isBlank() -> {
                // Avee shows the playing song's cover here. No cover: draw nothing
                // (never invent artwork).
                texture=albumArt() ?: return false
                1
            }
            src=="internalres:white" -> 2
            src=="internalres:black" -> 3
            src=="internalres:transparent" -> 4
            src=="internalres:vignette80" -> 5
            src=="internalres:particle_circle_blur4" -> 6
            else -> return false
        }
        val maskSrc=if(AveeVizDebugRules.ignoreMask(debugMode)) ""
            else node.propertyValue("MaskImage").orEmpty()
        val maskIndex=maskSrc.removePrefix("composition:").toIntOrNull()
        val neutralMissingMask=maskSrc.startsWith("composition:") &&
            maskIndex!=null && maskIndex in neutralMaskCompositions
        val mask=when {
            neutralMissingMask -> 0
            maskSrc.startsWith("composition:") -> maskSrc.removePrefix("composition:")
                .toIntOrNull()?.let(referenced) ?: 0
            maskSrc.startsWith("local:") -> load(scenePath,
                maskSrc.removePrefix("local:"))?.id ?: 0
            else -> 0
        }
        // An unresolved mask is NOT an unmasked image: dropping the mask
        // would allow full-screen black/white overlays to erase the scene.
        if (!neutralMissingMask &&
            (maskSrc.startsWith("composition:") || maskSrc.startsWith("local:")) &&
            mask <= 0) return false
        val maskKind=when {
            neutralMissingMask -> 2 // explicitly tagged unknown album-art mask
            mask > 0 -> 1
            maskSrc == "internalres:white" -> 2
            maskSrc == "internalres:transparent" -> 3
            maskSrc == "internalres:black" -> 4
            else -> 0
        }
        val maskMode=when(node.propertyValue("maskMode")) {
            "InvertedTransparency" -> 1
            "TransparencyAndBlacks" -> 2
            "TransparencyAndWhites" -> 3
            else -> 0
        }
        if(program==0) program=buildProgram()
        if(program<=0) return false
        val xf=meter?.let { AveeVizMeasure.transform(node,it,width,height) }
        val p=if(xf!=null) floatArrayOf(xf.x,xf.y)
            else AveeVizAnimation.position(node,timeSeconds,durationSeconds)
        val s=if(xf!=null) floatArrayOf(xf.scaleX,xf.scaleY)
            else pair(node.propertyValue("scale"),1f,1f)
        val hsva=if(AveeVizDebugRules.neutralTint(debugMode))
            floatArrayOf(0f,0f,1f,1f)
        else AveeVizColorAnimation.blend(
            node,kick,spectrum,AveeVizDebugRules.forceBeatColorTo(debugMode),
            timeSeconds)
        val viewAspect=width.toFloat()/max(height,1)
        val assetAspect=(texture?.width ?: width).toFloat()/max(texture?.height ?: height,1)
        // An author-supplied zero scale suppresses the element. Clamping
        // zero to .001 previously made hidden center images/lines appear.
        if(s[0]<=0f || s[1]<=0f)return false
        var sx=s[0].coerceIn(.001f,15f); var sy=s[1].coerceIn(.001f,15f)
        if(kind==1 && node.propertyValue("keepAspectRatio")=="1") {
            val ratio=assetAspect/viewAspect
            val cover=node.propertyValue("keepAspectRatioAndCropToFit")=="1"
            if(cover) { if(ratio>1f) sx*=ratio else sy/=max(.001f,ratio) }
            else { if(ratio>1f) sy/=ratio else sx*=ratio }
        }
        AveeVizBlendModes.apply(node.blendMode)
        GLES30.glUseProgram(program)
        u1("uImage",0);u1("uMask",1)
        u1("uKind",kind);u1("uMaskKind",maskKind)
        u1("uMaskMode",maskMode)
        u1("uMaskLocal",if(maskSrc.startsWith("local:"))1 else 0)
        u1("uShapeCircle",if(node.propertyValue("Shape")=="Circle")1 else 0)
        u1("uFlip",if(src.startsWith("local:"))1 else 0)
        u2("uPosition",p[0],p[1]);u2("uScale",sx,sy)
        u2("uDimensions",width.toFloat(),height.toFloat())
        uf("uRotation",(xf?.rotationDeg ?: node.propertyValue("rotation")?.toFloatOrNull() ?: 0f) *
            .01745329251994f)
        GLES30.glUniform4f(GLES30.glGetUniformLocation(program,"uHSVA"),
            hsva[0],hsva[1],hsva[2],hsva[3])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,texture?.id ?: 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,mask)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true
    }

    private fun load(scenePath: String,asset: String,colorKey: AveeColorKey?=null):Tex? {
        val key="$scenePath:$asset"+(colorKey?.let { ":"+it.cacheId } ?: "")
        images[key]?.let { return it }
        if(key in missing) return null
        val file=AveeFullVizArchive.resolveAsset(context,scenePath,asset)
        if(file==null) {
            if(missing.add(key)) Log.w("EternoViz","Missing source image: $asset")
            return null
        }
        val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
        BitmapFactory.decodeFile(file.absolutePath,bounds)
        if(bounds.outWidth !in 1..8192 || bounds.outHeight !in 1..8192) {
            missing.add(key);return null
        }
        val opts=BitmapFactory.Options().apply {
            inSampleSize=(max(bounds.outWidth,bounds.outHeight)/2048).coerceAtLeast(1)
        }
        val decoded=BitmapFactory.decodeFile(file.absolutePath,opts) ?: run {
            missing.add(key);return null
        }
        // Avee keys the image once at load time (ColorKey.processBitmapColorKey).
        val bitmap=if(colorKey==null) decoded else {
            val w=decoded.width; val h=decoded.height
            val pixels=IntArray(w*h)
            decoded.getPixels(pixels,0,w,0,0,w,h)
            AveeVizColorKey.apply(pixels,w,h,colorKey)
            val keyed=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888)
            keyed.setPixels(pixels,0,w,0,0,w,h)
            decoded.recycle()
            keyed
        }
        try {
            val ids=IntArray(1); GLES30.glGenTextures(1,ids,0)
            if(ids[0]<=0) return null
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,ids[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D,0,bitmap,0)
            return Tex(ids[0],bitmap.width,bitmap.height).also { images[key]=it }
        } finally { bitmap.recycle() }
    }

    private fun pair(raw:String?,a:Float,b:Float):FloatArray {
        val tokens=raw.orEmpty().trim().split(Regex("\\s+"))
        return floatArrayOf(a,b).mapIndexed { i,d ->
            tokens.getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: d
        }.toFloatArray()
    }
    private fun vec4(raw:String?,defaults:FloatArray):FloatArray {
        val tokens=raw.orEmpty().trim().split(Regex("\\s+"))
        return defaults.mapIndexed { i,d ->
            tokens.getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() }
                ?.coerceIn(0f,1f) ?: d
        }.toFloatArray()
    }
    private fun u1(n:String,v:Int)=GLES30.glUniform1i(GLES30.glGetUniformLocation(program,n),v)
    private fun uf(n:String,v:Float)=GLES30.glUniform1f(GLES30.glGetUniformLocation(program,n),v)
    private fun u2(n:String,x:Float,y:Float)=
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,n),x,y)

    private fun buildProgram():Int {
        fun compile(type:Int,src:String):Int {
            val s=GLES30.glCreateShader(type)
            GLES30.glShaderSource(s,src); GLES30.glCompileShader(s)
            val ok=IntArray(1);GLES30.glGetShaderiv(s,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return s
            Log.e("EternoViz","Image shader: "+GLES30.glGetShaderInfoLog(s))
            GLES30.glDeleteShader(s);return 0
        }
        val vs=compile(GLES30.GL_VERTEX_SHADER,VERT)
        if(vs==0)return -1
        val fs=compile(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(fs==0){ GLES30.glDeleteShader(vs);return -1 }
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,vs);GLES30.glAttachShader(p,fs)
        GLES30.glLinkProgram(p); GLES30.glDeleteShader(vs);GLES30.glDeleteShader(fs)
        val ok=IntArray(1);GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoViz","Image link: "+GLES30.glGetProgramInfoLog(p))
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
uniform sampler2D uImage;
uniform sampler2D uMask;
uniform int uKind,uMaskKind,uMaskMode,uMaskLocal,uFlip,uShapeCircle;
uniform vec2 uPosition,uScale,uDimensions;
uniform float uRotation;
uniform vec4 uHSVA;
// Avee encodes Color/ColorFrom as chsla4f, not HSV.
vec3 hsl(vec3 c){
vec3 sectors=clamp(abs(fract(c.xxx+vec3(0.,2./3.,1./3.))*6.-3.)-1.,0.,1.);
float chroma=(1.-abs(2.*c.z-1.))*c.y;
return clamp(vec3(c.z)+(sectors-.5)*chroma,0.,1.);
}
void main(){
vec2 p=vUv-vec2(uPosition.x,1.-uPosition.y);
p.x*=uDimensions.x/max(uDimensions.y,1.);
float cs=cos(uRotation),sn=sin(uRotation);
p=mat2(cs,-sn,sn,cs)*p;
p/=max(vec2(.001),vec2(uScale.x*uDimensions.x/max(uDimensions.y,1.),uScale.y));
vec2 uv=p+.5;
// Circle is a real Image Shape in the imported Avee scene, not an icon.
// Without shape clipping the black center layer obscures a square area.
if(uShapeCircle==1 && dot(uv-.5,uv-.5)>.25){
  frag=vec4(0.);return;
}
if(any(lessThan(uv,vec2(0.)))||any(greaterThan(uv,vec2(1.)))){
frag=vec4(0.);return;
}
vec4 src;
if(uKind==1){
src=texture(uImage,vec2(uv.x,uFlip==1?1.-uv.y:uv.y));
src.rgb=min(vec3(1.),src.rgb/max(src.a,.0001));
}else if(uKind==2)src=vec4(1.);
else if(uKind==3)src=vec4(0.,0.,0.,1.);
else if(uKind==4)src=vec4(0.);
else if(uKind==5){
float r=length((uv-.5)*2.);
src=vec4(0.,0.,0.,smoothstep(.30,1.,r)*.8);
}else if(uKind==6){
float r=length((uv-.5)*2.);
src=vec4(1.,1.,1.,exp(-r*r*6.));
}else src=vec4(0.);
src.rgb*=hsl(uHSVA.rgb);
src.a*=uHSVA.a;
if(uMaskKind!=0){
  float factor=1.,brightness=1.;
  if(uMaskKind==1){
    // A local image mask travels with its source shape; a composition
    // mask is sampled in absolute final-canvas coordinates.
    vec2 maskUv=uMaskLocal==1?vec2(uv.x,1.-uv.y):vUv;
    vec4 m=texture(uMask,maskUv);
    factor=m.a;
    // FBO/local PNG texture channels are premultiplied. Do not multiply
    // mask luminance by alpha a SECOND time for Blacks/Whites modes.
    brightness=dot(clamp(m.rgb/max(m.a,.0001),0.,1.),
                   vec3(.299,.587,.114));
  }else if(uMaskKind==3)factor=0.;
  else if(uMaskKind==4)brightness=0.;
  if(uMaskMode==2)factor*=brightness;
  else if(uMaskMode==3)factor*=(1.-brightness);
  if(uMaskMode==1)factor=1.-factor;
  src.a*=clamp(factor,0.,1.);
}
frag=vec4(src.rgb*src.a,src.a);
}
"""
    }
}
