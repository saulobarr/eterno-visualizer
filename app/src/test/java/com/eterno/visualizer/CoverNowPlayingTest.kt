package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.51.0: "Agora tocando / A seguir" toast for mixes. */
@org.junit.Ignore("diagnostic") class CoverNowPlayingTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val tracks = CoverTrackList.parse("0:00 Intro\n1:00 DJ X - Second\n1:08 Short one\n3:00 Final")
    private val fx = CoverStageFx(nowPlaying = true, nowSec = 5f)

    @Test fun announcesEachTrackWhenItStarts() {
        val s = CoverNowPlaying.show(tracks, fx, 61f)!!
        assertEquals(1, s.track)
        assertEquals(CoverNowPlaying.Kind.NOW, s.kind)
        assertEquals(1f, s.age, 1e-4f)
        assertEquals(5f, s.length, 1e-4f)
        assertNull(CoverNowPlaying.show(tracks, fx, 66f))
        // The first track waits for the video's first frame (and the opening card).
        assertNull(CoverNowPlaying.show(tracks, fx, .1f))
        assertEquals(0, CoverNowPlaying.show(tracks, fx, 1f)!!.track)
        assertNull(CoverNowPlaying.show(tracks, fx, 1f, notBefore = 3f))
        assertEquals(CoverNowPlaying.Kind.NOW, CoverNowPlaying.show(tracks, fx, 3.5f, notBefore = 3f)!!.kind)
        assertNull(CoverNowPlaying.show(tracks, fx.copy(nowPlaying = false), 61f))
    }

    @Test fun announcesTheNextTrackBeforeItStarts() {
        // Next = "Final" at 180 s: the card runs 174.4 .. 179.4 and leaves before the track.
        val s = CoverNowPlaying.show(tracks, fx, 176f)!!
        assertEquals(3, s.track)
        assertEquals(CoverNowPlaying.Kind.NEXT, s.kind)
        assertEquals(180f - CoverNowPlaying.GAP, 176f - s.age + s.length, 1e-3f)
        assertNull(CoverNowPlaying.show(tracks, fx, 179.5f))
        assertNull(CoverNowPlaying.show(tracks, fx.copy(nowNext = false), 176f))
    }

    @Test fun shortTracksDoNotStackCards() {
        // "Second" lasts 8 s: an 8 s card is cut before "Short one", and no "next" card fits.
        val fx = fx.copy(nowSec = 8f)
        val s = CoverNowPlaying.show(tracks, fx, 64f)!!
        assertEquals(1, s.track)
        assertEquals(8f - CoverNowPlaying.GAP, s.length, 1e-3f)
        for (i in 0 until 80) {
            val t = 60f + i * .1f
            val x = CoverNowPlaying.show(tracks, fx, t)
            assertTrue(x == null || (x.kind == CoverNowPlaying.Kind.NOW && x.track == 1))
        }
    }

    @Test fun aShortsCutAnnouncesTheTrackPlayingAtItsStart() {
        // The export window starts at 2:10 inside "Short one": announced from the cut.
        val s = CoverNowPlaying.show(tracks, fx, 131f, startSec = 130f)!!
        assertEquals(2, s.track)
        assertEquals(CoverNowPlaying.Kind.NOW, s.kind)
        assertEquals(.7f, s.age, 1e-3f)
    }

    @Test fun respectsTheExportedWindowAndShortensTheNextCard() {
        // A cut 130..177 s: "Final" at 180 s is outside, so no "next" card.
        assertNull(CoverNowPlaying.show(tracks, fx, 175f, startSec = 130f, endSec = 177f))
        // A cut starting 1.4 s before a track change: no blink of a "now" card.
        assertNull(CoverNowPlaying.show(tracks, fx, 178.8f, startSec = 178.4f))
        // Long cards shorten the "next" card instead of dropping it: track 68..180 with 10 s cards.
        val long = fx.copy(nowSec = 10f)
        val t = CoverTrackList.parse("0:00 A\n0:20 B\n0:35 C")
        val n = CoverNowPlaying.show(t, long, 32f)!!
        assertEquals(CoverNowPlaying.Kind.NEXT, n.kind)
        assertEquals(2, n.track)
        assertEquals(35f - CoverNowPlaying.GAP - (20f + 10f + CoverNowPlaying.GAP), n.length, 1e-3f)
        // Before the first listed track: its "next" card plays over the intro.
        val late = CoverTrackList.parse("0:30 First\n2:00 Second")
        assertEquals(CoverNowPlaying.Kind.NEXT, CoverNowPlaying.show(late, fx, 27f)!!.kind)
    }

    @Test fun slidesInAndOutAndCountsDown() {
        val st = FloatArray(CoverNowPlaying.STATE_SIZE)
        assertEquals(0f, CoverNowPlaying.state(-.1f, 5f, st), 0f)
        assertEquals(0f, CoverNowPlaying.state(5f, 5f, st), 0f)
        CoverNowPlaying.state(2.5f, 5f, st)
        assertEquals(1f, st[0], 1e-4f)
        assertEquals(1f, st[1], 1e-4f)
        assertEquals(.5f, st[2], 1e-4f)
        CoverNowPlaying.state(.1f, 5f, st)
        assertTrue(st[1] in 0f..0.9f)
    }

    @Test fun splitsArtistAndTitle() {
        assertEquals("Second" to "DJ X", CoverNowPlaying.split("DJ X - Second"))
        assertEquals("Plain" to "", CoverNowPlaying.split("Plain"))
        assertEquals("-Start" to "", CoverNowPlaying.split("-Start"))
        assertEquals("Artista -" to "", CoverNowPlaying.split("Artista -  "))
    }

    @Test fun longTitlesShrinkToFitTheFrame() {
        val out = FloatArray(5)
        CoverNowPlaying.layout(floatArrayOf(60f, 0f, 8f), .8f, 1080, 1920, out)
        assertTrue(out[4] < 1f)
        assertTrue(out[0] + out[3] <= 1080f - out[0] + 1e-3f)
        CoverNowPlaying.layout(floatArrayOf(4f, 3f, 6f), .8f, 1920, 1080, out)
        assertEquals(1f, out[4], 0f)
        val r = IntArray(4)
        CoverNowPlaying.scissor(out, 1920, 1080, r)
        assertTrue(r[1] < out[1] && r[3] > out[1] && r[2] > out[0] + out[3])
    }

    @Test fun savedWithTheProjectAndWired() {
        val c = CoverStageControls.shortPreview().copy(stageFx = CoverStageFx(nowPlaying = true, nowNext = false,
            nowSec = 7f, nowY = .3f, nowLabel = "NOW PLAYING", nextLabel = "UP NEXT"))
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
        val bad = CoverStageFx(nowSec = Float.NaN, nowY = 9f, nowLabel = "x".repeat(99)).sanitized()
        assertEquals(5f, bad.nowSec, 0f)
        assertEquals(.92f, bad.nowY, 0f)
        assertEquals(CoverNowPlaying.MAX_LABEL, bad.nowLabel.length)
        val gpu = src("EternoGpuPreview.kt")
        assertTrue(gpu.contains("drawCoverNowPlaying(s.cover, 0, width, height)"))
        assertTrue(gpu.contains("uniform1f(p, \"uKick\", coverPulse)"))
        for (u in listOf("uText", "uRes", "uState", "uBox", "uTextK", "uKick", "uColor", "uRowA", "uRowW"))
            assertTrue(u, CoverNowPlayingShader.FRAGMENT.contains("uniform") && CoverNowPlayingShader.FRAGMENT.contains(" $u;"))
    }
}
