package com.eterno.visualizer

/**
 * 1.69.0 — Painel Turbo / Redline (Night Run cluster): one procedural GLES 3.0 pass.
 *
 * Automotive night-run instrument cluster built purely with SDFs:
 * - Dark carbon-fiber dashboard over a rushing tunnel of street/neon lights
 *   whose speed surges on kicks and drops (deterministic media time).
 * - Analog-digital RPM tachometer whose needle climbs with sub-bass/energy and
 *   hits the redline rev-limiter (jittering needle + glowing shift-light bar)
 *   on heavy kicks and drops.
 * - Central OLED module showing the song cover, crowned SS or custom PNG logo,
 *   rimmed by a live 64-band circular spectrum and turbo boost gauge.
 * - Reframed cleanly for 16:9 YouTube and 9:16 TikTok safe zones.
 * - No full-screen white flash or strobe.
 */
internal object TurboDashShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;
uniform sampler2D uCover;
uniform sampler2D uLogo;
uniform vec2 uAspect;
uniform vec2 uCoverCrop;
uniform float uTime;
uniform float uKick;
uniform float uKickAge;
uniform float uKickStrength;
uniform float uHat;
uniform float uSnare;
uniform float uDrop;
uniform float uIntensity;
uniform float uSub;
uniform float uHigh;
uniform float uBeatPhase;
uniform float uBassDrive;
uniform float uLight;
uniform float uAtmos;
uniform float uImpactFx;
uniform float uCenterMode;
uniform float uCenterSize;
uniform float uCenterY;
uniform float uBarsLength;
uniform float uHasLogo;
uniform float uLogoAspect;
uniform float uDetail;
uniform vec3 uColor0;
uniform vec3 uColor1;

const float PI = 3.14159265;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}
float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
float sdSeg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
}
float sdS(vec2 p) {
    float d = 1e3;
    d = min(d, sdSeg(p, vec2(0.62, 0.72), vec2(0.10, 0.98)));
    d = min(d, sdSeg(p, vec2(0.10, 0.98), vec2(-0.55, 0.82)));
    d = min(d, sdSeg(p, vec2(-0.55, 0.82), vec2(-0.68, 0.38)));
    d = min(d, sdSeg(p, vec2(-0.68, 0.38), vec2(-0.18, 0.02)));
    d = min(d, sdSeg(p, vec2(-0.18, 0.02), vec2(0.42, -0.10)));
    d = min(d, sdSeg(p, vec2(0.42, -0.10), vec2(0.68, -0.48)));
    d = min(d, sdSeg(p, vec2(0.68, -0.48), vec2(0.28, -0.92)));
    d = min(d, sdSeg(p, vec2(0.28, -0.92), vec2(-0.58, -0.78)));
    return d;
}
float sdCrown(vec2 p) {
    float d = 1e3;
    d = min(d, sdSeg(p, vec2(-0.95, -0.55), vec2(-0.95, 0.45)));
    d = min(d, sdSeg(p, vec2(-0.95, 0.45), vec2(-0.45, -0.05)));
    d = min(d, sdSeg(p, vec2(-0.45, -0.05), vec2(0.0, 0.75)));
    d = min(d, sdSeg(p, vec2(0.0, 0.75), vec2(0.45, -0.05)));
    d = min(d, sdSeg(p, vec2(0.45, -0.05), vec2(0.95, 0.45)));
    d = min(d, sdSeg(p, vec2(0.95, 0.45), vec2(0.95, -0.55)));
    d = min(d, sdSeg(p, vec2(-0.95, -0.55), vec2(0.95, -0.55)));
    return d;
}
vec3 neonStroke(float d, float w, vec3 col, float e) {
    float core = 1.0 - smoothstep(w * 0.35, w * 0.75, d);
    float body = 1.0 - smoothstep(w * 0.75, w * 1.25, d);
    float halo = exp(-max(d - w, 0.0) * 10.0);
    return (vec3(1.0) * core * 0.85 + col * body * 1.15 + col * halo * 0.36) * e;
}

// Draw one circular RPM / Boost gauge centred at `c` with radius `rad`.
vec3 drawGauge(vec2 p, vec2 c, float rad, float rpm01, float redlineStart,
               vec3 col0, vec3 col1, float light, float hat) {
    vec2 q = p - c;
    float r = length(q);
    float mask = 1.0 - smoothstep(rad - 0.004, rad + 0.004, r);
    if (mask <= 0.001 && r > rad * 1.25) return vec3(0.0);

    // Angle mapped from bottom-left (225 deg) clockwise to bottom-right (-45 deg).
    float ang = atan(q.y, q.x); // -PI..PI
    float tAng = mod(2.25 * PI - ang, 2.0 * PI) / (1.5 * PI); // 0..1 over 270 deg sweep
    float inSweep = step(0.0, tAng) * step(tAng, 1.0);

    // Bezel + dark dial face with subtle radial carbon weave.
    float weave = 0.92 + 0.08 * sin((q.x + q.y) * 260.0) * sin((q.x - q.y) * 260.0);
    vec3 dial = mix(vec3(0.015, 0.017, 0.024), vec3(0.042, 0.045, 0.060),
        smoothstep(rad, 0.0, r)) * weave;
    float bezel = exp(-abs(r - rad) * 95.0);
    dial += mix(col1, col0, smoothstep(0.4, 1.0, rpm01)) * bezel * (0.45 + 0.55 * rpm01) * light;

    // Outer RPM arc: lit up to rpm01, redline zone glows hotter.
    float arcR = rad * 0.82;
    float arcBand = exp(-pow((r - arcR) / (rad * 0.065), 2.0)) * inSweep;
    float ticks = 0.45 + 0.55 * smoothstep(0.35, 0.55, abs(fract(tAng * 24.0) - 0.5));
    float lit = smoothstep(tAng - 0.02, tAng + 0.01, rpm01);
    float inRed = smoothstep(redlineStart - 0.03, redlineStart + 0.02, tAng);
    vec3 segCol = mix(mix(col1, col0, tAng), vec3(1.0, 0.12, 0.14), inRed);
    dial += segCol * arcBand * ticks * mix(0.10, 1.25, lit) * light;
    // Major numeric ticks.
    float major = exp(-pow((r - rad * 0.67) / (rad * 0.04), 2.0))
        * smoothstep(0.86, 0.96, cos(tAng * 8.0 * 2.0 * PI)) * inSweep;
    dial += mix(vec3(0.55), segCol, lit) * major * 0.65 * light;

    // Physical needle with rev-limiter vibration when above redlineStart.
    float needleAng = (1.25 - clamp(rpm01, 0.0, 1.05) * 1.5) * PI;
    vec2 dir = vec2(cos(needleAng), sin(needleAng));
    float dNeedle = sdSeg(q, -dir * rad * 0.12, dir * rad * 0.78);
    float needleCore = 1.0 - smoothstep(rad * 0.016, rad * 0.034, dNeedle);
    float needleGlow = exp(-dNeedle / (rad * 0.08));
    dial += (vec3(1.0) * needleCore + col0 * needleGlow * 0.75) * light;
    // Centre hub cap.
    float hub = 1.0 - smoothstep(rad * 0.11, rad * 0.14, r);
    dial = mix(dial, vec3(0.05, 0.055, 0.07) + col0 * (0.15 + 0.35 * hat), hub);

    vec3 outGlow = col0 * exp(-abs(r - rad) * 28.0) * 0.25 * (0.3 + rpm01) * light;
    return mix(outGlow, dial, mask);
}

void main() {
    float aspect = uAspect.x / max(1.0, uAspect.y);
    float portrait = step(aspect, 1.0);
    vec2 pRaw = (vUv - 0.5) * uAspect / max(1.0, min(uAspect.x, uAspect.y));
    float kick = clamp(uKick, 0.0, 1.5);
    float drive = clamp(uBassDrive, 0.0, 2.0);
    float light = clamp(uLight, 0.0, 2.0);

    // Subtle cockpit camera shake on kick + optical shockwave ring on drop/strong kick.
    vec2 p = pRaw;
    p /= 1.0 + 0.025 * kick * drive + 0.035 * uDrop;
    float shockGlow = 0.0;
    if (uImpactFx > 0.001 && uKickAge >= 0.0 && uKickAge < 0.75) {
        float sLen = max(length(p), 1e-4);
        float wR = 0.12 + uKickAge * 1.55;
        float band = exp(-pow((sLen - wR) * 14.0, 2.0)) * exp(-uKickAge * 4.2)
            * clamp(uKickStrength + uDrop * 0.65, 0.0, 1.5) * clamp(uImpactFx, 0.0, 2.0);
        p -= (p / sLen) * band * 0.035;
        shockGlow = band;
    }

    // ---- Background: rushing night-run tunnel lights ----
    vec3 col = mix(vec3(0.005, 0.006, 0.012), vec3(0.014, 0.008, 0.020), vUv.y);
    float speed = (0.7 + 1.4 * uIntensity + 1.2 * uDrop) * clamp(uAtmos, 0.0, 2.0);
    vec2 tp = p - vec2(0.0, mix(0.08, 0.24, portrait));
    float tr = max(length(tp), 0.04);
    float ta = atan(tp.y, tp.x);
    float tunnelZ = 1.1 / tr + uTime * (1.8 + speed * 1.5);
    float rings = pow(0.5 + 0.5 * cos(tunnelZ * 6.0), 10.0);
    float streaks = pow(0.5 + 0.5 * cos(ta * 12.0), 8.0) * smoothstep(0.14, 0.9, tr);
    vec3 tunnelCol = mix(uColor1, uColor0, 0.5 + 0.5 * sin(tunnelZ * 0.5));
    col += tunnelCol * (rings * 0.26 + streaks * 0.20) * smoothstep(0.08, 0.45, tr)
        * exp(-tr * 1.1) * (0.35 + 0.65 * uIntensity + 0.55 * kick) * light * min(uAtmos, 1.5);

    // ---- RPM computation: climbs with sub-bass & energy, hits rev-limiter on kicks ----
    float limiterBuzz = sin(uTime * 58.0) * 0.045 * smoothstep(0.45, 1.0, kick + uDrop * 0.6);
    float rpm = clamp(0.18 + (0.42 * uIntensity + 0.32 * uSub + 0.34 * kick + 0.25 * uDrop) * drive + limiterBuzz, 0.08, 1.04);
    float boost = clamp(0.15 + (0.50 * uSub + 0.40 * kick + 0.25 * uHigh) * drive, 0.05, 1.0);

    // ---- Cluster housing (dashboard hood) ----
    vec2 hoodHalf = mix(vec2(0.80, 0.34), vec2(0.45, 0.44), portrait);
    vec2 hoodC = mix(vec2(0.0, 0.06), vec2(0.0, 0.22), portrait);
    float hoodD = sdBox(p - hoodC, hoodHalf, 0.07);
    float hoodMask = 1.0 - smoothstep(-0.004, 0.004, hoodD);
    vec3 hoodCol = vec3(0.012, 0.013, 0.019) * (0.90 + 0.14 * hash21(floor((p + 2.0) * 380.0)));
    col = mix(col, hoodCol, hoodMask * 0.90);
    col += mix(uColor0, uColor1, vUv.x) * exp(-abs(hoodD) * 75.0) * (0.35 + 0.55 * rpm) * light;

    // ---- Shift-light LED bar at top of cluster (lights progressively & pulses at redline) ----
    vec2 slC = hoodC + vec2(0.0, hoodHalf.y - 0.048);
    float slSpan = hoodHalf.x * 0.64;
    for (int i = 0; i < 9; i++) {
        float fi = (float(i) / 8.0) * 2.0 - 1.0; // -1..1
        vec2 lp = slC + vec2(fi * slSpan, 0.0);
        float distFromEdge = 1.0 - abs(fi); // centre fills last (F1 style)
        float thresh = 0.35 + distFromEdge * 0.55;
        float on = smoothstep(thresh - 0.05, thresh + 0.02, rpm);
        float ld = length(p - lp);
        vec3 ledCol = abs(fi) < 0.25 ? vec3(1.0, 0.14, 0.16) : mix(uColor1, uColor0, distFromEdge);
        float bulb = (1.0 - smoothstep(0.008, 0.014, ld)) + exp(-ld * 95.0) * 0.55;
        col += ledCol * bulb * mix(0.07, 1.35 + 0.45 * kick, on) * light;
    }

    // ---- Gauges: 16:9 has RPM left + Boost right; 9:16 has large RPM behind/above cover ----
    if (portrait < 0.5) {
        col += drawGauge(p, hoodC + vec2(-0.46, -0.02), 0.245, rpm, 0.76, uColor0, uColor1, light, uHat);
        col += drawGauge(p, hoodC + vec2(0.46, -0.02), 0.245, boost, 0.80, uColor1, uColor0, light, uSnare);
    } else {
        col += drawGauge(p, hoodC + vec2(0.0, 0.11), 0.285, rpm, 0.76, uColor0, uColor1, light, uHat);
    }

    // ---- Central OLED display (Cover, SS crowned, or Custom Logo) + circular spectrum ----
    vec2 oledC = mix(hoodC + vec2(0.0, -0.02), hoodC + vec2(0.0, -0.21), portrait) + vec2(0.0, uCenterY);
    float oledR = mix(0.195, 0.165, portrait) * clamp(uCenterSize, 0.5, 1.6) * (1.0 + 0.04 * kick * drive);
    vec2 op = p - oledC;
    float orLen = length(op);
    float oAng = atan(op.y, op.x);
    float bandU = abs(mod(oAng / PI + 1.0, 2.0) - 1.0);
    float bandVal = texture(uBands, vec2(clamp(bandU * 0.88 + 0.04, 0.0, 1.0), 0.5)).r;
    float barOut = oledR * (1.04 + 0.28 * clamp(uBarsLength, 0.3, 2.0) * bandVal * (0.6 + 0.5 * drive));
    float barMask = smoothstep(oledR * 1.01, oledR * 1.03, orLen)
        * (1.0 - smoothstep(barOut - 0.004, barOut + 0.006, orLen))
        * (0.45 + 0.55 * smoothstep(0.25, 0.55, abs(fract(oAng / (2.0 * PI) * 48.0) - 0.5)));
    col += mix(uColor1, uColor0, bandVal) * barMask * (0.85 + 0.6 * kick) * light;

    float oledD = sdBox(op, vec2(oledR * 0.90), oledR * 0.18);
    float oledMask = 1.0 - smoothstep(-0.003, 0.003, oledD);
    vec3 oledBg = vec3(0.008, 0.009, 0.015);
    col = mix(col, oledBg, oledMask);
    vec2 cp = op / max(oledR * 0.88, 1e-4);
    float energy = (0.85 + 0.45 * kick + 0.35 * uDrop) * light;

    if (uCenterMode > 2.5 && uHasLogo > 0.5) {
        float la = max(uLogoAspect, 0.1);
        vec2 fit = la >= 1.0 ? vec2(0.84, 0.84 / la) : vec2(0.84 * la, 0.84);
        vec2 luv = (cp / max(fit, vec2(0.05))) * 0.5 + 0.5;
        if (luv.x >= 0.0 && luv.x <= 1.0 && luv.y >= 0.0 && luv.y <= 1.0) {
            vec4 lg = texture(uLogo, vec2(luv.x, 1.0 - luv.y));
            col = mix(col, lg.rgb * (0.95 + 0.25 * kick), lg.a * oledMask);
        }
    } else if (uCenterMode < 0.5 || uCenterMode > 2.5) {
        vec2 sp = vec2(cp.x, cp.y + 0.16) / 0.72;
        float d = min(sdS((sp - vec2(-0.42, 0.0)) / 0.52),
                      sdS((sp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
        col += neonStroke(d * 0.72, 0.085, mix(uColor0, uColor1, cp.y * 0.5 + 0.5), energy) * oledMask;
        vec2 kp = (cp - vec2(0.0, 0.58)) / vec2(0.42, 0.18);
        col += neonStroke(sdCrown(kp) * 0.18, 0.045, uColor0, energy) * oledMask;
    } else {
        float both = step(1.5, uCenterMode);
        float cHalf = mix(0.88, 0.62, both);
        vec2 cOff = vec2(0.0, mix(0.0, -0.22, both));
        vec2 cq = (cp - cOff) / cHalf;
        float cMask = step(max(abs(cq.x), abs(cq.y)), 1.0) * oledMask;
        vec2 cuv = 0.5 + (cq * 0.5) * uCoverCrop;
        vec3 cov = texture(uCover, vec2(cuv.x, 1.0 - cuv.y)).rgb * (0.94 + 0.14 * kick);
        col = mix(col, cov, cMask);
        if (both > 0.5) {
            vec2 sp = (cp - vec2(0.0, 0.58)) / 0.32;
            float d = min(sdS((sp - vec2(-0.42, 0.0)) / 0.52),
                          sdS((sp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
            col += neonStroke(d * 0.32, 0.055, uColor0, energy) * oledMask;
        }
    }
    col += mix(uColor0, uColor1, cp.x * 0.5 + 0.5) * exp(-abs(oledD) * 85.0) * (0.6 + 0.6 * kick) * light;
    col += mix(uColor0, uColor1, 0.5) * shockGlow * 0.34 * light;

    // Soft tonemap, vignette, anti-banding dither.
    col = 1.0 - exp(-max(col, 0.0) * 1.25);
    float vig = 1.0 - 0.36 * smoothstep(0.45, 1.28, length(pRaw * vec2(0.78, 1.0)));
    col *= vig;
    col += (hash21(floor(vUv * uAspect)) - 0.5) * (1.0 / 255.0);
    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
