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

    @Test fun enhancedLrcGivesWordTimes() {
        val l = LyricsParser.parse("[00:10.00]<00:10.00>I <00:10.50>need <00:11.20>you\n[00:14.00]next", 60_000)
        assertEquals("I need you", l[0].text)
        assertEquals(listOf(10_000L, 10_500L, 11_200L), l[0].words)
        assertTrue(l[0].hasWordTimes)
        assertNull(l[1].words)
        assertEquals(longArrayOf(10_000L, 10_500L, 11_200L).toList(), LyricsTools.wordStarts(l[0]).toList())
    }

    @Test fun wordTapSyncKeepsOrderAndFollowsLineEdits() {
        val lines = listOf(LyricLine(1000, 5000, "um dois tres"))
        val m = LyricsParser.markWord(lines, 0, 1, 2600)
        val w = m[0].words!!
        assertEquals(3, w.size); assertEquals(2600L, w[1]); assertTrue(w[2] >= 2600L)
        val moved = LyricsParser.nudge(m, 0, 500)
        assertEquals(3100L, moved[0].words!![1])
        val shifted = LyricsTools.shiftAll(m, -200)
        assertEquals(2400L, shifted[0].words!![1])
        assertEquals(m, LyricsTrack.fromJson(LyricsTrack(true, m).toJson()).lines)
        // Editing the text to another word count falls back to the estimate.
        assertFalse(m[0].copy(text = "um dois").hasWordTimes)
    }

    @Test fun adLibsAreSmallerSofterAndLoseTheirParentheses() {
        val t = track(LyricLine(0, 5000, "baby (ooh yeah)"))
        val g = LyricsMotion.frame(t, 3000, 1f, mono).glyphs
        assertEquals("babyoohyeah", g.joinToString("") { it.ch.toString() })
        val main = g.first { it.ch == 'b' }; val ad = g.first { it.ch == 'o' }
        assertTrue(ad.sx < main.sx * .8f); assertTrue(ad.alpha < main.alpha * .7f)
        val off = LyricsMotion.frame(t.copy(adlibs = false), 3000, 1f, mono).glyphs
        assertTrue(off.any { it.ch == '(' })
    }

    @Test fun everyRealMoveHasAFamily() {
        val counts = LyricMove.values().filter { it != LyricMove.NONE }.groupingBy { LyricMoveFamily.of(it) }.eachCount()
        assertEquals(LyricMoveFamily.values().toSet(), counts.keys)
        assertTrue(counts.values.all { it >= 3 })
    }

    @Test fun effectStackRoundTripsAndIsBounded() {
        val fx = LyricFxType.values().map { LyricFx(it, amount = 2f, beat = .5f) }
        val t = LyricsTrack(true, fx = fx + fx + fx)
        val back = LyricsTrack.fromJson(t.sanitized().toJson())
        assertEquals(LyricFx.MAX, back.fx.size)
        assertTrue(back.fx.all { it.amount <= 1f })
        assertEquals(LyricFxType.DEEP_GLOW, back.fx[0].type)
    }

    @Test fun shakeHitsExactlyOnTheKickAndSettles() {
        val clock = LyricBeatClock(longArrayOf(2_000_000), floatArrayOf(1f), .5f)
        val t = track(LyricLine(0, 9000, "ab"), anim = LyricAnimation(move = LyricMove.NONE),
            beat = LyricBeat(enabled = true, shake = 1f))
        val rest = LyricsMotion.frame(t, 1990, 1f, mono, clock).glyphs[0].x
        val hit = LyricsMotion.frame(t, 2000, 1f, mono, clock).glyphs[0]
        val late = LyricsMotion.frame(t, 2500, 1f, mono, clock).glyphs[0].x
        assertTrue(LyricsMotion.dist(hit, LyricsMotion.frame(t, 1990, 1f, mono, clock).glyphs[0]) > 5f)   // moves at the kick
        assertEquals(rest, late, .01f)                                                                     // and settles
    }

    @Test fun backgroundWorldRoundTripsAndOldPulseMoves() {
        val bg = LyricBackground(particles = listOf(BgParticles(BgParticleType.RAIN, angle = 20f), BgParticles(BgParticleType.STARS)),
            logo = LyricLogo("content://logo", y = .9f, front = true), beat = BgBeat(enabled = true, particleSpeed = 1f),
            kenBurns = .4f, lightLeak = .3f, tintAmount = .2f)
        assertEquals(bg, LyricBackground.fromJson(bg.toJson()))
        val old = org.json.JSONObject().put("lines", org.json.JSONArray()).put("style", org.json.JSONObject())
            .put("beat", org.json.JSONObject().put("on", true).put("bg", .7))
        val t = LyricsTrack.fromJson(old)
        assertTrue(t.background.beat.enabled); assertEquals(.7f, t.background.beat.pulse, 1e-6f)
        assertEquals(0f, t.beat.background, 0f)
    }
}
