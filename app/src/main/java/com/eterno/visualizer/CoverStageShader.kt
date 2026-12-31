package com.eterno.visualizer

/**
 * Cover Stage: one full-screen pass that draws the whole picture.
 *
 * Layers, back to front:
 * 1. the cover, enlarged and blurred (golden-angle disc over the mip chain),
 *    with the light distortions, the beat effects, a grade, light leaks, dust
 *    and a vignette;
 * 2. kick echo frames, the drop shadow, the colour halo, the side spectrum and
 *    the glass-floor reflection;
 * 3. the sharp cover square (flat or in 3D perspective) with border and sheen;
 * 3b. screen effects (VHS, lens, CRT, mosaic, beat colour) over the background
 *    only or over the background and the square; the texts always stay clean;
 * 4. intro/outro, progress line and texts;
 * 5. film grain.
 *
 * Every animated input is a uniform computed from media time on the CPU
 * ([CoverStageMath]), so preview and MP4 match. The output feeds FelineAveeShader.POST.
 */
internal object CoverStageShader {
    // Split in two: one string constant can't pass 64 KB in a class file (1.34.0).
    // Plain vals (not const) so the compiler joins them at run time.
    // Shared with SCREEN_FX (1.47.0): the noise and the colour-only screen effects.
    private val SCREEN_NOISE = """float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash12(i), hash12(i + vec2(1.0, 0.0)), u.x),
               mix(hash12(i + vec2(0.0, 1.0)), hash12(i + vec2(1.0, 1.0)), u.x), u.y);
}

"""

    private val SCREEN_COLOR = """// Interference bar phase from the 24 fps step of the media time (not the wrapped
// frameStep, which would jump every ~41.5 s): one roll in ~2.6 s.
float t_bars(float t) {
    return fract(floor(t * 24.0) / 24.0 * 0.38);
}

// Colour-only screen effects; frame-space cells, so preview and MP4 match.
vec3 screenColor(vec3 c, vec3 tint, vec2 uv, float aspect, float lineId, float frameStep) {
    if (uFxD.y > 0.001) {
        // Duotone: deep complementary shadows, highlights in the cover's colour.
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        vec3 hi = mix(tint, vec3(1.0), 0.30);
        vec3 lo = (vec3(1.0) - tint) * 0.07 + vec3(0.012, 0.008, 0.035);
        c = mix(c, mix(lo, hi, smoothstep(0.02, 0.95, l)), uFxD.y);
    }
    if (uFxC.z > 0.001) {
        // Bloom: highlights glow and bleed, a soft lift keeps the blacks deep.
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        c += (c + 0.15) * smoothstep(0.45, 1.0, l) * uFxC.z * 0.60;
        c = mix(c, 1.0 - (1.0 - c) * (1.0 - c * 0.35), uFxC.z * 0.35);
    }
    if (uFxC.w > 0.001) {
        // Halftone: 90 dots per frame height (frame space, so preview and MP4 match);
        // where a dot gets under ~5 pixels it fades to the plain colour, no moire.
        vec2 cell = uv * vec2(aspect, 1.0) * 90.0;
        vec2 cf = fract(cell) - 0.5;
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        float rr = 0.68 * sqrt(clamp(l, 0.0, 1.0));
        float aa = max(fwidth(cell.y), 1e-3);
        float dotK = smoothstep(rr + aa, rr - aa, length(cf));
        vec3 ink = c / max(l, 0.08) * 0.85;
        vec3 ht = mix(vec3(0.02), min(ink, vec3(1.0)), dotK);
        float fade = smoothstep(0.30, 0.18, aa);
        c = mix(c, mix(c, ht, fade), uFxC.w);
    }
    if (uVhsA.w > 0.001) {
        // 270 lines per frame height; where pixels are too few to draw them (ECO,
        // small previews) they fade to their mean instead of beating into moiré.
        float sl = 0.5 + 0.5 * cos(uv.y * 270.0 * 6.2831853);
        sl = mix(sl, 0.5, smoothstep(0.35, 0.7, fwidth(uv.y * 270.0)));
        c *= (1.0 - uVhsA.w * 0.30 * sl) * (1.0 + uVhsA.w * 0.10);
    }
    if (uFxB.y > 0.001) {
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        vec3 tape = mix(vec3(l), c, 0.72) * 0.90 + 0.055;
        tape *= vec3(1.05, 1.0, 0.92);
        tape += vec3(-0.01, 0.02, 0.035) * (1.0 - l);
        c = mix(c, tape, uFxB.y);
    }
    if (uFxB.x > 0.001) {
        float snow = hash12(floor(uv * vec2(aspect, 1.0) * 360.0) + mod(frameStep * vec2(13.1, 71.7), 289.0));
        c = mix(c, vec3(snow), uFxB.x * 0.16);
        float drop = hash12(vec2(lineId * 1.37, frameStep * 0.71));
        if (drop > 1.0 - 0.012 * uFxB.x) {
            float seg = smoothstep(0.35, 0.65, vnoise(vec2(uv.x * 18.0, lineId + frameStep)));
            c = mix(c, vec3(0.92), seg * 0.75);
        }
    }
    if (uFxC.y > 0.001) {
        // Interference: a bright bar rolls up the frame with torn lines inside it,
        // over a slow dark hum bar (mains hum on an old set).
        float by = t_bars(uTime);
        float dy = abs(uv.y - by);
        dy = min(dy, 1.0 - dy);
        float bar = smoothstep(0.075, 0.0, dy);
        float torn = hash12(vec2(lineId * 0.73, frameStep * 1.3)) - 0.5;
        c = c * (1.0 + 0.30 * bar * uFxC.y) + (0.05 + 0.30 * torn) * bar * uFxC.y;
        float hum = 0.5 + 0.5 * sin((uv.y + fract(floor(uTime * 24.0) / 24.0 * 0.21)) * 6.2831853 * 1.5);
        c *= 1.0 - 0.14 * uFxC.y * hum;
    }
    if (uBeatColor.a > 0.001) {
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        float k = uBeatColor.a;
        if (uBeatColorMode > 1.5) {
            c = max(mix(vec3(l), c, 1.0 + 0.9 * k), 0.0);
        } else {
            vec3 hue = uBeatColorMode > 0.5 ? uBeatColor.rgb : tint;
            c = mix(c, l * hue * 1.7 + hue * 0.04, 0.55 * k);
        }
    }
    return c;
}

"""

    private val FRAGMENT_HEAD = """precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uCover;     // mipmapped cover art (row 0 = top of the image)
uniform sampler2D uBlur;      // the cropped cover, pre-blurred by BLUR (square space, y up)
uniform sampler2D uMedia;     // 1.32.0: background image or video frame, pre-blurred by BLUR (y up)
uniform vec4 uMediaA;         // alpha, aspect (w / h), zoom, mirror (1 = flipped)
uniform vec4 uMediaB;         // framing x, framing y (-1..1), contrast, saturation
uniform float uMediaBright;
uniform sampler2D uSpec;      // 64x1 spectrum, red channel
uniform vec2 uAspect;         // frame size in pixels
uniform vec2 uCoverCrop;      // uv scale that crops non-square art to its centre square
uniform float uCoverLods;     // index of the smallest mip level
uniform float uTime;          // media seconds
uniform float uKickBg;        // beat response of the background (0..~1.8)
uniform float uKickCover;     // beat response of the square
uniform float uKickAge;       // seconds since the last kick, < 0 = none
uniform float uEchoGate;      // 1 when the square answers the beat
uniform vec3 uBgMotion;       // x, y (frame-height units), rotation (rad)
uniform vec3 uCoverMotion;    // x, y, rotation
uniform vec2 uTilt;           // yaw, pitch (rad)
uniform vec2 uStageZoom;      // extra scale of the background and the square (1 = none)
uniform float uCoverSize;     // side, frame-height units
uniform float uHideCover;     // 1 = the Shorts player draws the cover (1.13.0)
uniform float uShatter;       // 1 = the cover is in shards (1.29.0): its own pass draws them
uniform float uCoverY;        // centre height
uniform float uCoverX;        // centre across (1.19.0), frame-height units
uniform float uCoverRadius;
uniform float uCoverShadow;
uniform float uCoverBorder;
uniform vec3 uBorderColor;
uniform float uCoverGlow;
uniform float uCoverPulse;
uniform float uBgZoom;
uniform float uBgBright;
uniform float uBgSat;
uniform float uBgVignette;
uniform float uFxZoom;
uniform float uFxFlash;
uniform float uFxShock;
uniform float uFxSplit;
uniform float uDWave;
uniform float uDLiquid;
uniform float uDSwirl;
uniform float uDHeat;
uniform float uDSpeed;
// 1.38.0: x ripple, y kaleidoscope, z lens, w kick slices; uDist3: x mirror mode, y kick push (0..1.5),
// z age of the newest kick (s, <0 none), w that kick's id (0..996).
uniform vec4 uDist2;
uniform vec4 uDist3;
uniform float uDust;
uniform float uLeak;
uniform float uSheen;
uniform float uGrain;
uniform float uEcho;
uniform float uReflect;
uniform float uSpectrum;
uniform float uShow;          // intro/outro: 0 = black, 1 = shown
uniform sampler2D uSongTex;   // song name + artist (premultiplied, row 0 = top)
uniform vec4 uSongRect;       // x0, y0, x1, y1 in frame-height units
uniform float uSongAlpha;     // 0 = hidden
uniform float uSongSheen;
uniform float uSongReveal;    // REVEAL effect progress 0..1, < 0 = effect off
uniform float uSongLeft;      // 1 = text aligned left (reveal from the left)
uniform sampler2D uAuthorTex;
uniform vec4 uAuthorRect;
uniform float uAuthorAlpha;
uniform float uAuthorSheen;
uniform float uProgress;      // 0..1, < 0 = no progress line
uniform float uProgressStyle; // 0 line, 1 wave, 2 neon, 3 blocks, 4 spectrum (1.27.0)
uniform float uBarKick;       // 0..1.4 kick pulse for the bar, independent of the beat target
uniform float uFxLayer;       // screen effects: 1 = background and square, 0 = background only
uniform vec4 uVhsA;           // VHS tracking, line jitter, colour bleed, scanlines
uniform vec4 uFxB;            // VHS snow, tape colour, lens aberration, CRT curve
uniform float uMosaic;        // blocks right after a kick (0 = off)
uniform vec4 uFxC;            // tape sway, interference bar, bloom, halftone (1.23.0)
uniform vec4 uFxD;            // depth of field, duotone, -, - (1.23.0)
uniform vec4 uVinyl;          // shape (0 square, 1 vinyl, 2 CD, 3 cassette), spin angle (rad), label radius, song progress (cassette)
uniform float uBeatVig;       // beat vignette, already shaped by the music (0..1)
uniform vec4 uBeatColor;      // rgb, amount (already shaped by the kick)
uniform float uBeatColorMode; // 0 = cover tint, 1 = rgb, 2 = saturation
uniform vec2 uTransition;     // section transition: white flash, black dip (0..1)
uniform vec4 uRing;           // ring style (0 off, 1..7 and 11..15 around the square, 8..10 circular), amount, gap, bass
uniform vec4 uRingColor;      // rgb, w = 1: use the cover tint, w = 2: rainbow round the cover (1.34.0)
uniform vec4 uTint;           // 1.36.0: colour change rgb, amount
uniform vec2 uTintWhere;      // 1.36.0: background, cover (0/1)
uniform float uSheenPos;      // 1.36.0: light pass position 0..1 (forward only, CPU)
uniform vec2 uCine;           // 1.35.0: anamorphic streak amount, kick (0..1.2); grade and letterbox are in the POST
uniform vec4 uRingBox;        // 1.47.0: Shorts card box (centre xy, half wh, frame units); z = 0: round the square
uniform float uRingBoxR;      // the card's corner radius (frame units)
uniform vec2 uRing2;          // ring thickness (0..1), spin phase in turns (media time) (1.21.0)
uniform sampler2D uLogoTex;   // channel logo (premultiplied, row 0 = top), unit 2
uniform vec4 uLogoRect;       // x0, y0, x1, y1 in frame-height units (scale and float applied)
uniform vec4 uLogoFx;         // alpha, rotation (rad), glow, glitch
uniform float uLogoHaloLod;   // mip level for the glow halo (depends on the image size)
// Efeitos 2.0 (1.18.0). All inputs come from media time and the analysis (CPU).
uniform float uBlackBg;       // 0 blurred cover, 1 black (Shorts backdrop), 2 deep colour (1.19.0)
uniform vec4 uBgFx;           // grid, floaters, aurora, floater size (0..1)
uniform vec4 uExtra;          // colour of the new effects, w = 1: the cover tint
uniform vec3 uExtraDrive;     // effect time (s), kick drive (0..~1.4), bass (0..1)
uniform vec2 uOutline;        // liquid outline: amount, wave size
uniform float uBorderMode;    // block 81: 0 infinito (straight lines), 1 circular (closed)
uniform float uGridPx;        // stage target height / 1080: neon grid look in frame units
uniform vec4 uWave;           // wave line: amount, centre y, half width, height (1.19.0)
uniform vec4 uWarp;           // 1.48.0: hyperspace, tunnel, lasers (0..1), journey distance (0..16)
uniform vec2 uWarp2;          // kick drive (0..1.4), drop envelope (0..1)
uniform vec4 uLaser[8];       // per beam: direction xy, origin x, hue (CPU, media time: CoverLasers)

"""

    private val FRAGMENT_HEAD_B = """vec2 rot(vec2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

// Mirrored repeat: drift and distortion never reveal a hard edge.
vec2 mirrorUv(vec2 uv) {
    vec2 m = mod(uv, 2.0);
    return mix(m, 2.0 - m, step(1.0, m));
}

// Square space (0..1, y up) to texture space, cropped to the centre square.
vec2 coverUv(vec2 uv) {
    uv = (uv - 0.5) * uCoverCrop + 0.5;
    return vec2(uv.x, 1.0 - uv.y);
}

vec3 background(vec2 uv) {
    return textureLod(uBlur, mirrorUv(uv), 0.0).rgb;
}

vec3 mediaAt(vec2 uv) {
    return textureLod(uMedia, mirrorUv(uv), 0.0).rgb;
}

// Overlay text: derivatives first (uniform control flow), then the masked read.
vec3 drawText(vec3 col, sampler2D tex, vec4 rect, float alpha, float sheen, vec2 P, float t) {
    vec2 uv = (P - rect.xy) / max(rect.zw - rect.xy, vec2(1e-4));
    vec2 tuv = vec2(uv.x, 1.0 - uv.y);
    vec2 dx = dFdx(tuv);
    vec2 dy = dFdy(tuv);
    if (alpha <= 0.002 || uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) return col;
    vec4 tx = textureGrad(tex, tuv, dx, dy);
    vec3 rgb = tx.rgb;
    if (sheen > 0.5) {
        float pos = mix(-0.4, 1.4, fract(t / 5.0));
        float xs = (uv.x - pos - (uv.y - 0.5) * 0.3) * 7.0;
        rgb += tx.a * vec3(0.5) * exp(-xs * xs);
    }
    return col * (1.0 - tx.a * alpha) + rgb * alpha;
}

// Channel logo: rotated about its centre; derivatives first (uniform control flow).
vec3 drawLogo(vec3 col, vec2 P, float t) {
    // Uniform branch: no logo, no cost (derivatives below stay valid).
    if (uLogoFx.x <= 0.002) return col;
    vec2 c = (uLogoRect.xy + uLogoRect.zw) * 0.5;
    vec2 size = max(uLogoRect.zw - uLogoRect.xy, vec2(1e-4));
    vec2 q = rot(P - c, -uLogoFx.y);
    vec2 uv = q / size + 0.5;
    float glitch = uLogoFx.w;
    // Derivatives of the unshifted coords: the slice seams never pick a blurry mip.
    vec2 tuv0 = vec2(uv.x, 1.0 - uv.y);
    vec2 dx = dFdx(tuv0);
    vec2 dy = dFdy(tuv0);
    // Glitch: a few slices slide sideways for an instant (same cells in preview and MP4).
    if (glitch > 0.001) {
        float slice = floor(uv.y * 9.0);
        float seed = mod(floor(t * 24.0), 997.0);
        uv.x += glitch * 0.08 * (fract(sin((slice + seed) * 78.233) * 43758.5453) - 0.5) *
            step(0.55, fract(sin((slice * 3.1 + seed) * 12.9898) * 43758.5453));
    }
    vec2 tuv = vec2(uv.x, 1.0 - uv.y);
    float alpha = uLogoFx.x;
    // The glow halo reaches a little outside the rect.
    float pad = uLogoFx.z > 0.001 ? 0.15 : 0.0;
    if (alpha <= 0.002 || uv.x < -pad || uv.y < -pad || uv.x > 1.0 + pad || uv.y > 1.0 + pad) return col;
    vec4 tx = vec4(0.0);
    if (uv.x >= 0.0 && uv.y >= 0.0 && uv.x <= 1.0 && uv.y <= 1.0) {
        tx = textureGrad(uLogoTex, tuv, dx, dy);
        if (glitch > 0.001) {
            float o = 0.025 * glitch;
            float r = textureGrad(uLogoTex, tuv + vec2(o, 0.0), dx, dy).r;
            float b = textureGrad(uLogoTex, tuv - vec2(o, 0.0), dx, dy).b;
            tx.rgb = vec3(r, tx.g, b);
        }
    }
    vec3 rgb = tx.rgb;
    if (uLogoFx.z > 0.001) {
        // Soft halo: a blurred copy of the logo, 14% larger, so it never reads past the edge.
        float halo = textureLod(uLogoTex, clamp(0.5 + (tuv - 0.5) * 0.88, 0.0, 1.0), uLogoHaloLod).a;
        // Fades out before the padded edge, even for a logo opaque to its border.
        float outside = max(max(-uv.x, uv.x - 1.0), max(-uv.y, uv.y - 1.0));
        halo *= 1.0 - smoothstep(0.0, pad, outside);
        col += vec3(1.0) * halo * uLogoFx.z * 0.45 * alpha * (1.0 - tx.a);
        rgb += tx.a * vec3(0.35) * uLogoFx.z;
    }
    return col * (1.0 - tx.a * alpha) + rgb * alpha;
}

float sdRoundBox(vec2 q, float r) {
    vec2 d = abs(q) - vec2(0.5 - r);
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}

float sdRect(vec2 p, vec2 b, float r) {
    vec2 d = abs(p) - b + r;
    return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r;
}

// Outline of the artwork: the rounded square, a round disc (vinyl 1.25.0, CD 1.28.0)
// or a cassette (1.28.0), 1 wide and 0.64 tall.
float sdCover(vec2 q, float r) {
    if (uVinyl.x > 2.5) return sdRect(q, vec2(0.5, 0.32), 0.035);
    return uVinyl.x > 0.5 ? length(q) - 0.5 : sdRoundBox(q, r);
}

// Vinyl record colour at local point q (-0.5..0.5). The grooves and the glint stay put
// while the label (the cover) turns; widths in record units with a pixel fade.
vec3 vinylDisc(vec2 q, vec2 labUv, vec2 labDx, vec2 labDy, float fwR, vec3 tint, float kick) {
    float r = length(q) * 2.0;
    float lab = uVinyl.z;
    float g = 0.5 + 0.5 * cos(r * 90.0 * 6.2831853);
    g = mix(g, 0.5, smoothstep(0.25, 0.5, fwR * 90.0));
    vec3 disc = vec3(0.030, 0.030, 0.036) * (0.80 + 0.40 * g);
    float band = smoothstep(lab + 0.02, lab + 0.05, r) * (1.0 - smoothstep(0.93, 0.95, r));
    disc *= mix(0.72, 1.0, band);
    // |cos(angle - 0.9)| as a dot product (no atan); cos^18 by squaring, since the
    // power function is undefined for some inputs on Mali.
    float gx = abs(dot(q, vec2(0.62161, 0.78333))) / max(length(q), 1e-4);
    float g2 = gx * gx;
    float g4 = g2 * g2;
    float g16 = g4 * g4 * g4 * g4;
    float glint = g16 * g2 * band;
    disc += (vec3(0.22) + tint * 0.10) * glint * (0.8 + 0.3 * kick);
    disc += vec3(0.10) * smoothstep(0.955, 0.985, r) * (1.0 - smoothstep(0.985, 1.0, r));
    float lw = fwR + 1e-4;
    float inLab = 1.0 - smoothstep(lab - lw, lab + lw, r);
    vec3 art = textureGrad(uCover, labUv, labDx, labDy).rgb;
    vec3 c = mix(disc, art, inLab);
    // A faint pressed ring at the label edge, then the spindle hole.
    c *= 1.0 - 0.35 * (smoothstep(lab - 0.012 - lw, lab - 0.012, r) - smoothstep(lab - 0.006, lab - 0.006 + lw, r));
    float hole = 1.0 - smoothstep(0.028 - lw, 0.028 + lw, r);
    return mix(c, vec3(0.01), hole);
}

// Compact disc (1.28.0): the cover printed on the whole disc, turning with it, a
// rainbow glint that stays put, the clear hub and the centre hole.
vec3 cdDisc(vec2 q, vec2 labUv, vec2 labDx, vec2 labDy, float fwR, vec3 tint, float kick) {
    float r = length(q) * 2.0;
    float lw = fwR + 1e-4;
    vec3 art = textureGrad(uCover, labUv, labDx, labDy).rgb * 0.94;
    // Glint: two opposite streaks from the light, coloured by the radius (diffraction).
    vec2 dir = vec2(0.62161, 0.78333);
    float gx = abs(dot(q, dir)) / max(length(q), 1e-4);
    float g2 = gx * gx;
    float g4 = g2 * g2;
    float glint = g4 * g4 * smoothstep(0.36, 0.45, r);
    vec3 rainbow = 0.5 + 0.5 * cos(6.2831853 * (r * 1.7 + gx * 0.6 + vec3(0.0, 0.33, 0.67)));
    vec3 c = art + (rainbow * 0.38 + vec3(0.12) + tint * 0.05) * glint * (0.8 + 0.3 * kick);
    // Data edge and a bright rim.
    c = mix(c, vec3(0.80), (smoothstep(0.955, 0.975, r) - smoothstep(0.985, 1.0, r)) * 0.55);
    // Clear plastic hub, a mirror ring, then the hole.
    float hub = 1.0 - smoothstep(0.30 - lw, 0.30 + lw, r);
    c = mix(c, mix(art, vec3(0.78, 0.80, 0.84), 0.70), hub);
    float ring = smoothstep(0.20 - lw, 0.20 + lw, r) * (1.0 - smoothstep(0.26 - lw, 0.26 + lw, r));
    c = mix(c, vec3(0.90) + rainbow * 0.08, ring * 0.6);
    float hole = 1.0 - smoothstep(0.075 - lw, 0.075 + lw, r);
    return mix(c, vec3(0.015), hole);
}

// Cassette (1.28.0), local q with y up, body 1 x 0.64: the cover on the sticker, two
// reels turning in the window (the tape moves from left to right as the song plays).
vec3 cassette(vec2 q, vec2 labUv, vec2 labDx, vec2 labDy, float fw, vec3 tint, float kick, float ang, float prog) {
    float aa = max(fw, 1e-4);
    vec3 body = vec3(0.085, 0.085, 0.095) * (1.0 + 0.25 * q.y);
    float edge = sdRect(q, vec2(0.5, 0.32), 0.035);
    body += vec3(0.10) * (1.0 - smoothstep(0.0, 0.02, -edge)) * smoothstep(-0.3, 0.3, q.y);
    vec3 c = body;
    // Sticker with the cover.
    vec2 sc = vec2(0.0, 0.105);
    float ds = sdRect(q - sc, vec2(0.43, 0.165), 0.02);
    vec3 art = textureGrad(uCover, labUv, labDx, labDy).rgb;
    c = mix(c, art, clamp(0.5 - ds / aa, 0.0, 1.0));
    // Window.
    vec2 wc = vec2(0.0, -0.14);
    float dw = sdRect(q - wc, vec2(0.26, 0.068), 0.03);
    float inW = clamp(0.5 - dw / aa, 0.0, 1.0);
    vec3 win = vec3(0.035, 0.034, 0.04);
    float p = clamp(prog, 0.0, 1.0);
    for (int i = 0; i < 2; i++) {
        float sx = i == 0 ? -0.155 : 0.155;
        vec2 h = q - vec2(sx, wc.y);
        float rh = length(h);
        float tape = i == 0 ? mix(0.118, 0.052, p) : mix(0.052, 0.118, p);
        win = mix(win, vec3(0.13, 0.085, 0.06) * (0.85 + 0.15 * kick), clamp(0.5 - (rh - tape) / aa, 0.0, 1.0));
        // Hub: a white ring with six teeth, turning.
        float hub = clamp(0.5 - (rh - 0.040) / aa, 0.0, 1.0) * clamp(0.5 - (0.026 - rh) / aa, 0.0, 1.0);
        vec2 hr = rot(h, ang);
        float teeth = 0.0;
        if (rh < 0.03) {
            float a = atan(hr.y, hr.x + 1e-6);
            teeth = smoothstep(0.55, 0.85, cos(a * 6.0)) * clamp(0.5 - (rh - 0.029) / aa, 0.0, 1.0)
                * clamp(0.5 - (0.017 - rh) / aa, 0.0, 1.0);
        }
        win = mix(win, vec3(0.88), max(hub, teeth));
    }
    // Smoked glass sheen.
    win += vec3(0.05) * smoothstep(0.0, 0.06, q.y - wc.y + 0.02);
    c = mix(c, win, inW);
    // Bottom plate and screws.
    float plate = sdRect(q - vec2(0.0, -0.275), vec2(0.34, 0.045), 0.02);
    c = mix(c, c * 1.35 + vec3(0.02), clamp(0.5 - plate / aa, 0.0, 1.0));
    for (int i = 0; i < 4; i++) {
        vec2 sp = vec2(i < 2 ? -0.455 : 0.455, (i == 0 || i == 2) ? 0.275 : -0.275);
        float dsc = length(q - sp) - 0.014;
        c = mix(c, vec3(0.45), clamp(0.5 - dsc / aa, 0.0, 1.0));
    }
    return c;
}

// Screen point (frame-height units, centre 0) to the square's local coords
// (-0.5..0.5). A pinhole camera at the frame centre looks at a plane tilted by
// yaw/pitch; with no tilt this is exactly (P - C) / S.
vec2 coverLocal(vec2 P, vec2 C, float S, float rz) {
    vec2 local;
    if (abs(uTilt.x) + abs(uTilt.y) < 1e-4) {
        local = (P - C) / S;
    } else {
        float F = 2.2;
        float cy = cos(uTilt.x);
        float sy = sin(uTilt.x);
        float cp = cos(uTilt.y);
        float sp = sin(uTilt.y);
        vec3 U = vec3(cy, 0.0, -sy);
        vec3 V = vec3(sy * sp, cp, cy * sp);
        vec3 N = cross(U, V);
        vec3 O = vec3(0.0, 0.0, -F);
        vec3 D = normalize(vec3(P, F));
        float t = dot(vec3(C, 0.0) - O, N) / dot(D, N);
        vec3 H = O + t * D - vec3(C, 0.0);
        local = vec2(dot(H, U), dot(H, V)) / S;
    }
    return rot(local, -rz);
}

// Neon floor (and a fainter ceiling) in perspective, lines running towards the camera.
// Called in uniform control flow only (fwidth inside). Ps is the undistorted point (no VHS
// jitter or mosaic) so the line width never jumps at row or block edges.
float neonGrid(vec2 P, vec2 Ps, float T, float kick) {
    float dy = abs(P.y);
    float floorSide = P.y < 0.0 ? 1.0 : 0.45;
    float z = 0.30 / max(dy, 0.004);
    // Half a cell sideways: no line runs straight down the middle of the frame.
    vec2 g = vec2(P.x * z * 1.7 + 0.5, z + T * 0.85);
    float zs = 0.30 / max(abs(Ps.y), 0.004);
    vec2 fw = fwidth(vec2(Ps.x * zs * 1.7, zs));
    // Look in frame units (as on a 1080-line frame): same width and fade in preview and MP4;
    // only the antialiasing edge follows the real pixels.
    vec2 fwRef = fw * uGridPx;
    vec2 dl = 0.5 - abs(fract(g) - 0.5);
    vec2 ln = 1.0 - smoothstep(vec2(0.0), max(fwRef * 1.3 + 0.012, fw), dl);
    // Where the lines get denser than the pixels they fade instead of beating into moire.
    ln *= 1.0 - smoothstep(0.18, 0.45, fwRef);
    float grid = max(ln.x, ln.y) * smoothstep(0.0, 0.16, dy) * floorSide;
    float horizon = exp(-dy * dy * 700.0) * 0.55;
    return (grid * 0.65 + horizon) * (0.65 + 0.55 * kick);
}

// 1.34.0: rainbow colour for the ring (hue 0..1).
vec3 ringHue(float h) {
    return clamp(abs(fract(h + vec3(0.0, 0.6666667, 0.3333333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
}

// Level of band [bi] out of [nb] (no blending between bands).
float ringBand(float bi, float nb) {
    return textureLod(uSpec, vec2(0.03 + (bi + 0.5) / nb * 0.62, 0.5), 0.0).r;
}

// 1.36.0: colour change that keeps the light and shade of the picture.
vec3 tintColor(vec3 c, vec4 tint) {
    float l = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float lt = max(dot(tint.rgb, vec3(0.2126, 0.7152, 0.0722)), 0.05);
    vec3 colored = clamp(tint.rgb * (l / lt), 0.0, 1.0);
    // Highlights stay bright: blend toward white above the tint's own light.
    colored = mix(colored, vec3(1.0), smoothstep(lt, 1.0, l) * 0.6);
    return mix(c, colored, tint.a);
}

// Spectrum level at s (0 bass .. 1 highs) over nb bands, blended between neighbours.
float ringLevel(float s, float nb) {
    float fx = clamp(s, 0.0, 1.0) * nb - 0.5;
    float b0 = clamp(floor(fx), 0.0, nb - 1.0);
    float b1 = min(b0 + 1.0, nb - 1.0);
    float l0 = textureLod(uSpec, vec2(0.03 + (b0 + 0.5) / nb * 0.62, 0.5), 0.0).r;
    float l1 = textureLod(uSpec, vec2(0.03 + (b1 + 0.5) / nb * 0.62, 0.5), 0.0).r;
    return mix(l0, l1, smoothstep(0.0, 1.0, clamp(fx - b0, 0.0, 1.0)));
}

// Deep colour background (1.19.0): near black at the top, the effect colour rising
// from the floor, and a soft pool of light low in the frame.
vec3 deepBg(vec2 P, vec3 c) {
    float v = smoothstep(0.55, -0.62, P.y);
    vec3 base = mix(vec3(0.010, 0.010, 0.018), c * 0.15 + vec3(0.010), v);
    vec2 q = (P - vec2(0.0, -0.40)) * vec2(0.55, 1.6);
    return base + c * exp(-dot(q, q) * 4.0) * 0.20;
}

// Mirrored wave line (1.19.0): the spectrum as two glowing strands that cross like a
// lens, bass in the middle and highs towards the ends. Frame units, media time only.
// fwY: frame units per pixel (taken in uniform flow by the caller). The strands keep
// their width in frame units; on a small target they only widen to one pixel, with
// the brightness scaled down so the line looks the same in the preview and the MP4.
vec3 waveLine(vec2 P, vec3 c, float T, float kick, float fwY) {
    float ax = abs(P.x) / max(uWave.z, 1e-3);
    if (ax >= 1.0) return vec3(0.0);
    // Far from the line (beyond the largest swing plus the glow) nothing shows: skip.
    float y = P.y - uWave.y;
    if (abs(y) > 0.21 * (0.35 + 0.65 * uWave.w) + 0.12) return vec3(0.0);
    float nb = 48.0;
    float fx = ax * (nb - 1.0);
    float b0 = floor(fx);
    float l0 = textureLod(uSpec, vec2(0.03 + (b0 + 0.5) / nb * 0.62, 0.5), 0.0).r;
    float l1 = textureLod(uSpec, vec2(0.03 + (min(b0 + 1.0, nb - 1.0) + 0.5) / nb * 0.62, 0.5), 0.0).r;
    float lv = mix(l0, l1, smoothstep(0.0, 1.0, fx - b0));
    float taper = 1.0 - smoothstep(0.50, 1.0, ax);
    float amp = (0.010 + lv * 0.15 * (0.75 + 0.35 * kick)) * (0.35 + 0.65 * uWave.w) * taper;
    float k = 22.0;
    float ph = P.x * k - T * 2.4;
    float w0 = 0.0024 + 0.0016 * kick;
    float w = max(w0, fwY * 0.8);
    float wk = w0 / w;
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 2; i++) {
        float sgn = i == 0 ? 1.0 : -1.0;
        float off = sgn * amp * sin(ph);
        float slope = sgn * amp * k * cos(ph);
        float dn = (y - off) / sqrt(1.0 + slope * slope);
        float x = dn / w;
        acc += c * (exp(-x * x) * wk + exp(-abs(dn) * 55.0) * 0.30);
    }
    // A thinner third strand out of phase, and a faint fill inside the lens.
    float off3 = amp * 0.55 * sin(P.x * k * 1.7 + T * 1.3);
    float w3 = max(0.0016, fwY * 0.8);
    float d3 = (y - off3) / w3;
    acc += c * exp(-d3 * d3) * 0.45 * (0.0016 / w3);
    float fe = max(0.0015, fwY);
    acc += c * smoothstep(fe, -fe, abs(y) - abs(amp * sin(ph))) * 0.07;
    // The quiet base line keeps the shape readable in silence.
    float wb = max(0.0015, fwY * 0.8);
    float xb = y / wb;
    acc += c * exp(-xb * xb) * 0.25 * (1.0 - ax) * (0.0015 / wb);
    return acc * uWave.x * (1.0 - smoothstep(0.92, 1.0, ax));
}

// Glowing dust rising through the frame; three depths, each cell owns one grain.
float floaters(vec2 P, float T, float size) {
    float acc = 0.0;
    for (int l = 0; l < 3; l++) {
        float fl = float(l);
        float sc = (10.0 - fl * 2.8) / (0.55 + size * 0.9);
        vec2 q = vec2(P.x * sc + sin(T * 0.11 + fl * 2.0) * 0.5 + fl * 7.3, P.y * sc - T * (0.30 + fl * 0.20));
        vec2 id = floor(q);
        vec2 f = fract(q) - 0.5;
        float h = hash12(id + fl * 31.0);
        if (h > 0.55) {
            vec2 o = (vec2(hash12(id + 5.3), hash12(id + 9.1)) - 0.5) * 0.36;
            o.x += sin(T * (0.5 + h) + h * 30.0) * 0.07;
            float d = length(f - o);
            float r = 0.05 + 0.06 * hash12(id + 2.7);
            float core = smoothstep(r, r * 0.25, d);
            float halo = exp(-d * d / (r * r * 2.2)) * 0.35;
            float tw = 0.6 + 0.4 * sin(T * (1.1 + 2.0 * h) + h * 50.0);
            acc += (core + halo) * tw * (0.35 + fl * 0.30);
        }
    }
    return acc;
}

// Two soft bands of light flowing over the top, with faint curtains.
vec3 aurora(vec2 P, float T, vec3 c1) {
    vec3 c2 = clamp(c1.gbr * 0.85 + 0.15, 0.0, 1.5);
    float n1 = vnoise(vec2(P.x * 1.3 + T * 0.12, T * 0.05));
    float y1 = 0.22 + 0.20 * (n1 - 0.5) + 0.04 * sin(P.x * 2.1 + T * 0.3);
    float e1 = (P.y - y1) / 0.09;
    float b1 = exp(-e1 * e1) * (0.45 + 0.55 * vnoise(vec2(P.x * 3.0 - T * 0.2, 1.7)));
    float n2 = vnoise(vec2(P.x * 0.9 - T * 0.09, 4.2));
    float y2 = 0.34 + 0.24 * (n2 - 0.5);
    float e2 = (P.y - y2) / 0.12;
    float b2 = exp(-e2 * e2) * (0.40 + 0.60 * vnoise(vec2(P.x * 2.2 + T * 0.15, 8.3)));
    float cur = 0.78 + 0.22 * sin(P.x * 38.0 + vnoise(vec2(P.x * 5.0, T * 0.3)) * 6.0);
    return (c1 * b1 + c2 * b2 * 0.8) * cur;
}

// Liquid outline: circular = smooth lobes round the square; infinito
// (block 81, default) = two straight horizontal lines running edge to
// edge of the full frame, never closing at the sides, same line at any
// whole-template size or position (only a uniform bass breath moves
// both lines out/in together, the line itself stays straight).
float liquidOutline(vec2 local, float dScreen, float S, vec2 Pc, vec2 C) {
    float T = uExtraDrive.x;
    float amp = S * (0.04 + 0.30 * uOutline.y) * (0.35 + 0.65 * uExtraDrive.z + 0.40 * min(uExtraDrive.y, 1.0));
    float lw = 0.0018;            // frame units: the same line in preview and MP4
    if (uBorderMode < 0.5) {
        float off = S * 0.035 + amp * 0.5;
        float dy = abs(Pc.y - C.y) - (0.5 * S + off);
        float x = dy / lw;
        return exp(-x * x) * min(uOutline.x * 1.4, 1.0);
    }
    if (dot(local, local) < 1e-8) return 0.0;
    float ang = atan(local.y, local.x);
    float w = 0.55 * sin(2.0 * ang + T * 0.9) + 0.30 * sin(3.0 * ang - T * 1.3 + 1.7)
            + 0.15 * sin(5.0 * ang + T * 2.1);
    float off = S * 0.035 + amp * (0.5 + 0.5 * w);
    float x = (dScreen - off) / lw;
    return exp(-x * x) * min(uOutline.x * 1.4, 1.0);
}

// ---------- travel backgrounds (1.48.0) ----------
// D is the journey distance (CPU, from media time and the analysed kicks): every use is a
// whole number of cycles per unit, so its wrap at 16 is invisible.

// Hyperspace: star streaks rushing out of O, longer on the kick and the drop.
// Ps: the smooth point (no VHS line jitter) for the pixel widths.
vec3 hyperspace(vec2 P, vec2 Ps, vec2 O, float D, float kick, float drop, vec3 c1) {
    vec2 d = P - O;
    float r = length(d);
    float a = atan(d.y, d.x) / 6.2831853 + 0.5;
    float px = max(fwidth(length(Ps - O)), 1e-4);
    vec3 acc = vec3(0.0);
    for (int L = 0; L < 3; L++) {
        float fl = float(L);
        float N = 70.0 + 55.0 * fl;
        float cell = floor(a * N);
        float h1 = hash12(vec2(cell, fl * 13.7 + 1.0));
        float h2 = hash12(vec2(fl * 5.1 + 3.0, cell));
        // Depth 0 (far, at the centre) .. 1 (passing the camera); whole-number speeds.
        float z = fract(h2 + D * (1.0 + fl));
        float head = 0.025 / max(1.0 - 0.97 * z, 0.03);
        float len = head * z * (0.12 + 0.45 * kick + 0.65 * drop);
        // Each star sits somewhere inside its angular cell.
        float ca = (fract(a * N) - (0.25 + 0.5 * h1)) / N * 6.2831853 * r;
        float w = 0.0010 + 0.0030 * z;
        float along = smoothstep(head - len - px, head - len + px, r) * smoothstep(head + px, head - px, r);
        float across = smoothstep(w + px, max(w - px, 0.0), abs(ca));
        // Fades in far away and out as it passes the camera (no pop when z wraps).
        float bright = smoothstep(0.0, 0.30, z) * smoothstep(1.0, 0.88, z) * step(0.35, h1) * (0.55 + 0.45 * h2);
        acc += mix(c1, vec3(1.0), 0.35 + 0.4 * z) * along * across * bright;
    }
    // A soft glow at the vanishing point.
    acc += c1 * exp(-r * 9.0) * (0.10 + 0.25 * drop);
    return acc;
}

// Neon tunnel: rounded frames flying out of O, one per journey step, tinted along the way.
vec3 tunnel(vec2 P, vec2 Ps, vec2 O, float D, float kick, vec3 c1) {
    vec2 d = P - O;
    float q = mix(length(d), max(abs(d.x), abs(d.y)), 0.65);
    float z = 0.10 / max(q, 1e-3);
    float zz = z - D * 2.0;
    float ph = fract(zz);
    vec2 ds = Ps - O;
    float fz = max(fwidth(0.10 / max(mix(length(ds), max(abs(ds.x), abs(ds.y)), 0.65), 1e-3)), 1e-4);
    float wid = 0.06 + 0.05 * kick;
    float band = smoothstep(wid + fz, max(wid - fz, 0.0), abs(ph - 0.5));
    // Too many frames per pixel near the centre: fade to their mean (no moire).
    band = mix(band, wid * 2.0, smoothstep(0.25, 0.6, fz));
    float idx = floor(zz);
    // idx steps 32 per wrap of D (2 per unit): its colour repeats every 32 frames.
    vec3 hue = mix(c1, ringHue(fract(mod(idx, 32.0) * 0.137)), 0.45);
    float fade = smoothstep(0.015, 0.10, q) * exp(-q * 1.1);
    return hue * band * fade * (0.45 + 0.75 * kick);
}

// Laser show: beams from two points under the frame, sweeping slowly (media time),
// flashing on the kick and doubling on the drop.
// The beams' angles and colours are the same over the frame: computed once on the CPU.
vec3 lasers(vec2 P, float px, float kick, float drop, vec3 c1) {
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 8; i++) {
        vec4 L = uLaser[i];
        vec2 dir = L.xy;
        vec2 v = P - vec2(L.z, -0.56);
        float along = dot(v, dir);
        float dd = abs(v.x * dir.y - v.y * dir.x);
        float w = 0.0012 + 0.0016 * drop;
        float core = smoothstep(w + px, max(w - px, 0.0), dd);
        float glow = exp(-dd * (55.0 - 25.0 * drop));
        float on = step(0.0, along) * exp(-along * 0.55);
        vec3 col = mix(c1, ringHue(L.w), 0.5);
        acc += col * (core * 1.1 + glow * 0.35) * on;
    }
    return acc * (0.25 + 0.75 * min(kick, 1.2) + 0.8 * drop);
}

float dust(vec2 p, float t) {
    float acc = 0.0;
    for (int l = 0; l < 3; l++) {
        float fl = float(l);
        float sc = 5.0 + fl * 3.5;
        vec2 q = p * sc + vec2(t * (0.04 + fl * 0.025), -t * (0.07 + fl * 0.035));
        vec2 id = floor(q);
        vec2 f = fract(q) - 0.5;
        float h = hash12(id + fl * 17.0);
        if (h > 0.62) {
            vec2 o = vec2(hash12(id + 3.1), hash12(id + 7.7)) - 0.5;
            float d = length(f - o * 0.6);
            float sz = 0.035 + 0.055 * hash12(id + 1.3);
            float tw = 0.55 + 0.45 * sin(t * (0.8 + h * 1.6) + h * 40.0);
            acc += smoothstep(sz, 0.0, d) * tw * (0.30 + fl * 0.28);
        }
    }
    return acc;
}

"""

    private val FRAGMENT_HEAD_C = """void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 P = (vUv - 0.5) * vec2(aspect, 1.0);
    float t = uTime;
    float ds = t * (0.25 + 1.5 * uDSpeed);

    // ---------- 0. screen geometry: CRT curve, VHS lines, kick mosaic ----------
    // G is the warped frame point; the square uses it only when the layer is "all".
    float frameStep = mod(floor(t * 24.0), 997.0);
    float lineId = floor(vUv.y * 240.0);
    vec2 G = P;
    if (uFxB.w > 0.001) {
        vec2 q = P / vec2(aspect * 0.5, 0.5);
        G = P * (1.0 + uFxB.w * 0.075 * dot(q, q));
    }
    if (uFxC.x > 0.001) {
        // Tape sway: two slow sideways waves down the frame (smooth, so it also
        // bends the texture gradients and edge widths below).
        G.x += (sin(vUv.y * 9.0 + t * 2.3) * 0.6 + sin(vUv.y * 23.0 - t * 4.1) * 0.4) * 0.007 * uFxC.x;
    }
    // Smooth point (CRT only) for texture gradients and edge widths: the line
    // jitter and the mosaic jump between pixels and would blur the cover's mips.
    vec2 Gs = G;
    if (uVhsA.y > 0.001) {
        G.x += (hash12(vec2(lineId, frameStep)) - 0.5) * 0.007 * uVhsA.y;
    }
    if (uVhsA.x > 0.001) {
        // A band of bad tracking rolls down the frame; the bottom strip is the head switch.
        float by = fract(-t * 0.09);
        float dy = abs(vUv.y - by);
        dy = min(dy, 1.0 - dy);
        float band = smoothstep(0.07, 0.0, dy);
        float head = smoothstep(0.035, 0.012, vUv.y);
        float wob = vnoise(vec2(lineId * 0.45, t * 31.0)) - 0.5;
        G.x += wob * (0.055 * band + 0.035 * head) * uVhsA.x;
    }
    // Pixels per mosaic block: the block reads the mip that averages its own area.
    float mosaicPx = 1.0;
    if (uMosaic > 0.001) {
        float cells = mix(260.0, 22.0, uMosaic);
        G = (floor(G * cells) + 0.5) / cells;
        mosaicPx = max(uAspect.y / cells, 1.0);
    }
    vec2 Pc = uFxLayer > 0.5 ? G : P;
    vec2 Ps = uFxLayer > 0.5 ? Gs : P;
    // Colour bleed (sideways) plus lens aberration (towards the edges), frame units.
    vec2 chroma = vec2(uVhsA.z * 0.010, 0.0) + G * length(G) * uFxB.z * 0.020;

    // Mean colour of the cover (smallest mip): halo, leaks, dust and spectrum.
    vec3 mean = textureLod(uCover, vec2(0.5), uCoverLods).rgb;
    vec3 tint = mean / max(max(mean.r, max(mean.g, mean.b)), 0.06);
    tint = mix(vec3(1.0), tint, 0.85);

    // Depth of field (1.23.0): how far a point lies from the cover's focus plane.
    float dofFar = 0.0;
    if (uFxD.x > 0.001) {
        vec2 Cf = vec2(uCoverX, uCoverY) + uCoverMotion.xy;
        dofFar = smoothstep(0.10, 0.80, length((G - Cf) * vec2(0.75, 1.0))) * uFxD.x;
    }

    // Colour and drive of the new effects (Efeitos 2.0).
    vec3 xc = uExtra.w > 0.5 ? tint * 1.1 : uExtra.rgb;
    float xT = uExtraDrive.x;
    float xk = min(uExtraDrive.y, 1.4);

    // ---------- 1. background ----------
    // Shorts black backdrop: nothing of the blurred cover, only the effects over black.
    vec3 bg = vec3(0.0);
    float shock = 0.0;
    // 1.32.0: the photo and the creator's media share the drift, distortions, shock and beat zoom.
    vec2 bp = vec2(0.0);
    float zoomFx = 1.0;
    if (uBlackBg < 0.5 || uMediaA.x > 0.001) {
    // Mirror (1.38.0): the seam stays on the frame centre; the background drifts under it.
    vec2 Gm = G;
    if (uDist3.x > 0.5) {
        // 1 sides, 2 top and bottom, 3 four corners.
        if (uDist3.x < 1.5 || uDist3.x > 2.5) Gm.x = -abs(Gm.x);
        if (uDist3.x > 1.5) Gm.y = abs(Gm.y);
    }
    bp = rot(Gm - uBgMotion.xy, uBgMotion.z);
    // Kick push (1.38.0): every distortion grows on the kick when the option is on.
    float dk = 1.0 + uDist3.y;
    if (uDist2.y > 0.001 && dot(bp, bp) > 1e-10) {
        // Kaleidoscope: 3 to 12 mirrored wedges, slowly turning.
        float seg = 3.0 + floor(uDist2.y * 9.0 + 0.5);
        float wedge = 6.2831853 / seg;
        float a = atan(bp.y, bp.x) + ds * 0.12;
        a = mod(a, wedge);
        a = min(a, wedge - a);
        bp = vec2(cos(a), sin(a)) * length(bp);
    }
    if (uDist2.z > 0.001) {
        // Lens: the middle swells like a fisheye, breathing slowly.
        float breath = 0.85 + 0.15 * sin(ds * 0.9);
        bp *= 1.0 - min(uDist2.z * 0.42 * breath * dk, 0.8) * exp(-dot(bp, bp) * 3.2);
    }
    if (uDist2.x > 0.001) {
        // Ripple: water rings run out from the middle.
        float r = length(bp);
        bp += (bp / max(r, 1e-4)) * sin(r * 30.0 - ds * 4.5) * 0.016 * uDist2.x * dk * exp(-r * 1.1) * smoothstep(0.0, 0.06, r);
    }
    if (uDist2.w > 0.001 && uDist3.z >= 0.0 && uDist3.z < 0.6) {
        // Slices: on each kick the frame is cut into strips that jump sideways and settle.
        float rowId = floor((bp.y + 2.0) * 16.0);
        float jump = hash12(vec2(rowId, uDist3.w)) - 0.5;
        float on = step(0.45, hash12(vec2(rowId + 31.0, uDist3.w)));
        bp.x += jump * on * 0.11 * uDist2.w * exp(-uDist3.z * 7.0);
    }
    if (uDSwirl > 0.001) {
        float r = length(bp);
        bp = rot(bp, uDSwirl * dk * 1.1 * exp(-r * 1.8) * sin(ds * 0.7));
    }
    if (uDWave > 0.001) {
        bp += uDWave * dk * 0.032 * vec2(sin(bp.y * 7.0 + ds * 1.7), sin(bp.x * 5.0 - ds * 1.3));
    }
    if (uDLiquid > 0.001) {
        vec2 q = bp * 2.2;
        vec2 w = vec2(vnoise(q + vec2(ds * 0.21, 0.0)), vnoise(q + vec2(5.2, ds * 0.17))) - 0.5;
        vec2 w2 = vec2(vnoise(q * 2.1 + w * 1.7 + ds * 0.1), vnoise(q * 2.1 - w * 1.7 + 3.1)) - 0.5;
        bp += (w + 0.5 * w2) * 0.11 * uDLiquid * dk;
    }
    if (uDHeat > 0.001) {
        float n1 = vnoise(vec2(bp.y * 38.0, ds * 4.0)) - 0.5;
        float n2 = vnoise(vec2(bp.y * 13.0 + 5.0, ds * 2.3)) - 0.5;
        bp.x += (n1 * 0.7 + n2 * 0.3) * 0.022 * uDHeat * dk;
    }
    if (uFxShock > 0.001 && uKickAge >= 0.0 && uKickAge < 1.2) {
        float R = uKickAge * 1.25;
        float r = length(P);
        float x = (r - R) * 9.0;
        float band = exp(-x * x);
        float fade = 1.0 - smoothstep(0.45, 1.2, uKickAge);
        shock = band * fade * uFxShock * min(uKickBg * 2.0 + 0.35, 1.0);
        bp -= (P / max(r, 1e-4)) * shock * 0.035;
    }
    zoomFx = uStageZoom.x * (1.0 + uKickBg * uFxZoom * 0.085) * (1.0 + 0.08 * (1.0 - uShow));
    }
    // Media that covers the photo completely: the photo isn't read at all.
    if (uBlackBg < 0.5 && uMediaA.x < 0.999) {
    float zoom = uBgZoom * zoomFx;
    vec2 buv = bp / (zoom * max(aspect, 1.0)) + 0.5;
    // The blur (and its kick focus) is done once per frame by BLUR into a small target.
    bg = background(buv);
    // RGB split only right after a kick (never from the bass breath), with the
    // same blurred source, so a grey cover stays grey.
    vec2 so = chroma / (zoom * max(aspect, 1.0));
    if (uFxSplit > 0.001 && uKickAge >= 0.0 && uKickAge < 0.35 && uKickBg > 0.01) {
        float amt = uKickBg * uFxSplit * 0.014 * exp(-uKickAge * 9.0);
        so += (P / max(length(P), 0.05)) * amt;
    }
    if (dot(so, so) > 1e-10) {
        bg.r = background(buv + so).r;
        bg.b = background(buv - so).b;
    }
    if (dofFar > 0.002) {
        // Out of focus: an 8-tap disc over the pre-blurred photo, wider far from the cover.
        float r = dofFar * 0.030 / (zoom * max(aspect, 1.0));
        vec3 acc = bg;
        for (int k = 0; k < 8; k++) {
            float a = float(k) * 0.7853982 + 0.39;
            acc += background(buv + vec2(cos(a), sin(a)) * r);
        }
        bg = acc / 9.0;
    }
    float luma = dot(bg, vec3(0.299, 0.587, 0.114));
    bg = mix(vec3(luma), bg, uBgSat);
    bg *= uBgBright * (1.0 + uKickBg * uFxFlash * 0.55);
    bg += tint * shock * 0.12;
    } else if (uBlackBg > 1.5) {
        bg = deepBg(G, xc);
    }
    if (uMediaA.x > 0.001) {
        // Fill the frame (cover fit), then the creator's zoom and framing.
        float mh = max(1.0, aspect / max(uMediaA.y, 0.05));
        vec2 msz = vec2(mh * uMediaA.y, mh) * uMediaA.z * zoomFx;
        vec2 q = bp;
        if (uMediaA.w > 0.5) q.x = -q.x;
        vec2 slack = max(vec2(0.5) - vec2(aspect * 0.5, 0.5) / msz, vec2(0.0));
        vec2 muv = q / msz + 0.5 + uMediaB.xy * slack;
        vec3 m = mediaAt(muv);
        vec2 mso = chroma / msz;
        if (uFxSplit > 0.001 && uKickAge >= 0.0 && uKickAge < 0.35 && uKickBg > 0.01) {
            float amt = uKickBg * uFxSplit * 0.014 * exp(-uKickAge * 9.0);
            mso += (P / max(length(P), 0.05)) * amt;
        }
        if (dot(mso, mso) > 1e-10) {
            m.r = mediaAt(muv + mso).r;
            m.b = mediaAt(muv - mso).b;
        }
        if (dofFar > 0.002) {
            vec2 r = dofFar * 0.030 / msz;
            vec3 acc = m;
            for (int k = 0; k < 8; k++) {
                float a = float(k) * 0.7853982 + 0.39;
                acc += mediaAt(muv + vec2(cos(a), sin(a)) * r);
            }
            m = acc / 9.0;
        }
        m = (m - 0.5) * uMediaB.z + 0.5;
        float ml = dot(m, vec3(0.299, 0.587, 0.114));
        m = max(mix(vec3(ml), m, uMediaB.w), 0.0);
        m *= uMediaBright * (1.0 + uKickBg * uFxFlash * 0.55);
        m += tint * shock * 0.12;
        bg = mix(bg, m, uMediaA.x);
    }
    // 1.36.0: the colour change takes the picture (photo or media), not the effects on top.
    if (uTintWhere.x > 0.5) bg = tintColor(bg, uTint);
    if (uLeak > 0.001) {
        vec2 c1 = vec2(-aspect * 0.42 + 0.18 * sin(t * 0.13), 0.32 * cos(t * 0.11));
        vec2 c2 = vec2(aspect * 0.45 + 0.15 * cos(t * 0.09 + 1.0), -0.28 + 0.2 * sin(t * 0.12));
        float l1 = exp(-dot(G - c1, G - c1) * 3.2);
        float l2 = exp(-dot(G - c2, G - c2) * 4.0);
        bg += uLeak * (l1 * tint * 0.55 + l2 * vec3(1.0, 0.62, 0.32) * 0.30) * (0.8 + 0.4 * min(uKickBg, 1.0));
    }
    if (uDust > 0.001) {
        bg += tint * dust(G, t) * uDust * 0.75 * (1.0 + 0.6 * min(uKickBg, 1.0));
    }
    if (uBgFx.z > 0.001) bg += aurora(G, xT, xc) * uBgFx.z * (0.55 + 0.35 * uExtraDrive.z);
    if (uBgFx.x > 0.001) bg += xc * neonGrid(G, Gs, xT, xk) * uBgFx.x;
    if (uBgFx.y > 0.001) bg += xc * floaters(G, xT, uBgFx.w) * uBgFx.y * (0.8 + 0.5 * xk);
    if (uWarp.x + uWarp.y + uWarp.z > 0.001) {
        // From the cover's centre, or the Shorts card's.
        vec2 wo = uRingBox.z > 0.0 ? uRingBox.xy : vec2(uCoverX, uCoverY) + uCoverMotion.xy;
        if (uWarp.y > 0.001) bg += tunnel(G, Gs, wo, uWarp.w, uWarp2.x, xc) * uWarp.y;
        if (uWarp.x > 0.001) bg += hyperspace(G, Gs, wo, uWarp.w, uWarp2.x, uWarp2.y, xc) * uWarp.x;
        if (uWarp.z > 0.001) bg += lasers(G, 1.0 / max(uAspect.y, 1.0), uWarp2.x, uWarp2.y, xc) * uWarp.z;
    }
    if (uFxLayer < 0.5) {
        bg = screenColor(bg, tint, vUv, aspect, lineId, frameStep);
        if (uFxB.w > 0.001) {
            vec2 e = abs(G / vec2(aspect * 0.5, 0.5));
            bg *= smoothstep(1.0, 0.985, e.x) * smoothstep(1.0, 0.975, e.y);
        }
    }
    // Far from the focus plane the stage also falls into shadow: the cover comes forward.
    bg *= 1.0 - 0.28 * dofFar;
    vec2 vq = (vUv - 0.5) * 2.0;
    float vig = smoothstep(1.55, 0.30, length(vq * vec2(1.0, 0.92)));
    bg *= mix(1.0, vig * vig, uBgVignette);
    if (uBeatVig > 0.001) {
        // Closes in only while the beat is strong; uBeatVig rises and falls smoothly.
        float vb = smoothstep(1.25, 0.15, length(vq * vec2(1.0, 0.92)));
        bg *= mix(1.0, vb * vb, uBeatVig);
    }
"""

    private val FRAGMENT_TAIL = """
    float fwY = fwidth(Gs.y);
    if (uWave.x > 0.001) bg += waveLine(G, xc, xT, xk, fwY);

    // ---------- 2. stage around the square ----------
    float S = uCoverSize * uStageZoom.y * (1.0 + min(uKickCover, 1.4) * uCoverPulse * 0.07) * mix(0.94, 1.0, uShow);
    vec2 C = vec2(uCoverX, uCoverY) + uCoverMotion.xy;
    float rz = uCoverMotion.z;
    float rr = uCoverRadius * 0.12;
    vec2 local = coverLocal(Pc, C, S, rz);
    float d = sdCover(local, rr);
    float dScreen = d * S;
    // The floor sits under the artwork: a cassette ends at 0.32, not 0.5.
    float floorY = C.y - (uVinyl.x > 2.5 ? 0.32 : 0.5) * S;
    vec3 col = bg;

    if (uEcho > 0.001 && uEchoGate > 0.0 && uKickAge >= 0.0 && uKickAge < 0.9) {
        float life = 1.0 - uKickAge / 0.9;
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float grow = 1.0 + uKickAge * 0.55 + fi * 0.075;
            float de = sdCover(local / grow, rr) * S * grow;
            float xe = de * 160.0;
            float line = exp(-xe * xe);
            col += tint * line * life * life * (1.0 - fi * 0.3) * uEcho * uEchoGate * 0.55;
        }
    }
    if (uCoverShadow > 0.001) {
        vec2 sl = coverLocal(Pc + vec2(0.0, 0.028), C, S, rz);
        float sd = sdCover(sl, rr) * S;
        float shadow = 1.0 - smoothstep(-0.02, 0.085, sd);
        col *= 1.0 - shadow * uCoverShadow * 0.8 * (1.0 - uShatter);
    }
    if (uCoverGlow > 0.001) {
        float halo = exp(-max(dScreen, 0.0) * 13.0) * step(0.0, dScreen);
        col += tint * halo * uCoverGlow * (0.30 + 0.45 * min(uKickCover, 1.4)) * (1.0 - uShatter);
    }
    // 1.47.0: with the Shorts card on, the ring runs round the card's box instead of the
    // square (rLocal: -0.5..0.5 across the box, rS: its mean side, rDS: distance outside).
    bool cardRing = uRingBox.z > 0.0;
    vec2 rLocal = local;
    float rS = S;
    float rDS = dScreen;
    if (cardRing) {
        vec2 rp = Pc - uRingBox.xy;
        rLocal = rp / (2.0 * uRingBox.zw);
        rS = uRingBox.z + uRingBox.w;
        rDS = sdRect(rp, uRingBox.zw, uRingBoxR);
    }
    float ringO = rDS - (0.004 + 0.045 * uRing.z);
    float kickR = min(uKickCover, 1.4);
    vec3 rc = uRingColor.w > 0.5 ? tint * 1.15 : uRingColor.rgb;
    // Only the band around the square pays for the ring (the glow halo fades by ~0.15).
    // Spikes and LED reach further on a strong kick: their band is wider.
    float ringReach = uRing.x > 4.5 && uRing.x < 6.5 ? 0.24 * uRing.y + 0.03 : max(0.17 * uRing.y + 0.02, 0.15);
    // 1.34.0: sparks and the pulsing frame travel further out.
    if (uRing.x > 11.5 && uRing.x < 12.5 || uRing.x > 13.5 && uRing.x < 14.5) ringReach = 0.32 * uRing.y + 0.04;
    bool edgeStyle = (uRing.x > 0.5 && uRing.x < 7.5) || uRing.x > 10.5;
    // Block 81 infinito (default): the border visualizer runs as two
    // straight horizontal bands, top and bottom, edge to edge of the
    // full frame — it never closes at the sides when the structure
    // shrinks or moves. Distance is to the two lines only.
    // Block 82: the along-line parameter must be CONTINUOUS in x.
    // Reusing the box perimeter parameter here (per = fract(...))
    // jumped at the centre of the top line (per 0.875 -> 0, so the
    // spectrum value sm jumped 0.75 -> 1) and at every tile seam
    // (the double-wave phase sin(per * ...) restarted), which cut
    // both infinite lines into offset segments (founder print
    // 13:17). Instead infU grows without wrapping (1 per old box
    // width): sm is a continuous triangle of it (1 at the centre,
    // 0.75 at the seams, same value on both sides of a seam) and
    // per is infU itself, so level, phase and hue never jump —
    // the lines stay one unbroken stroke at any size/position/time.
    // Circular keeps the closed ring and its perimeter parameter.
    bool infMode = uBorderMode < 0.5 && edgeStyle;
    float infU = 0.0;
    float infSide = 0.0;
    if (infMode) {
        vec2 bc = cardRing ? uRingBox.xy : C;
        vec2 bh2 = cardRing ? uRingBox.zw : vec2(0.5 * S);
        ringO = abs(Pc.y - bc.y) - bh2.y - (0.004 + 0.045 * uRing.z);
        infU = (Pc.x - bc.x) / max(2.0 * bh2.x, 1e-4);
        infSide = Pc.y >= bc.y ? 0.0 : 0.5;
        rLocal = vec2(0.0, (Pc.y >= bc.y ? 0.5 : -0.5));
    }
    // Line widths in frame units, never thinner than about a pixel (preview = MP4).
    float px1 = fwY * 0.8;
    if (edgeStyle && uRing.y > 0.001 && ringO > -0.012 && ringO < ringReach) {
        // Audio ring: the spectrum mirrored around the square, bass at the bottom.
        // The square's border point along the ray from its centre gives an even
        // perimeter parameter on the straight sides.
        vec2 e = rLocal / max(max(abs(rLocal.x), abs(rLocal.y)), 1e-4);
        float per = abs(e.y) >= abs(e.x) ? (e.y > 0.0 ? e.x * 0.125 : 0.5 - e.x * 0.125)
                                         : (e.x > 0.0 ? 0.25 - e.y * 0.125 : 0.75 + e.y * 0.125);
        per = fract(per);
        float sm = 1.0 - 2.0 * min(per, 1.0 - per);
        if (infMode) {
            // Continuous along-line parameter (block 82, see above):
            // no fract() wrap, so no cut at the centre or the seams.
            float absMx = abs(2.0 * fract(infU + 0.5) - 1.0);
            sm = 1.0 - 0.25 * absMx;
            per = infU * 0.25 + infSide;
        }
        float o = ringO;
        float kick = kickR;
        float nb = 36.0;
        float ring = 0.0;
        float th = uRing2.x;
        vec3 rcol = uRingColor.w > 1.5 ? ringHue(per + uTime * 0.04) * 1.1 : rc;
        if (uRing.x > 10.5) {
            float cellW = 2.0 * rS / nb;
            if (uRing.x < 11.5) {
                // Neon bars: a rounded core, a soft halo and a cap of light.
                float bi = min(floor(sm * nb), nb - 1.0);
                float lv = ringBand(bi, nb);
                float cx = fract(sm * nb) - 0.5;
                float h = (0.006 + lv * 0.12 * (1.0 + kick * 0.35)) * uRing.y;
                float hw = 0.08 + 0.12 * th;
                float dx = max(abs(cx) - hw, 0.0) * cellW;
                float dy = o < 0.0 ? -o : max(o - h, 0.0);
                float dd = length(vec2(dx, dy));
                float core = smoothstep(max(px1, 0.0015), 0.0, dd);
                ring = core * (0.55 + 0.45 * clamp(o / max(h, 1e-4), 0.0, 1.0));
                ring += exp(-dd * 95.0) * (0.25 + 0.55 * lv);
                float xc2 = (o - h) / 0.0030;
                ring += exp(-xc2 * xc2) * step(abs(cx), hw + 0.06) * 0.6;
                float xb = o / max(px1, 0.0012);
                ring += exp(-xb * xb) * 0.22;
            } else if (uRing.x < 12.5) {
                // Sparks: three per band running outwards, faster and further where it is loud.
                float nbs = 48.0;
                float bi = min(floor(sm * nbs), nbs - 1.0);
                float lv = ringBand(bi, nbs);
                float cw = 2.0 * rS / nbs;
                float bx = fract(sm * nbs) - 0.5;
                for (int k = 0; k < 3; k++) {
                    float fk = float(k);
                    float s1 = hash12(vec2(bi, fk * 7.31 + 1.7));
                    float s2 = hash12(vec2(fk * 3.17 + 2.3, bi));
                    // Fixed speed per spark: a level-driven speed would jump the phase (time x delta).
                    float p = fract(uTime * (0.35 + 0.55 * s1) + s2);
                    float far = ((0.03 + 0.26 * lv) * (1.0 + kick * 0.25)) * uRing.y + 0.015;
                    float sz = 0.0040 + 0.0070 * lv * (0.6 + th);
                    float dd = length(vec2((bx - (s1 - 0.5) * 0.6) * cw, o - p * far));
                    ring += smoothstep(sz, sz * 0.2, dd) * (1.0 - p) * (0.6 + 1.2 * lv);
                    ring += exp(-dd * 260.0) * (1.0 - p) * 0.25;
                }
                // Fade before the band limit so a loud kick never clips a spark.
                ring *= smoothstep(ringReach, ringReach - 0.05, o);
                float xb = o / max(px1, 0.0012);
                ring += exp(-xb * xb) * 0.18;
            } else if (uRing.x < 13.5) {
                // Ribbon of light: a filled wave, brightest at its edge, like an aurora.
                float lv = ringLevel(sm, nb);
                float h = (0.006 + lv * 0.11 * (1.0 + kick * 0.3)) * uRing.y;
                float fe = max(px1, 0.002);
                float fill = smoothstep(-0.0008, 0.0, o) * smoothstep(h, h - fe, o);
                ring = fill * (0.10 + 0.40 * clamp(o / max(h, 1e-4), 0.0, 1.0));
                float xe = (o - h) / max(0.0012 + 0.0020 * th, px1);
                ring += exp(-xe * xe) * 0.95;
                ring += exp(-max(o - h, 0.0) * 55.0) * step(h, o) * 0.30 * (0.4 + lv);
            } else if (uRing.x < 14.5) {
                // Pulsing frame: square outlines leaving the cover without pause.
                float spacing = 0.035 + 0.030 * (1.0 - th);
                // Fixed speed: the bass drives brightness only, never the phase.
                float ph = fract(o / spacing - uTime * 0.55);
                float dl = min(ph, 1.0 - ph) * spacing;
                float line = smoothstep(max(px1, 0.0012) * 1.6, 0.0, dl);
                float fade = exp(-max(o, 0.0) * 5.0 / max(uRing.y, 0.15));
                ring = line * fade * (0.30 + 0.60 * uRing.w + 0.45 * kick) * (0.6 + 0.8 * ringLevel(sm, nb));
                ring *= step(0.0, o) * smoothstep(ringReach, ringReach - 0.04, o);
            } else {
                // Oscilloscope: a fine line swinging up and down band by band, with an echo.
                float nbo = 40.0;
                float fx = sm * nbo;
                float i0 = min(floor(fx), nbo - 1.0);
                float i1 = min(i0 + 1.0, nbo - 1.0);
                float s0 = mod(i0, 2.0) < 0.5 ? 1.0 : -1.0;
                float fr = fract(fx);
                float e = fr * fr * (3.0 - 2.0 * fr);
                float a0 = ringBand(i0, nbo) * s0;
                float a1 = -ringBand(i1, nbo) * s0;
                float wv = mix(a0, a1, e);
                float amp = 0.040 * (1.0 + kick * 0.3) * uRing.y;
                // Slope of the line along the edge, so steep parts keep the same width.
                float slope = (a1 - a0) * 6.0 * fr * (1.0 - fr) * amp * nbo / max(cellW * nb, 1e-3);
                float base = 0.030 * uRing.y + 0.006;
                float w = max(0.0010 + 0.0020 * th, px1) * sqrt(1.0 + slope * slope);
                float x1 = (o - (base + wv * amp)) / w;
                float x2 = (o - (base - wv * amp * 0.5)) / w;
                ring = exp(-x1 * x1) * 1.1 + 0.30 * exp(-x2 * x2);
                ring += exp(-abs(o - (base + wv * amp)) * 120.0) * 0.18;
            }
        } else if (uRing.x < 1.5 || (uRing.x > 3.5 && uRing.x < 4.5)) {
            float bi = min(floor(sm * nb), nb - 1.0);
            float lv = textureLod(uSpec, vec2(0.03 + (bi + 0.5) / nb * 0.62, 0.5), 0.0).r;
            float bx = fract(sm * nb);
            float h = (0.006 + lv * 0.11 * (1.0 + kick * 0.3)) * uRing.y;
            if (uRing.x < 1.5) {
                // At the default thickness (0.5) exactly the pre-1.21 bars.
                float hw = clamp(0.18 + 0.30 * (0.5 - th), 0.04, 0.45);
                float bar = smoothstep(0.0, hw, bx) * smoothstep(1.0, 1.0 - hw, bx);
                ring = bar * smoothstep(-0.0012, 0.0, o) * smoothstep(h, h - 0.0025, o);
                ring *= 0.55 + 0.45 * smoothstep(0.0, h, o + 0.002);
            } else {
                // Rays spread outwards: the spacing between bands grows with the distance.
                float bw = 4.0 * (rS + 2.0 * max(h, 0.0)) / (2.0 * nb);
                float r = bw * (0.18 + 0.24 * th) * (0.7 + 0.6 * lv);
                float dd = length(vec2((bx - 0.5) * bw, o - h));
                ring = smoothstep(r, r * 0.55, dd);
            }
        } else if (uRing.x < 2.5) {
            // Wave: the levels of neighbouring bands blended into one line.
            float lv = ringLevel(sm, nb);
            float h = (0.004 + lv * 0.085 * (1.0 + kick * 0.3)) * uRing.y;
            float wl = max(0.0010 + 0.0024 * th, px1);  // 0.0022 at the default, as before
            float x = (o - h) / wl;
            ring = exp(-x * x) + 0.18 * step(0.0, o) * step(o, h);
        } else if (uRing.x < 3.5) {
            // Glow: an outline that swells with the bass and flares on the kick.
            float w = 0.0025 + 0.010 * uRing.w * uRing.y + 0.006 * kick * uRing.y;
            float x = o / w;
            ring = exp(-x * x) * (0.55 + 0.45 * uRing.w) + exp(-max(o, 0.0) * 30.0) * step(0.0, o) * 0.25 * kick;
            ring *= min(uRing.y * 1.6, 1.0);
        } else if (uRing.x < 5.5) {
            // Spikes (1.21.0): thin needles that narrow to a point, a hot tip on each.
            float nbs = 48.0;
            float bi = min(floor(sm * nbs), nbs - 1.0);
            float lv = textureLod(uSpec, vec2(0.03 + (bi + 0.5) / nbs * 0.62, 0.5), 0.0).r;
            float bx = fract(sm * nbs) - 0.5;
            float h = (0.008 + lv * 0.15 * (1.0 + kick * 0.35)) * uRing.y;
            float k = clamp(o / max(h, 1e-4), 0.0, 1.0);
            float hw = (1.0 - k) * (0.16 + 0.26 * th);
            ring = step(0.0, o) * step(o, h) * smoothstep(hw, hw - 0.07, abs(bx));
            float xt = (o - h) / 0.004;
            ring += exp(-xt * xt) * smoothstep(0.25, 0.0, abs(bx)) * 0.6;
        } else if (uRing.x < 6.5) {
            // LED meter (1.21.0): each band is a stack of lit blocks, hotter at the top.
            float nbl = 28.0;
            float bi = min(floor(sm * nbl), nbl - 1.0);
            float lv = textureLod(uSpec, vec2(0.03 + (bi + 0.5) / nbl * 0.62, 0.5), 0.0).r;
            float bx = fract(sm * nbl);
            float hw = 0.12 + 0.22 * (1.0 - th);
            float bar = smoothstep(0.0, 0.04, bx - hw) * smoothstep(0.0, 0.04, 1.0 - hw - bx);
            float seg = 0.011;
            float hmax = 0.15 * uRing.y;
            float h = (0.004 + lv * 0.15 * (1.0 + kick * 0.3)) * uRing.y;
            float cell = fract(o / seg);
            float ce = max(0.08, fwY / seg);
            float lit = step(0.0, o) * step(o, h) * smoothstep(0.0, ce, cell) * smoothstep(0.72, 0.72 - ce, cell);
            ring = bar * lit * (0.7 + 0.9 * clamp(o / max(hmax, 1e-4), 0.0, 1.0));
        } else {
            // Double wave (1.21.0): two lines in counter-phase with a soft ribbon between.
            float lv = ringLevel(sm, nb);
            float h1 = (0.006 + lv * 0.10 * (1.0 + kick * 0.3)) * uRing.y;
            float h2 = h1 * 0.55 + 0.006 * sin(per * 6.2831853 * 6.0 + uTime * 2.2) * uRing.y;
            float w = max(0.0014 + 0.0026 * th, px1);
            float x1 = (o - h1) / w;
            float x2 = (o - h2) / w;
            ring = exp(-x1 * x1) + 0.75 * exp(-x2 * x2);
            float fe = max(0.001, fwY);
            ring += 0.20 * smoothstep(min(h1, h2) - fe, min(h1, h2), o) * smoothstep(max(h1, h2), max(h1, h2) - fe, o);
        }
        col += rcol * ring;
    }
    if (uRing.x > 7.5 && uRing.x < 10.5 && uRing.y > 0.001) {
        // Circular visualizers (1.21.0): around a circle that encloses the square.
        // The square's own frame (rotation and 3D tilt), so the circle leans with it.
        vec2 pr = cardRing ? Pc - uRingBox.xy : coverLocal(Pc, C, S, rz) * S;
        float r = length(pr);
        // A round record has no corners to clear: the ring hugs its edge.
        float cornerR = (uVinyl.x > 0.5 && uVinyl.x < 2.5) ? 1.0 : (uVinyl.x > 2.5 ? 0.15 : uCoverRadius);
        float R0 = S * (0.5 + 0.21 * (1.0 - cornerR)) + 0.012 + 0.06 * uRing.z;
        // A cassette is a wide box: the ring follows its outline instead of a circle.
        // Round the Shorts card: the ring follows its rounded box, like the cassette.
        float o = cardRing ? rDS - (0.012 + 0.06 * uRing.z)
                : uVinyl.x > 2.5 ? d * S - (0.02 * S + 0.012 + 0.06 * uRing.z) : r - R0;
        float reach = uRing.x > 9.5 ? 0.45 * uRing.y + 0.08 : 0.22 * uRing.y + 0.05;
        if (o > -0.02 && o < reach && r > 1e-4) {
            float a = fract(atan(pr.y, pr.x) / 6.2831853 + 0.25);
            float m = 1.0 - 2.0 * min(a, 1.0 - a);  // 1 at the bottom .. 0 at the top (bass = 1 - m low)
            float th = uRing2.x;
            float ring = 0.0;
            if (uRing.x < 8.5) {
                // Circle of bars, mirrored left and right, with a thin base circle.
                float nbc = 96.0;
                float ac = fract(a + uRing2.y);
                float idx = floor(ac * nbc);
                float mc = 1.0 - 2.0 * min((idx + 0.5) / nbc, 1.0 - (idx + 0.5) / nbc);
                float lv = ringLevel(1.0 - mc, 36.0);
                float bx = fract(ac * nbc);
                float hw = 0.15 + 0.30 * (1.0 - th);
                float be = max(0.06, fwY / (6.2831853 * r / nbc));
                float bar = smoothstep(0.0, be, bx - hw) * smoothstep(0.0, be, 1.0 - hw - bx);
                float h = (0.006 + lv * 0.16 * (1.0 + kickR * 0.3)) * uRing.y;
                ring = bar * smoothstep(-0.0015, 0.0, o) * smoothstep(h, h - max(0.002, fwY), o);
                float wb = max(0.0015, px1);
                float xb = (o + 0.004) / wb;
                ring += exp(-xb * xb) * 0.45 * (0.0015 / wb);
            } else if (uRing.x < 9.5) {
                // Orbit: two rings of dots turning in opposite ways, sized by their band.
                for (int i = 0; i < 2; i++) {
                    float fi = float(i);
                    float N = fi < 0.5 ? 40.0 : 24.0;
                    // Whole multiples of the phase: no jump when the turn count wraps.
                    float spin = fi < 0.5 ? uRing2.y : -uRing2.y * 2.0;
                    float a2 = fract(a - spin);
                    float cell = floor(a2 * N);
                    float mc = 1.0 - 2.0 * min((cell + 0.5) / N, 1.0 - (cell + 0.5) / N);
                    float lv = ringLevel(1.0 - mc, 36.0);
                    float Rd = R0 + (0.012 + fi * 0.05 + lv * 0.08 * (1.0 + kickR * 0.3)) * uRing.y;
                    float da = (fract(a2 * N) - 0.5) / N * 6.2831853 * r;
                    float sz = (0.0045 + 0.014 * lv * (0.5 + th)) * (1.0 - 0.3 * fi);
                    float d = length(vec2(da, o - (Rd - R0)));
                    ring += smoothstep(sz, sz * 0.35, d) + exp(-d * 90.0) * 0.25 * lv;
                }
            } else {
                // Sound waves: circles leaving the cover, bent by the spectrum,
                // with a bright front running out on each kick.
                float lv = ringLevel(1.0 - m, 36.0);
                float rb = o - lv * 0.025 * uRing.y;
                float spacing = 0.040 + 0.030 * (1.0 - th);
                float ph = fract(rb / spacing - uRing2.y * 6.0);
                float lineW = 0.10 + 0.08 * th;
                float line = smoothstep(lineW, 0.0, ph) + smoothstep(1.0 - lineW * 0.5, 1.0, ph);
                float fade = exp(-max(o, 0.0) * 6.0 / max(uRing.y, 0.15));
                ring = line * fade * (0.35 + 0.65 * uRing.w) * step(0.0, o);
                if (uKickAge >= 0.0 && uKickAge < 1.0) {
                    // The kick front runs out to the edge of the band, never past it.
                    float xf = (o - uKickAge * (reach - 0.03)) / 0.006;
                    ring += exp(-xf * xf) * (1.0 - uKickAge) * kickR * 0.9;
                }
                ring *= smoothstep(reach, reach - 0.04, o);
            }
            vec3 rcol = uRingColor.w > 1.5 ? ringHue(a + uTime * 0.04) * 1.1 : rc;
            col += rcol * ring * min(uRing.y * 1.6, 1.0);
        }
    }
    if (uOutline.x > 0.001 && uHideCover < 0.5 && uShatter < 0.5 && dScreen > -0.01) {
        col += xc * liquidOutline(local, dScreen, S, Pc, C);
    }
    if (uSpectrum > 0.001) {
        float ax = abs(Pc.x - C.x);
        float inner = 0.5 * S + 0.014;
        float W = min(S * 1.45, aspect * 0.5 - 0.02);
        // No room beside the square (tall frames): no spectrum, never slivers.
        if (W - inner > 0.07 && ax > inner && ax < W) {
            float s = (ax - inner) / (W - inner);
            float nb = 36.0;
            float bi = floor(s * nb);
            float level = texture(uSpec, vec2(0.04 + (bi + 0.5) / nb * 0.6, 0.5)).r;
            float bx = fract(s * nb);
            float barMask = smoothstep(0.0, 0.14, bx) * smoothstep(1.0, 0.86, bx);
            float h = (0.005 + level * 0.12 * (1.0 + min(uKickCover, 1.4) * 0.25)) * uSpectrum;
            float y = Pc.y - floorY;
            float up = smoothstep(h, h - 0.0025, y) * smoothstep(-0.0015, 0.0, y);
            float dn = smoothstep(-h * 0.55, -h * 0.55 + 0.0025, y) * smoothstep(0.0015, 0.0, y);
            float fade = 1.0 - s * 0.45;
            col += tint * 1.15 * barMask * fade * (up + dn * (0.12 + 0.3 * uReflect));
        }
    }
    // Derivatives are taken in uniform control flow (outside the per-pixel ifs).
    vec2 lm = coverLocal(vec2(Pc.x, 2.0 * floorY - Pc.y), C, S, rz);
    float dm = sdCover(lm, rr);
    vec2 lms = coverLocal(vec2(Ps.x, 2.0 * floorY - Ps.y), C, S, rz);
    float fwm = max(fwidth(sdCover(lms, rr)), 1e-5);
    vec2 artUv = coverUv(clamp(local + 0.5, 0.0, 1.0));
    vec2 localS = coverLocal(Ps, C, S, rz);
    vec2 artUvS = coverUv(clamp(localS + 0.5, 0.0, 1.0));
    vec2 artDx = dFdx(artUvS) * mosaicPx;
    vec2 artDy = dFdy(artUvS) * mosaicPx;
    float fwS = fwidth(sdCover(localS, rr));
    // Vinyl label (1.25.0): the cover turning with the record, gradients taken here
    // in uniform control flow.
    vec2 labUv = artUv;
    vec2 labDx = artDx;
    vec2 labDy = artDy;
    float fwR = 0.0;
    if (uVinyl.x > 0.5 && uVinyl.x < 2.5) {
        float lr = max(uVinyl.z, 0.05);
        labUv = coverUv(clamp(rot(local, -uVinyl.y) / lr + 0.5, 0.0, 1.0));
        vec2 labS = coverUv(clamp(rot(localS, -uVinyl.y) / lr + 0.5, 0.0, 1.0));
        labDx = dFdx(labS) * mosaicPx;
        labDy = dFdy(labS) * mosaicPx;
        fwR = fwidth(length(localS) * 2.0);
    } else if (uVinyl.x > 2.5) {
        // Cassette sticker: the cover's middle band, unscaled across the width.
        labUv = coverUv(clamp(vec2(local.x, local.y - 0.105) / 0.86 + 0.5, 0.0, 1.0));
        vec2 labS = coverUv(clamp(vec2(localS.x, localS.y - 0.105) / 0.86 + 0.5, 0.0, 1.0));
        labDx = dFdx(labS) * mosaicPx;
        labDy = dFdy(labS) * mosaicPx;
    }
    if (uReflect > 0.001 && Pc.y < floorY) {
        float depth = floorY - Pc.y;
        col *= mix(1.0, 0.80, uReflect * smoothstep(0.0, 0.05, depth));
        if (dm < 0.02) {
            float edge = clamp(0.5 - dm / fwm, 0.0, 1.0);
            vec3 mirrored;
            if (uVinyl.x > 2.5) {
                // Cassette: dark body with the sticker.
                vec3 lab = textureLod(uCover, coverUv(clamp(vec2(lm.x, lm.y - 0.105) / 0.86 + 0.5, 0.0, 1.0)),
                    1.2 + depth * 14.0).rgb;
                float st = step(abs(lm.x), 0.43) * step(abs(lm.y - 0.105), 0.165);
                mirrored = mix(vec3(0.08), lab, st);
            } else if (uVinyl.x > 0.5) {
                // Mirror the record, not the square art: dark disc with the turning label.
                float lr = max(uVinyl.z, 0.05);
                vec3 lab = textureLod(uCover, coverUv(clamp(rot(lm, -uVinyl.y) / lr + 0.5, 0.0, 1.0)),
                    1.2 + depth * 14.0).rgb;
                float rl = length(lm) * 2.0;
                mirrored = mix(vec3(0.03, 0.03, 0.036), lab, 1.0 - smoothstep(lr - 0.02, lr + 0.02, rl));
            } else {
                mirrored = textureLod(uCover, coverUv(clamp(lm + 0.5, 0.0, 1.0)), 1.2 + depth * 14.0).rgb;
            }
            float k = uReflect * 0.70 * exp(-depth * 4.5) * edge * (1.0 - uShatter);
            if (uTintWhere.y > 0.5) mirrored = tintColor(mirrored, uTint);
            col = mix(col, mirrored * 0.85, k);
        }
        col += tint * uReflect * 0.06 * exp(-depth * 90.0) * smoothstep(aspect * 0.55, 0.0, abs(Pc.x - C.x));
    }

    // ---------- 3. the square ----------
    float fw = max(fwS, 1e-5);
    float inside = clamp(0.5 - d / fw, 0.0, 1.0) * (1.0 - uHideCover) * (1.0 - uShatter);
    if (inside > 0.0) {
        vec3 art;
        if (uVinyl.x > 2.5) art = cassette(local, labUv, labDx, labDy, fw, tint, min(uKickCover, 1.4), uVinyl.y, uVinyl.w);
        else if (uVinyl.x > 1.5) art = cdDisc(local, labUv, labDx, labDy, fwR, tint, min(uKickCover, 1.4));
        else if (uVinyl.x > 0.5) art = vinylDisc(local, labUv, labDx, labDy, fwR, tint, min(uKickCover, 1.4));
        else art = textureGrad(uCover, artUv, artDx, artDy).rgb;
        if (uVinyl.x < 0.5 && uFxLayer > 0.5 && dot(chroma, chroma) > 1e-10) {
            vec2 oL = rot(chroma, -rz) / S;
            art.r = textureGrad(uCover, coverUv(clamp(local + 0.5 + oL, 0.0, 1.0)), artDx, artDy).r;
            art.b = textureGrad(uCover, coverUv(clamp(local + 0.5 - oL, 0.0, 1.0)), artDx, artDy).b;
        }
        art *= 1.0 + min(uKickCover, 1.4) * 0.05;
        if (uSheen > 0.001) {
            float diag = local.x * 0.8 + local.y;
            // 1.36.0: one band, always moving forward; the kick only speeds it up (CPU phase).
            float pos = mix(-1.5, 1.5, uSheenPos);
            float xs = (diag - pos) * 6.0;
            float band = exp(-xs * xs);
            art += vec3(1.0) * band * 0.30 * uSheen;
        }
        if (abs(uTilt.x) + abs(uTilt.y) > 1e-4) {
            // A soft key light across the tilted glass.
            art *= 0.92 + 0.16 * smoothstep(0.6, -0.6, local.x * sign(uTilt.x) - local.y * 0.3);
        }
        // The border keeps the colour the creator chose.
        if (uTintWhere.y > 0.5) art = tintColor(art, uTint);
        if (uCoverBorder > 0.001) {
            float bw = uCoverBorder * 0.03;
            float ring = clamp(0.5 + (d + bw) / fw, 0.0, 1.0);
            art = mix(art, uBorderColor, ring);
        }
        col = mix(col, art, inside);
    }

    // ---------- 3b. screen effects over the background and the square ----------
    if (uFxLayer > 0.5) {
        col = screenColor(col, tint, vUv, aspect, lineId, frameStep);
        if (uFxB.w > 0.001) {
            vec2 e = abs(G / vec2(aspect * 0.5, 0.5));
            col *= smoothstep(1.0, 0.985, e.x) * smoothstep(1.0, 0.975, e.y);
        }
    }

    // Section transitions: under the texts, so the name stays readable.
    col = mix(col, vec3(1.0), clamp(uTransition.x, 0.0, 1.0) * 0.85);
    col *= 1.0 - clamp(uTransition.y, 0.0, 1.0) * 0.92;

    // ---------- 3c. anamorphic streak (1.35.0), under the texts ----------
    if (uCine.x > 0.001) {
        // Anamorphic streak: a long horizontal line of light through the square, on the kick.
        // Its own kick (not the cover pulse), so it reacts whatever the beat settings are.
        float k = uCine.x * (0.08 + 0.92 * min(uCine.y, 1.2)) * uShow * (1.0 - uHideCover);
        float dy = abs(P.y - C.y);
        float dx = abs(P.x - C.x);
        float along = exp(-dx * 0.8 / max(S, 0.15));
        float core = exp(-dy * 700.0) * 1.3 + exp(-dy * 90.0) * 0.45 + exp(-dy * 22.0) * 0.12;
        col += vec3(0.50, 0.72, 1.0) * core * along * k;
    }
    // ---------- 4. intro/outro, progress line and texts ----------
    col *= uShow;
    // Only the bottom strip can hold the bar, its glow and the spectrum bars.
    if (uProgress >= 0.0 && P.y < -0.5 + 0.10) {
        float px = 1.0 / max(uAspect.y, 1.0);
        float x0 = -aspect * 0.5 + 0.045;
        float x1 = -x0;
        float ly = -0.5 + 0.03;
        float th = max(0.0018, 1.2 * px);
        float prog = clamp(uProgress, 0.0, 1.0);
        float xp = mix(x0, x1, prog);
        float u = clamp((P.x - x0) / max(x1 - x0, 1e-4), 0.0, 1.0);
        float inX = smoothstep(x0 - px, x0, P.x) * smoothstep(x1 + px, x1, P.x);
        float filled = smoothstep(xp + px, xp - px, P.x);
        float kick = clamp(uBarKick, 0.0, 1.4);
        float st = uProgressStyle;
        if (st < 0.5) {
            // Line: thin track, the played part brighter, a dot at the head.
            float lineMask = smoothstep(th + px, th, abs(P.y - ly)) * inX;
            vec3 lc = mix(vec3(0.85), tint, 0.35 * filled);
            col = mix(col, lc, lineMask * uShow * mix(0.22, 0.85, filled));
            float head = smoothstep(th * 2.4 + px, th * 2.4, length(P - vec2(xp, ly)));
            col = mix(col, vec3(1.0), head * uShow * 0.9);
        } else if (st < 1.5) {
            // Wave: the played part ripples (taller on the kick), the rest stays flat.
            float amp = (0.004 + 0.007 * kick) * filled * smoothstep(0.0, 0.03, xp - P.x + 0.03);
            float ph = (P.x - x0) * 95.0 - uTime * 6.0;
            float y = ly + amp * sin(ph);
            float slope = amp * 95.0 * cos(ph);
            float w = th * 1.3;
            // Distance across the curve, not straight down, so the slopes keep their width.
            float m = smoothstep(w + px * 1.5, w, abs(P.y - y) / sqrt(1.0 + slope * slope)) * inX;
            vec3 lc = mix(vec3(0.80), mix(vec3(1.0), tint, 0.45), filled);
            col = mix(col, lc, m * uShow * mix(0.25, 0.95, filled));
            float head = smoothstep(th * 2.6 + px, th * 2.6, length(P - vec2(xp, ly)));
            col = mix(col, vec3(1.0), head * uShow * 0.9);
        } else if (st < 2.5) {
            // Neon: a thick core with a glow that breathes with the beat.
            float w = th * 2.2;
            float dy = abs(P.y - ly);
            float core = smoothstep(w + px, w, dy) * inX;
            vec3 neon = mix(tint, vec3(1.0), 0.25);
            col = mix(col, vec3(0.08), core * uShow * 0.55 * (1.0 - filled));
            col = mix(col, mix(neon, vec3(1.0), 0.55), core * uShow * filled);
            float glow = exp(-dy / (0.006 + 0.006 * kick)) * filled * inX;
            col += neon * glow * uShow * (0.35 + 0.45 * kick);
            float head = exp(-length(P - vec2(xp, ly)) / (0.008 + 0.006 * kick));
            col += neon * head * uShow * 0.9;
        } else if (st < 3.5) {
            // Blocks: 48 cells light up one by one; the current one blinks on the beat.
            float n = 48.0;
            float cell = u * n;
            float k = floor(cell);
            float fr = cell - k;
            float gapW = 0.18;
            float w = th * 2.6;
            float inCell = smoothstep(0.0, 0.06, fr - gapW * 0.5) * smoothstep(0.0, 0.06, 1.0 - gapW * 0.5 - fr);
            float m = smoothstep(w + px, w, abs(P.y - ly)) * inX * inCell;
            float done = step(k + 1.0, prog * n);
            float cur = step(k, prog * n) * (1.0 - done);
            vec3 on = mix(vec3(1.0), tint, 0.55);
            float a = mix(0.20, 0.95, done) + cur * (0.45 + 0.5 * kick);
            col = mix(col, mix(vec3(0.85), on, max(done, cur)), m * uShow * clamp(a, 0.0, 1.0));
        } else {
            // Spectrum: thin bars standing on the line, full where the song has played.
            float nb = 96.0;
            float bi = floor(u * nb);
            float fr = u * nb - bi;
            float lv = textureLod(uSpec, vec2(0.03 + (bi + 0.5) / nb * 0.62, 0.5), 0.0).r;
            float hgt = th + (0.004 + 0.030 * lv) * mix(0.35, 1.0, filled);
            float inBar = smoothstep(0.0, 0.1, fr - 0.15) * smoothstep(0.0, 0.1, 0.85 - fr);
            float m = smoothstep(ly + hgt + px, ly + hgt, P.y) * smoothstep(ly - th - px, ly - th, P.y) * inX * inBar;
            vec3 lc = mix(vec3(0.75), mix(vec3(1.0), tint, 0.5), filled);
            col = mix(col, lc, m * uShow * mix(0.25, 0.92, filled));
            float base = smoothstep(th + px, th, abs(P.y - ly)) * inX;
            col = mix(col, lc, base * uShow * mix(0.18, 0.7, filled));
        }
    }
    if (uSongReveal >= 0.0) {
        // Broadcast reveal: the accent line grows first, then the text rises from
        // below while a soft wipe opens from the aligned side; out is the reverse.
        float rv = clamp(uSongReveal, 0.0, 1.0);
        float lineK = smoothstep(0.0, 0.45, rv);
        float textK = smoothstep(0.25, 1.0, rv);
        float ease = 1.0 - (1.0 - textK) * (1.0 - textK);
        vec2 size = uSongRect.zw - uSongRect.xy;
        vec4 r = uSongRect + vec4(0.0, -1.0, 0.0, -1.0) * size.y * 0.30 * (1.0 - ease);
        float gap = size.y * 0.10;
        float bx = uSongLeft > 0.5 ? r.x + gap * 0.6 : r.z - gap * 0.6;
        float bw = max(size.y * 0.025, 1.5 / max(uAspect.y, 1.0));
        float bh = size.y * 0.62 * lineK;
        float by = uSongRect.y + size.y * 0.5;
        float bar = smoothstep(bw, bw * 0.4, abs(P.x - bx)) * step(abs(P.y - by), bh * 0.5);
        col = mix(col, mix(vec3(1.0), tint, 0.65), bar * uSongAlpha);
        vec2 uv = (P - r.xy) / max(size, vec2(1e-4));
        float along = uSongLeft > 0.5 ? uv.x : 1.0 - uv.x;
        float wipe = smoothstep(ease * 1.25, ease * 1.25 - 0.25, along);
        // Leave room for the line inside the same rect: scale the text down a touch
        // (aspect kept, centred vertically) instead of pushing it past the margin.
        float room = gap * 1.6;
        float k = max(size.x - room, 1e-4) / max(size.x, 1e-4);
        float cy = (r.y + r.w) * 0.5;
        float hh = size.y * k * 0.5;
        vec4 tr = uSongLeft > 0.5 ? vec4(r.x + room, cy - hh, r.z, cy + hh)
                                  : vec4(r.x, cy - hh, r.z - room, cy + hh);
        col = drawText(col, uSongTex, tr, uSongAlpha * wipe * textK, uSongSheen, P, t);
    } else {
        col = drawText(col, uSongTex, uSongRect, uSongAlpha, uSongSheen, P, t);
    }
    col = drawText(col, uAuthorTex, uAuthorRect, uAuthorAlpha, uAuthorSheen, P, t);
    col = drawLogo(col, P, t);

    // ---------- 5. grain ----------
    if (uGrain > 0.001) {
        // Cells in frame space (540 per height): same grain in the preview and the MP4.
        float seed = mod(floor(t * 24.0), 997.0);
        float n = hash12(floor(vUv * vec2(aspect, 1.0) * 540.0) + seed * vec2(91.7, 37.3)) - 0.5;
        col += n * uGrain * 0.10 * uShow;
    }
    frag = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    /** The stage pass, joined at run time from its two halves. */
    val FRAGMENT: String = """#version 300 es
""" + FRAGMENT_HEAD + SCREEN_NOISE + FRAGMENT_HEAD_B + SCREEN_COLOR + FRAGMENT_HEAD_C + FRAGMENT_TAIL

    /**
     * 1.47.0: the screen effects over the finished frame, for the Shorts card. The card
     * draws after the stage and the POST, so the stage pass's own VHS never reached it;
     * with the card on, the stage pass leaves these effects out and this pass runs them
     * over everything (stage and card) from a copy of the frame. Same maths and the same
     * frame-space cells as the stage pass ([SCREEN_COLOR]), so preview and MP4 match.
     */
    private val SCREEN_FX_HEAD = """precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uScene;     // copy of the finished frame (same pixels as vUv)
uniform sampler2D uCover;     // mipmapped cover art: its mean colour is the tint
uniform float uCoverLods;     // index of the smallest mip level
uniform vec2 uAspect;         // target size in pixels
uniform float uTime;          // media time (s)
uniform vec4 uVhsA;           // tracking, jitter, chroma bleed, scanlines
uniform vec4 uFxB;            // noise, tape colour, lens aberration, CRT curve
uniform vec4 uFxC;            // tape sway, interference bar, bloom, halftone
uniform vec4 uFxD;            // x unused here (depth of field stays in the stage), duotone
uniform float uMosaic;        // kick mosaic (0..1)
uniform vec4 uBeatColor;      // rgb, a = amount
uniform float uBeatColorMode; // 0 cover tint, 1 the rgb, 2 saturation

"""

    private val SCREEN_FX_MAIN = """
void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 P = (vUv - 0.5) * vec2(aspect, 1.0);
    float t = uTime;
    float frameStep = mod(floor(t * 24.0), 997.0);
    float lineId = floor(vUv.y * 240.0);
    vec2 G = P;
    if (uFxB.w > 0.001) {
        vec2 q = P / vec2(aspect * 0.5, 0.5);
        G = P * (1.0 + uFxB.w * 0.075 * dot(q, q));
    }
    if (uFxC.x > 0.001) {
        G.x += (sin(vUv.y * 9.0 + t * 2.3) * 0.6 + sin(vUv.y * 23.0 - t * 4.1) * 0.4) * 0.007 * uFxC.x;
    }
    vec2 Gc = G;
    if (uVhsA.y > 0.001) {
        G.x += (hash12(vec2(lineId, frameStep)) - 0.5) * 0.007 * uVhsA.y;
    }
    if (uVhsA.x > 0.001) {
        float by = fract(-t * 0.09);
        float dy = abs(vUv.y - by);
        dy = min(dy, 1.0 - dy);
        float band = smoothstep(0.07, 0.0, dy);
        float head = smoothstep(0.035, 0.012, vUv.y);
        float wob = vnoise(vec2(lineId * 0.45, t * 31.0)) - 0.5;
        G.x += wob * (0.055 * band + 0.035 * head) * uVhsA.x;
    }
    // The block reads the mip that averages its own area (the copy is mipmapped then),
    // so a block's colour is the same at any output size, like the stage's mosaic.
    float lod = 0.0;
    if (uMosaic > 0.001) {
        float cells = mix(260.0, 22.0, uMosaic);
        G = (floor(G * cells) + 0.5) / cells;
        lod = log2(max(uAspect.y / cells, 1.0));
    }
    // Colour bleed (sideways) plus lens aberration (towards the edges), frame units.
    vec2 chroma = vec2(uVhsA.z * 0.010, 0.0) + G * length(G) * uFxB.z * 0.020;
    vec2 toUv = vec2(1.0 / aspect, 1.0);
    vec2 uv = G * toUv + 0.5;
    vec2 so = chroma * toUv;
    vec3 col = vec3(textureLod(uScene, clamp(uv + so, 0.0, 1.0), lod).r,
                    textureLod(uScene, clamp(uv, 0.0, 1.0), lod).g,
                    textureLod(uScene, clamp(uv - so, 0.0, 1.0), lod).b);
    vec3 mean = textureLod(uCover, vec2(0.5), uCoverLods).rgb;
    vec3 tint = mean / max(max(mean.r, max(mean.g, mean.b)), 0.06);
    tint = mix(vec3(1.0), tint, 0.85);
    col = screenColor(col, tint, vUv, aspect, lineId, frameStep);
    if (uFxB.w > 0.001) {
        vec2 e = abs(Gc / vec2(aspect * 0.5, 0.5));
        col *= smoothstep(1.0, 0.985, e.x) * smoothstep(1.0, 0.975, e.y);
    }
    frag = vec4(max(col, vec3(0.0)), 1.0);
}
"""

    // Starts with a literal so tools/shaders/check_shaders.py resolves and compiles it.
    val SCREEN_FX: String = """#version 300 es
""" + SCREEN_FX_HEAD + SCREEN_NOISE + SCREEN_COLOR + SCREEN_FX_MAIN

    /**
     * Pre-blur of the background: the cropped cover, blurred once per frame into a
     * small target (constant cost at any export size). The main pass reads it with
     * one tap (three during the RGB split). vUv is square space, y up.
     */
    const val BLUR = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uCover;
uniform vec2 uCoverCrop;
uniform float uCoverTexel;    // 1 / shortest side of the cover texture (the cropped square)
uniform float uLod;           // blur size as a mip level, 0 = sharp
uniform vec2 uDiscScale;      // 1.32.0: keeps the disc round on a non-square source (1, 1 = square)

vec2 mirrorUv(vec2 uv) {
    vec2 m = mod(uv, 2.0);
    return mix(m, 2.0 - m, step(1.0, m));
}

vec2 coverUv(vec2 uv) {
    uv = (uv - 0.5) * uCoverCrop + 0.5;
    return vec2(uv.x, 1.0 - uv.y);
}

void main() {
    if (uLod < 0.05) {
        frag = vec4(textureLod(uCover, coverUv(vUv), 0.0).rgb, 1.0);
        return;
    }
    // Golden-angle disc; 16 taps read close to the disc's own mip level, so the
    // footprints overlap and no ghost of the cover shows at high blur.
    float radius = 1.7 * exp2(uLod) * uCoverTexel;
    float level = max(uLod - 0.25, 0.0);
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float fi = float(i);
        float r = sqrt((fi + 0.5) / 16.0) * radius;
        float a = fi * 2.39996323;
        acc += textureLod(uCover, coverUv(mirrorUv(vUv + vec2(cos(a), sin(a)) * r * uDiscScale)), level).rgb;
    }
    frag = vec4(acc / 16.0, 1.0);
}
"""
}
