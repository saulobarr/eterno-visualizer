package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverParticlesTest {
    private fun bursts(vararg pairs: Pair<Float, Float>): Triple<FloatArray, FloatArray, FloatArray> {
        val age = FloatArray(SparkBursts.MAX_BURSTS)
        val strength = FloatArray(SparkBursts.MAX_BURSTS)
        val seed = FloatArray(SparkBursts.MAX_BURSTS)
        pairs.forEachIndexed { i, (a, s) -> age[i] = a; strength[i] = s; seed[i] = i.toFloat() }
        return Triple(age, strength, seed)
    }

    @Test fun offEmitsNothing() {
        val (a, s, sd) = bursts(.1f to 1f)
        assertEquals(0, CoverParticles.filter(CoverParticleStyle.OFF, 1, a, s, sd))
    }

    @Test fun filterDropsDeadAndWeakKicksAndKeepsOrder() {
        // Newest first: alive strong, weak, alive, too old for rain (1.2 s).
        val (a, s, sd) = bursts(.05f to .9f, .2f to .2f, .5f to .5f, 1.5f to 1f)
        val n = CoverParticles.filter(CoverParticleStyle.RAIN, 4, a, s, sd)
        assertEquals(2, n)
        assertArrayEquals(floatArrayOf(.05f, .5f), a.copyOf(n), 0f)
        assertArrayEquals(floatArrayOf(0f, 2f), sd.copyOf(n), 0f)
        // Embers live longer, so the old kick stays.
        val (a2, s2, sd2) = bursts(.05f to .9f, .2f to .2f, .5f to .5f, 1.5f to 1f)
        assertEquals(3, CoverParticles.filter(CoverParticleStyle.EMBERS, 4, a2, s2, sd2))
    }

    @Test fun lightningNeedsAStrongKickAndBurstsAreCapped() {
        val (a, s, sd) = bursts(.05f to .5f, .10f to .7f)
        assertEquals(1, CoverParticles.filter(CoverParticleStyle.LIGHTNING, 2, a, s, sd))
        assertEquals(.10f, a[0], 0f)
        val many = Array(SparkBursts.MAX_BURSTS) { (it * .1f) to 1f }
        val (a3, s3, sd3) = bursts(*many)
        assertEquals(CoverParticles.MAX_BURSTS,
            CoverParticles.filter(CoverParticleStyle.EMBERS, many.size, a3, s3, sd3))
    }

    @Test fun colourModes() {
        val out = FloatArray(4)
        CoverParticles.color(CoverFxColor.COVER, floatArrayOf(.2f, .3f, .4f), out)
        assertEquals(1f, out[3], 0f)
        CoverParticles.color(CoverFxColor.WHITE, floatArrayOf(.2f, .3f, .4f), out)
        assertArrayEquals(floatArrayOf(1f, 1f, 1f, 0f), out, 0f)
        CoverParticles.color(CoverFxColor.CUSTOM, floatArrayOf(.2f, .3f, .4f), out)
        assertArrayEquals(floatArrayOf(.2f, .3f, .4f, 0f), out, 0f)
    }

    @Test fun settingsRoundTripAndOldProjectsStayOff() {
        val old = CoverStageJson.read(JSONObject().put("fxGrain", .1))
        assertEquals(CoverParticleStyle.OFF, old.particleStyle)
        assertEquals(CoverRingStyle.OFF, old.ringStyle)
        val c = CoverStageControls(particleStyle = CoverParticleStyle.SMOKE, particleAmount = .8f,
            particleSize = .2f, particleSpeed = .9f, particleColor = CoverFxColor.CUSTOM,
            particleColorHex = "#11AA22", ringStyle = CoverRingStyle.DOTS, ringAmount = .4f,
            ringGap = .7f, ringColor = CoverFxColor.WHITE, ringColorHex = "#2233FF")
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val bad = CoverStageControls(particleAmount = Float.NaN, ringGap = 3f, particleColorHex = "azul").sanitized()
        assertEquals(.60f, bad.particleAmount, 0f)
        assertEquals(1f, bad.ringGap, 0f)
        assertEquals("#FFB347", bad.particleColorHex)
    }

    @Test fun newStylesKeepTheirIdsAndLiveInsideTheBurstWindow() {
        val ids = listOf(CoverParticleStyle.CONFETTI to 6, CoverParticleStyle.BUBBLES to 7,
            CoverParticleStyle.PETALS to 8, CoverParticleStyle.STARS to 9, CoverParticleStyle.SNOW to 10,
            CoverParticleStyle.FIREWORKS to 11, CoverParticleStyle.GLITTER to 12)
        ids.forEach { (style, id) -> assertEquals(id, style.shaderValue) }
        CoverParticleStyle.values().filter { it != CoverParticleStyle.OFF }.forEach {
            val life = CoverParticles.lifeSec(it)
            assert(life > 0f && life <= SparkBursts.MAX_LIFE_S) { "${it.name} life $life" }
        }
        val c = CoverStageJson.read(CoverStageJson.write(CoverStageControls(particleStyle = CoverParticleStyle.FIREWORKS)))
        assertEquals(CoverParticleStyle.FIREWORKS, c.particleStyle)
    }
}
