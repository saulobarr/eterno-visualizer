package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log

/**
 * Particles over the finished Spectrum frame. Preview and MP4 both run this pass, so
 * positions depend only on media time and the BeatSync kick level, never on frame count.
 */
internal class SpectrumParticlePass {
    private var program = 0
    private var vao = 0
    private var locTime = -1
    private var locKick = -1
    private var locMotion = -1
    private var locSize = -1
    private var locColor = -1

    fun resetContext() { program = 0; vao = 0; locTime = -1 }

    fun release() {
        if (program > 0) GLES30.glDeleteProgram(program)
        if (vao > 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        program = 0; vao = 0
    }

    fun draw(effect: SpectrumParticleEffect, mediaMs: Long, kick: Float, width: Int, height: Int) {
        if (effect == SpectrumParticleEffect.NONE || width <= 0 || height <= 0) return
        if (program == 0) program = buildProgram()
        if (program <= 0) return
        if (locTime < 0) {
            locTime = GLES30.glGetUniformLocation(program, "uTime")
            locKick = GLES30.glGetUniformLocation(program, "uKick")
            locMotion = GLES30.glGetUniformLocation(program, "uMotion")
            locSize = GLES30.glGetUniformLocation(program, "uSize")
            locColor = GLES30.glGetUniformLocation(program, "uColor")
        }
        if (vao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            vao = ids[0]
        }
        val color = colorOf(effect)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(program)
        GLES30.glUniform1f(locTime, mediaMs / 1000f)
        GLES30.glUniform1f(locKick,
            (kick * effect.intensity).coerceIn(0f, 1f))
        GLES30.glUniform1i(locMotion, motionOf(effect))
        GLES30.glUniform2f(locSize, width.toFloat(), height.toFloat())
        GLES30.glUniform3f(locColor,
            ((color shr 16) and 0xFF) / 255f, ((color shr 8) and 0xFF) / 255f, (color and 0xFF) / 255f)
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, 6, COUNT)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun motionOf(effect: SpectrumParticleEffect): Int = when (effect) {
        SpectrumParticleEffect.FIREFLIES, SpectrumParticleEffect.CAMPFIRE,
        SpectrumParticleEffect.TORCH, SpectrumParticleEffect.FOUNTAIN -> 0
        SpectrumParticleEffect.CHERRY_BLOSSOMS, SpectrumParticleEffect.CONFETTI -> 1
        SpectrumParticleEffect.AURORA, SpectrumParticleEffect.CLOUDS,
        SpectrumParticleEffect.RIPPLES -> 2
        SpectrumParticleEffect.FIREWORK_BURST -> 3
        else -> 4
    }

    private fun colorOf(effect: SpectrumParticleEffect): Int = when (effect) {
        SpectrumParticleEffect.CHAIN_LIGHTNING, SpectrumParticleEffect.PLASMA_BALL -> 0x7B68EE
        SpectrumParticleEffect.FIREWORK_BURST, SpectrumParticleEffect.CONFETTI -> 0xFFD700
        SpectrumParticleEffect.CAMPFIRE, SpectrumParticleEffect.TORCH -> 0xFF6347
        SpectrumParticleEffect.AURORA, SpectrumParticleEffect.FIREFLIES -> 0x87CEEB
        SpectrumParticleEffect.FOUNTAIN, SpectrumParticleEffect.RIPPLES -> 0x4169E1
        else -> 0xFFA500
    }

    private fun buildProgram(): Int {
        fun shader(type: Int, source: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, source)
            GLES30.glCompileShader(id)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] != 0) return id
            Log.e("EternoViz", "Spectrum particles shader: " + GLES30.glGetShaderInfoLog(id))
            GLES30.glDeleteShader(id)
            return 0
        }
        val vs = shader(GLES30.GL_VERTEX_SHADER, VERT)
        if (vs == 0) return -1
        val fs = shader(GLES30.GL_FRAGMENT_SHADER, FRAG)
        if (fs == 0) { GLES30.glDeleteShader(vs); return -1 }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vs)
        GLES30.glAttachShader(p, fs)
        GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] != 0) return p
        Log.e("EternoViz", "Spectrum particles link: " + GLES30.glGetProgramInfoLog(p))
        GLES30.glDeleteProgram(p)
        return -1
    }

    private companion object {
        const val COUNT = 36

        val VERT = """
            #version 300 es
            precision highp float;
            precision highp int;
            uniform float uTime;
            uniform float uKick;
            uniform int uMotion;
            uniform vec2 uSize;
            out vec2 vUv;
            out float vAlpha;

            uint hashU(uint i, uint salt) {
                uint h = i * 374761393u + salt * 668265263u;
                h = (h ^ (h >> 13u)) * 1274126177u;
                return h ^ (h >> 16u);
            }
            float hash(uint i, uint salt) {
                return float(hashU(i, salt) & 0xFFFFu) / 65535.0;
            }

            void main() {
                uint i = uint(gl_InstanceID);
                int corner = gl_VertexID;
                vec2 quad = vec2(corner == 0 || corner == 3 || corner == 5 ? -1.0 : 1.0,
                                 corner == 0 || corner == 1 || corner == 4 ? -1.0 : 1.0);
                float t = uTime;
                float baseX = hash(i, 2u);
                float baseY = hash(i, 3u);
                float speed = 0.04 + hash(i, 4u) * 0.08;
                float phase = hash(i, 6u) * 6.2831853;
                float minSide = min(uSize.x, uSize.y);
                float size = minSide * (0.008 + hash(i, 5u) * 0.014);
                float a = 0.45 + 0.55 * hash(i, 7u);
                vec2 p;
                if (uMotion == 0) {
                    p = vec2(baseX + sin(t * 0.8 + phase) * 0.02, fract(baseY - t * speed));
                } else if (uMotion == 1) {
                    p = vec2(baseX + sin(t * 1.3 + phase) * 0.04, fract(baseY + t * speed));
                } else if (uMotion == 2) {
                    p = vec2(fract(baseX + t * speed * 0.5), baseY + sin(t * 0.6 + phase) * 0.05);
                } else if (uMotion == 3) {
                    float ang = hash(i, 1u) * 6.2831853;
                    float age = fract(t * 1.5 + hash(i, 8u));
                    float dist = age * (0.25 + hash(i, 1u) * 0.25);
                    p = vec2(0.5 + cos(ang) * dist, 0.5 + sin(ang) * dist);
                    a *= (1.0 - age) * (0.3 + uKick);
                } else {
                    p = vec2(baseX, baseY);
                    a *= 0.25 + uKick * 0.75 + 0.1 * sin(t * 6.0 + phase);
                }
                size *= 1.0 + uKick * 0.8;
                vec2 px = p * uSize + quad * size;
                vec2 clip = vec2(px.x / uSize.x, px.y / uSize.y) * 2.0 - 1.0;
                gl_Position = vec4(clip, 0.0, 1.0);
                vUv = quad;
                vAlpha = clamp(a, 0.0, 1.0);
            }
        """.trimIndent()

        val FRAG = """
            #version 300 es
            precision mediump float;
            uniform vec3 uColor;
            in vec2 vUv;
            in float vAlpha;
            out vec4 outColor;
            void main() {
                float d = length(vUv);
                if (d > 1.0) discard;
                float falloff = 1.0 - smoothstep(0.0, 1.0, d);
                outColor = vec4(uColor, falloff * vAlpha);
            }
        """.trimIndent()
    }
}
