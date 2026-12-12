package com.eterno.visualizer

/**
 * Efeitos 2.0 (1.18.0), front layer: light over everything (the stage, the Shorts
 * card and the texts), drawn last into the frame target with additive blending
 * (ONE, ONE). Every animated input comes from media time and the analysis on the
 * CPU ([CoverExtras]), so preview and MP4 match. Frame-height units, centre 0, y up.
 */
internal object CoverFrontShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;

uniform sampler2D uCover;     // mipmapped cover art: its mean colour tints the light
uniform float uCoverLods;     // index of the smallest mip level
uniform vec2 uAspect;         // frame size in pixels
uniform vec4 uExtra;          // colour, w = 1: the cover tint
uniform vec3 uExtraDrive;     // effect time (s), kick drive (0..~1.4), bass (0..1)
uniform vec2 uFront;          // light rays, bokeh (0..1)
uniform float uShow;          // stage intro/outro fade
uniform float uLetterbox;     // Cinema Engine bars (screen edge share): no light over them
uniform vec4 uFilmTint;       // 1.36.0: "Geral" colour change, the light takes the colour (rgb, amount)

float hash12(vec2 p) {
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

void main() {
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 P = (vUv - 0.5) * vec2(aspect, 1.0);
    vec3 mean = textureLod(uCover, vec2(0.5), uCoverLods).rgb;
    vec3 tint = mix(vec3(1.0), mean / max(max(mean.r, max(mean.g, mean.b)), 0.06), 0.85);
    vec3 xc = uExtra.w > 0.5 ? tint * 1.1 : uExtra.rgb;
    float T = uExtraDrive.x;
    float k = min(uExtraDrive.y, 1.4);
    vec3 col = vec3(0.0);
    if (uFront.x > 0.001) {
        // Beams from a light above the top-left corner, sweeping slowly; the source
        // is always above the frame, so the angle never wraps.
        vec2 src = vec2(-aspect * 0.32 + 0.10 * sin(T * 0.07), 0.66);
        vec2 d = P - src;
        float r = length(d);
        float a = atan(d.x, -d.y);
        float beams = vnoise(vec2(a * 9.0 + T * 0.15, T * 0.05));
        beams = beams * beams * beams * 1.6 + 0.22 * vnoise(vec2(a * 23.0 - T * 0.2, 3.3));
        float cone = smoothstep(1.15, 0.05, abs(a - 0.40));
        float fall = exp(-r * 1.05);
        col += mix(vec3(1.0), xc, 0.45) * beams * cone * fall * uFront.x * (0.32 + 0.40 * k);
    }
    if (uFront.y > 0.001) {
        // Big out-of-focus lights in two depths, drifting up and sideways.
        for (int l = 0; l < 2; l++) {
            float fl = float(l);
            float sc = 2.0 + fl * 1.6;
            vec2 q = P * sc + vec2(T * (0.05 + fl * 0.03) + fl * 4.1, -T * (0.04 + fl * 0.03));
            vec2 id = floor(q);
            vec2 f = fract(q) - 0.5;
            float h = hash12(id + fl * 17.0);
            if (h > 0.45) {
                vec2 o = (vec2(hash12(id + 3.7), hash12(id + 8.9)) - 0.5) * 0.30;
                float rr = 0.14 + 0.12 * hash12(id + 1.9);
                float dd = length(f - o);
                float disc = smoothstep(rr, rr * 0.86, dd);
                float rim = smoothstep(rr * 0.62, rr * 0.95, dd) * disc;
                float tw = 0.65 + 0.35 * sin(T * (0.6 + h) + h * 20.0);
                col += xc * (disc * 0.16 + rim * 0.14) * tw * (0.8 - fl * 0.25) * uFront.y * (0.75 + 0.45 * k);
            }
        }
    }
    if (uLetterbox > 0.001) {
        float edge = min(vUv.y, 1.0 - vUv.y);
        col *= smoothstep(uLetterbox - 0.002, uLetterbox + 0.002, edge);
    }
    if (uFilmTint.a > 0.001) {
        // Keep the light's strength, take the chosen colour.
        float l = max(col.r, max(col.g, col.b));
        vec3 tc = uFilmTint.rgb / max(max(uFilmTint.r, max(uFilmTint.g, uFilmTint.b)), 0.05);
        col = mix(col, tc * l, uFilmTint.a);
    }
    frag = vec4(col * uShow, 0.0);
}
"""
}
