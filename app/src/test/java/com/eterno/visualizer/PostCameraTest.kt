package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PostCameraTest {
    private val out = FloatArray(PostCamera.SIZE)

    @Test fun hashIsDeterministicAndInRange() {
        for (i in 0 until 200) {
            val h = PostCamera.hash21(i.toFloat(), 11f)
            assertTrue(h in 0f..1f)
            assertEquals(h, PostCamera.hash21(i.toFloat(), 11f), 0f)
        }
    }

    @Test fun stillCameraWithoutBeatOrKick() {
        PostCamera.compute(3f, 0f, 0f, 0f, -1f, 0f, 1f, 0f, CameraShakePreset.PHONK, out)
        assertEquals(0f, out[0], 0f); assertEquals(0f, out[1], 0f)
        assertEquals(1f, out[3], 0f); assertEquals(0f, out[4], 0f)
        assertEquals(0f, out[7], 0f); assertEquals(0f, out[8], 0f)
    }

    @Test fun kickMovesTheCameraAndOffStopsIt() {
        PostCamera.compute(3f, 0f, 0f, 1f, .03f, 0f, 1f, 0f, CameraShakePreset.PHONK, out)
        assertTrue(out[3] > 1.01f)
        assertTrue(out[4] > .003f)
        PostCamera.compute(3f, 0f, 0f, 1f, .03f, 0f, 1f, 0f, CameraShakePreset.OFF, out)
        assertEquals(0f, out[0], 0f); assertEquals(1f, out[3], 0f)
        assertEquals(0f, out[5], 0f); assertEquals(0f, out[7], 0f)
    }

    @Test fun continuousBeatAloneDoesNotTriggerMotionBlur() {
        PostCamera.compute(3f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, CameraShakePreset.PHONK, out)
        assertEquals(0f, out[7], 0f); assertEquals(0f, out[8], 0f)
    }
}
