package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class BeatSyncCalibrationStoreTest {
    @Test fun manualOffsetsStayWithinAllowedRange() {
        assertEquals(350,BeatSyncCalibrationStore.normalized(550))
        assertEquals(-250,BeatSyncCalibrationStore.normalized(-400))
        assertEquals(20,BeatSyncCalibrationStore.normalized(21))
        assertEquals(-20,BeatSyncCalibrationStore.normalized(-21))
    }
    @Test fun outputProfilesHaveUniquePersistentKeys() {
        assertEquals(3,BeatSyncOutputRoute.values().size)
        assertEquals(3,BeatSyncOutputRoute.values().map { it.name }.distinct().size)
    }
}
