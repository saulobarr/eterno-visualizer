package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class LyricsMotionTest {
    private val mono = GlyphMeasure { if (it == ' ') .3f else .6f }
    private fun track(vararg lines: LyricLine, anim: LyricAnimation = LyricAnimation(), style: LyricTextStyle = LyricTextStyle(),
                      beat: LyricBeat = LyricBeat()) =
        LyricsTrack(enabled = true, lines = lines.toList(), animation = anim, style = style, beat = beat)

    @Test fun showsOnlyTheActiveLineAfterItsEntry() {
        val t = track(LyricLine(1000, 3000, "ola mundo"), anim = LyricAnimation(fluid = false))
        assertTrue(LyricsMotion.frame(t, 500, 9 / 16f, mono).glyphs.isEmpty())
        val f = LyricsMotion.frame(t, 2000, 9 / 16f, mono)
        assertEquals(8, f.glyphs.size)                      // spaces are not glyphs
        assertTrue(f.glyphs.all { it.alpha > .99f })
        assertTrue(LyricsMotion.frame(t, 3100, 9 / 16f, mono).glyphs.isEmpty())
    }

    @Test fun sameTimeGivesTheSameFrame() {
        val t = track(LyricLine(0, 4000, "Eterno Studio"), anim = LyricAnimation(move = LyricMove.SCATTER, loop = LyricLoop.WAVE))
        val a = LyricsMotion.frame(t, 210, 1f, mono).glyphs
        val b = LyricsMotion.frame(t, 210, 1f, mono).glyphs
        assertEquals(a.size, b.size)
        a.indices.forEach { assertEquals(a[it].x, b[it].x, 0f); assertEquals(a[it].alpha, b[it].alpha, 0f) }
    }

    @Test fun everyMoveSettlesOnTheRestingLayout() {
        val rest = LyricsMotion.frame(track(LyricLine(0, 9000, "ab cd"), anim = LyricAnimation(move = LyricMove.NONE)), 4000, 1f, mono).glyphs
        for (m in LyricMove.values()) {
            val g = LyricsMotion.frame(track(LyricLine(0, 9000, "ab cd"), anim = LyricAnimation(move = m)), 4000, 1f, mono).glyphs
            assertEquals(m.name, rest.size, g.size)
            g.indices.forEach {
                assertEquals(m.name, rest[it].x, g[it].x, .5f); assertEquals(m.name, rest[it].y, g[it].y, .5f)
                assertEquals(m.name, 1f, g[it].alpha, .01f)
            }
        }
    }

    @Test fun typewriterRevealsLetterByLetter() {
        val t = track(LyricLine(0, 9000, "abcdef"), anim = LyricAnimation(move = LyricMove.TYPEWRITER, inMs = 600))
        val early = LyricsMotion.frame(t, 120, 1f, mono).glyphs.size
        val late = LyricsMotion.frame(t, 1000, 1f, mono).glyphs.size
        assertTrue("early=$early", early in 1..4)
        assertEquals(6, late)
    }

    @Test fun wrapsLongLinesWithinTheWidth() {
        val f = LyricsMotion.frame(track(LyricLine(0, 5000, "uma frase bem comprida para quebrar em duas linhas")), 3000, 9 / 16f, mono)
        val ys = f.glyphs.map { it.y }.distinct()
        assertTrue(ys.size >= 2)
        assertTrue(f.glyphs.all { it.x in 0f..1080f })
    }

    @Test fun fluidTransitionOverlapsLines() {
        val t = track(LyricLine(0, 2000, "aa"), LyricLine(2000, 4000, "bb"), anim = LyricAnimation(fluid = true, outMs = 300))
        val f = LyricsMotion.frame(t, 2100, 1f, mono).glyphs.map { it.ch }.toSet()
        assertEquals(setOf('a', 'b'), f)
        assertEquals(setOf('b'), LyricsMotion.frame(t, 2500, 1f, mono).glyphs.map { it.ch }.toSet())
    }

    @Test fun emphasisMarkersAreHiddenAndHighlighted() {
        val g = LyricsMotion.frame(track(LyricLine(0, 5000, "eu *amo* isso")), 3000, 1f, mono).glyphs
        assertEquals("euamoisso", g.joinToString("") { it.ch.toString() })
        assertTrue(g.filter { it.ch in "amo" && it.highlight > .5f }.size >= 3)
    }

    @Test fun artificialModeIgnoresKicksAndBeatModeReacts() {
        val clock = LyricBeatClock(longArrayOf(1_000_000), floatArrayOf(1f), .5f)
        val base = track(LyricLine(0, 5000, "ab"), anim = LyricAnimation(move = LyricMove.NONE))
        val off = LyricsMotion.frame(base, 1010, 1f, mono, clock).glyphs[0]
        val on = LyricsMotion.frame(base.copy(beat = LyricBeat(enabled = true, pulse = 1f)), 1010, 1f, mono, clock).glyphs[0]
        assertEquals(1f, off.sx, 1e-4f)
        assertTrue(on.sx > 1.1f)
    }

    @Test fun beatClockSpeedsUpAfterStrongKicksOnly() {
        val c = LyricBeatClock(longArrayOf(1_000_000, 2_000_000), floatArrayOf(1f, .2f), .5f)
        assertEquals(.5, c.phase(500, 1f), 1e-9)
        assertTrue(c.phase(1500, 1f) > 1.5 + .1)
        val gainAfterWeak = c.phase(2500, 1f) - c.phase(1900, 1f)
        assertEquals(.6, gainAfterWeak, .03)            // the weak kick adds nothing (only the strong one settling)
        assertEquals(0f, c.env(900), 0f)
        assertTrue(c.env(1000) > .99f)
    }

    @Test fun toolsDistributeCloseGapsAndDetectChorus() {
        val lines = listOf(LyricLine(-1, -1, "a"), LyricLine(-1, -1, "refrão"), LyricLine(-1, -1, "b"), LyricLine(-1, -1, "Refrão!"))
        val grid = LongArray(40) { it * 500_000L }
        val d = LyricsTools.distribute(lines, grid, 1000, 4, 60_000, onlyUntimed = true)
        assertEquals(listOf(1000L, 3000L, 5000L, 7000L), d.map { it.startMs })
        val roles = LyricsTools.autoRoles(d).map { it.role }
        assertEquals(listOf(LyricRole.VERSE, LyricRole.CHORUS, LyricRole.VERSE, LyricRole.CHORUS), roles)
        val g = LyricsTools.closeGaps(listOf(LyricLine(0, 500, "x"), LyricLine(2000, 2600, "y")))
        assertEquals(1970L, g[0].endMs)
        val s = LyricsTools.splitLong(listOf(LyricLine(0, 1000, "aaaa bbbb cccc dddd")), 10)
        assertEquals(2, s.size); assertEquals(s[0].endMs, s[1].startMs)
    }

    @Test fun jsonRoundTripKeepsTheWholeStudio() {
        val t = LyricsTrack(true, listOf(LyricLine(10, 900, "oi", LyricRole.HOOK, LyricMove.SPIN)),
            style = LyricTextStyle(font = LyricFont.SERIF, fill = 0xFF112233.toInt(), strokeWidth = .05f, boxOpacity = .4f),
            animation = LyricAnimation(move = LyricMove.RAIN, loop = LyricLoop.SHIMMER, followWords = true),
            beat = LyricBeat(enabled = true, speedUp = 1.5f), background = LyricBackground(mode = LyricBackgroundMode.IMAGE, imageUri = "content://x"))
        assertEquals(t, LyricsTrack.fromJson(t.toJson()))
    }

    @Test fun etapa1ProjectsKeepTheirLook() {
        val old = org.json.JSONObject().put("enabled", true).put("effect", "TYPEWRITER").put("position", "HIGH").put("size", 1.2)
            .put("lines", org.json.JSONArray().put(org.json.JSONArray().put(0L).put(1000L).put("x")))
        val t = LyricsTrack.fromJson(old)
        assertEquals(LyricMove.TYPEWRITER, t.animation.move)
        assertEquals(.24f, t.style.y, 1e-6f)
    }

    @Test fun lrcLineBeforeAnInstrumentalBreakDoesNotHoldForever() {
        val lrc = (0 until 6).joinToString("\n") { "[00:${"%02d".format(it * 5)}.00]linha $it" } + "\n[01:10.00]volta"
        val l = LyricsParser.parse(lrc, 90_000)
        val beforeBreak = l.first { it.text == "linha 5" }
        assertTrue(beforeBreak.endMs - beforeBreak.startMs <= 6_500)   // was 45 s
        assertEquals(5_000L, l[0].endMs - l[0].startMs)                // normal lines untouched
    }

    @Test fun chorusIgnoresAdLibsAndLeadingFillers() {
        val lines = listOf("But those years are over, don't worry (ooh)", "Yes, those years are over (those years are over), don't worry",
            "Each of us carried a load").map { LyricLine(-1, -1, it) }
        assertEquals(listOf(LyricRole.CHORUS, LyricRole.CHORUS, LyricRole.VERSE), LyricsTools.autoRoles(lines).map { it.role })
    }
}
