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

    /** Pass 1: white where the bars/disc are. R = union mask. */
    const val MASK = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uLowHist;   // 48 x 4: rows = now, -35 ms, -70 ms, -110 ms
uniform float uHasLow;
uniform sampler2D uBands;     // fallback 64-band spectrum
uniform vec2 uAspect;
uniform vec2 uOffset;
uniform float uScale;
uniform float uEarLevel;
uniform float uBeat;
""" + COMMON + """
float lowAt(float u, float row) {
    if (uHasLow > 0.5) {
        float x = clamp(u, 0.0, 1.0) * (47.0 / 48.0) + 0.5 / 48.0;
        return texture(uLowHist, vec2(x, (row + 0.5) / 4.0)).r;
    }
    return texture(uBands, vec2(0.06 + clamp(u, 0.0, 1.0) * 0.30, 0.5)).r;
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
    float phi = abs(atan(p.x, p.y));          // mirrored: 0 top, PI bottom
    float u = 1.0 - phi / PI;                 // Avee circle starts at the bottom
    // Sampled per bar like Avee's 300-sample Bars, but solid (no gaps): the
    // gaps only produced moire inside the silhouette after edge detection.
    float bars = 150.0;
    float uq = (floor(u * bars) + 0.5) / bars;
    float m = 0.0;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        // Gate: quiet content stays near the disc, real peaks tower (Avee bars).
        float v = lowAt(uq, fi);
        float h = pow(max(v - 0.10, 0.0) / 0.90, 1.35) * (1.0 - 0.12 * fi);
        float top = R * (0.98 + 4.6 * uEarLevel * h + 0.04 * uBeat);
        top = capTop(R, top, p / max(r, 1e-4), vec2(uOffset.x * aspect, uOffset.y), aspect);
        float inside = smoothstep(top + 0.004, top - 0.004, r) * step(R * 0.9, r);
        m = max(m, inside);
    }
    m = max(m, smoothstep(R + 0.003, R - 0.003, r));
    frag = vec4(m, 0.0, 0.0, 1.0);   // G/B: no layered contours in Feline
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
""" + COMMON + """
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

    // ---------- Background: mirrored, dark, light from above ----------
    float bg;
    vec2 mirrored = vec2(abs(screen.x), screen.y);
    if (uHasBg > 0.5) {
        vec2 size = vec2(textureSize(uBg, 0));
        float imgAspect = size.x / max(size.y, 1.0);
        vec2 cover = aspect > imgAspect ? vec2(1.0, imgAspect / aspect) : vec2(aspect / imgAspect, 1.0);
        vec2 pan = vec2(0.0, sin(t * 0.05) * 0.03 * uMotion);
        vec2 uv = (mirrored / vec2(aspect, 1.0) * 0.46 + pan) * cover + 0.5;
        uv.y = 1.0 - uv.y;
        bg = luma(textureLod(uBg, uv, 1.5).rgb) * 0.55;
    } else {
        // Procedural: smoky mirrored folds + soft beams from the top centre.
        vec2 q = mirrored * vec2(1.4, 1.0) + vec2(0.0, -t * 0.03 * uMotion);
        float folds = fbm(q * 1.8 + vec2(fbm(q * 0.9 + t * 0.02), 0.0) * 1.5);
        float beams = exp(-pow(mirrored.x * 2.2 - 0.35 * (1.0 - screen.y), 2.0) * 3.0)
                    * smoothstep(-0.6, 1.0, screen.y);
        bg = folds * 0.17 + beams * 0.12 + 0.01;
    }
    float g = bg * (0.75 + 0.35 * drive);

    // ---------- Soft fog (never flat blobs) ----------
    vec2 fp = screen * vec2(0.9, 1.3) + vec2(t * 0.06, t * 0.02) * (0.5 + 0.5 * uMotion);
    float fog = fbm(fp + vec2(fbm(fp * 0.7 + t * 0.03), 0.0));
    g += uSmokeLevel * smoothstep(0.50, 0.85, fog) * (0.07 + 0.08 * drive + 0.08 * beat);

    // ---------- Dust specks drifting up ----------
    float dust = 0.0;
    for (int i = 0; i < 2; i++) {
        float fi = float(i);
        vec2 dp = screen * (14.0 + fi * 10.0) + vec2(fi * 7.3, t * (0.5 + fi * 0.4));
        vec2 cell = floor(dp);
        float rnd = hash21(cell + fi * 31.0);
        vec2 f = fract(dp) - vec2(hash21(cell + 3.0), hash21(cell + 9.0));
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
        float rnd = hash21(cell + fi * 13.0);
        vec2 f = vec2(fract(q.x), fract(q.y / 6.0));
        float width = 0.035 + 0.03 * depth;
        float lane = 1.0 - smoothstep(0.0, width, abs(f.x - (0.2 + 0.6 * rnd)));
        float len = (0.18 + 0.22 * hash21(cell + 4.0)) * (0.8 + 0.6 * beat);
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
    float halo = texture(uGlow, vUv).r;
    float so = uSpectrumOpacity;
    // Layered ears keep a hint of the scene inside (not a flat black hole).
    float layered = step(0.001, stripeLight + sheenLight);
    g = mix(g, 0.0, m * so * (1.0 - 0.10 * layered));
    g += halo * halo * (1.0 - m) * (1.00 + 1.80 * beat) * so * mix(1.0, 0.65, layered);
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
    g += beat * beat * 0.10 * uImpact;
    float v = length(screen / vec2(aspect, 1.0) * vec2(0.9, 0.75));
    g *= 1.0 - smoothstep(0.55, 1.30, v) * 0.80;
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
uniform float uMediaSec;
uniform float uBeat;
uniform float uKick;
uniform float uImpact;
uniform float uMotion;
uniform float uTime;
""" + COMMON + """
void main() {
    float beat = uBeat * uImpact;
    // Avee BeatRandomShake: a new random offset every video frame.
    float seed = floor(uMediaSec * 30.0);
    vec2 jolt = vec2(hash21(vec2(seed, 11.0)), hash21(vec2(seed, 23.0))) * 2.0 - 1.0;
    vec2 shake = jolt * 0.012 * beat;
    vec2 drift = vec2(sin(uTime * 0.21), cos(uTime * 0.17)) * 0.004 * uMotion;
    float zoom = 1.0 + 0.10 * beat + 0.03 * uKick * uImpact;
    vec2 c = vec2(0.5);
    vec2 uv = (vUv - c) / zoom + c + shake + drift;
    // Radial motion blur towards the centre, sized by the beat.
    float amount = 0.12 * beat;
    vec2 split = jolt * 0.006 * beat;
    vec3 acc = vec3(0.0);
    float wsum = 0.0;
    for (int i = 0; i < 10; i++) {
        float k = float(i) / 9.0;
        vec2 q = c + (uv - c) * (1.0 - amount * k);
        float w = 1.0 - 0.6 * k;
        acc.r += texture(uScene, q + split).r * w;
        acc.g += texture(uScene, q).g * w;
        acc.b += texture(uScene, q - split).b * w;
        wsum += w;
    }
    frag = vec4(acc / wsum, 1.0);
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
        s += lowAt(u + float(i) * 0.017, row) * k;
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
// Signed distance to an ellipse with semi-axes ab (good approximation).
float sdEllipse(vec2 q, vec2 ab) {
    float k0 = length(q / ab);
    float k1 = length(q / (ab * ab));
    return k0 * (k0 - 1.0) / max(k1, 1e-5);
}
float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
// Average energy of a slice of the low spectrum for one lag row.
float band(float u0, float u1, float row) {
    float acc = 0.0;
    for (int k = 0; k < 6; k++) acc += lowAt(mix(u0, u1, (float(k) + 0.5) / 6.0), row);
    return acc / 6.0;
}
// The classic visualizer silhouette: a disc with two big ears up and two small
// ones down (left/right mirrored). Each ear is a smooth ellipse whose size
// follows the music; lag rows give the nested light contours.
float earShape(vec2 p, float R, float row, float grow) {
    vec2 q = vec2(abs(p.x), p.y);                       // mirror left/right
    float up = band(0.0, 0.40, row);                     // bass drives the top ears
    float low = band(0.40, 0.85, row);                   // low-mids drive the bottom ones
    float eu = clamp(pow(max(up - 0.05, 0.0) / 0.95, 0.9) * 1.7 * uEarLevel, 0.0, 1.0);
    float el = clamp(pow(max(low - 0.05, 0.0) / 0.95, 0.9) * 1.8 * uEarLevel, 0.0, 1.0);
    float age = max(uKickAge, 0.0);
    float jelly = uKickAge >= 0.0 ? sin(age * 20.0) * exp(-age * 7.0) * uKick : 0.0;
    eu = clamp(eu + 0.06 * jelly + 0.04 * uBeat, 0.0, 1.05) + grow;
    el = clamp(el + 0.05 * jelly + 0.03 * uBeat, 0.0, 1.05) + grow;
    // Top ear: from the drawing, centre ~1.2R out at 46 degrees, ~0.95R x 0.6R.
    float au = radians(44.0);
    vec2 cu = vec2(cos(au), sin(au)) * R * (0.78 + 0.55 * eu);
    vec2 abu = R * vec2(0.66 + 0.40 * eu, 0.44 + 0.22 * eu);
    float dU = sdEllipse(rot(au) * (q - cu), abu);
    // Bottom ear: centre ~0.93R out at -40 degrees, ~0.55R x 0.4R.
    float al = radians(-40.0);
    vec2 cl = vec2(cos(al), sin(al)) * R * (0.66 + 0.40 * el);
    vec2 abl = R * vec2(0.42 + 0.20 * el, 0.31 + 0.12 * el);
    float dL = sdEllipse(rot(al) * (q - cl), abl);
    float dDisc = length(p) - R;
    float k = 0.10 * R;                                  // soft join with the disc
    return smin(smin(dDisc, dU, k), dL, k);
}
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    p -= vec2(uOffset.x * aspect, uOffset.y);
    float R = 0.25 * uScale;
    float r = length(p);
    //   R = black body (union)   G = light contours   B = sheen inside the edge
    float m = 0.0;
    float stripes = 0.0;
    float d0 = 1.0;
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        // Older rows a touch bigger: parallel contours, like the references.
        float d = earShape(p, R, fi, fi * 0.07);
        if (i == 0) d0 = d;
        m = max(m, smoothstep(0.004, -0.004, d));
        float w = 0.0042 + 0.0012 * fi;
        float line = exp(-pow(d / w, 2.0));
        float offDisc = smoothstep(R * 1.01, R * 1.06, r);   // no contour on the bare disc
        stripes = max(stripes, line * offDisc * (1.0 - 0.2 * fi));
    }
    m = max(m, smoothstep(R + 0.003, R - 0.003, r));
    float inside = -d0;
    float sheen = smoothstep(0.0, 0.010, inside) * exp(-max(inside, 0.0) / (0.20 * R))
                * smoothstep(R * 1.02, R * 1.10, r);
    frag = vec4(m, stripes, sheen, 1.0);
}
"""
}
