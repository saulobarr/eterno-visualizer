package com.eterno.visualizer

/**
 * Spectrum Premium — a new scene built on the Feline engine that was approved,
 * with its own mask and compose. The reference is an Avee Player spectrum:
 * one tall mirrored bar array around the disc, no ring, no frame, no drawn
 * silhouette outline — only the bars, hitting the frame on every band.
 *
 *  1. MASK   (half res)  disc + 64 mirrored radial bars (attack read straight
 *                        from the bands, so the hit is immediate and full),
 *                        an inner echo of the same spectrum 131 ms earlier,
 *                        white-hot peak caps, kick shockwave and rays.
 *                        R = silhouette, G = bar light, B = shock, A = heat.
 *  2. blur   (quarter)   the shared Gaussian halo, unchanged.
 *  3. COMPOSE (full)     background, smoke, dust, silhouette, bars graded by
 *                        length and energy, shockwave, logos, grain, vignette.
 *  4. POST   (full)      shared beat camera: zoom, radial blur, shake, RGB
 *                        split, impact frames.
 *
 * Everything is a function of media time + analyzed audio, so preview and the
 * exported MP4 build identical frames. Nothing is allocated per frame.
 */
internal object SpectrumPremiumShader {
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

    /** Same background and fog as Feline: one atmosphere, a new geometry. */
    private const val ATMOS_FN = """
float atmosLuma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
float atmosBg(vec2 screen, float aspect, float t) {
    vec2 mirrored = vec2(abs(screen.x), screen.y);
    if (uHasBg > 0.5) {
        vec2 pos = uBgMirror > 0.5 ? mirrored : screen;
        vec2 size = vec2(textureSize(uBg, 0));
        float imgAspect = size.x / max(size.y, 1.0);
        vec2 cover = aspect > imgAspect ? vec2(1.0, imgAspect / aspect) : vec2(aspect / imgAspect, 1.0);
        vec2 pan = vec2(0.0, sin(t * 0.05) * 0.03 * uMotion);
        vec2 uv = (pos / vec2(aspect, 1.0) * 0.46 + pan) * cover + 0.5;
        uv.y = 1.0 - uv.y;
        return atmosLuma(textureLod(uBg, uv, 1.5).rgb) * 0.55;
    }
    vec2 q = mirrored * vec2(1.4, 1.0) + vec2(0.0, -t * 0.03 * uMotion);
    float folds = fbm(q * 1.8 + vec2(fbm(q * 0.9 + t * 0.02), 0.0) * 1.5);
    float beams = exp(-pow(mirrored.x * 2.2 - 0.35 * (1.0 - screen.y), 2.0) * 3.0)
                * smoothstep(-0.6, 1.0, screen.y);
    return folds * 0.17 + beams * 0.12 + 0.01;
}
float atmosFog(vec2 screen, float t) {
    vec2 fp = screen * vec2(0.9, 1.3) + vec2(t * 0.06, t * 0.02) * (0.5 + 0.5 * uMotion);
    float fog = fbm(fp + vec2(fbm(fp * 0.7 + t * 0.03), 0.0));
    return smoothstep(0.50, 0.85, fog);
}
"""

    /**
     * Pass 1: the bars. Each of the 64 bins owns one slot over 180 degrees and
     * is mirrored to the other half, so the ring stays symmetric. Height is
     * read from the band with an expansion curve and no smoothing on the way
     * up: the bar is already at its full height on the frame of the hit.
     */
    const val MASK = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;     // 64 bins of the current spectrum
uniform sampler2D uLowHist;   // 96 x 4: rows at 100, 131, 151, 200 ms
uniform float uHasLow;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uEarLevel;      // bar reach, from the editor's ring level
uniform float uBeat;
uniform float uKick;
uniform float uKickAge;
uniform float uIntensity;
uniform float uMediaSec;
uniform float uThickness;     // bar width
uniform float uDrop;

""" + COMMON + """
float bandAt(float u) {
    return texture(uBands, vec2(clamp(u, 0.0, 1.0) * (63.0 / 64.0) + 0.5 / 64.0, 0.5)).r;
}
// Three taps: hides the 64-bin steps without softening the attack.
float bandSmooth(float u) {
    float s = 0.0;
    float w = 0.0;
    for (int k = -1; k <= 1; k++) {
        float g = exp(-float(k * k) / 1.8);
        s += bandAt(u + float(k) * 0.0090) * g;
        w += g;
    }
    return s / w;
}
// The same spectrum 131 ms earlier: the free echo row of the history texture.
float bandEcho(float u) {
    return uHasLow > 0.5
        ? texture(uLowHist, vec2(clamp(u, 0.0, 1.0), 1.5 / 4.0)).r
        : bandAt(u);
}
// The ceiling: bars grow straight to ~86% of their room and then round off in
// the last stretch, so a loud band lands almost on the frame without clipping.
float capTall(float R, float top, vec2 dir, vec2 c, float aspect) {
    vec2 room = vec2(dir.x >= 0.0 ? aspect - c.x : aspect + c.x,
                     dir.y >= 0.0 ? 1.0 - c.y : 1.0 + c.y);
    vec2 ad = max(abs(dir), vec2(1e-4));
    float edge = min(room.x / ad.x, room.y / ad.y);
    float cap = max(edge * 0.95 - R, 0.02);
    float ext = top - R;
    float knee = 0.86 * cap;
    if (ext <= knee) return R + ext;
    float span = max(cap - knee, 0.005);
    return R + knee + span * (1.0 - exp(-(ext - knee) / span));
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    p -= vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float phi = abs(atan(p.x, p.y));       // mirror: 0 top, PI bottom
    float u = phi / PI;
    float aa = 1.5 / uAspect.y;
    vec2 dir = p / max(r, 1e-4);

    // Disc: the silhouette the bars grow out of. No outline is drawn anywhere.
    float body = smoothstep(R + aa, R - aa, r);
    float light = 0.0;
    float heat = 0.0;
    float energy = 0.0;

    // ---------- 64 mirrored radial bars ----------
    float bu = u * 64.0;
    float bi = floor(bu);
    float bf = fract(bu) - 0.5;
    float uc = clamp((bi + 0.5) / 64.0, 0.0, 1.0);
    float bw = 0.20 + 0.22 * clamp(uThickness, 0.0, 1.0);
    float v = bandSmooth(uc);
    // Expansion, not compression: most bands sit high and reach the limit.
    float h = pow(clamp((v - 0.020) / 0.980, 0.0, 1.0), 0.78);
    float dropPull = 1.0 - 0.80 * clamp(uDrop, 0.0, 1.0);
    // Slow travel keeps the quiet parts alive without ever lowering the hit.
    float ripple = 0.016 * sin(phi * 3.0 - uMediaSec * 1.1);
    float ext = (0.055 + 2.45 * uEarLevel * h + ripple) * R * dropPull;
    float top = R + max(ext, 0.0);
    top = capTall(R, top, dir, vec2(uOffset.x * aspect, uOffset.y), aspect);
    // Rounded tip: the slot narrows over the last few percent of the bar.
    float tipK = smoothstep(top, top - 0.055 * R, r);
    float w = bw * mix(0.45, 1.0, tipK);
    float slot = 1.0 - smoothstep(w, w + 0.14, abs(bf));
    float cover = smoothstep(top + aa, top - aa, r) *
                  smoothstep(R - aa, R + aa, r) * slot;
    body = max(body, cover);
    light = max(light, cover);
    energy = max(energy, h * slot);
    // White-hot crest of every bar.
    float tipBand = exp(-pow((r - top) / (0.006 + 0.004 * uThickness), 2.0));
    heat = max(heat, tipBand * slot);

    // ---------- Echo inside the disc (131 ms earlier) ----------
    float ev = bandEcho(uc);
    float eh = pow(clamp(ev - 0.030, 0.0, 1.0), 0.90);
    float innerLen = (0.030 + 0.62 * uEarLevel * eh) * R * dropPull;
    float innerTop = R - innerLen;
    float echo = smoothstep(innerTop - aa, innerTop + aa, r) *
                 smoothstep(R + aa, R - aa, r) * slot;
    light = max(light, echo * 0.62);
    energy = max(energy, eh * slot * 0.75);

    // ---------- Peak caps: the loudest of now and 131 ms ago ----------
    float peakRaw = max(v, ev);
    float peakH = pow(clamp((peakRaw - 0.020) / 0.980, 0.0, 1.0), 0.78);
    float pTop = R + (0.055 + 2.45 * uEarLevel * peakH + 0.045) * R * dropPull;
    pTop = capTall(R, pTop, dir, vec2(uOffset.x * aspect, uOffset.y), aspect);
    float peak = exp(-pow((r - pTop) / (0.004 + 0.003 * uThickness), 2.0)) * slot;
    heat = max(heat, peak * 0.85);

    // ---------- Kick: shockwave ring and rays ----------
    float shock = 0.0;
    if (uKickAge >= 0.0 && uKickAge < 0.55) {
        float hit = (1.0 - exp(-uKickAge / 0.006)) * exp(-uKickAge / 0.18);
        float wave = R * (1.02 + uKickAge * 3.0);
        shock = exp(-pow((r - wave) / (0.006 + uKickAge * 0.022), 2.0)) *
                (1.0 - uKickAge / 0.55) * uKick * hit;
        float rays = pow(max(cos(phi * 64.0), 0.0), 20.0);
        shock += rays * exp(-r * 3.4) * (1.0 - uKickAge / 0.55) * uKick * hit * 0.85;
    }
    if (uDrop > 0.01) {
        float dr = R * (1.02 + 0.50 * uDrop);
        shock = max(shock, exp(-pow((r - dr) / (0.006 + 0.016 * uDrop), 2.0)) * uDrop);
    }

    frag = vec4(body, clamp(light, 0.0, 1.0), clamp(shock, 0.0, 1.0),
        clamp(max(heat, energy * 0.35), 0.0, 1.0));
}
"""

    /**
     * Pass 3: background, smoke, the silhouette, the bars with the palette
     * running along their length, the shockwave, the logos and the grade.
     */
    const val COMPOSE = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uMask;
uniform sampler2D uGlow;
uniform sampler2D uGlowWide;
uniform sampler2D uBg;
uniform sampler2D uAtmos;
uniform sampler2D uLogoA;
uniform sampler2D uLogoB;
uniform float uHasAtmos;
uniform float uHasBg;
uniform float uHasLogoA;
uniform float uHasLogoB;
uniform float uLogoBIsText;
uniform float uBgMirror;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform vec2 uMaskPixel;
uniform float uScale;
uniform float uTime;
uniform float uMediaSec;
uniform float uLogoPeriod;
uniform float uBeat;
uniform float uIntensity;
uniform float uKick;
uniform float uKickAge;
uniform float uRainLevel;
uniform float uRainPhase;
uniform float uWindPhase;
uniform float uSmokeLevel;
uniform float uLogoScale;
uniform float uLogoScaleB;
uniform float uImpact;
uniform float uMotion;
uniform float uLayerOpacity;
uniform float uSpectrumOpacity;
uniform float uThickness;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;
uniform float uFlash;

""" + COMMON + ATMOS_FN + """
float hashFast(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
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
    float beat = uBeat;
    float drive = clamp(uIntensity, 0.0, 1.0);

    // ---------- Background + fog ----------
    vec2 atm = uHasAtmos > 0.5 ? texture(uAtmos, vUv).rg
                               : vec2(atmosBg(screen, aspect, t), atmosFog(screen, t));
    float g = atm.x * (0.80 + 0.35 * drive);
    g += uSmokeLevel * atm.y * (0.08 + 0.09 * drive + 0.09 * beat);

    // ---------- Dust specks drifting up ----------
    float dust = 0.0;
    for (int i = 0; i < 2; i++) {
        float fi = float(i);
        vec2 dp = screen * (14.0 + fi * 10.0) + vec2(fi * 7.3, t * (0.5 + fi * 0.4));
        vec2 cell = floor(dp);
        float rnd = hashFast(cell + fi * 31.0);
        vec2 f = fract(dp) - vec2(hashFast(cell + 3.0), hashFast(cell + 9.0));
        float twinkle = 0.5 + 0.5 * sin(t * 3.0 + rnd * 40.0);
        dust += step(0.86, rnd) * exp(-dot(f, f) * 900.0) * twinkle;
    }
    g += dust * (0.40 + 0.45 * beat);

    // ---------- Rain (integrated phases: always falls one way) ----------
    float rain = 0.0;
    vec2 dir = normalize(vec2(-0.32, -1.0));
    mat2 rrot = mat2(dir.y, -dir.x, dir.x, dir.y);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float depth = 1.0 - fi * 0.28;
        vec2 q = rrot * screen * (9.0 + fi * 7.0);
        q.x += uWindPhase * (2.0 + fi);
        q.y += uRainPhase * (7.0 + fi * 3.0) * depth;
        vec2 cell = floor(vec2(q.x, q.y / 6.0));
        float rnd = hashFast(cell + fi * 13.0);
        vec2 f = vec2(fract(q.x), fract(q.y / 6.0));
        float width = 0.035 + 0.03 * depth;
        float lane = 1.0 - smoothstep(0.0, width, abs(f.x - (0.2 + 0.6 * rnd)));
        float len = (0.18 + 0.22 * hashFast(cell + 4.0)) * (0.8 + 0.6 * beat);
        float drop = smoothstep(0.0, len, f.y) * (1.0 - smoothstep(len - 0.02, len, f.y));
        rain += lane * drop * step(0.74, rnd) * (0.50 - fi * 0.13);
    }
    g += uRainLevel * rain * (0.5 + 0.5 * drive);

    // ---------- Silhouette, edge and the two-level halo ----------
    vec4 maskAll = texture(uMask, vUv);
    float m = maskAll.r;
    float barLight = maskAll.g;
    float shock = maskAll.b;
    float heat = maskAll.a;
    float mx = texture(uMask, vUv + vec2(uMaskPixel.x, 0.0)).r -
               texture(uMask, vUv - vec2(uMaskPixel.x, 0.0)).r;
    float my = texture(uMask, vUv + vec2(0.0, uMaskPixel.y)).r -
               texture(uMask, vUv - vec2(0.0, uMaskPixel.y)).r;
    float edge = clamp(length(vec2(mx, my)) * 1.8, 0.0, 1.0);
    float halo = clamp(texture(uGlow, vUv).r * 0.80 + texture(uGlowWide, vUv).r * 0.55, 0.0, 1.2);
    float so = uSpectrumOpacity;
    g = mix(g, 0.0, m * so);
    float glowHit = uKickAge >= 0.0
        ? clamp(uKick * exp(uKickAge / 0.10), 0.0, 1.0) *
          (1.0 - exp(-uKickAge / 0.006)) * exp(-uKickAge / 0.26)
        : 0.0;
    g += halo * halo * (1.0 - m) * (1.05 + 0.75 * beat + 1.30 * glowHit * uImpact) * so;
    // The bars' own edge: definition without any drawn ring or frame.
    g += edge * (0.30 + 0.25 * beat) * so;
    g += barLight * so;
    g += shock * (0.55 + 0.9 * heat) * so;

    vec2 p = screen - vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float ang = atan(p.x, p.y);
    float disc = smoothstep(R + 0.003, R - 0.003, r);

    // ---------- Sheen inside the disc ----------
    float sheen = pow(0.5 + 0.5 * cos(ang * 2.0 - t * 0.50), 5.0);
    g += disc * sheen * (0.030 + 0.045 * beat);

    // ---------- Logos in the disc (diagonal sliced wipe) ----------
    float period = max(uLogoPeriod, 1.0);
    float cycle = mod(uMediaSec, period * 2.0);
    float useB = step(period, cycle);
    float trans = clamp(mod(cycle, period) / 0.45, 0.0, 1.0);
    float diag = (p.x * 0.8 + p.y) / (R * 2.2) + 0.5;
    float reveal = smoothstep(trans * 1.4 - 0.24, trans * 1.4 - 0.16, diag);
    float slice = step(0.5, fract(p.y / (R * 0.18))) * 2.0 - 1.0;
    vec2 jitter = vec2(slice * 0.035 * R * (1.0 - trans) * step(trans, 0.999), 0.0);
    float bSize = mix(2.30, 1.50, uLogoBIsText);
    vec4 aTex = logoSample(uLogoA, p + jitter, R * 2.30 * uLogoScale) * uHasLogoA;
    vec4 bTex = logoSample(uLogoB, p + jitter, R * bSize * uLogoScaleB) * uHasLogoB;
    vec4 cur = mix(aTex, bTex, useB);
    vec4 prev = mix(bTex, aTex, useB);
    if (uHasLogoA < 0.5) { cur = bTex; prev = bTex; }
    if (uHasLogoB < 0.5) { cur = aTex; prev = aTex; }
    vec4 logo = mix(cur, prev, reveal * (1.0 - step(0.999, trans)));
    g = mix(g, 0.85 + 0.40 * beat, logo.a * disc);

    // ---------- Flash, vignette, grade ----------
    g += glowHit * 0.07 * uImpact;
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.50, 1.30, v) * 0.85;
    g = g <= 0.9 ? g : 0.9 + 0.7 * (1.0 - exp(-(g - 0.9) / 0.7));
    g = clamp(g, 0.0, 1.6);
    vec3 col = mix(vec3(0.0), uColor2, clamp(g * 2.2, 0.0, 1.0));
    col = mix(col, uColor1, smoothstep(0.26, 0.68, g));
    col = mix(col, uColor0, smoothstep(0.88, 1.38, g));

    // ---------- Bars: palette along the length, hottest at the crest ----------
    float radial = clamp((r - R) / max(0.42 * R, 1e-3), 0.0, 1.0);
    vec3 barCol = mix(uColor2, uColor1, smoothstep(0.0, 0.55, radial));
    barCol = mix(barCol, uColor0, smoothstep(0.45, 1.0, radial));
    barCol = mix(barCol, uColor0, smoothstep(0.55, 1.0, heat) * 0.55);
    col += barCol * barLight * (1.05 + 0.55 * beat) * so;
    col += mix(uColor0, vec3(1.0), 0.75) * heat * heat * (1.10 + 0.75 * beat) * so;

    // Shockwave and rays in a near-white version of the light color.
    vec3 shockCol = mix(uColor1, vec3(1.0), 0.45 + 0.45 * shock);
    col += shockCol * shock * (0.35 + 0.55 * beat) * so;

    // ---------- Fine film grain (midtones only) ----------
    float grain = hashFast(floor(screen * uAspect.y * 0.9) + floor(t * 24.0)) - 0.5;
    float grainLuma = dot(col, vec3(0.299, 0.587, 0.114));
    col += grain * 0.040 * smoothstep(0.02, 0.25, grainLuma) *
           (1.0 - smoothstep(0.72, 1.0, grainLuma));

    col = mix(col, mix(uColor0, vec3(1.0), 0.5), clamp(uFlash, 0.0, 0.45));
    frag = vec4(col * uLayerOpacity, 1.0);
}
"""
}
