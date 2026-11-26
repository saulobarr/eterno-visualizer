package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EternoAppViewModelTest {

    @Test
    fun initialStateDefaultsMatchHomeScreenAndEmptySelection() {
        val state = EternoAppState()
        assertEquals("home", state.currentScreen)
        assertEquals(MainTab.HOME, state.mainTab)
        assertNull(state.activeProjectId)
        assertNull(state.exportingProjectId)
        assertFalse(state.isPlaying)
        assertEquals(0L, state.position)
        assertEquals(0L, state.duration)
    }

    @Test
    fun changingTrackClearsStaleKickEditsButSameTrackPreservesThem() {
        val state = EternoAppState(
            initialSettings = VisualizerSettings(kickEdits = "+1000,-2000")
        )
        state.clearStaleKickEditsIfTrackChanged(newTrackSameAsCurrent = true)
        assertEquals("+1000,-2000", state.settings.kickEdits)

        state.clearStaleKickEditsIfTrackChanged(newTrackSameAsCurrent = false)
        assertEquals("", state.settings.kickEdits)
    }
}
