package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class AmbientSpectrumTest {
    @Test fun fftFindsTheSineBin() {
        val n = 1024; val re = FloatArray(n) { sin(2 * PI * 37 * it / n).toFloat() }; val im = FloatArray(n)
        AmbientFft.transform(re, im)
        val mags = (0 until n / 2).map { re[it] * re[it] + im[it] * im[it] }
        assertEquals(37, mags.indices.maxByOrNull { mags[it] })
    }

    @Test fun analyserEmitsOneRowPerVideoFrameAndLocatesTheTone() {
        val rate = 44_100; val a = AmbientSpectrumAnalyzer(rate, 30, 48)
        val tone = FloatArray(rate) { (.8 * sin(2 * PI * 1000.0 * it / rate)).toFloat() }
        a.feed(tone, tone.size)
        assertEquals(30, a.frameCount)
        val t = a.finish(); val lv = FloatArray(48); t.levels(20, lv)
        val peak = lv.indices.maxByOrNull { lv[it] }!!
        // 1 kHz sits around the middle of a 40 Hz–12 kHz log scale (band ≈ 26).
        assertTrue("peak band $peak", peak in 22..30)
        assertTrue(lv[peak] > .6f)
        assertTrue("far bands stay low", lv[2] < lv[peak] * .5f)
    }

    @Test fun silenceIsFlatAndPaddingExtendsTheTimeline() {
        val a = AmbientSpectrumAnalyzer(); a.feed(FloatArray(44_100), 44_100); a.padTo(90)
        val t = a.finish(); assertEquals(90, t.frames)
        val lv = FloatArray(48); t.levels(50, lv); assertTrue(lv.all { it == 0f })
        t.levels(-1, lv); t.levels(10_000, lv); assertTrue(lv.all { it == 0f })
    }

    @Test fun timelineRoundTripsThroughDisk() {
        val data = ByteArray(48 * 5) { (it * 7).toByte() }
        val t = AmbientSpectrumTimeline(48, 5, data)
        val f = File.createTempFile("spectrum", ".bin")
        try {
            t.write(f)
            val r = AmbientSpectrumTimeline.read(f)!!
            assertEquals(48, r.bands); assertEquals(5, r.frames)
            val a = FloatArray(48); val b = FloatArray(48); t.levels(3, a); r.levels(3, b)
            assertTrue(a.contentEquals(b))
            f.writeText("garbage"); assertNull(AmbientSpectrumTimeline.read(f))
        } finally { f.delete() }
    }

    @Test fun barsLayoutIsBoundedAndMirrorIsSymmetric() {
        val lv = FloatArray(48) { it / 47f }
        val out = FloatArray(64); AmbientBarsLayout.resample(lv, 64, out, 1f)
        assertTrue(out.all { it in 0f..1f })
        assertTrue("low → high stays ordered", out.first() < out.last())
        val half = FloatArray(32); AmbientBarsLayout.resample(lv, 32, half); val m = FloatArray(63)
        AmbientBarsLayout.mirror(half, 32, 63, m)
        for (i in 0 until 63) assertEquals(m[i], m[62 - i], 0f)
        assertTrue("lows in the centre", m[31] <= m[0])
        val (x, w) = AmbientBarsLayout.slot(63, 64, 100f, 1500f)
        assertTrue(x >= 100f && x + w <= 1500f && w > 0f)
    }
}

class AmbientArtistTemplateTest {
    private val artist = AmbientConfig.preset(AmbientArt.ARTIST)

    @Test fun artistTemplateHasPhotoNameAndBars() {
        assertTrue(artist.layered)
        assertNotNull(artist.elements.firstOrNull { it.id == AmbientChristmas.ARTIST_PHOTO && it.fade > 0f })
        assertTrue(artist.artistName.isNotBlank())
        assertTrue(artist.barsEnabled)
        assertEquals(AmbientCategory.CHRISTMAS, AmbientCatalog.category(AmbientArt.ARTIST))
        // List (left), photo (right), bars (bottom) do not overlap.
        assertTrue(artist.listBottom < artist.barsY - artist.barsHeight)
        assertTrue(artist.textRight < artist.elements.first { it.id == AmbientChristmas.ARTIST_PHOTO }.x)
    }

    @Test fun newFieldsRoundTripThroughJson() {
        val custom = artist.copy(barsStyle = AmbientBarsStyle.MIRROR, barsCount = 40, barsReflection = true, barsColor = "#112233",
            artistName = "Someone", artistKicker = "LIVE", artistFont = AmbientTypeface.CINZEL, titleColor = "#ABCDEF",
            titleOutlineColor = "#010203", cameraMotion = AmbientCameraMotion.ORBIT, cameraAmount = .7f,
            elements = artist.elements.map { if (it.id == AmbientChristmas.ARTIST_PHOTO) it.copy(fade = .25f) else it })
        assertEquals(custom, AmbientConfig.fromJson(custom.json()))
    }

    @Test fun oldDraftsKeepBarsOff() {
        val old = AmbientConfig.preset(AmbientArt.SANTA)
        val raw = org.json.JSONObject(old.json()).apply { remove("barsEnabled"); remove("cameraMotion") }.toString()
        val back = AmbientConfig.fromJson(raw)
        assertFalse(back.barsEnabled); assertEquals(AmbientCameraMotion.NONE, back.cameraMotion)
    }

    @Test fun artistPhotoIsReplacedOrAdded() {
        val replaced = AmbientEdit.setArtistPhoto(artist, "content://photo/1")
        assertEquals("content://photo/1", replaced.elements.first { it.id == AmbientChristmas.ARTIST_PHOTO }.asset)
        assertEquals(artist.elements.size, replaced.elements.size)
        val santa = AmbientConfig.preset(AmbientArt.SANTA)
        val added = AmbientEdit.setArtistPhoto(santa, "content://photo/2")
        assertEquals(santa.elements.size + 1, added.elements.size)
        // Switching templates keeps the chosen photo and the artist name.
        val switched = AmbientCatalog.switchTo(replaced.copy(artistName = "Me"), AmbientArt.ARTIST)
        assertEquals("content://photo/1", switched.elements.first { it.id == AmbientChristmas.ARTIST_PHOTO }.asset)
        assertEquals("Me", switched.artistName)
    }

    @Test fun artistMotionClosesTheLoop() {
        val a = FloatArray(4); val b = FloatArray(4)
        for (e in artist.elements) {
            AmbientMotion.elementPose(e, 0.0, artist.loopSeconds, a); AmbientMotion.elementPose(e, 1.0, artist.loopSeconds, b)
            for (k in 0..3) assertEquals("${e.id}[$k]", a[k], b[k], 1e-4f)
        }
    }
}

class AmbientAutoBarsTest {
    @Test fun autoBarsMoveCloseTheLoopAndStayInRange() {
        val a = FloatArray(48); val b = FloatArray(48); val c = FloatArray(48)
        for (loop in intArrayOf(5, 15, 16, 30)) for (speed in floatArrayOf(.2f, 1f, 3f)) for (bpm in intArrayOf(40, 96, 200)) {
            AmbientBarsAuto.levels(0.0, loop, speed, .7f, .5f, bpm, 7, a)
            AmbientBarsAuto.levels(1.0, loop, speed, .7f, .5f, bpm, 7, b)
            for (i in 0 until 48) assertEquals("loop $loop speed $speed bpm $bpm band $i", a[i], b[i], 1e-4f)
            AmbientBarsAuto.levels(.37, loop, speed, .7f, .5f, bpm, 7, c)
            assertTrue(c.all { it in 0f..1f })
            assertTrue("moves", (0 until 48).any { abs(c[it] - a[it]) > .02f })
        }
        AmbientBarsAuto.levels(.2, 15, 1f, .7f, .5f, 96, 8, b); AmbientBarsAuto.levels(.2, 15, 1f, .7f, .5f, 96, 7, a)
        assertTrue("seed varies the pattern", (0 until 48).any { abs(a[it] - b[it]) > .02f })
    }

    @Test fun autoBarsRoundTripAndDefaultToLive() {
        val cfg = AmbientConfig.preset(AmbientArt.ARTIST).copy(barsSource = AmbientBarsSource.AUTO, barsAutoSpeed = 1.7f,
            barsAutoEnergy = .4f, barsAutoBeat = .9f, barsAutoBpm = 120, barsAutoSeed = 42)
        assertEquals(cfg, AmbientConfig.fromJson(cfg.json()))
        assertEquals(AmbientBarsSource.AUDIO, AmbientConfig.preset(AmbientArt.ARTIST).barsSource)
    }
}

class AmbientCameraTest {
    @Test fun cameraIsPeriodicAndNeverShowsTheEdges() {
        val a = FloatArray(4); val b = FloatArray(4)
        for (m in AmbientCameraMotion.values()) for (amount in floatArrayOf(0f, .5f, 1f)) {
            AmbientCamera.pose(m, amount, 0.0, a); AmbientCamera.pose(m, amount, 1.0, b)
            for (k in 0..3) assertEquals("$m[$k]", a[k], b[k], 1e-4f)
            for (i in 0..100) {
                AmbientCamera.pose(m, amount, i / 100.0, a)
                assertTrue(a[0] >= 1f)
                // Zoom margin (design px) must cover the offset plus the rotation's corner swing.
                val marginX = (a[0] - 1f) * 800f; val marginY = (a[0] - 1f) * 450f
                val swing = abs(Math.toRadians(a[3].toDouble())).toFloat() * 920f
                assertTrue("$m x", abs(a[1]) + swing <= marginX + 1e-3f || (a[1] == 0f && a[3] == 0f))
                assertTrue("$m y", abs(a[2]) + swing <= marginY + 1e-3f || (a[2] == 0f && a[3] == 0f))
            }
        }
    }
}

class AmbientClockTest {
    @Test fun parsesChapterTimes() {
        assertEquals(83_000L, AmbientPlaylistPlan.parseClock("1:23"))
        assertEquals(3_723_000L, AmbientPlaylistPlan.parseClock("1:02:03"))
        assertEquals(6_000_000L, AmbientPlaylistPlan.parseClock("100:00"))
        assertNull(AmbientPlaylistPlan.parseClock("1:75"))
        assertNull(AmbientPlaylistPlan.parseClock("abc"))
    }

    @Test fun exportLimitIs280Minutes() {
        assertEquals(280L * 60 * 1_000_000, AmbientPlaylistPlan.MAX_TOTAL_US)
        assertEquals(16_800, AmbientBetaExport.SILENT_SECONDS.max())
        assertTrue(AmbientBetaExport.SILENT_SECONDS.contains(14_400))
    }

    @Test fun oldAndroidKeepsLongVideosUnder4GB() {
        val d = AmbientPlaylistPlan.MAX_TOTAL_US
        val br = AmbientBetaExport.bitrateFor(1920, d, sdk = 29)
        val bytes = (br + 192_000L) * (d / 1_000_000L) / 8
        assertTrue("$bytes", bytes < 3_900_000_000L)
        assertEquals(AmbientBetaExport.bitrateFor(1920), AmbientBetaExport.bitrateFor(1920, d, sdk = 30))
        assertEquals(AmbientBetaExport.bitrateFor(1920), AmbientBetaExport.bitrateFor(1920, 600_000_000L, sdk = 29))
    }

    @Test fun songNamesLiveInTheTextTabOnly() {
        val music = File("src/main/java/com/eterno/visualizer/AmbientMusicPanel.kt").readText()
        val panel = music.substringAfter("fun AmbientMusicPanel(").substringBefore("fun AmbientSongNamesSection(")
        assertFalse("no title editing in the Música tab", panel.contains("AmbientField(\"Nome"))
        val screen = File("src/main/java/com/eterno/visualizer/AmbientBetaScreen.kt").readText()
        assertTrue(screen.substringAfter("fun AmbientTextTab(").contains("AmbientSongNamesSection("))
    }
}
