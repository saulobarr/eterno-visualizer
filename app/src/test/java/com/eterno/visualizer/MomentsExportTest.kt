package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.54.0: several Shorts of one song, one per best moment. */
class MomentsExportTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    /** A 3-minute track, quiet with drops at 40 s, 100 s and 150 s (the 100 s one strongest). */
    private fun track(): Pair<LongArray, FloatArray> {
        val n = 180 * 20
        val t = LongArray(n) { it * 50_000L }
        val e = FloatArray(n) { i ->
            val s = i / 20f
            when {
                s in 100f..115f -> .95f
                s in 40f..52f -> .70f
                s in 150f..160f -> .60f
                else -> .15f
            }
        }
        return t to e
    }

    @Test fun findsSeparateMomentsDropsFirstInTimeOrder() {
        val (t, e) = track()
        val m = EternoTikTokExport.findMoments(t, e, 180_000L, 3, 15_000L)
        assertEquals(3, m.size)
        // In time order, each starting just before its drop, never overlapping.
        assertTrue(m[0].first in 37_000L..39_000L)
        assertTrue(m[1].first in 97_000L..99_000L)
        assertTrue(m[2].first in 147_000L..149_000L)
        for (i in 1 until m.size) assertTrue(m[i].first >= m[i - 1].last)
        m.forEach { assertEquals(15_000L, it.last - it.first) }
        // The first moment is the same clip as the single-drop export.
        val drop = EternoTikTokExport.findDrop(t, e, 180_000L, 15_000L)!!
        assertTrue(m.any { it == drop })
    }

    @Test fun fillsWithLoudWindowsAndStaysInsideTheTrack() {
        val (t, e) = track()
        val m = EternoTikTokExport.findMoments(t, e, 180_000L, 5, 30_000L)
        assertEquals(5, m.size)
        for (i in 1 until m.size) assertTrue(m[i].first >= m[i - 1].last)
        m.forEach { assertTrue(it.first >= 0L && it.last <= 180_000L) }
        // A track shorter than a clip gives one moment; nothing analysed gives none.
        assertEquals(listOf(0L..10_000L), EternoTikTokExport.findMoments(t.copyOf(200), e.copyOf(200), 10_000L, 3, 15_000L))
        assertTrue(EternoTikTokExport.findMoments(LongArray(0), FloatArray(0), 60_000L, 3).isEmpty())
        // Not enough room: fewer moments, still apart.
        assertEquals(2, EternoTikTokExport.findMoments(t.copyOf(700), e.copyOf(700), 35_000L, 5, 15_000L).size)
    }

    @Test fun planNamesAndCarriesTheMomentThroughTheService() {
        val items = EternoBatchExport.moments("Capa", "content://song", "Minha Música.mp3", 3, java.util.Date(0))
        assertEquals(listOf(0, 1, 2), items.map { it.moment })
        assertTrue(items.all { it.source == "content://song" })
        assertTrue(items[1].fileName.endsWith("_Short2"))
        assertEquals(items, EternoBatchCodec.decodeItems(EternoBatchCodec.encodeItems(items)))
        // Old queues without the field are single-drop items.
        assertEquals(-1, EternoBatchCodec.decodeItems("""[{"source":"a","music":"b","file":"c"}]""")[0].moment)
        assertEquals(EternoTikTokExport.MAX_MOMENTS,
            EternoBatchExport.moments("x", "s", "m", 99).size)
        val service = src("EternoExportForegroundService.kt")
        assertTrue(service.contains("EternoTikTokExport.findMoments(timeline,durationMs,momentCount,clipMs)"))
        assertTrue(service.contains("cachedSource==item.source"))
    }
}
