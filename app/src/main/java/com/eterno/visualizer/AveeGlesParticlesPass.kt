package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log
import kotlin.math.max
import kotlin.math.min

/**
 * First true per-node particle pass driven by the .viz settings and media time:
 * spawn interval/area, lifetime, speed, particle scale, start/end size, HSVA
 * gradients, fade, gravity, color alpha and blend. Every particle has a stable
 * seed independent from frame count, so offline MP4 matches seeking/preview.
 *
 * Not yet equivalent to the Avee ForceField, 3D emitter, trail and custom-image
 * particles. Those source parameters are preserved for later passes.
 */
internal class AveeGlesParticlesPass {
    private var program=0
    private var maxPointSize=0f
    fun resetContext() { program=0;maxPointSize=0f }
    fun release() { if(program>0)GLES30.glDeleteProgram(program);program=0 }
    fun draw(node:AveeGraphNode,width:Int,height:Int,time:Float,kick:Float,
        meter:AveeMeter?=null):Boolean {
        if(!node.visible || node.type!="Particles")return false
        val image=node.propertyValue("customImage").orEmpty()
        if(image !in SPRITES)return false
        if(program==0)program=buildProgram()
        if(program<=0)return false
        val life=(node.propertyValue("lifetime")?.toFloatOrNull() ?: 4f).coerceIn(.1f,60f)
        val spawn=(node.propertyValue("spawnTime")?.toFloatOrNull() ?: .07f).coerceIn(.005f,10f)
        val countLimit=(node.propertyValue("CountLimit")?.toIntOrNull() ?: 500).coerceIn(0,5000)
        val count=min(countLimit,max(1,(life/spawn).toInt()))
        if(count<1)return true
        // Spawn rect = the element's own rect (Element.measureDrawRect).
        val m=meter ?: AveeMeter(time,0f,0f)
        val xf=AveeVizMeasure.transform(node,m,width,height)
        val center=floatArrayOf(xf.x,xf.y)
        val area=floatArrayOf(xf.scaleX,xf.scaleY)
        val minSide=min(width,height).toFloat()
        val spawnArea=node.rawProperty("SpawnArea")
        val vectorAngle=spawnArea?.optJSONObject("vectorAngle")?.optDouble("v",270.0)?.toFloat() ?: 270f
        val randomVector=spawnArea?.optJSONObject("useRandomVectorInstead")?.optInt("v",0)==1
        val relativeVector=spawnArea?.optJSONObject("vectorRelativeToCenter")?.optInt("v",0)==1
        val fadeInSize=(node.propertyValue("fadeInSize")?.toFloatOrNull() ?: 4f).coerceIn(0f,300f)
        val endSizeRandom=(node.propertyValue("endSizeRandom")?.toFloatOrNull() ?: 10f).coerceIn(0f,300f)
        val speedRandom=(node.propertyValue("speedRandom")?.toFloatOrNull() ?: 0f).coerceIn(-400f,400f)
        val aspect=(node.propertyValue("sizeAspectRatio")?.toFloatOrNull() ?: 1f).coerceIn(.1f,10f)
        // ParticlesElement.update: overallSpeed + 5 * MeasureOverallSpeed. Avee integrates it per
        // frame; a media-time pure position needs one factor per frame, taken at NOMINAL_RMS.
        val speedMeasure=node.rawProperty("MeasureOverallSpeed")?.let { child ->
            val mode=child.optJSONObject("measureWhat")?.optString("v").orEmpty()
            val a=child.optJSONObject("A")?.optDouble("v",0.0)?.toFloat() ?: 0f
            val b=child.optJSONObject("B")?.optDouble("v",0.0)?.toFloat() ?: 0f
            AveeVizMeasure.evaluate(mode,a,b,m.copy(rms=NOMINAL_RMS),AveeVizMeasure.seedOf(node))[0]
        } ?: 0f
        val speedFactor=(1f+5f*speedMeasure).coerceIn(0f,50f)
        val gravity=pair(node.propertyValue("gravity"),0f,0f)
        val from=color(node.propertyValue("ColorFrom"))
        val to=color(node.propertyValue("ColorTo"))
        val startSize=(node.propertyValue("startSize")?.toFloatOrNull() ?: 1f).coerceIn(0f,300f)
        val endSize=(node.propertyValue("endSize")?.toFloatOrNull() ?: 3f).coerceIn(0f,300f)
        val size=(node.propertyValue("particleScale")?.toFloatOrNull() ?: 2f).coerceIn(0f,50f)
        val speed=(node.propertyValue("Speed")?.toFloatOrNull() ?: 50f).coerceIn(-400f,400f)
        val fade=(node.propertyValue("fadeInAndOutTime")?.toFloatOrNull() ?: .1f).coerceIn(0f,.49f)
        val alpha=(((node.propertyValue("color")?.toLongOrNull() ?: -1).toInt()
            ushr 24) and 255)/255f
        val seed=(node.compositionIndex*31+node.elementIndex*37).toFloat()
        AveeVizBlendModes.apply(node.blendMode)
        GLES30.glUseProgram(program)
        fun u1(n:String,v:Float)=GLES30.glUniform1f(GLES30.glGetUniformLocation(program,n),v)
        fun u2(n:String,x:Float,y:Float)=GLES30.glUniform2f(GLES30.glGetUniformLocation(program,n),x,y)
        fun u4(n:String,v:FloatArray)=GLES30.glUniform4f(
            GLES30.glGetUniformLocation(program,n),v[0],v[1],v[2],v[3])
        u1("uTime",time);u1("uLife",life);u1("uSpawn",spawn);u1("uSeed",seed)
        u1("uSpriteKind",when(image) {
            "internalres:particle_circle_w_a_64" -> 1f
            "internalres:particle_circle" -> 2f
            "internalres:white" -> 3f
            else -> 0f
        })
        u1("uSpeed",speed);u1("uKick",kick.coerceIn(0f,1f))
        u1("uStartSize",startSize);u1("uEndSize",endSize);u1("uParticleScale",size)
        u1("uFade",fade);u1("uOpacity",alpha)
        u1("uHeight",height.toFloat())
        u1("uMinSide",minSide);u2("uViewport",width.toFloat(),height.toFloat())
        u1("uFadeInSize",fadeInSize);u1("uEndSizeRandom",endSizeRandom)
        u1("uSpeedRandom",speedRandom);u1("uSpeedFactor",speedFactor);u1("uAspectRatio",aspect)
        u1("uVectorAngle",vectorAngle)
        if(maxPointSize<=0f) {
            // Drivers clip larger points silently (Mali/Adreno often 511-1024).
            val range=FloatArray(2)
            GLES30.glGetFloatv(GLES30.GL_ALIASED_POINT_SIZE_RANGE,range,0)
            maxPointSize=range[1].takeIf { it.isFinite() && it>=1f } ?: 256f
        }
        u1("uMaxPoint",maxPointSize)
        u1("uVectorMode",if(randomVector)1f else if(relativeVector)2f else 0f)
        u2("uCenter",center[0],center[1]);u2("uArea",area[0],area[1])
        u2("uGravity",gravity[0],gravity[1]);u4("uFrom",from);u4("uTo",to)
        GLES30.glDrawArrays(GLES30.GL_POINTS,0,count)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true
    }
    private fun pair(raw:String?,a:Float,b:Float):FloatArray {
        val s=raw.orEmpty().trim().split(Regex("\\s+"))
        return floatArrayOf(a,b).mapIndexed { i,v ->
            s.getOrNull(i)?.toFloatOrNull()?.takeIf { it.isFinite() } ?: v
        }.toFloatArray()
    }
    private fun color(raw:String?):FloatArray {
        val s=raw.orEmpty().trim().split(Regex("\\s+"))
        return floatArrayOf(0f,0f,1f,1f).mapIndexed { i,v ->
            s.getOrNull(i)?.toFloatOrNull()?.takeIf{it.isFinite()}
                ?.coerceIn(0f,1f) ?: v
        }.toFloatArray()
    }
    private fun buildProgram():Int {
        fun shader(type:Int,source:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,source);GLES30.glCompileShader(id)
            val ok=IntArray(1);GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,ok,0)
            if(ok[0]!=0)return id
            Log.e("EternoViz","Particle shader: "+GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id);return 0
        }
        val vs=shader(GLES30.GL_VERTEX_SHADER,VERT);if(vs==0)return -1
        val fs=shader(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(fs==0){GLES30.glDeleteShader(vs);return -1}
        val p=GLES30.glCreateProgram()
        GLES30.glAttachShader(p,vs);GLES30.glAttachShader(p,fs)
        GLES30.glLinkProgram(p);GLES30.glDeleteShader(vs);GLES30.glDeleteShader(fs)
        val ok=IntArray(1);GLES30.glGetProgramiv(p,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return p
        Log.e("EternoViz","Particle link: "+GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p);return -1
    }
    internal companion object {
        /** Built-in Avee sprites this pass draws procedurally. */
        val SPRITES=setOf("internalres:particle_circle_blur4",
            "internalres:particle_blur01","internalres:particle_circle",
            "internalres:particle_circle_blur1",
            "internalres:particle_blur01_more",
            "internalres:particle_circle_w_a_64",
            "internalres:white")
        /** UNCALIBRATED level for the per-frame particle speed measure (see draw). */
        const val NOMINAL_RMS=.2f
        const val VERT="""#version 300 es
precision highp float;
uniform float uTime,uLife,uSpawn,uSeed,uSpeed,uKick,uStartSize,uEndSize;
uniform float uParticleScale,uFade,uOpacity,uHeight;
uniform float uSpriteKind,uMinSide,uFadeInSize,uEndSizeRandom,uSpeedRandom,uSpeedFactor;
uniform float uAspectRatio,uVectorAngle,uVectorMode,uMaxPoint;
uniform vec2 uCenter,uArea,uGravity,uViewport;
uniform vec4 uFrom,uTo;
out vec4 vColor;
float hash(float n){return fract(sin(n*78.233+uSeed*63.7)*43758.5453);}
// Avee encodes Color/ColorFrom as chsla4f, not HSV.
vec3 hsl(vec3 c){
vec3 sectors=clamp(abs(fract(c.xxx+vec3(0.,2./3.,1./3.))*6.-3.)-1.,0.,1.);
float chroma=(1.-abs(2.*c.z-1.))*c.y;
return clamp(vec3(c.z)+(sectors-.5)*chroma,0.,1.);
}
// AVRX BasicParticleFactory.emitParticleMaybe + Particle.update, evaluated per
// media time: one random r drives size extra, speed and color like Avee's nextFloat.
void main(){
float id=float(gl_VertexID),t=max(0.,uTime);
float life=max(.1,uLife),spawn=max(.001,uSpawn);
float age=mod(t-id*spawn,life);
float cycle=floor((t-id*spawn)/life);
float seed=id*137.3+cycle*9.17;
float r=hash(seed+3.);
vec2 rnd=vec2(hash(seed),hash(seed+17.));
// AreaRect: uniform point inside the element rect (pixels, y down).
vec2 rectSize=uArea*uViewport;
vec2 origin=uCenter*uViewport+(rnd-.5)*rectSize;
vec2 dir;
if(uVectorMode>.5 && uVectorMode<1.5) dir=vec2(hash(seed+5.),hash(seed+8.))*2.-1.;
else if(uVectorMode>1.5) {
  float a=radians(uVectorAngle)+atan(rnd.y*2.-1.,rnd.x*2.-1.);
  dir=vec2(cos(a),sin(a));
}
// Avee passes the angle in degrees to Vec2f.fromAngleRad: kept as-is.
else dir=vec2(cos(uVectorAngle),sin(uVectorAngle));
dir=length(dir)>0.?normalize(dir):vec2(0.);
float speed=(uSpeed+uSpeedRandom*r)*(uMinSide/720.)*uSpeedFactor;
vec2 p=origin+dir*speed*age+.5*uGravity*(uMinSide/720.)*age*age;
// Four size/alpha stops: 0, fade, 1-fade, 1.
float k=age/life,f1=clamp(uFade,0.,.5),f2=1.-f1;
float extra=uEndSizeRandom*r;
float s0=uStartSize+extra;
float s1=(uFadeInSize+extra)*(1.-f1)+uEndSize*f1;
float s2=(uFadeInSize+extra)*(1.-f2)+uEndSize*f2;
float s3=uEndSize+extra;
float sz=k<f1?mix(s0,s1,k/max(f1,1e-4)):k<f2?mix(s1,s2,(k-f1)/max(f2-f1,1e-4)):mix(s2,s3,(k-f2)/max(1.-f2,1e-4));
float alphaEnv=k<f1?k/max(f1,1e-4):k<f2?1.:(1.-k)/max(1.-f2,1e-4);
vec4 c=mix(uFrom,uTo,r);
float halfPx=max(0.,sz)*uParticleScale*uMinSide*.001;
gl_PointSize=clamp(2.*halfPx*max(1.,uAspectRatio),1.,uMaxPoint);
vec2 vp=max(uViewport,vec2(1.));
gl_Position=vec4(p.x/vp.x*2.-1.,1.-p.y/vp.y*2.,0.,1.);
vColor=vec4(hsl(c.rgb),c.a*clamp(alphaEnv,0.,1.)*uOpacity);
}"""
        const val FRAG="""#version 300 es
precision highp float;
in vec4 vColor;
out vec4 frag;
// This uniform is read by the FRAGMENT stage. Declaring it only in VERT
// makes the fragment shader fail to compile on GLES 3.0 (C14/C15/C21 blank).
uniform float uSpriteKind;
void main(){
vec2 p=gl_PointCoord*2.-1.;
float r=dot(p,p);
float coverage=exp(-r*4.)*(1.-smoothstep(.9,1.2,r));
if(uSpriteKind>.5 && uSpriteKind<1.5) {
  // Ring particle from Avee's built-in circular stencil.
  float radius=sqrt(max(0.,r));
  coverage=(1.-smoothstep(.35,.55,abs(radius-.70)))*
           (1.-smoothstep(.90,1.03,radius));
}else if(uSpriteKind>1.5 && uSpriteKind<2.5)
  coverage=1.-smoothstep(.75,1.,r);
else if(uSpriteKind>2.5)coverage=1.;
float a=vColor.a*coverage;
frag=vec4(vColor.rgb*a,a);
}"""
    }
}
