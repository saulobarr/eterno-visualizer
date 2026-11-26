package com.eterno.visualizer

/**
 * Autoral generative visual worlds for Eterno Studio 1.0 — far beyond generic
 * bar visualizers. Built with SDF raymarching, gravitational lensing, domain
 * warping, and analog CRT/VHS synthesis.
 */
enum class GenerativeWorld(val label: String, val subtitle: String) {
    VOID_SINGULARITY(
        "Void Singularity",
        "Buraco negro SDF com lente gravitacional, disco de acreção e choque no kick"
    ),
    LIQUID_CHROME(
        "Liquid Chrome",
        "Escultura 3D SDF em mercúrio líquido iridescente que pulsa nos graves e vocais"
    ),
    CYBER_OVERDRIVE(
        "Cyber Overdrive",
        "Túnel hiperespacial SDF hexagonal com dobra espacial e velocidade no sub-grave"
    ),
    VHS_ANALOG_HELL(
        "VHS Analog Hell",
        "Plasma sombrio com interferência VHS, tracking magnético e glifo sagrado"
    );
}

/**
 * Single-pass GLSL ES 3.00 generative world shader driven purely by media time
 * (`uMediaSec`), 4-band audio (`uAudio4 = sub, punch, mid, high`), `uDrop`,
 * `uEnergy`, `uChaos`, and `uQuality` (ECO/BALANCED/HIGH step scaling).
 *
 * Output feeds directly into `FelineAveeShader.POST` (PostCamera + Cinema Engine
 * + EffectStack), guaranteeing 100% Preview = MP4 determinism and 60 FPS on Redmi.
 */
internal object GenerativeWorldShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;

uniform int uWorld;          // 0=Void, 1=LiquidChrome, 2=CyberOverdrive, 3=VhsAnalogHell
uniform vec2 uAspect;
uniform float uMediaSec;
uniform vec4 uAudio4;        // x=subBass, y=kickPunch, z=vocalsMid, w=highsHat
uniform float uKickAge;
uniform float uDrop;
uniform float uEnergy;       // 0..2 studio macro (XY pad X)
uniform float uChaos;        // 0..2 studio macro (XY pad Y)
uniform float uQuality;      // 0=ECO, 0.5=BALANCED, 1=HIGH
uniform vec3 uColor0;        // highlight / top
uniform vec3 uColor1;        // mid / signature
uniform vec3 uColor2;        // shadow / base
uniform float uFlash;
uniform sampler2D uLogoA;
uniform sampler2D uLogoB;
uniform float uHasLogoA;
uniform float uHasLogoB;
uniform float uLogoPeriod;
uniform float uLogoScale;
uniform float uLogoScaleB;

const float PI = 3.14159265359;

mat2 rot2(float a) {
    float c = cos(a), s = sin(a);
    return mat2(c, -s, s, c);
}

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p, int oct) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        if (i >= oct) break;
        v += a * vnoise(p);
        p = rot2(0.55) * p * 2.04 + vec2(13.7, 7.3);
        a *= 0.5;
    }
    return v;
}

float sdHex(vec2 p, float r) {
    const vec3 k = vec3(-0.866025404, 0.5, 0.577350269);
    p = abs(p);
    p -= 2.0 * min(dot(k.xy, p), 0.0) * k.xy;
    p -= vec2(clamp(p.x, -k.z * r, k.z * r), r);
    return length(p) * sign(p.y);
}

// 3D SDF for Liquid Chrome: harmonic-deformed metallic orb.
float sdChromeOrb(vec3 p, float t, float sub, float mid, float chaos) {
    float r = 0.62 + 0.12 * sub;
    vec3 q = p;
    q.xz = rot2(t * 0.45) * q.xz;
    q.xy = rot2(t * 0.27) * q.xy;
    float disp = sin(q.x * 4.5 + t * 2.2) * cos(q.y * 4.5 - t * 1.8) * sin(q.z * 4.5 + t * 1.4);
    float rip = sin(length(q.xy) * 9.0 - t * 4.0) * 0.04 * (0.4 + mid);
    return length(p) - (r + (0.06 + 0.14 * chaos) * (0.4 + 0.8 * sub + 0.6 * mid) * disp + rip);
}

vec3 chromeNormal(vec3 p, float t, float sub, float mid, float chaos) {
    vec2 e = vec2(0.004, 0.0);
    return normalize(vec3(
        sdChromeOrb(p + e.xyy, t, sub, mid, chaos) - sdChromeOrb(p - e.xyy, t, sub, mid, chaos),
        sdChromeOrb(p + e.yxy, t, sub, mid, chaos) - sdChromeOrb(p - e.yxy, t, sub, mid, chaos),
        sdChromeOrb(p + e.yyx, t, sub, mid, chaos) - sdChromeOrb(p - e.yyx, t, sub, mid, chaos)
    ));
}

vec4 sampleIdentity(vec2 d, float R) {
    if (uHasLogoA < 0.5 && uHasLogoB < 0.5) return vec4(0.0);
    float period = max(uLogoPeriod, 2.0);
    float showB = (uHasLogoA > 0.5 && uHasLogoB > 0.5)
        ? smoothstep(0.45, 0.55, fract(uMediaSec / period))
        : (uHasLogoB > 0.5 ? 1.0 : 0.0);
    vec2 uvA = (d / max(R * uLogoScale, 1e-4)) * 0.5 + 0.5;
    vec2 uvB = (d / max(R * uLogoScaleB, 1e-4)) * 0.5 + 0.5;
    uvA.y = 1.0 - uvA.y;
    uvB.y = 1.0 - uvB.y;
    vec4 la = (uHasLogoA > 0.5 && uvA.x >= 0.0 && uvA.x <= 1.0 && uvA.y >= 0.0 && uvA.y <= 1.0)
        ? texture(uLogoA, uvA) : vec4(0.0);
    vec4 lb = (uHasLogoB > 0.5 && uvB.x >= 0.0 && uvB.x <= 1.0 && uvB.y >= 0.0 && uvB.y <= 1.0)
        ? texture(uLogoB, uvB) : vec4(0.0);
    return mix(la, lb, showB);
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;

    float t = uMediaSec;
    float en = clamp(uEnergy, 0.2, 2.0);
    float ch = clamp(uChaos, 0.0, 2.0);
    float sub = clamp(uAudio4.x * en, 0.0, 1.6);
    float punch = clamp(uAudio4.y * en, 0.0, 1.6);
    float mid = clamp(uAudio4.z * en, 0.0, 1.6);
    float high = clamp(uAudio4.w * en, 0.0, 1.6);
    float drop = clamp(uDrop, 0.0, 1.0);
    int oct = uQuality < 0.25 ? 2 : (uQuality < 0.75 ? 3 : 4);
    float r = length(p);
    float ang = atan(p.y, p.x);

    vec3 col = vec3(0.0);

    if (uWorld == 0) {
        // ---------- 0. VOID SINGULARITY (Gravitational Lensing + Domain-Warped Accretion) ----------
        float eventR = 0.28 + 0.05 * sub - 0.05 * drop;
        // Gravitational lensing bends space around the black hole.
        float bend = (0.09 + 0.06 * sub + 0.05 * ch) / max(r * r + 0.04, 0.05);
        vec2 lensed = p * (1.0 - clamp(bend, 0.0, 0.85));
        float lr = length(lensed);

        // Background starfield warped by the singularity.
        vec2 starUv = lensed * 14.0 + vec2(t * 0.06, -t * 0.04);
        vec2 sid = floor(starUv);
        vec2 sf = fract(starUv) - 0.5;
        float rnd = hash21(sid);
        float star = step(0.92 - 0.04 * high, rnd) * smoothstep(0.18, 0.02, length(sf))
                   * (0.55 + 0.45 * sin(t * (2.0 + 4.0 * rnd) + rnd * 20.0));

        // Tilted accretion disk with domain-warped plasma.
        vec2 diskP = rot2(0.22 * sin(t * 0.25) + 0.15 * ch) * p;
        diskP.y *= 2.8;
        float dr = length(diskP);
        float da = atan(diskP.y, diskP.x);
        vec2 warpCoord = vec2(da * 1.4 - t * (0.9 + 0.5 * sub), dr * 3.5 - t * 0.45);
        float w1 = fbm(warpCoord, oct);
        float w2 = fbm(warpCoord + vec2(w1 * (1.2 + ch), -w1 * 0.8), oct);
        float diskBand = exp(-pow((dr - (eventR * 1.85)) / (0.24 + 0.12 * mid), 2.0));
        float accretion = diskBand * (0.45 + 1.25 * w2) * (0.75 + 0.65 * mid + 0.5 * punch);

        // Photon ring (razor sharp gravitational halo) + kick shockwave.
        float photonRing = exp(-pow((r - eventR * 1.07) / (0.018 + 0.012 * punch), 2.0)) * (1.1 + 1.2 * punch);
        float shockR = eventR * (1.1 + 2.8 * clamp(uKickAge * 2.2, 0.0, 1.0));
        float shock = (uKickAge >= 0.0 && uKickAge < 0.55)
            ? exp(-pow((r - shockR) / 0.022, 2.0)) * exp(-uKickAge * 5.0) * (0.6 + 0.8 * punch)
            : 0.0;
        // Volumetric rays on drops & kicks.
        float rays = pow(max(0.0, cos(ang * 6.0 + t * 0.35)), 10.0)
                   * smoothstep(eventR, 1.4, r) * exp(-r * 1.4) * (0.3 * punch + 0.8 * drop);

        col = uColor2 * 0.35 + uColor0 * star * (0.7 + 0.8 * high);
        col += mix(uColor1, uColor0, clamp(w2, 0.0, 1.0)) * accretion;
        col += mix(uColor0, vec3(1.0), 0.55) * photonRing;
        col += mix(uColor1, uColor0, 0.6) * (shock + rays);
        // Pitch-black event horizon core.
        float hole = smoothstep(eventR + 0.012, eventR - 0.008, r);
        col *= (1.0 - hole);
        // Subtle Fresnel edge inside the void on highs.
        col += uColor1 * smoothstep(eventR, eventR - 0.04, r) * smoothstep(eventR - 0.09, eventR - 0.02, r) * 0.35 * high;
    } else if (uWorld == 1) {
        // ---------- 1. LIQUID CHROME (3D Raymarched Iridescent Mercury SDF) ----------
        vec3 ro = vec3(0.0, 0.0, 2.35 - 0.22 * punch - 0.18 * drop);
        vec3 rd = normalize(vec3(p, -1.65));
        int maxSteps = uQuality < 0.25 ? 24 : (uQuality < 0.75 ? 36 : 48);
        float dist = 0.0;
        bool hit = false;
        for (int i = 0; i < 48; i++) {
            if (i >= maxSteps) break;
            vec3 pos = ro + rd * dist;
            float d = sdChromeOrb(pos, t, sub, mid, ch);
            if (d < 0.003) { hit = true; break; }
            if (dist > 4.5) break;
            dist += d * 0.85;
        }
        // Dark liquid nebula backdrop.
        float bgFlow = fbm(p * 1.8 + vec2(t * 0.14, -t * 0.09), oct);
        col = mix(uColor2 * 0.25, uColor1 * 0.32, bgFlow) * exp(-r * 0.45);
        // Volumetric halo behind the sculpture.
        col += mix(uColor1, uColor0, 0.4) * exp(-r * 2.4) * (0.35 + 0.65 * mid + 0.5 * punch);

        if (hit) {
            vec3 pos = ro + rd * dist;
            vec3 N = chromeNormal(pos, t, sub, mid, ch);
            vec3 V = -rd;
            vec3 R = reflect(-V, N);
            float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0);
            // Studio 3-point specular reflections + iridescent chromatic shift.
            vec3 L1 = normalize(vec3(0.8, 0.9, 0.6));
            vec3 L2 = normalize(vec3(-0.9, -0.4, 0.5));
            float spec1 = pow(max(dot(R, L1), 0.0), 22.0);
            float spec2 = pow(max(dot(R, L2), 0.0), 14.0);
            float env = 0.5 + 0.5 * sin(R.x * 5.0 + R.y * 4.0 + t * 0.8 + ch * 2.0);
            vec3 irid = mix(uColor2, mix(uColor1, uColor0, env), 0.55 + 0.45 * fresnel);
            col = irid * (0.35 + 0.75 * max(dot(N, L1), 0.0));
            col += uColor0 * spec1 * (1.2 + 0.9 * high);
            col += uColor1 * spec2 * (0.9 + 0.7 * punch);
            col += mix(uColor0, vec3(1.0), 0.5) * fresnel * (0.85 + 0.8 * mid + 0.6 * drop);
        }
    } else if (uWorld == 2) {
        // ---------- 2. CYBER OVERDRIVE (3D Hyperspace Hexagonal SDF Tunnel) ----------
        float speed = t * (1.6 + 1.4 * sub) + drop * 0.8;
        int layers = uQuality < 0.25 ? 8 : (uQuality < 0.75 ? 12 : 16);
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 16; i++) {
            if (i >= layers) break;
            float fi = float(i);
            float z = fract(fi / float(layers) - speed * 0.22);
            float scale = mix(0.16, 2.8, z * z);
            vec2 q = rot2(z * (1.2 + 1.5 * ch) + sin(t * 0.4) * 0.35) * p;
            float d = abs(sdHex(q, scale));
            float lineW = (0.012 + 0.014 * punch) * (0.5 + z);
            float glow = exp(-d / max(lineW, 0.004)) * smoothstep(0.0, 0.25, z) * smoothstep(1.0, 0.72, z);
            vec3 ringCol = mix(uColor1, uColor0, fract(fi * 0.19 + z * 0.5 + high * 0.3));
            acc += ringCol * glow * (0.28 + 0.32 * mid + 0.35 * punch);
        }
        // Central warp core & radial speed streaks.
        float streaks = pow(max(0.0, cos(ang * 12.0 - t * 1.8)), 10.0) * smoothstep(0.12, 1.2, r) * (0.35 + 0.65 * high);
        float core = exp(-r * 4.5) * (0.9 + 1.2 * punch + 0.9 * drop);
        col = uColor2 * 0.25 + acc + uColor0 * streaks * 0.55 + mix(uColor1, vec3(1.0), 0.6) * core;
    } else {
        // ---------- 3. VHS ANALOG HELL (Domain-Warped Dark Plasma + Magnetic Glitch + Sacred Glyph) ----------
        // Horizontal magnetic tape tracking jitter on kicks & sub-bass.
        float scanLane = floor(vUv.y * 90.0);
        float tapeRnd = hash21(vec2(scanLane, floor(t * 18.0)));
        float tearGate = step(0.88 - 0.16 * punch - 0.12 * ch, tapeRnd);
        vec2 vp = p;
        vp.x += (tapeRnd - 0.5) * (0.06 + 0.14 * punch + 0.08 * ch) * tearGate;

        // Domain-warped abyssal plasma.
        vec2 q = vp * 1.65;
        float w1 = fbm(q + vec2(0.0, -t * 0.35), oct);
        float w2 = fbm(q + vec2(w1 * (1.8 + ch), t * 0.25), oct);
        vec3 plasma = mix(uColor2 * 0.2, uColor1, smoothstep(0.25, 0.78, w2));
        plasma = mix(plasma, uColor0, smoothstep(0.68, 0.95, w2) * (0.6 + 0.6 * mid));

        // Pulsing sacred geometric hex + diamond sigil in the center.
        vec2 sp = rot2(t * 0.22 + 0.35 * drop) * vp;
        float sigR = 0.42 + 0.08 * punch + 0.06 * sub;
        float dHex = abs(sdHex(sp, sigR));
        float dDia = abs(abs(sp.x) + abs(sp.y) - sigR * 1.15);
        float sigil = (exp(-dHex / (0.012 + 0.01 * high)) + exp(-dDia / (0.012 + 0.01 * mid)))
                    * (0.75 + 0.85 * punch + 0.5 * high);

        col = plasma * (0.65 + 0.45 * sub) + mix(uColor0, vec3(1.0), 0.45) * sigil;

        // CRT phosphor scanlines + analog roll bar.
        float scan = 0.82 + 0.18 * sin(vUv.y * 520.0 + t * 8.0);
        float barPos = fract(vUv.y + t * 0.18);
        float trackBar = exp(-pow((barPos - 0.5) / 0.04, 2.0)) * (0.18 + 0.25 * ch);
        col = col * scan + uColor0 * trackBar * (0.4 + 0.6 * tapeRnd);
    }

    // Optional creator logo / identity smoothly seated at the center.
    vec4 logo = sampleIdentity(p, 0.48);
    col = mix(col, logo.rgb, logo.a * 0.92);

    // Vignette, subtle film grain, beat flash.
    float vig = 1.0 - smoothstep(0.55, 1.45, length(p / vec2(aspect, 1.0)));
    col *= mix(0.38, 1.0, vig);
    col += (hash21(gl_FragCoord.xy + floor(t * 24.0)) - 0.5) * 0.02;
    col = mix(col, mix(uColor0, vec3(1.0), 0.5), clamp(uFlash, 0.0, 0.45));

    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
