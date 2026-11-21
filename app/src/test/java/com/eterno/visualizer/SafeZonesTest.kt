package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** L2.5: safe zones per platform. */
class SafeZonesTest {
    private val center = LyricTextStyle(y = .5f)
    private val low = LyricTextStyle(y = .88f)

    @Test fun centredTextIsSafeEverywhere() {
        for (p in SafeZones.Platform.values()) assertTrue(p.name, SafeZones.covered(center, p).isEmpty())
    }

    @Test fun lowTextIsUnderTheCaptions() {
        val tik = SafeZones.covered(low, SafeZones.Platform.TIKTOK)
        assertEquals(listOf("Legenda e música"), tik.map { it.label })
        assertTrue(SafeZones.covered(low, SafeZones.Platform.REELS).isNotEmpty())
        assertTrue(SafeZones.covered(low, SafeZones.Platform.NONE).isEmpty())
        // The app's "Embaixo" preset (y = .70) clears TikTok and Shorts but not the taller Reels band.
        val preset = LyricTextStyle(y = .70f)
        assertTrue(SafeZones.covered(preset, SafeZones.Platform.TIKTOK).isEmpty())
        assertTrue(SafeZones.covered(preset, SafeZones.Platform.SHORTS).isEmpty())
        assertTrue(SafeZones.covered(preset, SafeZones.Platform.REELS).isNotEmpty())
    }

    @Test fun aLongLineTouchesTheButtonColumnAShortOneDoesNot() {
        val wide = LyricTextStyle(y = .55f, maxWidth = 1f)
        assertEquals(listOf("Botões"), SafeZones.covered(wide, SafeZones.Platform.TIKTOK, chars = 30).map { it.label })
        assertTrue(SafeZones.covered(wide, SafeZones.Platform.TIKTOK, chars = 12).isEmpty())
    }

    @Test fun measureWrapsLongLines() {
        val t = LyricsTrack(lines = listOf(LyricLine(0, 1, "short"), LyricLine(1, 2, "x".repeat(40))))
        val (chars, lines) = SafeZones.measure(t)
        assertEquals((t.style.maxWidth / .044f).toInt(), chars)   // capped at one wrapped line
        assertEquals(3, lines)
        assertEquals(5 to 1, SafeZones.measure(LyricsTrack(lines = listOf(LyricLine(0, 1, "hello")))))
    }

    @Test fun safeYMovesTheTextJustClearOfTheBands() {
        for (p in listOf(SafeZones.Platform.TIKTOK, SafeZones.Platform.REELS, SafeZones.Platform.SHORTS)) {
            val y = SafeZones.safeY(low, p)
            assertTrue("$p $y", y < low.y)
            assertTrue(p.name, SafeZones.covered(low.copy(y = y), p).isEmpty())
            val top = LyricTextStyle(y = .02f)
            assertTrue(SafeZones.covered(top.copy(y = SafeZones.safeY(top, p)), p).isEmpty())
        }
        // Already safe: unchanged.
        assertEquals(.5f, SafeZones.safeY(center, SafeZones.Platform.TIKTOK), 1e-6f)
    }

    @Test fun restoreUnknownIsNone() {
        assertEquals(SafeZones.Platform.NONE, SafeZones.Platform.restore(null))
        assertEquals(SafeZones.Platform.NONE, SafeZones.Platform.restore("FACEBOOK"))
        assertEquals(SafeZones.Platform.REELS, SafeZones.Platform.restore("REELS"))
    }
}
