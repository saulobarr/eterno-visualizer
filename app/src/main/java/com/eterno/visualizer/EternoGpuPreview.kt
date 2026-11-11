package com.eterno.visualizer

import android.graphics.Bitmap
import android.graphics.Canvas as BitmapCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLUtils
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
    private var chromeProgram = 0
    private var logoTexture = 0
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
        chromeProgram = link(FULLSCREEN_VS, CHROME_FS)
        logoTexture = createChromeLogo()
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
            // Screen-space impact: affects the background, chrome emblem and particles together.
            // CLASSIC preserves the original spectrum-only shake for existing projects.
            val impact = engine.beat.coerceIn(0f, 1f)
            val power = s.shakeStrength.coerceIn(0f, 3f) * impact
            val wholeScene = s.shakeMode != ShakeMode.CLASSIC
            val shakeX = if (wholeScene) sin(engine.time * 89f) * power * 0.012f else 0f
            val shakeY = if (wholeScene) cos(engine.time * 73f) * power * 0.010f else 0f
            val angle = if (s.shakeMode == ShakeMode.CHAOS) sin(engine.time * 67f) * power * 0.037f
                else if (s.shakeMode == ShakeMode.IMPACT) sin(engine.time * 54f) * power * 0.012f
                else 0f
            val impactZoom = if (wholeScene) power * (if (s.shakeMode == ShakeMode.CHAOS) 0.042f else 0.026f) else 0f
            uniform2f(compositeProgram, "uShake", shakeX, shakeY)
            uniform1f(compositeProgram, "uShakeAngle", angle)
            uniform1f(compositeProgram, "uImpactZoom", impactZoom)
            uniform1f(compositeProgram, "uAspectRatio", width.toFloat() / height.coerceAtLeast(1))
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        }
        updateStats(started, System.nanoTime(), bloomB != null)
    }

    private fun drawBackground(s: VisualizerSettings) {
        val chrome = s.scene == StudioScene.CHROME_PULSE
        val program = if (chrome) chromeProgram else sceneProgram
        GLES30.glUseProgram(program)
        uniform1f(program, "uTime", engine.time)
        uniform1f(program, "uBass", engine.bass * s.bassStrength)
        uniform2f(program, "uAspect", width.toFloat(), height.toFloat())
        if (chrome) {
            uniform1f(program, "uKick", engine.beat)
            texture(2, logoTexture)
            uniform1i(program, "uLogo", 2)
        } else {
            val c = s.palette.middle
            uniform3f(program, "uAccent", c.red, c.green, c.blue)
        }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun drawGeometry(s: VisualizerSettings) {
        if (s.scene == StudioScene.CHROME_PULSE) {
            drawChromeParticles(s)
            return
        }
        geometry.clear(width, height)
        val centerX = width * 0.5f
        val centerY = height * 0.5f
        val unit = min(width, height).toFloat()
        val pulse = (engine.bass * s.bassStrength).coerceIn(0f, 1f)
        // Kick controls impact independently of the continuous bass-energy slider.
        val impact = engine.beat.coerceIn(0f, 1f)
        val shake = if (s.shakeMode == ShakeMode.CLASSIC) unit * 0.014f * s.shakeStrength * impact else 0f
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

    /** Sparse white crosses, outlines and dust. The chrome shape itself is drawn in GLSL. */
    private fun drawChromeParticles(s: VisualizerSettings) {
        geometry.clear(width, height)
        if (s.particlesEnabled) {
            val n = min(s.particleCount, if (s.quality == RenderQuality.ECO) 24 else 80)
            val white = Color.White
            val unit = min(width, height).toFloat()
            for (i in 0 until n) {
                val seed = i * 13.73f
                val x = (sin(seed * 2.11f) * .5f + .5f) * width
                val y = ((cos(seed * 1.71f) * .5f + .5f) * height -
                    engine.time * (5f + i % 5) + height * 10f) % height
                val alpha = (.14f + .13f * sin(seed + engine.time * .9f)).coerceIn(.04f, .34f)
                val size = 1.4f + i % 4
                when (i % 11) {
                    0, 1 -> {
                        geometry.beam(x - size, y, x + size, y, 1.0f, white, alpha, .12f)
                        geometry.beam(x, y - size, x, y + size, 1.0f, white, alpha, .12f)
                    }
                    2 -> {
                        val r = size * 3.2f
                        geometry.beam(x - r, y - r, x + r, y - r, 1f, white, alpha * .4f, 0f)
                        geometry.beam(x + r, y - r, x + r, y + r, 1f, white, alpha * .4f, 0f)
                        geometry.beam(x + r, y + r, x - r, y + r, 1f, white, alpha * .4f, 0f)
                        geometry.beam(x - r, y + r, x - r, y - r, 1f, white, alpha * .4f, 0f)
                    }
                    else -> geometry.dot(x, y, size * .45f, white, alpha, .10f)
                }
            }
            // Four vertical liquid streaks drift near the outer edges of the composition.
            for (i in 0 until 4) {
                val x = width * (.08f + i * .27f) + sin(engine.time * .4f + i) * unit * .06f
                val top = height * (.13f + (i % 3) * .19f)
                geometry.beam(x, top, x + sin(engine.time + i) * unit * .025f,
                    top + height * .19f, 1.4f, white, .08f, .2f)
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

    /** Generated locally: no brand/logo asset from the reference video is copied. */
    private fun createChromeLogo(): Int {
        val bitmap = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        val canvas = BitmapCanvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD_ITALIC)
            textSize = 95f
            shader = LinearGradient(0f, 45f, 0f, 170f,
                intArrayOf(android.graphics.Color.LTGRAY, android.graphics.Color.WHITE,
                    android.graphics.Color.DKGRAY, android.graphics.Color.WHITE),
                floatArrayOf(0f, .38f, .75f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawText("ETERNO", 256f, 134f, paint)
        paint.shader = null
        paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        paint.textSize = 21f
        paint.color = android.graphics.Color.LTGRAY
        canvas.drawText("C H R O M E   P U L S E", 256f, 180f, paint)
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        return id[0]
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
uniform vec2 uShake;
uniform float uShakeAngle;
uniform float uImpactZoom;
uniform float uAspectRatio;
out vec4 frag;
void main() {
    vec2 centered = vUv - 0.5;
    vec2 q = centered;
    q.x *= uAspectRatio;
    float cs = cos(uShakeAngle);
    float sn = sin(uShakeAngle);
    q = mat2(cs, sn, -sn, cs) * q / (1.0 + uImpactZoom);
    q.x /= max(0.1, uAspectRatio);
    vec2 uv = clamp(q + 0.5 + uShake, vec2(0.001), vec2(0.999));
    vec2 offset = centered * uChromatic * 4.0 * uPixel;
    vec3 scene = texture(uScene,uv).rgb;
    if (uChromatic > 0.001) {
        scene.r = texture(uScene,clamp(uv + offset, vec2(0.001), vec2(0.999))).r;
        scene.b = texture(uScene,clamp(uv - offset, vec2(0.001), vec2(0.999))).b;
    }
    vec3 bloom = texture(uBloom,uv).rgb;
    vec3 color = scene + bloom * uBloomStrength;
    float vignette = 1.0 - uVignette * 0.72 * smoothstep(0.16, 0.70, length(centered));
    color = color * vignette + vec3(uFlash);
    color = color / (1.0 + color * 0.25);
    frag = vec4(color,1.0);
}
"""

/** Monochrome liquid-metal composition inspired by the user's reference clip. */
private const val CHROME_FS = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec2 uAspect;
uniform float uTime;
uniform float uBass;
uniform float uKick;
uniform sampler2D uLogo;
out vec4 frag;
float hash(vec2 p) { return fract(sin(dot(p, vec2(127.1,311.7))) * 43758.5453); }
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f*f*(3.0-2.0*f);
    return mix(mix(hash(i), hash(i+vec2(1.0,0.0)), f.x),
               mix(hash(i+vec2(0.0,1.0)), hash(i+vec2(1.0,1.0)), f.x), f.y);
}
float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 2; ++i) {
        v += noise(p) * a;
        p *= 2.05;
        a *= 0.5;
    }
    return v;
}
void main() {
    float unit = max(1.0, min(uAspect.x, uAspect.y));
    vec2 p = (vUv - 0.5) * uAspect / unit;
    float r = length(p);
    float a = atan(p.y, p.x);
    float t = uTime;
    float smoke = fbm(p * 5.8 + vec2(sin(t*.12), -t*.10));
    float smoke2 = noise(p * 10.0 - vec2(t*.09, t*.14));
    vec3 col = vec3(0.003 + 0.038 * smoke * smoke + 0.018 * smoke2);
    col += 0.05 * exp(-r*r*5.0) * smoke;
    // Symmetric liquid chrome ring, breathing with bass and expanding on kicks.
    float wobble = 0.055*sin(5.0*a + t*1.35) * sin(3.0*a - t*.84);
    wobble += 0.022*sin(11.0*a - t*2.3);
    wobble += 0.013*sin(17.0*a + t*1.9);
    float radius = 0.275 + wobble + uBass * 0.019 + uKick * 0.075 * sin(4.0*a+t*5.0);
    float d = abs(r - radius);
    float chrome = exp(-pow(d / 0.009, 2.0));
    float edge = exp(-pow((d - 0.014) / 0.0045, 2.0));
    float steel = 0.48 + 0.52 * sin(a*9.0 + t*1.8 + r*55.0);
    col += vec3(chrome * (0.46 + steel * 0.47) + edge * (0.12 + steel*.13));
    col += vec3(exp(-d * 37.0) * (0.025 + 0.09*uKick));
    // Soft liquid filaments on the sides, with high-contrast metallic reflections.
    float xWarp = p.x + 0.09*sin(p.y*5.8+t*.8) + 0.035*sin(p.y*16.0-t*1.7);
    float side = abs(abs(xWarp) - (0.42 + 0.035*sin(p.y*4.0-t*.55)));
    float ribbon = exp(-pow(side / 0.011, 2.0));
    float ribbonHighlight = exp(-pow((side - .016) / .004, 2.0));
    col += vec3((ribbon * .32 + ribbonHighlight * .13) * (0.55 + .45*smoke));
    // Floating square outlines and fine white dust, especially at screen edges.
    vec2 cell = floor((p + vec2(1.0)) * 14.0);
    vec2 local = fract((p + vec2(1.0)) * 14.0) - .5;
    float chance = step(.945, hash(cell));
    float square = 1.0 - smoothstep(.017, .042, abs(max(abs(local.x),abs(local.y)) - .34));
    col += vec3(square * chance * .09);
    float grain = hash(vUv * uAspect + fract(t*.1));
    col += vec3((grain - .5) * .012);
    // Center remains dark; logo is rendered from an Eterno-owned texture.
    float mask = 1.0 - smoothstep(.175, .235, r);
    col *= 1.0 - .84 * mask;
    vec2 logoUv = vec2(p.x / .56 + .5, .5 - p.y / .28);
    if (logoUv.x > 0.0 && logoUv.x < 1.0 && logoUv.y > 0.0 && logoUv.y < 1.0) {
        vec4 logo = texture(uLogo, logoUv);
        col = mix(col, vec3(logo.rgb) * (0.75 + .20*uKick), logo.a);
    }
    col += vec3(uKick * .065 * exp(-pow((r-.32)/.13,2.0)));
    frag = vec4(max(col, vec3(0.0)), 1.0);
}
"""
