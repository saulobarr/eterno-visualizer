package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AacPrimingTest {
    private val rate = 44_100
    private fun framePts(n: Int) = n * 1024L * 1_000_000L / rate

    @Test fun delayOf2048SamplesMatchesTheRedmiMeasurement() {
        // 46.4 ms of leading silence measured in the 14/11 Phonk Pulse export.
        assertEquals(46_439L, AacPriming.delayUsForSamples(2048, rate))
    }

    @Test fun firstTwoFramesArePrimingAndTheThirdStartsAtZero() {
        val delay = AacPriming.delayUsForSamples(2048, rate)
        assertNull(AacPriming.shift(framePts(0), delay))
        assertNull(AacPriming.shift(framePts(1), delay))
        assertEquals(0L, AacPriming.shift(framePts(2), delay))
        assertEquals(framePts(3) - delay, AacPriming.shift(framePts(3), delay))
    }

    @Test fun roundingDoesNotDropARealFrame() {
        val delay = AacPriming.delayUsForSamples(2048, rate)
        assertEquals(0L, AacPriming.shift(framePts(2) - 1, delay))
    }

    @Test fun timestampsStayMonotonic() {
        val delay = AacPriming.delayUsForSamples(2048, 48_000)
        val out = (0 until 50).mapNotNull { AacPriming.shift(it * 1024L * 1_000_000L / 48_000, delay) }
        assertEquals(out.sorted(), out)
        assertEquals(48, out.size)
    }

    @Test fun negativeFirstPtsDoesNotDoubleSubtractDelay() {
        val delay = AacPriming.delayUsForSamples(2048, rate)
        val firstPts = -delay
        assertNull(AacPriming.compensate(-delay, delay, firstPts))
        assertNull(AacPriming.compensate(framePts(1) - delay, delay, firstPts))
        assertEquals(0L, AacPriming.compensate(0L, delay, firstPts))
        assertEquals(framePts(1), AacPriming.compensate(framePts(1), delay, firstPts))
    }

    @Test fun zeroBasedFirstPtsSubtractsDeclaredDelay() {
        val delay = AacPriming.delayUsForSamples(2048, rate)
        assertNull(AacPriming.compensate(framePts(0), delay, 0L))
        assertNull(AacPriming.compensate(framePts(1), delay, 0L))
        assertEquals(0L, AacPriming.compensate(framePts(2), delay, 0L))
        assertEquals(framePts(3) - delay, AacPriming.compensate(framePts(3), delay, 0L))
    }

    @Test fun declaredDelayUsReturnsZeroWhenFormatIsNullOrUndeclared() {
        assertEquals(0L, AacPriming.declaredDelayUs(null, rate))
    }
}
