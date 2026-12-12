package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** 1.55.0: BS.1770 loudness and the YouTube gain. */
class ExportLoudnessTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private fun sine(rate: Int, channels: Int, seconds: Float, dbfs: Double, hz: Double = 997.0): FloatArray {
        val a = 10.0.pow(dbfs / 20.0)
        val n = (rate * seconds).toInt()
        return FloatArray(n * channels) { i -> (a * sin(2 * PI * hz * (i / channels) / rate)).toFloat() }
    }

    private fun lufs(rate: Int, channels: Int, x: FloatArray): Pair<Double, Float> {
        val m = LoudnessMeter(rate, channels)
        // Fed in uneven chunks, like decoder buffers.
        var at = 0
        val frames = x.size / channels
        var step = 1000
        while (at < frames) {
            val n = minOf(step, frames - at)
            m.add(x.copyOfRange(at * channels, (at + n) * channels), n)
            at += n; step = 700 + (step * 7) % 1900
        }
        return m.integrated() to m.peak
    }

    @Test fun matchesTheEbuReferenceTones() {
        // EBU Tech 3341 case 1: stereo 1 kHz at -23 dBFS reads -23.0 LUFS.
        for (rate in listOf(44100, 48000)) {
            assertEquals(-23.0, lufs(rate, 2, sine(rate, 2, 20f, -23.0)).first, .1)
            assertEquals(-33.0, lufs(rate, 2, sine(rate, 2, 20f, -33.0)).first, .1)
        }
        // One full-scale channel: -3.01 LUFS (BS.1770 calibration).
        assertEquals(-3.01, lufs(48000, 1, sine(48000, 1, 10f, 0.0)).first, .1)
    }

    @Test fun gatesIgnoreSilence() {
        val rate = 48000
        val tone = sine(rate, 2, 10f, -23.0)
        val withSilence = FloatArray(tone.size * 3).also { tone.copyInto(it, tone.size) }
        assertEquals(-23.0, lufs(rate, 2, withSilence).first, .15)
        assertTrue(lufs(rate, 2, FloatArray(rate * 4)).first.isInfinite())
        assertTrue(lufs(rate, 2, FloatArray(rate / 10 * 2)).first.isInfinite())
    }

    @Test fun gainTurnsDownLoudAndBoostsQuietOnlyToThePeakCeiling() {
        // A loud master (-8 LUFS, peak 0 dBFS): turned down 6 dB.
        assertEquals(-6.0, ExportLoudness.gainDb(-8.0, 1f), 1e-9)
        // A quiet master (-20 LUFS) with peaks at -10 dBFS: +6 dB fits under -1 dBFS.
        assertEquals(6.0, ExportLoudness.gainDb(-20.0, .316227766f), 1e-3)
        // Peaks at -3 dBFS: only +2 dB.
        assertEquals(2.0, ExportLoudness.gainDb(-20.0, .707945784f), 1e-3)
        // Silence or nothing measured: unchanged.
        assertEquals(0.0, ExportLoudness.gainDb(Double.NEGATIVE_INFINITY, .5f), 0.0)
        assertEquals(0.0, ExportLoudness.gainDb(-20.0, 0f), 0.0)
        assertEquals(1f, ExportLoudness.linear(0.0), 0f)
        assertEquals(.5f, ExportLoudness.linear(-6.0206), 1e-4f)
    }

    @Test fun wiredIntoTheExportAndOffByDefault() {
        val engine = src("EternoExportEngine.kt")
        assertTrue(engine.contains("ExportLoudness.enabled(context)"))
        assertTrue(engine.contains("options.audioBitrateKbps * 1000, gain)"))
        assertTrue(src("ExportLoudness.kt").contains("getBoolean(KEY, false)"))
        // A gain forces the transcode (the AAC copy cannot change the volume).
        assertTrue(src("ExportAudioTrack.kt").contains("startUs == 0L && gain == 1f"))
    }
}
