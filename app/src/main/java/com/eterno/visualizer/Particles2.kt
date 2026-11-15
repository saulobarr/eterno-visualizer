package com.eterno.visualizer

/**
 * Item 534 — Particle System 2.0 (first slice).
 *
 * Stateless GPU particles: every spark is computed in the vertex shader from
 * its burst's age, strength and seed, so preview and export are identical
 * (item 395, deterministic seed) and nothing lives on the CPU between frames.
 *
 *  - Emitters: the disc ring, or the bottom edge of the frame.
 *  - Audio-envelope emission: each kick is a burst; its strength sets how many
 *    sparks it releases and how fast.
 *  - Forces: drag, gravity and a per-spark wind.
 *  - Simple collision: sparks from the disc bounce once on the bottom edge.
 *  - Colour by lifetime (hot -> palette -> dark) and velocity trails.
 */
enum class SparkEmitter(val label: String, val subtitle: String) {
    OFF("Desligado", "Sem faíscas."),
    DISC("Disco", "Faíscas saem do anel do disco a cada kick e quicam no chão."),
    BOTTOM("Base", "Faíscas sobem da base da tela a cada kick."),
}

internal object SparkBursts {
    const val MAX_BURSTS = 12
    const val PER_BURST = 64
    /** Longest spark life (s); older kicks are not sent. */
    const val MAX_LIFE_S = 2.3f
    const val MIN_STRENGTH = .35f

    /**
     * Fills the newest kicks still alive at [nowUs] (age in seconds, strength,
     * stable seed from the kick's index). Returns how many were written.
     */
    fun collect(kickTimesUs: LongArray, kickStrengths: FloatArray, nowUs: Long,
                outAge: FloatArray, outStrength: FloatArray, outSeed: FloatArray): Int {
        if (kickTimesUs.isEmpty() || nowUs < kickTimesUs[0]) return 0
        var lo = 0; var hi = kickTimesUs.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) / 2; if (kickTimesUs[mid] <= nowUs) lo = mid else hi = mid - 1 }
        var n = 0
        var i = lo
        val max = minOf(MAX_BURSTS, outAge.size, outStrength.size, outSeed.size)
        while (i >= 0 && n < max) {
            val age = (nowUs - kickTimesUs[i]) / 1_000_000f
            if (age > MAX_LIFE_S) break
            val s = kickStrengths.getOrElse(i) { 0f }
            if (s >= MIN_STRENGTH) {
                outAge[n] = age; outStrength[n] = s.coerceIn(0f, 1f); outSeed[n] = (i % 997).toFloat()
                n++
            }
            i--
        }
        return n
    }
}

internal object Particles2Shader {
    const val VS = """#version 300 es
precision highp float;
uniform vec2 uAspect;
uniform vec2 uCenter;      // disc centre, screen space (x scaled by aspect)
uniform float uR;          // disc radius
uniform int uEmitter;      // 1 = disc ring, 2 = bottom edge
uniform int uBursts;
uniform float uAge[12];
uniform float uStrength[12];
uniform float uSeed[12];
uniform float uDensity;    // 0..2
out vec2 vQuad;
out float vLife;
out float vAlpha;
const int PER = 64;
float h(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
void main() {
    vAlpha = 0.0; vLife = 1.0; vQuad = vec2(0.0);
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    int b = gl_InstanceID / PER;
    int k = gl_InstanceID - b * PER;
    if (b >= uBursts) return;
    float st = uStrength[b];
    float fk = float(k);
    // Audio-envelope emitter: a stronger kick releases more sparks.
    if (fk >= float(PER) * clamp(st * st * uDensity, 0.0, 1.0)) return;
    float sd = uSeed[b] * 13.1 + fk * 0.713;
    float life = 0.9 + 1.3 * h(sd + 1.0);
    float t = uAge[b];
    if (t < 0.0 || t > life) return;
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    vec2 p0, v0;
    if (uEmitter == 1) {
        float a = h(sd + 2.0) * 6.2831853;
        vec2 d = vec2(cos(a), sin(a));
        p0 = uCenter + d * uR * 1.03;
        v0 = d * (0.5 + 1.5 * h(sd + 3.0)) * (0.45 + st);
    } else {
        p0 = vec2((h(sd + 2.0) * 2.0 - 1.0) * aspect, -1.02);
        v0 = vec2((h(sd + 4.0) - 0.5) * 0.7, (0.9 + 1.6 * h(sd + 3.0)) * (0.45 + st));
    }
    // Forces: drag, gravity, per-spark wind (closed form, no state).
    float drag = 2.0;
    vec2 acc = vec2(0.35 * (h(sd + 6.0) - 0.5), uEmitter == 1 ? -1.1 : -0.35);
    float e = exp(-drag * t);
    float s1 = (1.0 - e) / drag;
    vec2 pos = p0 + v0 * s1 + acc / drag * (t - s1);
    vec2 vel = v0 * e + acc / drag * (1.0 - e);
    // Simple collision: disc sparks bounce once on the bottom edge.
    if (uEmitter == 1 && pos.y < -1.0) {
        pos.y = -1.0 + (-1.0 - pos.y) * 0.3;
        vel.y = -vel.y * 0.3;
    }
    vLife = t / life;
    vAlpha = (1.0 - vLife) * (1.0 - vLife) * (0.75 + 0.6 * st);
    // Trail: a quad stretched backwards along the velocity.
    int ids[6] = int[6](0, 1, 2, 2, 1, 3);
    int id = ids[gl_VertexID];
    vec2 corner = vec2((id & 1) == 1 ? 1.0 : -1.0, (id & 2) == 2 ? 1.0 : -1.0);
    float sp = length(vel);
    vec2 dir = sp > 1e-4 ? vel / sp : vec2(0.0, 1.0);
    vec2 nrm = vec2(-dir.y, dir.x);
    float size = 0.0060 * (0.6 + 0.8 * h(sd + 5.0));
    float trail = clamp(sp * 0.07, 0.0, 0.14);
    vec2 p = pos + nrm * corner.x * size + dir * (corner.y > 0.0 ? size : -size - trail);
    vQuad = corner;
    gl_Position = vec4(p.x / aspect, p.y, 0.0, 1.0);
}
"""

    const val FS = """#version 300 es
precision mediump float;
in vec2 vQuad;
in float vLife;
in float vAlpha;
uniform vec3 uColorHot;
uniform vec3 uColorMid;
uniform vec3 uColorEnd;
out vec4 frag;
void main() {
    float across = 1.0 - vQuad.x * vQuad.x;
    float head = vQuad.y * 0.5 + 0.5;
    float a = across * mix(0.12, 1.0, head * head) * vAlpha;
    // Colour by lifetime: hot -> palette -> dark.
    vec3 c = vLife < 0.3 ? mix(uColorHot, uColorMid, vLife / 0.3)
                         : mix(uColorMid, uColorEnd, (vLife - 0.3) / 0.7);
    frag = vec4(c * a, a);
}
"""
}
