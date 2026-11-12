package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompositionFoundationTest {
    @Test fun retainsAllLayersWhenOneChanges() {
        val original = CompositionProject()
        val newCamera = original.layer(LayerId.CAMERA).copy(
            visible = false, audioRoute = AudioRoute.BASS, opacity = 0.55f)
        val changed = original.withLayer(newCamera)
        assertEquals(5, changed.layers.size)
        assertFalse(changed.layer(LayerId.CAMERA).visible)
        assertEquals(AudioRoute.BASS, changed.layer(LayerId.CAMERA).audioRoute)
        assertTrue(changed.layer(LayerId.BACKGROUND).visible)
        assertTrue(original.layer(LayerId.CAMERA).visible)
    }

    @Test fun routesOnlyRequestedAudioComponents() {
        val config = LayerConfig(LayerId.CAMERA, audioRoute = AudioRoute.KICK, reactivity = 2f)
        val signal = CompositionAudio.sample(config, bass = .90f, kick = .60f)
        assertEquals(0f, signal.bass, .0001f)
        assertEquals(1.2f, signal.kick, .0001f)
        val zero = CompositionAudio.sample(config.copy(audioRoute = AudioRoute.NONE), 1f, 1f)
        assertEquals(0f, zero.total, .0001f)
        assertEquals(0f, CompositionAudio.sample(config.copy(visible = false), 1f, 1f).total, .0001f)
    }

    @Test fun clampsMalformedLayerParameters() {
        val invalid = LayerConfig(LayerId.PARTICLES, opacity = -4f, reactivity = 8f)
        val fixed = CompositionProject().withLayer(invalid).layer(LayerId.PARTICLES)
        assertEquals(0f, fixed.opacity, .0001f)
        assertEquals(2f, fixed.reactivity, .0001f)
    }

    @Test fun frameTimestampsHaveNoAccumulatedDrift() {
        val plan = ExportPlan(ExportSize.PORTRAIT_1080, 30, durationUs = 3_000_000L)
        assertEquals(90L, plan.frameCount)
        assertEquals(0L, plan.timeUs(0))
        assertEquals(1_000_000L, plan.timeUs(30))
        assertEquals(2_966_666L, plan.timeUs(89))
    }

    @Test fun frameCountRespectsNonIntegerSecondDurations() {
        val plan = ExportPlan(ExportSize.PORTRAIT_720, 24, durationUs = 1_050_000L)
        assertEquals(26L, plan.frameCount)
        assertEquals(1_041_666L, plan.timeUs(25))
    }

    @Test fun exportSamplerUsesSameSongTimeTwice() {
        val timeline = BeatSyncTimeline(
            timesUs = longArrayOf(0L, 100_000L, 200_000L),
            bass = floatArrayOf(0f, .8f, 0f),
            kickTimesUs = longArrayOf(100_000L),
            kickStrengths = floatArrayOf(1f),
            sampleRate = 44_100,
            durationUs = 200_000L
        )
        val sampler = ExportAudioSampler(timeline)
        val plan = ExportPlan(durationUs = 200_000L, fps = 30)
        val first = BeatSyncFrame()
        val second = BeatSyncFrame()
        sampler.sampleFrame(plan, 3, first)
        sampler.sampleFrame(plan, 3, second)
        assertEquals(first.mediaTimeUs, second.mediaTimeUs)
        assertEquals(first.kick, second.kick, .0001f)
        assertTrue(first.kick > .1f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFrameOutsideValidRange() {
        ExportPlan(durationUs = 1_000_000L).timeUs(30)
    }
}
