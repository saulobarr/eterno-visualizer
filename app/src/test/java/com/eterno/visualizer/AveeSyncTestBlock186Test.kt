package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AveeSyncTestBlock186Test {
    @Test fun testBuildForcesAveeOnly() {
        val c = CoverStageControls(reactMode = CoverReactMode.EVENTS,
            reactBand = PunchBand.KICK, shakeTrigger = CoverShakeTrigger.BEAT,
            shakeEvery = 4)
        val forced = AveeSyncTest.controls(c, on = true)
        assertEquals(CoverReactMode.AVEE, forced.reactMode)
        assertEquals(PunchBand.FULL, forced.reactBand)
        assertEquals(CoverShakeTrigger.KICK, forced.shakeTrigger)
        assertEquals(1, forced.shakeEvery)
        assertEquals(c, AveeSyncTest.controls(c, on = false))
    }

    @Test fun timelineStripsKicksAndGridButKeepsSpectrum() {
        val t = BeatSyncTimeline(
            timesUs = longArrayOf(0, 1000), bass = floatArrayOf(.2f, .8f),
            kickTimesUs = longArrayOf(500), kickStrengths = floatArrayOf(1f),
            sampleRate = 44100, durationUs = 2000,
            spectrum = ByteArray(128), rhythm = BeatSyncRhythm(
                beatGridUs = longArrayOf(0, 500), bpm = 120f),
            punch = ByteArray(8))
        val stripped = AveeSyncTest.timeline(t, on = true)!!
        assertEquals(0, stripped.kickTimesUs.size)
        assertEquals(0, stripped.rhythm.beatGridUs.size)
        assertEquals(128, stripped.spectrum.size)
        assertEquals(8, stripped.punch.size)
        val frame = BeatSyncFrame()
        stripped.sample(500, 1f, frame)
        assertEquals(-1f, frame.kickAgeMs, .001f)
        assertEquals(0f, frame.kick, .001f)
    }

    @Test fun continuousShakeFollowsDriveAndRestsInSilence() {
        val c = CoverStageControls(shakeStrength = .8f, shakeTrigger = CoverShakeTrigger.KICK)
        val loud = FloatArray(CoverShake.SIZE)
        val quiet = FloatArray(CoverShake.SIZE)
        CoverShake.evaluateContinuous(c, 1f, 250_000, loud)
        CoverShake.evaluateContinuous(c, 0f, 250_000, quiet)
        assertTrue(loud[3] > 0f)
        assertTrue(kotlin.math.abs(loud[0]) + kotlin.math.abs(loud[1]) > 0f)
        assertTrue(quiet.all { it == 0f })
        // Deterministic: same drive + media time, same shake (preview = MP4).
        val again = FloatArray(CoverShake.SIZE)
        CoverShake.evaluateContinuous(c, 1f, 250_000, again)
        assertTrue(loud.contentEquals(again))
    }
}
