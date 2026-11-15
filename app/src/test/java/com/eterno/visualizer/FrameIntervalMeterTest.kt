package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrameIntervalMeterTest {
    @Test fun steadySixtyFps() {
        val m = FrameIntervalMeter()
        var t = 1_000_000_000L
        repeat(61) { m.onFrame(t); t += 16_666_667L }
        val s = m.summary(60)!!
        assertEquals(16.7f, s.p50Ms, 0.1f)
        assertEquals(0, s.janks)
        assertEquals(60, s.frames)
    }

    @Test fun countsJanksAboveOneAndAHalfFrames() {
        val m = FrameIntervalMeter()
        var t = 1_000_000_000L
        repeat(50) { i -> m.onFrame(t); t += if (i % 10 == 9) 50_000_000L else 16_666_667L }
        val s = m.summary(60)!!
        assertEquals(4, s.janks)          // intervals after frames 9, 19, 29, 39
        assertEquals(50f, s.maxMs, 0.1f)
    }

    @Test fun pausesAreNotFrames() {
        val m = FrameIntervalMeter()
        m.onFrame(1_000_000_000L)
        m.onFrame(5_000_000_000L)        // 4 s in background
        assertNull(m.summary(30))
    }
}
