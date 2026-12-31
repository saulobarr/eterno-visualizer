package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverDistortTest {
    @Test fun oldProjectsKeepTheNewDistortionsOff() {
        val c = CoverStageJson.read(org.json.JSONObject().put("distortWave", .3))
        assertEquals(0f, c.distortFx.ripple, 0f)
        assertEquals(0f, c.distortFx.kaleido, 0f)
        assertEquals(0f, c.distortFx.lens, 0f)
        assertEquals(0f, c.distortFx.slices, 0f)
        assertEquals(0f, c.distortFx.kick, 0f)
        assertEquals(CoverMirror.OFF, c.distortFx.mirror)
    }

    @Test fun newDistortionsRoundTripAndAreClamped() {
        val c = CoverStageControls(distortFx = CoverDistortFx(ripple = .4f, kaleido = .5f, lens = .6f,
            slices = .7f, mirror = CoverMirror.QUAD, kick = .8f))
        val r = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(.4f, r.distortFx.ripple, 1e-6f)
        assertEquals(.5f, r.distortFx.kaleido, 1e-6f)
        assertEquals(.6f, r.distortFx.lens, 1e-6f)
        assertEquals(.7f, r.distortFx.slices, 1e-6f)
        assertEquals(CoverMirror.QUAD, r.distortFx.mirror)
        assertEquals(.8f, r.distortFx.kick, 1e-6f)
        val wild = CoverStageControls(distortFx = CoverDistortFx(ripple = 4f, kick = -1f)).sanitized()
        assertEquals(1f, wild.distortFx.ripple, 0f)
        assertEquals(0f, wild.distortFx.kick, 0f)
    }

    @Test fun mirrorModesMatchTheShader() {
        assertEquals(listOf(0f, 1f, 2f, 3f), CoverMirror.values().map { it.shaderValue })
    }
}
