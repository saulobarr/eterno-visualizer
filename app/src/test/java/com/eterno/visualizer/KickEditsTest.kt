package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class KickEditsTest {
    private val t = longArrayOf(1_000_000, 2_000_000, 3_000_000)
    private val s = floatArrayOf(.5f, .6f, .7f)

    @Test fun emptyEditsKeepAnalysis() {
        val (a, b) = KickEdits.NONE.apply(t, s)
        assertArrayEquals(t, a); assertEquals(3, b.size)
    }

    @Test fun removeHidesDetectedAndAddInserts() {
        val e = KickEdits.NONE.remove(2_010_000).add(2_500_000)
        val (a, b) = e.apply(t, s)
        assertArrayEquals(longArrayOf(1_000_000, 2_500_000, 3_000_000), a)
        assertEquals(KickEdits.ADDED_STRENGTH, b[1], 0f)
    }

    @Test fun removingAnAddedKickDropsIt() {
        val e = KickEdits.NONE.add(2_500_000).remove(2_500_000)
        assertTrue(e.isEmpty)
    }

    @Test fun addOverRemovedRestoresIt() {
        val e = KickEdits.NONE.remove(1_000_000).add(1_020_000)
        assertTrue(e.isEmpty)
    }

    @Test fun moveDetected() {
        val (a, _) = KickEdits.NONE.move(3_000_000, 3_400_000).apply(t, s)
        assertArrayEquals(longArrayOf(1_000_000, 2_000_000, 3_400_000), a)
    }

    @Test fun codecRoundTripAndGarbage() {
        val e = KickEdits(listOf(5L, 9L), listOf(7L))
        assertEquals(e, KickEdits.decode(e.encode()))
        assertEquals(KickEdits.NONE, KickEdits.decode("x;;a:-3,zz"))
        assertEquals("", KickEdits.NONE.encode())
    }

    @Test fun projectKeepsEdits() {
        val e = KickEdits(listOf(1_500_000L), listOf(2_000_000L)).encode()
        val back = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(VisualizerSettings(kickEdits = e)))
        assertEquals(e, back.kickEdits)
    }

    @Test fun snapToSixteenths() {
        val grid = longArrayOf(0, 400_000, 800_000)
        assertEquals(100_000L, KickEditorLogic.snap(110_000, grid))
        assertEquals(400_000L, KickEditorLogic.snap(390_000, grid))
        assertEquals(123L, KickEditorLogic.snap(123, LongArray(0)))
    }

    @Test fun windowClampsToSong() {
        val w = KickEditorLogic.window(0, 4_000_000, 60_000_000)
        assertEquals(0L, w.first)
        val end = KickEditorLogic.window(59_900_000, 4_000_000, 60_000_000)
        assertEquals(56_000_000L, end.first)
    }
}

class QuickPreviewTest {
    @org.junit.Test fun lightSameShapeFiveSeconds() {
        val full = EternoExportOptions(size = ExportSize.PORTRAIT_1440, endMs = 60_000L)
        val o = QuickPreview.options(full, 58_000L, 60_000L)
        org.junit.Assert.assertEquals(ExportSize.PORTRAIT_480, o.size)
        org.junit.Assert.assertEquals(60_000L, o.endMs)
        org.junit.Assert.assertTrue(o.endMs - o.startMs in 1_000L..5_000L)
        val sq = QuickPreview.sizeFor(ExportSize.SQUARE_1080)
        org.junit.Assert.assertEquals(ExportLayout.SQUARE, sq.layout)
    }
}
