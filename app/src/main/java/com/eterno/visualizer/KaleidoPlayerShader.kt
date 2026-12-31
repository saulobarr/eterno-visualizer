package com.eterno.visualizer

/**
 * Player Caleidoscópio (1.74.0, block 74): one deterministic pass. A dark
 * glass player card floats over a kaleidoscope folded from the song cover
 * itself (mirrored wedges turning slowly, liquid warp breathing with the
 * bass), or over the blurred cover, pure black or the brand gradient.
 * Inside the card: big square art on the left (cover, own logo or the
 * crowned SS), NOW PLAYING with a mini spectrum EQ, title/artist, the real
 * waveform tape of the analysed song with elapsed/remaining clocks and a
 * progress line, drawn buttons (heart, previous, pause, next, earbuds)
 * and a volume bar — every element individually hideable from the panel.
 * On the kick/drop the card shakes (CPU offset), warps and splits RGB,
 * each force separate and moderate by default; fade in/out runs over the
 * exported window. No flash or strobe at any setting.
 *
 * Recreated original from the founder's reference video: same reading
 * (glass card, cover left, player column right), own drawing, Saulo Songs
 * identity (crowned SS in the card corner, brand series). No third-party
 * assets. All motion is a function of media time + analysed audio (64
 * bands, kick envelope from the timestamped kick age, waveform tape from
 * the intensity timeline), so preview and MP4 build identical frames.
 * Compiled lazily; on driver refusal the renderer falls back to a dark
 * frame with the title, never a crash.
 */
internal object KaleidoPlayerShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;      // 64 bins, current spectrum (mini EQ)
uniform sampler2D uCover;      // mipmapped cover art (row 0 = top)
uniform sampler2D uLogoTex;    // creator logo image (may be empty)
uniform sampler2D uText;       // CoverPlayerText atlas: title, artist, kicker, glyphs
uniform vec2 uAspect;          // frame size in pixels
uniform vec2 uCoverCrop;
uniform float uTime;           // media seconds
uniform float uBeat;
uniform float uKick;           // kick envelope 0..~1.2, media-time based
uniform float uIntensity;      // section intensity 0..1
uniform float uPortrait;       // 1 = 9:16 stacked card, 0 = 16:9 wide card
uniform vec2 uCardHalf;        // card half size, half-height units
uniform vec2 uCardCenter;      // card centre (position + shake offset)
uniform float uCoverScale;
uniform float uGlass;          // glass darkness/opacity
uniform float uBorderGlow;
uniform float uBgMode;         // 0 kaleidoscope, 1 blurred cover, 2 black, 3 gradient
uniform vec4 uBackdrop;        // intensity, speed, mirrors, darkness
uniform vec4 uMotion;          // distort, rgbSplit, pulseScale, shakeGlow
uniform vec4 uWave;            // show, height, showProgress, showTimes
uniform vec4 uButtons;         // heart, previous, pause, next
uniform vec2 uButtons2;        // earbuds, volume
uniform float uVolumeLevel;
uniform vec4 uTextCtl;         // showNowPlaying, showEq, showTitle, showArtist
uniform float uTitleScale;
uniform float uArtMode;        // 0 cover, 1 logo, 2 SS
uniform float uHasCover;
uniform float uHasLogo;
uniform float uLogoAspect;
uniform float uProgress;       // song progress 0..1
uniform float uElapsed;        // seconds
uniform float uRemaining;      // seconds left
uniform float uTape[48];       // waveform tape levels 0..1, centred on now
uniform float uTapeShift;      // scroll phase of one bar 0..1
uniform float uFade;           // fade in/out alpha over the window
uniform vec3 uAccent;
uniform vec3 uSupport;
uniform vec3 uWaveColor;
uniform vec4 uRowA;            // text width / height per atlas row
uniform vec4 uRowW;            // share of the atlas width per row

const float PI = 3.14159265359;
float gAa;                     // one pixel in half-height units

float sdBox(vec2 p, vec2 b, float r) {
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
float sdSeg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-5), 0.0, 1.0);
    return length(pa - ba * h);
}
float sdTri(vec2 p, vec2 a, vec2 b, vec2 c) {
    vec2 e0 = b - a, e1 = c - b, e2 = a - c;
    vec2 v0 = p - a, v1 = p - b, v2 = p - c;
    vec2 pq0 = v0 - e0 * clamp(dot(v0, e0) / dot(e0, e0), 0.0, 1.0);
    vec2 pq1 = v1 - e1 * clamp(dot(v1, e1) / dot(e1, e1), 0.0, 1.0);
    vec2 pq2 = v2 - e2 * clamp(dot(v2, e2) / dot(e2, e2), 0.0, 1.0);
    float s = sign(e0.x * e2.y - e0.y * e2.x);
    vec2 d = min(min(vec2(dot(pq0, pq0), s * (v0.x * e0.y - v0.y * e0.x)),
                     vec2(dot(pq1, pq1), s * (v1.x * e1.y - v1.y * e1.x))),
                     vec2(dot(pq2, pq2), s * (v2.x * e2.y - v2.y * e2.x)));
    return -sqrt(d.x) * sign(d.y);
}
float fillA(float d) { return clamp(0.5 - d / gAa, 0.0, 1.0); }
float strokeA(float d, float w) { return fillA(abs(d) - w * 0.5); }
vec3 over3(vec3 dst, vec3 c, float a) { return mix(dst, c, clamp(a, 0.0, 1.0)); }

// Stylised S + crown, the channel monogram (same drawing as Paredao/Spectrum).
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
// Crowned SS centred at c, half-height s. Returns stroke mask.
float ssMask(vec2 q, vec2 c, float s) {
    vec2 sp = (q - c) / s;
    float d = min(sdS((sp - vec2(-0.40, -0.18)) / 0.52),
                  sdS((sp - vec2(0.40, -0.18)) / 0.52)) * 0.52;
    float crown = sdCrown((sp - vec2(0.0, 0.78)) / vec2(0.55, 0.30));
    d = min(d, crown * 0.30);
    return strokeA(d * s, s * 0.16);
}

vec2 coverUv(vec2 uv) {
    uv = (uv - 0.5) * uCoverCrop + 0.5;
    return vec2(uv.x, 1.0 - uv.y);
}
// Mirror-repeat fold so kaleidoscope samples never clamp at the edges.
vec2 mirrorUv(vec2 uv) { return abs(fract(uv * 0.5) * 2.0 - 1.0); }

vec3 brandGradient(vec2 uv, float t) {
    float m = clamp(uv.x * 0.65 + uv.y * 0.55 +
        0.18 * sin(t * 0.35 + uv.x * 4.0), 0.0, 1.0);
    vec3 c = mix(uSupport, uAccent, m);
    return c * (0.16 + 0.30 * m);
}

// Background behind the card. p in half-height units, origin at frame centre.
vec3 backdrop(vec2 p) {
    float t = uTime;
    float kick = clamp(uKick, 0.0, 1.2);
    if (uBgMode > 1.5 && uBgMode < 2.5) return vec3(0.004, 0.004, 0.008);
    if (uBgMode > 2.5) {
        vec2 uv = p * 0.5 + 0.5;
        vec3 c = brandGradient(uv, t * uBackdrop.y);
        float vig = 1.0 - 0.45 * smoothstep(0.4, 1.6, length(p));
        return c * vig * (0.55 + 0.45 * uBackdrop.x) *
            (1.0 - uBackdrop.w * 0.7);
    }
    if (uBgMode > 0.5) {
        // Blurred cover, cover-fit over the frame, darkened.
        float aspect = uAspect.x / max(uAspect.y, 1.0);
        vec2 uv = vec2(p.x / max(aspect, 0.2), p.y) * 0.5 + 0.5;
        vec3 c = uHasCover > 0.5
            ? textureLod(uCover, coverUv(clamp(uv, 0.0, 1.0)), 5.0).rgb
            : brandGradient(uv, t);
        float vig = 1.0 - 0.55 * smoothstep(0.3, 1.5, length(p));
        return c * vig * (0.75 + 0.25 * uBackdrop.x) *
            (1.0 - uBackdrop.w) * (1.0 + 0.10 * kick * uBackdrop.x);
    }
    // Kaleidoscope: fold the cover into mirrored wedges turning slowly,
    // liquid warp breathing with the bass. No cover = brand gradient folded.
    float speed = uBackdrop.y;
    // 1.78.0: rotation phase is media time ONLY. Adding the kick
    // envelope to the angle made the wedges jump forward on the
    // beat and fall back as it decayed — the ugly restart loop
    // the founder saw. The beat now only breathes brightness and
    // warp amplitude over the continuous motion, never resets it.
    vec2 bp = p;
    float r = length(bp * vec2(0.82, 1.0));
    float ang = atan(bp.y, bp.x) + t * 0.045 * speed;
    float sector = 2.0 * PI / max(uBackdrop.z, 2.0);
    float a = mod(ang, sector);
    a = abs(a - sector * 0.5);
    vec2 dir = vec2(cos(a), sin(a));
    vec2 uv = dir * r * 0.62 + 0.5;
    float warp = (0.35 + 0.65 * clamp(uIntensity, 0.0, 1.0)) *
        (0.85 + 0.15 * kick);
    uv += 0.035 * warp * vec2(
        sin(uv.y * 9.0 + t * 0.55 * speed),
        cos(uv.x * 8.0 - t * 0.45 * speed));
    vec3 c = uHasCover > 0.5
        ? textureLod(uCover, mirrorUv(uv), 2.2).rgb
        : brandGradient(mirrorUv(uv), t * speed) * 2.2;
    // Grade toward the series colours so any cover reads on-brand.
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    vec3 tinted = mix(vec3(lum), c, 0.82);
    tinted = mix(tinted, tinted * mix(vec3(1.0),
        (uAccent + uSupport) * 0.9, 0.38), 0.55);
    float vig = 1.0 - 0.50 * smoothstep(0.35, 1.65, length(p));
    return tinted * vig * (0.45 + 0.55 * uBackdrop.x) *
        (1.0 - uBackdrop.w) * (1.0 + 0.13 * kick * uBackdrop.x);
}

float textLod(float h) { return max(log2(160.0 * gAa / max(h, 1e-4)), 0.0); }
// One atlas row, left edge at anchor.x, centre height anchor.y, height h.
// Shrinks to fit maxW so long titles never leave the card.
float textMask(int row, vec2 q, vec2 anchor, float h, float maxW) {
    float a = uRowA[row];
    if (a <= 0.0 || h <= 0.0) return 0.0;
    float w = h * a;
    if (w > maxW) { h *= maxW / w; w = maxW; }
    vec2 l = (q - vec2(anchor.x, anchor.y - h * 0.5)) / vec2(w, h);
    if (l.x < 0.0 || l.y < 0.0 || l.x > 1.0 || l.y > 1.0) return 0.0;
    vec2 uv = vec2(l.x * uRowW[row], (float(row) + 1.0 - l.y) * 0.25);
    return textureLod(uText, uv, textLod(h)).a;
}
const float ADV = 0.52;
float glyph(int g, vec2 l, float h) {
    float cx = 0.5 + (l.x - 0.5) * (ADV / 0.75);
    vec2 uv = vec2((float(g) + cx) * uRowW.w, (4.0 - l.y) * 0.25);
    return textureLod(uText, uv, textLod(h)).a;
}
// "m:ss" (or "-m:ss"); align 0 = left at pos.x, 1 = right at pos.x.
float clockMask(vec2 q, vec2 pos, float h, float secs, bool neg, float align) {
    float s = max(floor(secs), 0.0);
    float m = min(floor(s / 60.0), 99.0);
    float ss = s - floor(s / 60.0) * 60.0;
    float nm = m >= 10.0 ? 2.0 : 1.0;
    float n = (neg ? 1.0 : 0.0) + nm + 3.0;
    float adv = h * ADV;
    float fx = (q.x - (pos.x - n * adv * align)) / adv;
    if (fx < 0.0 || fx >= n || abs(q.y - pos.y) > h * 0.5) return 0.0;
    float k = floor(fx);
    float j = neg ? k - 1.0 : k;
    int g;
    if (neg && k < 0.5) g = 11;
    else if (j < nm - 0.5) g = int(nm > 1.5 ? (j < 0.5 ? floor(m / 10.0) : mod(m, 10.0)) : m);
    else if (j < nm + 0.5) g = 10;
    else if (j < nm + 1.5) g = int(floor(ss / 10.0));
    else g = int(mod(ss, 10.0));
    return glyph(g, vec2(fx - k, (q.y - pos.y) / h + 0.5), h);
}

float bandAt(float u) {
    return textureLod(uBands, vec2(clamp(u, 0.0, 1.0) * (63.0 / 64.0) +
        0.5 / 64.0, 0.5), 0.0).r;
}

// Drawn player buttons, centred at c with radius r. kind: 0 heart,
// 1 previous, 2 pause, 3 next, 4 earbuds.
float buttonMask(int kind, vec2 q, vec2 c, float r) {
    vec2 p = (q - c) / r;
    if (kind == 0) {
        vec2 hp = vec2(abs(p.x), -p.y + 0.08) * 1.15;
        float d;
        if (hp.y + hp.x > 1.0) {
            vec2 v = hp - vec2(0.25, 0.75);
            d = sqrt(dot(v, v)) - 0.35355;
        } else {
            vec2 v1 = hp - vec2(0.0, 1.0);
            vec2 v2 = hp - 0.5 * max(hp.x + hp.y, 0.0);
            d = sqrt(min(dot(v1, v1), dot(v2, v2))) * sign(hp.x - hp.y);
        }
        return fillA(d * r / 1.15);
    }
    if (kind == 2) {
        float d = min(sdBox(p - vec2(-0.34, 0.0), vec2(0.17, 0.62), 0.08),
                      sdBox(p - vec2(0.34, 0.0), vec2(0.17, 0.62), 0.08));
        return fillA(d * r);
    }
    if (kind == 1 || kind == 3) {
        // 1.75.0: previous/next were mirrored (founder print: the row
        // read heart, next, pause, previous, earbuds). Previous is
        // bar + two triangles pointing left; next is its mirror.
        float dir = kind == 1 ? 1.0 : -1.0;
        vec2 pp = vec2(p.x * dir, p.y);
        float d = sdBox(pp - vec2(-0.72, 0.0), vec2(0.11, 0.58), 0.05);
        d = min(d, sdTri(pp, vec2(0.08, 0.58), vec2(0.08, -0.58),
            vec2(-0.52, 0.0)));
        d = min(d, sdTri(pp, vec2(0.78, 0.58), vec2(0.78, -0.58),
            vec2(0.18, 0.0)));
        return fillA(d * r);
    }
    // Earbuds: two buds with stems.
    float d = 1e3;
    for (int i = 0; i < 2; i++) {
        float sx = i == 0 ? -0.42 : 0.42;
        vec2 bud = vec2(sx, 0.30);
        d = min(d, length(p - bud) - 0.34);
        d = min(d, sdSeg(p, bud + vec2(sx * 0.25, -0.18),
            vec2(sx * 1.08, -0.72)) - 0.13);
    }
    return fillA(d * r);
}

// Speaker icon for the volume row; waves grow with the level.
float speakerMask(vec2 q, vec2 c, float r, bool waves) {
    vec2 p = (q - c) / r;
    float d = sdBox(p - vec2(-0.42, 0.0), vec2(0.20, 0.30), 0.06);
    d = min(d, sdTri(p, vec2(-0.30, 0.30), vec2(-0.30, -0.30),
        vec2(0.28, -0.72)));
    d = min(d, sdTri(p, vec2(-0.30, 0.30), vec2(0.28, 0.72),
        vec2(0.28, -0.72)));
    float m = fillA(d * r);
    if (waves) {
        float ring = abs(length(p - vec2(0.18, 0.0)) - 0.62);
        float arc = strokeA(ring * r, r * 0.16) *
            smoothstep(0.05, 0.45, p.x) *
            (0.35 + 0.65 * uVolumeLevel);
        float ring2 = abs(length(p - vec2(0.18, 0.0)) - 0.95);
        arc += strokeA(ring2 * r, r * 0.16) *
            smoothstep(0.25, 0.75, p.x) * uVolumeLevel;
        m = max(m, clamp(arc, 0.0, 1.0));
    }
    return m;
}

// The whole card over bg. q is card-local (origin at card centre).
vec3 renderCard(vec2 q, vec3 bg) {
    float portrait = uPortrait;
    vec2 half_ = uCardHalf;
    float kick = clamp(uKick, 0.0, 1.2);
    float dCard = sdBox(q, half_, 0.085);
    // Soft shadow under the floating card.
    float shadow = exp(-max(sdBox(q - vec2(0.0, -0.045), half_, 0.085),
        0.0) * 9.0) * 0.45;
    vec3 col = bg * (1.0 - shadow * (1.0 - fillA(dCard)));
    // Border glow outside the card, series gradient.
    float glowAmt = exp(-max(dCard, 0.0) * 14.0) * uBorderGlow *
        (0.35 + 0.30 * kick + 0.20 * uBeat + 0.12 * uMotion.w * kick);
    vec3 borderCol = mix(uSupport, uAccent,
        clamp(q.x / max(half_.x, 0.1) * 0.5 + 0.5, 0.0, 1.0));
    col += borderCol * glowAmt * 0.55 * (1.0 - fillA(dCard));
    if (dCard > 0.06) return col;

    // Dark glass: backdrop dimmed through it, diagonal sheen, top light.
    vec3 glassCol = mix(bg * 0.30, vec3(0.030, 0.024, 0.048),
        0.45 + 0.50 * uGlass);
    float sheenD = (q.x * 0.55 + q.y - half_.y * 0.55) * 2.6;
    float sheen = exp(-sheenD * sheenD);
    glassCol += vec3(0.10, 0.09, 0.13) * sheen * (1.15 - uGlass * 0.5);
    glassCol += borderCol * 0.05 * (0.5 + 0.5 * kick);
    float cardA = fillA(dCard);
    col = over3(col, glassCol, cardA * (0.55 + 0.45 * uGlass));
    // Crisp border line.
    col = over3(col, mix(vec3(0.85), borderCol, 0.55),
        strokeA(dCard, 0.006) * (0.35 + 0.45 * uBorderGlow));

    // Layout anchors per format.
    float x0, x1;              // right column (landscape) / text column
    vec2 artC; float artSide;
    float nowY, titleY, artistY, waveY, btnY, volY;
    if (portrait > 0.5) {
        x0 = -half_.x + 0.09; x1 = half_.x - 0.09;
        artSide = min(0.62 * uCoverScale, half_.x * 1.72);
        artC = vec2(0.0, half_.y - 0.08 - artSide * 0.5);
        nowY = -0.09; titleY = -0.205; artistY = -0.295;
        waveY = -0.405; btnY = -0.548; volY = -0.652;
    } else {
        artSide = min(1.02 * uCoverScale, half_.y * 1.80);
        artC = vec2(-half_.x + 0.14 + artSide * 0.5, 0.0);
        x0 = artC.x + artSide * 0.5 + 0.12; x1 = half_.x - 0.14;
        nowY = 0.42; titleY = 0.235; artistY = 0.095;
        waveY = -0.105; btnY = -0.335; volY = -0.515;
    }
    float colW = max(x1 - x0, 0.1);

    // Art square: cover, own logo or crowned SS, rounded, accent rim.
    vec2 ap = q - artC;
    float dArt = sdBox(ap, vec2(artSide * 0.5), artSide * 0.09);
    if (dArt < 0.03) {
        vec2 auv = ap / artSide + 0.5;
        vec3 art;
        if (uArtMode > 1.5 || (uArtMode > 0.5 && uHasLogo < 0.5) ||
            (uArtMode < 0.5 && uHasCover < 0.5)) {
            art = mix(vec3(0.05, 0.03, 0.09),
                mix(uSupport, uAccent, auv.x) * 0.35, auv.y);
            art = over3(art, mix(vec3(1.0), uAccent, 0.35),
                ssMask(q, artC, artSide * 0.30));
        } else if (uArtMode > 0.5) {
            art = mix(vec3(0.05, 0.03, 0.09),
                mix(uSupport, uAccent, auv.x) * 0.30, auv.y);
            vec2 lp = ap / (artSide * 0.42);
            vec2 luv = vec2(lp.x, -lp.y / max(uLogoAspect, 0.05)) * 0.5 + 0.5;
            if (luv.x > 0.0 && luv.x < 1.0 && luv.y > 0.0 && luv.y < 1.0) {
                vec4 lg = textureLod(uLogoTex, luv, 1.0);
                art = over3(art, lg.rgb, lg.a);
            }
        } else {
            art = textureLod(uCover, coverUv(clamp(auv, 0.0, 1.0)), 0.0).rgb;
            art *= 1.0 + 0.05 * kick;
        }
        col = over3(col, art, fillA(dArt));
        col = over3(col, mix(vec3(0.9), uAccent, 0.5),
            strokeA(dArt, 0.005) * 0.55);
    }

    // Crowned SS signature in the card corner (the reference's logo slot).
    col = over3(col, mix(vec3(0.92), uAccent, 0.30),
        ssMask(q, vec2(half_.x - 0.155, half_.y - 0.145), 0.085) * 0.9);

    // NOW PLAYING + mini EQ from the live spectrum.
    if (uTextCtl.x > 0.5) {
        float h = portrait > 0.5 ? 0.060 : 0.072;
        col = over3(col, mix(vec3(0.95), uAccent, 0.35),
            textMask(2, q, vec2(x0, nowY), h, colW * 0.72));
        if (uTextCtl.y > 0.5) {
            float tw = min(h * uRowA[2], colW * 0.72);
            float eqX = x0 + tw + 0.055;
            for (int i = 0; i < 5; i++) {
                float bx = eqX + float(i) * 0.030;
                if (bx > x1 - 0.16) break;
                float v = bandAt(0.04 + float(i) * 0.11);
                float bh = 0.012 + 0.055 * clamp(v * 1.25, 0.0, 1.0);
                float d = sdSeg(q, vec2(bx, nowY - bh), vec2(bx, nowY + bh));
                col = over3(col, mix(uAccent, vec3(1.0), 0.25),
                    strokeA(d, 0.011));
            }
        }
    }
    // Title / artist.
    if (uTextCtl.z > 0.5) {
        float h = (portrait > 0.5 ? 0.088 : 0.108) * uTitleScale;
        col = over3(col, vec3(0.98),
            textMask(0, q, vec2(x0, titleY), h, colW));
    }
    if (uTextCtl.w > 0.5) {
        float h = (portrait > 0.5 ? 0.070 : 0.084) * uTitleScale;
        col = over3(col, vec3(0.72, 0.70, 0.78),
            textMask(1, q, vec2(x0, artistY), h, colW));
    }

    // Waveform tape + clocks + progress line.
    float waveAmp = (portrait > 0.5 ? 0.062 : 0.105) * uWave.y;
    if (uWave.w > 0.5) {
        float ch = portrait > 0.5 ? 0.058 : 0.068;
        col = over3(col, vec3(0.90),
            clockMask(q, vec2(x0, waveY), ch, uElapsed, false, 0.0));
        col = over3(col, vec3(0.90),
            clockMask(q, vec2(x1, waveY), ch, uRemaining, true, 1.0));
    }
    if (uWave.x > 0.5) {
        float wx0 = uWave.w > 0.5 ? x0 + 0.235 : x0;
        float wx1 = uWave.w > 0.5 ? x1 - 0.265 : x1;
        if (portrait > 0.5 && uWave.w > 0.5) { wx0 = x0 + 0.20; wx1 = x1 - 0.23; }
        if (q.x > wx0 - 0.02 && q.x < wx1 + 0.02 &&
            abs(q.y - waveY) < waveAmp + 0.03) {
            float u = clamp((q.x - wx0) / max(wx1 - wx0, 0.05), 0.0, 1.0);
            float f = u * 47.0;
            int i0 = int(floor(f));
            int i1 = min(i0 + 1, 47);
            float v = mix(uTape[i0], uTape[i1], fract(f));
            v = clamp(v, 0.03, 1.0);
            float barC = wx0 + (floor(f) + 0.5) / 48.0 * (wx1 - wx0);
            float d = sdSeg(q, vec2(barC, waveY - v * waveAmp),
                vec2(barC, waveY + v * waveAmp));
            // Played half (left of now) in the wave colour, future dimmer.
            float played = uWave.z > 0.5
                ? 1.0 - smoothstep(0.485, 0.515, u + uTapeShift / 48.0)
                : 1.0;
            vec3 wc = mix(vec3(0.55, 0.53, 0.62), uWaveColor, played);
            col = over3(col, wc, strokeA(d, 0.0095) *
                (0.45 + 0.55 * played));
            col += uWaveColor * exp(-abs(d) * 60.0) * 0.18 * played *
                (0.5 + 0.5 * kick);
        }
        if (uWave.z > 0.5) {
            float py = waveY - waveAmp - 0.038;
            float dTrack = sdSeg(q, vec2(x0, py), vec2(x1, py));
            col = over3(col, vec3(0.35, 0.33, 0.42), strokeA(dTrack, 0.007));
            float px = mix(x0, x1, clamp(uProgress, 0.0, 1.0));
            float dFill = sdSeg(q, vec2(x0, py), vec2(px, py));
            col = over3(col, uWaveColor, strokeA(dFill, 0.009));
            col = over3(col, vec3(1.0),
                fillA(length(q - vec2(px, py)) - 0.016));
        }
    }

    // Buttons row: five slots, each hideable on its own.
    float btnR = portrait > 0.5 ? 0.052 : 0.062;
    for (int i = 0; i < 5; i++) {
        float on = i == 0 ? uButtons.x : i == 1 ? uButtons.y :
            i == 2 ? uButtons.z : i == 3 ? uButtons.w : uButtons2.x;
        if (on < 0.5) continue;
        float bx = mix(x0 + colW * 0.08, x1 - colW * 0.08, float(i) / 4.0);
        float rr = i == 2 ? btnR * 1.12 : btnR;
        vec3 bc = i == 0 ? mix(vec3(0.85), uAccent, 0.45) : vec3(0.94);
        col = over3(col, bc, buttonMask(i, q, vec2(bx, btnY), rr));
    }

    // Volume row: speaker, track with knob at the level, speaker + waves.
    if (uButtons2.y > 0.5) {
        float vr = portrait > 0.5 ? 0.045 : 0.055;
        col = over3(col, vec3(0.88),
            speakerMask(q, vec2(x0 + 0.045, volY), vr, false));
        col = over3(col, vec3(0.88),
            speakerMask(q, vec2(x1 - 0.045, volY), vr, true));
        float tx0 = x0 + 0.13, tx1 = x1 - 0.13;
        float dTrack = sdSeg(q, vec2(tx0, volY), vec2(tx1, volY));
        col = over3(col, vec3(0.40, 0.38, 0.48), strokeA(dTrack, 0.010));
        float kx = mix(tx0, tx1, clamp(uVolumeLevel, 0.0, 1.0));
        float dFill = sdSeg(q, vec2(tx0, volY), vec2(kx, volY));
        col = over3(col, mix(vec3(0.95), uAccent, 0.35),
            strokeA(dFill, 0.012));
        col = over3(col, vec3(1.0), fillA(length(q - vec2(kx, volY)) - 0.030));
        col = over3(col, uAccent,
            fillA(length(q - vec2(kx, volY)) - 0.013) * 0.85);
    }
    return col;
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= aspect;
    gAa = 2.2 / max(uAspect.y, 1.0);
    float kick = clamp(uKick, 0.0, 1.2);
    vec3 bg = backdrop(p);

    // Card-local point: centre (with shake), pulse scale, liquid warp.
    vec2 q = (p - uCardCenter) / max(uMotion.z, 0.5);
    float distort = uMotion.x * kick;
    if (distort > 0.001) {
        float t = uTime;
        q += distort * 0.010 * vec2(
            sin(q.y * 13.0 + t * 39.0), cos(q.x * 11.0 - t * 34.0));
        q *= 1.0 - 0.018 * distort * exp(-dot(q, q) * 1.4);
    }
    // RGB split on the kick: render the card three times offset, only
    // near the card, and take one channel from each. Moderate by default.
    float split = uMotion.y * kick * 0.011;
    vec3 col;
    bool nearCard = abs(q.x) < uCardHalf.x + 0.14 &&
        abs(q.y) < uCardHalf.y + 0.14;
    if (split > 0.0006 && nearCard) {
        vec2 off = vec2(split, split * 0.35);
        col.r = renderCard(q + off, bg).r;
        col.g = renderCard(q, bg).g;
        col.b = renderCard(q - off, bg).b;
    } else {
        col = renderCard(q, bg);
    }
    // Gentle vignette + fade in/out to black over the window.
    col *= 1.0 - 0.28 * smoothstep(0.55, 1.7, length(p));
    col *= clamp(uFade, 0.0, 1.0);
    frag = vec4(col, 1.0);
}
"""
}
