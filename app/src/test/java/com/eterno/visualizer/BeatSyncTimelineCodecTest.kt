package com.eterno.visualizer

import java.io.*
import org.junit.Assert.*
import org.junit.Test

class BeatSyncTimelineCodecTest {
    @Test fun multibandAnalysisRoundTripsBinaryCache() {
        val a=BeatSyncTimeline(
            timesUs=longArrayOf(0L,100_000L,200_000L),
            bass=floatArrayOf(0f,.8f,.3f),
            kickTimesUs=longArrayOf(100_000L),
            kickStrengths=floatArrayOf(.9f),
            sampleRate=44100,durationUs=300_000L,
            spectrum=ByteArray(3*64){it.toByte()},
            rhythm=BeatSyncRhythm(longArrayOf(110_000L),longArrayOf(130_000L),
                longArrayOf(100_000L,200_000L),longArrayOf(200_000L),120f),
            intensity=floatArrayOf(.1f,.9f,.6f),
            lowSpectrum=ByteArray(3*LOW_FRAME) { (it*5).toByte() },
            beat=floatArrayOf(.2f,1f,.4f),
            punch=ByteArray(3*PunchTracker.BANDS) { (it*17).toByte() },
            key=21
        )
        val bytes=ByteArrayOutputStream()
        DataOutputStream(bytes).use { BeatSyncTimelineCodec.write(it,a) }
        val b=DataInputStream(ByteArrayInputStream(bytes.toByteArray())).use {
            BeatSyncTimelineCodec.read(it)
        }
        assertArrayEquals(a.timesUs,b.timesUs)
        assertArrayEquals(a.bass,b.bass,0f)
        assertArrayEquals(a.spectrum,b.spectrum)
        assertArrayEquals(a.rhythm.snareTimesUs,b.rhythm.snareTimesUs)
        assertArrayEquals(a.rhythm.beatGridUs,b.rhythm.beatGridUs)
        assertEquals(120f,b.rhythm.bpm,0f)
        assertArrayEquals(a.intensity,b.intensity,0f)
        assertArrayEquals(a.lowSpectrum,b.lowSpectrum)
        assertArrayEquals(a.beat,b.beat,0f)
        assertArrayEquals(a.punch,b.punch)
        assertEquals(21,b.key)
    }
    @Test fun rejectUnknownCacheAndTruncatedFile() {
        try {
            DataInputStream(ByteArrayInputStream(byteArrayOf(0,1,2,3,0,0,0,2))).use {
                BeatSyncTimelineCodec.read(it)
            }
            fail("invalid header must not deserialize")
        } catch (_:IllegalArgumentException) { }
        try {
            DataInputStream(ByteArrayInputStream(byteArrayOf())).use {
                BeatSyncTimelineCodec.read(it)
            }
            fail("truncated cache must not deserialize")
        } catch (_:EOFException) { }
    }
}
