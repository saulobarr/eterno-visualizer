package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SyncLabBlock187Test {
    private val c = CoverStageControls(shakeStrength = .8f,
        shakeTrigger = CoverShakeTrigger.KICK, shakeStyle = CoverShakeStyle.PUNCH)
    private val hits = CoverShakeHits(longArrayOf(1_000_000), floatArrayOf(1f))

    @Test fun punchModesHitOnAttackAndRestBetweenBeats() {
        for (mode in listOf(SyncLabMode.AVEE_PUNCH, SyncLabMode.ETERNO_PUNCH)) {
            val atHit = FloatArray(CoverShake.SIZE)
            CoverShake.evaluateLab(c, mode, hits, 0f, 1_010_000, atHit)
            assertTrue("$mode zoom punch", atHit[3] > .01f)
            val between = FloatArray(CoverShake.SIZE)
            CoverShake.evaluateLab(c, mode, hits, 0f, 3_900_000, between)
            assertTrue("$mode rests", abs(between[0]) + abs(between[1]) + abs(between[3]) < .001f)
        }
    }

    @Test fun pureModeIsContinuousTrembleWithoutPunch() {
        val out = FloatArray(CoverShake.SIZE)
        // No hit needed: sustained drive alone moves it (the old behaviour).
        CoverShake.evaluateLab(c, SyncLabMode.AVEE_PURE, CoverShakeHits.EMPTY, 1f, 250_000, out)
        assertTrue(out[3] > 0f)
        val punchNoHit = FloatArray(CoverShake.SIZE)
        CoverShake.evaluateLab(c, SyncLabMode.AVEE_PUNCH, CoverShakeHits.EMPTY, 1f, 250_000, punchNoHit)
        assertTrue(punchNoHit.all { it == 0f })
    }

    @Test fun testBuildKeepsCoverOutlineCircularAndDefaultsToPunch() {
        val forced = AveeSyncTest.controls(CoverStageControls(), on = true)
        assertEquals(CoverBorderLineMode.CIRCULAR, forced.player3d.custom.borderLineMode)
        assertEquals(SyncLabMode.AVEE_PUNCH, CoverPlayerCustom().syncLabMode)
        // Official app untouched.
        val plain = CoverStageControls()
        assertEquals(plain, AveeSyncTest.controls(plain, on = false))
    }

    @Test fun labModeSurvivesJsonRoundTrip() {
        val controls = CoverStageControls(player3d = CoverPlayer3dFx(
            custom = CoverPlayerCustom(syncLabMode = SyncLabMode.ETERNO_PUNCH)))
        val json = CoverStageJson.write(controls)
        val back = CoverStageJson.read(json)
        assertEquals(SyncLabMode.ETERNO_PUNCH, back.player3d.custom.syncLabMode)
    }
}
