package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsHistoryTest {
    @Test fun sliderDragIsOneStep() {
        val h = SettingsHistory<Int>()
        var v = 0
        for (i in 1..20) { h.record(v, 1000L + i * 30L); v = i }
        assertEquals(0, h.undo(v))
        assertFalse(h.canUndo)
    }

    @Test fun separateChangesUndoAndRedoInOrder() {
        val h = SettingsHistory<String>()
        h.record("a", 0L)
        h.record("b", 5_000L)
        val c = "c"
        assertEquals("b", h.undo(c))
        assertEquals("a", h.undo("b"))
        assertNull(h.undo("a"))
        assertEquals("b", h.redo("a"))
        assertEquals("c", h.redo("b"))
        assertFalse(h.canRedo)
    }

    @Test fun newChangeClearsRedo() {
        val h = SettingsHistory<Int>()
        h.record(1, 0L)
        h.undo(2)
        assertTrue(h.canRedo)
        h.record(1, 9_000L)
        assertFalse(h.canRedo)
    }

    @Test fun limitDropsOldest() {
        val h = SettingsHistory<Int>(limit = 3)
        for (i in 0 until 10) h.record(i, i * 10_000L)
        assertEquals(9, h.undo(10)); assertEquals(8, h.undo(9)); assertEquals(7, h.undo(8))
        assertNull(h.undo(7))
    }
}
