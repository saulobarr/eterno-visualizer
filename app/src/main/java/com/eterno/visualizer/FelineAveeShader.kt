package com.eterno.visualizer

/**
 * Feline · Avee Style — native GLES3 reconstruction of a creator's Avee
 * composition (cat-ear spectrum around a black disc, alternating logos,
 * diagonal rain, drifting smoke, monochrome colour grade).
 *
 * The Avee original builds this from six circular bar layers mirrored
 * horizontally and outlined by an edge filter, then recolours the whole
 * scene with a gradient. Here the same look is computed in one pass:
 *  - a grayscale scene is composed first (background, smoke, rain, ears, logo)
 *  - the luminance is mapped through the user's three-colour gradient last,
 *    so any palette works, not only red.
 * Everything derives from media time + the PCM spectrum texture, so preview,
 * seek and MP4 export draw identical frames.
 */
internal object FelineAveeShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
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
uniform float uLayerOpacity;
uniform float uSpectrumOpacity;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;

const float PI = 3.14159265359;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 34.45);
    return fract(p.x * p.y);
}
float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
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

// Ear profile around the disc. phi: 0 at the top, PI at the bottom (mirrored).
// Bass-heavy bands are spread over the upper arc so the kick raises two ears;
// a small chin lobe answers at the bottom like the Avee bars do.
float earProfile(float phi, float layer) {
    float u = phi / PI;
    // Bands 0.06..0.44 cover ~50-500 Hz, the range the Avee scene listens to.
    float spec = band(0.06 + u * 0.38 + layer * 0.015);
    float detail = band(0.08 + fract(u * 3.0 + layer * 0.21) * 0.30);
    float ear = exp(-pow((phi - 0.72 - layer * 0.05) / (0.26 - layer * 0.03), 2.0));
    float tip = exp(-pow((phi - 0.62 - layer * 0.04) / 0.10, 2.0));
    float chin = exp(-pow((phi - 2.62) / 0.34, 2.0));
    float top = exp(-pow(phi / 0.22, 2.0));
    float drive = 0.40 + 0.75 * uBass + 0.45 * uKick;
    float shape = ear * (0.20 + 1.70 * spec * spec) * drive
                + tip * 0.55 * spec * drive
                + chin * 0.28 * (0.4 + spec)
                + 0.05 * detail
                - top * 0.06;
    shape = max(shape, 0.0);
    return shape / (1.0 + 0.28 * shape); // soft limit keeps pointed tips
}
float earRadius(float phi, float R, float layer) {
    float gain = mix(1.0, 0.70, layer) * uEarLevel;
    return R * (1.0 + 0.62 * gain * earProfile(phi, layer));
}
// Distance (constant width) from p to the polar curve r = f(phi).
float earDistance(vec2 p, float R, float layer) {
    float r = length(p);
    float phi = abs(atan(p.x, p.y));
    float e = 0.012;
    float rc = earRadius(phi, R, layer);
    float slope = (earRadius(min(phi + e, PI), R, layer) - earRadius(max(phi - e, 0.0), R, layer)) / (2.0 * e);
    return (r - rc) / sqrt(1.0 + pow(slope / max(r, 1e-3), 2.0));
}
// Avee bars outlined by EdgeEffect: a filled ribbon with two bright edges.
float earRibbon(vec2 p, float R, float layer, float halfWidth, float edge) {
    float d = earDistance(p, R, layer) + halfWidth; // ribbon grows outwards
    float inside = 1.0 - smoothstep(halfWidth - edge, halfWidth + edge, abs(d));
    float rim = exp(-pow((abs(d) - halfWidth) / edge, 2.0));
    return inside * 0.38 + rim;
}
float earStroke(vec2 p, float R, float layer, float width) {
    float r = length(p);
    float phi = abs(atan(p.x, p.y));
    float e = 0.012;
    float rc = earRadius(phi, R, layer);
    float slope = (earRadius(min(phi + e, PI), R, layer) - earRadius(max(phi - e, 0.0), R, layer)) / (2.0 * e);
    float d = abs(r - rc) / sqrt(1.0 + pow(slope / max(r, 1e-3), 2.0));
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
    // Kick punch: the whole picture breathes inwards then settles.
    float kickEnv = uKickAge >= 0.0 ? exp(-uKickAge * 7.0) * uKick : 0.0;
    vec2 world = screen / (1.0 + 0.035 * kickEnv);

    // ---------- Background (grayscale) ----------
    float bg;
    if (uHasBg > 0.5) {
        vec2 uv = vUv;
        vec2 size = vec2(textureSize(uBg, 0));
        float imgAspect = size.x / max(size.y, 1.0);
        vec2 cover = aspect > imgAspect ? vec2(1.0, imgAspect / aspect) : vec2(aspect / imgAspect, 1.0);
        uv = (uv - 0.5) * cover / (1.0 + 0.02 * kickEnv) + 0.5;
        uv.y = 1.0 - uv.y;
        bg = luma(textureLod(uBg, uv, 2.5).rgb);
    } else {
        bg = fbm(world * 1.6 + vec2(0.0, t * 0.03)) * 0.55;
    }
    float g = bg * 0.70;

    // ---------- Smoke: masks revealing a brighter copy of the background ----------
    // Stretched along a drifting axis so the masks read as liquid streaks.
    vec2 sp = world * vec2(1.4, 2.6) + vec2(t * 0.16, -t * 0.07);
    vec2 warp = vec2(fbm(sp * 0.7 + vec2(3.1, t * 0.08)), fbm(sp * 0.7 + vec2(8.7, -t * 0.06)));
    float cloud = fbm(sp * 1.3 + warp * 2.2);
    float blob = smoothstep(0.60, 0.74, cloud) * (0.80 + 0.45 * uBass);
    float rim = smoothstep(0.56, 0.64, cloud) - smoothstep(0.64, 0.74, cloud);
    g += uSmokeLevel * (blob * (0.58 + bg * 0.35) + rim * 0.12);

    // ---------- Diagonal rain ----------
    float rain = 0.0;
    vec2 dir = normalize(vec2(-0.45, -1.0));
    mat2 rot = mat2(dir.y, -dir.x, dir.x, dir.y);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float density = 9.0 + fi * 7.0;
        vec2 q = rot * world * density;
        q.y += t * (6.0 + fi * 3.0);
        vec2 cell = floor(vec2(q.x, q.y / 6.0));
        float rnd = hash21(cell + fi * 13.7);
        vec2 f = vec2(fract(q.x), fract(q.y / 6.0));
        float lane = 1.0 - smoothstep(0.0, 0.06 + 0.03 * fi, abs(f.x - (0.2 + 0.6 * rnd)));
        float len = 0.18 + 0.25 * hash21(cell + 4.1);
        float streak = smoothstep(0.0, 0.05, f.y) * (1.0 - smoothstep(len - 0.05, len, f.y));
        rain += lane * streak * step(0.70, rnd) * (0.60 - fi * 0.15);
    }
    g += uRainLevel * rain * (0.55 + 0.35 * uBass);

    // ---------- Ears around the disc ----------
    vec2 p = world - vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.27 * uScale;
    float r = length(p);
    float w = 0.0045 * uScale + 0.0015 * kickEnv;
    float hwRib = 0.018 * uScale * (1.0 + 0.25 * kickEnv);
    float ears = earRibbon(p, R, 0.0, hwRib, w) * 1.0
               + earRibbon(p, R, 0.50, hwRib * 0.75, w * 0.85) * 0.70
               + earStroke(p, R, 0.90, w * 0.75) * 0.45;
    float glow = earStroke(p, R, 0.0, w * 5.0) * 0.12;
    float earLight = (ears * 0.62 + glow) * uSpectrumOpacity;
    // Inside the outer ear the background darkens, like the masked bars.
    float outer = earRadius(abs(atan(p.x, p.y)), R, 0.0);
    g *= mix(1.0, 0.55, smoothstep(outer + 0.01, outer - 0.01, r) * uSpectrumOpacity);
    g += earLight * (1.0 + 0.45 * kickEnv);

    // ---------- Black disc + logo ----------
    float disc = smoothstep(R + 0.004, R - 0.004, r);
    g = mix(g, 0.0, disc);
    g += exp(-pow((r - R) / (0.004 * uScale), 2.0)) * 0.45 * uSpectrumOpacity;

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
    float hw = R * 1.75 * uLogoScale * (1.0 + 0.05 * kickEnv);
    vec4 aTex = logoSample(uLogoA, p + jitter, hw) * uHasLogoA;
    vec4 bTex = logoSample(uLogoB, p + jitter, hw) * uHasLogoB;
    vec4 cur = mix(aTex, bTex, useB);
    vec4 prev = mix(bTex, aTex, useB);
    if (uHasLogoA < 0.5) { cur = bTex; prev = bTex; }
    if (uHasLogoB < 0.5) { cur = aTex; prev = aTex; }
    vec4 logo = mix(cur, prev, reveal * (1.0 - step(0.999, trans)));
    float logoLum = max(luma(logo.rgb), 0.35) * logo.a;
    g = mix(g, 0.62 + 0.38 * logoLum, logo.a * disc);

    // ---------- Vignette ----------
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.60, 1.30, v) * 0.75;

    // ---------- Gradient grade: dark -> uColor2, mid -> uColor1, light -> uColor0 ----------
    g = clamp(g, 0.0, 1.4);
    vec3 col = mix(vec3(0.0), uColor2, clamp(g * 2.2, 0.0, 1.0));
    col = mix(col, uColor1, smoothstep(0.30, 0.70, g));
    col = mix(col, uColor0, smoothstep(0.95, 1.35, g));
    frag = vec4(col * uLayerOpacity, 1.0);
}
"""
}
