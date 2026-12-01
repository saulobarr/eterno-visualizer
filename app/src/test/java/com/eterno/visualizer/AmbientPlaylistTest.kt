package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.sin

class AmbientPlaylistTest {
    private fun track(id: String, sec: Long, title: String = id) = AmbientTrack(id, "content://a/$id", title, sec * 1_000_000L)

    @Test fun fifteenSongPlaylistTimelineAndTimestamps() {
        val tracks = (1..15).map { track("t$it", 180L + it, "Song $it") }
        val seg = AmbientPlaylistPlan.segments(tracks, emptyList())
        assertEquals(15, seg.size)
        assertEquals(0L, seg[0].startUs)
        for (i in 1 until seg.size) assertEquals(seg[i - 1].endUs, seg[i].startUs)
        assertEquals(tracks.sumOf { it.durationUs }, seg.last().endUs)
        assertEquals(AmbientPlaylistPlan.totalUs(tracks), seg.last().endUs)
        val stamps = AmbientPlaylistPlan.youtubeTimestamps(seg).lines()
        assertEquals("0:00 Song 1", stamps[0]); assertEquals("3:01 Song 2", stamps[1])
        // the playing song switches exactly at each boundary
        for (s in seg) {
            assertEquals(s.index, AmbientPlaylistPlan.activeIndex(seg, s.startUs))
            if (s.index > 0) assertEquals(s.index - 1, AmbientPlaylistPlan.activeIndex(seg, s.startUs - 1))
        }
        assertEquals(14, AmbientPlaylistPlan.activeIndex(seg, Long.MAX_VALUE))
    }

    @Test fun gapsTrimsAndHourLongTimestamps() {
        val a = track("a", 3700).copy(startUs = 100_000_000L, endUs = 3_000_000_000L)
        val b = track("b", 60)
        assertEquals(2_900_000_000L, a.durationUs)
        val seg = AmbientPlaylistPlan.segments(listOf(a, b), emptyList(), gapMs = 2000)
        assertEquals(2_902_000_000L, seg[1].startUs)
        assertEquals(listOf("0:00 a", "48:22 b"), AmbientPlaylistPlan.youtubeTimestamps(seg).lines())
        val long = listOf(AmbientSegment(0, "x", 0, 1), AmbientSegment(1, "y", 3_725_000_000L, 3_800_000_000L))
        assertEquals(listOf("0:00:00 x", "1:02:05 y"), AmbientPlaylistPlan.youtubeTimestamps(long).lines())
    }

    @Test fun premixedFileUsesMarkers() {
        val mix = track("mix", 1200)
        val markers = AmbientPlaylistPlan.parseMarkers("0:00 Intro\n03:15 - Snow Waltz\n1:02:00 out of range\nbad line\n10:00 | Finale")
        assertEquals(listOf("Intro", "Snow Waltz", "out of range", "Finale"), markers.map { it.title })
        val seg = AmbientPlaylistPlan.segments(listOf(mix), markers)
        assertEquals(listOf("Intro", "Snow Waltz", "Finale"), seg.map { it.title }) // 1:02:00 is past the file
        assertEquals(195_000_000L, seg[1].startUs); assertEquals(1_200_000_000L, seg.last().endUs)
    }

    @Test fun titlesFromFileNames() {
        assertEquals("Silent Night", AmbientPlaylistPlan.titleFromFileName("03 - Silent_Night.mp3"))
        assertEquals("Jingle", AmbientPlaylistPlan.titleFromFileName("content/x/Jingle.flac"))
    }

    @Test fun gainEnvelopeAndUntouchedDetection() {
        val t = track("t", 10).copy(volume = .5f, fadeInMs = 1000, fadeOutMs = 2000)
        assertEquals(0f, AmbientGain.at(t, 0), 0f)
        assertEquals(.25f, AmbientGain.at(t, 500_000), 1e-6f)
        assertEquals(.5f, AmbientGain.at(t, 5_000_000), 1e-6f)
        assertEquals(.25f, AmbientGain.at(t, 9_000_000), 1e-6f)
        assertEquals(0f, AmbientGain.at(t, 10_000_000), 1e-6f)
        assertTrue(track("x", 10).untouched)
        assertFalse(t.untouched)
    }

    @Test fun resamplerKeepsPitchAndLengthAcrossBuffers() {
        val inRate = 48_000; val outRate = 44_100
        val r = AmbientResampler(inRate, outRate)
        val total = 48_000
        var produced = 0
        val outL = ArrayList<Float>()
        var i = 0
        while (i < total) {
            val n = minOf(1000 + (i % 7) * 37, total - i)
            val buf = FloatArray(n * 2) { k -> val f = (i + k / 2); (sin(2 * Math.PI * 440 * f / inRate)).toFloat() }
            val m = r.process(buf, n); produced += m
            for (k in 0 until m) outL += r.output[k * 2]
            i += n
        }
        assertTrue("length ${produced}", abs(produced - outRate) <= 2)
        // zero crossings of a 440 Hz tone over 1 s ≈ 880 at any sample rate
        val crossings = (1 until outL.size).count { (outL[it - 1] < 0) != (outL[it] < 0) }
        assertTrue("crossings $crossings", abs(crossings - 880) <= 3)
        for (k in 1 until outL.size) assertTrue(abs(outL[k] - outL[k - 1]) < .07f) // no clicks at buffer joins
    }

    @Test fun playlistEditing() {
        var list = AmbientPlaylistEdit.add(emptyList(), (1..20).map { "content://s/$it" to "$it - Track $it.mp3" })
        assertEquals(20, list.size); assertEquals("Track 1", list[0].title)
        assertEquals(20, list.map { it.id }.toSet().size)
        list = AmbientPlaylistEdit.move(list, list[0].id, +1); assertEquals("Track 2", list[0].title)
        list = AmbientPlaylistEdit.moveTo(list, list[0].id, 99); assertEquals("Track 2", list.last().title)
        list = AmbientPlaylistEdit.remove(list, setOf(list[0].id, list[1].id)); assertEquals(18, list.size)
        list = AmbientPlaylistEdit.add(list, listOf("content://s/new" to "New.mp3"))
        assertEquals(19, list.size); assertEquals(19, list.map { it.id }.toSet().size)
        val r = AmbientPlaylistEdit.replace(list, list[0].id, "content://s/r", "Replaced.wav", 5_000_000L)
        assertEquals("Replaced", r[0].title); assertEquals(0L, r[0].startUs)
    }

    @Test fun exportSectionsCoverTheTimelineExactly() {
        val tracks = (1..15).map { track("t$it", 120L + it * 7) }
        val seg = AmbientPlaylistPlan.segments(tracks, emptyList())
        val total = AmbientPlaylistPlan.totalUs(tracks)
        val sections = AmbientExportPlan.sections(seg, total, 15, dynamic = true)
        assertEquals(15, sections.size)
        var f = 0L
        for ((i, s) in sections.withIndex()) {
            assertEquals(f, s.startFrame); assertEquals(i, s.active)
            assertEquals(30, s.introFrames)
            f += s.frames
            // each song starts on its own frame (within half a frame of the audio)
            assertTrue(abs(s.startFrame * 1_000_000L / 30 - seg[i].startUs) <= 1_000_000L / 60 + 1)
        }
        assertEquals(AmbientBetaExport.framesFor(total), f)
        val single = AmbientExportPlan.sections(seg, total, 15, dynamic = false).single()
        assertEquals(-1, single.active); assertEquals(0, single.introFrames); assertEquals(f, single.frames)
        // a song shorter than the entrance clip still works
        val tiny = AmbientExportPlan.sections(listOf(AmbientSegment(0, "a", 0, 500_000), AmbientSegment(1, "b", 500_000, 900_000)), 900_000, 15, true)
        assertEquals(AmbientBetaExport.framesFor(900_000), tiny.sumOf { it.frames })
        assertTrue(tiny.all { it.introFrames <= it.frames })
    }

    @Test fun playlistDraftsMigrateAndRoundTrip() {
        val old = AmbientConfig.fromJson("""{"v":2,"art":"SANTA","audio":"content://old/mix.m4a","title":"Old"}""")
        assertEquals(1, old.playlist.size); assertEquals("content://old/mix.m4a", old.playlist[0].uri)
        assertFalse(old.autoTracklist)                     // old free-text list stays on screen
        assertEquals(AmbientHighlight.OFF, old.highlight)    // nothing new switches on by itself
        assertEquals(AmbientTypeface.SYSTEM_SERIF, old.titleFont)
        assertEquals(AmbientDivider.LINE, old.divider)
        val c = AmbientConfig.preset(AmbientArt.SANTA).copy(
            playlist = (1..15).map { track("t$it", 100L + it) }, markers = listOf(AmbientMarker("a", 0)), gapMs = 1500,
            highlight = AmbientHighlight.VINYL, activeColor = "#FFD27A", titleFont = AmbientTypeface.BODONI,
            numberStyle = AmbientNumberStyle.ROMAN, divider = AmbientDivider.DOTS, titleGradient = "#E3C48F")
        assertEquals(c, AmbientConfig.fromJson(c.json()))
        assertEquals(15, c.trackTitles.size)
        assertEquals("I.  t1", c.trackTitles[0])
    }

    @Test fun typographyPresetsAndNumbering() {
        assertEquals("XIV", AmbientNumberStyle.roman(14)); assertEquals("MMXXVI", AmbientNumberStyle.roman(2026))
        assertEquals("07  ", AmbientNumberStyle.ZERO_PAD.prefix(7))
        val base = AmbientConfig.preset(AmbientArt.VILLAGE)
        for (p in AmbientTypePreset.values()) {
            val c = p.applyTo(base)
            assertEquals(p.title, c.titleFont); assertEquals(p.list, c.listFont)
            assertEquals(base.elements, c.elements)               // a type preset never touches the scene
        }
        // every bundled face has its file and its OFL licence in the APK assets
        for (f in AmbientTypeface.values().mapNotNull { it.asset }.distinct())
            assertTrue(f, File("src/main/assets/ambient/fonts/$f").isFile)
        assertEquals(11, File("src/main/assets/ambient/fonts/licenses").list()!!.count { it.startsWith("OFL_") })
    }

    @Test fun themeProvidesLightTextByDefault() {
        // Regression: Material3's default content colour is black; Ambient text was invisible on the dark UI.
        val theme = File("src/main/java/com/eterno/visualizer/ui/theme/Theme.kt").readText()
        assertTrue(theme.contains("LocalContentColor provides EternoColors.Text"))
        val screen = File("src/main/java/com/eterno/visualizer/AmbientBetaScreen.kt").readText()
        assertTrue(screen.contains("contentColor=EternoColors.Text"))
        assertFalse("no hard-coded black text in the Ambient UI", Regex("color\\s*=\\s*Color\\.Black").containsMatchIn(screen))
    }
}
