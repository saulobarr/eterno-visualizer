
package com.eterno.visualizer

import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.ln


class AudioAnalyzer(
    private val audioSessionId: Int,
    private val onLevelsChanged: (List<Float>) -> Unit
) {

    private var visualizer: Visualizer? = null

    fun start() {
        stop()

        visualizer = Visualizer(audioSessionId).apply {
            enabled = false

            captureSize = Visualizer.getCaptureSizeRange()[1]

            setDataCaptureListener(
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
                        if (fft == null) return

                        val levels = List(64) { index ->
                            val bin = 1 + index * 3
                            val realIndex = bin * 2

                            if (realIndex + 1 >= fft.size) {
                                0f
                            } else {
                                val real = fft[realIndex].toInt()
                                val imaginary = fft[realIndex + 1].toInt()

                                val magnitude = hypot(
                                    real.toDouble(),
                                    imaginary.toDouble()
                                )

                                (ln(1.0 + magnitude) / ln(180.0))
                                    .toFloat()
                                    .coerceIn(0f, 1f)
                            }
                        }

                        onLevelsChanged(levels)
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true
            )

            enabled = true
        }
    }

    fun stop() {
        visualizer?.enabled = false
        visualizer?.release()
        visualizer = null
    }
}
