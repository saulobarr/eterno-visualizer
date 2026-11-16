package com.eterno.visualizer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils

/**
 * Draws the active lyric line over the finished frame (GL thread only). The
 * same renderer serves preview and export, so the text matches in the MP4.
 */
internal class LyricsOverlay {
    private var program = 0
    private var texture = 0
    private var cachedKey = ""
    private var texAspect = 4f

    fun draw(track: LyricsTrack, timeMs: Long, kick: Float, waveTime: Float, width: Int, height: Int,
             tint: FloatArray, fill: FloatArray) {
        val f = LyricsAnimator.frame(track, timeMs, kick, waveTime) ?: return
        if (f.alpha <= 0.001f) return
        if (program == 0) program = runCatching { link(VS, FS) }.getOrDefault(-1)
        if (program <= 0) return
        val key = f.text
        if (key != cachedKey || texture == 0) {
            if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
            texture = upload(f.text); cachedKey = key
        }
        val aspect = width.toFloat() / height.coerceAtLeast(1)
        val halfW = .84f * track.size.coerceIn(.6f, 1.6f).coerceAtMost(1.15f) * f.scale
        val halfH = halfW / texAspect * aspect
        val cy = 1f - 2f * (track.position.y + f.offsetY)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glUseProgram(program)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
        fun u(n: String) = GLES30.glGetUniformLocation(program, n)
        GLES30.glUniform1i(u("uTex"), 0)
        GLES30.glUniform2f(u("uCenter"), 0f, cy)
        GLES30.glUniform2f(u("uHalf"), halfW, halfH)
        GLES30.glUniform1f(u("uAlpha"), f.alpha)
        GLES30.glUniform1f(u("uReveal"), f.reveal)
        GLES30.glUniform1f(u("uGlitch"), f.glitch)
        GLES30.glUniform1f(u("uWave"), f.wave)
        GLES30.glUniform1f(u("uTime"), waveTime)
        GLES30.glUniform1f(u("uBright"), f.bright)
        GLES30.glUniform1i(u("uKaraoke"), if (track.effect == LyricEffect.KARAOKE) 1 else 0)
        GLES30.glUniform1i(u("uType"), if (track.effect == LyricEffect.TYPEWRITER) 1 else 0)
        GLES30.glUniform3f(u("uTint"), tint[0], tint[1], tint[2])
        GLES30.glUniform3f(u("uFill"), fill[0], fill[1], fill[2])
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    /** GL context lost: objects are gone with it. */
    fun reset() { program = 0; texture = 0; cachedKey = "" }

    private fun upload(text: String): Int {
        val w = 1024; val h = 256
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            color = android.graphics.Color.WHITE
            setShadowLayer(10f, 0f, 3f, android.graphics.Color.argb(200, 0, 0, 0))
        }
        // Two lines when long: split at the space nearest the middle.
        val lines = if (text.length > 26 && text.contains(' ')) {
            val mid = text.length / 2
            val cut = text.indices.filter { text[it] == ' ' }.minByOrNull { kotlin.math.abs(it - mid) } ?: mid
            listOf(text.substring(0, cut).trim(), text.substring(cut).trim())
        } else listOf(text)
        val base = if (lines.size == 1) 110f else 84f
        for ((i, line) in lines.withIndex()) {
            paint.textSize = base
            val measured = paint.measureText(line).coerceAtLeast(1f)
            paint.textSize = base * minOf(1f, (w - 70f) / measured)
            val y = if (lines.size == 1) h * .5f + paint.textSize * .35f else h * (.36f + .40f * i) + paint.textSize * .3f
            canvas.drawText(line, w / 2f, y, paint)
        }
        texAspect = w.toFloat() / h
        val ids = IntArray(1); GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        bmp.recycle()
        return ids[0]
    }

    private fun link(vs: String, fs: String): Int {
        fun shader(type: Int, src: String): Int {
            val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, src); GLES30.glCompileShader(s)
            val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES30.glGetShaderInfoLog(s) }
            return s
        }
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, shader(GLES30.GL_VERTEX_SHADER, vs))
        GLES30.glAttachShader(p, shader(GLES30.GL_FRAGMENT_SHADER, fs))
        GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetProgramInfoLog(p) }
        return p
    }

    companion object {
        const val VS = """#version 300 es
precision highp float;
uniform vec2 uCenter;
uniform vec2 uHalf;
out vec2 vUv;
void main() {
    vec2 c = vec2((gl_VertexID & 1) == 1 ? 1.0 : -1.0, (gl_VertexID & 2) == 2 ? 1.0 : -1.0);
    vUv = vec2(c.x * 0.5 + 0.5, 0.5 - c.y * 0.5);
    gl_Position = vec4(uCenter + c * uHalf, 0.0, 1.0);
}
"""
        const val FS = """#version 300 es
precision mediump float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uTex;
uniform float uAlpha;
uniform float uReveal;
uniform float uGlitch;
uniform float uWave;
uniform float uTime;
uniform float uBright;
uniform int uKaraoke;
uniform int uType;
uniform vec3 uTint;
uniform vec3 uFill;
void main() {
    vec2 uv = vUv;
    uv.y += sin(uv.x * 14.0 + uTime * 5.0) * 0.06 * uWave;
    vec4 t = texture(uTex, uv);
    if (uGlitch > 0.0) {
        t.r = texture(uTex, uv + vec2(uGlitch, 0.0)).r;
        t.b = texture(uTex, uv - vec2(uGlitch, 0.0)).b;
    }
    vec3 tint = (uKaraoke == 1 && uv.x < uReveal) ? uFill : uTint;
    float keep = (uType == 1 && uv.x > uReveal) ? 0.0 : 1.0;
    // Premultiplied texture: white text keeps the tint, the black shadow stays dark.
    frag = vec4(min(t.rgb * tint * uBright, vec3(1.0)), t.a) * (uAlpha * keep);
}
"""
    }
}
