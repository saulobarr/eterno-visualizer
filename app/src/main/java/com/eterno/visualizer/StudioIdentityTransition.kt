package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log

/**
 * Transition of logo and artist identity, in media time.
 * Renders actual two textures: every one of the 15 modes changes shape/UV/mask,
 * never a simple uniform alpha fade.
 */
internal class StudioIdentityTransition {
    private var program=0
    fun resetContext() { program=0 }

    fun draw(
        logoTexture:Int, nameTexture:Int, width:Int, height:Int,
        layer:LayerConfig, timeline:StudioTransitionClock.Frame,
        transition:StudioTransitionKind, mediaTimeMs:Long
    ): Boolean {
        if (logoTexture==0 || nameTexture==0 || width<=0 || height<=0) return false
        if (program==0) program=compile()
        if (program<=0) return false
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA,GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, logoTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, nameTexture)
        fun uniform(name:String)=GLES30.glGetUniformLocation(program,name)
        GLES30.glUniform1i(uniform("uLogo"),0)
        GLES30.glUniform1i(uniform("uName"),1)
        GLES30.glUniform1i(uniform("uMode"),transition.ordinal)
        GLES30.glUniform1i(uniform("uFromLogo"),if(timeline.fromLogo)1 else 0)
        GLES30.glUniform1f(uniform("uProgress"),timeline.progress)
        GLES30.glUniform1f(uniform("uTime"),mediaTimeMs.coerceAtLeast(0L)/1000f)
        GLES30.glUniform1f(uniform("uOpacity"),timeline.envelope*layer.opacity)
        GLES30.glUniform2f(uniform("uAspect"),width.toFloat(),height.toFloat())
        GLES30.glUniform2f(uniform("uOffset"),layer.x,layer.y)
        GLES30.glUniform1f(uniform("uScale"),layer.scale)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP,0,4)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glDisable(GLES30.GL_BLEND)
        return GLES30.glGetError()==GLES30.GL_NO_ERROR
    }

    private fun compile():Int {
        fun compileOne(type:Int,source:String):Int {
            val id=GLES30.glCreateShader(type)
            GLES30.glShaderSource(id,source)
            GLES30.glCompileShader(id)
            val result=IntArray(1)
            GLES30.glGetShaderiv(id,GLES30.GL_COMPILE_STATUS,result,0)
            if(result[0]!=0)return id
            Log.e("StudioIdentity","Shader: "+GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id)
            return 0
        }
        val vs=compileOne(GLES30.GL_VERTEX_SHADER,VERT)
        if(vs==0)return -1
        val fs=compileOne(GLES30.GL_FRAGMENT_SHADER,FRAG)
        if(fs==0){GLES30.glDeleteShader(vs);return -1}
        val id=GLES30.glCreateProgram()
        GLES30.glAttachShader(id,vs); GLES30.glAttachShader(id,fs)
        GLES30.glLinkProgram(id)
        GLES30.glDeleteShader(vs); GLES30.glDeleteShader(fs)
        val ok=IntArray(1)
        GLES30.glGetProgramiv(id,GLES30.GL_LINK_STATUS,ok,0)
        if(ok[0]!=0)return id
        Log.e("StudioIdentity","Link: "+GLES30.glGetProgramInfoLog(id))
        GLES30.glDeleteProgram(id)
        return -1
    }

    companion object {
        internal const val VERT="""#version 300 es
precision highp float;
out vec2 vUv;
void main(){
  vec2 p=vec2((gl_VertexID&1)==0?-1.0:1.0,gl_VertexID<2?-1.0:1.0);
  vUv=p*.5+.5;gl_Position=vec4(p,0.0,1.0);
}
"""
        internal const val FRAG="""#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;
uniform sampler2D uLogo,uName;
uniform int uMode,uFromLogo;
uniform float uProgress,uTime,uOpacity,uScale;
uniform vec2 uAspect,uOffset;
const float PI=3.1415926535;
float hash(vec2 x){return fract(sin(dot(x,vec2(127.1,311.7)))*43758.545312);}
vec2 rot(vec2 x,float r){float c=cos(r),s=sin(r);return vec2(c*x.x-s*x.y,s*x.x+c*x.y);}
float luma(vec3 c){return dot(c,vec3(.2126,.7152,.0722));}
void main(){
  vec2 centered=(vUv-.5)*uAspect/max(1.0,min(uAspect.x,uAspect.y));
  centered-=uOffset*.5;
  vec2 uv=vec2(centered.x/(.64*max(.2,uScale))+.5,
               .5-centered.y/(.32*max(.2,uScale)));
  if(uv.x<0.||uv.x>1.||uv.y<0.||uv.y>1.){
    fragColor=vec4(0.);return;
  }
  float p=clamp(uProgress,0.0,1.0);
  vec2 a=uv,b=uv;
  float f=uv.x;
  vec2 q=uv-.5;
  float radius=length(q);
  float n=hash(floor(uv*vec2(51.0,19.0)));
  if(uMode==0){ // GLITCH: bands jump horizontally and reveal in slices
    float line=floor(uv.y*21.0);
    float rnd=hash(vec2(line,floor(p*14.0)));
    a.x+=.20*(1.0-p)*(rnd-.5);
    b.x+=.09*(1.0-p)*sin(line*8.0);
    f=uv.y*.40+rnd*.55;
  }else if(uMode==1){ // ZOOM BLUR: lens zoom and radial reveal
    a=.5+q*(1.0+.85*p);
    b=.5+q*(.62+.38*p);
    f=radius*1.6;
  }else if(uMode==2){ // TWIRL
    a=.5+rot(q,(1.0-p)*PI*(1.0-radius));
    b=.5+rot(q,-p*PI*(1.0-radius));
    f=fract(atan(q.y,q.x)/(2.0*PI)+.5);
  }else if(uMode==3){ // LIQUIFY
    a.x+=sin(uv.y*27.0+uTime*2.0)*(1.0-p)*.13;
    b.y+=sin(uv.x*18.0-uTime)*p*.07;
    f=uv.y+.16*sin(uv.x*17.0);
  }else if(uMode==4){ // PIXELATE
    float cell=floor(7.0+44.0*(1.0-abs(.5-p)*2.0));
    a=(floor(a*cell)+.5)/cell;
    b=(floor(b*cell)+.5)/cell;
    f=uv.x+hash(floor(uv*cell))*.23;
  }else if(uMode==5){ // MASK WIPE
    f=uv.x*.63+uv.y*.37;
    a.x+=(1.0-p)*.08;
    b.x-=(1.0-p)*.08;
  }else if(uMode==6){ // NOISE DISSOLVE
    f=hash(floor(uv*130.0));
    a+=vec2(n-.5)*.04;
    b-=vec2(n-.5)*.04;
  }else if(uMode==7){ // PARTICLE REFORM
    vec2 cell=floor(uv*38.0);
    float h=hash(cell);
    a+=vec2(sin(h*6.28),cos(h*6.28))*.28*p;
    b-=vec2(cos(h*6.28),sin(h*6.28))*.28*(1.0-p);
    f=clamp(radius*.4+h*.6,0.0,1.0);
  }else if(uMode==8){ // MIRROR
    a.x=abs(a.x-.5)*2.0;
    b.x=1.0-abs(b.x-.5)*2.0;
    f=uv.x;
  }else if(uMode==9){ // KALEIDOSCOPE
    float angle=abs(mod(atan(q.y,q.x),PI*.5)-PI*.25);
    a=.5+vec2(cos(angle),sin(angle))*radius;
    b=.5+rot(q,p*PI);
    f=fract(angle*2.0);
  }else if(uMode==10){ // RIPPLE
    a+=normalize(q+vec2(.0001))*sin(radius*35.0-p*12.0)*.04*(1.0-p);
    b+=normalize(q+vec2(.0001))*sin(radius*31.0+p*8.0)*.03*p;
    f=radius*1.5+.10*sin(radius*34.0);
  }else if(uMode==11){ // FLIP 3D
    a.x=.5+q.x/max(.15,abs(cos(p*PI*.5)));
    b.x=.5+q.x/max(.15,abs(sin(p*PI*.5)));
    f=uv.x*.65+uv.y*.35;
  }else if(uMode==12){ // LUMA WIPE
    vec4 src=texture(uLogo,uv);
    f=luma(src.rgb)*.7+uv.x*.3;
    b.x+=.03*sin(uv.y*31.0);
  }else if(uMode==13){ // LIGHT LEAK
    float leak=sin(uv.y*13.0+uv.x*6.0+p*PI);
    f=uv.x*.62+uv.y*.38+leak*.16;
    b+=vec2(.02,-.02)*sin(p*PI);
  }else if(uMode==14){ // RGB DISTORT
    float shift=sin(uv.y*32.0+uTime*2.0)*.14*(1.0-p);
    a.x+=shift;
    b.x-=shift;
    f=uv.x*.5+hash(floor(uv*32.0))*.5;
  }
  vec4 logo=texture(uLogo,clamp(a,vec2(.001),vec2(.999)));
  vec4 name=texture(uName,clamp(b,vec2(.001),vec2(.999)));
  if(uMode==14){
    logo.r=texture(uLogo,clamp(a+vec2(.015*(1.0-p),0.0),vec2(0.0),vec2(1.0))).r;
    logo.b=texture(uLogo,clamp(a-vec2(.015*(1.0-p),0.0),vec2(0.0),vec2(1.0))).b;
  }
  vec4 fromColor=uFromLogo==1?logo:name;
  vec4 toColor=uFromLogo==1?name:logo;
  float mask=1.0-smoothstep(p-.045,p+.045,f);
  if(p<=.0001)mask=0.0;
  if(p>=.9999)mask=1.0;
  vec4 rgba=mix(fromColor,toColor,mask);
  fragColor=vec4(rgba.rgb,rgba.a*uOpacity);
}
"""
    }
}
