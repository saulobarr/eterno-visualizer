package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorPanelHeightTest {
    @Test fun dragUpGrowsDownShrinksSmallMovesStay() {
        assertEquals(EditorPanelHeight.FULL, EditorPanelHeight.MEDIUM.afterDrag(-120f))
        assertEquals(EditorPanelHeight.COMPACT, EditorPanelHeight.MEDIUM.afterDrag(120f))
        assertEquals(EditorPanelHeight.MEDIUM, EditorPanelHeight.MEDIUM.afterDrag(10f))
        assertEquals(EditorPanelHeight.FULL, EditorPanelHeight.FULL.afterDrag(-300f))
        assertEquals(EditorPanelHeight.COMPACT, EditorPanelHeight.COMPACT.afterDrag(300f))
    }

    @Test fun restoresSavedOrMigratesOldFlag() {
        assertEquals(EditorPanelHeight.COMPACT, EditorPanelHeight.restore("COMPACT", true))
        assertEquals(EditorPanelHeight.FULL, EditorPanelHeight.restore(null, true))
        assertEquals(EditorPanelHeight.MEDIUM, EditorPanelHeight.restore("junk", false))
        assertEquals(EditorPanelHeight.COMPACT, EditorPanelHeight.MEDIUM.afterTap())
    }
}
