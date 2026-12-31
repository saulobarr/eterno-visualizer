package com.eterno.visualizer

/**
 * 1.69.0 — Gaiola de Lasers / Baile Mandelão: one procedural GLES 3.0 pass.
 *
 * Dark rave/baile arena stage drawn purely with SDFs:
 * - Metallic stage truss cage framing the arena with volumetric fog layers
 *   and a wet reflective floor.
 * - Central P3 LED-matrix jumbotron displaying the song cover, crowned SS or
 *   custom PNG logo through real RGB LED micro-pixels pulsing on the bass.
 * - Moving-head laser fans anchored to the truss that sweep slowly on verses,
 *   converge on build-ups and fan across the arena on hats/snares/drops
 *   (saturated volumetric light, never a white strobe).
 * - Cold-spark pyrotechnic jets shooting upward from the stage edge on kicks.
 */
internal object LaserCageShader {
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
    return (vec3(1.0) * core * 0.88 + col * body * 1.15 + col * halo * 0.38) * e;
}

// One cold-spark fountain rising from `origin` on strong kicks.
float coldSparkFountain(vec2 p, vec2 origin, float heightScale, float seed) {
    vec2 rel = p - origin;
    if (rel.y < -0.02 || rel.y > 0.55 || abs(rel.x) > 0.20) return 0.0;
    float spread = 0.015 + rel.y * 0.28;
    float cone = exp(-pow(rel.x / spread, 2.0));
    vec2 gp = vec2(rel.x * 46.0 + seed * 5.0, rel.y * 28.0 - uTime * 7.5);
    vec2 cell = floor(gp);
    float rnd = hash21(cell + seed * 19.0);
    if (rnd > 0.46) return 0.0;
    vec2 f = fract(gp) - vec2(hash21(cell + 2.3), hash21(cell + 6.7));
    float spark = exp(-dot(f * vec2(1.0, 0.45), f * vec2(1.0, 0.45)) * 120.0);
    float env = smoothstep(0.0, 0.04, rel.y) * exp(-rel.y / max(0.08, heightScale));
    return spark * cone * env;
}

void main() {
    float aspect = uAspect.x / max(1.0, uAspect.y);
    float portrait = step(aspect, 1.0);
    vec2 pRaw = (vUv - 0.5) * uAspect / max(1.0, min(uAspect.x, uAspect.y));
    float kick = clamp(uKick, 0.0, 1.5);
    float drive = clamp(uBassDrive, 0.0, 2.0);
    float light = clamp(uLight, 0.0, 2.0);
    float atmos = clamp(uAtmos, 0.0, 2.0);

    vec2 p = pRaw;
    p /= 1.0 + 0.022 * kick * drive + 0.032 * uDrop;

    // Arena coordinates per format (TikTok safe in 9:16).
    vec2 cageHalf = mix(vec2(0.82, 0.42), vec2(0.45, 0.52), portrait);
    vec2 cageC = mix(vec2(0.0, 0.05), vec2(0.0, 0.22), portrait);
    float floorY = cageC.y - cageHalf.y;

    // ---- Background + layered arena fog ----
    vec3 col = mix(vec3(0.004, 0.005, 0.011), vec3(0.012, 0.006, 0.022), vUv.y);
    float fog1 = vnoise(p * vec2(2.0, 2.8) + vec2(uTime * 0.04, -uTime * 0.012));
    float fog2 = vnoise(p * vec2(4.2, 5.5) - vec2(uTime * 0.06, uTime * 0.020));
    float fog = (fog1 * 0.6 + fog2 * 0.4) * atmos;
    col += mix(uColor1, uColor0, 0.4) * fog * (0.045 + 0.055 * uIntensity + 0.05 * uDrop);

    // ---- Moving-head laser fans from top truss corners ----
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float side = i < 3 ? -1.0 : 1.0;
        float k = mod(fi, 3.0);
        vec2 origin = vec2(side * (cageHalf.x * (0.35 + 0.30 * k)), cageC.y + cageHalf.y - 0.02);
        float sweep = sin(uTime * (0.55 + 0.18 * k + 0.5 * uIntensity) + fi * 1.4) * (0.36 + 0.28 * uDrop);
        float baseAng = -PI * 0.5 - side * (0.14 + 0.16 * k) + sweep;
        vec2 dir = vec2(cos(baseAng), sin(baseAng));
        vec2 rel = p - origin;
        float along = dot(rel, dir);
        float across = length(rel - dir * along);
        float width = 120.0 / (1.0 + max(along, 0.0) * 2.8);
        float beam = exp(-across * across * width) * smoothstep(0.0, 0.14, along) * exp(-along * 0.72);
        vec3 bCol = mod(fi, 2.0) < 0.5 ? uColor0 : uColor1;
        float beatGate = 0.35 + 0.45 * uIntensity + 0.65 * uDrop + 0.55 * (mod(fi, 2.0) < 0.5 ? uHat : uSnare);
        col += bCol * beam * 0.30 * beatGate * light * (0.65 + 0.55 * fog);
    }

    // ---- Wet reflective stage floor ----
    if (p.y < floorY) {
        float depth = clamp((floorY - p.y) / max(0.08, floorY + 0.9), 0.0, 1.0);
        float rip = sin(p.x * 38.0 + uTime * 2.0) * 0.005 * (0.4 + uSub);
        vec3 fl = vec3(0.005, 0.006, 0.012);
        vec3 fGrad = mix(uColor0, uColor1, clamp((p.x + rip) / max(cageHalf.x, 0.1) * 0.5 + 0.5, 0.0, 1.0));
        float centreRefl = exp(-pow((p.x + rip * 2.0) * 3.2, 2.0)) * exp(-depth * 2.2);
        fl += fGrad * centreRefl * (0.20 + 0.25 * kick + 0.25 * uDrop) * light;
        float horiz = exp(-abs(p.y - floorY) * 85.0);
        fl += mix(uColor0, uColor1, 0.5) * horiz * (0.45 + 0.55 * kick) * light;
        col = mix(fl, col, smoothstep(floorY - 0.012, floorY + 0.012, p.y));
    }

    // ---- Metallic truss cage bars (top, left, right) ----
    float topBar = abs(p.y - (cageC.y + cageHalf.y));
    float sideBar = abs(abs(p.x) - cageHalf.x);
    float inTop = step(abs(p.x), cageHalf.x + 0.03) * (1.0 - smoothstep(0.018, 0.026, topBar));
    float inSide = step(floorY, p.y) * step(p.y, cageC.y + cageHalf.y + 0.02)
        * (1.0 - smoothstep(0.016, 0.024, sideBar));
    float trussMask = max(inTop, inSide);
    float zig = smoothstep(0.35, 0.65, abs(fract((p.x + p.y) * 14.0) - 0.5));
    vec3 metal = mix(vec3(0.025, 0.028, 0.038), vec3(0.09, 0.095, 0.12), zig);
    // Beat-locked chase LEDs along the truss.
    float chase = pow(0.5 + 0.5 * cos(6.28318 * (uBeatPhase - abs(p.x) * 1.4)), 4.0);
    metal += mix(uColor0, uColor1, abs(p.x) / max(cageHalf.x, 0.1)) * chase * (0.4 + 0.6 * kick) * light;
    col = mix(col, metal, trussMask * 0.92);

    // ---- Central P3 LED-Matrix Jumbotron (Cover, SS crowned, or Custom Logo) ----
    vec2 screenHalf = mix(vec2(0.36, 0.25), vec2(0.33, 0.30), portrait) * clamp(uCenterSize, 0.5, 1.6) * (1.0 + 0.028 * kick * drive);
    vec2 screenC = mix(cageC + vec2(0.0, 0.01), cageC + vec2(0.0, 0.04), portrait) + vec2(0.0, uCenterY);
    vec2 spRel = p - screenC;
    float scrD = sdBox(spRel, screenHalf, 0.026);
    float scrMask = 1.0 - smoothstep(-0.003, 0.003, scrD);
    if (scrMask > 0.001) {
        vec2 cp = spRel / max(screenHalf, vec2(0.05)); // -1..1
        // LED matrix pitch (real P3 micro-pixel grid).
        float pitch = uDetail > 0.5 ? 56.0 : 36.0;
        vec2 cellUv = (floor((cp * 0.5 + 0.5) * pitch) + 0.5) / pitch;
        vec2 cellCp = cellUv * 2.0 - 1.0;
        vec2 ledF = abs(fract((cp * 0.5 + 0.5) * pitch) - 0.5);
        float ledDot = 1.0 - smoothstep(0.28, 0.46, max(ledF.x, ledF.y));

        vec3 pix = vec3(0.015, 0.014, 0.028);
        // Background spectrum bars inside the LED wall.
        float bu = clamp(abs(cellCp.x) * 0.92 + 0.04, 0.0, 1.0);
        float bv = texture(uBands, vec2(bu, 0.5)).r;
        float barFill = step(cellCp.y * 0.5 + 0.5, bv * 0.85 * clamp(uBarsLength, 0.3, 2.0) * (0.65 + 0.45 * drive));
        pix += mix(uColor1, uColor0, cellUv.y) * barFill * 0.35;

        float energy = (0.95 + 0.50 * kick + 0.40 * uDrop) * light;
        if (uCenterMode > 2.5 && uHasLogo > 0.5) {
            float la = max(uLogoAspect, 0.1);
            vec2 fit = la >= 1.0 ? vec2(0.84, 0.84 / la) : vec2(0.84 * la, 0.84);
            vec2 luv = (cellCp / max(fit, vec2(0.05))) * 0.5 + 0.5;
            if (luv.x >= 0.0 && luv.x <= 1.0 && luv.y >= 0.0 && luv.y <= 1.0) {
                vec4 lg = texture(uLogo, vec2(luv.x, 1.0 - luv.y));
                pix = mix(pix, lg.rgb * (1.05 + 0.3 * kick), lg.a);
            }
        } else if (uCenterMode < 0.5 || uCenterMode > 2.5) {
            vec2 ssp = vec2(cellCp.x, cellCp.y + 0.16) / 0.72;
            float d = min(sdS((ssp - vec2(-0.42, 0.0)) / 0.52),
                          sdS((ssp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
            pix += neonStroke(d * 0.72, 0.09, mix(uColor0, uColor1, cellUv.y), energy);
            vec2 kp = (cellCp - vec2(0.0, 0.58)) / vec2(0.42, 0.18);
            pix += neonStroke(sdCrown(kp) * 0.18, 0.05, uColor0, energy);
        } else {
            float both = step(1.5, uCenterMode);
            float cHalf = mix(0.86, 0.62, both);
            vec2 cOff = vec2(0.0, mix(0.0, -0.22, both));
            vec2 cq = (cellCp - cOff) / cHalf;
            float cMask = step(max(abs(cq.x), abs(cq.y)), 1.0);
            vec2 cuv = 0.5 + (cq * 0.5) * uCoverCrop;
            vec3 cov = texture(uCover, vec2(cuv.x, 1.0 - cuv.y)).rgb * (1.02 + 0.22 * kick);
            pix = mix(pix, cov, cMask);
            if (both > 0.5) {
                vec2 ssp = (cellCp - vec2(0.0, 0.58)) / 0.32;
                float d = min(sdS((ssp - vec2(-0.42, 0.0)) / 0.52),
                              sdS((ssp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
                pix += neonStroke(d * 0.32, 0.06, uColor0, energy);
            }
        }
        // Apply LED pixel mask so it reads like a real P3 arena LED panel.
        vec3 screenCol = pix * mix(0.42, 1.28, ledDot);
        col = mix(col, screenCol, scrMask);
    }
    col += mix(uColor0, uColor1, vUv.x) * exp(-abs(scrD) * 70.0) * (0.65 + 0.70 * kick + 0.50 * uDrop) * light;

    // ---- Cold-spark pyrotechnic jets shooting upward on strong kicks/drops ----
    float sparkPower = clamp(uImpactFx, 0.0, 2.0) * (0.20 * uIntensity + 0.85 * kick + 0.75 * uDrop);
    if (sparkPower > 0.05) {
        float h = 0.14 + 0.26 * clamp(sparkPower, 0.0, 1.4);
        float sL = coldSparkFountain(p, vec2(-cageHalf.x * 0.62, floorY), h, 1.0);
        float sR = coldSparkFountain(p, vec2(cageHalf.x * 0.62, floorY), h, 3.0);
        vec3 sparkCol = mix(vec3(1.0, 0.86, 0.55), uColor0, 0.25);
        col += sparkCol * (sL + sR) * 1.4 * clamp(uImpactFx, 0.0, 2.0);
    }

    // Soft tonemap, vignette, anti-banding dither.
    col = 1.0 - exp(-max(col, 0.0) * 1.25);
    float vig = 1.0 - 0.36 * smoothstep(0.45, 1.28, length(pRaw * vec2(0.78, 1.0)));
    col *= vig;
    col += (hash21(floor(vUv * uAspect)) - 0.5) * (1.0 / 255.0);
    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
