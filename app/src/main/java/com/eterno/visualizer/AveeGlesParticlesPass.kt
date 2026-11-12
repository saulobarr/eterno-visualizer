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
    fun resetContext() { program=0 }
    fun release() { if(program>0)GLES30.glDeleteProgram(program);program=0 }
    fun draw(node:AveeGraphNode,width:Int,height:Int,time:Float,kick:Float):Boolean {
        if(!node.visible || node.type!="Particles")return false
        val image=node.propertyValue("customImage").orEmpty()
        if(image !in setOf("internalres:particle_circle_blur4",
            "internalres:particle_blur01","internalres:particle_circle",
            "internalres:particle_circle_blur1",
            "internalres:particle_blur01_more",
            "internalres:particle_circle_w_a_64",
            "internalres:white"))return false
        if(program==0)program=buildProgram()
        if(program<=0)return false
        val life=(node.propertyValue("lifetime")?.toFloatOrNull() ?: 4f).coerceIn(.1f,60f)
        val spawn=(node.propertyValue("spawnTime")?.toFloatOrNull() ?: .07f).coerceIn(.005f,10f)
        val countLimit=(node.propertyValue("CountLimit")?.toIntOrNull() ?: 500).coerceIn(0,5000)
        val count=min(countLimit,max(1,(life/spawn).toInt()))
        if(count<1)return true
        val center=pair(node.propertyValue("position"),.5f,.5f)
        val area=pair(node.propertyValue("scale"),1f,1f)
        val gravity=pair(node.propertyValue("gravity"),0f,0f)
        val from=color(node.propertyValue("ColorFrom"))
        val to=color(node.propertyValue("ColorTo"))
        val startSize=(node.propertyValue("startSize")?.toFloatOrNull() ?: 1f).coerceIn(0f,300f)
        val endSize=(node.propertyValue("endSize")?.toFloatOrNull() ?: 3f).coerceIn(0f,300f)
        val size=(node.propertyValue("particleScale")?.toFloatOrNull() ?: 1f).coerceIn(0f,50f)
        val speed=(node.propertyValue("Speed")?.toFloatOrNull() ?: 50f).coerceIn(-400f,400f)
        val fade=(node.propertyValue("fadeInAndOutTime")?.toFloatOrNull() ?: .1f).coerceIn(0f,.49f)
        val alpha=(((node.propertyValue("color")?.toLongOrNull() ?: -1).toInt()
            ushr 24) and 255)/255f
        val seed=(node.compositionIndex*31+node.elementIndex*37).toFloat()
        GLES30.glEnable(GLES30.GL_BLEND)
        if(node.blendMode in setOf("Add","AddAlpha"))
            GLES30.glBlendFuncSeparate(GLES30.GL_ONE,GLES30.GL_ONE,GLES30.GL_ONE,GLES30.GL_ONE)
        else GLES30.glBlendFuncSeparate(GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA,
            GLES30.GL_ONE,GLES30.GL_ONE_MINUS_SRC_ALPHA)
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
    private companion object {
        const val VERT="""#version 300 es
precision highp float;
uniform float uTime,uLife,uSpawn,uSeed,uSpeed,uKick,uStartSize,uEndSize;
uniform float uParticleScale,uFade,uOpacity,uHeight;
uniform float uSpriteKind;
uniform vec2 uCenter,uArea,uGravity;
uniform vec4 uFrom,uTo;
out vec4 vColor;
float hash(float n){return fract(sin(n*78.233+uSeed*63.7)*43758.5453);}
// Avee encodes Color/ColorFrom as chsla4f, not HSV.
vec3 hsl(vec3 c){
vec3 sectors=clamp(abs(fract(c.xxx+vec3(0.,2./3.,1./3.))*6.-3.)-1.,0.,1.);
float chroma=(1.-abs(2.*c.z-1.))*c.y;
return clamp(vec3(c.z)+(sectors-.5)*chroma,0.,1.);
}
void main(){
float id=float(gl_VertexID),t=max(0.,uTime);
float age=mod(t-id*max(.001,uSpawn),max(.1,uLife));
float cycle=floor((t-id*max(.001,uSpawn))/max(.1,uLife));
float seed=id*137.3+cycle*9.17;
vec2 origin=vec2(hash(seed),hash(seed+17.))*2.-1.;
vec2 p=uCenter+origin*uArea*.42;
float angle=hash(seed+5.)*6.28318530718;
float speed=(uSpeed/4000.)*(.65+.55*hash(seed+8.));
p+=vec2(cos(angle),sin(angle))*speed*age;
p+=.00004*uGravity*age*age;
float agePart=age/max(.1,uLife);
vec4 c=mix(uFrom,uTo,agePart);
float fade=min(smoothstep(0.,max(.01,uFade),agePart),
 1.-smoothstep(1.-max(.01,uFade),1.,agePart));
gl_PointSize=clamp(max(0.,mix(uStartSize,uEndSize,agePart))*
 uParticleScale*(uHeight/1080.),1.,256.);
gl_Position=vec4(p.x*2.-1.,1.-p.y*2.,0.,1.);
vColor=vec4(hsl(c.rgb),c.a*fade*uOpacity);
}"""
        const val FRAG="""#version 300 es
precision highp float;
in vec4 vColor;
out vec4 frag;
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
