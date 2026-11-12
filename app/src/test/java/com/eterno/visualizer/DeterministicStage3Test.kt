package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeterministicStage3Test {
    private fun timeline(): BeatSyncTimeline {
        val times = longArrayOf(0L, 50_000L, 100_000L, 150_000L, 200_000L)
        val bands = ByteArray(times.size * 64) { idx -> ((idx * 17) % 256).toByte() }
        return BeatSyncTimeline(times, floatArrayOf(0f, .5f, 1f, .3f, 0f),
            longArrayOf(100_000L), floatArrayOf(.99f), 44100, 200_000L, bands)
    }

    @Test fun previewAndExportHaveIdenticalAudioAtSameTime() {
        val t = timeline()
        val outA = BeatSyncFrame(); val outB = BeatSyncFrame()
        val sA = FloatArray(64); val sB = FloatArray(64)
        DeterministicRenderSampler(t).sampleAt(100_000L, 1f, .7f, 0, outA, sA)
        val plan = ExportPlan(ExportSize.PORTRAIT_720, fps = 30, durationUs = 250_000L)
        DeterministicRenderSampler(t).sampleExport(plan, 3L, 1f, .7f, 0, outB, sB)
        assertEquals(outA.mediaTimeUs, outB.mediaTimeUs)
        assertEquals(outA.bass, outB.bass, .000001f)
        assertEquals(outA.kick, outB.kick, .000001f)
        assertTrue(sA.contentEquals(sB))
    }

    @Test fun seekingBackwardAndForwardDoesNotChangeAFrame() {
        val sampler = DeterministicRenderSampler(timeline())
        val beat = BeatSyncFrame(); val spectrum = FloatArray(64)
        sampler.sampleAt(120_000L, 1f, .70f, 0, beat, spectrum)
        val bass = beat.bass; val kick = beat.kick; val before = spectrum.clone()
        sampler.sampleAt(10_000L, 1f, .70f, 0, beat, spectrum)
        sampler.sampleAt(200_000L, 1f, .70f, 0, beat, spectrum)
        sampler.sampleAt(120_000L, 1f, .70f, 0, beat, spectrum)
        assertEquals(bass, beat.bass, .000001f)
        assertEquals(kick, beat.kick, .000001f)
        assertTrue(before.contentEquals(spectrum))
    }

    @Test fun offsetIsSignedAndClampedAtZero() {
        assertEquals(70_000L, MusicTimebase.adjustedUs(100_000L, 30))
        assertEquals(140_000L, MusicTimebase.adjustedUs(100_000L, -40))
        assertEquals(0L, MusicTimebase.adjustedUs(100_000L, 200))
    }

    @Test fun deterministicSpectrumDoesNotDependOnPreviousFrames() {
        val engine = SpectrumEngine()
        val settings = VisualizerSettings(barCount = 32)
        engine.updateFromTimeline(listOf(.2f, .8f), settings, 100_000L)
        val a = engine.level(20); val timeA = engine.time
        engine.updateFromTimeline(listOf(.7f, .1f), settings, 900_000L)
        engine.updateFromTimeline(listOf(.2f, .8f), settings, 100_000L)
        assertEquals(a, engine.level(20), .000001f)
        assertEquals(timeA, engine.time, .000001f)
    }

    @Test fun newScenesHideArbitraryTitleAndReduceOverlays() {
        val previous = VisualizerSettings(centerText = "Meu texto", composition = CompositionProject().addEffect(EffectKind.HALO))
        val flame = StudioPreset.FLAME_REACTOR.curatedFor(previous)
        assertFalse(flame.centerTextEnabled)
        assertFalse(flame.composition.layer(LayerId.TITLE).visible)
        assertFalse(flame.composition.layer(LayerId.SPECTRUM).visible)
        assertTrue(flame.composition.effects.isEmpty())
        assertEquals("Meu texto", flame.centerText)
        assertEquals(previous.beatSyncOffsetMs, flame.beatSyncOffsetMs)
        assertEquals(previous.exportFps, flame.exportFps)
    }

    @Test fun familiarThreePresetsKeepTheirMainStyles() {
        val s = VisualizerSettings()
        assertEquals(StudioPreset.NIGHTDRIVE.apply().style, StudioPreset.NIGHTDRIVE.curatedFor(s).style)
        assertEquals(StudioPreset.IMPACT.apply().style, StudioPreset.IMPACT.curatedFor(s).style)
        assertEquals(StudioPreset.SILK.apply().style, StudioPreset.SILK.curatedFor(s).style)
    }
}
