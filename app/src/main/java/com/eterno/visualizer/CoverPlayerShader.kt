package com.eterno.visualizer

/**
 * Shorts player pass (1.13.0). 1.17.0: drawn after the POST at the frame's full size,
 * so the cover and the names are never resampled; the POST camera (shift, roll, zoom)
 * is applied here, so the card still moves with it. Output is premultiplied alpha
 * (blend ONE, ONE_MINUS_SRC_ALPHA); the black backdrop is the stage's own clear.
 *
 * Design space q: frame-height units around the card centre, divided by uScale.
 * Every animated input is a uniform computed from media time on the CPU
 * ([CoverPlayerMath], [CoverReact]), so preview and MP4 match. No derivatives:
 * edges use the pixel size, so nothing depends on control flow.
 */
internal object CoverPlayerShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uCover;     // mipmapped cover art (row 0 = top)
uniform sampler2D uBlur;      // the cover pre-blurred (square space, y up)
uniform sampler2D uSpec;      // 64x1 spectrum, red channel
uniform sampler2D uText;      // CoverPlayerText atlas, 4 rows, row 0 = top
uniform vec2 uAspect;         // frame size in pixels
uniform vec2 uCoverCrop;
uniform float uCoverTexels;   // shortest side of the cover texture, px
uniform int uStyle;           // 1 Prévia 30s, 2 vidro, 3 cápsula
uniform float uScale;         // design unit in frame heights
uniform float uOffsetY;       // card centre height
uniform float uCompact;       // 1 = tall frame arrangement
uniform vec2 uCamShake;       // the POST camera: shift (uv), roll, zoom
uniform float uCamRoll;
uniform float uCamZoom;
uniform float uLetterbox;     // Cinema Engine bars (screen edge share), as in the POST
uniform vec4 uTint;           // 1.36.0: colour change rgb, amount (cover art)
uniform vec4 uFilmTint;       // 1.36.0: colour change over the whole card (rgb, amount)
uniform vec2 uFilmGrade;      // 1.36.0: Cover Stage film grade over the card (style, amount)
uniform vec2 uSheen;          // 1.36.0: light passing over the card's cover (amount, position 0..1)
uniform vec3 uAccent;
uniform float uTime;          // media seconds
uniform float uShow;          // stage intro/outro fade
uniform float uIntro;         // player opening 0..1
uniform float uKick;          // continuous reaction 0..~1.4
uniform float uGlitch;        // glitch drive 0..1 (vidro)
uniform float uMotion;        // how lively the tape and the ribbon are
uniform float uControls;      // 1 = buttons, ring and clocks
uniform float uBadge30;       // 1 = badge digits in the ring (on by default)
uniform float uBadgeValue;    // badge number 0..999 (30 by default)
uniform float uBadgeSize;     // badge digit size multiplier
uniform vec3 uBadgeColor;     // badge digit colour
uniform float uFrameScale;    // 1.78.0 whole-template composite scale (AA compensation)
uniform float uProgress;      // song progress 0..1
uniform float uElapsed;       // seconds
uniform float uTotal;         // song length, seconds
uniform float uTape[48];      // Prévia 30s bar levels 0..1
uniform float uTapeShift;     // scroll phase of one bar 0..1
uniform float uBars;          // Prévia 30s: 1 = bars on the tape, 0 = only the window filling
uniform float uRedBars;       // 1.64.0: size of the two accent bands, 1 = approved look
uniform float uTemplateScale; // 1.64.0: whole-template zoom, 1 = approved look
uniform vec4 uRowA;           // text width / height per atlas row (row 3 = one glyph cell)
uniform vec4 uRowW;           // share of the atlas width per row
uniform vec2 uOutline;        // Efeitos 2.0 liquid outline round the cover: amount, wave size
uniform float uBorderMode;    // block 81: 0 infinito (straight lines), 1 circular (closed)
uniform vec4 uExtra;          // its colour, w = 1: the cover tint
uniform vec3 uExtraDrive;     // effect time (s), kick drive (0..~1.4), bass (0..1)
uniform vec3 uTilt3;          // 1.42.0 Player 3D: yaw, pitch (rad), breath scale
uniform vec4 uFx3;            // glass lens, mirrored floor, edge spectrum, trail (0/1)
uniform vec2 uCamVel;         // the POST camera smear (screen uv), for the trail
uniform sampler2D uScene;     // the frame under the card (copied before this pass), lens only

const float PI = 3.14159265;
float pq;                     // one pixel in design units (on the card plane)
float pq0;                    // one screen pixel in design units, before the 3D tilt
float gHalfW;                 // half the frame width in design units
float gZoomS;                 // design units -> frame heights on screen (scale x camera zoom)
vec3 gFrost;                  // glass style: the frosted backdrop, once per pixel (not per card tap)
vec2 Pf;                      // frame point

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
float sdSeg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0);
    return length(pa - ba * h);
}
// Equilateral triangle with its tip at +y.
float sdTri(vec2 p, float r) {
    const float k = 1.7320508;
    p.x = abs(p.x) - r;
    p.y = p.y + r / k;
    if (p.x + k * p.y > 0.0) p = vec2(p.x - k * p.y, -k * p.x - p.y) / 2.0;
    p.x -= clamp(p.x, -2.0 * r, 0.0);
    return -length(p) * sign(p.y);
}
float fillq(float d) { return clamp(0.5 - d / pq, 0.0, 1.0); }
float strokeq(float d, float w) { return fillq(abs(d) - w * 0.5); }
vec4 over(vec4 dst, vec3 c, float a) {
    a = clamp(a, 0.0, 1.0);
    return vec4(mix(dst.rgb, c, a), a + dst.a * (1.0 - a));
}
vec2 coverUv(vec2 uv) {
    uv = (uv - 0.5) * uCoverCrop + 0.5;
    return vec2(uv.x, 1.0 - uv.y);
}
// 1.36.0: same colour change as the stage pass (keeps light and shade).
vec3 tintColor(vec3 c, vec4 tint) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float lt = max(dot(tint.rgb, vec3(0.2126, 0.7152, 0.0722)), 0.05);
    vec3 colored = clamp(tint.rgb * (l / lt), 0.0, 1.0);
    colored = mix(colored, vec3(1.0), smoothstep(lt, 1.0, l) * 0.6);
    return mix(c, colored, tint.a);
}
// 1.36.0: the Cover Stage film grades (same as the POST), so the Shorts card matches the frame.
vec3 filmGrade(vec3 c, float style) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    if (style < 1.5) {
        vec3 tint = mix(vec3(0.78, 1.0, 1.08), vec3(1.12, 0.97, 0.80), smoothstep(0.12, 0.78, l));
        vec3 g = c * tint;
        return mix(g, smoothstep(0.0, 1.0, g), 0.35);
    } else if (style < 2.5) {
        vec3 d = mix(c, vec3(l), 0.55);
        vec3 ov = l < 0.5 ? 2.0 * d * l : 1.0 - 2.0 * (1.0 - d) * (1.0 - l);
        return clamp((mix(d, ov, 0.6) - 0.5) * 1.15 + 0.53, 0.0, 1.0);
    } else if (style < 3.5) {
        float k = smoothstep(0.06, 0.92, l);
        return vec3(k) * mix(vec3(0.94, 0.98, 1.06), vec3(1.0), k);
    } else if (style < 4.5) {
        vec3 g = c * vec3(1.10, 1.0, 0.80) + vec3(0.035, 0.018, 0.0);
        return mix(g, smoothstep(0.0, 1.0, g), 0.2);
    }
    vec3 g = mix(c, vec3(l), 0.25) * vec3(0.76, 0.90, 1.16) * 0.88;
    return g + vec3(0.0, 0.01, 0.03) * (1.0 - l);
}
vec3 coverArt(vec2 uv, float side) {
    float lod = max(log2(uCoverTexels * pq / max(side, 1e-4)), 0.0);
    vec3 a = textureLod(uCover, coverUv(clamp(uv, 0.0, 1.0)), lod).rgb;
    if (uTint.a > 0.001) a = tintColor(a, uTint);
    if (uSheen.x > 0.001) {
        // Same diagonal band as the stage's square, so the Shorts cover shines too.
        float diag = (uv.x - 0.5) * 0.8 + (uv.y - 0.5);
        float xs = (diag - mix(-1.5, 1.5, uSheen.y)) * 6.0;
        a += vec3(1.0) * exp(-xs * xs) * 0.30 * uSheen.x;
    }
    return a;
}
// Efeitos 2.0: the liquid outline round the card's cover (d = cover distance, design units).
vec4 coverOutline(vec4 o, vec2 p, float d, float side, float alpha) {
    if (uOutline.x <= 0.001 || alpha <= 0.0 || dot(p, p) < 1e-8) return o;
    float ang = atan(p.y, p.x);
    float T = uExtraDrive.x;
    float w = 0.55 * sin(2.0 * ang + T * 0.9) + 0.30 * sin(3.0 * ang - T * 1.3 + 1.7)
            + 0.15 * sin(5.0 * ang + T * 2.1);
    float amp = side * (0.04 + 0.30 * uOutline.y) * (0.35 + 0.65 * uExtraDrive.z + 0.40 * min(uExtraDrive.y, 1.0));
    float lw = 0.004;             // design units: the same line in preview and MP4
    // Block 81 infinito (default): two straight horizontal lines edge
    // to edge, never closing round the cover; circular = old outline.
    float off = side * 0.06 + amp * (uBorderMode < 0.5 ? 0.5 : (0.5 + 0.5 * w));
    float dd = uBorderMode < 0.5 ? abs(p.y) - (side * 0.5 + off) : d - off;
    float x = dd / lw;
    vec3 c = uExtra.rgb;
    if (uExtra.w > 0.5) {
        vec3 m = textureLod(uCover, vec2(0.5), log2(max(uCoverTexels, 1.0))).rgb;
        c = mix(vec3(1.0), m / max(max(m.r, max(m.g, m.b)), 0.06), 0.85) * 1.1;
    }
    return over(o, min(c, vec3(1.0)), exp(-x * x) * min(uOutline.x * 1.4, 1.0) * alpha);
}
float textLod(float h) { return clamp(log2(160.0 * pq / max(h, 1e-4)), 0.0, 2.0); } // block 81: cap so small digits never mip away

// One atlas row placed with its left/centre/right (align 0/.5/1) at anchor; h = line height.
float textMask(int row, vec2 p, vec2 anchor, float h, float align) {
    float a = uRowA[row];
    if (a <= 0.0) return 0.0;
    float w = h * a;
    vec2 l = (p - (anchor - vec2(w * align, h * 0.5))) / vec2(w, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    vec2 uv = vec2(l.x * uRowW[row], (float(row) + 1.0 - l.y) * 0.25);
    return textureLod(uText, uv, textLod(h)).a;
}

// One glyph (0-9, 10 ':', 11 '-') in a box of width ADV h; the atlas cell is 0.75 h wide.
const float ADV = 0.52;
float glyph(int g, vec2 l, float h) {
    float cx = 0.5 + (l.x - 0.5) * (ADV / 0.75);
    vec2 uv = vec2((float(g) + cx) * uRowW.w, (4.0 - l.y) * 0.25);
    return textureLod(uText, uv, textLod(h)).a;
}

// "m:ss" (or "-m:ss"), its left/centre/right at pos.
float clockMask(vec2 p, vec2 pos, float h, float secs, bool neg, float align) {
    float s = max(floor(secs), 0.0);
    float m = min(floor(s / 60.0), 99.0);
    float ss = s - floor(s / 60.0) * 60.0;
    float nm = m >= 10.0 ? 2.0 : 1.0;
    float n = (neg ? 1.0 : 0.0) + nm + 3.0;
    float adv = h * ADV;
    float fx = (p.x - (pos.x - n * adv * align)) / adv;
    if (fx < 0.0 || fx >= n || abs(p.y - pos.y) > h * 0.5) return 0.0;
    float k = floor(fx);
    float j = neg ? k - 1.0 : k;
    int g;
    if (neg && k < 0.5) g = 11;
    else if (j < nm - 0.5) g = int(nm > 1.5 ? (j < 0.5 ? floor(m / 10.0) : mod(m, 10.0)) : m);
    else if (j < nm + 0.5) g = 10;
    else if (j < nm + 1.5) g = int(floor(ss / 10.0));
    else g = int(mod(ss, 10.0));
    return glyph(g, vec2(fx - k, (p.y - pos.y) / h + 0.5), h);
}

// Badge digits centred at pos: 1..3 digits, steady at any size.
float numMask(vec2 p, vec2 pos, float h, float value) {
    float n = value >= 100.0 ? 3.0 : (value >= 10.0 ? 2.0 : 1.0);
    float adv = h * ADV;
    float fx = (p.x - (pos.x - adv * n * 0.5)) / adv;
    if (fx < 0.0 || fx >= n || abs(p.y - pos.y) > h * 0.5) return 0.0;
    float k = floor(fx);
    float place = n - k > 2.5 ? 100.0 : (n - k > 1.5 ? 10.0 : 1.0);
    int g = int(mod(floor(value / place), 10.0));
    return glyph(g, vec2(fx - k, (p.y - pos.y) / h + 0.5), h);
}

float spec(float u) { return textureLod(uSpec, vec2(0.03 + clamp(u, 0.0, 1.0) * 0.62, 0.5), 0.0).r; }

// ---------------------------------------------------------------- Prévia 30s
vec4 preview(vec2 q, float halfW) {
    vec4 o = vec4(0.0);
    float k = clamp(uKick, 0.0, 1.4);
    float open = smoothstep(0.0, 1.0, uIntro);
    // Small cover at the top, a light border.
    // Tall frames have room: the cover grows and rises.
    float big = uCompact;
    vec2 cc = vec2(0.0, mix(0.272, 0.36, big) + (1.0 - open) * 0.05);
    float side = mix(0.16, 0.34, big) * (1.0 + 0.05 * k);
    float dC = sdBox(q - cc, vec2(side * 0.5), side * 0.11);
    float aC = fillq(dC) * open;
    if (aC > 0.0) o = over(o, coverArt((q - cc) / side + 0.5, side * uScale), aC);
    // 1.61.0: the accent paints the player (Player Preto is red on black; the white
    // accent of the Prévia 30s keeps its old look).
    o = over(o, mix(vec3(0.86), uAccent, 0.75), strokeq(dC, 0.004) * 0.8 * open);
    o = coverOutline(o, q - cc, dC, side, open);
    o = over(o, vec3(1.0), textMask(0, q, vec2(0.0, 0.128), 0.068, 0.5) * open);
    o = over(o, vec3(0.60), textMask(1, q, vec2(0.0, 0.060), 0.052, 0.5) * open);

    // 1.64.0: the two red bands (progress line + waveform tape). Bigger = thicker
    // and a little further apart (mais aberto); smaller = thinner and closer
    // (mais fechado). At 1.0 every number below is the approved Player Preto.
    float rb = clamp(uRedBars, 0.5, 1.6);
    float rx = uCompact > 0.5 ? 0.40 : 0.66;
    float ly = -0.052 + 0.016 * (rb - 1.0);
    if (uControls > 0.5) {
        // "30" ring (left) with the song progress running around it.
        vec2 rc = vec2(-rx, ly);
        vec2 dv = q - rc;
        float lr = length(dv);
        // 1.78.0: ring stroke has a pixel floor, so shrinking the
        // whole template cannot make it shimmer frame to frame.
        o = over(o, vec3(0.92), strokeq(lr - 0.058, max(0.0065, 2.2 * pq)) * open);
        float ang = fract(atan(dv.x, dv.y) / (2.0 * PI));
        o = over(o, uAccent, strokeq(lr - 0.074, 0.0045 * rb) * step(ang, uProgress) * 0.95 * open);
        // 1.78.0: digits steady by default. The mask is dilated by
        // one effective pixel in four directions and boosted, so
        // thin glyph strokes survive the composite downscale at any
        // whole-template size without appearing/disappearing.
        if (uBadge30 > 0.5) {
            float bh = 0.056 * clamp(uBadgeSize, 0.5, 1.6);
            float dm = numMask(q, rc, bh, uBadgeValue);
            dm = max(dm, numMask(q + vec2(pq, 0.0), rc, bh, uBadgeValue));
            dm = max(dm, numMask(q - vec2(pq, 0.0), rc, bh, uBadgeValue));
            dm = max(dm, numMask(q + vec2(0.0, pq), rc, bh, uBadgeValue));
            dm = max(dm, numMask(q - vec2(0.0, pq), rc, bh, uBadgeValue));
            o = over(o, uBadgeColor, min(dm * 1.6, 1.0) * open);
        }
        // Stop button (right): it breathes with the beat.
        vec2 sc = vec2(rx, ly);
        o = over(o, vec3(1.0), fillq(length(q - sc) - 0.058 * (1.0 + 0.07 * k)) * open);
        o = over(o, vec3(0.03), fillq(sdBox(q - sc, vec2(0.017), 0.004)) * open);
        // The line between them: a dim track, three dots, the progress dash and
        // spectrum needles that rise on the beat.
        float x0 = -rx + 0.105, x1 = rx - 0.105;
        o = over(o, mix(vec3(0.20), uAccent * 0.35, 0.7), fillq(sdSeg(q, vec2(x0, ly), vec2(x1, ly)) - 0.0022 * rb) * open);
        // The played share of the line burns in the accent, up to the progress dash.
        float xp0 = mix(x0 + 0.04, x1 - 0.04, uProgress);
        o = over(o, uAccent, fillq(sdSeg(q, vec2(x0, ly), vec2(xp0, ly)) - 0.0028 * rb) * open);
        if (q.x > x0 && q.x < x1 && abs(q.y - ly) < 0.08) {
            float u = (q.x - x0) / (x1 - x0);
            float nb = 64.0;
            float bi = floor(u * nb);
            float bx = (fract(u * nb) - 0.5) * (x1 - x0) / nb;
            float lv = spec((bi + 0.5) / nb);
            float hh = (0.002 + lv * 0.045 * (0.4 + 0.6 * uMotion)) * (0.7 + 0.5 * k)
                * (0.75 + 0.25 * rb);
            float needle = fillq(abs(bx) - 0.0011 * rb) * fillq(abs(q.y - ly) - hh);
            o = over(o, mix(vec3(0.92), uAccent, 0.8), needle * 0.85 * open);
        }
        for (int i = 1; i <= 3; i++) {
            vec2 dp = vec2(mix(x0, x1, float(i) / 4.0), ly);
            o = over(o, vec3(1.0), fillq(length(q - dp) - 0.0058) * open);
        }
        float xp = mix(x0 + 0.04, x1 - 0.04, uProgress);
        o = over(o, mix(vec3(1.0), uAccent, 0.85), fillq(sdSeg(q, vec2(xp - 0.034, ly), vec2(xp + 0.034, ly)) - 0.0042 * rb) * open);
    }

    // The tape: the song's own waveform runs past a window that fills with the progress.
    float ty = -0.235 - 0.016 * (rb - 1.0);
    float sp = 0.047;
    float fx = q.x / sp + uTapeShift;
    float kk = floor(fx + 0.5);
    float idx = kk + 24.0;
    float lvl = (idx >= 0.0 && idx < 48.0) ? uTape[clamp(int(idx), 0, 47)] : 0.4;
    float bh = (0.020 + 0.060 * lvl * (0.55 + 0.45 * uMotion)) * (1.0 + 0.10 * k)
        * (0.70 + 0.30 * rb);
    float bar = fillq(sdSeg(vec2((fx - kk) * sp, q.y), vec2(0.0, ty - bh), vec2(0.0, ty + bh)) - 0.0062 * rb);
    float ww = 0.19 * (0.90 + 0.10 * rb), wh = 0.088 * (0.80 + 0.20 * rb);
    float dW = sdBox(q - vec2(0.0, ty), vec2(ww, wh), 0.022);
    float inW = fillq(dW);
    float ink = 0.008 * sin(q.y * 70.0 + uTime * 5.0) * uMotion;
    float filled = inW * clamp(0.5 - (q.x - (-ww + 2.0 * ww * uProgress + ink)) / pq, 0.0, 1.0);
    // Bars fade towards the frame edges; the window opens with the player.
    // 1.64.0: shrinking the whole template also pulls the tape ends in (at 1.0
    // they still run edge to edge), so nothing looks cut by the frame.
    float tapeHalf = halfW * clamp(uTemplateScale, 0.4, 1.35);
    float edgeFade = smoothstep(tapeHalf, tapeHalf - 0.22 * clamp(uTemplateScale, 0.4, 1.0), abs(q.x));
    o = over(o, mix(vec3(0.04), uAccent * 0.16, 0.85), inW * 0.92 * open);
    o = over(o, mix(vec3(0.97), uAccent, 0.9), filled * open);
    o = over(o, mix(vec3(0.42), uAccent, 0.7), strokeq(dW, 0.004) * open);
    // Dim accent bars outside the window, bright inside it, dark over the filled share.
    vec3 barC = mix(mix(vec3(0.80), uAccent * 0.62, 0.85),
        min(mix(vec3(1.0), uAccent * 1.15, 0.9), vec3(1.0)) * (1.0 + 0.15 * k), inW);
    barC = mix(barC, vec3(0.10), filled);
    o = over(o, min(barC, vec3(1.0)), bar * max(edgeFade, inW) * open * uBars);
    // Signature under the tape.
    o = over(o, vec3(0.88), textMask(2, q, vec2(0.0, -0.375), 0.040, 0.5) * open);
    o = over(o, vec3(0.30), fillq(sdSeg(q, vec2(-0.09, -0.405), vec2(0.09, -0.405)) - 0.0012) * open);
    return o;
}

// ---------------------------------------------------------------- Player de vidro
vec4 glassCard(vec2 q, vec3 frost) {
    vec4 o = vec4(0.0);
    float k = clamp(uKick, 0.0, 1.4);
    vec2 hb = vec2(0.43, 0.40);
    float shadow = 1.0 - smoothstep(-0.02, 0.08, sdBox(q - vec2(0.0, -0.025), hb, 0.05));
    o = over(o, vec3(0.0), shadow * 0.45);
    float dc = sdBox(q, hb, 0.05);
    float a = fillq(dc);
    // With the glass lens the frost thins out so the bent background shows through.
    if (a > 0.0) o = over(o, frost + vec3(0.05) * smoothstep(0.0, 0.40, q.y), a * mix(0.90, 0.38, uFx3.x));
    o = over(o, vec3(1.0), strokeq(dc + 0.002, 0.003) * 0.14);
    // Cover.
    vec2 cc = vec2(0.0, 0.165);
    float side = 0.28 * (1.0 + 0.04 * k);
    float dC = sdBox(q - cc, vec2(side * 0.5), 0.022);
    o = over(o, vec3(0.0), (1.0 - smoothstep(-0.01, 0.05, dC + 0.01)) * 0.35);
    float aC = fillq(dC);
    if (aC > 0.0) o = over(o, coverArt((q - cc) / side + 0.5, side * uScale) * (1.0 + 0.08 * k), aC);
    o = coverOutline(o, q - cc, dC, side, 1.0);
    // Name and artist, left aligned.
    o = over(o, vec3(1.0), textMask(0, q, vec2(-0.36, -0.042), 0.048, 0.0));
    o = over(o, vec3(0.68), textMask(1, q, vec2(-0.36, -0.096), 0.034, 0.0));
    if (uControls > 0.5) {
        float by = -0.160;
        float x0 = -0.36, x1 = 0.36;
        float track = fillq(sdSeg(q, vec2(x0, by), vec2(x1, by)) - 0.0022);
        float xp = mix(x0, x1, uProgress);
        o = over(o, vec3(0.45), track * 0.6);
        o = over(o, vec3(0.95), track * step(q.x, xp));
        o = over(o, vec3(0.62), clockMask(q, vec2(x0, -0.195), 0.026, uElapsed, false, 0.0));
        o = over(o, vec3(0.62), clockMask(q, vec2(x1, -0.195), 0.026, max(uTotal - uElapsed, 0.0), true, 1.0));
    }
    // Brand between two little oscilloscopes.
    float wy = -0.300;
    o = over(o, vec3(0.92), textMask(2, q, vec2(0.0, wy), 0.042, 0.5));
    float ax = abs(q.x);
    if (ax > 0.12 && ax < 0.34 && abs(q.y - wy) < 0.06) {
        float u = (ax - 0.12) / 0.22;
        float env = sin(u * PI);
        float lv = spec(u * 0.8);
        float yv = env * (0.010 + 0.040 * lv * (0.6 + 0.6 * k)) *
            sin(u * 38.0 + uTime * 9.0 + sign(q.x) * 1.7);
        float slope = env * 0.04 * 38.0 / 0.22;
        float d = abs(q.y - wy - yv) / sqrt(1.0 + slope * slope * 0.25);
        o = over(o, mix(vec3(1.0), uAccent, 0.4), fillq(d - 0.0016) * 0.9);
    }
    return o;
}

vec4 glass(vec2 q) {
    float open = smoothstep(0.0, 1.0, uIntro);
    // Frosted glass: the pre-blurred cover behind the card (no mips: four soft taps),
    // darkened. Once per pixel, shared by the three glitch channels.
    vec3 frost = gFrost;
    q /= mix(0.88, 1.0, open);
    vec4 o;
    float g = uGlitch;
    if (g > 0.01) {
        // Kick glitch: bands slide sideways and the colours split.
        float band = floor((q.y + 1.0) * 18.0);
        float r = hash12(vec2(band, floor(uTime * 24.0)));
        vec2 qg = q + vec2((r - 0.5) * 0.10 * g * step(0.55, r), 0.0);
        float sh = 0.013 * g;
        vec4 cg = glassCard(qg, frost);
        vec4 cr = glassCard(qg + vec2(sh, 0.0), frost);
        vec4 cb = glassCard(qg - vec2(sh, 0.0), frost);
        o = vec4(cr.r, cg.g, cb.b, max(cg.a, max(cr.a, cb.a)));
        o.rgb *= 1.0 + 0.25 * g * step(0.8, r);
    } else {
        o = glassCard(q, frost);
    }
    return o * open;
}

// ---------------------------------------------------------------- Cápsula de ondas
float icon(vec2 p, int kind) {
    // 1 shuffle, 2 previous, 3 next, 4 repeat; p in icon units (about -1..1).
    if (kind == 1) {
        float d = min(sdSeg(p, vec2(-0.9, -0.6), vec2(0.6, 0.6)), sdSeg(p, vec2(-0.9, 0.6), vec2(0.6, -0.6)));
        d = min(d, sdSeg(p, vec2(0.6, 0.6), vec2(0.25, 0.75)));
        d = min(d, sdSeg(p, vec2(0.6, 0.6), vec2(0.45, 0.25)));
        d = min(d, sdSeg(p, vec2(0.6, -0.6), vec2(0.25, -0.75)));
        d = min(d, sdSeg(p, vec2(0.6, -0.6), vec2(0.45, -0.25)));
        return d - 0.12;
    }
    if (kind == 2) return min(sdTri(vec2(p.y, -p.x) + vec2(0.0, 0.15), 0.62), sdBox(p - vec2(-0.72, 0.0), vec2(0.12, 0.62), 0.04));
    if (kind == 3) return min(sdTri(vec2(-p.y, p.x) + vec2(0.0, 0.15), 0.62), sdBox(p - vec2(0.72, 0.0), vec2(0.12, 0.62), 0.04));
    float d = abs(sdBox(p, vec2(0.85, 0.55), 0.35)) - 0.11;
    d = max(d, -sdBox(p - vec2(0.45, 0.55), vec2(0.18, 0.2), 0.0));
    d = min(d, sdTri(vec2(-p.y, p.x) - vec2(-0.55, 0.30), 0.26));
    return d;
}

vec4 capsule(vec2 q) {
    vec4 o = vec4(0.0);
    float k = clamp(uKick, 0.0, 1.4);
    float m = clamp(uIntro, 0.0, 1.0);
    float hw = 0.56, hh = 0.17, cy0 = 0.06;
    // Opening: a dot falls, grows into a circle, then stretches into the pill.
    float fall = smoothstep(0.0, 0.30, m);
    float grow = smoothstep(0.28, 0.55, m);
    float wide = smoothstep(0.52, 0.92, m);
    float cy = mix(0.62, cy0, fall * fall);
    float R = mix(0.014, hh, grow);
    float HW = mix(R, hw, wide);
    float content = smoothstep(0.80, 1.0, m);
    vec2 pc = q - vec2(0.0, cy);
    float dP = sdBox(pc, vec2(HW, R), R);
    // Neon outline: cyan to blue, a light running around it.
    float dO = sdBox(pc, vec2(HW + 0.022, R + 0.022), R + 0.022);
    if (abs(dO) < 0.12) {
        // Only the band around the outline pays for the glow and the running light.
        float per = fract(atan(pc.y, pc.x * R / max(HW, 1e-3)) / (2.0 * PI));
        float cr = 0.5 + 0.5 * cos(2.0 * PI * (per - uTime * 0.12));
        float run = cr * cr * cr; run *= run;
        vec3 neon = mix(uAccent, vec3(0.20, 0.42, 1.0), smoothstep(-0.5, 0.6, pc.x / max(HW, 1e-3)));
        float glow = exp(-abs(dO) * 55.0) * (0.18 + 0.30 * k) * wide;
        o = over(o, neon, glow);
        o = over(o, neon * (1.0 + 0.5 * run), strokeq(dO, 0.0065) * (0.45 + 0.55 * run) * grow);
    }
    // Body.
    float body = fillq(dP);
    o = over(o, vec3(0.012, 0.018, 0.026), body * 0.96);
    // Silk ribbon of lines flowing inside the pill.
    if (body > 0.0 && wide > 0.0) {
        float sp = 0.35 + 0.9 * uMotion;
        float t = uTime * sp;
        float c = 0.05 * sin(q.x * 2.6 + t * 0.8) + 0.025 * sin(q.x * 6.1 - t * 1.2);
        float w = (0.070 + 0.035 * sin(q.x * 1.7 + t * 0.5)) * (1.0 + 0.55 * k);
        float twist = 1.3 * sin(q.x * 2.2 + t * 0.6);
        float acc = 0.0;
        // Lines only exist within the ribbon's width: skip the loop elsewhere.
        if (abs(q.y - cy - c) < w + 3.0 * pq) {
            // Each line is the previous one turned by PI/25: cos/sin by rotation, not per line.
            vec2 cs = vec2(cos(twist), sin(twist));
            const vec2 stepCs = vec2(0.99211470, 0.12533323);
            for (int i = 0; i < 26; i++) {
                float d = abs(q.y - (cy + c + w * cs.x));
                acc += fillq(d - 0.0011) * (0.65 + 0.35 * cs.y);
                cs = vec2(cs.x * stepCs.x - cs.y * stepCs.y, cs.x * stepCs.y + cs.y * stepCs.x);
            }
        }
        vec3 silk = mix(vec3(0.62, 0.74, 0.86), vec3(1.0), 0.4 + 0.3 * k);
        // Behind the name, the progress and the buttons the ribbon steps back.
        float busy = content * smoothstep(-0.30, -0.24, q.x) * smoothstep(0.17, 0.11, abs(q.y - cy - 0.01));
        o = over(o, silk, min(acc, 1.0) * body * wide * mix(0.85, 0.28, busy));
    }
    // Round cover turning slowly, like a record.
    vec2 cc = vec2(-0.40, cy);
    float rC = 0.135 * (1.0 + 0.04 * k) * content;
    vec2 lc = q - cc;
    float aC = fillq(length(lc) - rC);
    if (aC > 0.0) {
        float r = uTime * 0.18 * uMotion;
        vec2 rl = mat2(cos(r), -sin(r), sin(r), cos(r)) * lc / max(2.0 * rC, 1e-4);
        o = over(o, coverArt(rl + 0.5, 2.0 * rC * uScale), aC);
    }
    o = over(o, uAccent, strokeq(length(lc) - rC - 0.006, 0.003) * 0.5 * content);
    o = coverOutline(o, lc, length(lc) - rC, 2.0 * rC, content);
    // Texts.
    float tx = -0.22;
    o = over(o, vec3(1.0), textMask(0, q, vec2(tx, cy + 0.105), 0.046, 0.0) * content);
    o = over(o, vec3(0.80), textMask(1, q, vec2(tx, cy + 0.062), 0.030, 0.0) * content);
    if (uControls > 0.5) {
        float by = cy + 0.022;
        float x1 = 0.42;
        float track = fillq(sdSeg(q, vec2(tx, by), vec2(x1, by)) - 0.0018);
        float xp = mix(tx, x1, uProgress);
        o = over(o, vec3(0.40), track * content);
        o = over(o, vec3(1.0), track * step(q.x, xp) * content);
        o = over(o, vec3(1.0), fillq(length(q - vec2(xp, by)) - 0.0085) * content);
        o = over(o, vec3(0.82), clockMask(q, vec2(tx, cy - 0.012), 0.024, uElapsed, false, 0.0) * content);
        o = over(o, vec3(0.82), clockMask(q, vec2(x1, cy - 0.012), 0.024, uTotal, false, 1.0) * content);
        float iy = cy - 0.085;
        float is = 0.022;
        o = over(o, vec3(0.92), fillq(icon((q - vec2(-0.20, iy)) / is, 1) * is) * content);
        o = over(o, vec3(0.95), fillq(icon((q - vec2(-0.065, iy)) / is, 2) * is) * content);
        o = over(o, vec3(0.95), fillq(icon((q - vec2(0.245, iy)) / is, 3) * is) * content);
        o = over(o, vec3(0.92), fillq(icon((q - vec2(0.380, iy)) / is, 4) * is) * content);
        vec2 pp = q - vec2(0.09, iy);
        o = over(o, vec3(1.0), fillq(length(pp) - 0.046 * (1.0 + 0.06 * k)) * content);
        float bars = min(sdBox(pp - vec2(-0.012, 0.0), vec2(0.0055, 0.018), 0.002),
                         sdBox(pp - vec2(0.012, 0.0), vec2(0.0055, 0.018), 0.002));
        o = over(o, vec3(0.02), fillq(bars) * content);
    }
    // Brand under the pill with a small spectrum.
    o = over(o, vec3(0.92), textMask(2, q, vec2(0.0, cy - 0.265), 0.036, 0.5) * content);
    float sy = cy - 0.325;
    if (abs(q.x) < 0.09 && abs(q.y - sy) < 0.04) {
        float u = (q.x + 0.09) / 0.18;
        float bi = floor(u * 9.0);
        float bx = (fract(u * 9.0) - 0.5) * 0.02;
        float lv = spec(abs(bi - 4.0) / 4.0 * 0.5);
        float h = 0.004 + 0.022 * lv * (0.6 + 0.6 * k);
        o = over(o, vec3(0.90), fillq(abs(bx) - 0.0022) * fillq(abs(q.y - sy) - h) * content);
    }
    return o;
}

// ---------------------------------------------------------------- Player 3D (1.42.0)
// The card's own box in design units: centre height, half width, half height, corner.
vec4 cardBox() {
    if (uStyle == 2) return vec4(0.0, 0.43, 0.40, 0.05);
    if (uStyle == 3) return vec4(0.06, 0.578, 0.192, 0.192);
    float top = mix(0.272, 0.36, uCompact) + mix(0.16, 0.34, uCompact) * 0.5 + 0.03;
    float bottom = -0.43;
    float hw = min((uCompact > 0.5 ? 0.40 : 0.66) + 0.12, gHalfW - 0.02);
    return vec4((top + bottom) * 0.5, hw, (top - bottom) * 0.5, 0.06);
}

// Screen point (design units, from the pivot) -> point on the tilted card plane.
// A pinhole camera looks at the plane turned by yaw then pitch; no tilt = identity.
// jac: card units per screen unit (anti-aliasing width); ok = 0 behind the camera.
vec2 tiltInv(vec2 sp, out float jac, out float ok) {
    float cy = cos(uTilt3.x), sy = sin(uTilt3.x);
    float cp = cos(uTilt3.y), sn = sin(uTilt3.y);
    vec3 ex = vec3(cy, 0.0, -sy);
    vec3 ey = vec3(sy * sn, cp, cy * sn);
    vec3 nrm = vec3(sy * cp, -sn, cy * cp);
    const float D = 2.4;
    vec3 dir = vec3(sp, -D);
    float dn = dot(dir, nrm);
    ok = dn < -1e-3 ? 1.0 : 0.0;
    float t = -D * nrm.z / min(dn, -1e-3);
    vec3 P = vec3(0.0, 0.0, D) + t * dir;
    jac = t;
    return vec2(dot(P, ex), dot(P, ey));
}

vec4 styleAt(vec2 q) {
    if (uStyle == 1) return preview(q, gHalfW);
    if (uStyle == 2) return glass(q);
    if (uStyle == 3) return capsule(q);
    return vec4(0.0);
}

// The card at screen point q (design units): tilt, breath, edge spectrum and glass lens
// under the style's own drawing.
// The breath never pushes the card past the frame sides.
float breath(vec4 box) { return min(max(uTilt3.z, 1e-3), max(1.0, (gHalfW - 0.005) / box.y)); }

// layers = 0: only the style (trail taps); 1: everything; 2: only the lens and the edge.
vec4 card(vec2 q, float layers) {
    vec4 box = cardBox();
    vec2 piv = vec2(0.0, box.x);
    vec2 sp = q - piv;
    float jac = 1.0, ok = 1.0;
    if (abs(uTilt3.x) + abs(uTilt3.y) > 1e-4) sp = tiltInv(sp, jac, ok);
    if (ok < 0.5) return vec4(0.0);
    float sc = breath(box);
    sp /= sc;
    pq = pq0 * jac / sc;
    vec4 o = vec4(0.0);
    if (layers > 0.5 && (uFx3.z > 0.001 || uFx3.x > 0.001)) {
        float k = clamp(uKick, 0.0, 1.4);
        float d = sdBox(sp, box.yz, box.w);
        if (uFx3.z > 0.001 && d > 0.0 && d < 0.16) {
            // Spectrum bars standing out of the card edge, mirrored left-right.
            float per = fract(atan(sp.y, sp.x * box.z / box.y) / (2.0 * PI) + 0.25);
            float nb = 72.0;
            float bi = floor(per * nb);
            float lv = spec(abs((bi + 0.5) / nb * 2.0 - 1.0));
            float len = (0.010 + 0.080 * lv) * (0.7 + 0.4 * k) * uFx3.z;
            // Bars on the sides only grow into the room left before the frame edge.
            float room = max(gHalfW / sc - box.y - 0.012, 0.0);
            len = mix(len, min(len, room), smoothstep(0.6, 0.95, abs(sp.x) / box.y));
            float cell = abs(fract(per * nb) - 0.5);
            float bar = fillq(d - 0.010 - len) * (1.0 - fillq(d - 0.010)) * smoothstep(0.40, 0.30, cell);
            vec3 col = mix(uAccent, vec3(1.0), 0.25 + 0.5 * lv);
            o = over(o, col, exp(-d * 38.0) * 0.16 * uFx3.z * (0.5 + 0.5 * k));
            o = over(o, col, bar * 0.95);
        }
        if (uFx3.x > 0.001 && d < pq) {
            // Glass lens: the frame under the card bends at the rim and magnifies a little.
            float rim = 1.0 - clamp(-d / 0.08, 0.0, 1.0);
            vec2 nrm = sp / max(box.yz, vec2(1e-3));
            nrm /= max(length(nrm), 1e-3);
            vec2 offD = (-nrm * rim * rim * 0.055 - sp * 0.07) * uFx3.x;
            vec2 off = offD * gZoomS * vec2(uAspect.y / max(uAspect.x, 1.0), 1.0);
            vec2 ca = nrm * rim * 0.004 * uFx3.x;
            vec3 bg = vec3(textureLod(uScene, clamp(vUv + off + ca, 0.0, 1.0), 0.0).r,
                           textureLod(uScene, clamp(vUv + off, 0.0, 1.0), 0.0).g,
                           textureLod(uScene, clamp(vUv + off - ca, 0.0, 1.0), 0.0).b);
            bg = bg * 1.05 + vec3(0.10) * rim * rim * rim;
            o = over(o, bg, fillq(d) * uFx3.x);
        }
    }
    // The lens and the edge open with the card, never before it.
    // (The capsule grows from a dot: wait until it has stretched into the pill.)
    o *= uStyle == 3 ? smoothstep(0.52, 0.92, uIntro) : smoothstep(0.0, 1.0, uIntro);
    vec4 st = layers > 1.5 ? vec4(0.0) : styleAt(sp + piv);
    return st + o * (1.0 - st.a);
}

// Where the card's bottom edge lands on screen (design units), after tilt and breath.
float floorLine(vec4 box) {
    float yb = -box.z * breath(box);
    float cy = cos(uTilt3.x), sy = sin(uTilt3.x);
    float cp = cos(uTilt3.y), sn = sin(uTilt3.y);
    vec3 P = vec3(sy * sn, cp, cy * sn) * yb;
    const float D = 2.4;
    return box.x + P.y * D / max(D - P.z, 0.1);
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    // The same mapping as the POST (FelineAveeShader.POST): screen uv -> stage uv.
    float zoom = max(uCamZoom, 1e-3);
    vec2 d0 = vUv - 0.5;
    d0.x *= aspect;
    float cr = cos(uCamRoll), sr = sin(uCamRoll);
    d0 = mat2(cr, -sr, sr, cr) * d0;
    d0.x /= aspect;
    vec2 uv = d0 / zoom + 0.5 + uCamShake;
    Pf = (uv - 0.5) * vec2(aspect, 1.0);
    float S = max(uScale, 1e-3);
    // One screen pixel covers 1/zoom of the stage.
    // 1.78.0: the composite shrinks the finished frame by
    // uFrameScale; one output pixel then covers 1/scale design
    // pixels. Compensating here keeps every thin stroke (ring,
    // digits, needles) anti-aliased for the size it lands at.
    pq0 = 1.0 / max(uAspect.y, 1.0) / S / zoom / clamp(uFrameScale, 0.35, 1.35);
    pq = pq0;
    gHalfW = aspect * 0.5 / S;
    gZoomS = S * zoom;
    vec2 q = (Pf - vec2(0.0, uOffsetY)) / S;
    gFrost = vec3(0.0);
    if (uStyle == 2) {
        // Frosted glass: the pre-blurred cover behind the card (four soft taps), darkened.
        vec2 fuv = vec2(Pf.x * uAspect.y / uAspect.x, Pf.y) + 0.5;
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 4; i++) {
            float an = float(i) * 1.5708 + 0.39;
            acc += textureLod(uBlur, clamp(fuv + vec2(cos(an), sin(an)) * 0.03, 0.0, 1.0), 0.0).rgb;
        }
        gFrost = acc * (0.30 / 4.0) + vec3(0.055);
    }
    vec4 o;
    // Trail: the card smears along a fast camera move, like the stage under it. The lens
    // and the edge are drawn once under the smeared style (four style taps, one lens).
    vec2 vd = uCamVel * vec2(aspect, 1.0) / gZoomS;
    if (uFx3.w > 0.5 && length(vd) > 0.004) {
        vec4 st = vec4(0.0);
        for (int i = 0; i < 4; i++) st += card(q + vd * (float(i) * 0.25 - 0.375), 0.0);
        st *= 0.25;
        vec4 under = (uFx3.x > 0.001 || uFx3.z > 0.001) ? card(q, 2.0) : vec4(0.0);
        o = st + under * (1.0 - st.a);
    } else {
        o = card(q, 1.0);
    }
    if (uFx3.y > 0.001) {
        // Mirrored floor: the card reflected under its bottom as seen on screen, fading out.
        float fy = floorLine(cardBox()) - 0.012;
        float below = fy - q.y;
        if (below > 0.0 && below < 0.42) {
            vec4 r = card(vec2(q.x, fy + below), 0.0);
            float fade = (1.0 - smoothstep(0.0, 0.40, below)) * (1.0 - smoothstep(0.0, 0.40, below));
            o += r * (0.34 * uFx3.y * fade) * (1.0 - o.a);
        }
    }
    o *= uShow;
    if ((uFilmTint.a > 0.001 || (uFilmGrade.x > 0.5 && uFilmGrade.y > 0.001)) && o.a > 0.001) {
        // Premultiplied: grade the straight colour, then multiply back.
        vec3 sc = max(o.rgb / o.a, vec3(0.0));
        if (uFilmTint.a > 0.001) sc = tintColor(sc, uFilmTint);
        if (uFilmGrade.x > 0.5 && uFilmGrade.y > 0.001) sc = mix(sc, filmGrade(sc, uFilmGrade.x), uFilmGrade.y);
        o.rgb = max(sc, vec3(0.0)) * o.a;
    }
    // The Cinema Engine bars still cover the card (same mask as the POST's cinemaGrade).
    if (uLetterbox > 0.001) {
        float edge = min(vUv.y, 1.0 - vUv.y);
        o *= smoothstep(uLetterbox - 0.002, uLetterbox + 0.002, edge);
    }
    frag = o;
}
"""
}
