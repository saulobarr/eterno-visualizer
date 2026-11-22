package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import org.json.JSONObject

/**
 * pixelfx sprite sheets drawn over the finished Spectrum frame. Looping effects scatter
 * sprites across the screen and advance frames by media time; one-shot effects replay
 * on each kick from the BeatSync kick age. Preview and MP4 share this pass, so the
 * frame for a given media time is the same in both.
 */
internal class SpectrumParticlePass(private val appContext: Context?) {
    private var program = 0
    private var vao = 0
    private var texture = 0
    private var loaded: SpectrumParticleEffect? = null
    private var sheet: Sheet? = null
    private val locs = IntArray(10) { -1 }

    private class Sheet(
        val frames: Int, val fps: Float, val frameW: Int, val frameH: Int,
        val columns: Int, val texW: Int, val texH: Int, val loop: Boolean,
    )

    fun resetContext() {
        program = 0; vao = 0; texture = 0; loaded = null; sheet = null
        locs.fill(-1)
    }

    fun release() {
        if (program > 0) GLES30.glDeleteProgram(program)
        if (vao > 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        if (texture > 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
        resetContext()
    }

    fun draw(effect: SpectrumParticleEffect, mediaMs: Long, kickAgeMs: Float, width: Int, height: Int) {
        if (effect == SpectrumParticleEffect.NONE || width <= 0 || height <= 0) return
        if (program == 0) program = buildProgram()
        if (program <= 0) return
        if (loaded != effect) load(effect)
        val info = sheet ?: return
        if (texture == 0) return
        if (!info.loop && kickAgeMs < 0f) return
        if (vao == 0) {
            val ids = IntArray(1)
            GLES30.glGenVertexArrays(1, ids, 0)
            vao = ids[0]
        }
        if (locs[0] < 0) {
            val names = arrayOf("uTime", "uKickAge", "uFps", "uFrames", "uCols", "uFrameSize",
                "uTexSize", "uLoop", "uSheet", "uViewport")
            names.forEachIndexed { i, n -> locs[i] = GLES30.glGetUniformLocation(program, n) }
        }
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        GLES30.glUniform1i(locs[8], 0)
        GLES30.glUniform1f(locs[0], mediaMs / 1000f)
        GLES30.glUniform1f(locs[1], kickAgeMs / 1000f)
        GLES30.glUniform1f(locs[2], info.fps)
        GLES30.glUniform1i(locs[3], info.frames)
        GLES30.glUniform1i(locs[4], info.columns)
        GLES30.glUniform2f(locs[5], info.frameW.toFloat(), info.frameH.toFloat())
        GLES30.glUniform2f(locs[6], info.texW.toFloat(), info.texH.toFloat())
        GLES30.glUniform1i(locs[7], if (info.loop) 1 else 0)
        GLES30.glUniform2f(locs[9], width.toFloat(), height.toFloat())
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLES, 0, 6, if (info.loop) LOOP_COUNT else ONE_SHOT_COUNT)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun load(effect: SpectrumParticleEffect) {
        if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
        texture = 0
        sheet = null
        loaded = effect
        val context = appContext ?: return
        try {
            val json = JSONObject(context.assets.open("fx/${effect.id}.json").use { it.bufferedReader().readText() })
            val meta = json.getJSONObject("meta").getJSONObject("pixelfx")
            val size = meta.getJSONArray("frameSize")
            val frameW = size.getInt(0)
            val frameH = size.getInt(1)
            val frames = meta.getInt("frames")
            val columns = meta.getInt("columns")
            val fps = meta.getDouble("fps").toFloat()
            val loop = meta.getBoolean("loop")
            val bitmap = context.assets.open("fx/${effect.id}.png").use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            } ?: return
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            texture = ids[0]
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            sheet = Sheet(frames, fps, frameW, frameH, columns, bitmap.width, bitmap.height, loop)
        } catch (e: Exception) {
            Log.e("EternoViz", "Particle sheet ${effect.id}: ${e.message}")
            if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
            texture = 0
        }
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
        const val LOOP_COUNT = 18
        const val ONE_SHOT_COUNT = 6

        val VERT = """
            #version 300 es
            precision highp float;
            precision highp int;
            uniform float uTime;
            uniform float uKickAge;
            uniform float uFps;
            uniform int uFrames;
            uniform int uCols;
            uniform vec2 uFrameSize;
            uniform vec2 uTexSize;
            uniform int uLoop;
            uniform vec2 uViewport;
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
                int v = gl_VertexID;
                vec2 corner = vec2(
                    (v == 1 || v == 4 || v == 5) ? 1.0 : 0.0,
                    (v == 2 || v == 3 || v == 5) ? 1.0 : 0.0);
                float scale = 0.16 + hash(i, 5u) * 0.14;
                float sizePx = min(uViewport.x, uViewport.y) * scale;
                vec2 center = vec2(hash(i, 2u), hash(i, 3u));
                float frameF;
                float alpha = 1.0;
                if (uLoop == 1) {
                    float phase = hash(i, 6u) * float(uFrames);
                    frameF = mod(floor(uTime * uFps + phase), float(uFrames));
                    center.y = fract(center.y - uTime * (0.01 + hash(i, 4u) * 0.02));
                    alpha = 0.55 + 0.45 * hash(i, 7u);
                } else {
                    float age = uKickAge - hash(i, 6u) * 0.12;
                    frameF = floor(max(age, 0.0) * uFps);
                    alpha = age < 0.0 || frameF >= float(uFrames) ? 0.0 : 1.0;
                    center = vec2(hash(i, 2u), hash(i, 3u));
                }
                float col = mod(frameF, float(uCols));
                float row = floor(frameF / float(uCols));
                vec2 frameUv = (vec2(col, row) + corner) * uFrameSize / uTexSize;
                vec2 halfSize = vec2(0.5 * sizePx * uFrameSize.x / uFrameSize.y, 0.5 * sizePx);
                vec2 p = vec2(center.x * 2.0 - 1.0, center.y * 2.0 - 1.0);
                vec2 offset = (corner * 2.0 - 1.0) * halfSize / uViewport * 2.0;
                gl_Position = vec4(p + vec2(offset.x, -offset.y), 0.0, 1.0);
                vUv = frameUv;
                vAlpha = alpha;
            }
        """.trimIndent()

        val FRAG = """
            #version 300 es
            precision mediump float;
            uniform sampler2D uSheet;
            in vec2 vUv;
            in float vAlpha;
            out vec4 outColor;
            void main() {
                vec4 c = texture(uSheet, vUv);
                if (c.a < 0.02 || vAlpha <= 0.0) discard;
                outColor = vec4(c.rgb * vAlpha, c.a * vAlpha);
            }
        """.trimIndent()
    }
}
