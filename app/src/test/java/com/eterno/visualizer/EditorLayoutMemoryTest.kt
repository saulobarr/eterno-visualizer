package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorLayoutMemoryTest {
    private val a = "11111111-1111-1111-1111-111111111111"
    private val b = "22222222-2222-2222-2222-222222222222"

    @Test fun eachProjectKeepsItsOwnLayout() {
        var raw = EditorLayoutMemory.write(null, a, EditorLayout(6, true, EditorPanelHeight.FULL))
        raw = EditorLayoutMemory.write(raw, b, EditorLayout(1, false, EditorPanelHeight.COMPACT))
        assertEquals(EditorLayout(6, true, EditorPanelHeight.FULL), EditorLayoutMemory.read(raw, a))
        assertEquals(EditorLayout(1, false, EditorPanelHeight.COMPACT), EditorLayoutMemory.read(raw, b))
    }

    @Test fun writingAgainReplacesOnlyThatProject() {
        var raw = EditorLayoutMemory.write(null, a, EditorLayout(6, true, EditorPanelHeight.FULL))
        raw = EditorLayoutMemory.write(raw, b, EditorLayout(1, false, EditorPanelHeight.COMPACT))
        raw = EditorLayoutMemory.write(raw, a, EditorLayout(0, false, EditorPanelHeight.MEDIUM))
        assertEquals(EditorLayout(0, false, EditorPanelHeight.MEDIUM), EditorLayoutMemory.read(raw, a))
        assertEquals(EditorLayout(1, false, EditorPanelHeight.COMPACT), EditorLayoutMemory.read(raw, b))
    }

    @Test fun unknownProjectHasNoLayout() {
        val raw = EditorLayoutMemory.write(null, a, EditorLayout(6, true, EditorPanelHeight.FULL))
        assertNull(EditorLayoutMemory.read(raw, b))
        assertNull(EditorLayoutMemory.read(null, a))
        assertNull(EditorLayoutMemory.read(raw, null))
        assertNull(EditorLayoutMemory.read(raw, "  "))
    }

    @Test fun corruptStorageIsIgnoredAndHealed() {
        assertNull(EditorLayoutMemory.read("{nada disso", a))
        val healed = EditorLayoutMemory.write("{nada disso", a, EditorLayout(1, false, EditorPanelHeight.COMPACT))
        assertEquals(EditorLayout(1, false, EditorPanelHeight.COMPACT), EditorLayoutMemory.read(healed, a))
    }

    @Test fun outOfRangeValuesAreClampedOnRead() {
        val raw = JSONObject().apply {
            put(a, JSONObject().apply {
                put("tab", 42); put("advanced", true); put("height", "GIGANTE")
            })
        }.toString()
        assertEquals(EditorLayout(EditorLayout.MAX_TAB, true, EditorPanelHeight.MEDIUM),
            EditorLayoutMemory.read(raw, a))
        val negative = JSONObject().apply {
            put(a, JSONObject().apply { put("tab", -3); put("height", "COMPACT") })
        }.toString()
        assertEquals(EditorLayout(0, false, EditorPanelHeight.COMPACT), EditorLayoutMemory.read(negative, a))
    }

    @Test fun aBlankProjectIdNeverWrites() {
        val raw = EditorLayoutMemory.write(null, " ", EditorLayout(6, true, EditorPanelHeight.FULL))
        assertEquals("", raw)
    }

    @Test fun theMapStaysBounded() {
        var raw: String? = null
        for (i in 0 until 100) {
            val id = "%08d-1111-1111-1111-111111111111".format(i)
            raw = EditorLayoutMemory.write(raw, id, EditorLayout(1, false, EditorPanelHeight.MEDIUM))
        }
        val keys = JSONObject(raw!!).keys().asSequence().toList()
        assertEquals(80, keys.size)
        // The most recent project is always there; the oldest ones fall out first.
        assertEquals(EditorLayout(1, false, EditorPanelHeight.MEDIUM),
            EditorLayoutMemory.read(raw, "%08d-1111-1111-1111-111111111111".format(99)))
        assertTrue(keys.none { it == "%08d-1111-1111-1111-111111111111".format(0) })
    }
}
