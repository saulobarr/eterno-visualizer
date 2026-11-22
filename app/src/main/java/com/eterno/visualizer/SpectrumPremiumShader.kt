package com.eterno.visualizer

/**
 * Spectrum Premium — a clean scene on the approved Feline pipeline.
 *
 * The founder's notes on the Redmi: the 64 bars were too busy, the ring of
 * hairlines read as a second circle around the head, and the old ears read as
 * thin blades. What he wants is the Feline circle, clean, with exactly two
 * ears that rise on the beat:
 *
 *  1. MASK   (half res)  one round disc and **two ears**, mirrored, wide at the
 *                        root and pointed at the tip. Height comes from the
 *                        reference itself: the Avee low table (52.5-276 Hz,
 *                        96 bars, tilt +5.4 dB/oct, smoothed over 9 bars)
 *                        in four captures at 100/131/151/200 ms, drawn as the
 *                        live ear plus three lagging ghosts. A strong hit
 *                        lifts them high, a quiet passage sinks them into the
 *                        head, invisible. Nothing else is drawn.
 *                        The same fields drive the ghost trail of the halo.
 *                        A single kick shockwave crosses the head.
 *                        R = silhouette, G = ear light, B = shock, A = heat.
 *  2. blur   (quarter)   the shared Gaussian halo, unchanged.
 *  3. COMPOSE (full)     background, smoke, the disc, the ears graded by height,
 *                        the circle's rim, shockwave, logos, mist clouds
 *                        drifting in front, grain and vignette.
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
     * Pass 1: the head and its two ears — nothing else.
     *
     * The founder's note after the Redmi test: the ring of hairlines read as a
     * second circle around the head, and the old ears read as thin blades. What
     * he wants is a head with exactly two ears: wide at the root, pointed at the
     * tip, leaning outward, and driven by the hit — up on a strong kick or beat,
     * sunk into the head (invisible) when the music is quiet.
     */
    const val MASK = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;     // 64 log bins, fallback when there is no history
uniform sampler2D uLowHist;   // 96 x 4: Avee bars at 100, 131, 151, 200 ms
uniform float uHasLow;
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uEarLevel;      // ear reach, from the editor's ring level
uniform float uBeat;
uniform float uKick;
uniform float uKickAge;
uniform float uIntensity;
uniform float uMediaSec;
uniform float uThickness;     // ear width
uniform float uDrop;

""" + COMMON + """
float bandAt(float u) {
    return texture(uBands, vec2(clamp(u, 0.0, 1.0) * (63.0 / 64.0) + 0.5 / 64.0, 0.5)).r;
}
// Six taps across a band range: one clean reading, no 64-bin steps.
float bandAvg(float lo, float hi) {
    float s = 0.0;
    for (int i = 0; i < 6; i++) {
        s += bandAt(mix(lo, hi, float(i) / 5.0));
    }
    return s / 6.0;
}
/**
 * One bar of the reference spectrum: 96 bars linear in Hz from 52.5 to 276 Hz,
 * tilted +5.4 dB/octave, smoothed over 9 bars and captured 100/131/151/200 ms
 * before now (row 0 = 100 ms). This is BeatSyncCore.lowSpectrogram, the same
 * table the .viz bars read.
 */
float lowBar(float x, float row) {
    return texture(uLowHist, vec2(clamp(x, 0.0, 1.0) * (95.0 / 96.0) + 0.5 / 96.0,
                                   row)).r;
}
/** The reference's own weighting: equal weight per hertz, low end first. */
float lowE(float row) {
    return 0.30 * lowBar(0.05, row) + 0.28 * lowBar(0.20, row) +
           0.24 * lowBar(0.50, row) + 0.18 * lowBar(0.88, row);
}
/** Same range without history: read the 64 log bands (41-480 Hz). */
float fallbackE() {
    return clamp(0.62 * bandAvg(0.030, 0.30) + 0.48 * bandAvg(0.30, 0.42), 0.0, 1.0);
}
float refLevel(float row) {
    return uHasLow > 0.5 ? lowE(row) : fallbackE();
}
/**
 * One ear: a tapered horn growing out of the head, leaning outward as it rises.
 * The wide root and the pointed tip are what make it read as an ear instead of
 * another circle. x is mirrored by the caller, so both ears share this code.
 */
float earShape(vec2 q, float baseX, float baseY, float len, float wid,
               float lean, float aa) {
    float y = q.y - baseY;
    if (y < 0.0 || y > len) return 0.0;
    float s = y / max(len, 1e-4);
    float xc = baseX + lean * (0.25 * s + 0.75 * s * s);
    float w = wid * pow(max(1.0 - s, 0.0), 0.55) + 0.004;
    return 1.0 - smoothstep(w, w + aa, abs(q.x - xc));
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    p -= vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float aa = 1.5 / uAspect.y;
    float ax = abs(p.x);

    // The head: one clean disc, and nothing drawn around it.
    float body = smoothstep(R + aa, R - aa, r);
    float light = 0.0;
    float heat = 0.0;
    float energy = 0.0;

    // ---------- Two ears, driven by the reference spectrum ----------
    // No ring and no wall of bars: the head carries exactly two ears, mirrored.
    // Their height comes from the same low-end table the Avee scene reads
    // (52.5-276 Hz, 96 bars, tilt and smoothing already baked in), and the four
    // captures at 100/131/151/200 ms are drawn as the lagging ghost ears behind
    // the live one: on a hit the ear pulls ahead and the trail follows, on a
    // steady note they stack into one shape, exactly like the .viz layers.
    float hit = clamp(0.55 * clamp(uKick, 0.0, 1.0) +
                      0.55 * clamp(uBeat, 0.0, 1.0) +
                      0.20 * clamp(uIntensity, 0.0, 1.0), 0.0, 1.2);
    float lvl = clamp(uEarLevel, 0.0, 1.6);
    float dropPull = 1.0 - 0.70 * clamp(uDrop, 0.0, 1.0);
    float baseY = 0.55 * R;
    float baseX = 0.54 * R;
    // The tip never reaches the edge of the frame.
    float room = max(0.955 - uOffset.y - baseY, 0.0);
    for (int l = 0; l < 4; l++) {
        float row = (float(l) + 0.5) / 4.0;
        // The reference's curve, from this capture. Under 0.10 nothing is drawn:
        // silence must read as silence.
        float drive = clamp(refLevel(row) + 0.55 * hit, 0.0, 1.9);
        float f = pow(clamp((drive - 0.10) / 0.90, 0.0, 1.9), 0.80);
        float sway = sin(uMediaSec * 1.7 - float(l) * 0.35) * 0.030 * R * f;
        float breathe = 1.0 + 0.045 * sin(uMediaSec * 3.1) * f;
        float len = min(1.70 * R * lvl * f * dropPull * breathe, room);
        // Width follows the length: a nub when quiet, a solid ear when loud,
        // never a thin blade.
        float wid = clamp(len * (0.46 + 0.20 * clamp(uThickness, 0.0, 1.0)),
                          0.02 * R, 0.50 * R);
        float lean = R * (0.22 + 0.52 * clamp(f, 0.0, 1.0)) + sway;
        float ear = earShape(vec2(ax, p.y), baseX, baseY, len, wid, lean, aa);
        body = max(body, ear);
        // The live ear burns; the three ghosts only hint at where it was.
        float gain = l == 0 ? 1.0 : (l == 1 ? 0.40 : (l == 2 ? 0.26 : 0.16));
        // Light follows the hit and climbs toward the tip. The root stays dark,
        // so no light band ever crosses the head.
        float rise = clamp((p.y - baseY) / max(len, 1e-4), 0.0, 1.0);
        float grade = clamp(0.40 + 1.10 * f, 0.0, 2.2) * gain;
        float outside = smoothstep(0.86 * R, 1.02 * R, r);
        light = max(light, ear * outside * (0.50 + 1.10 * rise) * grade);
        energy = max(energy, ear * outside * (0.25 + 0.75 * rise) * grade);
        // Two warm points on the two tips, one per capture.
        vec2 tip = vec2(baseX + lean, baseY + len);
        vec2 dq = vec2(ax, p.y) - tip;
        heat = max(heat, exp(-dot(dq, dq) / (0.00040 * R * R + 1e-6)) *
                   clamp(f, 0.0, 1.0) * smoothstep(0.90 * R, 1.20 * R, r) * gain);
    }

    // ---------- Kick: one soft shockwave ----------
    float shock = 0.0;
    if (uKickAge >= 0.0 && uKickAge < 0.55) {
        float impulse = (1.0 - exp(-uKickAge / 0.008)) * exp(-uKickAge / 0.20);
        float wave = R * (1.04 + uKickAge * 1.90);
        shock = exp(-pow((r - wave) / (0.008 + uKickAge * 0.020), 2.0)) *
                (1.0 - uKickAge / 0.55) * uKick * impulse;
    }
    if (uDrop > 0.01) {
        float dr = R * (1.02 + 0.44 * uDrop);
        shock = max(shock, exp(-pow((r - dr) / (0.006 + 0.014 * uDrop), 2.0)) * uDrop * 0.8);
    }

    frag = vec4(body, clamp(light, 0.0, 1.0), clamp(shock, 0.0, 1.0),
        clamp(max(heat, energy * 0.55), 0.0, 1.0));
}
"""

    /**
     * Pass 3: background, smoke, the circle, the hairline ring colored by radius,
     * the circle's rim, the shockwave, the logos, the mist clouds drifting in
     * front and the grade.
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
uniform float uMist;          // drifting wisps in front of the silhouette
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
/**
 * One small cloud crossing the frame: a fresh position every crossing, chosen
 * from the media time only, so the preview and the MP4 agree. Two noise taps
 * keep it cheap enough to sit in front of the whole composition.
 */
float mistPuff(vec2 screen, float t, float fi, out float density) {
    float speed = 0.052 + 0.026 * fi;
    float travel = t * speed / 1.7 + fi * 0.37;
    float slot = floor(travel);
    float phase = fract(travel);
    float rndX = hashFast(vec2(slot, fi * 5.7 + 1.0));
    float rndY = hashFast(vec2(slot, fi * 2.3 + 9.0));
    float y = mix(-0.62, 0.55, rndY);
    float x = mix(-1.35, 1.35, phase);
    float life = sin(phase * PI);
    vec2 d = (screen - vec2(x, y)) * vec2(0.85, 1.55);
    float n1 = noise(d * 2.4 + vec2(slot * 3.1, fi * 7.0));
    float n2 = noise(d * 4.1 - vec2(t * 0.05, slot * 1.7));
    float wisp = smoothstep(0.40, 0.88, n1 * 0.62 + n2 * 0.48) *
                 exp(-dot(d, d) * 1.55);
    density = 0.55 + 0.45 * hashFast(vec2(slot, fi + 3.3));
    return wisp * life;
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    float aa = 1.5 / max(uAspect.y, 1.0);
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
    g += halo * halo * (1.0 - m) * (1.20 + 0.95 * beat + 1.55 * glowHit * uImpact) * so;
    // The silhouette's own edge: definition without any drawn frame.
    g += edge * (0.34 + 0.28 * beat) * so;
    g += barLight * so * (1.15 + 0.75 * beat + 0.80 * glowHit * uImpact);
    g += shock * (0.55 + 0.9 * heat) * so;

    vec2 p = screen - vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float ang = atan(p.x, p.y);
    float disc = smoothstep(R + 0.003, R - 0.003, r);

    // ---------- Sheen inside the circle ----------
    float sheen = pow(0.5 + 0.5 * cos(ang * 2.0 - t * 0.50), 5.0);
    g += disc * sheen * (0.030 + 0.045 * beat);

    // ---------- Logos in the circle (diagonal sliced wipe) ----------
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

    // ---------- Ears: palette from the root to the tip ----------
    float bandT = clamp((r - R) / max(1.5 * R, 1e-3), 0.0, 1.0);
    vec3 barCol = mix(uColor2, uColor1, smoothstep(0.0, 0.55, bandT));
    barCol = mix(barCol, uColor0, smoothstep(0.35, 1.0, bandT));
    barCol = mix(barCol, uColor0, smoothstep(0.55, 1.0, heat) * 0.45);
    col += barCol * barLight * (1.30 + 0.95 * beat + 1.10 * glowHit * uImpact) * so;
    col += mix(uColor0, vec3(1.0), 0.75) * heat * heat * (1.10 + 0.85 * beat) * so;

    // ---------- The circle's rim: one clean line, nothing else ----------
    float rim = exp(-pow((r - R) / (0.0035 + aa), 2.0));
    vec3 rimCol = mix(uColor0, vec3(1.0), 0.55);
    col = mix(col, rimCol, clamp(rim * (0.62 + 0.42 * beat + 0.30 * glowHit) * so, 0.0, 1.0));

    // Shockwave in a near-white version of the light color.
    vec3 shockCol = mix(uColor1, vec3(1.0), 0.45 + 0.45 * shock);
    col += shockCol * shock * (0.35 + 0.55 * beat) * so;

    // ---------- Mist clouds crossing in front of the spectrum ----------
    if (uMist > 0.001) {
        float mist = 0.0;
        for (int i = 0; i < 3; i++) {
            float density;
            mist += mistPuff(screen, t, float(i), density) * (0.85 - float(i) * 0.18);
        }
        mist *= clamp(uMist, 0.0, 1.0);
        vec3 mistCol = mix(uColor1, vec3(1.0), 0.30);
        // Opacity from the wisp itself: the circle and the ring stay readable.
        col = mix(col, col * 0.45 + mistCol * 0.34, clamp(mist * 0.80, 0.0, 0.52));
        col += mistCol * mist * 0.09;
    }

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
