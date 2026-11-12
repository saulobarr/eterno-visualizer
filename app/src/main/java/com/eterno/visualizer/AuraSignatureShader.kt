package com.eterno.visualizer

/**
 * Original Aura signature spectrum.
 * Single GLES 3.0 fragment pass, independent of frame history and screen clock.
 * Spectrum contour is derived from the 64-band PCM FFT texture, not random bars.
 * Effects are deliberately restrained for the first Redmi validation.
 */
internal object AuraSignatureShader {
    const val FRAGMENT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uBands;
uniform vec2 uAspect;
uniform float uTime;
uniform float uBass;
uniform float uSub;
uniform float uMid;
uniform float uHigh;
uniform float uKick;
uniform float uKickAge;
uniform float uFluid;
uniform float uGlow;
uniform float uRingOpacity;
uniform float uRadiusScale;
uniform vec2 uPosition;
uniform float uThickness;
uniform float uLayerOpacity;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

void main() {
    vec2 p = (vUv - 0.5) * 2.0;
    p.x *= uAspect.x / max(1.0, uAspect.y);
    p -= vec2(uPosition.x * uAspect.x / max(1.0,uAspect.y), uPosition.y);
    p /= max(.30, uRadiusScale);
    float radius = length(p);
    float angle = atan(p.y, p.x);
    float phase = (angle + 3.14159265359) / 6.28318530718;
    // Fold the spectrum over each half of the ring: seamless and balanced.
    float bandU = clamp(1.0 - abs(phase * 2.0 - 1.0), 0.0, 1.0);
    float band = texture(uBands, vec2(bandU, 0.5)).r;
    float detail = 0.5 + 0.5 * sin(angle * 7.0 + uTime * 0.37);
    float petal = 0.5 + 0.5 * cos(angle * 11.0 - uTime * 0.22);
    float breathing = sin(uTime * 0.98) * 0.008;
    float ringR = 0.36 + breathing + uBass * 0.028
        + uKick * 0.038 + band * (0.030 + uFluid * 0.045)
        + uFluid * uMid * (detail - 0.5) * 0.026
        + (petal - 0.5) * 0.008;
    float signedD = radius - ringR;
    float d = abs(signedD);
    float aa = max(0.0012, fwidth(signedD) * 1.45);
    float fineLine = 1.0 - smoothstep(0.008*uThickness, 0.008*uThickness + aa, d);
    float outerRim = 1.0 - smoothstep(0.014, 0.018 + aa, abs(signedD - 0.019));
    float halo = exp(-d * 18.0) * (0.20 + 0.18 * uGlow + 0.15 * uBass);

    vec3 background = mix(vec3(0.003, 0.005, 0.012),
                          vec3(0.009, 0.013, 0.034), vUv.y);
    background += uColor1 * exp(-radius * radius * 7.0) * (0.035 + uBass * 0.036);

    vec3 tint = mix(uColor0, uColor1, smoothstep(-0.8, 0.8, sin(angle * 0.85 + uTime * 0.10)));
    tint = mix(tint, uColor2, 0.28 + 0.26 * sin(angle * 1.15 - uTime * 0.08));
    vec3 ring = tint * (fineLine * (0.85 + uKick * 0.75 + band * 0.38)
                      + outerRim * 0.35 + halo);

    // Breathing energy core, not a textured disc or stock logo.
    float core = exp(-radius * radius * (33.0 - 5.0 * uBass));
    float coreRim = exp(-pow((radius - 0.17) * 18.0, 2.0));
    float coreTexture = 0.75 + 0.25 * cos(angle * 5.0 + uTime * 0.36);
    vec3 nucleus = (uColor1 * 0.23 + uColor2 * 0.28) * core * (0.72 + uSub * 0.9 + uKick * 0.55);
    nucleus += tint * coreRim * coreTexture * 0.09;

    // Echo after each timestamped kick: no frame-to-frame feedback.
    float age = uKickAge;
    float shock = 0.0;
    if (age >= 0.0 && age < 0.70) {
        float shockR = 0.37 + age * 0.48;
        float delta = abs(radius - shockR);
        shock = (1.0 - smoothstep(0.004, 0.012 + aa, delta))
            * exp(-age * 5.2) * (0.28 + 0.16 * uKick);
    }

    // Sparse stationary glints, softened by distance. High frequencies color them.
    vec2 cell = floor(vUv * vec2(210.0, 320.0));
    float star = step(0.9978, hash21(cell));
    float twinkle = 0.45 + 0.45 * sin(uTime * 0.62 + hash21(cell + 1.0) * 6.28);
    float dust = star * twinkle * (0.09 + 0.09 * uHigh);

    vec3 color = background
               + (ring + nucleus + uColor0 * shock) * uRingOpacity
               + uColor2 * dust;
    color *= uLayerOpacity;
    color = 1.0 - exp(-max(color, 0.0));
    // Gentle spatial dither to reduce banding in dark H.264 gradients.
    float grain = (hash21(floor(vUv * uAspect)) - 0.5) * (1.0 / 255.0);
    frag = vec4(clamp(color + grain, 0.0, 1.0), 1.0);
}
"""
}
