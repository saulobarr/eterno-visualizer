package com.eterno.visualizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CinemaEngineTest {

    @Test
    fun cinemaModeOffProducesAllZeroNeutralOutput() {
        val out = FloatArray(CinemaEngine.SIZE) { 99f }
        CinemaEngine.compute(
            mediaSec = 12.5f,
            beat = 0.9f,
            kick = 1.0f,
            kickAge = 0.02f,
            dropEnv = 0.8f,
            mode = CinemaMode.OFF,
            flareLevel = 1.0f,
            barsEnabled = true,
            quality = RenderQuality.HIGH,
            out = out
        )
        assertArrayEquals(FloatArray(CinemaEngine.SIZE) { 0f }, out, 1e-6f)
    }

    @Test
    fun cinemaEngineIsStrictlyDeterministicAtSameMediaTime() {
        val a = FloatArray(CinemaEngine.SIZE)
        val b = FloatArray(CinemaEngine.SIZE)
        CinemaEngine.compute(
            mediaSec = 42.125f, beat = 0.72f, kick = 0.91f, kickAge = 0.03f,
            dropEnv = 0.65f, mode = CinemaMode.NOCTURNE_AMBER, flareLevel = 0.85f,
            barsEnabled = true, quality = RenderQuality.BALANCED, out = a
        )
        CinemaEngine.compute(
            mediaSec = 42.125f, beat = 0.72f, kick = 0.91f, kickAge = 0.03f,
            dropEnv = 0.65f, mode = CinemaMode.NOCTURNE_AMBER, flareLevel = 0.85f,
            barsEnabled = true, quality = RenderQuality.BALANCED, out = b
        )
        assertArrayEquals(a, b, 0f)
        assertTrue(a[0] > 0.3f)   // flareGain active
        assertTrue(a[6] > 0f)     // dropBreathZoom active
        assertTrue(a[7] > 0.2f)   // radialCa active
        assertTrue(a[8] > 0.7f)   // filmicGrade active
        assertTrue(a[9] > 0.03f)  // letterbox active
    }

    @Test
    fun dropOpensLetterboxAndEcoScalesOpticsDown() {
        val calm = FloatArray(CinemaEngine.SIZE)
        val drop = FloatArray(CinemaEngine.SIZE)
        val eco = FloatArray(CinemaEngine.SIZE)
        CinemaEngine.compute(10f, 0.5f, 0.8f, 0.02f, 0f,
            CinemaMode.PHONK_OVERDRIVE, 1f, true, RenderQuality.HIGH, calm)
        CinemaEngine.compute(10f, 0.5f, 0.8f, 0.02f, 1f,
            CinemaMode.PHONK_OVERDRIVE, 1f, true, RenderQuality.HIGH, drop)
        CinemaEngine.compute(10f, 0.5f, 0.8f, 0.02f, 1f,
            CinemaMode.PHONK_OVERDRIVE, 1f, true, RenderQuality.ECO, eco)

        assertTrue(drop[9] < calm[9])   // letterbox subtly breathes open on drop
        assertTrue(drop[0] > calm[0])   // flare grows on drop
        assertTrue(drop[6] > calm[6])   // drop camera breath increases
        assertTrue(eco[0] < drop[0])    // ECO scales flare down
        assertTrue(eco[7] < drop[7])    // ECO scales radial CA down
    }

    @Test
    fun rebornCinemaPresetAndProjectStoreRoundTrip() {
        val preset = StudioPreset.REBORN_CINEMA.apply()
        assertEquals(StudioScene.FELINE_REBORN, preset.scene)
        assertEquals(CinemaMode.NOCTURNE_AMBER, preset.cinemaMode)
        assertEquals(FelineEarStyle.ORGANIC, preset.felineEarStyle)
        assertEquals(RebornBackground.GRID, preset.rebornBackground)
        assertTrue(preset.cinemaBars)
        assertEquals("#F8910E", preset.customColorMiddle)

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(preset))
        assertEquals(CinemaMode.NOCTURNE_AMBER, restored.cinemaMode)
        assertEquals(preset.cinemaFlare, restored.cinemaFlare, 1e-4f)
        assertTrue(restored.cinemaBars)

        // Legacy projects without cinema keys default to OFF.
        val legacyJson = org.json.JSONObject(VisualizerProjectStore.serialize(VisualizerSettings())).apply {
            remove("cinemaMode")
            remove("cinemaFlare")
            remove("cinemaBars")
        }.toString()
        val legacy = VisualizerProjectStore.deserialize(legacyJson)
        assertEquals(CinemaMode.OFF, legacy.cinemaMode)
        assertEquals(0f, legacy.cinemaFlare, 1e-6f)
        assertFalse(legacy.cinemaBars)
    }

    @Test
    fun postShaderDeclaresCinemaUniformsAndFilmicToneMap() {
        val post = FelineAveeShader.POST
        assertTrue(post.contains("uniform float uCinemaFlare;"))
        assertTrue(post.contains("uniform vec3 uCinemaFlareColor;"))
        assertTrue(post.contains("uniform float uCinemaCa;"))
        assertTrue(post.contains("uniform float uCinemaFilmic;"))
        assertTrue(post.contains("uniform float uCinemaLetterbox;"))
        assertTrue(post.contains("filmicToneMap"))
    }
}
