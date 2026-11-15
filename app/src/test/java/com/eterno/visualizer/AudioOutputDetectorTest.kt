package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioOutputDetectorTest {
    // AudioDeviceInfo type values (stable public constants).
    private val speaker = 2
    private val wiredHeadset = 3
    private val wiredHeadphones = 4
    private val a2dp = 8
    private val usbHeadset = 22
    private val bleHeadset = 26

    @Test fun phoneAloneIsTheSpeaker() {
        assertEquals(BeatSyncOutputRoute.SPEAKER, AudioOutputDetector.classify(listOf(speaker)))
        assertEquals(BeatSyncOutputRoute.SPEAKER, AudioOutputDetector.classify(emptyList()))
    }

    @Test fun headphonesWinOverTheSpeaker() {
        assertEquals(BeatSyncOutputRoute.WIRED, AudioOutputDetector.classify(listOf(speaker, wiredHeadphones)))
        assertEquals(BeatSyncOutputRoute.WIRED, AudioOutputDetector.classify(listOf(speaker, wiredHeadset)))
        assertEquals(BeatSyncOutputRoute.WIRED, AudioOutputDetector.classify(listOf(speaker, usbHeadset)))
    }

    @Test fun bluetoothWinsOverEverything() {
        assertEquals(BeatSyncOutputRoute.BLUETOOTH, AudioOutputDetector.classify(listOf(speaker, wiredHeadphones, a2dp)))
        assertEquals(BeatSyncOutputRoute.BLUETOOTH, AudioOutputDetector.classify(listOf(speaker, bleHeadset)))
    }
}
