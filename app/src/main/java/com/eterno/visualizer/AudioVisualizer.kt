package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.flow.StateFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Eterno Visual Engine v1: um frame clock, um estado do espectro e um Canvas. */
@Composable
fun AudioVisualizer(
    modifier: Modifier = Modifier,
    levelsFlow: StateFlow<List<Float>>,
    settings: VisualizerSettings = VisualizerSettings()
) {
    val engine = remember { SpectrumEngine() }
    // StateFlow é lido a cada frame, sem recompor toda a interface nas capturas FFT.
    val activeSettings by rememberUpdatedState(settings)
    var drawTick by remember { mutableIntStateOf(0) }
    val colors = settings.artPalette()
    val geometry = remember(settings.barCount, settings.quality, colors) {
        SpectrumGeometry(renderBarCount(settings), colors)
    }
    val particles = remember { ParticlePattern() }

    LaunchedEffect(engine, levelsFlow) {
        var lastUpdated = 0L
        while (coroutineContext.isActive) {
            withFrameNanos { now ->
                // 30 FPS estáveis costumam ser preferíveis a 60 FPS com quadros perdidos.
                // O perfil Máximo preserva os 60 FPS para dispositivos mais rápidos.
                val fpsLimit = if (activeSettings.quality == RenderQuality.HIGH) 60 else 30
                val interval = 1_000_000_000L / fpsLimit
                if (lastUpdated == 0L || now - lastUpdated >= interval - 1_000_000L) {
                    val dt = if (lastUpdated == 0L) 1f / fpsLimit
                        else ((now - lastUpdated) / 1_000_000_000f).coerceAtMost(0.05f)
                    lastUpdated = now
                    engine.update(levelsFlow.value, activeSettings, dt)
                    drawTick++
                }
            }
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        // Leitura deliberadamente na fase de desenho: não recompõe controles a cada frame.
        drawTick
        val palette = settings.artPalette()
        val middle = Offset(size.width / 2f, size.height / 2f)
        val unit = min(size.width, size.height)
        val impact = (engine.beat * settings.bassStrength).coerceIn(0f, 1f)
        val pulse = (engine.bass * settings.bassStrength).coerceIn(0f, 1f)
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFF060912), Color(0xFF0B101C), Color(0xFF06080F))
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.middle.copy(alpha = 0.09f + pulse * 0.08f), Color.Transparent),
                center = middle, radius = unit * 0.70f
            ),
            radius = unit * 0.70f,
            center = middle
        )

        if (settings.particlesEnabled) {
            drawParticles(engine, settings, impact, particles)
        }
        val shake = unit * 0.014f * settings.shakeStrength * impact
        val offsetX = sin(engine.time * 37f).toFloat() * shake
        val offsetY = cos(engine.time * 31f).toFloat() * shake * 0.70f
        val zoom = 1f + settings.zoomStrength * pulse * 0.085f

        withTransform({
            translate(left = offsetX, top = offsetY)
            scale(scaleX = zoom, scaleY = zoom, pivot = middle)
        }) {
            drawSpectrum(engine, settings, pulse, geometry)
        }

        if (settings.vignetteStrength > 0f) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.Transparent,
                        Color.Black.copy(alpha = settings.vignetteStrength.coerceIn(0f, 1f) * 0.68f)
                    ),
                    center = middle, radius = unit * 0.89f
                )
            )
        }
        // Flash intencionalmente limitado para evitar piscadas excessivas.
        if (settings.flashStrength > 0f && engine.beat > 0.035f) {
            drawRect(
                color = palette.top,
                alpha = (engine.beat * settings.flashStrength * 0.13f).coerceIn(0f, 0.10f)
            )
        }
    }
}

private fun DrawScope.drawSpectrum(
    engine: SpectrumEngine,
    settings: VisualizerSettings,
    pulse: Float,
    geometry: SpectrumGeometry
) {
    val count = geometry.count
    val center = Offset(size.width / 2f, size.height / 2f)
    val unit = min(size.width, size.height)
    val palette = settings.artPalette()
    if (settings.style == SpectrumStyle.LINEAR || settings.style == SpectrumStyle.MIRROR) {
        val step = size.width / count
        val halfHeight = size.height * 0.39f
        for (index in 0 until count) {
            val source = if (settings.style == SpectrumStyle.MIRROR) {
                if (index < count / 2) index * 2 else (count - 1 - index) * 2
            } else index
            val level = engine.level(source.coerceIn(0, count - 1))
            val x = (index + .5f) * step
            val height = (0.015f + level * level * 0.985f) * halfHeight * (1f + pulse * 0.3f)
            val color = geometry.colors[index]
            val start = Offset(x, center.y - height)
            val end = Offset(x, center.y + height)
            drawNeonLine(start, end, color, step * settings.thickness, settings)
        }
        return
    }

    val radius = unit * 0.5f * settings.radius.coerceIn(0.22f, 0.70f) * (1f + pulse * 0.09f)
    val free = (unit * .49f - radius).coerceAtLeast(1f)
    val stepWidth = 2f * PI.toFloat() * radius / count
    val stroke = (stepWidth * settings.thickness).coerceIn(1f, unit * 0.022f)
    val base = palette.middle

    drawCircle(
        color = base.copy(alpha = 0.09f + settings.glowStrength * 0.11f),
        radius = radius, center = center, style = Stroke(width = stroke * 2.0f)
    )
    drawCircle(
        color = base.copy(alpha = 0.38f), radius = radius,
        center = center, style = Stroke(width = max(1f, stroke * 0.21f))
    )

    when (settings.style) {
        SpectrumStyle.WAVE -> drawWave(engine, settings, center, radius, free, geometry)
        SpectrumStyle.ORBIT -> {
            for (i in 0 until count) {
                val level = engine.level(i)
                val dist = radius + level * free * 0.83f
                val dot = Offset(center.x + geometry.cosines[i] * dist,
                    center.y + geometry.sines[i] * dist)
                val color = geometry.colors[i]
                if (settings.glowStrength > 0f) {
                    drawCircle(color.copy(alpha = 0.13f * settings.glowStrength),
                        radius = stroke * (1.4f + settings.glowStrength), center = dot)
                }
                drawCircle(color, radius = max(0.85f, stroke * (0.32f + level * 0.34f)), center = dot)
            }
        }
        else -> {
            for (i in 0 until count) {
                val dx = geometry.cosines[i]
                val dy = geometry.sines[i]
                val level = engine.level(i)
                val reach = (4f + level * level * free * .95f).coerceAtMost(free)
                val fromRadius = if (settings.style == SpectrumStyle.RING) radius - reach * 0.30f else radius
                val toRadius = if (settings.style == SpectrumStyle.RING) radius + reach * 0.70f else radius + reach
                val start = Offset(center.x + dx * fromRadius, center.y + dy * fromRadius)
                val end = Offset(center.x + dx * toRadius, center.y + dy * toRadius)
                val color = geometry.colors[i]
                drawNeonLine(start, end, color, stroke, settings)
            }
        }
    }
}

private fun DrawScope.drawWave(
    engine: SpectrumEngine,
    settings: VisualizerSettings,
    center: Offset,
    radius: Float,
    free: Float,
    geometry: SpectrumGeometry
) {
    val count = geometry.count
    val path = Path()
    fun pointAt(index: Int): Offset {
        val i = index % count
        // Ondulação com relevo mínimo, perceptível mesmo entre beats.
        val r = radius + free * (0.035f + engine.level(i) * 0.75f)
        return Offset(center.x + geometry.cosines[i] * r,
            center.y + geometry.sines[i] * r)
    }
    val last = pointAt(count - 1)
    val first = pointAt(0)
    path.moveTo((last.x + first.x) / 2f, (last.y + first.y) / 2f)
    for (i in 0 until count) {
        val p = pointAt(i)
        val next = pointAt(i + 1)
        path.quadraticBezierTo(p.x, p.y, (p.x + next.x) / 2f, (p.y + next.y) / 2f)
    }
    path.close()
    val color = settings.artPalette().middle
    if (settings.trailStrength > 0f) {
        drawPath(
            path, color = color.copy(alpha = settings.trailStrength * 0.08f),
            style = Stroke(width = 11f + settings.trailStrength * 12f)
        )
    }
    if (settings.glowStrength > 0f) {
        drawPath(
            path, color = color.copy(alpha = settings.glowStrength * 0.2f),
            style = Stroke(width = 5f + settings.glowStrength * 9f)
        )
    }
    drawPath(path, color = settings.artPalette().top.copy(alpha = 0.92f), style = Stroke(width = 2.8f))
}

private fun DrawScope.drawNeonLine(
    start: Offset,
    end: Offset,
    color: Color,
    width: Float,
    settings: VisualizerSettings
) {
    val stroke = max(1f, width)
    if (settings.quality != RenderQuality.ECO && settings.trailStrength > 0f) {
        val shift = 3f + settings.trailStrength * 7f
        drawLine(
            color.copy(alpha = settings.trailStrength * .13f),
            start = Offset(start.x - shift, start.y + shift),
            end = Offset(end.x - shift, end.y + shift),
            strokeWidth = stroke * 1.65f, cap = StrokeCap.Round
        )
    }
    if (settings.glowStrength > 0f) {
        drawLine(
            color.copy(alpha = settings.glowStrength * 0.20f),
            start = start, end = end,
            strokeWidth = stroke * (1.7f + settings.glowStrength * 1.8f),
            cap = StrokeCap.Round
        )
    }
    if (settings.quality != RenderQuality.ECO && settings.chromaticStrength > 0f) {
        val offset = settings.chromaticStrength * 6f
        drawLine(Color(0xFFFF547A).copy(alpha = settings.chromaticStrength * .34f),
            start + Offset(-offset, 0f), end + Offset(-offset, 0f),
            strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(Color(0xFF59D8FF).copy(alpha = settings.chromaticStrength * .34f),
            start + Offset(offset, 0f), end + Offset(offset, 0f),
            strokeWidth = stroke, cap = StrokeCap.Round)
    }
    drawLine(color = color, start = start, end = end,
        strokeWidth = stroke, cap = StrokeCap.Round)
}

private fun DrawScope.drawParticles(
    engine: SpectrumEngine,
    settings: VisualizerSettings,
    beat: Float,
    particles: ParticlePattern
) {
    val limit = when (settings.quality) {
        RenderQuality.ECO -> min(18, settings.particleCount)
        RenderQuality.BALANCED -> min(48, settings.particleCount)
        RenderQuality.HIGH -> settings.particleCount
    }.coerceIn(0, 96)
    for (i in 0 until limit) {
        val x = particles.x[i] * size.width
        val speed = particles.speed[i]
        var vertical = (particles.y[i] - engine.time * speed) % 1f
        if (vertical < 0f) vertical += 1f
        val y = vertical * size.height
        val alpha = (.11f + particles.alpha[i] * .42f + beat * .16f).coerceAtMost(.65f)
        val radius = 0.65f + particles.radius[i] * 1.8f + beat * 0.65f
        val color = if (i % 4 == 0) settings.artPalette().bottom else settings.artPalette().middle
        drawCircle(color.copy(alpha = alpha), radius = radius, center = Offset(x, y))
    }
}

/** Geometria e cores são calculadas quando o usuário muda a configuração, nunca por frame. */
private class SpectrumGeometry(val count: Int, palette: StudioArtPalette) {
    val cosines = FloatArray(count)
    val sines = FloatArray(count)
    val colors = Array(count) { i -> paletteAt(palette, i.toFloat() / count) }

    init {
        for (i in 0 until count) {
            val angle = (2.0 * PI * i / count - PI / 2).toFloat()
            cosines[i] = cos(angle)
            sines[i] = sin(angle)
        }
    }
}

/** Sementes de partículas fixas; evita 5 funções trigonométricas por partícula em cada frame. */
private class ParticlePattern {
    val x = FloatArray(96)
    val y = FloatArray(96)
    val speed = FloatArray(96)
    val alpha = FloatArray(96)
    val radius = FloatArray(96)

    init {
        for (i in 0 until 96) {
            val seed = (i + 1).toFloat()
            x[i] = noise(seed * 12.31f)
            y[i] = noise(seed * 5.71f)
            speed[i] = .014f + noise(seed * 2.77f) * .055f
            alpha[i] = noise(seed * 11.07f)
            radius[i] = noise(seed * 18.3f)
        }
    }
}

private fun paletteAt(p: StudioArtPalette, t: Float): Color {
    val value = t.coerceIn(0f, 1f)
    return if (value < .5f) lerp(p.top, p.middle, value * 2f)
        else lerp(p.middle, p.bottom, (value - .5f) * 2f)
}

private fun noise(value: Float): Float {
    val a = sin(value * 12.9898f).toFloat() * 43758.5453f
    return a - kotlin.math.floor(a)
}
