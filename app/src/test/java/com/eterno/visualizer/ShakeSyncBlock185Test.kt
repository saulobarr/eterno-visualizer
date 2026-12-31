package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Block 85 (1.85.0-shake-direto): founder video (Foretoken Slowed) — first
 * half reacts well, after the transition/drop the shake falls out of sync,
 * "two types of beat at once and it does not know which to follow".
 * Measured on that video: post-drop the kick/bass envelope saturates
 * (level ~0.7-1.0, never falling under the gate), so the block-84
 * level-based attack detector retriggered on sustained-bass ripple at its
 * 120 ms refractory — ~63 shake hits against ~35 real beats (~250 ms
 * apart), half of them between beats. The continuous lines were right
 * because they read the envelope itself, Avee-style, with no discrete
 * beat decision. Fix: hits come from attack FLUX (how fast the envelope
 * rises), peak-picked with prominence; a held 808 has level but no flux.
 * No grid, no prediction: every hit sits on a real rise of the sound.
 */
class ShakeSyncBlock185Test {
    private val hopUs = 11_600L

    /**
     * Punch frames from per-band level functions of time (seconds).
     * Band order: KICK, BASS, MID, FULL.
     */
    private fun signal(seconds: Double, level: (band: Int, t: Double) -> Double): PunchSignal {
        val frames = (seconds * 1_000_000 / hopUs).toInt()
        val times = LongArray(frames) { it * hopUs }
        val punch = ByteArray(frames * PunchTracker.BANDS)
        for (f in 0 until frames) {
            val t = f * hopUs / 1_000_000.0
            for (b in 0 until PunchTracker.BANDS)
                punch[f * PunchTracker.BANDS + b] =
                    (level(b, t).coerceIn(0.0, 1.0) * 255).toInt().toByte()
        }
        return PunchSignal(times, punch)
    }

    /** Decaying pulse train: attacks at [beats], peak [peak], decay [tau] s. */
    private fun pulses(beats: List<Double>, peak: Double, tau: Double): (Double) -> Double = { t ->
        var v = 0.0
        for (at in beats) if (t >= at) v = maxOf(v, peak * exp(-(t - at) / tau))
        v
    }

    @Test fun saturatedDropDoesNotDoubleTrigger() {
        // Drop like the founder video: kick/bass/full saturated by held 808
        // (level never falls, ripple on top), beat transient in the mid
        // (cowbell) every 250 ms. One shake per beat, on the beat.
        val beats = (0 until 24).map { 1.0 + it * .25 }
        val mid = pulses(beats, .95, .07)
        val p = signal(7.5) { band, t ->
            if (t < 1.0) 0.0 else when (band) {
                0 -> .84 + .04 * sin(t * 2 * Math.PI * 5.1) // saturated + ripple
                1 -> .86 + .035 * sin(t * 2 * Math.PI * 4.7)
                2 -> .35 + mid(t)
                else -> .87 + .03 * sin(t * 2 * Math.PI * 5.1)
            }
        }
        val (times, _) = p.attackHits(PunchBand.FULL, .65f, .18f)
        val post = times.filter { it >= 900_000L }
        assertTrue("hits ${post.size} for ${beats.size} beats: $post",
            post.size in beats.size - 3..beats.size + 3)
        var matched = 0
        for (at in beats) {
            val err = post.minOfOrNull { abs(it / 1000.0 - at * 1000) } ?: 1e9
            if (err <= 45) matched++
        }
        assertTrue("matched $matched/${beats.size}", matched >= beats.size - 3)
    }

    @Test fun introToDropTransitionStaysOnTheBeat() {
        // First half: only cowbell (mid) beats, no kick. After 3 s the drop
        // adds saturated bass. Both halves: one hit per beat.
        val beats = (0 until 24).map { .5 + it * .25 }
        val mid = pulses(beats, .9, .06)
        val p = signal(7.0) { band, t ->
            val drop = t >= 3.0
            when (band) {
                0 -> if (drop) .85 + .04 * sin(t * 2 * Math.PI * 5.1) else .05
                1 -> if (drop) .87 + .035 * sin(t * 2 * Math.PI * 4.7) else .08
                2 -> .25 + mid(t)
                else -> if (drop) .88 + .03 * sin(t * 2 * Math.PI * 5.1) else .3 + mid(t) * .7
            }
        }
        val (times, _) = p.attackHits(PunchBand.FULL, .65f, .18f)
        assertTrue("hits ${times.size} for ${beats.size} beats",
            times.size in beats.size - 4..beats.size + 4)
        var matched = 0
        for (at in beats) {
            val err = times.minOfOrNull { abs(it / 1000.0 - at * 1000) } ?: 1e9
            if (err <= 45) matched++
        }
        assertTrue("matched $matched/${beats.size}", matched >= beats.size - 4)
    }

    @Test fun simultaneousBeatsShakeOnce() {
        // Kick + 808 + cowbell landing together, plus a weaker echo 90 ms
        // later: the dominant attack shakes once, at its own time.
        val beats = listOf(.5, 1.0, 1.5, 2.0)
        val kick = pulses(beats, 1.0, .09)
        val echo = pulses(beats.map { it + .09 }, .45, .05)
        val p = signal(2.6) { band, t ->
            when (band) {
                0 -> kick(t) + echo(t)
                1 -> .75 * kick(t)
                2 -> .8 * kick(t)
                else -> .9 * kick(t)
            }
        }
        val (times, _) = p.attackHits(PunchBand.FULL, .65f, .18f)
        assertEquals("times ${times.toList()}", beats.size, times.size)
        for ((i, at) in beats.withIndex())
            assertTrue("err ${times[i] / 1000.0 - at * 1000} ms",
                abs(times[i] / 1000.0 - at * 1000) <= 45)
    }

    @Test fun irregularAttacksLandWhereTheyAreNoGrid() {
        // No beat guessing: syncopated attacks stay at their real times,
        // never snapped early or late onto a grid.
        val beats = listOf(.43, .91, 1.37, 2.02, 2.41)
        val mid = pulses(beats, .95, .06)
        val p = signal(3.0) { band, t -> if (band == 2) .2 + mid(t) else .3 + .5 * mid(t) }
        val (times, _) = p.attackHits(PunchBand.FULL, .65f, .18f)
        assertEquals("times ${times.toList()}", beats.size, times.size)
        for ((i, at) in beats.withIndex())
            assertTrue("err ${times[i] / 1000.0 - at * 1000} ms",
                abs(times[i] / 1000.0 - at * 1000) <= 45)
    }

    @Test fun heldBassAloneNeverRetriggers() {
        val p = signal(3.0) { band, t -> if (t < .5) 0.0 else .86 + .03 * sin(t * 2 * Math.PI * 5.0) }
        val (times, _) = p.attackHits(PunchBand.FULL, .65f, .18f)
        assertTrue("times ${times.toList()}", times.size <= 1)
    }

    @Test fun mixedKeepsDirectAttackTime() {
        // Detected kick 40 ms early must not pull the shake before the sound.
        val events = CoverShakeHits(longArrayOf(460_000, 1_500_000), floatArrayOf(.8f, .8f))
        val direct = CoverShakeHits(longArrayOf(500_000), floatArrayOf(.9f))
        val m = CoverShakeHits.merge(events, direct)
        assertEquals(2, m.size)
        assertEquals(500_000L, m.timesUs[0])
        assertEquals(.9f, m.gains[0], 1e-6f)
        assertEquals(1_500_000L, m.timesUs[1])
    }

    @Test fun aveeModeNeedsNoKickAnalysisAndUsesWholeSpectrum() {
        // Two options side by side (founder): beat/kick customization
        // (DIRECT/MIXED/EVENTS) and Avee real-time. AVEE ignores the kick
        // list and the chosen band: saturated kick band + cowbell beats
        // still shake once per beat, like the founder video drop.
        val beats = (0 until 16).map { .5 + it * .25 }
        val mid = pulses(beats, .95, .07)
        val p = signal(5.0) { band, t ->
            when (band) {
                0 -> .85 + .04 * sin(t * 2 * Math.PI * 5.1)
                1 -> .86 + .035 * sin(t * 2 * Math.PI * 4.7)
                2 -> .35 + mid(t)
                else -> .87 + .03 * sin(t * 2 * Math.PI * 5.1)
            }
        }
        val c = CoverStageControls(
            shakeTrigger = CoverShakeTrigger.KICK, shakeStrength = .6f,
            reactMode = CoverReactMode.AVEE, reactBand = PunchBand.KICK,
            reactHit = .65f, beatSensitivity = .6f)
        val hits = CoverShakeHits.buildForMode(MusicEventBus.empty(), p, c)
        assertTrue("hits ${hits.size} for ${beats.size} beats",
            hits.size in beats.size - 2..beats.size + 2)
        assertEquals(PunchBand.FULL, CoverReact.band(c))
        assertEquals(CoverReactMode.AVEE, CoverStageControls().reactMode)
    }

    @Test fun versionContract() {
        val gradle = File("build.gradle.kts").readText()
        assertTrue(gradle.contains("versionName = \"1.85.0-shake-direto\""))
        assertTrue(gradle.contains("versionCode = 228"))
    }
}
