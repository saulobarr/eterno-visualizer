package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log
import kotlin.math.max

/**
 * Mobile GLES 3.0 post-processing. All variants are pure functions of image,
 * parameters and media time; no hidden previous-frame state.
 *
 * The owner of each FBO swaps source/destination. Never sample from the
 * framebuffer currently bound for writing.
 */
internal class StudioPostEffects {
    private var program = 0
    private var emptyVao = 0
    private var uSource = -1
    private var uMode = -1
    private var uPixel = -1
    private var uStrength = -1
    private var uScale = -1
    private var uTime = -1
    private var uRotation = -1
    private var uCenter = -1

    fun resetContext() { program = 0; emptyVao = 0 }

    fun draw(source: Int, outputFbo: Int, width: Int, height: Int,
             kind: EffectKind, config: LayerConfig, mediaTimeMs: Long,
             bass: Float, kick: Float, snare: Float = 0f,
             hat: Float = 0f, drop: Float = 0f): Boolean = drawMode(
        source, outputFbo, width, height, modeFor(kind), config, mediaTimeMs,
        bass, kick, snare, hat, drop)

    fun drawFov(source: Int, outputFbo: Int, width: Int, height: Int,
                config: LayerConfig, mediaTimeMs: Long,
                bass: Float, kick: Float, snare: Float = 0f,
                hat: Float = 0f, drop: Float = 0f): Boolean = drawMode(
        source, outputFbo, width, height, 16, config, mediaTimeMs,
        bass, kick, snare, hat, drop)

    private fun drawMode(source: Int, outputFbo: Int, width: Int, height: Int,
                         mode: Int, config: LayerConfig, mediaTimeMs: Long,
                         bass: Float, kick: Float,
                         snare: Float, hat: Float, drop: Float): Boolean {
        if (mode <= 0 || source <= 0 || outputFbo <= 0) return false
        if (program <= 0) {
            program = compile() ?: return false
            uSource = GLES30.glGetUniformLocation(program, "uSource")
            uMode = GLES30.glGetUniformLocation(program, "uMode")
            uPixel = GLES30.glGetUniformLocation(program, "uPixel")
            uStrength = GLES30.glGetUniformLocation(program, "uStrength")
            uScale = GLES30.glGetUniformLocation(program, "uScale")
            uTime = GLES30.glGetUniformLocation(program, "uTime")
            uRotation = GLES30.glGetUniformLocation(program, "uRotation")
            uCenter = GLES30.glGetUniformLocation(program, "uCenter")
        }
        if (emptyVao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            emptyVao = ids[0]
        }
        val b = if (config.audioRoute == AudioRoute.BASS || config.audioRoute == AudioRoute.BOTH)
            bass.coerceIn(0f, 1f) else 0f
        val k = when (config.audioRoute) {
            AudioRoute.KICK, AudioRoute.BOTH -> kick
            AudioRoute.SNARE -> snare
            AudioRoute.HI_HAT -> hat
            AudioRoute.DROP -> drop
            else -> 0f
        }.coerceIn(0f,1f)
        val strength = (config.opacity * (0.22f + .35f * b + .9f * k) *
            config.reactivity).coerceIn(0f, 1f)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, outputFbo)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, source)
        GLES30.glUniform1i(uSource, 0)
        GLES30.glUniform1i(uMode, mode)
        GLES30.glUniform2f(uPixel, 1f / max(1, width), 1f / max(1, height))
        GLES30.glUniform1f(uStrength, strength)
        GLES30.glUniform1f(uScale, config.scale.coerceIn(.2f, 3f))
        GLES30.glUniform1f(uTime, (mediaTimeMs.coerceAtLeast(0L) / 1000f))
        GLES30.glUniform1f(uRotation, config.rotation)
        GLES30.glUniform2f(uCenter,
            (.5f + config.x * .45f).coerceIn(.05f, .95f),
            (.5f - config.y * .45f).coerceIn(.05f, .95f))
        GLES30.glBindVertexArray(emptyVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        return GLES30.glGetError() == GLES30.GL_NO_ERROR
    }

    private fun compile(): Int? {
        fun compileShader(type: Int, source: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, source)
            GLES30.glCompileShader(id)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] != 0) return id
            Log.e("EternoPostFX", "GLSL: " + GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id)
            return 0
        }
        val vertex = compileShader(GLES30.GL_VERTEX_SHADER, VERTEX_SHADER)
        if (vertex == 0) return null
        val frag = compileShader(GLES30.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        if (frag == 0) { GLES30.glDeleteShader(vertex); return null }
        val id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, vertex)
        GLES30.glAttachShader(id, frag)
        GLES30.glLinkProgram(id)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        GLES30.glDeleteShader(vertex)
        GLES30.glDeleteShader(frag)
        if (ok[0] != 0) return id
        Log.e("EternoPostFX", "Link: " + GLES30.glGetProgramInfoLog(id))
        GLES30.glDeleteProgram(id)
        return null
    }

    companion object {
        fun supports(kind: EffectKind): Boolean = modeFor(kind) > 0
        fun modeFor(kind: EffectKind): Int = when (kind) {
            EffectKind.BLUREFFECT -> 1
            EffectKind.RGBSPLITEFFECT -> 2
            EffectKind.MOTIONBLUREFFECT -> 3
            EffectKind.MIRROREFFECT -> 4
            EffectKind.COLORCORRECTION -> 5
            EffectKind.TWIRLEFFECT -> 6
            EffectKind.LIQUIFYEFFECT -> 7
            EffectKind.KALEIDOSCOPE -> 8
            EffectKind.ZOOMBLUREFFECT -> 9
            EffectKind.PIXELEFFECT -> 10
            EffectKind.EDGEEFFECT -> 11
            EffectKind.GODRAYSEFFECT -> 12
            EffectKind.SPHERIFY -> 13
            EffectKind.CURVEEFFECT -> 14
            EffectKind.BULGEPINCHEFFECT -> 15
            EffectKind.HALO, EffectKind.SHAPE, EffectKind.RANDOMDISPLACEMENT -> -1
        }
        private const val VERTEX_SHADER = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    vec2 p=vec2((gl_VertexID&1)==0?-1.0:1.0, gl_VertexID<2?-1.0:1.0);
    vUv=p*0.5+0.5;
    gl_Position=vec4(p,0.0,1.0);
}
"""
        internal const val FRAGMENT_SHADER = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform sampler2D uSource;
uniform int uMode;
uniform vec2 uPixel;
uniform vec2 uCenter;
uniform float uStrength,uScale,uRotation,uTime;
const float PI=3.14159265359;

vec2 rotate2(vec2 p,float a) {
    float c=cos(a),s=sin(a);
    return vec2(c*p.x-s*p.y,s*p.x+c*p.y);
}
float lum(vec3 c){return dot(c,vec3(.2126,.7152,.0722));}
vec4 sampleTex(vec2 uv){return texture(uSource,clamp(uv,vec2(0.0),vec2(1.0)));}
void main() {
    vec2 uv=vUv;
    vec2 p=uv-uCenter;
    float r=length(p);
    float strength=uStrength;
    vec4 source=sampleTex(uv);
    vec4 result=source;
    if(uMode==1) { // BLUR: weighted 7-tap Gaussian approximation
        vec4 sum=vec4(0.0);
        for(int i=-3;i<=3;i++){
            float d=float(i);
            float w=(i==0)?0.28:((abs(i)==1)?0.18:((abs(i)==2)?0.12:0.06));
            sum+=sampleTex(uv+vec2(d,0.0)*uPixel*6.0*uScale*strength)*w;
        }
        result=sum;
    } else if(uMode==2) { // RGB SPLIT
        vec2 stepUv=uPixel*14.0*uScale*strength;
        result=vec4(sampleTex(uv+stepUv).r,source.g,
                    sampleTex(uv-stepUv).b,source.a);
    } else if(uMode==3) { // TIME-STATELESS MOTION BLUR
        vec2 direction=vec2(cos(radians(uRotation)),sin(radians(uRotation)));
        vec4 sum=vec4(0.0);
        for(int i=-4;i<=4;i++)
            sum+=sampleTex(uv+direction*uPixel*float(i)*5.0*uScale*strength);
        result=sum/9.0;
    } else if(uMode==4) { // MIRROR
        vec2 v=uv;
        if(uRotation<0.0)v.y=1.0-abs(v.y*2.0-1.0);
        else v.x=1.0-abs(v.x*2.0-1.0);
        result=mix(source,sampleTex(v),strength);
    } else if(uMode==5) { // COLOR CORRECTION
        vec3 c=(source.rgb-.5)*(1.0+.9*strength)+.5;
        c=mix(vec3(lum(c)),c,1.0+.55*strength);
        result=vec4(clamp(c,0.0,1.0),source.a);
    } else if(uMode==6) { // TWIRL
        float spin=(1.0-smoothstep(0.0,.75,r))*3.0*strength*uScale;
        result=sampleTex(uCenter+rotate2(p,spin));
    } else if(uMode==7) { // LIQUIFY, deterministic media-time UV flow
        vec2 shift=vec2(
            sin(uv.y*20.0+uTime*.6+cos(uv.x*7.0)),
            cos(uv.x*16.0-uTime*.5+sin(uv.y*6.0))
        )*.026*strength*uScale;
        result=sampleTex(uv+shift);
    } else if(uMode==8) { // KALEIDOSCOPE
        float sections=floor(3.0+uScale*4.0);
        float sector=2.0*PI/sections;
        float angle=atan(p.y,p.x)+radians(uRotation);
        angle=abs(mod(angle,2.0*sector)-sector);
        result=sampleTex(uCenter+vec2(cos(angle),sin(angle))*r);
        result=mix(source,result,strength);
    } else if(uMode==9) { // ZOOM BLUR
        vec4 sum=vec4(0.0);
        for(int i=0;i<9;i++)
            sum+=sampleTex(uv+(uCenter-uv)*float(i)*.02*uScale*strength);
        result=sum/9.0;
    } else if(uMode==10) { // PIXEL
        vec2 cell=uPixel*max(1.0,floor(2.0+24.0*strength*uScale));
        result=sampleTex((floor(uv/cell)+.5)*cell);
    } else if(uMode==11) { // EDGE (Sobel 3x3)
        vec2 px=uPixel*(1.0+strength*3.0);
        float tl=lum(sampleTex(uv+vec2(-px.x,px.y)).rgb);
        float tc=lum(sampleTex(uv+vec2(0.0,px.y)).rgb);
        float tr=lum(sampleTex(uv+px).rgb);
        float ml=lum(sampleTex(uv-vec2(px.x,0.0)).rgb);
        float mr=lum(sampleTex(uv+vec2(px.x,0.0)).rgb);
        float bl=lum(sampleTex(uv-px).rgb);
        float bc=lum(sampleTex(uv-vec2(0.0,px.y)).rgb);
        float br=lum(sampleTex(uv+vec2(px.x,-px.y)).rgb);
        float gx=-tl-2.0*ml-bl+tr+2.0*mr+br;
        float gy=-bl-2.0*bc-br+tl+2.0*tc+tr;
        float edge=clamp(length(vec2(gx,gy)),0.0,1.0);
        result=vec4(mix(source.rgb,vec3(edge,.7*edge,edge),strength),source.a);
    } else if(uMode==12) { // GOD RAYS
        vec3 light=vec3(0.0);
        for(int i=0;i<12;i++){
            vec3 c=sampleTex(uv+(uCenter-uv)*float(i)/12.0).rgb;
            light+=c*max(0.0,lum(c)-.55);
        }
        result=vec4(clamp(source.rgb+light/12.0*2.5*strength,0.0,1.0),source.a);
    } else if(uMode==13) { // SPHERIFY
        float bend=1.0+strength*.5*max(0.0,1.0-r*r*3.0);
        result=sampleTex(uCenter+p/bend);
    } else if(uMode==14) { // CURVE
        vec2 v=uv;
        v.x+=sin(uv.y*PI*2.0+uTime*.25)*.075*strength*uScale;
        result=sampleTex(v);
    } else if(uMode==15) { // BULGE / PINCH
        float signFactor=uRotation<0.0?-1.0:1.0;
        float bulge=1.0-signFactor*strength*.48*exp(-r*r*10.0);
        result=sampleTex(uCenter+p*bulge);
    } else if(uMode==16) { // FOV: centered perspective-lens deformation
        float cameraTilt=sin(radians(uRotation))*.5;
        float depth=1.0+(p.y+cameraTilt)*strength*uScale*1.15;
        vec2 q=uCenter+vec2(p.x/max(.32,depth),p.y/max(.32,depth));
        result=sampleTex(q);
    }
    fragColor=clamp(result,0.0,1.0);
}
"""
    }
}
