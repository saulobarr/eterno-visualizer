package com.eterno.visualizer

/**
 * Original GLES 3.0 reconstruction of the supplied Avee-style scene.
 * Shares Aura's PCM FFT, kick timing and target pipeline; it does not load an
 * Avee executable, shader or pre-rendered animation.
 *
 * Rendered in a single stateless pass for identical media-time preview/export.
 * Text, imported logo and timecode are independent GLES overlay passes.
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
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;

float h21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 34.45);
    return fract(p.x * p.y);
}
float line(float d, float w) {
    return exp(-pow(d / max(w, 0.001), 2.0));
}
void main() {
    // Unit scene centered on a 9:16 canvas. Independent scale/position controls.
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    p -= vec2(uOffset.x * aspect, uOffset.y);
    p /= max(uScale, 0.25);
    float r = length(p);
    float a = atan(p.y, p.x);
    float phase = (a + 3.14159265359) / 6.28318530718;
    float b = texture(uBands, vec2(clamp(1.0 - abs(2.0 * phase - 1.0), 0.0, 1.0), .5)).r;
    float th = mix(.65, 1.7, clamp(uThickness, 0.0, 1.0));

    // Central circular waveform remains dark inside for user branding.
    float wobble = sin(a*7.0 + uTime*.72) * .006 * uFluid
       + sin(a*13.0-uTime*.27) * .004 * uFluid;
    float ringR = .328 + .028*b + .032*uBass + .029*uKick + wobble;
    float dRing = abs(r-ringR);
    float edge = line(dRing, .0037*th) * (.75 + b*.8 + uKick*.65);
    float rim = line(dRing-.014, .008*th)*.35;
    float ringGlow = exp(-dRing * (15.0 - 4.0*uGlow)) * (.16 + .26*uGlow);

    // Two sweeping high-frequency bars outside the ring: FFT driven, not
    // a pair of decorative rectangles. The bands deform on confirmed kicks.
    float y = p.y;
    float freq = clamp(.16 + abs(y)*1.13, 0.0, 1.0);
    float sideFft = texture(uBands, vec2(freq, .5)).r;
    float sway = sin(y * 9.0 + uTime*1.35) * .035
               + sin(y * 16.0 - uTime*.83)*.012;
    float barX = .445 + sway + sideFft*(.018 + uFluid*.044) + uKick*.028;
    float barD = abs(abs(p.x)-barX);
    float barEnvelope = 1.0-smoothstep(.55,.78,abs(y));
    float outerBar = (line(barD,.010*th)*(.75 + sideFft + .7*uKick)
                    + line(barD,.044 + sideFft*.04)*(.17 + .23*uGlow))
                     * barEnvelope;
    // Wide liquid trail winds around the bars but never covers the logo.
    float ribbonX = barX + .035*sin(12.0*y+uTime*.52);
    float outerRibbon = line(abs(p.x)-ribbonX, .031+uFluid*.016)
                      * .19 * barEnvelope;

    // Twin filaments above the circle evoke the curved Avee reference.
    float archY = .38 + .20 * exp(-pow((abs(p.x)-.255)/.17,2.0));
    float arches = line(p.y-archY, .009*th) *
                  (1.0-smoothstep(.46,.54,abs(p.x))) *
                  smoothstep(.30,.40,p.y);
    arches *= .42 + .43*uKick + .30*b;
    float archGlow = line(p.y-archY,.035)*.15 *
                  (1.0-smoothstep(.46,.54,abs(p.x)));

    // Fine particles and streaks, deterministically keyed by media time.
    vec2 flow = vec2(vUv.x*1.8+vUv.y*.45,
                     vUv.y*1.4 - uTime*.065);
    vec2 grid = floor(flow*vec2(55.0,72.0));
    float seed = h21(grid);
    float slash = line(fract(flow.y*72.0+flow.x*40.0)-.5, .055);
    float sparks = step(.987,seed) * slash *
                   (.10+.16*uHigh) * smoothstep(.10,.38,r);

    float shock = 0.0;
    if (uKickAge >= 0.0 && uKickAge < .8) {
        float shockR = ringR + uKickAge*.37;
        shock = line(r-shockR,.012) * exp(-uKickAge*5.1)*.30;
    }

    vec3 black = vec3(.0025,.001,.003);
    vec3 smoke = uColor2 * exp(-r*r*2.8) * (.020+.04*uBass);
    vec3 col = black + smoke * uLayerOpacity;
    // Interior is kept essentially black to make uploaded logos legible.
    col += uColor1 * (edge+rim+ringGlow+outerBar+outerRibbon+
                     arches+archGlow+shock) * uRingOpacity * uLayerOpacity;
    col += uColor0 * (edge*.28+arches*.33) * uRingOpacity * uLayerOpacity;
    col += uColor1 * sparks * uLayerOpacity;
    col = 1.0-exp(-max(col,vec3(0.0)));
    float grain = (h21(floor(vUv * uAspect))- .5) / 255.0;
    frag = vec4(clamp(col + grain, 0.0, 1.0),1.0);
}
"""
}
