package com.eterno.visualizer

/**
 * Cover Stage particles and audio ring (1.7.0).
 *
 * Particles are stateless GPU instances, like Particle System 2.0: every one is
 * computed in the vertex shader from its kick burst's age, strength and seed, so
 * the preview and the MP4 draw the same frame. They leave the square's edge (or
 * the frame, for rain), and are drawn over the stage before the shared POST, so
 * the camera shake carries them too.
 */
enum class CoverParticleStyle(val label: String, val subtitle: String, val shaderValue: Int) {
    OFF("Desligado", "Sem partículas", 0),
    SPARKS("Faíscas", "Estouram das bordas da capa a cada kick e caem com a gravidade", 1),
    EMBERS("Brasas", "Sobem devagar balançando, como fagulhas de uma fogueira", 2),
    SMOKE("Fumaça", "Nuvens suaves que crescem e sobem atrás de cada golpe", 3),
    RAIN("Chuva neon", "Riscos de luz caem pela tela inteira no kick", 4),
    LIGHTNING("Raios", "Um raio desce até a capa nos kicks mais fortes", 5),
    // 1.37.0: more particles.
    CONFETTI("Confete", "Papéis coloridos voam do alto da capa e caem girando", 6),
    BUBBLES("Bolhas", "Bolhas de sabão sobem devagar, balançando", 7),
    PETALS("Pétalas", "Pétalas leves saem da capa e flutuam de lado com o vento", 8),
    STARS("Estrelas", "Estrelas de quatro pontas estouram da capa e piscam", 9),
    SNOW("Neve", "Flocos caem devagar pela tela inteira a cada kick", 10),
    FIREWORKS("Fogos", "Um fogo de artifício estoura acima da capa e cai em chuva", 11),
    GLITTER("Purpurina", "Pó de brilho fino explode das bordas e cintila", 12)
}

/** Audio-reactive shape drawn around the square. */
enum class CoverRingStyle(val label: String, val subtitle: String, val shaderValue: Float) {
    OFF("Desligado", "Sem visualizador em volta da capa", 0f),
    BARS("Barras", "Barras do espectro saindo de todas as bordas da capa", 1f),
    WAVE("Onda", "Uma linha contínua que ondula com o som em volta da capa", 2f),
    GLOW("Contorno", "Um contorno de luz que pulsa com o grave e o kick", 3f),
    DOTS("Pontos", "Pontos que se afastam da capa conforme o volume de cada faixa", 4f),
    SPIKES("Espinhos", "Agulhas finas saindo das bordas, com a ponta acesa", 5f),
    LED("LED", "Medidor de blocos acesos em cada faixa, mais quente no topo", 6f),
    DOUBLE_WAVE("Onda dupla", "Duas linhas em contrafase com uma fita de luz entre elas", 7f),
    CIRCLE("Círculo de barras", "Espectro em círculo em volta da capa, espelhado dos dois lados", 8f),
    ORBIT("Órbita", "Dois anéis de pontos girando em sentidos opostos, cada um no tamanho da sua faixa", 9f),
    SOUND_WAVES("Ondas sonoras", "Círculos saindo da capa, dobrados pelo espectro, com uma frente no kick", 10f),
    // 1.34.0: more styles on the square's edges.
    NEON_BARS("Barras neon", "Barras arredondadas com núcleo aceso, brilho em volta e uma tampa de luz", 11f),
    SPARKS("Fagulhas", "Faíscas que correm para fora das bordas, mais rápidas e altas onde o som é forte", 12f),
    RIBBON("Fita de luz", "Uma faixa cheia que ondula com o som, acesa na borda como aurora", 13f),
    FRAME_PULSE("Moldura pulsante", "Molduras quadradas que saem da capa sem parar, mais fortes no grave", 14f),
    SCOPE("Osciloscópio", "Uma linha fina e nervosa como a de um osciloscópio, com um eco embaixo", 15f);

    /** Styles drawn around a circle that encloses the square (they can spin). */
    val circular: Boolean get() = shaderValue > 7.5f && shaderValue < 10.5f
}

/** Block 81: border lines — infinite straight top/bottom, or closed round the structure. */
enum class CoverBorderLineMode(val label: String, val subtitle: String, val shaderValue: Float) {
    INFINITO("Infinito", "Duas linhas retas de ponta a ponta da tela, iguais em qualquer tamanho ou posição", 0f),
    CIRCULAR("Circular", "Contorno fechado ondulado em volta da estrutura, como antes", 1f)
}

/** Colour source for particles and the ring. */
enum class CoverFxColor(val label: String) {
    COVER("Cor da capa"),
    WHITE("Branco"),
    CUSTOM("Cor escolhida")
}

internal object CoverParticles {
    const val MAX_BURSTS = 10
    const val PER_BURST = 48
    const val INSTANCES = MAX_BURSTS * PER_BURST

    /** Particle life in seconds for a style (the burst list keeps kicks this long). */
    fun lifeSec(style: CoverParticleStyle): Float = when (style) {
        CoverParticleStyle.OFF -> 0f
        CoverParticleStyle.SPARKS -> 1.6f
        CoverParticleStyle.EMBERS -> 2.3f
        CoverParticleStyle.SMOKE -> 2.3f
        CoverParticleStyle.RAIN -> 1.2f
        CoverParticleStyle.LIGHTNING -> .35f
        CoverParticleStyle.CONFETTI -> 2.2f
        CoverParticleStyle.BUBBLES -> 2.3f
        CoverParticleStyle.PETALS -> 2.3f
        CoverParticleStyle.STARS -> 1.4f
        CoverParticleStyle.SNOW -> 2.3f
        CoverParticleStyle.FIREWORKS -> 1.6f
        CoverParticleStyle.GLITTER -> 1.3f
    }

    /** Kicks below this do not emit; lightning needs a strong one. */
    fun minStrength(style: CoverParticleStyle): Float =
        if (style == CoverParticleStyle.LIGHTNING) .60f else .35f

    /**
     * Keeps the bursts that [style] can still show: alive for its life and strong
     * enough. Works in place on the arrays filled by SparkBursts.collect, newest
     * first; returns how many remain (at most [MAX_BURSTS]).
     */
    fun filter(style: CoverParticleStyle, count: Int, age: FloatArray, strength: FloatArray,
               seed: FloatArray): Int {
        if (style == CoverParticleStyle.OFF) return 0
        val life = lifeSec(style)
        val floor = minStrength(style)
        var n = 0
        for (i in 0 until count) {
            if (age[i] > life || strength[i] < floor) continue
            age[n] = age[i]; strength[n] = strength[i]; seed[n] = seed[i]
            n++
            if (n == MAX_BURSTS) break
        }
        return n
    }

    /** Colour for [mode]: rgb, plus 1 in [3] when the shader should use the cover tint. */
    fun color(mode: CoverFxColor, custom: FloatArray, out: FloatArray) {
        when (mode) {
            CoverFxColor.COVER -> { out[0] = 1f; out[1] = 1f; out[2] = 1f; out[3] = 1f }
            CoverFxColor.WHITE -> { out[0] = 1f; out[1] = 1f; out[2] = 1f; out[3] = 0f }
            CoverFxColor.CUSTOM -> { out[0] = custom[0]; out[1] = custom[1]; out[2] = custom[2]; out[3] = 0f }
        }
    }
}

internal object CoverParticlesShader {
    const val VS = """#version 300 es
precision highp float;
uniform vec2 uAspect;        // frame size in pixels
uniform float uCamScale; // block 80 continuous camera
uniform vec2 uCamOffset;
uniform vec2 uCoverC;        // square centre, frame-height units (centre 0, y up)
uniform float uCoverS;       // square side
uniform float uCoverRot;     // square rotation (rad)
uniform vec2 uTilt;          // 3D lean of the square (yaw, pitch), as the stage pass (1.33.0)
uniform float uCoverH;       // outline height / side (cassette 0.64, else 1)
uniform int uStyle;          // CoverParticleStyle.shaderValue (1..12); max life must stay <= lifeSec()
uniform int uBursts;
uniform float uAge[10];
uniform float uStrength[10];
uniform float uSeed[10];
uniform float uDensity;      // 0..1
uniform float uSize;         // 0..1
uniform float uSpeed;        // 0..1
out vec2 vQuad;
out float vLife;
out float vAlpha;
flat out int vRound;
flat out int vShape;         // 1.37.0: 0 streak/round (vRound), 1 petal, 2 ring, 3 star, 4 card
flat out vec3 vBase;
uniform sampler2D uCover;    // for the cover's mean colour
uniform float uCoverLods;
uniform vec4 uColor;         // rgb, w = 1: use the cover tint
const int PER = 48;
float h(float n) { return fract(sin(n * 12.9898) * 43758.5453); }
vec2 rot(vec2 p, float a) { float c = cos(a), s = sin(a); return vec2(c * p.x - s * p.y, s * p.x + c * p.y); }
vec3 hue(float x) { return clamp(abs(fract(x + vec3(0.0, 0.6666667, 0.3333333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0); }
// A point on the cover's border (a box of 1 x uCoverH), t in 0..1 around it.
vec2 edgePoint(float t) {
    float u = fract(t) * 4.0;
    float side = floor(u);
    float f = u - side - 0.5;
    vec2 q = side < 1.0 ? vec2(f, 0.5) : side < 2.0 ? vec2(0.5, -f) : side < 3.0 ? vec2(-f, -0.5) : vec2(-0.5, f);
    q.y *= uCoverH;
    // Same plane and pinhole as the stage pass (coverLocal) and the shatter, forwards.
    vec2 L = rot(q, uCoverRot);
    float F = 2.2;
    float cy = cos(uTilt.x);
    float sy = sin(uTilt.x);
    float cp = cos(uTilt.y);
    float spp = sin(uTilt.y);
    vec3 U = vec3(cy, 0.0, -sy);
    vec3 V = vec3(sy * spp, cp, cy * spp);
    vec3 W = vec3(uCoverC, 0.0) + (L.x * U + L.y * V) * uCoverS;
    return W.xy * F / max(W.z + F, 0.2);
}
void main() {
    vAlpha = 0.0; vLife = 1.0; vQuad = vec2(0.0); vRound = 1; vShape = 0; vBase = uColor.rgb;
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    int b = gl_InstanceID / PER;
    int k = gl_InstanceID - b * PER;
    if (b >= uBursts) return;
    if (uColor.w > 0.5) {
        // The cover's mean colour: one fetch per vertex, not per fragment.
        vec3 mean = textureLod(uCover, vec2(0.5), uCoverLods).rgb;
        vBase = mix(vec3(1.0), mean / max(max(mean.r, max(mean.g, mean.b)), 0.06), 0.85);
    }
    float st = uStrength[b];
    float fk = float(k);
    float t = uAge[b];
    // Kept small: big sin() arguments reduce differently on each GPU driver.
    float sd = fract(uSeed[b] * 0.1031) * 97.0 + fk * 0.713;
    float aspect = uAspect.x / max(uAspect.y, 1.0);
    float sp = 0.6 + 0.8 * uSpeed;
    float sz = 0.5 + uSize;
    vec2 pos;
    vec2 dir = vec2(0.0, 1.0);
    float life;
    float w;          // half width
    float len;        // half length along dir
    if (uStyle == 5) {
        // Lightning: 16 jagged segments from above the frame down to the square's top.
        if (k >= 16) return;
        life = 0.35;
        if (t > life) return;
        float x0 = (h(uSeed[b] * 3.7) - 0.5) * aspect * 0.8;
        vec2 top = vec2(x0, 0.56);
        vec2 hit = edgePoint(0.08 + 0.09 * h(uSeed[b] * 5.3));
        float j0 = fk / 16.0;
        float j1 = (fk + 1.0) / 16.0;
        vec2 axis = hit - top;
        vec2 nrm = normalize(vec2(-axis.y, axis.x));
        float amp = 0.045 * sz;
        vec2 a = top + axis * j0 + nrm * (h(uSeed[b] + fk) - 0.5) * amp * sin(3.14159 * j0);
        vec2 c = top + axis * j1 + nrm * (h(uSeed[b] + fk + 1.0) - 0.5) * amp * sin(3.14159 * j1);
        pos = (a + c) * 0.5;
        dir = normalize(c - a + vec2(1e-5));
        len = length(c - a) * 0.5 + 0.002;
        w = 0.0055 * sz;
        // Flicker: two strokes, then it fades.
        float flick = t < 0.06 ? 1.0 : t < 0.10 ? 0.25 : t < 0.16 ? 0.9 : 1.0 - (t - 0.16) / 0.19;
        vLife = t / life;
        vAlpha = max(flick, 0.0) * (0.7 + 0.5 * st);
        vRound = 0;
    } else {
        // Stronger kicks release more particles.
        float nAlive = floor(float(PER) * clamp((0.25 + st * st) * uDensity, 0.0, 1.0));
        if (fk >= nAlive) return;
        vec2 p0, v0, acc;
        float drag;
        if (uStyle == 1) {
            life = 0.7 + 0.9 * h(sd + 1.0);
            p0 = edgePoint(h(sd + 2.0));
            vec2 out0 = normalize(p0 - uCoverC + vec2(1e-5));
            v0 = (out0 + (vec2(h(sd + 3.0), h(sd + 4.0)) - 0.5) * 0.9) * (0.35 + 0.55 * st) * sp;
            acc = vec2(0.0, -0.55);
            drag = 2.2;
            w = 0.0030 * sz; len = 0.006 * sz;
            vRound = 0;
        } else if (uStyle == 2) {
            life = 1.2 + 1.1 * h(sd + 1.0);
            p0 = edgePoint(0.5 + 0.25 * (h(sd + 2.0) - 0.5) * 2.0 + 0.125);
            p0.x += (h(sd + 7.0) - 0.5) * uCoverS * 0.6;
            v0 = vec2((h(sd + 3.0) - 0.5) * 0.10, 0.10 + 0.16 * h(sd + 4.0)) * sp;
            acc = vec2(0.0, 0.05);
            drag = 0.6;
            w = 0.0068 * sz * (0.6 + 0.8 * h(sd + 5.0)); len = w;
        } else if (uStyle == 3) {
            life = 1.6 + 0.7 * h(sd + 1.0);
            if (k >= 18) return;
            p0 = edgePoint(h(sd + 2.0));
            v0 = (normalize(p0 - uCoverC + vec2(1e-5)) * 0.05 + vec2(0.0, 0.06)) * sp;
            acc = vec2((h(sd + 6.0) - 0.5) * 0.04, 0.02);
            drag = 0.8;
            w = (0.03 + 0.05 * h(sd + 5.0)) * sz * (0.6 + 0.9 * min(t / life, 1.0)); len = w;
        } else if (uStyle == 6) {
            // Confetti: cards thrown up from the top edge, tumbling down.
            life = 1.6 + 0.6 * h(sd + 1.0);
            p0 = edgePoint(0.25 * h(sd + 2.0));
            vec2 out0 = normalize(p0 - uCoverC + vec2(1e-5));
            v0 = (out0 * 0.20 + vec2((h(sd + 3.0) - 0.5) * 0.8, 0.22 + 0.22 * h(sd + 4.0))) * (0.55 + 0.6 * st) * sp;
            acc = vec2(0.0, -1.7);
            drag = 1.3;
            w = 0.0090 * sz; len = 0.0055 * sz;
            vShape = 4; vRound = 0;
            if (uColor.w > 0.5) vBase = hue(h(sd + 9.0));
        } else if (uStyle == 7) {
            // Bubbles: rise slowly and wobble.
            life = 1.7 + 0.6 * h(sd + 1.0);
            if (k >= 24) return;
            p0 = edgePoint(h(sd + 2.0));
            v0 = (normalize(p0 - uCoverC + vec2(1e-5)) * 0.05 + vec2(0.0, 0.10 + 0.08 * h(sd + 4.0))) * sp;
            acc = vec2(0.0, 0.03);
            drag = 0.7;
            w = (0.008 + 0.012 * h(sd + 5.0)) * sz; len = w;
            vShape = 2;
        } else if (uStyle == 8) {
            // Petals: blown sideways, drifting down.
            life = 1.8 + 0.5 * h(sd + 1.0);
            if (k >= 30) return;
            p0 = edgePoint(h(sd + 2.0));
            v0 = (normalize(p0 - uCoverC + vec2(1e-5)) * 0.14 + vec2(0.10, 0.06)) * sp;
            acc = vec2(0.05, -0.07);
            drag = 0.9;
            w = 0.0160 * sz; len = 0.0090 * sz;
            vRound = 0; vShape = 1;
            vBase = mix(vBase, vec3(1.0, 0.72, 0.84), 0.45);
        } else if (uStyle == 9) {
            // Stars: thrown out, braking hard, then hanging and twinkling.
            life = 1.0 + 0.4 * h(sd + 1.0);
            if (k >= 26) return;
            p0 = edgePoint(h(sd + 2.0));
            vec2 out0 = normalize(p0 - uCoverC + vec2(1e-5));
            v0 = (out0 * (0.18 + 0.30 * st) + (vec2(h(sd + 3.0), h(sd + 4.0)) - 0.5) * 0.12) * sp;
            acc = vec2(0.0);
            drag = 3.0;
            w = 0.018 * sz * (0.6 + 0.8 * h(sd + 5.0)); len = w;
            vShape = 3;
        } else if (uStyle == 10) {
            // Snow: soft flakes over the whole frame.
            life = 2.3;
            p0 = vec2((h(sd + 2.0) - 0.5) * aspect * 1.1, 0.52 + 0.25 * h(sd + 3.0));
            v0 = vec2((h(sd + 6.0) - 0.5) * 0.06, -(0.36 + 0.22 * h(sd + 4.0))) * sp;
            acc = vec2(0.0, -0.02);
            drag = 0.0;
            w = (0.0040 + 0.0050 * h(sd + 5.0)) * sz; len = w;
        } else if (uStyle == 11) {
            // Fireworks: one shell above the square bursting into a falling sphere.
            life = 1.1 + 0.5 * h(sd + 1.0);
            float bs = uSeed[b];
            vec2 shell = uCoverC + vec2((h(fract(bs * 0.1031) * 17.0) - 0.5) * uCoverS * 1.2, uCoverS * 0.55 + 0.02);
            float ang = (fk + 0.5 * h(sd + 2.0)) / max(nAlive, 1.0) * 6.2831853;
            p0 = shell;
            v0 = vec2(cos(ang), sin(ang)) * (0.22 + 0.16 * h(sd + 3.0)) * (0.65 + 0.55 * st) * sp;
            acc = vec2(0.0, -0.32);
            drag = 1.8;
            w = 0.0034 * sz; len = 0.006 * sz;
            vRound = 0;
            if (uColor.w > 0.5) vBase = hue(h(fract(bs * 0.1031) * 23.0));
        } else if (uStyle == 12) {
            // Glitter: fine dust thrown from every edge.
            life = 0.8 + 0.5 * h(sd + 1.0);
            p0 = edgePoint(h(sd + 2.0));
            vec2 out0 = normalize(p0 - uCoverC + vec2(1e-5));
            v0 = (out0 * (0.25 + 0.35 * h(sd + 3.0)) + (vec2(h(sd + 4.0), h(sd + 6.0)) - 0.5) * 0.25) * (0.6 + 0.6 * st) * sp;
            acc = vec2(0.0, -0.10);
            drag = 2.5;
            w = 0.0060 * sz; len = w;
        } else {
            life = 0.6 + 0.6 * h(sd + 1.0);
            p0 = vec2((h(sd + 2.0) - 0.5) * aspect * 1.05, 0.52 + 0.3 * h(sd + 3.0));
            v0 = vec2(-0.05, -(1.1 + 0.8 * h(sd + 4.0))) * sp * (0.6 + 0.5 * st);
            acc = vec2(0.0, -0.4);
            drag = 0.0;
            w = 0.0016 * sz; len = 0.03 * sz;
            vRound = 0;
        }
        if (t > life) return;
        // Closed-form motion with drag (no state between frames).
        vec2 vel;
        if (drag > 0.0) {
            float e = exp(-drag * t);
            float s1 = (1.0 - e) / drag;
            pos = p0 + v0 * s1 + acc / drag * (t - s1);
            vel = v0 * e + acc / drag * (1.0 - e);
        } else {
            pos = p0 + v0 * t + 0.5 * acc * t * t;
            vel = v0 + acc * t;
        }
        if (uStyle == 2) pos.x += sin(t * 3.1 + sd) * 0.012;
        if (uStyle == 6) pos.x += sin(t * 5.0 + sd) * 0.014;
        if (uStyle == 7) pos.x += sin(t * 2.3 + sd) * 0.010;
        if (uStyle == 8) pos += vec2(sin(t * 1.9 + sd), cos(t * 1.3 + sd)) * 0.012;
        if (uStyle == 10) pos.x += sin(t * 1.7 + sd) * 0.018;
        float speed = length(vel);
        if (vShape == 4 || vShape == 1) {
            // Confetti and petals tumble instead of pointing along their path.
            float spin = (uStyle == 6 ? 7.0 : 2.2) * (h(sd + 8.0) - 0.5) * 2.0;
            dir = vec2(cos(spin * t + sd), sin(spin * t + sd));
        } else if (vRound == 0 && speed > 1e-4) {
            dir = vel / speed;
            len += clamp(speed * 0.035, 0.0, 0.06);
        }
        vLife = t / life;
        float fadeIn = uStyle == 3 ? smoothstep(0.0, 0.25, t) : 1.0;
        vAlpha = fadeIn * (1.0 - vLife) * (1.0 - vLife) * (0.65 + 0.6 * st);
        if (uStyle == 3) vAlpha *= 0.55;
        // Twinkle: stars, glitter and the end of a firework.
        if (uStyle == 9 || uStyle == 12) vAlpha *= 0.55 + 0.45 * sin(t * 19.0 + fract(sd * 0.37) * 6.2831853);
        if (uStyle == 11) vAlpha *= mix(1.0, 0.5 + 0.5 * sin(t * 23.0 + fract(sd * 0.53) * 6.2831853), smoothstep(0.5, 0.6, vLife));
        if (uStyle == 7 || uStyle == 10) vAlpha = fadeIn * (1.0 - vLife) * (0.55 + 0.4 * st);
        // Confetti and petals stay solid while they fall and fade only at the end.
        if (uStyle == 6 || uStyle == 8) vAlpha = min((1.0 - vLife * vLife * vLife) * (0.75 + 0.35 * st), 1.0);
        if (uStyle == 11 || uStyle == 12) vAlpha = min(vAlpha * 1.6, 1.0);
    }
    int ids[6] = int[6](0, 1, 2, 2, 1, 3);
    int id = ids[gl_VertexID];
    vec2 corner = vec2((id & 1) == 1 ? 1.0 : -1.0, (id & 2) == 2 ? 1.0 : -1.0);
    vec2 nrm2 = vec2(-dir.y, dir.x);
    vec2 p = pos + nrm2 * corner.x * w + dir * corner.y * len;
    vQuad = corner;
    float camS = uCamScale < 0.01 ? 1.0 : clamp(uCamScale, 0.40, 1.35);
    vec2 camP = p * camS + vec2(uCamOffset.x * aspect, uCamOffset.y);
    gl_Position = vec4(camP.x * 2.0 / aspect, camP.y * 2.0, 0.0, 1.0);
}
"""

    const val FS = """#version 300 es
precision mediump float;
precision highp int;
in vec2 vQuad;
in float vLife;
in float vAlpha;
flat in int vRound;
flat in int vShape;
flat in vec3 vBase;
uniform int uStyle;
out vec4 frag;
void main() {
    float a;
    if (vShape == 2) {
        // Bubble: a thin bright ring, a faint fill and a highlight.
        float r = length(vQuad);
        a = smoothstep(0.16, 0.0, abs(r - 0.78)) + 0.12 * step(r, 0.8);
        a += 0.6 * smoothstep(0.22, 0.0, length(vQuad - vec2(-0.35, 0.35)));
        a *= step(r, 1.0);
    } else if (vShape == 3) {
        // Four-point star with a soft core.
        vec2 q = abs(vQuad);
        a = exp(-q.x * 9.0) * exp(-q.y * 1.8) + exp(-q.y * 9.0) * exp(-q.x * 1.8);
        a = min(a + exp(-dot(q, q) * 10.0), 1.0);
        a *= 1.0 - smoothstep(0.75, 1.0, max(q.x, q.y));
    } else if (vShape == 4) {
        // Confetti card: flat colour with soft edges.
        vec2 q = abs(vQuad);
        a = smoothstep(1.0, 0.8, max(q.x, q.y));
    } else if (vRound == 1 || vShape == 1) {
        float r = length(vQuad);
        a = smoothstep(1.0, 0.0, r);
        a *= a;
    } else {
        float across = 1.0 - vQuad.x * vQuad.x;
        float head = vQuad.y * 0.5 + 0.5;
        a = across * mix(0.15, 1.0, head * head);
    }
    a *= vAlpha;
    vec3 base = vBase;
    vec3 c;
    if (uStyle == 2) {
        // Embers: hot white-yellow core cooling into the colour.
        c = mix(vec3(1.0, 0.85, 0.55), base * vec3(1.0, 0.55, 0.25) + base * 0.4, smoothstep(0.0, 0.6, vLife));
    } else if (uStyle == 3) {
        c = mix(vec3(0.75), base, 0.35);
    } else if (uStyle == 6 || uStyle == 8) {
        c = base;
    } else if (uStyle == 7) {
        c = mix(vec3(0.85, 0.95, 1.0), base, 0.35);
    } else if (uStyle == 10) {
        c = mix(vec3(1.0), base, 0.15);
    } else {
        // Hot white at birth, then the colour.
        c = mix(vec3(1.0), base, smoothstep(0.0, 0.35, vLife));
    }
    frag = vec4(c * a, a);
}
"""
}
