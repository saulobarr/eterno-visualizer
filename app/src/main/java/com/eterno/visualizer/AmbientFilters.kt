package com.eterno.visualizer

import android.graphics.Bitmap
import android.opengl.GLES30 as GL
import android.opengl.GLUtils
import android.util.Log

/**
 * Whole-frame looks applied on the GPU after the scene is painted. The same
 * shader runs in the live preview (GLSurfaceView) and in the encoder, so the
 * MP4 matches what the user saw. Every animated part is seeded by the frame
 * index inside the loop, so filters repeat without a seam too.
 */
internal enum class AmbientFilter(val label: String, val mode: Int, val analog: Boolean = false) {
    NONE("Sem filtro", 0),
    VHS("VHS", 1, true), CRT("TV de tubo (CRT)", 2, true), SUPER8("Super 8", 3, true), FILM16("Filme 16 mm", 4, true),
    TECHNICOLOR("Technicolor", 5), SEPIA("Sépia", 6), BW("Preto e branco", 7), GOLDEN_HOUR("Golden hour", 8),
    COLD_WINTER("Inverno frio", 9), WARM_CHRISTMAS("Natal quente", 10), RETRO_FADE("Retrô desbotado", 11),
    SOFT_DREAM("Sonho suave", 12), NOIR("Noir", 13)
}

/** Uploads a painted frame and draws it through the selected filter into the bound framebuffer. */
internal class AmbientFilterPass : AutoCloseable {
    private val texture = IntArray(1)
    private val vao = IntArray(1)
    private var program = 0
    private var texW = 0; private var texH = 0
    private val loc = IntArray(8)

    private fun ensure(): Boolean {
        if (program > 0) return true
        fun shader(type: Int, src: String): Int {
            val id = GL.glCreateShader(type); GL.glShaderSource(id, src); GL.glCompileShader(id)
            val ok = IntArray(1); GL.glGetShaderiv(id, GL.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) { Log.e("AmbientFilter", GL.glGetShaderInfoLog(id)); GL.glDeleteShader(id); return 0 }
            return id
        }
        val vs = shader(GL.GL_VERTEX_SHADER, AMBIENT_FILTER_VS); val fs = shader(GL.GL_FRAGMENT_SHADER, AMBIENT_FILTER_FS)
        if (vs == 0 || fs == 0) return false
        val p = GL.glCreateProgram(); GL.glAttachShader(p, vs); GL.glAttachShader(p, fs); GL.glLinkProgram(p)
        GL.glDeleteShader(vs); GL.glDeleteShader(fs)
        val ok = IntArray(1); GL.glGetProgramiv(p, GL.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) { Log.e("AmbientFilter", GL.glGetProgramInfoLog(p)); GL.glDeleteProgram(p); return false }
        program = p
        listOf("uImage", "uMode", "uAmount", "uPhase", "uFrame", "uRes", "uComfort").forEachIndexed { i, n -> loc[i] = GL.glGetUniformLocation(p, n) }
        GL.glGenTextures(1, texture, 0); GL.glGenVertexArrays(1, vao, 0)
        GL.glBindTexture(GL.GL_TEXTURE_2D, texture[0])
        for ((k, v) in listOf(GL.GL_TEXTURE_MIN_FILTER to GL.GL_LINEAR, GL.GL_TEXTURE_MAG_FILTER to GL.GL_LINEAR,
                GL.GL_TEXTURE_WRAP_S to GL.GL_CLAMP_TO_EDGE, GL.GL_TEXTURE_WRAP_T to GL.GL_CLAMP_TO_EDGE)) GL.glTexParameteri(GL.GL_TEXTURE_2D, k, v)
        return true
    }

    /**
     * Draws [bitmap] into the current framebuffer of size [viewW]×[viewH].
     * [phase] = loop phase 0..1, [frameInLoop] = frame index inside the loop (noise seed).
     */
    fun render(bitmap: Bitmap, viewW: Int, viewH: Int, filter: AmbientFilter, amount: Float, phase: Float,
               frameInLoop: Int, comfort: Boolean) {
        if (!ensure()) error("Filtro indisponível nesta GPU")
        GL.glViewport(0, 0, viewW, viewH)
        GL.glUseProgram(program)
        GL.glActiveTexture(GL.GL_TEXTURE0); GL.glBindTexture(GL.GL_TEXTURE_2D, texture[0])
        if (texW != bitmap.width || texH != bitmap.height) { GLUtils.texImage2D(GL.GL_TEXTURE_2D, 0, bitmap, 0); texW = bitmap.width; texH = bitmap.height }
        else GLUtils.texSubImage2D(GL.GL_TEXTURE_2D, 0, 0, 0, bitmap)
        GL.glUniform1i(loc[0], 0); GL.glUniform1i(loc[1], filter.mode); GL.glUniform1f(loc[2], amount.coerceIn(0f, 1f))
        GL.glUniform1f(loc[3], phase); GL.glUniform1f(loc[4], frameInLoop.toFloat())
        GL.glUniform2f(loc[5], viewW.toFloat(), viewH.toFloat()); GL.glUniform1f(loc[6], if (comfort) 1f else 0f)
        GL.glBindVertexArray(vao[0]); GL.glDrawArrays(GL.GL_TRIANGLES, 0, 3); GL.glBindVertexArray(0)
        val err = GL.glGetError()
        if (err != GL.GL_NO_ERROR) Log.w("AmbientFilter", "GL error 0x" + Integer.toHexString(err))
    }

    /** The EGL context is gone (preview surface recreated): forget every GL id. */
    fun reset() { program = 0; texW = 0; texH = 0 }

    override fun close() {
        if (program > 0) { GL.glDeleteProgram(program); GL.glDeleteTextures(1, texture, 0); GL.glDeleteVertexArrays(1, vao, 0) }
        reset()
    }

    companion object {
        const val AMBIENT_FILTER_VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main(){
  vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2));
  vUv=vec2(p.x,1.0-p.y);
  gl_Position=vec4(p*2.0-1.0,0.0,1.0);
}"""

        const val AMBIENT_FILTER_FS = """#version 300 es
precision highp float;
in vec2 vUv; out vec4 frag;
uniform sampler2D uImage;
uniform int uMode;
uniform float uAmount, uPhase, uFrame, uComfort;
uniform vec2 uRes;
const float TAU=6.2831853;
float hash(vec2 p){ p=fract(p*vec2(123.34,456.21)); p+=dot(p,p+45.32); return fract(p.x*p.y); }
float luma(vec3 c){ return dot(c,vec3(.299,.587,.114)); }
vec3 img(vec2 uv){ return texture(uImage,clamp(uv,vec2(0.),vec2(1.))).rgb; }
vec3 grade(vec3 c, vec3 lift, vec3 gain, float sat){ c=lift+c*(gain-lift); float l=luma(c); return mix(vec3(l),c,sat); }
float vignette(vec2 uv,float k){ vec2 d=uv-.5; return clamp(1.-dot(d,d)*k,0.,1.); }
void main(){
  vec2 uv=vUv; vec3 base=img(uv); vec3 c=base; float A=uAmount; float f=uFrame;
  if(uMode==1){ // VHS: tracking band, head-switch noise, chroma bleed, soft luma, scanlines
    float band=fract(uPhase*3.);
    float inBand=smoothstep(.06,0.,abs(uv.y-band));
    float wob=(hash(vec2(floor(uv.y*240.),f))-.5)*.0016+inBand*.012*sin(uv.y*900.+f);
    float head=smoothstep(.04,0.,uv.y)*(.012+.01*hash(vec2(f,3.)));
    vec2 q=uv+vec2((wob+head)*A,0.);
    float y=0.; for(int i=-2;i<=2;i++) y+=luma(img(q+vec2(float(i)/uRes.x*1.5,0.)))*.2;
    vec3 ch=vec3(0.); for(int i=-3;i<=3;i++) ch+=img(q+vec2(float(i)*3.5/uRes.x+.0025*A,0.));
    ch/=7.; vec3 chroma=ch-vec3(luma(ch));
    c=vec3(y)+chroma*.85;
    c=grade(c,vec3(.04,.03,.05),vec3(1.,.97,.93),.82);
    c*=.93+.07*sin(uv.y*uRes.y*1.5708);
    c+=(hash(uv*uRes+f)-.5)*.09*A + inBand*(hash(vec2(uv.x*80.,f))-.5)*.25*A;
  } else if(uMode==2){ // CRT: barrel curvature, slot mask, scanlines, glass reflection
    vec2 d=uv*2.-1.; d*=1.+dot(d,d)*.09*A; vec2 q=d*.5+.5;
    float inside=step(0.,q.x)*step(q.x,1.)*step(0.,q.y)*step(q.y,1.);
    vec3 s=img(q); vec3 glow=(img(q+vec2(1.5/uRes.x,0.))+img(q-vec2(1.5/uRes.x,0.)))*.5;
    c=mix(s,max(s,glow),.5);
    float px=mod(gl_FragCoord.x,3.);
    vec3 mask=px<1.?vec3(1.,.72,.72):px<2.?vec3(.72,1.,.72):vec3(.72,.72,1.);
    c*=mix(vec3(1.),mask,.55*A);
    c*=.82+.18*sin(q.y*uRes.y*3.14159);
    c*=1.+(1.-uComfort)*.025*sin(TAU*uPhase*30.);
    vec2 e=abs(d); float corner=smoothstep(1.,.96,max(e.x,e.y)+.08*dot(e,e)*.0);
    c*=inside*corner*vignette(q,1.6);
    c+=vec3(.09,.1,.12)*smoothstep(.55,0.,length(uv-vec2(.25,.2)))*A;
  } else if(uMode==3 || uMode==4){ // Super 8 / 16 mm: gate weave, grain, dust, scratches, light leak
    float k=uMode==3?1.:.45;
    vec2 weave=vec2(hash(vec2(f,1.))-.5,hash(vec2(f,2.))-.5)*.004*k*A;
    vec2 q=uv+weave;
    c=img(q);
    float flick=1.+(hash(vec2(f,5.))-.5)*.06*k*(1.-uComfort*.6);
    c=grade(c*flick,vec3(.05,.035,.02),vec3(1.04,.98,.86),uMode==3?1.15:1.05);
    float g=hash(floor(uv*uRes*.5)+f*1.7)-.5; c+=g*.11*k*A;
    vec2 cell=floor(uv*vec2(48.,27.)); float dust=step(.9985,hash(cell+f*.37));
    vec2 dd=fract(uv*vec2(48.,27.))-.5; c*=1.-dust*smoothstep(.25,.05,length(dd))*.8*A;
    float scratchOn=step(.82,hash(vec2(floor(f/6.),9.)));
    float sx=hash(vec2(floor(f/6.),4.)); c+=scratchOn*smoothstep(.0012,0.,abs(uv.x-sx))*.35*k*A;
    float leak=smoothstep(.75,0.,uv.x+.15*sin(TAU*uPhase+uv.y*2.))*(.5+.5*sin(TAU*uPhase*2.));
    c+=vec3(.55,.22,.05)*leak*.35*k*A;
    c*=mix(1.,vignette(uv,2.2),.85);
  } else if(uMode==5){ c=grade(c,vec3(.02,.0,.03),vec3(1.05,1.,.95),1.45); c.r=pow(c.r,.92); c.b*=.94; }
  else if(uMode==6){ float l=luma(c); c=vec3(l*1.07,l*.9,l*.68)+vec3(.04,.02,0.); c*=mix(1.,vignette(uv,1.8),.5); }
  else if(uMode==7){ float l=luma(c); l=smoothstep(.02,.98,l); c=vec3(l); }
  else if(uMode==8){ c=grade(c,vec3(.03,.01,0.),vec3(1.12,.98,.78),1.1); c+=vec3(.12,.06,0.)*smoothstep(.5,1.,luma(c)); }
  else if(uMode==9){ c=grade(c,vec3(.0,.02,.06),vec3(.86,.97,1.12),.85); }
  else if(uMode==10){ c=grade(c,vec3(.03,.0,0.),vec3(1.1,.97,.84),1.12); c*=mix(1.,vignette(uv,1.6),.6); }
  else if(uMode==11){ c=grade(c,vec3(.09,.07,.1),vec3(.95,.93,.88),.72); c.g+=.015; }
  else if(uMode==12){ vec3 b=vec3(0.); for(int i=0;i<8;i++){ float a=float(i)*.785; b+=img(uv+vec2(cos(a),sin(a))*6./uRes); }
    b/=8.; c=mix(c,max(c,b),.6); c=grade(c,vec3(.04,.03,.05),vec3(1.,.97,1.02),.9); }
  else if(uMode==13){ float l=luma(c); l=smoothstep(.12,.88,l); c=vec3(l)*mix(1.,vignette(uv,2.6),.9); }
  frag=vec4(clamp(mix(base,c,uMode==0?0.:A),0.,1.),1.);
}"""
    }
}
