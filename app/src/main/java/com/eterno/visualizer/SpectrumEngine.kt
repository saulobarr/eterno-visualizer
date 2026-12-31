package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Orçamento de geometria por perfil: evita desenhar 192 barras em modo leve. */
internal fun renderBarCount(s: VisualizerSettings): Int =
    s.barCount.coerceIn(16, when (s.quality) {
        RenderQuality.ECO -> 64
        RenderQuality.BALANCED -> 112
        RenderQuality.HIGH -> 192
    })

/**
 * Atualiza 192 amplitudes num único loop de frames, em vez de criar
 * uma animação Compose para cada barra. Não faz alocações por barra.
 * Os dados de entrada já são as 64 bandas produzidas pelo AudioAnalyzer.
 */
internal class SpectrumEngine {
    private val amplitudes = FloatArray(192)
    private var bassAverage = 0f
    private var spectrumImpact = 0f

    var bass: Float = 0f
        private set
    var beat: Float = 0f
        private set
    var kickAgeMs: Float = -1f
        private set
    var kickConfidence: Float = 0f
        private set
    var time: Float = 0f
        private set

    fun level(index: Int): Float {
        val base = amplitudes[index.coerceIn(0, amplitudes.lastIndex)]
        return (base * (1f + spectrumImpact * 1.45f) + spectrumImpact * .055f).coerceIn(0f, 1f)
    }

    /** Audio PCM overrides the legacy approximate transient on the GPU path only. */
    fun applyBeatSync(frame: BeatSyncFrame, strength: Float, spectrumPunch: Float = .85f) {
        bass = frame.bass.coerceIn(0f, 1f)
        beat = (frame.kick * strength).coerceIn(0f, 1f)
        spectrumImpact = (beat * spectrumPunch.coerceIn(0f, 2.5f)).coerceIn(0f, 2f)
        kickAgeMs = frame.kickAgeMs
        kickConfidence = frame.confidence
    }

    /**
     * Offline deterministic path. No previous-frame interpolation or accumulated dt:
     * (media time, FFT, settings) always produces the same spectrum and shader time.
     * The legacy update() below remains the fallback for live session FFT.
     */
    /** Teste Sync: one continuous Avee drive for bass/beat/impact. */
    fun applyAveeDrive(drive: Float, spectrumPunch: Float = .85f) {
        val d = drive.coerceIn(0f, 1.2f)
        bass = d.coerceIn(0f, 1f)
        beat = d.coerceIn(0f, 1f)
        spectrumImpact = (beat * spectrumPunch.coerceIn(0f, 2.5f)).coerceIn(0f, 2f)
        kickAgeMs = if (d > .02f) 0f else -1f
        kickConfidence = d.coerceIn(0f, 1f)
    }

    fun updateFromTimeline(levels: List<Float>, settings: VisualizerSettings, mediaTimeUs: Long) {
        time = mediaTimeUs.coerceAtLeast(0L) / 1_000_000f
        val n = renderBarCount(settings)
        val gain = settings.sensitivity.coerceIn(.25f, 2.5f)
        val floor = settings.floorLevel.coerceIn(0f, 1f) * .12f
        for (i in 0 until n) {
            var value = 0f
            if (levels.size > 1) {
                val fraction = i.toFloat() * (levels.size - 1) / max(1, n - 1)
                val index = fraction.toInt().coerceIn(0, levels.size - 1)
                val next = min(index + 1, levels.size - 1)
                val blend = fraction - index
                value = levels[index] * (1f - blend) + levels[next] * blend
            } else if (levels.isNotEmpty()) {
                value = levels[0]
            }
            amplitudes[i] = (value * gain + floor).coerceIn(0f, 1f)
        }
        kickAgeMs = -1f
        kickConfidence = 0f
        spectrumImpact = 0f
        bass = 0f
        beat = 0f
    }

    /**
     * Live-FFT fallback. [mediaTimeUs] pins the shader clock to the song (preview player
     * or export time); only the smoothing below still uses [seconds].
     */
    fun update(levels: List<Float>, settings: VisualizerSettings, seconds: Float, mediaTimeUs: Long = PlaybackClock.NO_TIME) {
        val dt = seconds.coerceIn(0.001f, 0.05f)
        time = if (mediaTimeUs != PlaybackClock.NO_TIME) mediaTimeUs.coerceAtLeast(0L) / 1_000_000f else time + dt
        val n = renderBarCount(settings)
        val attackSpeed = 9f + settings.attack.coerceIn(0f, 1f) * 62f
        val releaseSpeed = 2f + settings.release.coerceIn(0f, 1f) * 23f
        val attackMix = 1f - exp((-dt * attackSpeed).toDouble()).toFloat()
        val releaseMix = 1f - exp((-dt * releaseSpeed).toDouble()).toFloat()

        for (i in 0 until n) {
            val start = i * levels.size / n
            val end = max(start + 1, (i + 1) * levels.size / n)
            var value = 0f
            // Interpolação para espectros com mais barras do que bandas do FFT.
            if (n > levels.size && levels.size > 1) {
                val fraction = i.toFloat() * (levels.size - 1) / max(1, n - 1)
                val index = fraction.toInt().coerceIn(0, levels.size - 1)
                val next = min(index + 1, levels.size - 1)
                val blend = fraction - index
                value = levels[index] * (1f - blend) + levels[next] * blend
            } else {
                for (j in start until min(end, levels.size)) {
                    value = max(value, levels[j])
                }
            }
            val gain = settings.sensitivity.coerceIn(0.25f, 2.5f)
            val target = (value * gain + settings.floorLevel.coerceIn(0f, 1f) * .12f)
                .coerceIn(0f, 1f)
            val previous = amplitudes[i]
            val blend = if (target > previous) attackMix else releaseMix
            amplitudes[i] = (previous + (target - previous) * blend).coerceIn(0f, 1f)
        }

        kickAgeMs = -1f
        kickConfidence = 0f
        spectrumImpact = 0f
        // A faixa 35–~75 Hz está próxima das primeiras 8 bandas do nosso FFT.
        var bassInput = 0f
        val count = min(8, levels.size)
        for (i in 0 until count) bassInput += levels[i]
        bassInput = if (count == 0) 0f else bassInput / count
        bassInput = (bassInput * settings.sensitivity).coerceIn(0f, 1f)
        val previousBass = bass
        bass += (bassInput - bass) * (1f - exp((-dt * 22f).toDouble()).toFloat())
        bassAverage += (bass - bassAverage) * (1f - exp((-dt * 3f).toDouble()).toFloat())
        // Detector de transiente aproximado, não um detector de kick baseado em PCM.
        val transient = max(0f, bass - bassAverage) * 3f +
            max(0f, bass - previousBass) * 2f
        val impulse = (transient * 1.55f).coerceIn(0f, 1f)
        beat = max(beat * exp((-dt * 12f).toDouble()).toFloat(), impulse)
    }
}
