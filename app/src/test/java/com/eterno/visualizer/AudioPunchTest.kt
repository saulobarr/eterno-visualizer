package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class AudioPunchTest {
    private val rate = 44100

    private fun analyse(duration: Double, signal: (Double) -> Double): BeatSyncTimeline {
        val analyzer = BeatSyncAnalyzer(rate)
        val buffer = FloatArray(2048)
        val total = (duration * rate).toInt()
        var offset = 0
        while (offset < total) {
            val length = minOf(buffer.size, total - offset)
            for (i in 0 until length) buffer[i] = signal((offset + i).toDouble() / rate).toFloat()
            analyzer.accept(buffer, length)
            offset += length
        }
        return analyzer.finish()
    }

    private fun kick(t: Double, at: Double): Double {
        val age = t - at
        return if (age >= 0 && age < .25) .8 * sin(2 * PI * 60 * age) * exp(-18 * age) else 0.0
    }

    private fun signalOf(t: BeatSyncTimeline) = PunchSignal(t.timesUs, t.punch)

    @Test fun analyzerStoresFourBandsPerFrame() {
        val t = analyse(1.0) { kick(it, .3) }
        assertEquals(t.timesUs.size * PunchTracker.BANDS, t.punch.size)
    }

    @Test fun kickPeaksWithinOneFrameOfItsAttack() {
        val hits = listOf(.5, 1.0, 1.5)
        val t = analyse(2.0) { s -> hits.sumOf { kick(s, it) } }
        val p = signalOf(t)
        for (at in hits) {
            // Scan ±60 ms at 1 ms; the loudest reading of pure level must sit near the attack.
            var bestUs = 0L; var best = -1f
            var us = ((at - .06) * 1e6).toLong()
            while (us <= ((at + .06) * 1e6).toLong()) {
                val v = p.level(PunchBand.KICK, us, .05f, 0f)
                if (v > best) { best = v; bestUs = us }
                us += 1000
            }
            assertTrue("peak ${best}", best > .6f)
            // The envelope tops out a few ms into the kick (first half-cycle at 60 Hz).
            val errMs = (bestUs / 1000.0) - at * 1000
            assertTrue("peak timing error $errMs ms", errMs >= -12 && errMs <= 24)
            // Before the attack, nothing.
            assertTrue(p.level(PunchBand.KICK, ((at - .03) * 1e6).toLong(), .05f, 0f) < .15f)
        }
    }

    @Test fun lowToneDrivesKickAndBassNotMid() {
        val t = analyse(1.5) { .5 * sin(2 * PI * 60 * it) }
        val p = signalOf(t)
        val at = 1_000_000L
        assertTrue(p.level(PunchBand.KICK, at, .2f, 0f) > .8f)
        assertTrue(p.level(PunchBand.BASS, at, .2f, 0f) > .8f)
        // MID is normalised to its own loud level, so compare raw bytes instead of shapes.
        val f = t.timesUs.indexOfFirst { it >= at }
        val kickRaw = t.punch[f * PunchTracker.BANDS + PunchBand.KICK.ordinal].toInt() and 0xff
        assertTrue(kickRaw > 200)
        val midFrames = (0 until t.timesUs.size).map { t.punch[it * PunchTracker.BANDS + PunchBand.MID.ordinal].toInt() and 0xff }
        // Mid stays flat (no attacks): its hit reading is near zero away from the start.
        assertTrue(p.level(PunchBand.MID, at, .05f, 1f) < .1f)
        assertTrue(midFrames.isNotEmpty())
    }

    @Test fun hitModeDropsBetweenKicksOverAHeldBass() {
        val hits = listOf(.6, 1.2, 1.8)
        val t = analyse(2.4) { s -> .3 * sin(2 * PI * 50 * s) + hits.sumOf { kick(s, it) } }
        val p = signalOf(t)
        val onHit = p.level(PunchBand.KICK, (1.21 * 1e6).toLong(), .1f, 1f)
        val between = p.level(PunchBand.KICK, (1.5 * 1e6).toLong(), .1f, 1f)
        val levelBetween = p.level(PunchBand.KICK, (1.5 * 1e6).toLong(), .1f, 0f)
        assertTrue("hit $onHit", onHit > .5f)
        assertTrue("hit between $between", between < .15f)
        // Pure level keeps showing the held bass, like a spectrum bar.
        assertTrue("level between $levelBetween", levelBetween > .2f)
    }

    @Test fun sameTimeGivesSameValue() {
        val t = analyse(1.2) { kick(it, .4) + .2 * sin(2 * PI * 440 * it) }
        val a = signalOf(t); val b = signalOf(t)
        var us = 0L
        while (us < 1_200_000L) {
            for (band in PunchBand.values()) {
                assertEquals(a.level(band, us, .25f, .65f), b.level(band, us, .25f, .65f), 0f)
                assertEquals(a.level(band, us, .25f, .65f), a.level(band, us, .25f, .65f), 0f)
            }
            us += 7_919L
        }
    }

    @Test fun releaseIsMonotoneAfterAnIsolatedHit() {
        val t = analyse(1.5) { kick(it, .3) }
        val p = signalOf(t)
        var prev = 2f
        var us = 420_000L
        while (us < 1_200_000L) {
            val v = p.level(PunchBand.KICK, us, .25f, .65f)
            assertTrue(v <= prev + 1e-6f)
            prev = v; us += 16_667L
        }
    }

    @Test fun emptySignalIsSilent() {
        val p = PunchSignal(LongArray(0), ByteArray(0))
        assertEquals(false, p.available)
        assertEquals(0f, p.level(PunchBand.KICK, 1_000L, .2f, .5f), 0f)
    }

    @Test fun hitCurveIgnoresSmallRipple() {
        val v = FloatArray(200) { .5f + .01f * sin(it * 1.3f) }
        v[100] = 1f
        val h = PunchSignal.hitCurve(v)
        assertTrue(h[100] > .9f)
        assertTrue((0 until 95).all { h[it] < .05f || it < 2 })
    }

    @Test fun reactFallsBackToKicksWithoutDirectSignal() {
        val c = CoverStageControls(reactMode = CoverReactMode.DIRECT)
        assertEquals(.42f, CoverReact.drive(c, null, 0L, .42f), 0f)
        val events = c.copy(reactMode = CoverReactMode.EVENTS)
        val t = analyse(1.0) { kick(it, .3) }
        assertEquals(.1f, CoverReact.drive(events, signalOf(t), 310_000L, .1f), 0f)
        val mixed = c.copy(reactMode = CoverReactMode.MIXED)
        assertTrue(CoverReact.drive(mixed, signalOf(t), 900_000L, .7f) >= .7f)
    }

    @Test fun gainAndReleaseMapping() {
        val c = CoverStageControls()
        assertEquals(1f, CoverReact.gain(c.copy(reactGain = .5f)), 1e-5f)
        assertEquals(2f, CoverReact.gain(c.copy(reactGain = 1f)), 1e-5f)
        assertEquals(.5f, CoverReact.gain(c.copy(reactGain = 0f)), 1e-5f)
        assertEquals(.05f, CoverReact.releaseSec(c.copy(reactRelease = 0f)), 1e-6f)
        assertEquals(.45f, CoverReact.releaseSec(c.copy(reactRelease = 1f)), 1e-6f)
    }

    @Test fun oldProjectsKeepDetectedKicksNewOnesUseAvee() {
        // Block 85: new projects default to Avee real-time; saved/old
        // projects keep the mode they were saved with (EVENTS if absent).
        assertEquals(CoverReactMode.AVEE, CoverStageControls().reactMode)
        val old = org.json.JSONObject().put("layout", CoverLayout.values().first().name)
        assertEquals(CoverReactMode.EVENTS, CoverStageJson.read(old).reactMode)
        val c = CoverStageControls(reactMode = CoverReactMode.MIXED, reactBand = PunchBand.MID,
            reactHit = .3f, reactRelease = .8f, reactGain = .7f)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(CoverReactMode.MIXED, back.reactMode)
        assertEquals(PunchBand.MID, back.reactBand)
        assertEquals(.3f, back.reactHit, 1e-5f)
        assertEquals(.8f, back.reactRelease, 1e-5f)
        assertEquals(.7f, back.reactGain, 1e-5f)
    }

    @Test fun displayLeadIsTwoFramesClamped() {
        assertEquals(33_400L, BeatSyncBridge.displayLeadUs(16.7f))
        assertEquals(8_000L, BeatSyncBridge.displayLeadUs(2f))
        assertEquals(50_000L, BeatSyncBridge.displayLeadUs(40f))
        assertTrue(abs(BeatSyncBridge.displayLeadUs(8.33f) - 16_660L) <= 1)
    }
}
