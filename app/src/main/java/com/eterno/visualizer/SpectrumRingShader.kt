package com.eterno.visualizer

/**
 * Spectrum Circular (1.70.0, block 70): an original AveePlayer-style radial
 * spectrum — ONE clean bar system. Thin mirrored bars with rounded capsule
 * tips stand around a centre disc (cover, logo or name), over a dark
 * background with depth, discreet dust and a controlled halo. No inner
 * echo, no ear layers, no second spectrum: that stacking was exactly what
 * made the old Spectrum tab read as "barras e bars ao mesmo tempo".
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
 * All motion is a function of media time + analysed audio (64 bands now,
 * the same bands ~45 ms earlier for the optional peak dots, kick envelope
 * from the timestamped kick age), so preview and MP4 build identical
 * frames. Compiled lazily; on driver refusal the renderer falls back to a
 * dark frame with the title, never a crash.
 */
internal object SpectrumRingShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
precision highp int;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;      // 64 bins, current spectrum
uniform sampler2D uBandsPrev;  // 64 bins, ~45 ms earlier (peak dots)
uniform sampler2D uCover;
uniform sampler2D uLogoTex;    // creator logo image (may be empty)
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
uniform float uCenterMode;     // 0 = disc name/logo, 1 = cover, 2 = logo
uniform float uHasCover;
uniform float uHasLogo;
uniform float uHasName;
uniform float uLogoAspect;
uniform float uLogoPeriod;
uniform float uDetail;         // 0 = ECO preview (skip fine dust layer)
uniform vec3 uColor0;          // primary bar colour
uniform vec3 uColor1;          // support / halo colour
uniform vec3 uColorTip;        // bar tip colour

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
    float s = 0.0;
    float w = 0.0;
    for (int k = -2; k <= 2; k++) {
        float g = exp(-float(k * k) / 3.2);
        s += bandAt(tex, u + float(k) * 0.006) * g;
        w += g;
    }
    return s / w;
}
vec4 logoSample(sampler2D tex, vec2 p, float halfWidth, float aspectFix) {
    vec2 uv = vec2(p.x / halfWidth, -p.y / (halfWidth * aspectFix)) * 0.5 + 0.5;
    if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) return vec4(0.0);
    return texture(tex, uv);
}

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 screen = (vUv - 0.5) * 2.0;
    screen.x *= aspect;
    float t = uTime;
    float kick = clamp(uKick, 0.0, 1.2) * uBassPunch;
    vec2 p = screen - vec2(0.0, uCenterY);
    float r = length(p);
    float aa = 2.2 / max(uAspect.y, 1.0);
    // The disc breathes on the bass: a punch you feel, not a flash.
    float R = uRadius * (1.0 + 0.030 * kick);

    // ---------- Dark stage with depth ----------
    vec3 col = vec3(0.012, 0.014, 0.026);
    float haloBg = exp(-r * 1.55);
    col += uColor1 * haloBg * (0.10 + 0.07 * uBeat + 0.10 * kick);
    float smoke = fbm(screen * vec2(0.9, 1.25) + vec2(t * 0.030, -t * 0.018));
    col += uColor1 * smoothstep(0.45, 0.85, smoke) * 0.045 * (0.6 + 0.4 * uIntensity);
    // Soft floor of light under the ring, so the disc floats over something.
    float floorGlow = exp(-pow((screen.y - (uCenterY - R - 0.34)) / 0.16, 2.0))
        * exp(-abs(screen.x) * 1.4);
    col += uColor1 * floorGlow * (0.05 + 0.05 * uBeat);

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

    // ---------- The bars: one system, mirrored, rounded tips ----------
    float arc = uMirrored > 0.5 ? PI : 2.0 * PI;
    float phi = atan(p.x, p.y);                    // 0 at top, clockwise
    float u = uMirrored > 0.5 ? abs(phi) / PI : fract(phi / (2.0 * PI));
    float slot = u * uBarCount;
    float bf = fract(slot) - 0.5;
    float uc = (floor(slot) + 0.5) / uBarCount;
    float v = bandSmooth(uBands, uc);
    float h = pow(clamp((v - 0.030) / 0.97, 0.0, 1.0), 1.22);
    float gap = 0.020;
    float y0 = R + gap;
    float ext = (0.014 + h * uMaxReach * uBarLength) * (1.0 + 0.07 * kick);
    float top = y0 + ext;
    // Soft ceiling: tips ease before the frame edge instead of clipping.
    vec2 dir = p / max(r, 1e-4);
    vec2 room = vec2(dir.x >= 0.0 ? aspect : aspect,
                     dir.y >= 0.0 ? 1.0 - uCenterY : 1.0 + uCenterY);
    float edge = min(room.x / max(abs(dir.x), 1e-4),
                     room.y / max(abs(dir.y), 1e-4)) * 0.94;
    float cap = max(edge - y0, 0.03);
    float knee = 0.62 * cap;
    if (ext > knee) {
        float span = cap - knee;
        top = y0 + knee + span * (1.0 - exp(-(ext - knee) / span));
    }
    // Capsule SDF in (tangential, radial) space: constant physical width,
    // fully rounded tip and base, air between neighbouring bars.
    float slotArc = arc / uBarCount;
    float dx = abs(bf) * slotArc * r;
    float halfW = slotArc * R * 0.5 * clamp(uThickness, 0.05, 0.95);
    float dy = r - clamp(r, y0 + halfW * 0.4, top);
    float sdf = length(vec2(dx, dy)) - halfW;
    float barMask = 1.0 - smoothstep(-aa, aa, sdf);
    float along = clamp((r - y0) / max(top - y0, 1e-4), 0.0, 1.0);
    vec3 barCol = mix(uColor0 * 0.72, uColor0, smoothstep(0.0, 0.55, along));
    barCol = mix(barCol, uColorTip, smoothstep(0.70, 1.0, along));
    barCol *= 0.82 + 0.45 * h + 0.18 * kick;
    // Controlled glow: a tight halo hugging each bar, nothing blooming out.
    float barGlow = exp(-max(sdf, 0.0) * 46.0) * (1.0 - barMask);
    col += mix(uColor1, uColor0, 0.5) * barGlow * uGlow
        * (0.16 + 0.30 * h + 0.16 * kick);
    // Rays glow behind the bars (the .viz "spectrum rays" layer, rebuilt):
    // a wider, fainter wedge that only wakes on loud bands.
    float rays = exp(-max(sdf, 0.0) * 13.0) * (1.0 - barMask)
        * smoothstep(R, R + uMaxReach * 0.9, r);
    col += uColor1 * rays * uGlow * (0.05 * h + 0.05 * kick);
    col = mix(col, barCol, barMask);

    // Optional held-peak dots (off by default): one dot per bar, from the
    // bands of a moment ago, so a hit leaves a small marker that glides down.
    if (uPeakDots > 0.5) {
        float pv = max(v, bandSmooth(uBandsPrev, uc));
        float ph = pow(clamp((pv - 0.030) / 0.97, 0.0, 1.0), 1.22);
        float pTop = y0 + (0.014 + ph * uMaxReach * uBarLength) + 0.030;
        float dotR = halfW * 0.72;
        float dotMask = 1.0 - smoothstep(dotR, dotR + aa * 1.5,
            length(vec2(dx, r - pTop)));
        col = mix(col, uColorTip, dotMask * 0.85);
    }

    // ---------- Centre disc ----------
    float disc = 1.0 - smoothstep(R - aa, R + aa, r);
    float sheen = pow(0.5 + 0.5 * cos(phi * 2.0 - t * 0.45), 5.0);
    vec3 discCol = mix(vec3(0.010, 0.011, 0.020), vec3(0.045, 0.048, 0.075),
        clamp(1.0 - r / max(R, 1e-4), 0.0, 1.0));
    discCol += uColor1 * sheen * (0.05 + 0.05 * uBeat);
    discCol += uColor1 * exp(-r * 3.2) * 0.05;
    if (uCenterMode > 0.5 && uCenterMode < 1.5 && uHasCover > 0.5) {
        vec2 cuv = p / (2.0 * R) * uCoverCrop + 0.5;
        cuv.y = 1.0 - cuv.y;
        vec3 cover = texture(uCover, clamp(cuv, 0.001, 0.999)).rgb;
        discCol = cover * (0.92 + 0.10 * uBeat) + uColor1 * sheen * 0.05;
    }
    col = mix(col, discCol, disc);
    // Identity inside the disc: logo and name alternate (disco mode), or the
    // creator logo alone. Cover mode keeps the cover clean.
    if (uCenterMode < 0.5 || uCenterMode > 1.5) {
        float period = max(uLogoPeriod, 1.0);
        float cycle = mod(t, period * 2.0);
        float useName = step(period, cycle);
        vec4 logoTex = logoSample(uLogoTex, p, R * 1.55, 1.0 / max(uLogoAspect, 0.2))
            * uHasLogo;
        vec4 nameTex = logoSample(uNameTex, p, R * 1.72, 0.5) * uHasName;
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
            float diag = (p.x * 0.8 + p.y) / (R * 2.2) + 0.5;
            float reveal = smoothstep(trans * 1.4 - 0.24, trans * 1.4 - 0.16, diag);
            vec4 cur = mix(logoTex, nameTex, useName);
            vec4 prev = mix(nameTex, logoTex, useName);
            identity = mix(cur, prev, reveal * (1.0 - step(0.999, trans)));
        }
        vec3 idCol = mix(vec3(0.92), uColorTip, 0.18);
        col = mix(col, idCol * (0.88 + 0.20 * uBeat), identity.a * disc);
    }
    // Inner hairline + bright rim: the disc edge the bars grow from.
    float innerLine = exp(-pow((r - R * 0.925) / 0.0035, 2.0)) * disc;
    col += uColor1 * innerLine * (0.22 + 0.18 * uBeat);
    float rim = exp(-pow((r - R) / 0.0042, 2.0));
    vec3 rimCol = mix(uColor0, vec3(1.0), 0.35);
    col = mix(col, rimCol, clamp(rim * (0.85 + 0.35 * kick), 0.0, 1.0));
    col += rimCol * exp(-pow((r - R) / 0.020, 2.0)) * uGlow
        * (0.10 + 0.14 * uBeat + 0.16 * kick);

    // ---------- Vignette + gentle grade (no flash, ever) ----------
    float vig = length(screen / vec2(aspect, 1.0) * vec2(0.92, 0.78));
    col *= 1.0 - smoothstep(0.62, 1.32, vig) * 0.72;
    col = col / (1.0 + col * 0.16);
    frag = vec4(col, 1.0);
}
"""
}
