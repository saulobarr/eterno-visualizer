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
uniform sampler2D uLow;      // 48 bins, linear 52.5-276 Hz (Avee ears provider)
uniform float uHasLow;
uniform float uBeat;         // continuous beat 0..1 (every onset, ~123 ms release)
uniform float uLogoBIsText;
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

// Ears exactly like the Avee scenes: the low spectrum (52.5-276 Hz, linear)
// drawn around the circle from the top (0) to the bottom (PI) and mirrored.
// Kick fundamentals sit near the top and raise tall ears; low-mids shape the
// cheeks; nothing is a fixed lobe, so the outline always follows the sound.
float lowAt(float u) {
    if (uHasLow > 0.5) {
        // 48 texels; sample with two neighbours for the Avee "smooth" look.
        float x = clamp(u, 0.0, 1.0) * (47.0 / 48.0) + 0.5 / 48.0;
        float c = texture(uLow, vec2(x, 0.5)).r;
        float l = texture(uLow, vec2(x - 1.0 / 48.0, 0.5)).r;
        float r = texture(uLow, vec2(x + 1.0 / 48.0, 0.5)).r;
        return (l + 2.0 * c + r) * 0.25;
    }
    return band(0.06 + clamp(u, 0.0, 1.0) * 0.30);
}
float earProfile(float phi) {
    // Avee's circle starts at the bottom: 52.5 Hz (sub, the 808 body) makes
    // the lower lobes, ~200-276 Hz (its distorted harmonics) the top ears.
    return lowAt(1.0 - phi / PI);
}
float earRadius(float phi, float R) {
    return R * (1.0 + 3.6 * uEarLevel * earProfile(phi) + 0.05 * uBeat);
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
    float impact = uImpact;

    // ---------- Camera: Avee "BeatRandomShake" + beat zoom ----------
    // A new random offset every video frame, sized by the continuous beat:
    // always moving with the music, bigger on strong hits, small on soft ones.
    float frameSeed = floor(uMediaSec * 30.0);
    vec2 jolt = vec2(hash21(vec2(frameSeed, 11.0)), hash21(vec2(frameSeed, 23.0))) * 2.0 - 1.0;
    vec2 shake = jolt * 0.022 * uBeat * impact;
    float zoom = 1.0 + 0.12 * uBeat * impact + 0.03 * gKick * impact;
    vec2 drift = vec2(sin(t * 0.21), cos(t * 0.17)) * 0.012 * uMotion;
    vec2 world = (screen - shake - drift) / zoom;

    // ---------- Background (grayscale) ----------
    float bg;
    if (uHasBg > 0.5) {
        vec2 size = vec2(textureSize(uBg, 0));
        float imgAspect = size.x / max(size.y, 1.0);
        vec2 cover = aspect > imgAspect ? vec2(1.0, imgAspect / aspect) : vec2(aspect / imgAspect, 1.0);
        // Slow, smooth pan of its own (never reverses abruptly) + the shake/zoom.
        vec2 pan = vec2(sin(t * 0.045), sin(t * 0.037 + 1.3)) * 0.035 * uMotion;
        vec2 uv = ((screen - shake) / zoom / vec2(aspect, 1.0) * 0.45 + pan) * cover + 0.5;
        uv.y = 1.0 - uv.y;
        bg = luma(textureLod(uBg, uv, 2.5).rgb);
    } else {
        bg = fbm(world * 1.6 + vec2(t * 0.025, t * 0.018) * uMotion) * 0.55;
    }
    float g = bg * 0.52 * (0.85 + 0.30 * gDrive);

    // ---------- Smoke: liquid ribbons sweeping across, faster in drops ----------
    float flow = t * (0.22 + 0.18 * gDrive) * (0.6 + 0.5 * uMotion);
    vec2 sp = rot2(0.45) * world * vec2(0.7, 1.8) + vec2(flow, -flow * 0.35);
    vec2 warp = vec2(fbm(sp * 0.55 + vec2(3.1, flow * 0.4)), fbm(sp * 0.55 + vec2(8.7, -flow * 0.3)));
    float cloud = fbm(sp * 0.9 + warp * 1.4);
    float lift = 0.02 * gDrive + 0.03 * uBeat * impact;
    // Sparse: only the highest crests of the field become ribbons.
    float ribbon = exp(-pow((cloud - (0.665 - lift)) / 0.018, 2.0));
    float core = smoothstep(0.655 - lift, 0.735 - lift, cloud);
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
    float w = 0.0032 * uScale + 0.0014 * uBeat;
    float gap = (0.011 + 0.006 * uBeat * impact) * uScale;
    float outline = line(d, w) + 0.70 * line(d + gap, w * 0.9) + 0.45 * line(d + 2.0 * gap, w * 0.8);
    float halo = line(d, w * 6.0) * (0.10 + 0.20 * uBeat);
    float inside = smoothstep(0.004, -0.004, d) * uSpectrumOpacity;
    g = mix(g, 0.0, inside);
    g += (outline * 0.80 + halo) * uSpectrumOpacity * (1.0 + 0.5 * uBeat);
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
    float logoPunch = 1.0 + 0.06 * uBeat * impact;
    // A typed name is wide: keep it inside the disc (images can be larger).
    float bSize = mix(2.40, 1.55, uLogoBIsText);
    vec4 aTex = logoSample(uLogoA, p + jitter, R * 2.40 * uLogoScale * logoPunch) * uHasLogoA;
    vec4 bTex = logoSample(uLogoB, p + jitter, R * bSize * uLogoScaleB * logoPunch) * uHasLogoB;
    vec4 cur = mix(aTex, bTex, useB);
    vec4 prev = mix(bTex, aTex, useB);
    if (uHasLogoA < 0.5) { cur = bTex; prev = bTex; }
    if (uHasLogoB < 0.5) { cur = aTex; prev = aTex; }
    vec4 logo = mix(cur, prev, reveal * (1.0 - step(0.999, trans)));
    float logoLum = max(luma(logo.rgb), 0.35) * logo.a;
    g = mix(g, 0.62 + 0.38 * logoLum + 0.22 * uBeat, logo.a * disc);

    // ---------- Kick flash + vignette ----------
    g += uBeat * uBeat * impact * 0.08;
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.60, 1.30, v) * (0.75 - 0.20 * uBeat);

    // ---------- Gradient grade: dark -> uColor2, mid -> uColor1, light -> uColor0 ----------
    g = clamp(g, 0.0, 1.5);
    vec3 col = mix(vec3(0.0), uColor2, clamp(g * 2.2, 0.0, 1.0));
    col = mix(col, uColor1, smoothstep(0.30, 0.70, g));
    col = mix(col, uColor0, smoothstep(0.95, 1.35, g));
    frag = vec4(col * uLayerOpacity, 1.0);
}
"""
}
