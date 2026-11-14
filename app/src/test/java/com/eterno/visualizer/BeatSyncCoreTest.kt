package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class BeatSyncCoreTest {
    private val sampleRate = 44100

    private fun synth(duration: Double, bassline: Boolean, kickTimes: List<Double>): BeatSyncTimeline {
        val analyzer = BeatSyncAnalyzer(sampleRate)
        val buffer = FloatArray(2048)
        val total = (duration * sampleRate).toInt()
        var offset = 0
        while (offset < total) {
            val length = minOf(buffer.size, total - offset)
            for (i in 0 until length) {
                val t = (offset + i).toDouble() / sampleRate
                var signal = if (bassline) .35 * sin(2 * PI * 55 * t) else 0.0
                for (kick in kickTimes) {
                    val age = t - kick
                    if (age >= 0 && age < .25) {
                        signal += .8 * sin(2 * PI * 65 * age) * exp(-20 * age)
                    }
                }
                buffer[i] = signal.toFloat()
            }
            analyzer.accept(buffer, length)
            offset += length
        }
        return analyzer.finish()
    }

    @Test fun sustainedBassDoesNotProduceRepeatedKicks() {
        val result = synth(3.0, bassline = true, kickTimes = emptyList())
        assertEquals(0, result.kickTimesUs.size)
        val frame = BeatSyncFrame()
        result.sample(1_000_000L, 1f, frame)
        assertTrue("continuous bass must remain visible", frame.bass > .5f)
        assertEquals(0f, frame.kick, 0.0001f)
    }

    @Test fun isolatedKicksProduceOneEventEach() {
        val expected = listOf(0.8, 1.6, 2.4)
        val result = synth(3.0, bassline = false, kickTimes = expected)
        assertEquals(expected.size, result.kickTimesUs.size)
        expected.forEachIndexed { index, time ->
            val measured = result.kickTimesUs[index] / 1_000_000.0
            assertTrue("kick timing error ${(measured - time) * 1000} ms", kotlin.math.abs(measured - time) <= 0.035)
        }
    }

    @Test fun kicksCanBeDetectedOverContinuousBassline() {
        val result = synth(3.0, bassline = true, kickTimes = listOf(1.0, 2.0))
        assertEquals(2, result.kickTimesUs.size)
        val frame = BeatSyncFrame()
        result.sample(1_060_000L, 1f, frame)
        assertTrue(frame.kick > .1f)
    }

    @Test fun offlineSpectrumFollowsMediaTime() {
        val result = synth(3.0, bassline = false, kickTimes = listOf(1.0))
        val before = FloatArray(64)
        val during = FloatArray(64)
        result.sampleSpectrum(400_000L, before)
        result.sampleSpectrum(1_030_000L, during)
        assertTrue("FFT bars should react to real PCM", during.maxOrNull()!! > before.maxOrNull()!! + .05f)
    }

    @Test fun lowConfidenceBassMovementIsRejectedByDefault() {
        val analyzer = BeatSyncAnalyzer(sampleRate)
        val buffer = FloatArray(2048)
        var p = 0
        val total = sampleRate * 3
        while (p < total) {
            val length = minOf(buffer.size, total - p)
            for (i in 0 until length) {
                val t = (p + i).toDouble() / sampleRate
                buffer[i] = (.35 * sin(2 * PI * 55 * t) +
                    (.4 + .3 * sin(t * 2 * PI * 2.5)) * sin(2 * PI * 43 * t)).toFloat()
            }
            analyzer.accept(buffer, length)
            p += length
        }
        val result = analyzer.finish()
        val frame = BeatSyncFrame()
        for (i in 0 until 290) {
            result.sample(i * 10_000L, 1f, frame, .70f)
            assertEquals("sustained/modulated bass must not trigger kick", 0f, frame.kick, .0001f)
        }
    }

    @Test fun shakeMotionIsDeterministicForEachKick() {
        val a = KickCamera.evaluate(22f, .9f, 2.2f, 9f, 140f, .7f, true)
        val b = KickCamera.evaluate(22f, .9f, 2.2f, 9f, 140f, .7f, true)
        assertEquals(a, b)
        val finished = KickCamera.evaluate(-1f, .9f, 2.2f, 9f, 140f, .7f, true)
        assertEquals(0f, finished.zoom, .00001f)
    }

    @Test fun seekingBackwardsDoesNotAccumulateOldEnvelope() {
        val result = synth(3.0, bassline = false, kickTimes = listOf(1.0, 2.0))
        val frame = BeatSyncFrame()
        result.sample(2_020_000L, 1f, frame)
        assertTrue(frame.kick > 0f)
        result.sample(100_000L, 1f, frame)
        assertEquals(0f, frame.kick, 0.0001f)
    }

    private fun synthSections(): BeatSyncTimeline {
        // 0-3 s: loud kicks over bass (drop). 3-6 s: quiet kicks, no bass (calm).
        val analyzer = BeatSyncAnalyzer(sampleRate)
        val buffer = FloatArray(2048)
        val total = 6 * sampleRate
        val loud = listOf(.5, 1.0, 1.5, 2.0, 2.5)
        val quiet = listOf(3.5, 4.0, 4.5, 5.0, 5.5)
        var offset = 0
        while (offset < total) {
            val length = minOf(buffer.size, total - offset)
            for (i in 0 until length) {
                val t = (offset + i).toDouble() / sampleRate
                var signal = if (t < 3.0) .30 * sin(2 * PI * 55 * t) else 0.0
                for (k in loud) { val a = t - k; if (a >= 0 && a < .25) signal += .8 * sin(2 * PI * 65 * a) * exp(-20 * a) }
                for (k in quiet) { val a = t - k; if (a >= 0 && a < .25) signal += .12 * sin(2 * PI * 65 * a) * exp(-20 * a) }
                buffer[i] = signal.toFloat()
            }
            analyzer.accept(buffer, length)
            offset += length
        }
        return analyzer.finish()
    }

    @Test fun quietKicksAreWeakerThanDropKicks() {
        val r = synthSections()
        val loud = r.kickStrengths.filterIndexed { i, _ -> r.kickTimesUs[i] < 3_000_000L }
        val quiet = r.kickStrengths.filterIndexed { i, _ -> r.kickTimesUs[i] >= 3_200_000L }
        assertTrue("drop kicks found", loud.size >= 4)
        if (quiet.isNotEmpty()) assertTrue("quiet ${quiet.maxOrNull()} < loud ${loud.minOrNull()}",
            quiet.maxOrNull()!! < loud.minOrNull()!!)
    }

    @Test fun intensityEasesOutAfterTheDropInsteadOfStopping() {
        val r = synthSections()
        assertEquals(r.timesUs.size, r.intensity.size)
        val frame = BeatSyncFrame()
        r.sample(2_600_000L, 1f, frame); val inDrop = frame.intensity
        r.sample(3_250_000L, 1f, frame); val justAfter = frame.intensity
        r.sample(5_800_000L, 1f, frame); val calm = frame.intensity
        assertTrue("drop is intense: $inDrop", inDrop > .5f)
        assertTrue("no abrupt stop: $justAfter", justAfter > inDrop * .55f)
        assertTrue("settles: $calm < $justAfter", calm < justAfter - .1f)
    }

    private fun tone(hz: Double, seconds: Int = 3): BeatSyncTimeline {
        val analyzer = BeatSyncAnalyzer(sampleRate)
        val buffer = FloatArray(2048)
        val total = seconds * sampleRate
        var offset = 0
        while (offset < total) {
            val length = minOf(buffer.size, total - offset)
            for (i in 0 until length) buffer[i] = (.5 * sin(2 * PI * hz * (offset + i) / sampleRate)).toFloat()
            analyzer.accept(buffer, length)
            offset += length
        }
        return analyzer.finish()
    }

    @Test fun aveeEarsSpectrumPlacesEachFrequencyOnItsBin() {
        val out = FloatArray(LOW_BINS)
        for ((hz, expected) in listOf(70.0 to 2, 180.0 to 13, 400.0 to 37)) {
            val r = tone(hz)
            assertEquals(r.timesUs.size * LOW_BINS, r.lowSpectrum.size)
            assertTrue(r.sampleLow(1_500_000L, out))
            val peak = out.indices.maxByOrNull { out[it] }!!
            assertTrue("$hz Hz peaked at $peak, expected ~$expected", kotlin.math.abs(peak - expected) <= 3)
        }
    }

    @Test fun continuousBeatPeaksOnHitsAndNeverFreezesWithMusic() {
        val analyzer = BeatSyncAnalyzer(sampleRate)
        val buffer = FloatArray(2048)
        val total = 3 * sampleRate
        val kicks = listOf(.5, 1.0, 1.5, 2.0, 2.5)
        var offset = 0
        while (offset < total) {
            val length = minOf(buffer.size, total - offset)
            for (i in 0 until length) {
                val t = (offset + i).toDouble() / sampleRate
                var signal = .30 * sin(2 * PI * 55 * t)
                for (k in kicks) { val a = t - k; if (a >= 0 && a < .25) signal += .8 * sin(2 * PI * 65 * a) * exp(-20 * a) }
                buffer[i] = signal.toFloat()
            }
            analyzer.accept(buffer, length)
            offset += length
        }
        val r = analyzer.finish()
        assertEquals(r.timesUs.size, r.beat.size)
        val frame = BeatSyncFrame()
        r.sample(520_000L, 1f, frame); val onHit = frame.beat
        r.sample(750_000L, 1f, frame); val between = frame.beat
        assertTrue("hit $onHit", onHit > .6f)
        assertTrue("decays between hits: $between < $onHit", between < onHit * .5f)
        val during = r.beat.filterIndexed { i, _ -> r.timesUs[i] in 300_000L..2_800_000L }
        assertTrue("never frozen while music plays", during.minOrNull()!! > .02f)
    }
}
