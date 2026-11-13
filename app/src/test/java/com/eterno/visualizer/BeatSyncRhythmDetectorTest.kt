package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class BeatSyncRhythmDetectorTest {
    @Test fun knownSyntheticClickGridEstimatesBpmAndInstruments() {
        val times=LongArray(210) { it * 10_000L }
        val kick=longArrayOf(200_000L,700_000L,1_200_000L,1_700_000L)
        val snare=FloatArray(times.size)
        val hat=FloatArray(times.size)
        val bass=FloatArray(times.size)
        for(t in kick){val idx=(t/10_000).toInt();snare[idx]=1.45f;bass[idx]=1f}
        for(i in 0..7)hat[10+i*20]=1.3f
        val result=BeatSyncRhythmDetector.analyze(times,snare,hat,kick,bass)
        assertEquals(120f,result.bpm,.01f)
        assertEquals(4,result.snareTimesUs.size)
        assertEquals(8,result.hatTimesUs.size)
        assertTrue(result.beatGridUs.isNotEmpty())
        val truth=BeatSyncRhythmMetrics.measure(kick,result.snareTimesUs,25_000L)
        assertEquals(1f,truth.precision,0f)
        assertEquals(1f,truth.recall,0f)
        assertEquals(0f,truth.maxErrorMs,0f)
    }

    @Test fun constantSpectralEnergyDoesNotProduceFalseOnsets() {
        val times=LongArray(250){it*10_000L}
        val levels=FloatArray(times.size){.13f}
        val result=BeatSyncRhythmDetector.analyze(times,levels,levels,LongArray(0),
            FloatArray(times.size){.5f})
        assertEquals(0,result.snareTimesUs.size)
        assertEquals(0,result.hatTimesUs.size)
        assertEquals(0f,result.bpm,0f)
        assertEquals(0,result.dropTimesUs.size)
    }

    @Test fun eventEnvelopesAreStatelessAcrossSeeks() {
        val arr=longArrayOf(100_000L,500_000L,900_000L)
        val original=BeatSyncRhythmDetector.envelope(arr,510_000L,120f)
        BeatSyncRhythmDetector.envelope(arr,990_000L,120f)
        BeatSyncRhythmDetector.envelope(arr,35_000L,120f)
        assertEquals(original,BeatSyncRhythmDetector.envelope(arr,510_000L,120f),0f)
        assertTrue(original>.5f)
        assertEquals(0f,BeatSyncRhythmDetector.envelope(arr,0L,120f),0f)
    }

    @Test fun scoresUseRealToleranceAndAvoidDoubleMatching() {
        val ideal=longArrayOf(1_000_000L,1_500_000L,2_000_000L)
        val found=longArrayOf(1_020_000L,1_530_000L,1_533_000L)
        val m=BeatSyncRhythmMetrics.measure(ideal,found,35_000L)
        assertEquals(2,m.matches)
        assertEquals(2f/3f,m.precision,.001f)
        assertEquals(2f/3f,m.recall,.001f)
        assertEquals(30f,m.maxErrorMs,.001f)
    }
}
