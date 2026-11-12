package com.eterno.visualizer

/**
 * Exact-reference-targeted visual design, built independently from the Crimson
 * shader. Layout is based on scene.json v10 of Template_Aveeplayer.viz:
 *   - Composition #7: SIX Bars / Line / ShapePath Circle at scale .37
 *   - Composition #10: logo + profile image + {TimeCurrent}
 *   - Compositions #5/#6/#9/#11/#13/#14: media images, particles and bloom
 *   - User's four transparent wave artworks, sampled in AveeVizWaveMap.
 *
 * Uses Aura's canonical PCM/BeatSync timeline, but NOT Aura's ring shader.
 * This one-pass scene is ready for both real-time and offline EGL pipelines.
 */
internal object VizReferenceShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;
uniform sampler2D uWaveArt;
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
uniform float uGlow;
uniform float uFluid;
uniform float uThickness;
uniform float uRingOpacity;
uniform float uLayerOpacity;
uniform float uRingLevel;
uniform float uSourceRingCount;
uniform float uSourceRingScale;
uniform float uBarsLevel;
uniform float uBarsWidth;
uniform float uRibbonsLevel;
uniform float uParticlesLevel;
uniform float uAtmosphereLevel;
uniform float uRippleLevel;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;

float hash(vec2 p) {
    p=fract(p*vec2(127.12,311.63));
    p+=dot(p,p+43.4);
    return fract(p.x*p.y);
}
float gaussian(float d, float w) { float q=d/max(w,.0006); return exp(-q*q); }
float spectrum(float u) { return texture(uBands,vec2(clamp(u,0.,1.),.5)).r; }
float wave(float u, float row) { return texture(uWaveArt,vec2(clamp(u,0.,1.),(row+.5)/4.)).r; }
float n2(vec2 p) {
    vec2 i=floor(p),f=fract(p);f=f*f*(3.-2.*f);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
void main(){
    float ar=uAspect.x/max(1.,uAspect.y);
    vec2 p=(vUv-.5)*2.;
    p.x*=ar;
    // User controls apply to ring and bars together, reference ratio is 9:16.
    p=(p-vec2(uOffset.x*ar,uOffset.y))/max(uScale,.30);
    float r=length(p);
    float ang=atan(p.y,p.x);
    float phase=(ang+3.14159265359)/6.28318530718;
    float band=spectrum(clamp(1.-abs(2.*phase-1.),0.,1.));
    float low=spectrum(.09), high=spectrum(.76);
    float time=uTime;

    // The supplied project has SIX superimposed circle/line Bars in Composition 7.
    // Its normalized scale is .37, but pixels are matched visually to the reference:
    // smaller disc than Crimson/Aura, no central glowing spherical mass.
    float base=.238*clamp(uSourceRingScale,.25,4.);
    float deform=(.011+.022*uFluid)*band + .016*uBass + .024*uKick;
    deform+=.0048*sin(ang*9.+time*.64)*uFluid
           +.0036*cos(ang*15.-time*.38)*uFluid;
    float contourR=base+deform;
    float strokeW=(.0020+.0033*uThickness);
    float rings=0.,shine=0.;
    // Ring count and scale come from the imported composition graph.
    for(int i=0;i<16;i++){
        if(float(i)>=uSourceRingCount) continue;
        float f=float(i)-(uSourceRingCount-1.)*.5;
        float edge=contourR+f*(.0032+.002*band);
        float d=abs(r-edge);
        float ringOne=gaussian(d,strokeW*(i==2||i==3 ? 1.4 : .80));
        float envelope=(.31+.35*band+.30*uKick);
        rings+=ringOne*envelope*(i==2||i==3 ? .45 : .12);
        shine+=exp(-d*21.)*.025;
    }
    rings = rings * uRingLevel + shine*uGlow*.55*uRingLevel;

    // Actual VIZ supplied wave artwork forms two large upper curl shapes.
    float u=(p.x+.53)/1.06;
    float w0=wave(u,0.);
    float w1=wave(u,1.);
    float topCurve=.40 + (.52-w0)*.50
                  + .012*sin(time*.73 + p.x*5.2)
                  + .035*uKick*sin(p.x*8.+time);
    float topCurve2=.415 + (.51-w1)*.36
                   - .016*sin(time*.58+p.x*7.);
    float topMask=smoothstep(.07,.17,u)*(1.-smoothstep(.89,.99,u));
    float curlDistance=abs(p.y-topCurve);
    float curls=gaussian(curlDistance,.0048)*
                (.72+.25*band+.75*uKick)*topMask;
    curls+=gaussian(p.y-topCurve2,.006)*.55*topMask;
    float curlGlow=gaussian(curlDistance,.036)*(.25+.35*uGlow)*topMask;

    // Actual VIZ waves #6 and #7 are the lateral paths. They are NOT straight
    // rectangular bars: paths swell/bend and shift based on FFT/kick.
    float sampleY=clamp((p.y+1.)*.5,0.,1.);
    float waveLeft=wave(sampleY,2.);
    float waveRight=wave(sampleY,3.);
    float centerL=-.385 + (waveLeft-.5)*.26
                + .025*sin(time*.91+p.y*6.);
    float centerR= .385 - (waveRight-.5)*.30
                - .029*cos(time*.77-p.y*4.);
    float musicL=spectrum(clamp(.06+abs(p.y)*.58,0.,1.));
    float musicR=spectrum(clamp(.21+abs(p.y)*.53,0.,1.));
    centerL+=(.019+.035*uFluid)*musicL*sin(p.y*13.+time*.46);
    centerR-=(.022+.034*uFluid)*musicR*cos(p.y*10.-time*.54);
    float dL=abs(p.x-centerL), dR=abs(p.x-centerR);
    float activityL=(.55+1.40*musicL+.80*uKick);
    float activityR=(.55+1.40*musicR+.80*uKick);
    float baseW=.006*uBarsWidth;
    float streamEdge=gaussian(dL,baseW+.010*musicL)*activityL
                    +gaussian(dR,baseW+.010*musicR)*activityR;
    float streamHigh=gaussian(dL-.006,.0031*uBarsWidth)*activityL*.7
                    +gaussian(dR-.006,.0031*uBarsWidth)*activityR*.7;
    float bars=(streamEdge*.78+streamHigh)*uBarsLevel;
    float silk=gaussian(dL,.035+.033*musicL)*(.42+.40*uBass+.35*uKick)
              +gaussian(dR,.037+.029*musicR)*(.42+.40*uBass+.35*uKick);
    silk+=gaussian(dL-.05*sin(p.y*12.+time*.63),.082)*.28;
    silk+=gaussian(dR+.05*cos(p.y*11.-time*.61),.082)*.28;
    silk*=uRibbonsLevel;

    // Source Avee compositing uses Screen/Add and several blur/motion passes.
    // Here colored bloom gradients and animated diagonal scratches rebuild depth
    // without copying proprietary shaders. Texturing is confined near the sides.
    float tnoise=n2(p*vec2(8.,10.)+vec2(time*.2,-time*.12));
    float tnoise2=n2(p*vec2(19.,26.)+vec2(-time*.33,time*.1));
    float voidMask=smoothstep(.18,.38,r);
    float rays=pow(abs(sin(ang*27.+time*.33)),18.)
             * smoothstep(.15,.55,r);
    vec2 scatter=(p+vec2(time*.034,-time*.11))*vec2(53.,84.);
    vec2 cell=floor(scatter),f=fract(scatter)-.5;
    float spark=step(.984,hash(cell))
              *gaussian(f.x*.60+f.y,.036)*(.4+.9*uHigh)
              *(1.-smoothstep(.12,.46,abs(f.y)));
    float tiny=step(.994,hash(floor((p+vec2(time*.04,0.))*vec2(100.,130.))))
              *(.2+.3*high);
    float dust=(spark+tiny+rays*.16)*voidMask*uParticlesLevel;

    float age=uKickAge;
    float echo=0.;
    if(age>=0.&&age<.8) {
        echo=gaussian(r-(contourR+.30*age),.008)
            *exp(-age*5.5)*(.20+.25*uKick)*uRippleLevel;
    }

    // Deep black reference background (not Aura's lilac radial illumination).
    float rimGlow=exp(-pow((r-.30)/.18,2.0))*.016;
    vec3 backdrop=vec3(.0013,.0010,.0019);
    vec3 ambience=uColor2*(.025*tnoise+.033*tnoise2+
                           .034*rays+.014*rimGlow)*uAtmosphereLevel*voidMask;
    vec3 col=backdrop+ambience*uLayerOpacity;
    col+=uColor1*(silk*.72+curlGlow*.64+dust*.44)*uRingOpacity*uLayerOpacity;
    col+=uColor2*(silk*.24+curlGlow*.15)*uRingOpacity*uLayerOpacity;
    col+=uColor0*(bars*.45+curls*.35)*uRingOpacity*uLayerOpacity;
    col+=uColor1*(bars*.64+curls*.80+rings+echo)*uRingOpacity*uLayerOpacity;

    // Black logo aperture; keep the six ring lines unmasked at its outer edge.
    float core=1.-smoothstep(contourR-.026,contourR+.012,r);
    col*=1.-core*.98;
    col+=uColor1*rings*.78*uRingOpacity*uLayerOpacity;
    col=1.-exp(-max(col,vec3(0.)));
    float dith=(hash(floor(vUv*uAspect))-.5)/255.;
    frag=vec4(clamp(col+dith,0.,1.),1.);
}
"""
}
