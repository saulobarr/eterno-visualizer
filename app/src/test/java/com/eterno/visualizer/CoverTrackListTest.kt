package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@org.junit.Ignore("diagnostic") class CoverTrackListTest {
    private val text = """
        0:00 Abertura
        3:25 - Segunda
        garbage line
        1:02:10 | Final
        7:61 bad seconds
        10:00 — Terceira
    """.trimIndent()

    @Test
    fun parsesTimesAndTitlesInOrder() {
        val t = CoverTrackList.parse(text)
        assertEquals(listOf(0f, 205f, 600f, 3730f), t.map { it.startSec })
        assertEquals(listOf("Abertura", "Segunda", "Terceira", "Final"), t.map { it.title })
        assertEquals("Faixa 1", CoverTrackList.parse("1:00")[0].title)
        assertEquals(CoverTrackList.MAX_TRACKS,
            CoverTrackList.parse((0 until 60).joinToString("\n") { "$it:00 T$it" }).size)
    }

    @Test
    fun chaptersFollowYouTubeRules() {
        val t = CoverTrackList.parse(text)
        assertEquals("0:00 Abertura\n3:25 Segunda\n10:00 Terceira\n1:02:10 Final", CoverTrackList.chapters(t))
        assertTrue(CoverTrackList.chapterIssues(t, 4000f).isEmpty())
        assertTrue(CoverTrackList.chapterIssues(CoverTrackList.parse("0:05 A\n1:00 B\n2:00 C"), 0f).isNotEmpty())
        assertTrue(CoverTrackList.chapterIssues(CoverTrackList.parse("0:00 A\n1:00 B"), 0f).isNotEmpty())
        assertTrue(CoverTrackList.chapterIssues(CoverTrackList.parse("0:00 A\n0:05 B\n1:00 C"), 0f).isNotEmpty())
    }

    @Test
    fun highlightAndScrollComeFromMediaTime() {
        val tracks = (0 until 10).map { CoverTrackList.Track(it * 60f, "T$it") }
        val out = FloatArray(CoverTrackList.STATE_SIZE)
        // Track 0: list at the top, first row highlighted.
        CoverTrackList.state(tracks, 5, 30f, 600f, out)
        assertEquals(0f, out[5], 0f); assertEquals(0f, out[1], 0f); assertEquals(.5f, out[4], 1e-4f)
        // Track 3 just started: the list scrolls from row 1 to row 2, highlight moves from 2 to 3.
        CoverTrackList.state(tracks, 5, 180f, 600f, out)
        assertEquals(1f, out[5], 0f)
        assertEquals(0f, out[0], 1e-6f)
        assertEquals(2f, out[1], 0f); assertEquals(1f, out[2], 0f); assertEquals(0f, out[3], 1e-6f)
        CoverTrackList.state(tracks, 5, 180f + CoverTrackList.MOVE, 600f, out)
        assertEquals(1f, out[0], 1e-6f); assertEquals(1f, out[3], 1e-6f); assertEquals(-1f, out[2], 0f)
        // End of the list: the window stops at the last rows.
        CoverTrackList.state(tracks, 5, 590f, 600f, out)
        assertEquals(5f, out[5] + out[0], 1e-6f)
        assertEquals(9f, out[5] + out[1], 0f)
        assertTrue(out[6] <= CoverTrackList.SLOTS)
        // Before the first track starts nothing is highlighted.
        CoverTrackList.state(listOf(CoverTrackList.Track(10f, "A")), 5, 2f, 60f, out)
        assertEquals(0f, out[7], 0f)
    }

    @Test
    fun controlsSaveAndStayInRange() {
        val c = CoverStageControls(trackEnabled = true, trackList = text, trackCorner = CoverCorner.BOTTOM_RIGHT, trackRows = 7)
        val back = CoverStageJson.read(CoverStageJson.write(c))
        assertEquals(text, back.trackList)
        assertEquals(CoverCorner.BOTTOM_RIGHT, back.trackCorner)
        assertEquals(7, back.trackRows)
        val bad = CoverStageControls(trackRows = 40, trackSize = 3f, trackColorHex = "x").sanitized()
        assertEquals(CoverTrackList.MAX_ROWS, bad.trackRows)
        assertEquals(1f, bad.trackSize, 0f)
        assertEquals("#FFD166", bad.trackColorHex)
    }

    @Test
    fun theListBelongsToTheMix() {
        val c = CoverStageControls(trackEnabled = true, trackList = text)
        val style = StudioStyles.capture(VisualizerSettings(cover = c))
        assertEquals("", style.cover.trackList)
        val single = EternoBatchExport.settingsFor(VisualizerSettings(cover = c), "song.mp3")
        assertTrue(!single.cover.trackEnabled)
        // The safe-zone guide sees the panel and can push it out of a band.
        val box = CoverSafeZones.boxes(c, 9f / 16f)[CoverSafeZones.Item.TRACKS]!!
        assertTrue(box[3] <= .5f && box[1] < box[3])
    }

    @Test
    fun panelStaysInTheFrame() {
        val box = FloatArray(4)
        for (corner in CoverCorner.values()) for (a in floatArrayOf(9f / 16f, 16f / 9f)) {
            val c = CoverStageControls(trackCorner = corner, trackRows = 8, trackSize = 1f, trackOffsetY = 1f)
            CoverTrackList.box(c, a, 30f, box)
            assertTrue(box[0] >= 0f && box[0] + box[2] <= 1f)
            assertTrue(box[1] >= 0f && box[1] + box[3] <= 1f)
        }
        val src = CoverTrackListShader.FRAGMENT
        assertTrue(!src.contains("pow(") && !src.contains("gl_FragCoord"))
    }
}
