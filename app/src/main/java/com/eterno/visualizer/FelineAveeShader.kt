package com.eterno.visualizer

/**
 * Feline · Avee Style v2 — a small multi-pass pipeline modelled on how the
 * creator's Avee scenes are built (stacked layers, not one formula):
 *
 *  1. MASK   (half res)  four stacked circular-bar layers from the 52.5-500 Hz
 *                        spectrum at slightly different moments (Avee stacks
 *                        providers with 100-200 ms windows), mirrored, + disc.
 *  2. blur   (quarter)   the renderer's Gaussian blur, twice: the light halo.
 *  3. COMPOSE (full)     mirrored dark background, soft fog, dust, rain, black
 *                        silhouette with halo and crisp edge, logos, grade.
 *  4. POST   (full)      Avee's beat post effects on the whole picture: zoom,
 *                        radial motion blur, per-frame random shake, RGB split.
 *
 * Everything is a function of media time + analyzed audio, so preview and
 * export render identical frames. Noise uses an integer hash (float hashes
 * break into blocks on mobile GPUs).
 */
internal object FelineAveeShader {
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

    /** Background and fog, shared by COMPOSE (fallback) and the quarter-res ATMOS pass. */
    private const val ATMOS_FN = """
float atmosLuma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
// Mirrored, dark, light from above: the user's photo, or smoky folds + beams.
float atmosBg(vec2 screen, float aspect, float t) {
    vec2 mirrored = vec2(abs(screen.x), screen.y);
    if (uHasBg > 0.5) {
        // Whole photo by default; mirrored halves only when the user picks it.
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
// Soft fog (never flat blobs), 0..1 before the user's smoke level.
float atmosFog(vec2 screen, float t) {
    vec2 fp = screen * vec2(0.9, 1.3) + vec2(t * 0.06, t * 0.02) * (0.5 + 0.5 * uMotion);
    float fog = fbm(fp + vec2(fbm(fp * 0.7 + t * 0.03), 0.0));
    return smoothstep(0.50, 0.85, fog);
}
"""

    /** Quarter-resolution pre-pass: R = background, G = fog. Both are low-frequency. */
    const val ATMOS = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBg;
uniform float uHasBg;
uniform float uBgMirror;
uniform vec2 uAspect;
uniform float uTime;
uniform float uMotion;
""" + COMMON + ATMOS_FN + """
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    frag = vec4(atmosBg(screen, aspect, uTime), atmosFog(screen, uTime), 0.0, 1.0);
}
"""

    /**
     * Pass 1, copied from the reference Avee template (amostra_4.viz): four Bars
     * on a Circle path drawn as lines, each with its own audio provider, mirrored.
     * R = body (disc + bars), G = the white lines (black lines cut them).
     * On a medium/strong kick the side bars climb towards the top (the "ear").
     */
    const val MASK = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
// Copy of the reference Avee template's bars: four "Bars/Segments" on a Circle
// path, Segment = Line, each fed by its own Audio Provider (Spectrum2, 52.5-500 Hz
// linear, capture 100 / 131 / 151 / 200 ms), mirrored horizontally, drawn
// white, black, white, black. Silence = just the circle (min height 0.003).
uniform sampler2D uLowHist;   // 96 x 4: one row per provider (100, 131, 151, 200 ms)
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
// 0.9.9.1 P0: 0 = classic ears (approved), 1 = organic ears. Organic per-layer pose
// comes from OrganicEars (CPU, once per frame): A = centre, height, sigmaLead,
// sigmaTrail; B = lean, sharpness.
uniform float uEarMode;
uniform vec4 uEarA[4];
uniform vec2 uEarB[4];

""" + COMMON + """
float layerRaw(float u, float layer) {
    return texture(uLowHist, vec2(clamp(u, 0.0, 1.0), (layer + 0.5) / 4.0)).r;
}
// Rounder tips: a small blur along the circle (7 taps, ~5 bars wide).
float layerAt(float u, float layer) {
    float s = 0.0, w = 0.0;
    for (int k = -3; k <= 3; k++) {
        float g = exp(-float(k * k) / 4.5);
        s += layerRaw(u + float(k) * 0.0085, layer) * g;
        w += g;
    }
    return s / w;
}
// Soft ceiling: the bars grow freely up to ~55% of their room, then ease into a
// stop inside a mostly round limit, never past the frame edge.
float capTop(float R, float top, vec2 dir, vec2 c, float aspect) {
    vec2 room = vec2(dir.x >= 0.0 ? aspect - c.x : aspect + c.x,
                     dir.y >= 0.0 ? 1.0 - c.y : 1.0 + c.y);
    vec2 ad = max(abs(dir), vec2(1e-4));
    float edge = min(room.x / ad.x, room.y / ad.y);
    float round_ = min(aspect, 1.0) * 0.92;
    float limit = min(edge * 0.88, mix(round_, edge * 0.88, 0.35));
    float cap = max(limit - R, 0.02);
    float ext = top - R;
    float knee = 0.55 * cap;
    if (ext <= knee) return top;
    float span = cap - knee;
    return R + knee + span * (1.0 - exp(-(ext - knee) / span));
}
float kickStrength() {
    return uKickAge >= 0.0 ? clamp(uKick * exp(uKickAge / 0.125), 0.0, 1.0) : 0.0;
}
// Instant attack, springy return to rest.
float spring(float age) {
    if (age < 0.0) return 0.0;
    return (1.0 - exp(-age / 0.010)) * exp(-age / 0.20) * (1.0 + 0.25 * sin(18.8 * age) * exp(-age / 0.12));
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    p -= vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float phi = abs(atan(p.x, p.y));      // mirror: 0 top, PI bottom
    float u = phi / PI;                   // path starts at the top
    float aa = 1.6 / uAspect.y;
    float lw = 0.0050;                     // line thickness
    float body = smoothstep(R + aa, R - aa, r);
    float light = 0.0;                     // last line drawn wins (white/black order)
    float tops[4];
    // Medium/strong beat: the bars on the sides rise and climb towards the top
    // like an ear; how high depends on the hit. Each layer follows a bit later.
    float ks = kickStrength();
    float gate = smoothstep(0.30, 0.80, ks);
    float t = uMediaSec;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float v = layerAt(u, fi);
        float age = uKickAge - fi * 0.018;
        float env = spring(age) * gate * ks;
        float climb = smoothstep(0.0, 0.07, max(age, 0.0));      // leaves the middle, goes up
        float centre = mix(1.50, 0.80, climb);
        float earShape = exp(-pow((phi - centre) / 0.30, 2.0));
        float ear = env * earShape * (0.45 + 1.1 * v);
        if (uEarMode > 0.5) {
            // Organic: the profile is sheared along the circle as it extends (a horn
            // that curves towards the top), with a sharp lead and a soft trail.
            vec4 ea = uEarA[i];
            vec2 eb = uEarB[i];
            float e = clamp((r - R) / (R * 1.6), 0.0, 1.5);
            float x = phi + eb.x * e - ea.x;
            float sig = x < 0.0 ? ea.z : ea.w;
            ear = ea.y * exp(-pow(abs(x) / max(sig, 1e-3), eb.y)) * (0.55 + 0.9 * v);
        }
        // The rest of the bars (lower half) wander with the beat, never frozen.
        float low = smoothstep(1.2, 2.2, phi);
        float wander = low * uBeat * (noise(vec2(phi * 2.6 + fi * 1.7, t * 1.8 + fi)) - 0.40) * 0.35;
        float h = max(v + wander * (0.4 + v), 0.0);
        // heightScale 0.85 of the path radius per unit, + 0.003 minimum
        float top = R * (1.0 + 0.012 + 2.1 * uEarLevel * h + 1.7 * uEarLevel * ear);
        top = capTop(R, top, p / max(r, 1e-4), vec2(uOffset.x * aspect, uOffset.y), aspect);
        tops[i] = top;
        body = max(body, smoothstep(top + aa, top - aa, r));
    }
    for (int i = 0; i < 4; i++) {
        float d = abs(r - tops[i]);
        float cover = smoothstep(lw + aa, lw - aa, d);
        float white = (i == 0 || i == 2) ? 1.0 : 0.0;
        light = mix(light, white, cover);
    }
    light *= step(R * 1.004, r);
    float inside = 0.0;
    frag = vec4(body, light, inside, 1.0);
}
"""

    /** Pass 3: the scene in grayscale, graded by the user's gradient at the end. */
    const val COMPOSE = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uMask;
uniform sampler2D uGlow;
uniform sampler2D uBg;
uniform sampler2D uLogoA;
uniform sampler2D uLogoB;
uniform float uHasBg;
uniform float uHasLogoA;
uniform float uHasLogoB;
uniform float uLogoBIsText;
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
uniform float uRainPhase;   // integrated fall distance: only ever grows
uniform float uWindPhase;   // integrated sideways drift: only ever grows
uniform float uSmokeLevel;
uniform float uLogoScale;
uniform float uLogoScaleB;
uniform float uImpact;
uniform float uMotion;
uniform float uLayerOpacity;
uniform float uSpectrumOpacity;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;
uniform sampler2D uAtmos;
uniform float uHasAtmos;
uniform sampler2D uGlowWide;  // 522: wide glow level
uniform float uFlash;   // 526: already comfort-limited by the app
uniform float uBgMirror;
""" + COMMON + ATMOS_FN + """
// Cheap float hash (no integer ops) for the per-pixel rain and dust cells:
// these run 15 times per full-resolution pixel, the integer hash was ~55% of COMPOSE.
float hashFast(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float luma(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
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
    // Low-frequency layers: normally pre-rendered at quarter resolution by the
    // ATMOS pass (same functions, ~1/16 of the noise work); inline as fallback.
    vec2 atm = uHasAtmos > 0.5 ? texture(uAtmos, vUv).rg
                               : vec2(atmosBg(screen, aspect, t), atmosFog(screen, t));
    float g = atm.x * (0.75 + 0.35 * drive);
    g += uSmokeLevel * atm.y * (0.07 + 0.08 * drive + 0.08 * beat);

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
    g += dust * (0.35 + 0.4 * beat);

    // ---------- Rain: always falls one way, faster on the beat ----------
    // Motion comes from integrated phases (uRainPhase / uWindPhase), so a speed
    // change only changes how fast it falls, never its direction.
    float rain = 0.0;
    vec2 dir = normalize(vec2(-0.32, -1.0));
    mat2 rrot = mat2(dir.y, -dir.x, dir.x, dir.y);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float depth = 1.0 - fi * 0.28;                 // near layers fall faster
        vec2 q = rrot * screen * (9.0 + fi * 7.0);
        q.x += uWindPhase * (2.0 + fi);                // gusts push sideways, one way
        q.y += uRainPhase * (7.0 + fi * 3.0) * depth;
        vec2 cell = floor(vec2(q.x, q.y / 6.0));
        float rnd = hashFast(cell + fi * 13.0);
        vec2 f = vec2(fract(q.x), fract(q.y / 6.0));
        float width = 0.035 + 0.03 * depth;
        float lane = 1.0 - smoothstep(0.0, width, abs(f.x - (0.2 + 0.6 * rnd)));
        float len = (0.18 + 0.22 * hashFast(cell + 4.0)) * (0.8 + 0.6 * beat);
        // Bright head, fading tail (motion-blurred drop).
        float body = smoothstep(0.0, len, f.y) * (1.0 - smoothstep(len - 0.02, len, f.y));
        rain += lane * body * step(0.74, rnd) * (0.50 - fi * 0.13);
    }
    g += uRainLevel * rain * (0.5 + 0.5 * drive);

    // ---------- Silhouette: black fill, crisp edge, wide light halo ----------
    float m = texture(uMask, vUv).r;
    float mx = texture(uMask, vUv + vec2(uMaskPixel.x, 0.0)).r - texture(uMask, vUv - vec2(uMaskPixel.x, 0.0)).r;
    float my = texture(uMask, vUv + vec2(0.0, uMaskPixel.y)).r - texture(uMask, vUv - vec2(0.0, uMaskPixel.y)).r;
    float edge = clamp(length(vec2(mx, my)) * 1.6, 0.0, 1.0);
    vec4 maskAll = texture(uMask, vUv);
    float stripeLight = maskAll.g;   // layered contours (Phonk Pulse)
    float sheenLight = maskAll.b;
    // 522 Deep glow: a tight halo plus a wide, soft one (multi-scale falloff),
    // so light spreads naturally instead of a single blurry ring.
    float haloNear = texture(uGlow, vUv).r;
    float haloWide = texture(uGlowWide, vUv).r;
    float halo = clamp(haloNear * 0.80 + haloWide * 0.55, 0.0, 1.2);
    float so = uSpectrumOpacity;
    // Layered ears keep a hint of the scene inside (not a flat black hole).
    float layered = step(0.001, stripeLight + sheenLight);
    g = mix(g, 0.0, m * so * (1.0 - 0.10 * layered));
    // Glow answers the same kick as bars and camera (soft-OR, never additive).
    float glowHit = uKickAge >= 0.0
        ? clamp(uKick * exp(uKickAge / 0.125), 0.0, 1.0) * (1.0 - exp(-uKickAge / 0.008)) * exp(-uKickAge / 0.30)
        : 0.0;
    g += halo * halo * (1.0 - m) * (1.00 + 0.70 * beat + 1.10 * glowHit * uImpact) * so * mix(1.0, 0.65, layered);
    g += edge * (0.65 + 0.35 * beat) * so;

    // Shockwave ring on kicks.
    vec2 p = screen - vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    if (uKickAge >= 0.0 && uKickAge < 0.5) {
        float wave = R * (1.05 + uKickAge * 2.8);
        g += exp(-pow((r - wave) / (0.006 + uKickAge * 0.02), 2.0)) *
             (1.0 - uKickAge / 0.5) * 0.45 * uKick * uImpact * so;
    }

    // ---------- Logos in the disc (diagonal sliced wipe) ----------
    float disc = smoothstep(R + 0.003, R - 0.003, r);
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
    g = mix(g, 0.85 + 0.35 * beat, logo.a * disc);

    // Contrast rim on the disc: thin and bright, in the light colour, so the
    // circle reads against the ears and the halo.
    float rim = exp(-pow((r - R) / 0.0045, 2.0)) * so;
    float rimGlow = exp(-pow((r - R) / 0.018, 2.0)) * 0.25 * so;

    // ---------- Flash + vignette + grade ----------
    g += glowHit * 0.06 * uImpact;
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.55, 1.30, v) * 0.80;
    // Soft shoulder above 0.9: peaks get brighter but never burn to flat white.
    g = g <= 0.9 ? g : 0.9 + 0.7 * (1.0 - exp(-(g - 0.9) / 0.7));
    g = clamp(g, 0.0, 1.6);
    vec3 col = mix(vec3(0.0), uColor2, clamp(g * 2.4, 0.0, 1.0));
    col = mix(col, uColor1, smoothstep(0.28, 0.70, g));
    col = mix(col, uColor0, smoothstep(0.90, 1.40, g));
    // Layered ears and rim go on top of the grade in their own colours:
    // stripes in the core colour, rim in a near-white version of the light one.
    vec3 rimColor = mix(uColor0, vec3(1.0), 0.55);
    col += mix(uColor1, uColor0, 0.30) * stripeLight * (1.15 + 0.6 * beat) * so;
    col += mix(uColor1, uColor0, 0.5) * sheenLight * 0.45 * so;
    col = mix(col, rimColor, clamp(rim * (0.95 + 0.3 * beat), 0.0, 1.0));
    col += rimColor * rimGlow * (0.6 + 0.6 * beat);
    // Flash on the beat: towards the light colour, never past the comfort cap.
    col = mix(col, mix(uColor0, vec3(1.0), 0.5), clamp(uFlash, 0.0, 0.45));
    frag = vec4(col * uLayerOpacity, 1.0);
}
"""

    /** Pass 4: Avee beat post effects over the whole picture. */
    const val POST = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uScene;
uniform vec2 uAspect;
// Per-frame camera, computed once on the CPU (PostCamera.kt).
uniform vec2 uShake;         // offset incl. drift (529 presets, Avee shake)
uniform float uRoll;
uniform float uZoom;
uniform float uAmount;       // radial blur towards the centre
uniform vec2 uSplit;         // 527: RGB split from the musical event
uniform vec2 uVel;           // 521: camera velocity since the last video frame
uniform float uImpactFrame;  // 528: 1 on an impact frame
// Cinema Engine (0.9.30.0): all zero when CinemaMode.OFF (pixel-identical legacy path).
uniform float uCinemaFlare;
uniform vec3 uCinemaFlareColor;
uniform float uCinemaCa;
uniform float uCinemaFilmic;
uniform float uCinemaLetterbox;
uniform float uCinemaDrop;
uniform vec2 uFilmGrade;      // 1.35.0: Cover Stage film grade (style 0 off .. 5), amount
uniform vec4 uFilmTint;       // 1.36.0: Cover Stage colour change over the whole frame (rgb, amount)
uniform vec4 uDrop;           // 1.40.0 drop director: colour drain, light pulse, shockwave strength, shockwave age (s, <0 none)
uniform vec4 uDropTint;       // 1.40.0: colour of the heavy part (rgb, amount)
uniform float uMirror;        // 1.41.0: 1 = beat edit mirror cut (flip left-right)
""" + COMMON + """
// 1.35.0: Cover Stage film grades, over every layer before the letterbox.
vec3 filmGrade(vec3 c, float style) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    if (style < 1.5) {
        // Teal and orange: cool shadows, warm highlights, a soft S-curve.
        vec3 tint = mix(vec3(0.78, 1.0, 1.08), vec3(1.12, 0.97, 0.80), smoothstep(0.12, 0.78, l));
        vec3 g = c * tint;
        return mix(g, smoothstep(0.0, 1.0, g), 0.35);
    } else if (style < 2.5) {
        // Bleach bypass: half the colour, the luma laid over it with hard contrast.
        vec3 d = mix(c, vec3(l), 0.55);
        vec3 ov = l < 0.5 ? 2.0 * d * l : 1.0 - 2.0 * (1.0 - d) * (1.0 - l);
        return clamp((mix(d, ov, 0.6) - 0.5) * 1.15 + 0.53, 0.0, 1.0);
    } else if (style < 3.5) {
        // Noir: black and white, deep blacks, a touch of cool in the shadows.
        float k = smoothstep(0.06, 0.92, l);
        return vec3(k) * mix(vec3(0.94, 0.98, 1.06), vec3(1.0), k);
    } else if (style < 4.5) {
        // Golden hour: warm light, lifted shadows.
        vec3 g = c * vec3(1.10, 1.0, 0.80) + vec3(0.035, 0.018, 0.0);
        return mix(g, smoothstep(0.0, 1.0, g), 0.2);
    }
    // Cold night: blue, darker and a little less saturated.
    vec3 g = mix(c, vec3(l), 0.25) * vec3(0.76, 0.90, 1.16) * 0.88;
    return g + vec3(0.0, 0.01, 0.03) * (1.0 - l);
}


// 528: inverted, hard-contrast frame (After Effects "impact frame").
vec3 impactLook(vec3 c) {
    if (uImpactFrame <= 0.0) return c;
    vec3 inv = 1.0 - c;
    float l = dot(inv, vec3(0.299, 0.587, 0.114));
    vec3 look = clamp((mix(vec3(l), inv, 0.35) - 0.5) * 1.8 + 0.5, 0.0, 1.0);
    return mix(c, look, uImpactFrame);  // 540: the stack amount sets the strength
}
vec3 filmicToneMap(vec3 x) {
    vec3 a = max(x, vec3(0.0));
    return clamp((a * (2.51 * a + 0.03)) / (a * (2.43 * a + 0.59) + 0.14), 0.0, 1.0);
}
vec3 cinemaGrade(vec3 c, vec2 uv) {
    vec3 col = c;
    if (uCinemaFlare > 0.001) {
        vec2 df = uv - vec2(0.5);
        float streakY = exp(-df.y * df.y * 420.0);
        float streakX = exp(-abs(df.x) * (2.8 - 0.9 * uCinemaDrop));
        float core = exp(-dot(df, df) * 48.0);
        vec3 flareCol = mix(uCinemaFlareColor, vec3(1.0), 0.35 * core);
        col += flareCol * (streakY * streakX * 0.72 + core * 0.22) * uCinemaFlare;
    }
    if (uCinemaFilmic > 0.001) {
        col = mix(col, filmicToneMap(col * 1.12), uCinemaFilmic);
    }
    if (uDrop.x > 0.001 || uDrop.y > 0.001) {
        // Build-up: the colour drains and darkens while the light pulses faster.
        float l = dot(col, vec3(0.2126, 0.7152, 0.0722));
        col = mix(col, vec3(l), uDrop.x) * (1.0 - 0.30 * uDrop.x);
        col *= 1.0 + 0.32 * uDrop.y;
    }
    if (uDropTint.a > 0.001) {
        // The heavy part takes the drop style's colour, keeping light and shadow.
        float l = dot(col, vec3(0.2126, 0.7152, 0.0722));
        float lt = max(dot(uDropTint.rgb, vec3(0.2126, 0.7152, 0.0722)), 0.05);
        vec3 colored = clamp(uDropTint.rgb * (l / lt), 0.0, 1.0);
        colored = mix(colored, vec3(1.0), smoothstep(lt, 1.0, l) * 0.5);
        col = mix(col, colored, uDropTint.a);
    }
    if (uFilmTint.a > 0.001) {
        // Same colour change as the stage pass, over every layer.
        float l = dot(col, vec3(0.2126, 0.7152, 0.0722));
        float lt = max(dot(uFilmTint.rgb, vec3(0.2126, 0.7152, 0.0722)), 0.05);
        vec3 colored = clamp(uFilmTint.rgb * (l / lt), 0.0, 1.0);
        colored = mix(colored, vec3(1.0), smoothstep(lt, 1.0, l) * 0.6);
        col = mix(col, colored, uFilmTint.a);
    }
    if (uFilmGrade.x > 0.5 && uFilmGrade.y > 0.001) {
        col = mix(col, filmGrade(clamp(col, 0.0, 1.0), uFilmGrade.x), uFilmGrade.y);
    }
    if (uCinemaLetterbox > 0.001) {
        float edge = min(uv.y, 1.0 - uv.y);
        float mask = smoothstep(uCinemaLetterbox - 0.002, uCinemaLetterbox + 0.002, edge);
        col *= mask;
    }
    return col;
}
void main() {
    vec2 c = vec2(0.5);
    float ar = uAspect.x / max(uAspect.y, 1.0);
    vec2 d0 = vUv - c;
    // Beat edit mirror cut: flip before the camera, so shake and roll keep their screen
    // direction and the Shorts card still follows the background.
    if (uMirror > 0.5) d0.x = -d0.x;
    d0.x *= ar;
    float cr = cos(uRoll), sr = sin(uRoll);
    d0 = mat2(cr, -sr, sr, cr) * d0;
    d0.x /= ar;
    vec2 uv = d0 / uZoom + c + uShake;
    if (uDrop.z > 0.001 && uDrop.w >= 0.0) {
        // Drop shockwave: a ring runs out from the middle and pushes the picture.
        vec2 dq = (vUv - c) * vec2(ar, 1.0);
        float r = length(dq);
        float x = (r - uDrop.w * 1.35) * 10.0;
        float band = exp(-x * x) * (1.0 - smoothstep(0.5, 1.3, uDrop.w));
        uv -= (dq / max(r, 1e-4)) / vec2(ar, 1.0) * band * 0.045 * uDrop.z;
    }
    vec2 split = uSplit + (vUv - c) * (uCinemaCa * 0.018);
    float vlen = length(uVel);
    // Still camera: one sample instead of ten.
    if (uAmount < 0.003 && vlen < 0.003) {
        vec3 one = vec3(texture(uScene, uv + split).r, texture(uScene, uv).g,
                        texture(uScene, uv - split).b);
        frag = vec4(cinemaGrade(impactLook(one), vUv), 1.0);
        return;
    }
    // Velocity-only blur (no zoom hit) needs fewer taps: 4 instead of 10.
    int taps = uAmount < 0.003 ? 4 : 10;
    float last = float(taps - 1);
    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 10; i++) {
        if (i >= taps) break;
        float k = float(i) / last;
        vec2 q = c + (uv - c) * (1.0 - uAmount * k) - uVel * (k - 0.5);
        float w = 1.0 - 0.6 * k;
        acc.r += texture(uScene, q + split).r * w;
        acc.g += texture(uScene, q).g * w;
        acc.b += texture(uScene, q - split).b * w;
        wsum += w;
    }
    frag = vec4(cinemaGrade(impactLook(acc / wsum), vUv), 1.0);
}
"""

    /**
     * Phonk Pulse mask: the 52.5-500 Hz spectrum around the disc, mirrored, but
     * passed through a wide Gaussian so it flows as one liquid shape (no spikes,
     * no drawn "ear" shapes), with slow travelling waves and a jelly ripple
     * after each kick. Same outputs as MASK, so the rest of the pipeline is shared.
     */
    const val MASK_LIQUID = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uLowHist;   // 48 x 4 low spectrum rows (now .. -110 ms)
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

float lowAt(float u, float row) {
    float x = clamp(u, 0.0, 1.0) * (47.0 / 48.0) + 0.5 / 48.0;
    return uHasLow > 0.5 ? texture(uLowHist, vec2(x, (row + 0.5) / 4.0)).r
                         : texture(uBands, vec2(0.06 + clamp(u, 0.0, 1.0) * 0.30, 0.5)).r;
}
// Wide Gaussian over the spectrum: no spikes, only smooth flowing swells.
float smoothSpec(float u, float row) {
    float s = 0.0;
    float w = 0.0;
    for (int i = -4; i <= 4; i++) {
        float k = exp(-float(i * i) / 8.0);
        s += lowAt(u + float(i) * 0.03, row) * k;
        w += k;
    }
    return s / w;
}
// Soft ceiling: the shape grows freely up to ~55% of its room, then eases into
// a stop inside a mostly round limit (never past the frame edge), so
// big drops hit hard without the silhouette swallowing the whole screen.
float capTop(float R, float top, vec2 dir, vec2 c, float aspect) {
    vec2 room = vec2(dir.x >= 0.0 ? aspect - c.x : aspect + c.x,
                     dir.y >= 0.0 ? 1.0 - c.y : 1.0 + c.y);
    vec2 ad = max(abs(dir), vec2(1e-4));
    float edge = min(room.x / ad.x, room.y / ad.y);
    // Mostly round (screen width), a little room to stretch towards the frame:
    // a box-shaped limit would make the silhouette hug all four edges.
    float round_ = min(aspect, 1.0) * 0.92;
    float limit = min(edge * 0.88, mix(round_, edge * 0.88, 0.35));
    float cap = max(limit - R, 0.02);
    float ext = top - R;
    float knee = 0.55 * cap;
    if (ext <= knee) return top;
    float span = cap - knee;
    return R + knee + span * (1.0 - exp(-(ext - knee) / span));
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    p -= vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float phi = abs(atan(p.x, p.y));        // symmetric left/right
    float u = 1.0 - phi / 3.14159265;
    float age = max(uKickAge, 0.0);
    float jelly = uKickAge >= 0.0 ? sin(age * 22.0) * exp(-age * 6.0) * uKick : 0.0;
    float m = 0.0;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float s = smoothSpec(u, fi);
        float h = pow(max(s - 0.06, 0.0) / 0.94, 1.15) * (1.0 - 0.15 * fi);
        // Liquid wobble: slow travelling waves + a jelly ripple after each kick.
        float wave = 0.035 * sin(phi * 3.0 + uBeat * 2.0 + fi * 0.7)
                   + 0.025 * sin(phi * 5.0 - fi * 1.3) * (0.4 + uBeat)
                   + 0.05 * jelly * cos(phi * 4.0);
        float top = R * (1.0 + 2.6 * uEarLevel * h + wave + 0.05 * uBeat);
        top = capTop(R, top, p / max(r, 1e-4), vec2(uOffset.x * aspect, uOffset.y), aspect);
        m = max(m, smoothstep(top + 0.004, top - 0.004, r));
    }
    m = max(m, smoothstep(R + 0.003, R - 0.003, r));
    frag = vec4(m, m, m, 1.0);
}
"""
}
