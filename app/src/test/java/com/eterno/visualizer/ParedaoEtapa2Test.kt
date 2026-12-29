package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.67.0 Paredão de Som, etapa 2 (qualidade): section choreography as pure
 * media-time logic, TikTok-safe 9:16 layout, layered atmosphere/embers in
 * the shader, SSAA only on Máximo export, new controls with defaults that
 * keep MVP projects opening with the same series/centre/push.
 */
class ParedaoEtapa2Test {
    // Calm intro 0-20s, heavy 20-60s (drop at 20s), calm break 60-80s,
    // heavy again from 80s (second drop).
    private fun map() = SectionMap(
        longArrayOf(20_000_000L, 60_000_000L, 80_000_000L),
        booleanArrayOf(false, true, false, true))

    private fun at(sec: Float, intensity: Float = 0.5f, drop: Float = 0f,
                   kick: Float = 0f, controls: ParedaoControls = ParedaoControls()) =
        ParedaoChoreography.evaluate(map(), (sec * 1_000_000f).toLong(),
            intensity, drop, kick, controls)

    @Test fun sectionsHaveDistinctBehaviour() {
        val intro = at(2f, intensity = 0.15f)
        assertTrue(intro.intro > 0.6f)
        assertTrue(intro.coneCalm < 0.75f)
        assertTrue(intro.smoke > 1.1f)
        assertTrue(intro.camZoom < 0f)
        assertEquals(0f, intro.build, 0.01f)
        val build = at(17f, intensity = 0.75f)
        assertTrue(build.build > 0.4f)
        assertTrue(build.ledChase > intro.ledChase)
        assertTrue(build.beam > intro.beam)
        assertTrue(build.embers > intro.embers)
        assertTrue(build.camZoom > intro.camZoom)
        val drop = at(20.2f, intensity = 0.95f, drop = 0.9f, kick = 1f)
        assertTrue(drop.drop > 0.8f)
        assertTrue(drop.energy > 0.85f)
        assertTrue(drop.embers > build.embers)
        assertTrue(drop.smoke < intro.smoke)
        val verse = at(40f, intensity = 0.8f)
        assertTrue(verse.verse > 0.8f)
        assertEquals(0f, verse.intro, 0.01f)
        assertEquals(0f, verse.breakW, 0.01f)
        val breakW = at(65f, intensity = 0.25f)
        assertTrue(breakW.breakW > 0.5f)
        assertTrue(breakW.coneCalm < 1f)
        assertTrue(breakW.smoke > verse.smoke)
        assertTrue(breakW.energy < verse.energy)
    }

    @Test fun choreographyIsDeterministicAndZeroMeansMvp() {
        assertEquals(at(17f, 0.75f), at(17f, 0.75f))
        assertEquals(at(20.2f, 0.95f, 0.9f, 1f), at(20.2f, 0.95f, 0.9f, 1f))
        val off = at(17f, 0.75f, controls = ParedaoControls(choreography = 0f))
        assertEquals(0f, off.camZoom, 0f)
        assertEquals(0f, off.camX, 0f)
        assertEquals(0f, off.camRoll, 0f)
        val locked = at(17f, 0.75f, controls = ParedaoControls(camera = 0f))
        assertEquals(0f, locked.camZoom, 0f)
        assertTrue(locked.build > 0.4f)
        val flat = ParedaoChoreography.evaluate(SectionMap.NONE, 5_000_000L,
            0.6f, 0f, 0f, ParedaoControls())
        assertTrue(flat.verse > 0.8f)
        assertTrue(flat.energy > 0.4f)
        val wild = ParedaoChoreography.evaluate(map(), -5L, Float.NaN,
            Float.POSITIVE_INFINITY, Float.NaN, ParedaoControls())
        assertTrue(wild.camZoom.isFinite() && wild.energy.isFinite())
    }

    @Test fun portraitLayoutClearsTikTokSafeZones() {
        val aspect = 9f / 16f
        val zones = SafeZones.Platform.TIKTOK.zones
        fun clear(box: FloatArray, label: String) {
            zones.forEach { z ->
                assertFalse("$label under ${z.label}",
                    z.overlaps(box[0], box[1], box[2], box[3]))
            }
        }
        val f = ParedaoLayout.PORTRAIT
        clear(ParedaoLayout.boxFrac(f.panelHalfX, f.panelHalfY, f.panelCenterY,
            aspect), "SS panel")
        clear(ParedaoLayout.titleTextBox(true, aspect), "title")
        val wall = ParedaoLayout.boxFrac(f.wallHalfX, f.wallHalfY,
            f.wallCenterY, aspect)
        assertTrue(wall[0] >= 0.05f && wall[2] <= 0.95f)
        val land = ParedaoLayout.LANDSCAPE
        assertEquals(0.80f, land.wallHalfX, 0f)
        assertEquals(0.40f, land.wallHalfY, 0f)
        assertEquals(0.06f, land.wallCenterY, 0f)
        assertEquals(0.24f, land.panelHalfX, 0f)
        assertEquals(-0.37f, land.titleCenterY, 0f)
        assertEquals(1.45f, land.titleScale, 0f)
    }

    @Test fun ssaaOnlyOnMaximoExportWithinCaps() {
        assertEquals(1.5f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1.5f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 1080, 1920, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(false, RenderQuality.HIGH,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.BALANCED,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.ECO,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            false, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 3840, 2160, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 1920, 1080, 2048), 0f)
    }

    @Test fun newControlsDefaultsRangesAndOldProjects() {
        val d = ParedaoControls()
        assertEquals(1f, d.choreography, 0f)
        assertEquals(1f, d.camera, 0f)
        assertEquals(1f, d.smoke, 0f)
        assertEquals(1f, d.embers, 0f)
        assertTrue(d.maxQualitySsaa)
        val wild = ParedaoControls(choreography = 9f, camera = -1f,
            smoke = Float.NaN, embers = 7f).sanitized()
        assertEquals(1.5f, wild.choreography, 0f)
        assertEquals(0f, wild.camera, 0f)
        assertEquals(1f, wild.smoke, 0f)
        assertEquals(2f, wild.embers, 0f)
        val original = StudioPreset.SHORT_PAREDAO.apply().copy(
            paredao = ParedaoControls(series = ParedaoSeries.FUNK,
                choreography = 0.4f, camera = 1.3f, smoke = 1.8f,
                embers = 0.2f, maxQualitySsaa = false))
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(original))
        assertEquals(original.paredao, restored.paredao)
        // An MVP-era paredao object: only the etapa 1 fields. Replaced as a
        // whole object, so the test does not depend on JSONObject key order.
        val mvp = VisualizerProjectStore.serialize(StudioPreset.PAREDAO.apply())
            .replace(Regex("""\"paredao\":\{[^}]*\}"""),
                "\"paredao\":{\"series\":\"HARDTEKK\",\"centerMode\":\"SS\"," +
                    "\"conePush\":1.4,\"ledIntensity\":1.0,\"dropOpen\":true," +
                    "\"dropOpenStrength\":1.0}")
        assertFalse(mvp.contains("choreography"))
        val migrated = VisualizerProjectStore.deserialize(mvp)
        assertEquals(ParedaoSeries.HARDTEKK, migrated.paredao.series)
        assertEquals(1.4f, migrated.paredao.conePush, 0.001f)
        assertEquals(1f, migrated.paredao.choreography, 0f)
        assertTrue(migrated.paredao.maxQualitySsaa)
    }
}
