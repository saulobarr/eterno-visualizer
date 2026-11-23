package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log

/**
 * First-pass GLSL support for effect nodes that consume another composition.
 * All effects read the actual imported source texture and its original params.
 *
 * These are functional preview implementations, NOT an exact port of Avee's
 * proprietary algorithms; missing motion-history and masking features remain
 * visible in the coverage report.
 */
internal class AveeGlesEffectPass {
    private val gaussian=AveeGlesGaussianPass()
    private var program=0
    private data class History(val texture:Int,val w:Int,val h:Int,var time:Float)
    private val history=mutableMapOf<String,History>()
    fun clearHistory(){
        for(h in history.values)GLES30.glDeleteTextures(1,intArrayOf(h.texture),0)
        history.clear()
    }
    fun resetContext(){
        program=0;history.clear();gaussian.resetContext()
    }
    fun release(){
        if(program>0)GLES30.glDeleteProgram(program)
        for(h in history.values)GLES30.glDeleteTextures(1,intArrayOf(h.texture),0)
        history.clear()
        gaussian.release()
        program=0
    }
    fun draw(
        node:AveeGraphNode,
        textureForComposition:(Int)->Int,
        width:Int,height:Int,
        timeSeconds:Float,kick:Float,bypass:Boolean=false,
        /** Avee measures for the effect's own rect and mvarf amounts; null = legacy path. */
        meter:AveeMeter?=null
    ):Boolean {
        if(!node.visible)return false
        val kind=when(node.type) {
            "MirrorEffect"->1
            "BlurEffect"->2
            "RgbSplitEffect"->3
            "MotionBlurEffect"->4
            "EdgeEffect"->5
            "FOV"->6
            "ColorCorrection"->7
            "LiquifyEffect"->8
            "PixelEffect"->9
            else->return false
        }
        val src=node.propertyValue("TargetImage")
            ?:node.propertyValue("targetImage")
            ?:node.propertyValue("sourceCompositionIndex")?.let { "composition:$it" }
            ?:return false
        if(!src.startsWith("composition:"))return false
        val ref=src.removePrefix("composition:").toIntOrNull()?:return false
        val input=textureForComposition(ref)
        if(input<=0)return false
        if(program==0)program=compileProgram()
        if(program<=0)return false
        // The source v10 BlurEffect is now processed through a real,
        // separable 9-tap Gaussian pass adapted from Apache-2.0 GPUImage.
        // Keep the old inline blur only as a safe fallback on weak GPUs.
        val rawBlur=if(kind==2 && !bypass)AveeVizBlurStyle.from(node)
            else null
        val gaussianTex=if(rawBlur!=null) {
            val radius=(rawBlur.radius+1.2f)*rawBlur.multiplier
            gaussian.blur(input,width,height,radius)
        }else 0
        val temporalKey="${node.compositionIndex}:${node.elementIndex}"
        // Temporal accumulation is only enabled at a bounded preview/output
        // resolution. Above 1080p we favor determinism and GPU stability.
        val temporal=kind==4 && !bypass && meter==null && width*height<=1920*1080
        val previous=if(temporal) history[temporalKey] else null
        val hasHistory=previous!=null && previous.w==width &&
            previous.h==height && timeSeconds>previous.time &&
            timeSeconds-previous.time<=.15f

        // Preserve the original source parameters instead of a hardcoded effect
        // intensity. For 'Beat x y' fields use the amplitude x for an envelope.
        fun amount(key:String,default:Float):Float {
            val raw=node.propertyValue(key)?:return default
            if(meter!=null && AveeVizMeasure.parseMvar(raw).isNotEmpty())
                return AveeVizMeasure.mvarFloat(raw,meter,default,AveeVizMeasure.seedOf(node))
                    .takeIf { it.isFinite() }?.coerceIn(-10f,100f) ?: default
            val tokens=raw.trim().split(Regex("\\s+"))
            return tokens.firstNotNullOfOrNull { it.toFloatOrNull() }
                ?.takeIf { it.isFinite() }?.coerceIn(-10f,100f) ?: default
        }
        val strength=when(kind) {
            2->amount("blurRadius",1f)
            3->amount("splitAmount",.015f)
            4->amount("blurAmountMultiplier",.025f)
            5->amount("amount",.05f)
            6->amount("perspective",.2f)
            7->amount("saturation",1f)
            8->amount("intensity",.2f)
            9->amount("amount",.7f)
            else->1f
        }
        val mirrorFlip=if(node.propertyValue("flipMirror")=="1")1f else 0f
        val vertical=if(node.propertyValue("mirrorMode")?.contains("Vertical",true)==true)1f else 0f
        val sourceAlpha=node.propertyValue("color")?.toLongOrNull()
            ?.let { (((it.toInt() ushr 24) and 255)/255f) } ?:1f
        AveeVizBlendModes.apply(
            if(bypass)"PreMulAlpha" else node.blendMode)
        GLES30.glUseProgram(program)
        fun ui(key:String,value:Int)=GLES30.glUniform1i(
            GLES30.glGetUniformLocation(program,key),value)
        fun uf(key:String,value:Float)=GLES30.glUniform1f(
            GLES30.glGetUniformLocation(program,key),value)
        ui("uSource",0);ui("uMode",if(bypass) 0 else kind)
        ui("uGaussian",2)
        uf("uHasGaussian",if(gaussianTex>0)1f else 0f)
        ui("uHistory",1)
        uf("uHistoryMix",if(hasHistory) .32f else 0f)
        // The original v10 BlurEffect is a stack of tinted passes, not a
        // generic grayscale convolution. Non-blur effects use neutral values.
        val blur=rawBlur
        val layers=blur?.layers ?: emptyList()
        fun tint(index:Int):FloatArray {
            val layer=layers.getOrNull(index)
            return if(layer==null) floatArrayOf(1f,1f,1f,0f)
            else floatArrayOf(layer.red,layer.green,layer.blue,
                if(layer.enabled)layer.alpha else 0f)
        }
        val tint0=tint(0);val tint1=tint(1);val tint2=tint(2)
        fun u4(n:String,v:FloatArray)=GLES30.glUniform4f(
            GLES30.glGetUniformLocation(program,n),v[0],v[1],v[2],v[3])
        u4("uBlurColor0",tint0);u4("uBlurColor1",tint1);u4("uBlurColor2",tint2)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(program,"uBlurSizes"),
            layers.getOrNull(0)?.scale ?: 0f,
            layers.getOrNull(1)?.scale ?: 0f,
            layers.getOrNull(2)?.scale ?: 0f)
        uf("uBlurMultiplier",blur?.multiplier ?: 1f)
        uf("uBlurShowUnder",if(blur?.showOriginalUnder==true)1f else 0f)
        uf("uBlurShowOver",if(blur?.showOriginalOver==true)1f else 0f)
        uf("uStrength",strength)
        uf("uOpacity",if(bypass) 1f else sourceAlpha)
        uf("uTime",timeSeconds)
        uf("uKick",kick.coerceIn(0f,1f))
        val xf=if(meter!=null && !bypass) AveeVizMeasure.transform(node,meter,width,height) else null
        uf("uUseXform",if(xf!=null)1f else 0f)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uXPos"),xf?.x ?: .5f,xf?.y ?: .5f)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uXScale"),xf?.scaleX ?: 1f,xf?.scaleY ?: 1f)
        uf("uXRot",(xf?.rotationDeg ?: 0f)*.01745329251994f)
        uf("uAspect",width.toFloat()/height.coerceAtLeast(1))
        uf("uAvee",if(meter!=null)1f else 0f)
        uf("uAux",if(kind==9) amount("aspectRatio",.25f).coerceAtLeast(1e-3f) else 0f)
        if(meter!=null && kind==4) {
            val blur=AveeVizMotionBlur.amounts(node,meter,width,height)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uPosAmount"),blur[0],blur[1])
            GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uScaleAmount"),blur[2],blur[3])
        }
        if(meter!=null && kind==3) {
            val seed=AveeVizMeasure.seedOf(node)
            val dir=AveeVizMeasure.mvarVec(node.propertyValue("splitAmount"),meter,0f,0f,seed)
            if(AveeVizMeasure.parseMvar(node.propertyValue("splitAmount")).isEmpty())
                AveeVizMeasure.evaluate("BeatRandomShake",.5f,.5f,meter,seed,dir)
            val mul=AveeVizMeasure.mvarFloat(node.propertyValue("splitMultiplier"),meter,6f,seed)
            GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uSplitDir"),dir[0]*mul,dir[1]*mul)
            fun argb(key:String,default:Int):FloatArray {
                val c=node.propertyValue(key)?.toLongOrNull()?.toInt() ?: default
                return floatArrayOf(((c ushr 16) and 255)/255f,((c ushr 8) and 255)/255f,
                    (c and 255)/255f,((c ushr 24) and 255)/255f)
            }
            u4("uSplit0",argb("splitColor0",-65536))
            u4("uSplit1",argb("splitColor1",-16711936))
            u4("uSplit2",argb("splitColor2",-16776961))
        }
        uf("uMirrorFlip",mirrorFlip)
        uf("uMirrorVertical",vertical)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program,"uPixel"),
            1f/width.coerceAtLeast(1),1f/height.coerceAtLeast(1))
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,input)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,
            if(hasHistory) previous?.texture ?: 0 else 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,gaussianTex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
        if(temporal) {
            // Capture the finished effect FBO only AFTER sampling previous
            // history. Sampling and writing the same GPU texture is forbidden.
            val h=obtainHistory(temporalKey,width,height,timeSeconds)
            if(h!=null) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,h.texture)
                GLES30.glCopyTexSubImage2D(GLES30.GL_TEXTURE_2D,0,
                    0,0,0,0,width,height)
                h.time=timeSeconds
            }
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true

    }

    private fun obtainHistory(key:String,width:Int,height:Int,time:Float):History? {
        history[key]?.let { existing ->
            if(existing.w==width && existing.h==height)return existing
            GLES30.glDeleteTextures(1,intArrayOf(existing.texture),0)
            history.remove(key)
        }
        // Maximum 4 effects, capped at ~32 MiB for 1080p temporal buffers.
        if(history.size>=4) {
            val oldest=history.keys.first()
            history.remove(oldest)?.let {
                GLES30.glDeleteTextures(1,intArrayOf(it.texture),0)
            }
        }
        val ids=IntArray(1)
        GLES30.glGenTextures(1,ids,0)
        if(ids[0]<=0)return null
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D,ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MIN_FILTER,GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_MAG_FILTER,GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_S,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D,
            GLES30.GL_TEXTURE_WRAP_T,GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D,0,GLES30.GL_RGBA8,
            width,height,0,GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,null)
        if(GLES30.glGetError()!=GLES30.GL_NO_ERROR) {
            GLES30.glDeleteTextures(1,ids,0)
            return null
        }
        return History(ids[0],width,height,time).also {
            history[key]=it
        }
    }
    private fun compileProgram():Int {
        fun shader(type:Int,source:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,source);GLES30.glCompileShader(id)
            val ok=IntArray(1);GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return id
            Log.e("EternoViz","FX shader: "+GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id);return 0
        }
        val vs=shader(GLES30.GL_VERTEX_SHADER,VERT);if(vs==0)return -1
        val fs=shader(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(fs==0){GLES30.glDeleteShader(vs);return -1}
        val program=GLES30.glCreateProgram()
        GLES30.glAttachShader(program,vs);GLES30.glAttachShader(program,fs)
        GLES30.glLinkProgram(program)
        GLES30.glDeleteShader(vs);GLES30.glDeleteShader(fs)
        val ok=IntArray(1);GLES30.glGetProgramiv(program,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return program
        Log.e("EternoViz","FX link: "+GLES30.glGetProgramInfoLog(program))
        GLES30.glDeleteProgram(program);return -1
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
uniform sampler2D uSource;
uniform sampler2D uHistory;
uniform sampler2D uGaussian;
uniform float uHasGaussian;
uniform vec2 uPixel;
uniform float uStrength,uOpacity,uTime,uKick,uMirrorFlip,uMirrorVertical;
uniform float uHistoryMix;
uniform float uBlurMultiplier,uBlurShowUnder,uBlurShowOver;
uniform vec3 uBlurSizes;
uniform vec4 uBlurColor0,uBlurColor1,uBlurColor2;
uniform int uMode;
uniform float uUseXform,uXRot,uAspect,uAvee,uAux;
uniform vec2 uXPos,uXScale,uPosAmount,uScaleAmount,uSplitDir;
uniform vec4 uSplit0,uSplit1,uSplit2;
vec4 source(vec2 uv){return texture(uSource,clamp(uv,vec2(0.),vec2(1.)));}
// Blur input is premultiplied and must remain premultiplied through tinting.
vec4 tinted(vec4 sampleColor,vec4 tintColor){
  return vec4(sampleColor.rgb*tintColor.rgb*tintColor.a,
              sampleColor.a*tintColor.a);
}
vec4 sampledBlur(vec2 uv,vec2 stepPx){
  if(uHasGaussian>.5) return texture(uGaussian,clamp(uv,vec2(0.),vec2(1.)));
  vec4 outColor=source(uv)*.25;
  outColor+=source(uv+vec2(stepPx.x,0.))*.125;
  outColor+=source(uv-vec2(stepPx.x,0.))*.125;
  outColor+=source(uv+vec2(0.,stepPx.y))*.125;
  outColor+=source(uv-vec2(0.,stepPx.y))*.125;
  outColor+=source(uv+stepPx)*.125;
  outColor+=source(uv-stepPx)*.125;
  return outColor;
}
void main(){
vec2 uv=vUv;
// Avee draws an effect as its own transformed rect (Element.measureDrawRect,
// rotation around the rect center): sample the target through the inverse.
if(uUseXform>.5){
  vec2 p=vUv-vec2(uXPos.x,1.-uXPos.y);
  p.x*=uAspect;
  float cs=cos(uXRot),sn=sin(uXRot);
  p=mat2(cs,-sn,sn,cs)*p;
  vec2 sc=vec2(uXScale.x*uAspect,uXScale.y);
  p/=sign(sc+vec2(1e-9))*max(abs(sc),vec2(1e-4));
  uv=p+.5;
  if(any(lessThan(uv,vec2(0.)))||any(greaterThan(uv,vec2(1.)))){frag=vec4(0.);return;}
}
vec4 c=source(uv);
if(uMode==1){
  vec2 q=uv;
  if(uMirrorVertical>.5)q.y=uMirrorFlip>.5?1.-abs(2.*uv.y-1.):abs(2.*uv.y-1.);
  else q.x=uMirrorFlip>.5?1.-abs(2.*uv.x-1.):abs(2.*uv.x-1.);
  c=source(q);
}
else if(uMode==2){
  // Three Avee BlurEffect layers, each with its own native ARGB tint and
  // scale. Under content is preserved when requested by the source JSON.
  float radius=clamp((.5+uStrength*2.)*uBlurMultiplier,.25,40.);
  vec4 halo=vec4(0.);
  if(uBlurSizes.x>.0001 && uBlurColor0.a>.0001)
    halo+=tinted(sampledBlur(uv,uPixel*radius*max(.3,uBlurSizes.x)),
                 uBlurColor0);
  if(uBlurSizes.y>.0001 && uBlurColor1.a>.0001)
    halo+=tinted(sampledBlur(uv,uPixel*radius*max(.3,uBlurSizes.y)),
                 uBlurColor1);
  if(uBlurSizes.z>.0001 && uBlurColor2.a>.0001)
    halo+=tinted(sampledBlur(uv,uPixel*radius*max(.3,uBlurSizes.z)),
                 uBlurColor2);
  c=halo;
  if(uBlurShowUnder>.5 || uBlurShowOver>.5)
    c+=source(uv);
}
else if(uMode==3 && uAvee>.5){
  // AVRX buffer_rgb_split_frag: three taps weighted by the split colors.
  vec4 c0=source(uv+uSplitDir),c1=source(uv),c2=source(uv-uSplitDir);
  c.rgb=c0.rgb*uSplit0.rgb+c1.rgb*uSplit1.rgb+c2.rgb*uSplit2.rgb;
  c.a=c0.a*uSplit0.a+c1.a*uSplit1.a+c2.a*uSplit2.a;
}
else if(uMode==3){
  vec2 split=vec2(uStrength*(1.+uKick),.003)*.55;
  vec4 left=source(uv+split),right=source(uv-split);
  c.r=left.r;
  c.b=right.b;
  c.a=max(c.a,max(left.a,right.a));
}
else if(uMode==4 && uAvee>.5){
  // AVRX buffer_motion_blur_frag: 9-tap kernel along the rect's motion.
  vec2 scaleMul=(uv-.5)*2.;
  vec2 d=uPosAmount+abs(uScaleAmount)*scaleMul;
  c=source(uv-4.*d)*.063327+source(uv-3.*d)*.093095+source(uv-2.*d)*.122589
   +source(uv-d)*.144599+source(uv)*.152781+source(uv+d)*.144599
   +source(uv+2.*d)*.122589+source(uv+3.*d)*.093095+source(uv+4.*d)*.063327;
}
else if(uMode==4){
  vec2 stepPx=vec2(uStrength*(.1+.2*uKick),.002);
  c=source(uv)*.4;
  c+=source(uv+stepPx)*.2+source(uv-stepPx)*.2;
  c+=source(uv+2.*stepPx)*.1+source(uv-2.*stepPx)*.1;
  // A real frame history when timestamp continuity is available.
  // The caller uses a dedicated, bounded texture and no feedback reads.
  if(uHistoryMix>.001)
    c=mix(c,texture(uHistory,clamp(uv,vec2(0.),vec2(1.))),uHistoryMix);
}
else if(uMode==5 && uAvee>.5){
  // AVRX EdgeEffectElement shader: central differences, all four channels
  // (alpha included) -> flat areas become transparent, never opaque black.
  float h=uStrength/200.;
  vec4 n=source(uv+vec2(0.,h)),e=source(uv+vec2(h,0.));
  vec4 s=source(uv-vec2(0.,h)),w=source(uv-vec2(h,0.));
  vec4 dy=(n-s)*.5,dx=(e-w)*.5;
  c=sqrt(dx*dx+dy*dy)*5.;
}
else if(uMode==5){
  vec2 dx=vec2(max(1.,uStrength*30.)*uPixel.x,0.);
  vec2 dy=vec2(0.,max(1.,uStrength*30.)*uPixel.y);
  vec3 gx=source(uv+dx).rgb-source(uv-dx).rgb;
  vec3 gy=source(uv+dy).rgb-source(uv-dy).rgb;
  float a=source(uv).a;
  c=vec4(clamp(length(gx)+length(gy),0.,1.)*vec3(a),a);
}
else if(uMode==6){
  vec2 q=(uv-.5)/(1.+uStrength*.1*(.5+uKick))+.5;
  c=source(q);
}
else if(uMode==7){
  float grey=dot(c.rgb,vec3(.2126,.7152,.0722));
  c.rgb=mix(vec3(grey),c.rgb,clamp(uStrength,0.,3.));
}
else if(uMode==8){
  vec2 p=uv-.5;
  float theta=uStrength*.14*exp(-dot(p,p)*12.)*sin(uTime*.6);
  float a=cos(theta),b=sin(theta);
  c=source(mat2(a,-b,b,a)*p+.5);
}
else if(uMode==9){
  // AVRX PixelEffectElement shader.
  vec2 res=vec2(uAux*2.,1.);
  vec2 cell=vec2(uStrength/10.)/max(res,vec2(1e-3));
  c=uStrength<=0.?source(uv):source(floor(uv/max(cell,vec2(1e-5)))*max(cell,vec2(1e-5)));
}
c*=uOpacity;
// Avee's edge output is blended premultiplied: colour edges add even where the
// alpha gradient is zero, so this one mode skips the rgb<=alpha clamp.
if(uMode==5 && uAvee>.5){frag=clamp(c,0.,1.);return;}
// Preserve premultiplied RGBA invariant across post-processing passes.
float outputAlpha=clamp(c.a,0.,1.);
frag=vec4(min(clamp(c.rgb,0.,1.),vec3(outputAlpha)),outputAlpha);
}"""
    }
}
