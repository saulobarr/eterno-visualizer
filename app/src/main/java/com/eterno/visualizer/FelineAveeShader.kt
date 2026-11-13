package com.eterno.visualizer

/**
 * Feline · Avee Style — native GLES3 reconstruction of a creator's Avee
 * composition (cat-ear spectrum around a black disc, alternating logos,
 * diagonal rain, drifting smoke, monochrome colour grade), tuned for
 * aggressive phonk edits: every kick punches, shakes and flashes.
 *
 * A grayscale scene is composed first; its luminance is then mapped through
 * the user's three-colour gradient, so any palette works, not only red.
 * Everything derives from media time + the PCM spectrum texture, so preview,
 * seek and MP4 export draw identical frames.
 *
 * Noise uses an integer hash: float hashes such as fract(p * 123.34) turn
 * into visible blocks on mobile GPUs with lower fragment precision.
 */
internal object FelineAveeShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uBands;
uniform sampler2D uBg;
uniform sampler2D uLogoA;
uniform sampler2D uLogoB;
uniform float uHasBg;
uniform float uHasLogoA;
uniform float uHasLogoB;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uTime;
uniform float uMediaSec;
uniform float uLogoPeriod;
uniform float uBass;
uniform float uKick;
uniform float uKickAge;
uniform float uEarLevel;
uniform float uRainLevel;
uniform float uSmokeLevel;
uniform float uLogoScale;
uniform float uLogoScaleB;
uniform float uImpact;
uniform float uMotion;
uniform float uIntensity;
uniform float uLayerOpacity;
uniform float uSpectrumOpacity;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;

const float PI = 3.14159265359;
float gEnergy = 0.0;   // low-frequency energy of this frame (set once in main)
float gKick = 0.0;    // decaying kick envelope
float gDrive = 0.0;   // section intensity: high in drops, eases out slowly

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
float band(float at) {
    return texture(uBands, vec2(clamp(at, 0.0, 1.0), 0.5)).r;
}
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
mat2 rot2(float a) { float c = cos(a); float s = sin(a); return mat2(c, s, -s, c); }

// Cat-head silhouette around the disc. phi: 0 at the top, PI at the bottom
// (mirrored, so both sides always match). Three clean lobe pairs, as in the
// Avee export: ears on top, cheeks on the sides, small ears under the chin.
// Each pair listens to its own band group; section intensity and kicks set
// how far they reach. No per-angle jitter: the outline stays clean.
float bandGroup(float a, float b) {
    return (band(a) + band(mix(a, b, 0.33)) + band(mix(a, b, 0.66)) + band(b)) * 0.25;
}
float lobe(float phi, float centre, float width) {
    float x = (phi - centre) / width;
    return exp(-x * x * x * x); // flat top, steep sides = crisp shape
}
float gTop = 0.0;
float gSide = 0.0;
float gBottom = 0.0;
// Pointed lobe for the cat ears: rises steeply and meets at a tip.
float pointed(float phi, float centre, float width) {
    float x = abs(phi - centre) / width;
    float v = max(1.0 - x, 0.0);
    return v * v * (2.2 - 1.2 * v); // soft shoulders, sharp-ish tip
}
float earProfile(float phi) {
    return pointed(phi, 0.52, 0.42) * gTop
         + lobe(phi, 1.78, 0.36) * gSide
         + lobe(phi, 2.66, 0.28) * gBottom;
}
float earRadius(float phi, float R) {
    return R * (1.0 + uEarLevel * earProfile(phi));
}
// Signed distance (constant width) from p to the silhouette outline.
float earDistance(vec2 p, float R) {
    float r = length(p);
    float phi = abs(atan(p.x, p.y));
    float e = 0.012;
    float rc = earRadius(phi, R);
    float slope = (earRadius(min(phi + e, PI), R) - earRadius(max(phi - e, 0.0), R)) / (2.0 * e);
    return (r - rc) / sqrt(1.0 + pow(slope / max(r, 1e-3), 2.0));
}
float line(float d, float width) {
    float z = d / width;
    return exp(-z * z);
}
// 2:1 logo canvas centred in the disc.
vec4 logoSample(sampler2D tex, vec2 p, float halfWidth) {
    vec2 uv = vec2(p.x / halfWidth, -p.y / (halfWidth * 0.5)) * 0.5 + 0.5;
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec4(0.0);
    return texture(tex, uv);
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    float t = uTime;

    // ---------- Audio features ----------
    gEnergy = clamp((band(0.07) + band(0.12) + band(0.17) + band(0.22) + band(0.28)) * 0.23
                    + 0.35 * uBass, 0.0, 1.0);
    float age = uKickAge;
    gKick = age >= 0.0 ? exp(-age * 6.5) * uKick : 0.0;
    // Section intensity drives everything; a fresh kick can lift it a little.
    gDrive = clamp(max(uIntensity, gEnergy * 0.55), 0.0, 1.0);
    // Shake and tears only exist where the music is really driving; in calm
    // passages the same kicks only breathe the picture.
    float beatGate = smoothstep(0.35, 0.80, gDrive);
    float kickLift = 0.32 * gKick * uImpact;
    gTop = clamp(gDrive * (0.30 + 1.00 * bandGroup(0.05, 0.15)) + kickLift, 0.0, 1.25) * 0.95;
    gSide = clamp(gDrive * (0.15 + 0.80 * bandGroup(0.16, 0.30)) + kickLift * 0.6, 0.0, 1.0) * 0.30;
    gBottom = clamp((0.25 + 0.75 * gDrive) * (0.20 + 0.90 * bandGroup(0.30, 0.46)) + kickLift * 0.5, 0.0, 1.0) * 0.30;
    float impact = uImpact;
    // Every kick has its own direction: seeded by the kick's media time.
    float kickSeed = age >= 0.0 ? floor((uMediaSec - age) * 50.0) : 0.0;
    vec2 kickDir = normalize(vec2(hash21(vec2(kickSeed, 3.0)) - 0.5,
                                  hash21(vec2(kickSeed, 7.0)) - 0.5) + 1e-4);

    // ---------- Camera: gentle drift always, phonk punch only on real beats ----------
    vec2 drift = vec2(fbm(vec2(t * 0.13, 1.3)) - 0.5, fbm(vec2(4.1, t * 0.11)) - 0.5) * 0.035 * uMotion;
    float sway = (fbm(vec2(t * 0.09, 8.0)) - 0.5) * 0.05 * uMotion;
    float shakeOsc = age >= 0.0 ? cos(age * 55.0) * exp(-age * 9.0) : 0.0;
    float shakeAmt = shakeOsc * uKick * impact * beatGate;
    vec2 shake = kickDir * shakeAmt * 0.060;
    // Zoom follows every kick, sized by the section: big in drops, soft when calm.
    float breathe = (0.010 + 0.016 * gDrive) * (0.5 + 0.5 * sin(t * 1.3)) * uMotion;
    float punch = 1.0 + gKick * impact * (0.04 + 0.15 * gDrive) + breathe;
    vec2 world = rot2(sway + shakeAmt * 0.035) * (screen - drift - shake) / punch;
    // Strong kicks in a drop tear a few horizontal slices for a frame or two.
    float sliceRow = floor(world.y * 9.0);
    float tear = step(0.55, gKick * impact * beatGate) * step(0.82, hash21(vec2(sliceRow, kickSeed)));
    world.x += tear * (hash21(vec2(sliceRow + 5.0, kickSeed)) - 0.5) * 0.16;

    // ---------- Background (grayscale) ----------
    float bg;
    if (uHasBg > 0.5) {
        vec2 size = vec2(textureSize(uBg, 0));
        float imgAspect = size.x / max(size.y, 1.0);
        vec2 cover = aspect > imgAspect ? vec2(1.0, imgAspect / aspect) : vec2(aspect / imgAspect, 1.0);
        // The photo has its own slow pan/zoom (not only the disc moves).
        vec2 pan = vec2(fbm(vec2(t * 0.05, 2.7)) - 0.5, fbm(vec2(6.3, t * 0.045)) - 0.5) * 0.12 * uMotion;
        float kb = 0.44 - 0.025 * uMotion * (0.5 + 0.5 * sin(t * 0.21));
        vec2 uv = (rot2(sway * 0.6) * world / vec2(aspect, 1.0) * kb + pan) * cover + 0.5;
        uv.y = 1.0 - uv.y;
        bg = luma(textureLod(uBg, uv, 2.5).rgb);
    } else {
        bg = fbm(world * 1.6 + vec2(t * 0.04, t * 0.03) * (0.5 + uMotion)) * 0.55;
    }
    float g = bg * 0.52 * (0.85 + 0.30 * gDrive);

    // ---------- Smoke: liquid ribbons sweeping across, faster in drops ----------
    float flow = t * (0.22 + 0.18 * gDrive) * (0.6 + 0.5 * uMotion);
    vec2 sp = rot2(0.45) * world * vec2(0.7, 1.8) + vec2(flow, -flow * 0.35);
    vec2 warp = vec2(fbm(sp * 0.55 + vec2(3.1, flow * 0.4)), fbm(sp * 0.55 + vec2(8.7, -flow * 0.3)));
    float cloud = fbm(sp * 0.9 + warp * 1.4);
    float lift = 0.02 * gDrive + 0.03 * gKick * impact;
    // Sparse: only the highest crests of the field become ribbons.
    float ribbon = exp(-pow((cloud - (0.695 - lift)) / 0.016, 2.0));
    float core = smoothstep(0.69 - lift, 0.77 - lift, cloud);
    g += uSmokeLevel * (ribbon * 0.10 + core * (0.50 + bg * 0.25 + 0.25 * gDrive));

    // ---------- Diagonal rain (faster on kicks) ----------
    float rain = 0.0;
    vec2 dir = normalize(vec2(-0.45, -1.0));
    mat2 rrot = mat2(dir.y, -dir.x, dir.x, dir.y);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float density = 9.0 + fi * 7.0;
        vec2 q = rrot * world * density;
        q.y += t * (8.0 + fi * 3.5) * (0.8 + 0.4 * gDrive) + gKick * 2.5;
        vec2 cell = floor(vec2(q.x, q.y / 6.0));
        float rnd = hash21(cell + fi * 13.0);
        vec2 f = vec2(fract(q.x), fract(q.y / 6.0));
        float lane = 1.0 - smoothstep(0.0, 0.06 + 0.03 * fi, abs(f.x - (0.2 + 0.6 * rnd)));
        float len = 0.18 + 0.25 * hash21(cell + 4.0);
        float streak = smoothstep(0.0, 0.05, f.y) * (1.0 - smoothstep(len - 0.05, len, f.y));
        rain += lane * streak * step(0.70, rnd) * (0.60 - fi * 0.15);
    }
    g += uRainLevel * rain * (0.50 + 0.50 * gDrive);

    // ---------- Cat-head silhouette: black fill + parallel clean outlines ----------
    vec2 p = world - vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.27 * uScale * (1.0 + 0.04 * gKick * impact);
    float r = length(p);
    float d = earDistance(p, R);
    float w = 0.0032 * uScale + 0.0012 * gKick;
    float gap = (0.011 + 0.006 * gKick * impact) * uScale;
    float outline = line(d, w) + 0.70 * line(d + gap, w * 0.9) + 0.45 * line(d + 2.0 * gap, w * 0.8);
    float halo = line(d, w * 6.0) * (0.10 + 0.16 * gKick);
    float inside = smoothstep(0.004, -0.004, d) * uSpectrumOpacity;
    g = mix(g, 0.0, inside);
    g += (outline * 0.80 + halo) * uSpectrumOpacity * (1.0 + 0.5 * gKick);
    // Faint disc ring, visible when the silhouette is small (calm parts).
    g += line(r - R, 0.003 * uScale) * 0.35 * uSpectrumOpacity;

    // Shockwave ring leaving the disc on each kick.
    if (age >= 0.0 && age < 0.6) {
        float wave = R * (1.05 + age * 2.6);
        float ring = exp(-pow((r - wave) / (0.006 + age * 0.02), 2.0));
        g += ring * (1.0 - age / 0.6) * 0.55 * uKick * impact * (0.25 + 0.75 * gDrive);
    }

    // ---------- Black disc + logo ----------
    float disc = max(smoothstep(R + 0.004, R - 0.004, r), inside);
    g = mix(g, 0.0, smoothstep(R + 0.004, R - 0.004, r));

    float period = max(uLogoPeriod, 1.0);
    float cycle = mod(uMediaSec, period * 2.0);
    float useB = step(period, cycle);
    float local = mod(cycle, period);
    float trans = clamp(local / 0.45, 0.0, 1.0);
    // Diagonal slash wipe with sliced offset, as in the Avee identity masks.
    float diag = (p.x * 0.8 + p.y) / (R * 2.2) + 0.5;
    float front = trans * 1.4 - 0.2;
    float reveal = smoothstep(front - 0.04, front + 0.04, diag);
    float slice = step(0.5, fract(p.y / (R * 0.18))) * 2.0 - 1.0;
    vec2 jitter = vec2(slice * 0.035 * R * (1.0 - trans) * step(trans, 0.999), 0.0);
    float logoPunch = 1.0 + 0.07 * gKick * impact;
    vec4 aTex = logoSample(uLogoA, p + jitter, R * 2.40 * uLogoScale * logoPunch) * uHasLogoA;
    vec4 bTex = logoSample(uLogoB, p + jitter, R * 2.40 * uLogoScaleB * logoPunch) * uHasLogoB;
    vec4 cur = mix(aTex, bTex, useB);
    vec4 prev = mix(bTex, aTex, useB);
    if (uHasLogoA < 0.5) { cur = bTex; prev = bTex; }
    if (uHasLogoB < 0.5) { cur = aTex; prev = aTex; }
    vec4 logo = mix(cur, prev, reveal * (1.0 - step(0.999, trans)));
    float logoLum = max(luma(logo.rgb), 0.35) * logo.a;
    g = mix(g, 0.62 + 0.38 * logoLum + 0.25 * gKick, logo.a * disc);

    // ---------- Kick flash + vignette ----------
    g += gKick * impact * 0.10 * beatGate;
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.60, 1.30, v) * (0.75 - 0.25 * gKick);

    // ---------- Gradient grade: dark -> uColor2, mid -> uColor1, light -> uColor0 ----------
    g = clamp(g, 0.0, 1.5);
    vec3 col = mix(vec3(0.0), uColor2, clamp(g * 2.2, 0.0, 1.0));
    col = mix(col, uColor1, smoothstep(0.30, 0.70, g));
    col = mix(col, uColor0, smoothstep(0.95, 1.35, g));
    frag = vec4(col * uLayerOpacity, 1.0);
}
"""
}
