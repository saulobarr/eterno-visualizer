package com.eterno.visualizer

import android.media.audiofx.Visualizer
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Analisa o FFT da sessão de reprodução e entrega 64 bandas normalizadas.
 * Continua usando android.media.audiofx.Visualizer: o sinal pode depender
 * do volume do dispositivo. A independência do volume requer captura PCM.
 */
class AudioAnalyzer(
    private val audioSessionId: Int,
    private val onLevelsChanged: (List<Float>) -> Unit
) {
    private var visualizer: Visualizer? = null
    private val smoothed = FloatArray(BAND_COUNT)

    fun start() {
        stop()
        smoothed.fill(0f)

        val effect = Visualizer(audioSessionId)
        try {
            effect.enabled = false
            effect.captureSize = Visualizer.getCaptureSizeRange()[1]

            effect.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int
                    ) = Unit

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int
                    ) {
                        if (fft == null || fft.size < 8 || samplingRate <= 0) return
                        onLevelsChanged(analyze(fft, samplingRate))
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true
            )
            effect.enabled = true
            visualizer = effect
        } catch (error: Exception) {
            effect.release()
            throw error
        }
    }

    private fun analyze(fft: ByteArray, samplingRate: Int): List<Float> {
        val fftSize = fft.size
        val binCount = fftSize / 2
        // O Android informa a taxa de amostragem em milihertz.
        val sampleRateHz = samplingRate / 1000.0
        val hzPerBin = sampleRateHz / fftSize
        if (hzPerBin <= 0.0) return List(BAND_COUNT) { 0f }

        val maximumHz = min(16000.0, sampleRateHz / 2.0)
        val minimumHz = 35.0
        if (maximumHz <= minimumHz) return List(BAND_COUNT) { 0f }

        val logarithmicRange = ln(maximumHz / minimumHz)
        val result = FloatArray(BAND_COUNT)

        for (band in 0 until BAND_COUNT) {
            val lowHz = minimumHz * exp(logarithmicRange * band / BAND_COUNT)
            val highHz = minimumHz * exp(logarithmicRange * (band + 1) / BAND_COUNT)
            val firstBin = max(1, (lowHz / hzPerBin).toInt())
            val lastBin = min(binCount - 1, max(firstBin, (highHz / hzPerBin).toInt()))

            var peak = 0.0
            if (firstBin < binCount) {
                for (bin in firstBin..lastBin) {
                    // FFT Android: bin 0 = DC/Nyquist; bins 1..N/2-1
                    // são pares de bytes com partes real e imaginária.
                    val real = fft[2 * bin].toInt().toDouble()
                    val imaginary = fft[2 * bin + 1].toInt().toDouble()
                    peak = max(peak, hypot(real, imaginary))
                }
            }

            // Compressão logarítmica para exibir sinais fracos e fortes.
            val normalized = ((ln(1.0 + peak) / ln(181.0)).toFloat() - 0.10f)
                .coerceAtLeast(0f) * 1.35f
            val target = normalized.coerceIn(0f, 1f)

            // Ataque rápido e decaimento mais lento, sem oscilações bruscas.
            val previous = smoothed[band]
            val factor = if (target > previous) 0.65f else 0.18f
            val next = previous + (target - previous) * factor
            smoothed[band] = next
            result[band] = next
        }

        return result.toList()
    }

    fun stop() {
        val effect = visualizer
        visualizer = null
        if (effect != null) {
            try {
                effect.enabled = false
            } finally {
                effect.release()
            }
        }
        smoothed.fill(0f)
    }

    private companion object {
        const val BAND_COUNT = 64
    }
}
