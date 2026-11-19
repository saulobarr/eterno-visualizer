package com.eterno.visualizer

import com.eterno.visualizer.LyricsTimeline.Snap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L2.1: the Lyrics block timeline, pure edits. */
class LyricsTimelineTest {
    // 120 BPM grid: a beat every 500 ms.
    private val grid = LongArray(64) { it * 500_000L }
    private val song = 30_000L
    private val lines = listOf(
        LyricLine(1_000, 3_000, "first line here"),
        LyricLine(3_000, 5_000, "second line", words = listOf(3_000L, 4_000L)),
        LyricLine(-1, -1, "not timed yet"),
    )

    @Test fun snapTargets() {
        assertEquals(1_000L, LyricsTimeline.snap(1_040, grid, Snap.BEAT, 80))
        assertEquals(1_040L, LyricsTimeline.snap(1_040, grid, Snap.BEAT, 20))     // outside tolerance
        assertEquals(1_250L, LyricsTimeline.snap(1_230, grid, Snap.HALF, 80))
        assertEquals(1_230L, LyricsTimeline.snap(1_230, grid, Snap.BEAT, 80))
        assertEquals(2_000L, LyricsTimeline.snap(2_100, grid, Snap.BAR, 300))      // bar = 4 beats
        assertEquals(2_100L, LyricsTimeline.snap(2_100, grid, Snap.OFF, 10_000))
        assertEquals(2_100L, LyricsTimeline.snap(2_100, LongArray(0), Snap.BEAT, 10_000))
    }

    @Test fun moveKeepsLengthShiftsWordsAndSnaps() {
        val moved = LyricsTimeline.move(lines, setOf(1), 1, 470, song, grid, Snap.BEAT, 60)
        // 3000 + 470 = 3470 snaps to 3500
        assertEquals(3_500L, moved[1].startMs)
        assertEquals(5_500L, moved[1].endMs)
        assertEquals(listOf(3_500L, 4_500L), moved[1].words)
        assertEquals(lines[0], moved[0])          // others untouched
        assertEquals(3, moved.size)               // indices never change on a move
    }

    @Test fun moveSnapsTheEndWhenItIsCloser() {
        // start 1000+260 = 1260 (60 from 1250 half beat would need HALF); BEAT: start 1260 → 240 away,
        // end 3000+260 = 3260 → 240 away too; use a delta that puts the end right next to a beat.
        val moved = LyricsTimeline.move(lines, setOf(0), 0, 480, song, grid, Snap.BEAT, 60)
        // start 1480 → 1500 (20), end 3480 → 3500 (20): both equal, start wins, length kept.
        assertEquals(1_500L, moved[0].startMs)
        assertEquals(2_000L, moved[0].endMs - moved[0].startMs)
    }

    @Test fun startAlreadyOnABeatIsNotPulledOffByTheEnd() {
        // Start lands exactly on 2000; the end (4400) is 100 ms from 4500. The start must win.
        val moved = LyricsTimeline.move(lines, setOf(0), 0, 1_000, song, grid, Snap.BEAT, 300)
        assertEquals(2_000L, moved[0].startMs)
        // When only the end is near a beat, the end snaps.
        val endOnly = LyricsTimeline.move(listOf(LyricLine(1_180, 3_420, "x y")), setOf(0), 0, 50, song, grid, Snap.BEAT, 100)
        assertEquals(3_500L, endOnly[0].endMs)
        assertEquals(1_260L, endOnly[0].startMs)
    }

    @Test fun groupMoveStaysInsideTheSong() {
        val moved = LyricsTimeline.move(lines, setOf(0, 1), 0, -5_000, song, grid, Snap.OFF, 0)
        assertEquals(0L, moved[0].startMs)       // clamped at 0, spacing kept
        assertEquals(2_000L, moved[1].startMs)
        val late = LyricsTimeline.move(lines, setOf(0, 1), 0, 60_000, song, grid, Snap.OFF, 0)
        assertEquals(song, late[1].endMs)
        assertEquals(late[1].startMs - late[0].startMs, 2_000L)
        // Untimed lines are never moved.
        assertEquals(lines[2], LyricsTimeline.move(lines, setOf(2), 2, 500, song, grid, Snap.OFF, 0)[2])
    }

    @Test fun trimEdgesSnapAndKeepAMinimum() {
        val a = LyricsTimeline.trimStart(lines, 0, 1_480, grid, Snap.BEAT, 60)
        assertEquals(1_500L, a[0].startMs); assertEquals(3_000L, a[0].endMs)
        val b = LyricsTimeline.trimStart(lines, 0, 9_000, grid, Snap.OFF, 0)
        assertEquals(3_000L - LyricsTimeline.MIN_BLOCK_MS, b[0].startMs)
        val c = LyricsTimeline.trimEnd(lines, 1, 6_030, song, grid, Snap.BEAT, 60)
        assertEquals(6_000L, c[1].endMs)
        val d = LyricsTimeline.trimEnd(lines, 1, 100_000, song, grid, Snap.OFF, 0)
        assertEquals(song, d[1].endMs)
        // Word times are pulled inside the trimmed block.
        val e = LyricsTimeline.trimEnd(lines, 1, 3_600, song, grid, Snap.OFF, 0)
        assertTrue(e[1].words!!.all { it in e[1].startMs..e[1].endMs })
    }

    @Test fun nudgeInMilliseconds() {
        val n = LyricsTimeline.nudge(lines, setOf(0, 1), 10, song)
        assertEquals(1_010L, n[0].startMs); assertEquals(3_010L, n[1].startMs)
        assertEquals(listOf(3_010L, 4_010L), n[1].words)
    }

    @Test fun splitByWordsAtTheCursor() {
        val s = LyricsTimeline.split(lines, 1, 3_900)
        assertEquals(4, s.size)
        assertEquals("second", s[1].text); assertEquals(3_000L, s[1].startMs); assertEquals(3_900L, s[1].endMs)
        assertEquals("line", s[2].text); assertEquals(3_900L, s[2].startMs); assertEquals(5_000L, s[2].endMs)
        assertEquals(listOf(3_000L), s[1].words); assertEquals(listOf(4_000L), s[2].words)
        // One word, or a cut at the very edge: nothing happens.
        val one = listOf(LyricLine(0, 2_000, "solo"))
        assertEquals(one, LyricsTimeline.split(one, 0, 1_000))
        assertEquals(lines, LyricsTimeline.split(lines, 0, 1_020))
        // Estimated words (no word times): each side keeps at least one word.
        val est = LyricsTimeline.split(lines, 0, 2_000)
        assertTrue(est[0].text.isNotBlank() && est[1].text.isNotBlank())
        assertEquals("first line here", est[0].text + " " + est[1].text)
    }

    @Test fun duplicateAfterTheSelection() {
        val (d, copies) = LyricsTimeline.duplicate(lines, setOf(0, 1), song)
        assertEquals(5, d.size)
        assertEquals(setOf(2, 3), copies)
        assertEquals(5_000L, d[2].startMs)      // spacing kept, right after the last block
        assertEquals(7_000L, d[3].startMs)
        assertEquals(lines[2], d[4])             // untimed line pushed after the copies
        assertEquals(listOf(7_000L, 8_000L), d[3].words)
    }

    @Test fun deleteSelection() {
        assertEquals(listOf(lines[1]), LyricsTimeline.delete(lines, setOf(0, 2)))
    }

    @Test fun moveWordStaysBetweenNeighbours() {
        val w = LyricsTimeline.moveWord(lines, 1, 1, 3_500)
        assertEquals(listOf(3_000L, 3_500L), w[1].words)
        val tooEarly = LyricsTimeline.moveWord(lines, 1, 1, 1_000)
        assertEquals(3_030L, tooEarly[1].words!![1])
        // Estimated words become real word times once one is moved.
        val est = LyricsTimeline.moveWord(lines, 0, 1, 1_900)
        assertTrue(est[0].hasWordTimes)
        assertEquals(1_900L, est[0].words!![1])
    }

    @Test fun overlappingLinesGetASecondLane() {
        val l = listOf(LyricLine(0, 3_000, "a"), LyricLine(2_000, 2_500, "(adlib)"), LyricLine(3_000, 4_000, "b"))
        val lanes = LyricsTimeline.lanes(l)
        assertEquals(listOf(0, 1, 0), lanes.toList())
        assertEquals(1, LyricsTimeline.blockAt(l, lanes, 2_200, 1))
        assertEquals(0, LyricsTimeline.blockAt(l, lanes, 2_200, 0))
        assertEquals(-1, LyricsTimeline.blockAt(l, lanes, 5_000, 0))
    }

    @Test fun hitTestPrefersTheBlockUnderTheFingerAndSelectedHandles() {
        val l = listOf(LyricLine(2_000, 4_400, "a b"), LyricLine(4_600, 5_300, "c"))
        val lanes = LyricsTimeline.lanes(l)
        // 4380 is inside block 0, even though block 1 is within the 300 ms margin.
        assertEquals(0, LyricsTimeline.blockAt(l, lanes, 4_380, 0, 300))
        // Just outside both: the nearest one.
        assertEquals(1, LyricsTimeline.blockAt(l, lanes, 4_560, 0, 300))
        assertEquals(-1, LyricsTimeline.blockAt(l, lanes, 6_000, 0, 300))
        // Handles of the selected block.
        assertEquals(0 to false, LyricsTimeline.edgeAt(l, setOf(0), 4_380, 200))
        assertEquals(0 to true, LyricsTimeline.edgeAt(l, setOf(0), 2_100, 200))
        assertEquals(null, LyricsTimeline.edgeAt(l, setOf(0), 3_000, 200))
        assertEquals(null, LyricsTimeline.edgeAt(l, emptySet(), 4_380, 200))
    }

    @Test fun openingAPhraseZoomsToFitIt() {
        val f = LyricsTimeline.fit(LyricLine(6_200, 9_000, "every night"), song)
        assertTrue(f.startMs < 6_200 && f.endMs > 9_000)
        assertEquals(3_500L, f.spanMs)              // 2.8 s * 1.25
        // A tiny phrase never zooms past the minimum span.
        assertEquals(LyricsTimeline.MIN_SPAN_MS, LyricsTimeline.fit(LyricLine(1_000, 1_300, "oh"), song).spanMs)
    }

    @Test fun viewZoomPanFollow() {
        val v = LyricsTimeline.initialView(10_000, song)
        assertEquals(LyricsTimeline.DEFAULT_SPAN_MS, v.spanMs)
        val z = LyricsTimeline.zoom(v, 10_000, 2f, song)
        assertEquals(v.spanMs / 2, z.spanMs)
        // The focus stays under the finger.
        assertEquals(v.xOf(10_000, 1000f), z.xOf(10_000, 1000f), 1f)
        assertEquals(LyricsTimeline.MIN_SPAN_MS, LyricsTimeline.zoom(v, 10_000, 100f, song).spanMs)
        assertEquals(song, LyricsTimeline.zoom(v, 10_000, .01f, song).spanMs)
        assertEquals(0L, LyricsTimeline.pan(v, -60_000, song).startMs)
        assertEquals(song, LyricsTimeline.pan(v, 60_000, song).endMs)
        val f = LyricsTimeline.follow(LyricsTimeline.View(0, 12_000), 11_900, song)
        assertTrue(11_900 in f.startMs..f.endMs && f.startMs > 0)
        assertEquals(LyricsTimeline.View(0, 12_000), LyricsTimeline.follow(LyricsTimeline.View(0, 12_000), 5_000, song))
        assertEquals(5_000L, v.timeAt(v.xOf(5_000, 800f), 800f))
    }
}
