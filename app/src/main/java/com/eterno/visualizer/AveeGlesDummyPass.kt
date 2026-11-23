package com.eterno.visualizer

import android.opengl.GLES30
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Executes Avee DummyElement effects with their ORIGINAL GLSL (AVRX 1.1.6
 * DummyElement.onRender + remix_DummyAudioHelper):
 *  - a screen-sized quad offset by the element rect and rotated around its
 *    centre, projected with ortho(0,W,H,0) like RenderState;
 *  - u_<value> from each mvarf property (defaults from the registry);
 *  - u_time, u_timeDelta, u_resolution, u_aspectRatio, u_audio_*, u_spectrum[];
 *  - the target composition bound to u_texture with MIRRORED_REPEAT.
 * u_time is media time x timeScale (Avee accumulates frame time) so preview
 * and MP4 stay identical.
 */
internal class AveeGlesDummyPass {
    private companion object {
        const val STRIDE = 9 * 4
        val SIZES = intArrayOf(3, 2, 4)
        val OFFSETS = intArrayOf(0, 12, 20)
        /** Avee editor maxima (KuwaharaArt amount, GodraysEffect sampleCount, ZoomBlurEffect passes). */
        val LOOP_BOUND_MAX = mapOf(
            "KuwaharaArt" to mapOf("amount" to 1f),
            "GodraysEffect" to mapOf("sampleCount" to 100f),
            "ZoomBlurEffect" to mapOf("passes" to 1f))
    }
    private class Program(val id: Int) {
        val uniforms = HashMap<String, Int>()
        val attributes = HashMap<String, Int>()
        fun u(name: String) = uniforms.getOrPut(name) { GLES30.glGetUniformLocation(id, name) }
        fun a(name: String) = attributes.getOrPut(name) { GLES30.glGetAttribLocation(id, name) }
    }
    private val programs = HashMap<String, Program?>()
    private var vbo = 0
    private var vao = 0
    private val attributes = IntArray(3)
    private val emptyValues = LinkedHashMap<String, Float>()
    private val vertices: FloatBuffer = ByteBuffer.allocateDirect(4 * 9 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    private val matrix = FloatArray(16)
    private val spectrum = FloatArray(128)
    var lastError = ""
        private set

    fun resetContext() { programs.clear(); vbo = 0; vao = 0 }
    fun release() {
        for (p in programs.values) if (p != null) GLES30.glDeleteProgram(p.id)
        programs.clear()
        if (vbo > 0) GLES30.glDeleteBuffers(1, intArrayOf(vbo), 0)
        if (vao > 0) GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        vbo = 0; vao = 0
    }

    fun draw(
        node: AveeGraphNode, effect: AveeDummyEffect?, textureForComposition: (Int) -> Int,
        width: Int, height: Int, meter: AveeMeter, bands: (Int) -> FloatArray
    ): Boolean {
        if (!node.visible) return false
        val vert = node.propertyValue("shaderVertex")?.takeIf { it.isNotBlank() } ?: effect?.vertex ?: return false
        val frag = node.propertyValue("shaderFragment")?.takeIf { it.isNotBlank() } ?: effect?.fragment ?: return false
        val src = node.propertyValue("TargetImage") ?: "composition:1"
        if (!src.startsWith("composition:")) return false
        val input = textureForComposition(src.removePrefix("composition:").toIntOrNull() ?: return false)
        if (input <= 0) return false
        val program = program(vert, frag) ?: return false
        val seed = AveeVizMeasure.seedOf(node)

        // Element.measureDrawRect with the element scale (1,1): only the offset and
        // rotation reach drawFullscreenQuad(left, top).
        val w = width.toFloat(); val h = height.toFloat()
        val xf = AveeVizMeasure.transform(node, meter, width, height, 1f, 1f)
        val cx = xf.x * w; val cy = xf.y * h
        val left = cx - w * .5f; val top = cy - h * .5f
        writeQuad(left, top, w, h)
        projView(w, h, cx, cy, xf.rotationDeg)

        GLES30.glUseProgram(program.id)
        AveeVizBlendModes.apply(node.blendMode)
        GLES30.glUniformMatrix4fv(program.u("u_projView"), 1, false, matrix, 0)

        // remix_DummyAudioHelper.bindAudioAndSystemUniforms (before the values, like Avee).
        val timeScale = AveeVizMeasure.mvarFloat(node.propertyValue("timeScale"), meter, 1f, seed)
        GLES30.glUniform1f(program.u("u_time"), (meter.timeSeconds * timeScale) % 3600f)
        GLES30.glUniform1f(program.u("u_timeDelta"), AveeVizMotionBlur.FRAME_SECONDS)
        GLES30.glUniform2f(program.u("u_resolution"), w, h)
        GLES30.glUniform1f(program.u("u_aspectRatio"), w / h)
        val providerIndex = (node.propertyValue("audioProviderIndex")?.toIntOrNull() ?: 1) - 1
        val values = bands(providerIndex)
        val gain = AveeVizMeasure.mvarFloat(node.propertyValue("audioGain"), meter, 1f, seed) * 1.5f
        val n = values.size
        var peak = 0f
        for (v in values) peak = maxOf(peak, v)
        GLES30.glUniform1f(program.u("u_audio_bass"), if (n > 0) values[0] * gain else 0f)
        GLES30.glUniform1f(program.u("u_audio_mids"), if (n > 0) values[n / 2] * gain else 0f)
        GLES30.glUniform1f(program.u("u_audio_treble"), if (n > 0) values[n - 1] * gain else 0f)
        GLES30.glUniform1f(program.u("u_audio_peak"), peak * gain)
        val count = (node.propertyValue("spectrumBarsCount")?.toIntOrNull() ?: 64).coerceIn(4, 128)
        GLES30.glUniform1f(program.u("u_spectrumCount"), count.toFloat())
        for (i in 0 until count) spectrum[i] = if (n > 0) values[min(i * n / count, n - 1)] * gain else 0f
        val spectrumLocation = program.u("u_spectrum")
        if (spectrumLocation >= 0) GLES30.glUniform1fv(spectrumLocation, count, spectrum, 0)

        // DummyElement.u_values: every registry value, overridden by the theme's mvarf.
        val defaults = effect?.values ?: emptyValues
        for ((name, default) in defaults) {
            var value = AveeVizMeasure.mvarFloat(node.propertyValue(name), meter, default, seed)
            // Values that become GLSL loop bounds, held to Avee's own editor range so a
            // hand-edited theme cannot ask for thousands of taps per pixel on the phone.
            LOOP_BOUND_MAX[node.type]?.get(name)?.let { max -> value = value.coerceIn(0f, max) }
            GLES30.glUniform1f(program.u(effect?.uniformNames?.get(name) ?: "u_$name"), value)
        }

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, input)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_MIRRORED_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_MIRRORED_REPEAT)
        GLES30.glUniform1i(program.u("u_texture"), 0)

        // Own VAO: never writes attribute state into a VAO a caller left bound.
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, 4 * 9 * 4, vertices)
        attributes[0] = program.a("Position"); attributes[1] = program.a("TexCoord"); attributes[2] = program.a("Color")
        for (k in 0..2) if (attributes[k] >= 0) {
            GLES30.glEnableVertexAttribArray(attributes[k])
            GLES30.glVertexAttribPointer(attributes[k], SIZES[k], GLES30.GL_FLOAT, false, STRIDE, OFFSETS[k])
        }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        for (k in 0..2) if (attributes[k] >= 0) GLES30.glDisableVertexAttribArray(attributes[k])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
        GLES30.glBindVertexArray(0)
        // Composition targets are sampled clamped by the other passes.
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glDisable(GLES30.GL_BLEND)
        return true
    }

    /** drawRectangleWHBottom: bottom-left vertex gets uv (0,0); strip order BL, BR, TL, TR. */
    private fun writeQuad(left: Float, top: Float, w: Float, h: Float) {
        if (vbo == 0) {
            val ids = IntArray(1)
            GLES30.glGenBuffers(1, ids, 0); vbo = ids[0]
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 4 * 9 * 4, null, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            GLES30.glGenVertexArrays(1, ids, 0); vao = ids[0]
        }
        vertices.clear()
        fun v(x: Float, y: Float, u: Float, t: Float) { vertices.put(x).put(y).put(0f).put(u).put(t).put(1f).put(1f).put(1f).put(1f) }
        v(left, top + h, 0f, 0f); v(left + w, top + h, 1f, 0f); v(left, top, 0f, 1f); v(left + w, top, 1f, 1f)
        vertices.flip()
    }

    /** ortho(0,W,H,0) * T(c) * Rz(deg) * T(-c), column-major. */
    private fun projView(w: Float, h: Float, cx: Float, cy: Float, degrees: Float) {
        val r = Math.toRadians(degrees.toDouble())
        val c = cos(r).toFloat(); val s = sin(r).toFloat()
        // model: rotate around (cx, cy)
        val m00 = c; val m01 = -s; val m10 = s; val m11 = c
        val tx = cx - c * cx + s * cy; val ty = cy - s * cx - c * cy
        // ortho maps x: 0..w -> -1..1, y: 0..h -> 1..-1
        val ax = 2f / w; val ay = -2f / h
        java.util.Arrays.fill(matrix, 0f)
        matrix[0] = ax * m00; matrix[1] = ay * m10
        matrix[4] = ax * m01; matrix[5] = ay * m11
        matrix[10] = 1f
        matrix[12] = ax * tx - 1f; matrix[13] = ay * ty + 1f
        matrix[15] = 1f
    }

    /** Compile ahead of the first frame (plan change), so no frame stalls on a driver compile. */
    fun warmUp(node: AveeGraphNode, effect: AveeDummyEffect?) {
        val vert = node.propertyValue("shaderVertex")?.takeIf { it.isNotBlank() } ?: effect?.vertex ?: return
        val frag = node.propertyValue("shaderFragment")?.takeIf { it.isNotBlank() } ?: effect?.fragment ?: return
        program(vert, frag)
    }

    private fun program(vert: String, frag: String): Program? {
        val key = vert.hashCode().toString() + ":" + frag.hashCode() + ":" + frag.length
        if (programs.containsKey(key)) return programs[key]
        fun shader(type: Int, source: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, source); GLES30.glCompileShader(id)
            val ok = IntArray(1); GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] != 0) return id
            lastError = GLES30.glGetShaderInfoLog(id)
            Log.e("EternoViz", "Avee effect shader: $lastError")
            GLES30.glDeleteShader(id); return 0
        }
        val vs = shader(GLES30.GL_VERTEX_SHADER, vert)
        val fs = if (vs != 0) shader(GLES30.GL_FRAGMENT_SHADER, frag) else 0
        var result: Program? = null
        if (vs != 0 && fs != 0) {
            val p = GLES30.glCreateProgram()
            GLES30.glAttachShader(p, vs); GLES30.glAttachShader(p, fs); GLES30.glLinkProgram(p)
            val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
            if (ok[0] != 0) result = Program(p) else {
                lastError = GLES30.glGetProgramInfoLog(p); Log.e("EternoViz", "Avee effect link: $lastError")
                GLES30.glDeleteProgram(p)
            }
        }
        if (vs != 0) GLES30.glDeleteShader(vs)
        if (fs != 0) GLES30.glDeleteShader(fs)
        programs[key] = result   // failures are cached too: never recompile every frame
        return result
    }
}
