package com.eterno.visualizer

/**
 * Eterno Cyber Reactor — native 60 FPS GPU spectrum built on the 4-pass
 * pipeline (MASK -> GLOW -> ATMOS -> COMPOSE + Sparks + POST):
 *
 * - Dual counter-rotating radial spectrum rings (inner bass ring clockwise,
 *   outer high-detail ring counter-clockwise) with orbital energy arcs.
 * - 3D reactive wireframe/Fresnel sphere core inside the disc.
 * - Volumetric radial rays on kicks and deterministic drop collapse.
 *
 * Every motion is a pure function of media time (`uMediaSec`) and analyzed
 * audio (`uBands`, `uKick`, `uKickAge`, `uDrop`), guaranteeing Preview = MP4.
 */
internal object CyberReactorShader {
    private const val COMMON = """
const float PI = 3.14159265359;
uint hashU(uvec2 v) {
    v = v * 1664525u + 1013904223u;
    v.x += v.y * 1664525u;
    v.y += v.x * 1664525u;
    v ^= v >> 16u;
    v.x += v.y * 1664525u;
    v.y += v.x * 1664525u;
    v ^= v >> 16u;
    return v.x ^ v.y;
}
float hash21(vec2 p) {
    return float(hashU(uvec2(ivec2(floor(p)) + 32768))) * (1.0 / 4294967295.0);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec2(17.1, 9.2);
        a *= 0.5;
    }
    return v;
}
"""

    const val MASK = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uLowHist;
uniform float uHasLow;
uniform sampler2D uBands;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uEarLevel;
uniform float uBeat;
uniform float uKick;
uniform float uKickAge;
uniform float uIntensity;
uniform float uMediaSec;
uniform float uThickness;
uniform float uEarMode;
uniform vec4 uEarA[4];
uniform vec2 uEarB[4];
uniform float uShape;
uniform float uPeak;
uniform float uDrop;

""" + COMMON + """
float sampleBand(float u) {
    return clamp(texture(uBands, vec2(clamp(u, 0.0, 1.0), 0.5)).r, 0.0, 1.0);
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    vec2 c = vec2(uOffset.x * aspect, uOffset.y);
    vec2 d = p - c;
    float r = length(d);
    float px = max(2.0 / max(uAspect.y, 1.0), 0.0025);

    float R = min(aspect, 1.0) * 0.28 * uScale;
    R *= (1.0 - 0.14 * uDrop);
    float beatScale = 1.0 + 0.06 * uKick + 0.03 * uBeat;
    float rCore = R * 0.72 * beatScale;

    // 1. 3D rotating reactor core (longitude / latitude wireframe + Fresnel shell).
    float coreMask = smoothstep(rCore + px, rCore - px, r);
    float coreGrid = 0.0;
    if (r < rCore + px) {
        vec2 n = d / max(rCore, 1e-4);
        float z = sqrt(max(0.0, 1.0 - dot(n, n)));
        float yaw = uMediaSec * 0.65;
        float pitch = 0.38 * sin(uMediaSec * 0.41);
        float cy = cos(yaw), sy = sin(yaw);
        float cp = cos(pitch), sp = sin(pitch);
        vec3 v = vec3(n.x, n.y, z);
        v = vec3(v.x * cy + v.z * sy, v.y, -v.x * sy + v.z * cy);
        v = vec3(v.x, v.y * cp - v.z * sp, v.y * sp + v.z * cp);
        float lon = abs(fract(atan(v.z, v.x) / (2.0 * PI) * 8.0) - 0.5);
        float lat = abs(fract(asin(clamp(v.y, -1.0, 1.0)) / PI * 6.0) - 0.5);
        float wire = max(smoothstep(0.08, 0.02, lon), smoothstep(0.08, 0.02, lat));
        float fresnel = pow(1.0 - z, 2.2);
        coreGrid = (wire * 0.55 + fresnel * 0.85) * coreMask;
    }

    // 2. Dual counter-rotating spectrum rings.
    float ang = atan(d.y, d.x);
    float thick = clamp(uThickness, 0.35, 2.2);

    // Inner ring (bass, clockwise).
    float aIn = mod(ang - uMediaSec * 0.42 + 2.0 * PI, 2.0 * PI);
    float mirIn = abs(aIn / PI - 1.0); // 0..1 mirrored
    float idxIn = floor(mirIn * 24.0);
    float fracIn = abs(fract(mirIn * 24.0) - 0.5) * 2.0;
    float eIn = sampleBand((idxIn + 0.5) / 64.0 * 0.45);
    eIn = pow(eIn, 0.85) * (0.65 + 0.55 * uKick);
    float rIn0 = R * 0.84;
    float rIn1 = rIn0 + (0.04 + 0.24 * eIn) * R * 1.4;
    float barInW = clamp(0.42 * thick, 0.18, 0.85);
    float barIn = smoothstep(barInW + 0.08, barInW - 0.08, fracIn)
                * smoothstep(rIn0 - px, rIn0 + px, r)
                * smoothstep(rIn1 + px, rIn1 - px, r);
    float tipIn = smoothstep(px * 3.0, 0.0, abs(r - rIn1))
                * smoothstep(barInW + 0.08, barInW - 0.08, fracIn);

    // Outer ring (mids/highs, counter-clockwise).
    float aOut = mod(ang + uMediaSec * 0.28 + 2.0 * PI, 2.0 * PI);
    float mirOut = abs(aOut / PI - 1.0);
    float idxOut = floor(mirOut * 32.0);
    float fracOut = abs(fract(mirOut * 32.0) - 0.5) * 2.0;
    float eOut = sampleBand(0.18 + (idxOut + 0.5) / 32.0 * 0.72);
    eOut = pow(eOut, 0.80) * (0.70 + 0.45 * uIntensity);
    float rOut0 = R * 1.18;
    float rOut1 = rOut0 + (0.05 + 0.34 * eOut) * R * 1.6;
    float barOutW = clamp(0.36 * thick, 0.16, 0.80);
    float barOut = smoothstep(barOutW + 0.08, barOutW - 0.08, fracOut)
                 * smoothstep(rOut0 - px, rOut0 + px, r)
                 * smoothstep(rOut1 + px, rOut1 - px, r);
    float tipOut = smoothstep(px * 3.5, 0.0, abs(r - rOut1))
                 * smoothstep(barOutW + 0.08, barOutW - 0.08, fracOut);

    // Orbital segmented energy arc between inner & outer rings.
    float arcR = R * 1.06;
    float arcSeg = step(0.32, fract(ang / (2.0 * PI) * 6.0 + uMediaSec * 0.18));
    float arc = smoothstep(px * 2.2, 0.0, abs(r - arcR)) * arcSeg * (0.45 + 0.55 * uBeat);

    // 3. Volumetric radial kick rays & shockwave ring.
    float shockR = R * (0.9 + 1.9 * clamp(uKickAge * 2.4, 0.0, 1.0));
    float shock = smoothstep(px * 6.0, 0.0, abs(r - shockR))
                * exp(-uKickAge * 5.0) * (0.4 + 0.8 * uKick);
    float rayAngle = pow(max(0.0, cos(ang * 8.0 - uMediaSec * 0.5)), 8.0);
    float rays = rayAngle * smoothstep(rCore, R * 2.8, r) * exp(-r * 1.1)
               * (0.25 * uKick + 0.55 * uDrop);

    float silhouette = clamp(coreMask * 0.85 + arc * 0.65, 0.0, 1.0);
    float barLight = clamp(barIn * 0.85 + barOut + tipIn * 0.6 + tipOut * 0.7 + coreGrid * 0.5, 0.0, 1.0);
    float shockRays = clamp(shock + rays, 0.0, 1.0);
    float energy = clamp(max(eIn * barIn, eOut * barOut) + coreGrid * 0.4 + uDrop * 0.35, 0.0, 1.0);

    frag = vec4(silhouette, barLight, shockRays, energy);
}
"""

    const val COMPOSE = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uMask;
uniform sampler2D uGlow;
uniform sampler2D uGlowWide;
uniform sampler2D uAtmos;
uniform sampler2D uBg;
uniform sampler2D uLogoA;
uniform sampler2D uLogoB;
uniform float uHasAtmos;
uniform float uHasBg;
uniform float uBgMirror;
uniform float uHasLogoA;
uniform float uHasLogoB;
uniform float uLogoBIsText;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform vec2 uMaskPixel;
uniform float uScale;
uniform float uThickness;
uniform float uTime;
uniform float uMediaSec;
uniform float uLogoPeriod;
uniform float uBeat;
uniform float uIntensity;
uniform float uKick;
uniform float uKickAge;
uniform float uRainPhase;
uniform float uWindPhase;
uniform float uRainLevel;
uniform float uSmokeLevel;
uniform float uLogoScale;
uniform float uLogoScaleB;
uniform float uImpact;
uniform float uMotion;
uniform float uLayerOpacity;
uniform float uSpectrumOpacity;
uniform float uFloor;
uniform float uAccent;
uniform float uHue;
uniform vec3 uAccentColor;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;
uniform float uFlash;
uniform float uMirror;
uniform float uScan;
uniform float uSweep;
uniform vec3 uSweepColor;

""" + COMMON + """
vec3 paletteAt(float t) {
    t = clamp(t, 0.0, 1.0);
    return t < 0.5 ? mix(uColor2, uColor1, t * 2.0) : mix(uColor1, uColor0, (t - 0.5) * 2.0);
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    vec2 c = vec2(uOffset.x * aspect, uOffset.y);
    vec2 d = screen - c;
    float r = length(d);
    float R = min(aspect, 1.0) * 0.28 * uScale;

    vec2 bgUv = vUv;
    if (uMirror > 0.001) {
        vec2 mPos = screen - c;
        float ma = atan(mPos.y, mPos.x) + uMediaSec * 0.06;
        float wedge = PI / 3.0;
        float k = mod(ma, wedge);
        if (k > wedge * 0.5) k = wedge - k;
        vec2 folded = vec2(cos(k), sin(k)) * length(mPos) + c;
        folded.x /= aspect;
        bgUv = mix(vUv, clamp(folded * 0.5 + 0.5, 0.0, 1.0), uMirror);
    }

    vec3 bgCol = vec3(0.015, 0.020, 0.035);
    if (uHasAtmos > 0.5) {
        vec2 at = texture(uAtmos, bgUv).rg;
        bgCol += paletteAt(0.25) * at.r * 0.75 + uAccentColor * at.g * 0.22 * uSmokeLevel;
    }
    bgCol *= uLayerOpacity;

    vec4 m = texture(uMask, vUv);
    vec4 g = texture(uGlow, vUv);
    vec4 gw = texture(uGlowWide, vUv);

    vec3 barColor = mix(paletteAt(0.35 + m.a * 0.65), uAccentColor, clamp(uAccent * (0.4 + 0.6 * m.a), 0.0, 0.85));
    vec3 rayColor = mix(uColor0, uAccentColor, 0.55);

    vec3 reactor = vec3(0.0);
    reactor += vec3(0.02, 0.03, 0.06) * m.r;
    reactor += barColor * m.g * 1.25 * uSpectrumOpacity;
    reactor += rayColor * m.b * 1.10 * uSpectrumOpacity;
    reactor += barColor * g.g * 0.65 + rayColor * gw.b * 0.45;

    // Optional wet floor reflection below horizon.
    if (uFloor > 0.5 && screen.y < -0.15) {
        float ry = -0.30 - screen.y;
        vec2 rUv = vec2(vUv.x + 0.008 * sin(screen.y * 28.0 + uMediaSec * 4.0), clamp(ry * 0.5 + 0.5, 0.0, 1.0));
        vec4 rm = texture(uMask, rUv);
        float fade = smoothstep(-0.95, -0.15, screen.y) * 0.35;
        reactor += barColor * rm.g * fade * uSpectrumOpacity;
    }

    // Center logo/title inside the core disc.
    float disc = smoothstep(R * 0.74, R * 0.68, r);
    if (disc > 0.001 && (uHasLogoA > 0.5 || uHasLogoB > 0.5)) {
        float period = max(uLogoPeriod, 2.0);
        float showB = (uHasLogoA > 0.5 && uHasLogoB > 0.5)
            ? smoothstep(0.45, 0.55, fract(uMediaSec / period))
            : (uHasLogoB > 0.5 ? 1.0 : 0.0);
        vec2 lUvA = (d / max(R * 0.65 * uLogoScale, 1e-4)) * 0.5 + 0.5;
        vec2 lUvB = (d / max(R * 0.65 * uLogoScaleB, 1e-4)) * 0.5 + 0.5;
        lUvA.y = 1.0 - lUvA.y;
        lUvB.y = 1.0 - lUvB.y;
        vec4 la = (uHasLogoA > 0.5 && lUvA.x >= 0.0 && lUvA.x <= 1.0 && lUvA.y >= 0.0 && lUvA.y <= 1.0)
            ? texture(uLogoA, lUvA) : vec4(0.0);
        vec4 lb = (uHasLogoB > 0.5 && lUvB.x >= 0.0 && lUvB.x <= 1.0 && lUvB.y >= 0.0 && lUvB.y <= 1.0)
            ? texture(uLogoB, lUvB) : vec4(0.0);
        vec4 logo = mix(la, lb, showB);
        reactor = mix(reactor, logo.rgb, logo.a * disc);
    }

    vec3 col = bgCol + reactor;
    // Subtle vignette + film grain.
    float vig = 1.0 - dot(screen * 0.42, screen * 0.42);
    col *= clamp(vig, 0.35, 1.0);
    col += (hash21(gl_FragCoord.xy + floor(uMediaSec * 24.0)) - 0.5) * 0.015;
    col = mix(col, vec3(1.0), clamp(uFlash, 0.0, 0.45));

    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
