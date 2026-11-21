package com.eterno.visualizer

/**
 * Feline Reborn (item 636) — the approved Feline kept untouched, with its own
 * renderer built on the same four-pass idea:
 *
 *  1. MASK   (half res)  the disc, the reactive ears (classic or organic) **plus
 *                        a dense 64-bin radial spectrum**, mirrored, with an inner
 *                        echo of the same spectrum 131 ms earlier. Channels:
 *                        R = silhouette, G = bar light, B = kick shockwave/rays,
 *                        A = bar energy.
 *  2. blur   (quarter)   the light halo, unchanged from Feline.
 *  3. COMPOSE (full)     background, fog, dust, rain, silhouette, colored bars,
 *                        shockwave, kick rays, disc sheen, logos, grain, grade.
 *  4. POST   (full)      Feline's beat post effects (zoom, radial blur, shake,
 *                        RGB split, impact frames) are shared verbatim.
 *
 * All motion is a function of media time + analyzed audio, so preview and the
 * exported MP4 build identical frames. No state is allocated per frame.
 */
internal object FelineRebornShader {
    /**
     * Drop envelope shared by the renderer: a fast hit and a long exhale, so
     * the collapse reads on the drop and the release is visible.
     */
    val DROP_RESPONSE = MusicEventBus.Response(attackMs = 20f, releaseMs = 850f)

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

    /** Same background/fog functions as Feline: one atmosphere, two scenes. */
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
     * Pass 2b for the Reborn (Rodada B): same contract as Feline's ATMOS
     * (R = background luminance, G = fog) but with selectable scenery —
     * the shared atmosphere, a perspective floor grid with tunnel rings, or
     * a parallax starfield. Drawn at quarter resolution like the original.
     */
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
uniform float uBgMode;   // 0 = atmosphere, 1 = grid, 2 = stars
uniform float uBeat;

""" + COMMON + ATMOS_FN + """
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    float t = uTime;
    vec2 mirrored = vec2(abs(screen.x), screen.y);
    // A chosen photo is kept underneath, dimmed, so the scenery reads on top.
    float field = atmosBg(screen, aspect, t) * (uBgMode > 0.5 ? 0.45 : 1.0);
    float haze = atmosFog(screen, t) * (uBgMode > 0.5 ? 0.55 : 1.0);

    if (uBgMode > 0.5 && uBgMode < 1.5) {
        // ---------- Perspective floor grid + tunnel rings ----------
        float horizon = -0.08;
        float yy = mirrored.y - horizon;
        if (yy < 0.0) {
            float d = 1.0 / max(-yy, 1e-3);
            vec2 gp = vec2(mirrored.x * d * 0.55, d * 0.90 + t * 0.30 * uMotion);
            vec2 gf = abs(fract(gp) - 0.5);
            float grid = smoothstep(0.46, 0.50, max(gf.x, gf.y));
            float reach = exp(-max(-yy, 0.0) * 2.6);
            field += grid * reach * (0.30 + 0.35 * uBeat);
        }
        field += exp(-pow((mirrored.y - horizon) / 0.05, 2.0)) * 0.16;
        // Rings expanding away from the disc, like a receding tunnel.
        float rr = length(vec2(mirrored.x, mirrored.y + 0.04));
        float ring = pow(0.5 + 0.5 * cos(rr * 16.0 - t * 1.5 * uMotion), 12.0);
        field += ring * smoothstep(0.18, 0.40, rr) * (1.0 - smoothstep(1.15, 1.65, rr))
                 * (0.22 + 0.20 * uBeat);
        haze += 0.05;
    } else if (uBgMode > 1.5) {
        // ---------- Parallax starfield ----------
        float stars = 0.0;
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float zoom = 26.0 - fi * 7.0;
            vec2 sp = mirrored * zoom + vec2(t * (0.05 + fi * 0.04) * uMotion, 0.0);
            vec2 cell = floor(sp);
            float rnd = hash21(cell + fi * 41.0);
            vec2 f = fract(sp) - 0.5;
            float twinkle = 0.55 + 0.45 * sin(t * (1.5 + rnd * 2.5) + rnd * 30.0);
            stars += step(0.935, rnd) * exp(-dot(f, f) * 48.0) * twinkle * (1.0 - fi * 0.20);
        }
        float nebula = fbm(mirrored * 1.6 + vec2(t * 0.02, -t * 0.015));
        field += stars * (0.25 + 0.20 * uBeat) + nebula * 0.10;
        haze += nebula * 0.10;
    }
    frag = vec4(field, haze, 0.0, 1.0);
}
"""

    /**
     * Pass 3b (Rodada D): a full-resolution effects layer over the composed
     * Reborn — glass distortion, sliced RGB glitch and rising embers. It reads
     * the composed frame and copies it forward, so the pipeline stays the same
     * four passes when every amount is zero (the renderer skips the pass).
     */
    const val FX = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uSrc;
uniform vec2 uAspect;
uniform float uTime;
uniform float uMediaSec;
uniform float uBeat;
uniform float uKick;
uniform float uDistort;
uniform float uGlitch;
uniform float uEmbers;
uniform vec3 uEmberColor;
// Nova-style layer (opt-in): six-fold mirror, travelling light and tape lines.

""" + COMMON + """
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 uv = vUv;

    // ---------- 1. Glass: gentle barrel plus a travelling wave ----------
    if (uDistort > 0.001) {
        vec2 c = uv - 0.5;
        float r2 = dot(c, c);
        float streak = sin(uv.y * 21.99 + uTime * 2.2) * sin(uv.x * 15.7 - uTime * 1.5);
        c *= 1.0 + uDistort * (0.12 * r2 - 0.04);
        c += vec2(streak * 0.0025, streak * 0.0018) * uDistort * (0.6 + 0.6 * uBeat);
        uv = clamp(c + 0.5, 0.001, 0.999);
    }

    // ---------- 2. Glitch: sliced displacement plus RGB split ----------
    vec2 split = vec2(0.0);
    if (uGlitch > 0.001) {
        float lane = floor(uv.y * 46.0);
        float rnd = hash21(vec2(lane, floor(uTime * 14.0)));
        float gate = step(1.0 - 0.10 * uGlitch - 0.22 * uGlitch * uKick, rnd);
        uv.x += (rnd - 0.5) * 0.06 * uGlitch * gate;
        vec2 block = floor(uv * vec2(12.0, 22.0));
        float brnd = hash21(block + floor(uMediaSec * 6.0));
        uv.x += (brnd - 0.5) * 0.02 * uGlitch * step(0.86, brnd);
        split = vec2(0.004 * uGlitch * (0.4 + gate), 0.0);
    }
    vec3 col;
    if (split.x > 0.0001) {
        col.r = texture(uSrc, clamp(vec2(uv.x + split.x, uv.y), 0.0, 1.0)).r;
        col.g = texture(uSrc, clamp(uv, 0.0, 1.0)).g;
        col.b = texture(uSrc, clamp(vec2(uv.x - split.x, uv.y), 0.0, 1.0)).b;
    } else {
        col = texture(uSrc, clamp(uv, 0.0, 1.0)).rgb;
    }

    // ---------- 3. Embers: two rising layers in cell space ----------
    if (uEmbers > 0.001) {
        vec2 screen = (vUv - 0.5) * 2.0;
        screen.x *= aspect;
        float ember = 0.0;
        for (int i = 0; i < 2; i++) {
            float fi = float(i);
            float zoom = 9.0 + fi * 5.0;
            vec2 sp = screen * zoom;
            sp.y += uTime * (0.55 + fi * 0.35);
            vec2 cell = floor(sp);
            float rnd = hash21(cell + fi * 17.0);
            vec2 f = fract(sp) - 0.5;
            float drift = 0.35 * sin(uTime * (0.8 + rnd) + rnd * 20.0);
            float d = length(vec2(f.x - drift * 0.4, f.y * 0.65));
            float spark = step(0.90, rnd) * exp(-d * d * 90.0);
            float tw = 0.55 + 0.45 * sin(uTime * (2.5 + rnd * 4.0) + rnd * 33.0);
            ember += spark * tw * (1.0 - fi * 0.35);
        }
        // Fade in as they rise, so nothing appears at the bottom edge.
        float rise = smoothstep(-1.0, 0.6, screen.y);
        col += uEmberColor * ember * uEmbers * rise * (0.55 + 0.45 * uKick) * 1.4;
    }

    frag = vec4(col, 1.0);
}
"""

    /**
     * Pass 1. Feline's silhouette (disc + ears, both ear modes) with a dense
     * mirrored spectrum drawn on top of it, plus the kick shockwave.
     */
    const val MASK = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uLowHist;   // 96 x 4: rows at 100, 131, 151, 200 ms
uniform float uHasLow;
uniform sampler2D uBands;     // 64 bins of the current spectrum
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uEarLevel;
uniform float uBeat;
uniform float uKick;
uniform float uKickAge;
uniform float uIntensity;
uniform float uMediaSec;
uniform float uThickness;     // bar width, from the editor's Espessura control
uniform float uEarMode;       // 0 = classic ears, 1 = organic ears
uniform vec4 uEarA[4];
uniform vec2 uEarB[4];
uniform float uShape;         // 0 = bars, 1 = continuous wave, 2 = dots
uniform float uPeak;          // 1 = held peak line above the bands
uniform float uDrop;          // 0..1 collapse on an analyzed drop

""" + COMMON + """
// Soft ceiling shared with Feline: bars ease into a round limit near the frame.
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
    return (1.0 - exp(-age / 0.010)) * exp(-age / 0.20) *
           (1.0 + 0.25 * sin(18.8 * age) * exp(-age / 0.12));
}
float bandAt(float u) {
    return texture(uBands, vec2(clamp(u, 0.0, 1.0) * (63.0 / 64.0) + 0.5 / 64.0, 0.5)).r;
}
// Five taps: hides the 64-bin steps without turning the bars into a blob.
float bandSmooth(float u) {
    float s = 0.0;
    float w = 0.0;
    for (int k = -2; k <= 2; k++) {
        float g = exp(-float(k * k) / 2.6);
        s += bandAt(u + float(k) * 0.0075) * g;
        w += g;
    }
    return s / w;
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
    float aa = 1.6 / uAspect.y;
    float body = smoothstep(R + aa, R - aa, r);
    float tips = 0.0;
    float energy = 0.0;

    // ---------- Dense mirrored radial spectrum (64 bins over 180°) ----------
    // One spectrum, three readings (uShape): sliced bars (default), a
    // continuous mirrored wave, or one energy node per band.
    float barShape = step(uShape, 0.5);
    float dotShape = step(1.5, uShape);
    float bu = u * 64.0;
    float bi = floor(bu);
    float bf = fract(bu) - 0.5;
    float bw = 0.20 + 0.28 * clamp(uThickness, 0.0, 1.0);
    float barMask = 1.0 - smoothstep(bw, bw + 0.16, abs(bf));
    float uc = clamp((bi + 0.5) / 64.0, 0.0, 1.0);
    float v = bandSmooth(uc);
    // Same bands sampled without steps: the wave and the dots use this curve.
    float vc = bandSmooth(u);
    float h = pow(clamp(v - 0.035, 0.0, 1.0), 1.25);
    float hc = pow(clamp(vc - 0.035, 0.0, 1.0), 1.25);
    float bandH = mix(hc, h, barShape);
    float shapeMask = mix(1.0, barMask, barShape);
    // Shoulders carry more height than the very top and bottom: Feline's shape.
    float shoulder = 0.55 + 0.45 * smoothstep(0.25, 1.0, abs(sin(phi)));
    // Slow travelling ripple so quiet passages keep breathing.
    float ripple = 0.020 * sin(phi * 5.0 - uMediaSec * 1.4) * (0.25 + 0.75 * uBeat);
    // Drop: the whole spectrum pulls into the disc, then springs back out.
    float dropPull = 1.0 - 0.82 * clamp(uDrop, 0.0, 1.0);
    float ext = (0.030 + 2.15 * uEarLevel * bandH * shoulder + ripple) * R * dropPull;
    float top = R + max(ext, 0.0);
    top = capTop(R, top, p / max(r, 1e-4), vec2(uOffset.x * aspect, uOffset.y), aspect);
    float cover = smoothstep(top + aa, top - aa, r) * shapeMask;
    // Nodes: round dots centred on each band at its own height.
    float slot = PI / 64.0 * max(top, R);
    vec2 node = vec2(abs(bf) * slot, r - top);
    float dotR = (0.30 + 0.16 * clamp(uThickness, 0.0, 1.0)) * slot;
    float dotMask = 1.0 - smoothstep(dotR, dotR + aa * 2.0, length(node));
    cover = mix(cover, dotMask, dotShape);
    body = max(body, cover);
    float capW = 0.010 + 0.012 * clamp(uThickness, 0.0, 1.0);
    tips = max(tips, exp(-pow((r - top) / capW, 2.0)) * shapeMask * (1.0 - dotShape));
    tips = max(tips, dotMask * dotShape * 0.60);
    energy = max(energy, bandH * mix(shapeMask, dotMask, dotShape));

    // ---------- Held peak line (uPeak) ----------
    // The 131 ms history row is a free peak-hold: the line sits at the loudest
    // of now and a moment ago, just above the bars, and glides back down.
    if (uPeak > 0.5 && dotShape < 0.5) {
        float pv = uHasLow > 0.5 ? texture(uLowHist, vec2(uc, 1.5 / 4.0)).r : v;
        float pc = uHasLow > 0.5 ? texture(uLowHist, vec2(u, 1.5 / 4.0)).r : vc;
        float peakRaw = barShape > 0.5 ? max(v, pv) : max(vc, pc);
        float peakH = pow(clamp(peakRaw - 0.035, 0.0, 1.0), 1.25);
        float pTop = R + (0.030 + 2.15 * uEarLevel * peakH * shoulder + 0.030) * R * dropPull;
        pTop = capTop(R, pTop, p / max(r, 1e-4), vec2(uOffset.x * aspect, uOffset.y), aspect);
        float peakMask = mix(1.0, barMask, barShape);
        tips = max(tips, exp(-pow((r - pTop) / (capW * 1.5), 2.0)) * peakMask * 0.75);
        energy = max(energy, peakH * peakMask * 0.60);
    }

    // ---------- Inner echo: the same spectrum 131 ms earlier ----------
    float v2 = uHasLow > 0.5 ? texture(uLowHist, vec2(uc, 1.5 / 4.0)).r : v;
    float e2 = pow(clamp(v2 - 0.04, 0.0, 1.0), 1.3) * (0.45 + 0.55 * shoulder);
    float inner = R - (0.014 + 0.52 * uEarLevel * e2) * R;
    float echo = smoothstep(inner + aa, inner - aa, r) *
                 smoothstep(R * 0.30, R * 0.48, r) * barMask * 0.55;
    tips = max(tips, echo);

    // ---------- Ears on the kick, layered over the spectrum ----------
    float ks = kickStrength();
    float gate = smoothstep(0.30, 0.80, ks);
    float t = uMediaSec;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float age = uKickAge - fi * 0.018;
        float env = spring(age) * gate * ks;
        float climb = smoothstep(0.0, 0.07, max(age, 0.0));
        float centre = mix(1.50, 0.80, climb);
        float earShape = exp(-pow((phi - centre) / 0.30, 2.0));
        float ear = env * earShape * (0.45 + 1.1 * v);
        if (uEarMode > 0.5) {
            vec4 ea = uEarA[i];
            vec2 eb = uEarB[i];
            float e = clamp((r - R) / (R * 1.6), 0.0, 1.5);
            float x = phi + eb.x * e - ea.x;
            float sig = x < 0.0 ? ea.z : ea.w;
            ear = ea.y * exp(-pow(abs(x) / max(sig, 1e-3), eb.y)) * (0.55 + 0.9 * v);
        }
        float eTop = R * (1.0 + 0.012 + 1.70 * uEarLevel * ear);
        eTop = capTop(R, eTop, p / max(r, 1e-4),
            vec2(uOffset.x * aspect, uOffset.y), aspect);
        body = max(body, smoothstep(eTop + aa, eTop - aa, r));
        tips = max(tips, exp(-pow((r - eTop) / capW, 2.0)) * 0.6);
    }

    // ---------- Kick shockwave + rays (glow channel) ----------
    float shock = 0.0;
    if (uKickAge >= 0.0 && uKickAge < 0.55) {
        float wave = R * (1.04 + uKickAge * 2.6);
        shock = exp(-pow((r - wave) / (0.008 + uKickAge * 0.03), 2.0)) *
                (1.0 - uKickAge / 0.55) * uKick;
        float rays = pow(max(cos(phi * 4.0 - uKickAge * 3.0), 0.0), 18.0);
        shock += rays * exp(-r * 4.5) * (1.0 - uKickAge / 0.55) * uKick * 0.75;
    }
    // Drop: a clean ring leaves the disc while the bands are pulled in.
    if (uDrop > 0.01) {
        float dr = R * (1.02 + 0.45 * uDrop);
        shock = max(shock, exp(-pow((r - dr) / (0.006 + 0.014 * uDrop), 2.0)) * uDrop);
    }
    frag = vec4(body, clamp(tips, 0.0, 1.0), clamp(shock, 0.0, 1.0),
        clamp(energy, 0.0, 1.0));
}
"""

    /**
     * Pass 3. Everything Feline composes, plus the colors of the new geometry:
     * per-angle palette on the bars, tinted shockwave, kick rays, a rotating
     * sheen inside the disc and a fine film grain.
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
uniform float uFloor;   // Rodada B: 1 = reflect the visual on the floor
uniform vec3 uAccentColor; // Rodada C: fourth stop, mixed over the palette
uniform float uAccent;     // 0 = approved palette untouched
uniform float uHue;        // 0 = no hue drift
// 0.9.22.0: layer effects (founder 21/11) — each one touches a single layer.
uniform float uMirror;     // background-only kaleidoscope (the spectrum stays clean)
uniform float uScan;       // VHS on the background only
uniform float uSweep;      // light sweep over the logos/name only
uniform vec3 uSweepColor;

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
// Rodrigues rotation around the grey axis: a uniform, cheap hue shift.
// Deterministic, so preview and MP4 still build the same frame.
vec3 hueRotate(vec3 c, float a) {
    const vec3 k = vec3(0.57735026919);
    float ca = cos(a);
    return c * ca + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - ca);
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    float t = uTime;
    float beat = uBeat;
    float drive = clamp(uIntensity, 0.0, 1.0);

    // ---------- Background + fog ----------
    // VHS wobble and tracking band move only the background lookup.
    vec2 bgUv = vUv;
    float track = 0.0;
    if (uScan > 0.001) {
        float line = floor(vUv.y * uAspect.y * 0.5);
        bgUv.x += (hashFast(vec2(line, floor(uMediaSec * 30.0))) - 0.5) * 0.004 * uScan;
        float trackY = 1.0 - fract(uMediaSec * 0.11);
        track = exp(-pow((vUv.y - trackY) * 38.0, 2.0));
        bgUv.x += track * 0.014 * uScan * (hashFast(vec2(floor(vUv.y * 160.0), floor(uMediaSec * 24.0))) - 0.3);
    }
    vec2 atm = uHasAtmos > 0.5 ? texture(uAtmos, clamp(bgUv, 0.001, 0.999)).rg
                               : vec2(atmosBg(screen, aspect, t), atmosFog(screen, t));
    // Background-only kaleidoscope, centred on the disc and turning slowly in media
    // time: the scene behind becomes a mandala while the spectrum and logos stay clean.
    if (uMirror > 0.001 && uHasAtmos > 0.5) {
        vec2 centre = vec2(0.5) + vec2(uOffset.x, uOffset.y) * 0.5;
        vec2 c = (bgUv - centre) * vec2(aspect, 1.0);
        float kr = length(c);
        float ka = atan(c.y, c.x) + uMediaSec * 0.06;
        float wedge = 1.0471976;                       // 2π / 6
        float folded = abs(mod(ka, wedge) - wedge * 0.5);
        vec2 k = vec2(cos(folded), sin(folded)) * kr;
        vec2 kuv = clamp(k / vec2(aspect, 1.0) + centre, 0.001, 0.999);
        atm = mix(atm, texture(uAtmos, kuv).rg, uMirror);
    }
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

    // ---------- Rain (integrated phases: it always falls the same way) ----------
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

    // ---------- VHS on the background only (before the spectrum goes on top) ----------
    if (uScan > 0.001) {
        float roll = fract(vUv.y + uMediaSec * 0.05);
        float lines = 0.5 + 0.5 * sin(roll * 940.0);
        g *= 1.0 - uScan * 0.38 * lines;
        g *= 1.0 - uScan * 0.08 * (0.5 + 0.5 * sin(vUv.y * 7.0 + uMediaSec * 2.3));
        g += track * uScan * (0.10 + 0.12 * hashFast(vec2(floor(vUv.x * 220.0), floor(uMediaSec * 30.0))));
    }

    // ---------- Silhouette, edge, two-level halo ----------
    vec4 maskAll = texture(uMask, vUv);
    float m = maskAll.r;
    float barLight = maskAll.g;
    float shock = maskAll.b;
    float energy = maskAll.a;
    float mx = texture(uMask, vUv + vec2(uMaskPixel.x, 0.0)).r - texture(uMask, vUv - vec2(uMaskPixel.x, 0.0)).r;
    float my = texture(uMask, vUv + vec2(0.0, uMaskPixel.y)).r - texture(uMask, vUv - vec2(0.0, uMaskPixel.y)).r;
    float edge = clamp(length(vec2(mx, my)) * 1.9, 0.0, 1.0);
    float haloNear = texture(uGlow, vUv).r;
    float haloWide = texture(uGlowWide, vUv).r;
    float halo = clamp(haloNear * 0.80 + haloWide * 0.55, 0.0, 1.2);
    float so = uSpectrumOpacity;
    g = mix(g, 0.0, m * so);
    float glowHit = uKickAge >= 0.0
        ? clamp(uKick * exp(uKickAge / 0.125), 0.0, 1.0) *
          (1.0 - exp(-uKickAge / 0.008)) * exp(-uKickAge / 0.30)
        : 0.0;
    g += halo * halo * (1.0 - m) * (1.00 + 0.70 * beat + 1.20 * glowHit * uImpact) * so;
    g += edge * (0.65 + 0.35 * beat) * so;

    // ---------- Floor reflection (Reborn, Rodada B) ----------
    // Cheap mirror: silhouette and halo just above the horizon are sampled
    // again below it, squashed and fading. No extra pass, no extra target.
    if (uFloor > 0.001) {
        float horizon = 0.5 + uOffset.y * 0.5 - 0.13 * uScale;
        if (vUv.y < horizon) {
            float depth = horizon - vUv.y;
            float mirrorY = horizon - depth * 0.85;
            vec2 ruv = vec2(vUv.x, mirrorY);
            float rm = texture(uMask, ruv).r;
            float rg = texture(uGlow, ruv).r;
            float fade = exp(-depth * 6.5) * smoothstep(0.0, 0.015, depth);
            float wet = 0.78 + 0.22 * noise(vec2(vUv.x * 55.0, vUv.y * 16.0 + t * 0.4));
            float refl = (rm * 0.45 + rg * 0.85) * fade * wet * uFloor;
            g += refl * (0.60 + 0.40 * beat) * so;
        }
    }

    vec2 p = screen - vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    float ang = atan(p.x, p.y);
    float disc = smoothstep(R + 0.003, R - 0.003, r);

    // ---------- Shockwave ring ----------
    g += shock * (0.55 + 0.9 * energy) * so;

    // ---------- Rotating sheen inside the disc ----------
    float sheen = pow(0.5 + 0.5 * cos(ang * 2.0 - t * 0.55), 5.0);
    g += disc * sheen * (0.035 + 0.05 * beat);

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
    g = mix(g, 0.85 + 0.35 * beat, logo.a * disc);
    // Light sweep across the logo/name only: a narrow band with a soft halo.
    float logoSweep = 0.0;
    if (uSweep > 0.001) {
        float travel = fract(uMediaSec * 0.22) * 1.7 - 0.35;
        float axis = (p.x * 0.78 + p.y * 0.44) / (R * 2.3) + 0.5;
        float d = axis - travel;
        logoSweep = (exp(-d * d * 140.0) + 0.28 * exp(-d * d * 9.0)) * logo.a * disc * uSweep;
    }

    // ---------- Rim ----------
    float rim = exp(-pow((r - R) / 0.0045, 2.0)) * so;
    float rimGlow = exp(-pow((r - R) / 0.018, 2.0)) * 0.25 * so;

    // ---------- Flash, vignette, grade ----------
    g += glowHit * 0.06 * uImpact;
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.55, 1.30, v) * 0.80;
    g = g <= 0.9 ? g : 0.9 + 0.7 * (1.0 - exp(-(g - 0.9) / 0.7));
    g = clamp(g, 0.0, 1.6);
    vec3 col = mix(vec3(0.0), uColor2, clamp(g * 2.4, 0.0, 1.0));
    col = mix(col, uColor1, smoothstep(0.28, 0.70, g));
    col = mix(col, uColor0, smoothstep(0.90, 1.40, g));

    // ---------- Slow hue drift (Rodada C) ----------
    // Two incommensurate sines, both in media time: long takes keep moving
    // without ever touching the geometry.
    if (uHue > 0.001) {
        col = hueRotate(col, uHue * (0.55 * sin(t * 0.13) + 0.25 * sin(t * 0.041 + 2.1)));
    }

    // ---------- Colored geometry on top of the grade ----------
    // Bars take the palette by energy and drift by angle, so the ring reads as
    // one flowing object instead of a single flat color.
    vec3 barCol = mix(uColor2, uColor1, smoothstep(0.0, 0.75, energy));
    barCol = mix(barCol, uColor0, smoothstep(0.55, 1.0, barLight));
    float drift = 0.5 + 0.5 * cos(ang * 2.0 + t * 0.35);
    barCol = mix(barCol, mix(uColor1, uColor0, 0.5), 0.25 * drift);
    // Rodada C: the accent stop lands on the loudest geometry only, so the
    // base palette stays readable underneath.
    if (uAccent > 0.001) {
        vec3 accent = uHue > 0.001
            ? hueRotate(uAccentColor, uHue * 0.6 * sin(t * 0.09 + 0.7))
            : uAccentColor;
        float hot = smoothstep(0.30, 1.0, max(energy, barLight));
        barCol = mix(barCol, accent, clamp(uAccent * hot, 0.0, 0.85));
    }
    col += barCol * barLight * (0.85 + 0.55 * beat) * so;

    // Shockwave and rays in the light color, white-hot at the crest.
    vec3 shockCol = mix(uColor1, vec3(1.0), 0.35 + 0.45 * shock);
    if (uAccent > 0.001) shockCol = mix(shockCol, uAccentColor, uAccent * 0.55 * shock);
    col += shockCol * shock * (0.35 + 0.55 * beat) * so;

    // Rust-colored sheen inside the disc, kept subtle so logos stay readable.
    col += mix(uColor1, uColor0, 0.35) * disc * sheen * (0.06 + 0.10 * beat);

    // Rim and its glow, in a near-white version of the light color.
    vec3 rimColor = mix(uColor0, vec3(1.0), 0.55);
    col = mix(col, rimColor, clamp(rim * (0.95 + 0.3 * beat), 0.0, 1.0));
    col += rimColor * rimGlow * (0.6 + 0.6 * beat);

    col += uSweepColor * logoSweep * (0.85 + 0.55 * uKick);

    // ---------- Fine film grain (midtones only) ----------
    float grain = hashFast(floor(screen * uAspect.y * 0.9) + floor(t * 24.0)) - 0.5;
    float grainLuma = dot(col, vec3(0.299, 0.587, 0.114));
    col += grain * 0.045 * smoothstep(0.02, 0.25, grainLuma) *
           (1.0 - smoothstep(0.72, 1.0, grainLuma));

    col = mix(col, mix(uColor0, vec3(1.0), 0.5), clamp(uFlash, 0.0, 0.45));
    frag = vec4(col * uLayerOpacity, 1.0);
}
"""
}
