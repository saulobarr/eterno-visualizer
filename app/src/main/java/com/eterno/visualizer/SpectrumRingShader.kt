package com.eterno.visualizer

/**
 * Spectrum Circular (1.70.0, block 70; deep customization 1.72.0, block 72):
 * an original AveePlayer-style radial spectrum — ONE clean bar system.
 * Mirrored bars around a centre disc (cover, logo, name, SS or none), over
 * a dark background with depth (or pure black, or the blurred cover),
 * discreet dust and a controlled halo. No inner echo, no ear layers, no
 * second spectrum: that stacking was exactly what made the old Spectrum
 * tab read as "barras e bars ao mesmo tempo".
 *
 * Structure studied in the founder's .viz packages (saulobarr/Vizu-Pro,
 * e.g. VizuPro_AfterEffects_Genesis.viz, DarkCyan_BassImpact_Pro.viz):
 * layered compositions — master output, post bloom, background photo/edge
 * light/liquify aura, spectrum bars raw, bars mirrored, rays glow, ambient
 * bokeh particles, centre hero logos, HUD. The bars there are several
 * stacked Bars elements fed by AudioProviders with different capture
 * windows (100-200 ms, ~52-500 Hz linear, smoothed) over a circle, with a
 * minimum bar height so the ring never fully disappears. That stacking is
 * what read as duplicated bars in Eterno, so here the same structure is
 * rebuilt as ONE original bar system (mirrored, minimum height, rays glow
 * behind the bars, bokeh dust, centre identity, title HUD) in a single
 * deterministic pass. No third-party assets, presets or code copied.
 *
 * Block 72 adds the founder's requested power: bar fill that closes the
 * gaps completely (wedge width growing with radius + height smoothed
 * between neighbours, so at 100% the bars merge into one solid breathing
 * ring with no holes), round/straight tips, bars growing out/in/both,
 * sensitivity, attack/fall smoothing, opacity, gradient around the circle,
 * slow rotation, centre size/opacity, background choice and pure-black
 * mode. Defaults reproduce the approved 1.71 look.
 *
 * Block 73: the solid ring is the template default (80 bars, like the
 * founder's approved screenshot and the solid .viz bars) and stays smooth
 * WITHOUT 200+ bars: the height between slot centres is interpolated with
 * a smoothstep (angular interpolation), so the top edge is a continuous
 * curve at 64-96 bars; the count control still reaches 256. Cost: the
 * band smoothing is 3 taps instead of 5 (the band texture is LINEAR, the
 * look is the same), bar sampling only runs in the annulus the bars can
 * reach, and centre identity only inside the disc — the corners and the
 * disc interior skip the expensive part, preview stays fluid and the
 * export draws the identical frame. The centre gains the .viz treatment
 * rebuilt original: two images (main logo + second logo/cover/name) with
 * a constant transition (crossfade/zoom/spin/flip, media-time mix from
 * Kotlin), beat pulse and glow, plus a moderate bass/drop shake offset
 * for the whole ring. No flash, no strobe.
 *
 * All motion is a function of media time + analysed audio (64 bands now,
 * the same bands ~45 ms earlier for peak dots and attack/fall smoothing,
 * kick envelope from the timestamped kick age, rotation from media time),
 * so preview and MP4 build identical frames. Compiled lazily; on driver
 * refusal the renderer falls back to a dark frame with the title, never a
 * crash.
 */
internal object SpectrumRingShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;      // 64 bins, current spectrum
uniform sampler2D uBandsPrev;  // 64 bins, ~45 ms earlier (peak dots, smoothing)
uniform sampler2D uCover;
uniform sampler2D uLogoTex;    // creator logo image (may be empty)
uniform sampler2D uLogo2Tex;   // second centre image (block 73, may be empty)
uniform sampler2D uNameTex;    // centre name text texture
uniform vec2 uCoverCrop;
uniform vec2 uAspect;
uniform float uTime;           // media seconds
uniform float uBeat;
uniform float uKick;           // kick envelope 0..~1.2, media-time based
uniform float uIntensity;
uniform float uCenterY;
uniform float uRadius;
uniform float uMaxReach;
uniform float uBarCount;
uniform float uThickness;      // bar width as a fraction of its slot
uniform float uBarLength;
uniform float uGlow;
uniform float uParticles;
uniform float uBassPunch;
uniform float uMirrored;       // 1 = mirrored halves, 0 = full circle
uniform float uPeakDots;
uniform float uCenterMode;     // 0 disco, 1 cover, 2 logo, 3 SS, 4 none
uniform float uHasCover;
uniform float uHasLogo;
uniform float uHasName;
uniform float uLogoAspect;
uniform float uLogoPeriod;
uniform float uDetail;         // 0 = ECO preview (skip fine dust layer)
uniform vec3 uColor0;          // primary bar colour
uniform vec3 uColor1;          // support colour (halo, background depth)
uniform vec3 uColorTip;        // bar tip colour
uniform vec3 uColorGlow;       // glow colour around the bars
uniform vec3 uColorGradient;   // second colour of the around-ring gradient
uniform float uCenterScale;    // centre disc size, separate from the ring
uniform float uFill;           // 0 spaced bars, 1 fully closed solid ring
uniform float uRoundTips;      // 1 rounded tips, 0 straight tips
uniform float uDirection;      // 0 out, 1 in, 2 both sides
uniform float uSensitivity;
uniform float uAttack;         // 1 instant rise (approved look)
uniform float uFall;           // 0 drops as before, 1 glides down slowly
uniform float uBarOpacity;
uniform float uGlowOpacity;
uniform float uMinHeight;
uniform float uGradientAmount; // 0 one colour, 1 full gradient around
uniform float uRotate;         // ring rotation in radians, from media time
uniform float uBgMode;         // 0 depth, 1 pure black, 2 blurred cover
uniform float uCenterOpacity;
uniform vec2 uShakeOffset;     // bass/drop shake, media-time (block 73)
uniform float uTwoLogos;       // 1 = two centre images alternating
uniform float uSecondSource;   // 0 second logo, 1 cover, 2 name
uniform float uHasLogo2;
uniform float uLogo2Aspect;
uniform float uLogoMix;        // 0 main image, 1 second image
uniform float uLogoTransStyle; // 0 crossfade, 1 zoom, 2 spin, 3 flip
uniform float uLogoPulseScale; // beat pulse of the centre images
uniform float uLogoGlowAmt;    // halo around the centre images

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
    for (int i = 0; i < 3; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec2(17.1, 9.2);
        a *= 0.5;
    }
    return v;
}
float bandAt(sampler2D tex, float u) {
    // Lows at the top meeting point, highs at the bottom: a gentle power
    // curve gives the low bands a little more room, like a music spectrum.
    float m = pow(clamp(u, 0.0, 1.0), 0.88);
    return texture(tex, vec2(m * (63.0 / 64.0) + 0.5 / 64.0, 0.5)).r;
}
float bandSmooth(sampler2D tex, float u) {
    // 3 taps (block 73): the band texture is LINEAR, so hardware already
    // interpolates between bins; the wider 5-tap version cost 40% more
    // band samples per pixel for the same smooth reading.
    float s = bandAt(tex, u) * 1.0
        + (bandAt(tex, u - 0.007) + bandAt(tex, u + 0.007)) * 0.73;
    return s / 2.46;
}
float heightOf(float v) {
    return pow(clamp((v * uSensitivity - 0.030) / 0.97, 0.0, 1.0), 1.22);
}
vec4 logoSample(sampler2D tex, vec2 p, float halfWidth, float aspectFix) {
    vec2 uv = vec2(p.x / halfWidth, -p.y / (halfWidth * aspectFix)) * 0.5 + 0.5;
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec4(0.0);
    return texture(tex, uv);
}
float sdSeg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
}
// Stylised S as a stroked polyline, in a -1..1 box (same drawing as the
// Paredao centre module, the channel's crowned SS monogram).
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
vec3 neonStroke(float d, float width, vec3 col, float energy) {
    float core = 1.0 - smoothstep(width * 0.35, width * 0.75, d);
    float body = 1.0 - smoothstep(width * 0.75, width * 1.25, d);
    float halo = exp(-max(d - width, 0.0) * 9.0);
    return (vec3(1.0) * core * 0.9 + col * body * 1.15 + col * halo * 0.38) * energy;
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    float t = uTime;
    float kick = clamp(uKick, 0.0, 1.2) * uBassPunch;
    vec2 p = screen - vec2(0.0, uCenterY) - uShakeOffset;
    float r = length(p);
    float aa = 2.2 / max(uAspect.y, 1.0);
    // The disc breathes on the bass: a punch you feel, not a flash.
    float R = uRadius * (1.0 + 0.030 * kick);
    float discR = R * clamp(uCenterScale, 0.4, 1.7);

    // ---------- Background: depth, pure black, or blurred cover ----------
    float bgDepth = uBgMode > 0.5 && uBgMode < 1.5 ? 0.0
        : (uBgMode > 1.5 ? 0.35 : 1.0);
    vec3 col = vec3(0.012, 0.014, 0.026) * bgDepth;
    if (uBgMode > 1.5 && uHasCover > 0.5) {
        // Wide-tap blur of the cover, darkened, behind everything.
        vec2 buv = vec2(vUv.x, 1.0 - vUv.y);
        vec3 blurred = vec3(0.0);
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) {
                blurred += texture(uCover,
                    clamp(buv + vec2(float(i), float(j)) * 0.035, 0.001, 0.999)).rgb;
            }
        }
        col = blurred / 25.0 * (0.42 + 0.08 * uBeat);
    }
    float haloBg = exp(-r * 1.55);
    col += uColor1 * haloBg * (0.10 + 0.07 * uBeat + 0.10 * kick) * bgDepth;
    if (bgDepth > 0.01) {
        float smoke = fbm(screen * vec2(0.9, 1.25) + vec2(t * 0.030, -t * 0.018));
        col += uColor1 * smoothstep(0.45, 0.85, smoke) * 0.045
            * (0.6 + 0.4 * uIntensity) * bgDepth;
    }
    // Soft floor of light under the ring, so the disc floats over something.
    float floorGlow = exp(-pow((screen.y - (uCenterY - R - 0.34)) / 0.16, 2.0))
        * exp(-abs(screen.x) * 1.4);
    col += uColor1 * floorGlow * (0.05 + 0.05 * uBeat) * bgDepth;

    // ---------- Discreet rising dust ----------
    if (uParticles > 0.001) {
        float dust = 0.0;
        int layers = uDetail > 0.5 ? 2 : 1;
        for (int i = 0; i < 2; i++) {
            if (i >= layers) break;
            float fi = float(i);
            float zoom = 11.0 + fi * 7.0;
            vec2 sp = screen * zoom;
            sp.y += t * (0.22 + fi * 0.14);
            sp.x += sin(t * 0.3 + fi * 2.0) * 0.15;
            vec2 cell = floor(sp);
            float rnd = hash21(cell + fi * 23.0);
            vec2 f = fract(sp) - 0.5;
            float tw = 0.55 + 0.45 * sin(t * (1.6 + rnd * 2.0) + rnd * 31.0);
            dust += step(0.90, rnd) * exp(-dot(f, f) * 110.0) * tw * (1.0 - fi * 0.4);
        }
        col += mix(uColor1, vec3(1.0), 0.45) * dust * uParticles
            * (0.16 + 0.14 * uBeat) * smoothstep(0.10, 0.45, r);
    }

    // ---------- The bars: one system, mirrored, fillable to a solid ring ----------
    float arc = uMirrored > 0.5 ? PI : 2.0 * PI;
    float phi = atan(p.x, p.y);                    // 0 at top, clockwise
    float gap = 0.020;
    float y0 = R + gap;
    float fill = clamp(uFill, 0.0, 1.0);
    float glowAmt = uGlow * clamp(uGlowOpacity, 0.0, 1.0);
    float barMask = 0.0;
    vec3 barCol = uColor0;
    vec3 glowAdd = vec3(0.0);
    float v = 0.0;
    float vPrev = 0.0;
    float h = 0.0;
    float dx = 0.0;
    float halfW = 0.006;
    // Cost guard (block 73): outward bars only exist in an annulus around
    // the ring (plus a glow margin). Corners and the disc interior skip
    // the band sampling entirely; inward/both keep the full path.
    float maxExt = (uMinHeight * 0.06 + uMaxReach * uBarLength)
        * (1.0 + 0.07 * kick);
    bool nearBars = uDirection >= 0.5 ||
        (r > y0 - 0.12 && r < y0 + maxExt + 0.28);
    if (nearBars) {
        float phiB = mod(phi - uRotate + PI, 2.0 * PI) - PI;
        float u = uMirrored > 0.5 ? abs(phiB) / PI : fract(phiB / (2.0 * PI));
        float slot = u * uBarCount;
        float bf = fract(slot) - 0.5;
        float uc = (floor(slot) + 0.5) / uBarCount;
        float vNow = bandSmooth(uBands, uc);
        vPrev = bandSmooth(uBandsPrev, uc);
        // Attack/fall smoothing against the bands of ~45 ms ago. Defaults
        // (attack 1, fall 0) pass vNow through untouched: the approved look.
        v = vNow >= vPrev
            ? mix(vPrev, vNow, 0.15 + 0.85 * clamp(uAttack, 0.0, 1.0))
            : mix(vPrev, vNow, 1.0 - 0.90 * clamp(uFall, 0.0, 1.0));
        float hC = heightOf(v);
        // Angular interpolation (block 73): the height between slot
        // centres follows a smoothstep curve through the neighbour
        // heights, so the solid ring's top edge is continuous and smooth
        // at 64-96 bars — no 200+ bars needed for a closed, liso ring.
        float stepU = 1.0 / uBarCount;
        float hL = heightOf(bandSmooth(uBands, uc - stepU));
        float hR = heightOf(bandSmooth(uBands, uc + stepU));
        float bt = bf + 0.5;                       // 0..1 across the slot
        float hInterp = bt < 0.5
            ? mix(mix(hL, hC, 0.5), hC, smoothstep(0.0, 0.5, bt))
            : mix(hC, mix(hC, hR, 0.5), smoothstep(0.5, 1.0, bt));
        h = mix(hC, hInterp, fill);
        float ext = (uMinHeight * 0.06 + h * uMaxReach * uBarLength)
            * (1.0 + 0.07 * kick);
        // Radial span by direction: out, in, or split across the ring.
        float rIn = y0;
        float rOut = y0 + ext;
        if (uDirection > 0.5 && uDirection < 1.5) {
            rIn = max(y0 - ext, 0.04);
            rOut = y0;
        } else if (uDirection > 1.5) {
            rIn = max(y0 - ext * 0.5, 0.04);
            rOut = y0 + ext * 0.5;
        }
        // Soft ceiling: outward tips ease before the frame edge, never clip.
        if (uDirection < 0.5 || uDirection > 1.5) {
            vec2 dir = p / max(r, 1e-4);
            vec2 room = vec2(aspect,
                             dir.y >= 0.0 ? 1.0 - uCenterY : 1.0 + uCenterY);
            float edge = min(room.x / max(abs(dir.x), 1e-4),
                             room.y / max(abs(dir.y), 1e-4)) * 0.94;
            float cap = max(edge - y0, 0.03);
            float knee = 0.62 * cap;
            float outExt = rOut - y0;
            if (outExt > knee) {
                float span = cap - knee;
                rOut = y0 + knee + span * (1.0 - exp(-(outExt - knee) / span));
            }
        }
        // Bar width: constant physical width when spaced; as fill rises the
        // width becomes a wedge (proportional to radius) slightly wider than
        // its slot, so neighbouring bars overlap and every gap closes.
        float slotArc = arc / uBarCount;
        dx = abs(bf) * slotArc * r;
        halfW = slotArc * 0.5 * mix(R * clamp(uThickness, 0.05, 1.0),
                                           r * 1.04, fill);
        float dy;
        if (uDirection > 0.5 && uDirection < 1.5) {
            dy = r - clamp(r, rIn, rOut - halfW * 0.4);
        } else if (uDirection > 1.5) {
            dy = r - clamp(r, rIn, rOut);
        } else {
            dy = r - clamp(r, rIn + halfW * 0.4, rOut);
        }
        float capsuleSdf = length(vec2(dx, dy)) - halfW;
        vec2 boxQ = vec2(dx - halfW, max(rIn - r, r - rOut));
        float boxSdf = length(max(boxQ, 0.0)) + min(max(boxQ.x, boxQ.y), 0.0);
        float sdf = mix(boxSdf, capsuleSdf, clamp(uRoundTips, 0.0, 1.0));
        barMask = (1.0 - smoothstep(-aa, aa, sdf)) * clamp(uBarOpacity, 0.0, 1.0);
        float along = clamp((r - rIn) / max(rOut - rIn, 1e-4), 0.0, 1.0);
        barCol = mix(uColor0 * 0.72, uColor0, smoothstep(0.0, 0.55, along));
        barCol = mix(barCol, uColorTip, smoothstep(0.70, 1.0, along));
        // Gradient between the bar colour and a second colour around the circle.
        float gradT = clamp(uGradientAmount, 0.0, 1.0) * (0.5 + 0.5 * cos(phi));
        barCol = mix(barCol, uColorGradient, gradT);
        barCol *= 0.82 + 0.45 * h + 0.18 * kick;
        // Controlled glow: a tight halo hugging each bar, nothing blooming out.
        float barGlow = exp(-max(sdf, 0.0) * 46.0) * (1.0 - barMask);
        glowAdd = mix(uColorGlow, uColor0, 0.5) * barGlow * glowAmt
            * (0.16 + 0.30 * h + 0.16 * kick);
        // Rays glow behind the bars (the .viz "spectrum rays" layer, rebuilt):
        // a wider, fainter wedge that only wakes on loud bands.
        float rays = exp(-max(sdf, 0.0) * 13.0) * (1.0 - barMask)
            * smoothstep(R, R + uMaxReach * 0.9, r);
        glowAdd += uColorGlow * rays * glowAmt * (0.05 * h + 0.05 * kick);
    }
    // Outward bars sit behind the disc; inward/both draw over its edge.
    if (uDirection < 0.5) {
        col += glowAdd;
        col = mix(col, barCol, barMask);
    }

    // ---------- Centre disc ----------
    float noCenter = uCenterMode > 3.5 ? 1.0 : 0.0;
    float disc = (1.0 - smoothstep(discR - aa, discR + aa, r)) * (1.0 - noCenter);
    float sheen = pow(0.5 + 0.5 * cos(phi * 2.0 - t * 0.45), 5.0);
    vec3 discCol = mix(vec3(0.010, 0.011, 0.020), vec3(0.045, 0.048, 0.075),
        clamp(1.0 - r / max(discR, 1e-4), 0.0, 1.0));
    discCol += uColor1 * sheen * (0.05 + 0.05 * uBeat);
    discCol += uColor1 * exp(-r * 3.2) * 0.05;
    if (uCenterMode > 0.5 && uCenterMode < 1.5 && uHasCover > 0.5) {
        vec2 cuv = p / (2.0 * discR) * uCoverCrop + 0.5;
        cuv.y = 1.0 - cuv.y;
        vec3 cover = texture(uCover, clamp(cuv, 0.001, 0.999)).rgb;
        discCol = cover * (0.92 + 0.10 * uBeat) + uColor1 * sheen * 0.05;
    }
    col = mix(col, discCol, disc * clamp(uCenterOpacity, 0.0, 1.0));
    // Identity inside the disc: logo and name alternate (disco mode), the
    // creator logo alone, or the crowned SS. Cover mode keeps the cover
    // clean; no-centre mode draws nothing here. Only sampled inside the
    // disc (block 73 cost guard); the old path is untouched when the
    // two-image centre is off, so saved projects open identical.
    if (r < discR + 0.02 &&
        (uCenterMode < 0.5 || (uCenterMode > 1.5 && uCenterMode < 2.5))) {
        vec3 idCol = mix(vec3(0.92), uColorTip, 0.18);
        if (uTwoLogos > 0.5) {
            // Two centre images with a constant transition (block 73),
            // the .viz hero-logo pair rebuilt original. Real colours for
            // logo/cover/second logo; the written name stays tinted.
            float m = clamp(uLogoMix, 0.0, 1.0);
            vec2 q = p / max(uLogoPulseScale, 0.5);
            vec2 qa = q;
            vec2 qb = q;
            float aFade = 1.0 - m;
            float bFade = m;
            if (uLogoTransStyle > 0.5 && uLogoTransStyle < 1.5) {
                // Zoom: outgoing grows past, incoming comes from far.
                qa = q / (1.0 + 0.45 * m);
                qb = q / (0.55 + 0.45 * m);
            } else if (uLogoTransStyle > 1.5 && uLogoTransStyle < 2.5) {
                // Spin: both turn through the hand-over.
                float aAng = m * PI * 0.5;
                float bAng = (m - 1.0) * PI * 0.5;
                qa = mat2(cos(aAng), -sin(aAng), sin(aAng), cos(aAng)) * q;
                qb = mat2(cos(bAng), -sin(bAng), sin(bAng), cos(bAng)) * q;
                aFade = 1.0 - smoothstep(0.15, 0.85, m);
                bFade = smoothstep(0.15, 0.85, m);
            } else if (uLogoTransStyle > 2.5) {
                // Flip: squeeze to an edge at the midpoint, swap, reopen.
                float flipS = cos(m * PI);
                vec2 qf = vec2(q.x / max(abs(flipS), 0.06), q.y);
                qa = qf;
                qb = qf;
                float edgeFade = smoothstep(0.0, 0.14, abs(flipS));
                aFade = (m < 0.5 ? 1.0 : 0.0) * edgeFade;
                bFade = (m < 0.5 ? 0.0 : 1.0) * edgeFade;
            }
            // Main image: creator logo, name as fallback.
            vec4 aTex = uHasLogo > 0.5
                ? logoSample(uLogoTex, qa, discR * 1.55,
                      1.0 / max(uLogoAspect, 0.2))
                : logoSample(uNameTex, qa, discR * 1.72, 0.5) * uHasName;
            vec4 aCol = uHasLogo > 0.5 ? aTex : vec4(idCol, aTex.a);
            // Second image: second logo, cover disc, or written name,
            // each with a sensible fallback so the centre never empties.
            vec4 bCol;
            if (uSecondSource < 0.5 && uHasLogo2 > 0.5) {
                bCol = logoSample(uLogo2Tex, qb, discR * 1.55,
                    1.0 / max(uLogo2Aspect, 0.2));
            } else if (uSecondSource < 1.5 && uHasCover > 0.5) {
                vec2 cuv = qb / (2.0 * discR) * uCoverCrop + 0.5;
                cuv.y = 1.0 - cuv.y;
                vec3 cover = texture(uCover,
                    clamp(cuv, 0.001, 0.999)).rgb;
                float coverA = 1.0 - smoothstep(discR * 0.97, discR,
                    length(qb));
                bCol = vec4(cover, coverA);
            } else {
                vec4 nameTex = logoSample(uNameTex, qb, discR * 1.72, 0.5)
                    * uHasName;
                bCol = vec4(idCol, nameTex.a);
            }
            vec4 identity = vec4(
                (aCol.rgb * aCol.a * aFade + bCol.rgb * bCol.a * bFade)
                    / max(aCol.a * aFade + bCol.a * bFade, 1e-4),
                clamp(aCol.a * aFade + bCol.a * bFade, 0.0, 1.0));
            // Glow: the same images sampled a touch larger, halo only.
            if (uLogoGlowAmt > 0.001) {
                vec4 aHalo = uHasLogo > 0.5
                    ? logoSample(uLogoTex, q * 0.92, discR * 1.55,
                          1.0 / max(uLogoAspect, 0.2))
                    : logoSample(uNameTex, q * 0.92, discR * 1.72, 0.5)
                        * uHasName;
                float halo = max(aHalo.a * aFade - identity.a, 0.0);
                col += uColor1 * halo * uLogoGlowAmt * 0.55
                    * (0.7 + 0.5 * kick) * disc
                    * clamp(uCenterOpacity, 0.0, 1.0);
            }
            col = mix(col, identity.rgb * (0.92 + 0.16 * uBeat),
                identity.a * disc * clamp(uCenterOpacity, 0.0, 1.0));
        } else {
            float period = max(uLogoPeriod, 1.0);
            float cycle = mod(t, period * 2.0);
            float useName = step(period, cycle);
            vec4 logoTex = logoSample(uLogoTex, p, discR * 1.55,
                1.0 / max(uLogoAspect, 0.2)) * uHasLogo;
            vec4 nameTex = logoSample(uNameTex, p, discR * 1.72, 0.5) * uHasName;
            vec4 identity;
            if (uCenterMode > 1.5) {
                identity = logoTex;
                if (uHasLogo < 0.5) identity = nameTex;
            } else if (uHasLogo < 0.5) {
                identity = nameTex;
            } else if (uHasName < 0.5) {
                identity = logoTex;
            } else {
                float trans = clamp(mod(cycle, period) / 0.45, 0.0, 1.0);
                float diag = (p.x * 0.8 + p.y) / (discR * 2.2) + 0.5;
                float reveal = smoothstep(trans * 1.4 - 0.24, trans * 1.4 - 0.16, diag);
                vec4 cur = mix(logoTex, nameTex, useName);
                vec4 prev = mix(nameTex, logoTex, useName);
                identity = mix(cur, prev, reveal * (1.0 - step(0.999, trans)));
            }
            col = mix(col, idCol * (0.88 + 0.20 * uBeat),
                identity.a * disc * clamp(uCenterOpacity, 0.0, 1.0));
        }
    } else if (r < discR + 0.02 &&
        uCenterMode > 2.5 && uCenterMode < 3.5) {
        // Crowned SS monogram, the channel identity, drawn procedurally.
        vec2 cp = p / max(discR, 1e-4);
        vec2 sp = vec2(cp.x, cp.y + 0.14) / 0.66;
        float d = min(sdS((sp - vec2(-0.42, 0.0)) / 0.52),
                      sdS((sp - vec2(0.42, 0.0)) / 0.52)) * 0.52;
        vec3 grad = mix(uColor0, uColor1, clamp(cp.y * 0.6 + 0.5, 0.0, 1.0));
        float energy = (0.85 + 0.45 * kick) * max(glowAmt, 0.25);
        col += neonStroke(d * 0.66, 0.085, grad, energy)
            * disc * clamp(uCenterOpacity, 0.0, 1.0);
        vec2 kp = (cp - vec2(0.0, 0.56)) / vec2(0.40, 0.17);
        col += neonStroke(sdCrown(kp) * 0.17, 0.045, uColor0, energy)
            * disc * clamp(uCenterOpacity, 0.0, 1.0);
    }
    // Inward/both bars over the disc edge, still one system.
    if (uDirection >= 0.5) {
        col += glowAdd * (1.0 - barMask);
        col = mix(col, barCol, barMask);
    }
    // Optional held-peak dots (off by default): one dot per bar, from the
    // bands of a moment ago, so a hit leaves a small marker that glides down.
    if (uPeakDots > 0.5 && nearBars) {
        float pv = max(v, vPrev);
        float ph = heightOf(pv);
        float pExt = uMinHeight * 0.06 + ph * uMaxReach * uBarLength;
        float pR = uDirection > 0.5 && uDirection < 1.5
            ? max(y0 - pExt - 0.030, 0.03)
            : y0 + (uDirection > 1.5 ? pExt * 0.5 : pExt) + 0.030;
        float dotR = max(halfW, 0.006) * 0.72;
        float dotMask = 1.0 - smoothstep(dotR, dotR + aa * 1.5,
            length(vec2(dx, r - pR)));
        col = mix(col, uColorTip, dotMask * 0.85 * clamp(uBarOpacity, 0.0, 1.0));
    }
    // Inner hairline + bright rim: the disc edge the bars grow from. With
    // no centre, the rim stays on the ring itself as the bars' base line.
    float rimR = mix(discR, R, noCenter);
    float innerLine = exp(-pow((r - discR * 0.925) / 0.0035, 2.0)) * disc;
    col += uColor1 * innerLine * (0.22 + 0.18 * uBeat)
        * clamp(uCenterOpacity, 0.0, 1.0);
    float rim = exp(-pow((r - rimR) / 0.0042, 2.0));
    vec3 rimCol = mix(uColor0, vec3(1.0), 0.35);
    col = mix(col, rimCol, clamp(rim * (0.85 + 0.35 * kick), 0.0, 1.0)
        * mix(clamp(uCenterOpacity, 0.0, 1.0), 1.0, noCenter));
    col += rimCol * exp(-pow((r - rimR) / 0.020, 2.0)) * glowAmt
        * (0.10 + 0.14 * uBeat + 0.16 * kick);

    // ---------- Vignette + gentle grade (no flash, ever) ----------
    float vig = length(screen / vec2(aspect, 1.0) * vec2(0.92, 0.78));
    col *= 1.0 - smoothstep(0.62, 1.32, vig) * 0.72 * bgDepth;
    col = col / (1.0 + col * 0.16);
    frag = vec4(col, 1.0);
}
"""
}
