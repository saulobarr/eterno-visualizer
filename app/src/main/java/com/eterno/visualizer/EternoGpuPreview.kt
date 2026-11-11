package com.eterno.visualizer

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Eterno GPU Lab: renderer experimental isolado da interface Compose.
 * A API pública do renderer é apenas settings + fluxo de bandas; nenhuma View é acessada da GL thread.
 * O GLSurfaceView hospeda a prévia. A exportação futura terá um host EGL próprio reutilizando o renderer.
 */
@Composable
internal fun EternoGpuPreview(
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings,
    beatSync: BeatSyncBridge,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember(levelsFlow, beatSync) { EternoGpuRenderer(levelsFlow, beatSync) }
    val currentSettings by rememberUpdatedState(settings)
    val view = remember(renderer) {
        GLSurfaceView(context).apply {
            setEGLContextClientVersion(3)
            preserveEGLContextOnPause = true
            setRenderer(renderer)
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }
    LaunchedEffect(view, settings.quality) {
        var lastRequest = 0L
        while (coroutineContext.isActive) {
            withFrameNanos { now ->
                val fps = if (currentSettings.quality == RenderQuality.HIGH) 60 else 30
                val interval = 1_000_000_000L / fps
                if (lastRequest == 0L || now - lastRequest >= interval - 1_000_000L) {
                    lastRequest = now
                    renderer.settings = currentSettings
                    view.requestRender()
                }
            }
        }
    }
    DisposableEffect(view) {
        onDispose { view.onPause() }
    }
    Box(modifier) {
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (settings.showPerformanceHud) {
            val stats by renderer.stats.collectAsState()
            Column(
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp)
                    .background(Color(0xCC0C1420), RoundedCornerShape(8.dp)).padding(9.dp)
            ) {
                Text("GPU LAB · ${stats.fps} FPS", color = Color(0xFFB8F7D0), fontSize = 10.sp)
                Text("CPU draw p95: ${stats.cpuP95Ms} ms", color = Color.White, fontSize = 9.sp)
                Text("Bloom: ${if (stats.bloom) "ON" else "OFF"}", color = Color.White, fontSize = 9.sp)
            }
        }
    }
}

internal data class EternoRenderStats(val fps: Int = 0, val cpuP95Ms: String = "–", val bloom: Boolean = false)

internal class EternoGpuRenderer(
    private val levelsFlow: StateFlow<List<Float>>,
    private val beatSync: BeatSyncBridge
) : GLSurfaceView.Renderer {
    private val beatFrame = BeatSyncFrame()
    @Volatile var settings: VisualizerSettings = VisualizerSettings()
    val stats = MutableStateFlow(EternoRenderStats())
    private val engine = SpectrumEngine()
    private val geometry = GpuGeometry()
    private var width = 1
    private var height = 1
    private var sceneProgram = 0
    private var barsProgram = 0
    private var blurProgram = 0
    private var compositeProgram = 0
    private var vbo = 0
    private var vao = 0
    private var scene: GpuTarget? = null
    private var bloomA: GpuTarget? = null
    private var bloomB: GpuTarget? = null
    private var buffer: FloatBuffer = ByteBuffer.allocateDirect(100_000 * 4)
        .order(ByteOrder.nativeOrder()).asFloatBuffer()
    private var lastFrameNs = 0L
    private var statsStartNs = 0L
    private var frameCounter = 0
    private val drawTimes = FloatArray(180)
    private var drawCount = 0
    private var lastScale = -1f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        sceneProgram = link(FULLSCREEN_VS, BACKGROUND_FS)
        barsProgram = link(BARS_VS, BARS_FS)
        blurProgram = link(FULLSCREEN_VS, BLUR_FS)
        compositeProgram = link(FULLSCREEN_VS, COMPOSITE_FS)
        val ids = IntArray(1)
        GLES30.glGenVertexArrays(1, ids, 0)
        vao = ids[0]
        GLES30.glBindVertexArray(vao)
        GLES30.glGenBuffers(1, ids, 0)
        vbo = ids[0]
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, 100_000 * 4, null, GLES30.GL_STREAM_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 6 * 4, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 6 * 4, 2 * 4)
        GLES30.glBindVertexArray(0)
        // O contexto EGL pode ter sido recriado; não reutilizar IDs de texturas antigos.
        scene = null; bloomA = null; bloomB = null; lastScale = -1f
        lastFrameNs = 0L
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        lastScale = -1f
    }

    override fun onDrawFrame(gl: GL10?) {
        val started = System.nanoTime()
        val s = settings
        val dt = if (lastFrameNs == 0L) 1f / 30f
            else ((started - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
        lastFrameNs = started
        engine.update(levelsFlow.value, s, dt)
        if (s.beatSyncEnabled && beatSync.sample(s.beatSyncSensitivity, s.beatSyncOffsetMs, beatFrame)) {
            engine.applyBeatSync(beatFrame, s.beatSyncImpact)
        }
        val scale = when (s.quality) {
            RenderQuality.ECO -> 0.65f
            RenderQuality.BALANCED -> 0.80f
            RenderQuality.HIGH -> 1.0f
        }
        if (scale != lastScale) {
            rebuildTargets(scale)
            lastScale = scale
        }
        val target = scene
        if (target != null) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.fbo)
            GLES30.glViewport(0, 0, target.w, target.h)
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
        }
        GLES30.glDisable(GLES30.GL_BLEND)
        drawBackground(s)
        drawGeometry(s)
        if (target != null) {
            val a = bloomA
            val b = bloomB
            if (a != null && b != null) {
                blurPass(target.texture, a, 1f / a.w, 0f, threshold = 1)
                blurPass(a.texture, b, 0f, 1f / b.h, threshold = 0)
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
            GLES30.glDisable(GLES30.GL_BLEND)
            GLES30.glUseProgram(compositeProgram)
            texture(0, target.texture)
            texture(1, b?.texture ?: target.texture)
            uniform1i(compositeProgram, "uScene", 0)
            uniform1i(compositeProgram, "uBloom", 1)
            uniform1f(compositeProgram, "uBloomStrength", if (b != null) s.glowStrength * 0.9f else 0f)
            uniform1f(compositeProgram, "uChromatic", s.chromaticStrength)
            uniform1f(compositeProgram, "uVignette", s.vignetteStrength)
            uniform1f(compositeProgram, "uFlash", engine.beat * s.flashStrength * 0.09f)
            uniform2f(compositeProgram, "uPixel", 1f / width, 1f / height)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        updateStats(started, System.nanoTime(), bloomB != null)
    }

    private fun drawBackground(s: VisualizerSettings) {
        GLES30.glUseProgram(sceneProgram)
        uniform1f(sceneProgram, "uTime", engine.time)
        uniform1f(sceneProgram, "uBass", engine.bass * s.bassStrength)
        val c = s.palette.middle
        uniform3f(sceneProgram, "uAccent", c.red, c.green, c.blue)
        uniform2f(sceneProgram, "uAspect", width.toFloat(), height.toFloat())
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawGeometry(s: VisualizerSettings) {
        geometry.clear(width, height)
        val centerX = width * 0.5f
        val centerY = height * 0.5f
        val unit = min(width, height).toFloat()
        val pulse = (engine.bass * s.bassStrength).coerceIn(0f, 1f)
        // Kick controls impact independently of the continuous bass-energy slider.
        val impact = engine.beat.coerceIn(0f, 1f)
        val shake = unit * 0.014f * s.shakeStrength * impact
        val cx = centerX + sin(engine.time * 37f) * shake
        val cy = centerY + cos(engine.time * 31f) * shake * 0.7f
        val zoom = 1f + s.zoomStrength * pulse * 0.085f
        val count = min(s.barCount, when (s.quality) {
            RenderQuality.ECO -> 64
            RenderQuality.BALANCED -> 112
            RenderQuality.HIGH -> 192
        }).coerceAtLeast(16)
        val colorA = s.palette.top
        val colorB = s.palette.middle
        val colorC = s.palette.bottom
        val baseRadius = unit * 0.5f * s.radius.coerceIn(.22f, .70f) * zoom
        val reachMax = (unit * .49f - baseRadius).coerceAtLeast(3f)
        val thickness = max(1.3f, (2f * PI.toFloat() * baseRadius / count) * s.thickness)
        val glow = s.glowStrength
        val segments = if (s.quality == RenderQuality.ECO) 72 else 120
        if (s.style != SpectrumStyle.LINEAR && s.style != SpectrumStyle.MIRROR) {
            for (i in 0 until segments) {
                val a = i * (2f * PI.toFloat() / segments)
                val b = (i + 1) * (2f * PI.toFloat() / segments)
                geometry.beam(cx + cos(a) * baseRadius, cy + sin(a) * baseRadius,
                    cx + cos(b) * baseRadius, cy + sin(b) * baseRadius,
                    max(1f, thickness * .22f), colorB, .20f, glow * .15f)
            }
        }
        for (i in 0 until count) {
            val fraction = i.toFloat() / count
            val level = engine.level((fraction * (count - 1)).toInt().coerceIn(0, count - 1))
            val color = if (fraction < .5f) colorA else colorC
            if (s.style == SpectrumStyle.LINEAR || s.style == SpectrumStyle.MIRROR) {
                val source = if (s.style == SpectrumStyle.MIRROR) {
                    if (i < count / 2) i * 2 else (count - 1 - i) * 2
                } else i
                val v = engine.level((source.toFloat() / count * (count - 1)).toInt().coerceIn(0, count - 1))
                val x = (i + .5f) * width / count
                val half = (0.015f + v * v * .985f) * height * .39f * zoom
                geometry.beam(x, cy - half, x, cy + half,
                    max(1f, width.toFloat() / count * s.thickness), color, .9f, glow)
                continue
            }
            val angle = (2f * PI.toFloat() * fraction) - PI.toFloat() / 2f
            val dx = cos(angle)
            val dy = sin(angle)
            val reach = 3f + level * level * reachMax * .95f
            when (s.style) {
                SpectrumStyle.WAVE -> {
                    val next = (i + 1) % count
                    val nextAngle = (2f * PI.toFloat() * next / count) - PI.toFloat() / 2f
                    val nextReach = 3f + engine.level((next.toFloat() / count * (count - 1)).toInt()) * reachMax * .76f
                    val r = baseRadius + reach * .75f
                    val rn = baseRadius + nextReach
                    geometry.beam(cx + dx * r, cy + dy * r,
                        cx + cos(nextAngle) * rn, cy + sin(nextAngle) * rn,
                        max(2f, thickness * .55f), color, .86f, glow)
                }
                SpectrumStyle.ORBIT -> {
                    val r = baseRadius + reach
                    geometry.dot(cx + dx * r, cy + dy * r,
                        max(1.8f, thickness * .50f), color, .92f, glow)
                }
                else -> {
                    val inner = if (s.style == SpectrumStyle.RING) baseRadius - reach * .3f else baseRadius
                    val outer = if (s.style == SpectrumStyle.RING) baseRadius + reach * .7f else baseRadius + reach
                    geometry.beam(cx + dx * inner, cy + dy * inner,
                        cx + dx * outer, cy + dy * outer,
                        thickness, color, .92f, glow)
                }
            }
        }
        if (s.particlesEnabled) {
            val particleCount = min(s.particleCount, if (s.quality == RenderQuality.ECO) 24 else 96)
            for (i in 0 until particleCount) {
                val seed = i * 11.317f
                val x = ((sin(seed * 2.1f) * 0.5f + .5f) * width + sin(engine.time * .37f + seed) * unit * .03f)
                val y = ((cos(seed * 1.7f) * .5f + .5f) * height - engine.time * (7f + i % 7) % height + height) % height
                val alpha = (.20f + .20f * sin(engine.time + seed)).coerceIn(.04f, .42f)
                geometry.dot(x, y, 1.0f + i % 3, colorB, alpha, glow * .25f)
            }
        }
        geometry.upload(buffer)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(barsProgram)
        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geometry.floatCount * 4, buffer, GLES30.GL_STREAM_DRAW)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, geometry.vertexCount)
        GLES30.glBindVertexArray(0)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun blurPass(sourceTexture: Int, target: GpuTarget, dx: Float, dy: Float, threshold: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target.fbo)
        GLES30.glViewport(0, 0, target.w, target.h)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(blurProgram)
        texture(0, sourceTexture)
        uniform1i(blurProgram, "uTexture", 0)
        uniform2f(blurProgram, "uStep", dx, dy)
        uniform1i(blurProgram, "uThreshold", threshold)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun rebuildTargets(scale: Float) {
        scene?.destroy(); bloomA?.destroy(); bloomB?.destroy()
        val w = min(900, max(16, (width * scale).toInt()))
        val h = min(900, max(16, (height * scale).toInt()))
        scene = GpuTarget.create(w, h)
        bloomA = GpuTarget.create(max(8, w / 2), max(8, h / 2))
        bloomB = GpuTarget.create(max(8, w / 2), max(8, h / 2))
        if (scene == null || bloomA == null || bloomB == null) {
            Log.w("EternoGPU", "FBO incompleto: usando fallback sem bloom")
            scene?.destroy(); bloomA?.destroy(); bloomB?.destroy()
            scene = null; bloomA = null; bloomB = null
        }
    }

    private fun updateStats(start: Long, end: Long, bloom: Boolean) {
        val ms = (end - start) / 1_000_000f
        drawTimes[drawCount % drawTimes.size] = ms
        drawCount++
        frameCounter++
        if (statsStartNs == 0L) statsStartNs = start
        val elapsed = end - statsStartNs
        if (elapsed >= 1_000_000_000L) {
            val n = min(drawCount, drawTimes.size)
            val values = FloatArray(n) { drawTimes[it] }
            values.sort()
            val p95 = values[(n * .95f).toInt().coerceIn(0, n - 1)]
            stats.value = EternoRenderStats(
                fps = (frameCounter * 1_000_000_000L / elapsed).toInt(),
                cpuP95Ms = "%.1f".format(java.util.Locale.US, p95),
                bloom = bloom
            )
            statsStartNs = end
            frameCounter = 0
            drawCount = 0
        }
    }

    private fun texture(unit: Int, tex: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
    }
    private fun uniform1f(p: Int, name: String, value: Float) =
        GLES30.glUniform1f(GLES30.glGetUniformLocation(p, name), value)
    private fun uniform1i(p: Int, name: String, value: Int) =
        GLES30.glUniform1i(GLES30.glGetUniformLocation(p, name), value)
    private fun uniform2f(p: Int, name: String, x: Float, y: Float) =
        GLES30.glUniform2f(GLES30.glGetUniformLocation(p, name), x, y)
    private fun uniform3f(p: Int, name: String, x: Float, y: Float, z: Float) =
        GLES30.glUniform3f(GLES30.glGetUniformLocation(p, name), x, y, z)

    private fun link(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val shader = GLES30.glCreateShader(type)
            GLES30.glShaderSource(shader, src)
            GLES30.glCompileShader(shader)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                val log = GLES30.glGetShaderInfoLog(shader)
                GLES30.glDeleteShader(shader)
                error("Shader GPU inválido: $log")
            }
            return shader
        }
        val vert = compile(GLES30.GL_VERTEX_SHADER, vs)
        val frag = compile(GLES30.GL_FRAGMENT_SHADER, fs)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, vert)
        GLES30.glAttachShader(p, frag)
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        GLES30.glDeleteShader(vert); GLES30.glDeleteShader(frag)
        if (ok[0] == 0) error("Falha no link GLSL: ${GLES30.glGetProgramInfoLog(p)}")
        return p
    }
}

private class GpuGeometry {
    private val values = FloatArray(100_000)
    private var cursor = 0
    private var w = 1f
    private var h = 1f
    val vertexCount: Int get() = cursor / 6
    val floatCount: Int get() = cursor
    fun clear(width: Int, height: Int) { cursor = 0; w = width.toFloat(); h = height.toFloat() }
    private fun vertex(x: Float, y: Float, color: Color, alpha: Float) {
        if (cursor + 6 > values.size) return
        values[cursor++] = x * 2f / w - 1f
        values[cursor++] = 1f - y * 2f / h
        values[cursor++] = color.red
        values[cursor++] = color.green
        values[cursor++] = color.blue
        values[cursor++] = alpha
    }
    private fun quad(
        ax: Float, ay: Float, bx: Float, by: Float,
        cx: Float, cy: Float, dx: Float, dy: Float,
        color: Color, alpha: Float
    ) {
        vertex(ax, ay, color, alpha); vertex(bx, by, color, alpha); vertex(cx, cy, color, alpha)
        vertex(ax, ay, color, alpha); vertex(cx, cy, color, alpha); vertex(dx, dy, color, alpha)
    }
    private fun segment(x1: Float, y1: Float, x2: Float, y2: Float, thick: Float, color: Color, alpha: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
        val nx = -dy / length * thick * .5f
        val ny = dx / length * thick * .5f
        quad(x1 + nx, y1 + ny, x2 + nx, y2 + ny,
            x2 - nx, y2 - ny, x1 - nx, y1 - ny, color, alpha)
    }
    fun beam(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float,
             color: Color, alpha: Float, glow: Float) {
        if (glow > .01f) {
            segment(x1, y1, x2, y2, thickness * 4.0f, color, glow * .055f)
            segment(x1, y1, x2, y2, thickness * 2.2f, color, glow * .13f)
        }
        segment(x1, y1, x2, y2, thickness, color, alpha)
    }
    fun dot(x: Float, y: Float, radius: Float, color: Color, alpha: Float, glow: Float) {
        beam(x - radius, y, x + radius, y, radius * 1.8f, color, alpha, glow)
    }
    fun upload(buffer: FloatBuffer) {
        buffer.clear()
        buffer.put(values, 0, cursor)
        buffer.flip()
    }
}

private class GpuTarget(val fbo: Int, val texture: Int, val w: Int, val h: Int) {
    fun destroy() {
        GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
    }
    companion object {
        fun create(w: Int, h: Int): GpuTarget? {
            val tex = IntArray(1)
            val fb = IntArray(1)
            GLES30.glGenTextures(1, tex, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0,
                GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
            GLES30.glGenFramebuffers(1, fb, 0)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fb[0])
            GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_TEXTURE_2D, tex[0], 0)
            val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            if (!complete) {
                GLES30.glDeleteFramebuffers(1, fb, 0)
                GLES30.glDeleteTextures(1, tex, 0)
                return null
            }
            return GpuTarget(fb[0], tex[0], w, h)
        }
    }
}

private const val FULLSCREEN_VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    vec2 p = vec2((gl_VertexID & 1) == 0 ? -1.0 : 1.0, gl_VertexID < 2 ? -1.0 : 1.0);
    vUv = p * 0.5 + 0.5;
    gl_Position = vec4(p, 0.0, 1.0);
}
"""
private const val BARS_VS = """#version 300 es
layout(location=0) in vec2 aPosition;
layout(location=1) in vec4 aColor;
out vec4 vColor;
void main() { vColor = aColor; gl_Position = vec4(aPosition, 0.0, 1.0); }
"""
private const val BARS_FS = """#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 frag;
void main() { frag = vColor; }
"""
private const val BACKGROUND_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec3 uAccent;
uniform vec2 uAspect;
uniform float uTime;
uniform float uBass;
out vec4 frag;
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
void main() {
    vec2 uv = vUv - 0.5;
    uv.x *= uAspect.x / max(1.0,uAspect.y);
    float r = length(uv);
    float aura = exp(-r*r*8.0) * (0.15 + 0.15 * uBass);
    float halo = exp(-pow(abs(r - 0.26),2.0)*450.0) * 0.06;
    vec3 bg = mix(vec3(0.011,0.018,0.043), vec3(0.025,0.028,0.064), vUv.y);
    bg += uAccent * (aura + halo);
    float star = step(0.9987, hash(floor(vUv * 280.0)));
    float twinkle = 0.5 + 0.5*sin(uTime*0.9 + hash(floor(vUv*280.0))*6.28);
    bg += vec3(star * twinkle * 0.18);
    bg += (hash(vUv * 900.0 + fract(uTime*0.1)) - 0.5) * 0.009;
    frag = vec4(bg,1.0);
}
"""
private const val BLUR_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uTexture;
uniform vec2 uStep;
uniform int uThreshold;
out vec4 frag;
vec3 source(vec2 uv) {
    vec3 c = texture(uTexture,uv).rgb;
    return uThreshold == 1 ? max(c - vec3(0.15), vec3(0.0)) : c;
}
void main() {
    vec3 c = source(vUv) * 0.227027;
    c += source(vUv + uStep * 1.384615) * 0.316216;
    c += source(vUv - uStep * 1.384615) * 0.316216;
    c += source(vUv + uStep * 3.230769) * 0.070270;
    c += source(vUv - uStep * 3.230769) * 0.070270;
    frag = vec4(c,1.0);
}
"""
private const val COMPOSITE_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uBloomStrength;
uniform float uChromatic;
uniform float uVignette;
uniform float uFlash;
uniform vec2 uPixel;
out vec4 frag;
void main() {
    vec2 centered = vUv - 0.5;
    vec2 offset = centered * uChromatic * 4.0 * uPixel;
    vec3 scene = texture(uScene,vUv).rgb;
    if (uChromatic > 0.001) {
        scene.r = texture(uScene,vUv + offset).r;
        scene.b = texture(uScene,vUv - offset).b;
    }
    vec3 bloom = texture(uBloom,vUv).rgb;
    vec3 color = scene + bloom * uBloomStrength;
    float vignette = 1.0 - uVignette * 0.72 * smoothstep(0.16, 0.70, length(centered));
    color = color * vignette + vec3(uFlash);
    color = color / (1.0 + color * 0.25);
    frag = vec4(color,1.0);
}
"""
