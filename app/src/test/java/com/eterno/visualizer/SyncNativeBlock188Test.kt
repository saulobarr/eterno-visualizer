package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * Block 88 (1.87.0-sync-nativo): founder sent ten real tracks and asked
 * for the app's own live sync back in the lab, analyzer upgraded, choice
 * in the Áudio tab. Cases below mirror what those tracks contain:
 * cowbell beats with no kick, saturated held 808, soft slowed attacks,
 * quiet intro into a drop, hats alone, fast doubles, no-kick sustain.
 */
class SyncNativeBlock188Test {
    private val hopUs = 11_600L

    /** bands: kick, bass, mid, full levels 0..1 per frame. */
    private fun signal(frames: Int, fill: (Int, FloatArray) -> Unit): PunchSignal {
        val times = LongArray(frames) { it * hopUs }
        val punch = ByteArray(frames * 4)
        val v = FloatArray(4)
        for (i in 0 until frames) {
            v.fill(0f); fill(i, v)
            for (b in 0 until 4)
                punch[i * 4 + b] = (v[b].coerceIn(0f, 1f) * 255f + .5f).toInt().toByte()
        }
        return PunchSignal(times, punch)
    }

    private fun pulse(v: FloatArray, band: Int, i: Int, at: Int, peak: Float, decay: Float = .55f) {
        val age = i - at
        if (age >= 0) v[band] = maxOf(v[band], peak * Math.pow(decay.toDouble(), age.toDouble()).toFloat())
    }

    private fun near(times: LongArray, sec: Double, tolMs: Long = 60) =
        times.any { abs(it - (sec * 1_000_000).toLong()) <= tolMs * 1000 }

    @Test fun cowbellBeatsWithSaturatedBassAndNoKick() {
        // Foretoken-like: bass pinned with ripple, beat lives in mid.
        val beats = (1..8).map { it * 22 } // ~255 ms apart
        val sig = signal(220) { i, v ->
            v[0] = .93f + .02f * kotlin.math.sin(i * 1.7f)
            v[1] = .95f + .02f * kotlin.math.cos(i * 1.3f)
            v[3] = .9f
            for (at in beats) { pulse(v, 2, i, at, .95f); pulse(v, 3, i, at, .98f) }
        }
        val (times, _) = sig.attackHitsNative(PunchBand.FULL, .7f, .2f)
        for (at in beats) assertTrue("cowbell beat $at", near(times, at * hopUs / 1e6))
        assertTrue("no ripple extras: ${times.size}", times.size <= beats.size + 2)
    }

    @Test fun softSlowedAttackRisingOverFrames() {
        val beats = listOf(30, 73, 116, 159) // ~500 ms
        val sig = signal(200) { i, v ->
            for (at in beats) {
                val age = i - at
                if (age in 0..3) { val level = .25f + .22f * age; v[0] = maxOf(v[0], level); v[1] = maxOf(v[1], level) }
                else if (age > 3) { val level = .9f * Math.pow(.82, (age - 3).toDouble()).toFloat()
                    v[0] = maxOf(v[0], level); v[1] = maxOf(v[1], level) }
            }
            v[3] = maxOf(v[0], v[1])
        }
        val (times, _) = sig.attackHitsNative(PunchBand.FULL, .7f, .2f)
        for (at in beats) assertTrue("slowed beat $at", near(times, at * hopUs / 1e6, 70))
    }

    @Test fun quietIntroThenDropBothHeard() {
        val intro = listOf(20, 42, 64)          // quiet cowbell only
        val drop = listOf(110, 132, 154, 176)   // saturated kick+bass+mid
        val sig = signal(210) { i, v ->
            if (i >= 100) { v[0] = .9f; v[1] = .92f; v[3] = .92f }
            for (at in intro) pulse(v, 2, i, at, .45f)
            for (at in drop) { pulse(v, 0, i, at, 1f); pulse(v, 1, i, at, 1f); pulse(v, 2, i, at, .9f) }
        }
        val (times, _) = sig.attackHitsNative(PunchBand.FULL, .7f, .2f)
        for (at in intro + drop) assertTrue("beat $at", near(times, at * hopUs / 1e6))
        assertTrue("no drop doubling: ${times.size}", times.size <= intro.size + drop.size + 2)
    }

    @Test fun hatsAloneAndHeldBassDoNotShake() {
        val hats = signal(200) { i, v ->
            v[0] = .85f; v[1] = .87f
            for (at in 10 until 200 step 11) pulse(v, 3, i, at, 1f, .3f)
        }
        val (times, _) = hats.attackHitsNative(PunchBand.FULL, .7f, .2f)
        assertTrue("hats only: ${times.size}", times.size <= 2)
        val held = signal(200) { i, v ->
            v[0] = .94f + .015f * kotlin.math.sin(i * 2.1f)
            v[1] = .95f; v[2] = .3f; v[3] = .95f
        }
        assertEquals(0, held.attackHitsNative(PunchBand.FULL, .7f, .2f).first.size)
    }

    @Test fun fastDoubleKickBothLand() {
        val beats = listOf(30, 46, 90, 106, 150) // pairs ~186 ms apart
        val sig = signal(190) { i, v ->
            for (at in beats) { pulse(v, 0, i, at, 1f, .35f); pulse(v, 1, i, at, .95f, .4f) }
            v[3] = maxOf(v[0], v[1])
        }
        val (times, _) = sig.attackHitsNative(PunchBand.FULL, .7f, .2f)
        for (at in beats) assertTrue("double $at", near(times, at * hopUs / 1e6))
    }

    @Test fun nativeModeForcesTempoRealAndKeepsBand() {
        val c = CoverStageControls(reactBand = PunchBand.MID,
            player3d = CoverPlayer3dFx(custom = CoverPlayerCustom(
                syncLabMode = SyncLabMode.NATIVE_LIVE)))
        val forced = AveeSyncTest.controls(c, on = true)
        assertEquals(CoverReactMode.DIRECT, forced.reactMode)
        assertEquals(PunchBand.MID, forced.reactBand)
        val avee = AveeSyncTest.controls(CoverStageControls(), on = true)
        assertEquals(CoverReactMode.AVEE, avee.reactMode)
        assertEquals(PunchBand.FULL, avee.reactBand)
        // Official app untouched.
        assertEquals(c, AveeSyncTest.controls(c, on = false))
    }

    @Test fun nativePunchEvaluatesLikeHitAndJsonRoundTrip() {
        val c = CoverStageControls(shakeStrength = .8f,
            shakeTrigger = CoverShakeTrigger.KICK, shakeStyle = CoverShakeStyle.PUNCH,
            player3d = CoverPlayer3dFx(custom = CoverPlayerCustom(
                syncLabMode = SyncLabMode.NATIVE_LIVE)))
        val hits = CoverShakeHits(longArrayOf(1_000_000), floatArrayOf(1f))
        val out = FloatArray(CoverShake.SIZE)
        CoverShake.evaluateLab(c, SyncLabMode.NATIVE_LIVE, hits, 0f, 1_010_000, out)
        assertTrue(out[3] > .01f)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(SyncLabMode.NATIVE_LIVE, back.player3d.custom.syncLabMode)
    }

    @Test fun syncChoiceLivesInAudioTabNotPersonalizar() {
        val audio = File("app/src/main/java/com/eterno/visualizer/VisualizerEditorTabs.kt").readText()
        val panel = File("app/src/main/java/com/eterno/visualizer/CoverStagePanelSections.kt").readText()
        assertTrue(audio.contains("SINCRONIZAÇÃO (LABORATÓRIO)"))
        assertTrue(audio.contains("BANDA DO NATIVO AO VIVO"))
        assertTrue(!panel.contains("SyncLabMode.values()"))
        val gradle = File("app/build.gradle.kts").readText()
        assertTrue(gradle.contains("versionName = \"1.87.0-sync-nativo\""))
        assertTrue(gradle.contains("versionCode = 230"))
    }
}
