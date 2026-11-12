package com.eterno.visualizer

/**
 * Crimson Flow v2: independent GLES3 reconstruction from the supplied reference.
 *
 * The target is layered fluid ribbons and reactive FFT edges, not rectangles or
 * pre-rendered textures. The original proprietary Avee scenes/assets are NOT used.
 * All animation derives from PCM media-time + explicit settings: preview, seek
 * and offline MP4 take the exact same shader path.
 */
internal object CrimsonAveeShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uBands;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uTime;
uniform float uBass;
uniform float uSub;
uniform float uMid;
uniform float uHigh;
uniform float uKick;
uniform float uKickAge;
uniform float uFluid;
uniform float uGlow;
uniform float uThickness;
uniform float uRingOpacity;
uniform float uLayerOpacity;
uniform float uRingLevel;
uniform float uBarsLevel;
uniform float uBarsWidth;
uniform float uRibbonsLevel;
uniform float uParticlesLevel;
uniform float uAtmosphereLevel;
uniform float uRippleLevel;
uniform float uDetail;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;

float hash21(vec2 p) {
    p = fract(p*vec2(123.34,456.21));
    p += dot(p,p+34.45);
    return fract(p.x*p.y);
}
float ink(float d, float width) {
    float z = d/max(width,.0005);
    return exp(-z*z);
}
float bands(float at) {
    return texture(uBands,vec2(clamp(at,0.0,1.0),.5)).r;
}
float softNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f=f*f*(3.0-2.0*f);
    return mix(mix(hash21(i),hash21(i+vec2(1,0)),f.x),
               mix(hash21(i+vec2(0,1)),hash21(i+vec2(1,1)),f.x),f.y);
}

void main() {
    // Aspect-preserving center. Art coordinate x is about -0.5625..0.5625 at 9:16.
    float aspect = uAspect.x/max(uAspect.y,1.0);
    vec2 screen = (vUv-.5)*2.0;
    screen.x *= aspect;
    vec2 p = screen-vec2(uOffset.x*aspect,uOffset.y);
    p /= max(uScale,.25);
    float r=length(p);
    float a=atan(p.y,p.x);
    float t=uTime;
    float phase=(a+3.14159265359)/6.28318530718;
    float band=bands(1.0-abs(2.0*phase-1.0));
    float widthFactor=mix(.65,1.65,clamp(uThickness,0.0,1.0));

    // Main black disc and MULTIPLE organic spectral boundaries.
    float contour = band*(.025+.024*uFluid) + .022*uBass + .033*uKick;
    contour += .007*uFluid*sin(a*7.0+t*.65)
             + .005*uFluid*sin(a*13.0-t*.34);
    float ringR=.326+contour;
    float ringD=abs(r-ringR);
    float contourMain=ink(ringD,.0045*widthFactor)
                     *(.85+.9*band+.53*uKick);
    float contourInner=ink(r-(ringR-.014),.003*widthFactor)*.47;
    float contourEcho=ink(r-(ringR+.019),.009*widthFactor)*.22;
    float contourGlow=exp(-ringD*(12.0-4.0*uGlow))
                     *(.11+.20*uGlow+.10*uKick);
    float disc=1.0-smoothstep(ringR-.02,ringR+.035,r);
    float outside=1.0-disc;

    // Two OUTER spectrum streams, winding into the canvas like wide silk ribbons.
    // Both are 64-band-driven but differ in direction and shape.
    float x=abs(p.x), y=p.y;
    float side = p.x<0.0?-1.0:1.0;
    float freq=clamp(.06+abs(y)*.82+.15*sin(y*2.4),0.0,1.0);
    float sideFFT=bands(freq);
    float swell=(.52*sideFFT+.47*uBass+.65*uKick);
    float bend = .11*sin(y*5.4+side*t*.96)
               + .064*sin(y*12.0-side*t*.61)
               + .033*sin(y*21.0+side*t*.31);
    float streamX=.405+bend+(.035+.060*uFluid)*swell
                 *sin(y*4.2+t*.8+side);
    float flutter=sin(y*18.0+side*t*1.15) *(.012+.019*sideFFT);
    streamX+=flutter;

    // The near-white luminous edge is the actual bar, the wide shape behind
    // it is a blurred ribbon. They grow and shrink independently with PCM/kicks.
    float strokeWidth=(.006+.014*sideFFT+.010*uKick)*uBarsWidth;
    float strand=ink(x-streamX,strokeWidth)*(.62+1.6*sideFFT+.75*uKick);
    float coreBar=ink(x-streamX+.013*sin(y*31.0-t*.4),
                      strokeWidth*.53)*(.5+sideFFT);
    float ghost=ink(x-(streamX+.022*side),strokeWidth*1.8)*.26;
    float broadWidth=(.045+.038*sideFFT+.035*uKick)*uBarsWidth;
    float ribbon=ink(x-(streamX-.032*side),broadWidth)
                  *(.20+.48*swell);
    float layeredRibbons=ink(x-(streamX-.079*side+
                        .029*sin(y*8.1+side*t*.7)),broadWidth*.85)*.21;
    float halo=ink(x-streamX,broadWidth*2.3)*(.10+.17*uGlow);
    float sideEnvelope=(1.0-smoothstep(.64,.93,abs(y)))
                      *smoothstep(.06,.16,abs(p.x));
    float sideBars=(strand+coreBar+ghost)*sideEnvelope*outside*uBarsLevel;
    float sideSilk=(ribbon+layeredRibbons+halo)*sideEnvelope*
                    outside*uRibbonsLevel;

    // Distinctive two mirrored upper curls wrapping around the circular ring.
    float roof=.40+.18*exp(-pow((x-.27)/.16,2.0))
                -.06*exp(-pow(x/.12,2.0));
    float roofD=p.y-roof;
    float topWindow=smoothstep(.29,.41,p.y)*
                    (1.0-smoothstep(.44,.54,x));
    float upperCurls=(ink(roofD,.009*widthFactor)
                    + ink(roofD-.023,.012*widthFactor)*.36)
                    *topWindow*(.58+.44*uKick+.20*band);
    float upperGlow=ink(roofD,.041)*.16*topWindow*uGlow;

    // Kicks illuminate expanding outlines without a stateful frame feedback.
    float shock=0.0;
    if (uKickAge>=0.0 && uKickAge<.85) {
        float shockR=ringR+uKickAge*.39;
        shock=ink(r-shockR,.013)*exp(-uKickAge*5.5)*uRippleLevel*.38;
    }

    // Dense but cheap ambient motion: two interpolated noise scales, broken
    // diagonal light shards, and a radial void to keep center logos clear.
    float smoke1=softNoise(p*vec2(12.0,8.0)+vec2(t*.13,-t*.12));
    float smoke2=softNoise(p*vec2(23.0,16.0)+vec2(-t*.21,t*.19));
    float rayAngle=a+.08*sin(t*.15);
    float deepRays=pow(max(0.0,sin(rayAngle*23.0+t*.27)),12.0);
    float haze=(.022+.063*smoke1+.031*smoke2)
             *(.45+.55*smoothstep(.1,.65,r)) *uAtmosphereLevel;
    float radialFog=exp(-pow((r-.49)*2.1,2.0))*.12*uAtmosphereLevel;

    // Stable hash seeds and time-scrolled grid keep the 9:16 frame lively,
    // while remaining precisely reproducible during offline exports and seeks.
    vec2 flow=(screen+vec2(t*.028,-t*.12))*vec2(46.0,62.0);
    vec2 cell=floor(flow);
    vec2 local=fract(flow)-.5;
    float chance=hash21(cell);
    float shards=step(.975,chance)*
                 ink(local.x-local.y*.57,.045)*
                 (1.0-smoothstep(.08,.46,abs(local.y)))*
                 (.22+.5*uHigh);
    vec2 glints=floor((screen+vec2(t*.015,t*.024))*vec2(80.0,115.0));
    float points=step(.992,hash21(glints))*
                 (.14+.27*uHigh);
    float textureEnergy=(shards+points+deepRays*.12)*outside*uParticlesLevel*uDetail;

    // Nearly black branding well, same tint family throughout the whole
    // visual: backdrop, ring, curls, bars, trails, particles and reflections.
    vec3 base=vec3(.0014,.0014,.0030);
    vec3 col=base+uColor2*(haze+radialFog)*uLayerOpacity;
    col+=uColor2*smoke1*.010*uAtmosphereLevel;
    col+=uColor1*(sideSilk+.27*upperGlow+textureEnergy*.65)*
         uLayerOpacity*uRingOpacity;
    col+=uColor0*(sideBars*.55+upperCurls*.68+
                  contourInner*uRingLevel*.22)*
         uLayerOpacity*uRingOpacity;
    col+=uColor1*((contourMain+contourEcho+contourGlow)*uRingLevel+
                  shock)*uLayerOpacity*uRingOpacity;
    col+=uColor0*sideBars*.14*uLayerOpacity*uRingOpacity;

    // Black aperture keeps images legible instead of coloring the whole disc.
    col *= 1.0-.90*disc;
    col += (uColor1*contourMain+uColor0*contourInner*.2)
           *uRingLevel*uRingOpacity*uLayerOpacity;
    col=1.0-exp(-max(col,vec3(0.0)));
    float grain=(hash21(floor(vUv*uAspect))-.5)/255.0;
    frag=vec4(clamp(col+grain,0.0,1.0),1.0);
}
"""
}
