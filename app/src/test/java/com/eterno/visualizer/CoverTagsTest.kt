package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

@org.junit.Ignore("diagnostic") class CoverTagsTest {
    private val major = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val minor = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    @Test
    fun everyRotatedProfileIsFoundAsItsKey() {
        for (key in 0 until 24) {
            val p = if (key < 12) major else minor
            val chroma = DoubleArray(12) { p[Math.floorMod(it - key % 12, 12)] }
            assertEquals(key, MusicalKey.detect(chroma))
        }
        assertEquals(MusicalKey.UNKNOWN, MusicalKey.detect(DoubleArray(12) { 1.0 }))
        assertEquals(MusicalKey.UNKNOWN, MusicalKey.detect(DoubleArray(12)))
    }

    @Test
    fun keyNamesInEveryNotation() {
        assertEquals("Am", MusicalKey.name(21, KeyNotation.LETTERS))
        assertEquals("Bb", MusicalKey.name(10, KeyNotation.LETTERS))
        assertEquals("F#m", MusicalKey.name(18, KeyNotation.LETTERS))
        assertEquals("Lá menor", MusicalKey.name(21, KeyNotation.SOLFEGE))
        assertEquals("Dó maior", MusicalKey.name(0, KeyNotation.SOLFEGE))
        assertEquals("8B", MusicalKey.camelot(0))   // C major
        assertEquals("8A", MusicalKey.camelot(21))  // A minor
        assertEquals("9B", MusicalKey.camelot(7))   // G major
        assertEquals("9A", MusicalKey.camelot(16))  // E minor
        assertEquals("11A", MusicalKey.camelot(18)) // F# minor
        assertEquals("", MusicalKey.name(-1, KeyNotation.CAMELOT))
    }

    @Test
    fun analyzerFindsTheKeyOfASyntheticSong() {
        // A natural minor: a bass drone on A, then i - iv - v - i chords (Am Dm Em Am).
        val rate = 44100
        val chords = arrayOf(
            doubleArrayOf(221.0, 261.63, 329.63), doubleArrayOf(293.66, 349.23, 440.0),
            doubleArrayOf(329.63, 392.0, 493.88), doubleArrayOf(221.0, 261.63, 329.63))
        val a = BeatSyncAnalyzer(rate)
        val buf = FloatArray(4096)
        var n = 0L
        for (bar in 0 until 8) {
            val notes = chords[bar % 4]
            var left = rate
            while (left > 0) {
                val m = minOf(left, buf.size)
                for (i in 0 until m) {
                    val t = (n + i).toDouble() / rate
                    var v = .25 * sin(2 * PI * 110.0 * t)
                    for (f in notes) v += .15 * sin(2 * PI * f * t)
                    buf[i] = v.toFloat()
                }
                a.accept(buf, m); n += m; left -= m
            }
        }
        assertEquals(21, a.finish().key)
    }

    @Test
    fun tagTextFollowsTheToggles() {
        val c = CoverStageControls(tagEnabled = true)
        assertEquals("128 BPM  ·  Am", CoverTags.text(c, 127.6f, 21))
        assertEquals("128 BPM", CoverTags.text(c, 128f, MusicalKey.UNKNOWN))
        assertEquals("Am", CoverTags.text(c, 0f, 21))
        assertEquals("8A", CoverTags.text(c.copy(tagBpm = false, tagNotation = KeyNotation.CAMELOT), 128f, 21))
        assertEquals("", CoverTags.text(c.copy(tagBpm = false, tagKey = false), 128f, 21))
    }

    @Test
    fun tagSitsInItsCornerAndMovesOutOfTheShortsBands() {
        val aspect = CoverSafeZones.aspectOf(true)
        val c = CoverStageControls(tagEnabled = true, tagCorner = CoverCorner.TOP_RIGHT)
        val out = FloatArray(2)
        CoverTags.center(c, aspect, .2f, out)
        assertTrue(out[0] > .5f && out[1] < .5f)
        assertTrue(CoverSafeZones.check(c, SafeZones.Platform.SHORTS, aspect).any { it.item == CoverSafeZones.Item.TAG })
        val fixed = CoverSafeZones.fix(c, SafeZones.Platform.SHORTS, aspect)
        assertTrue(fixed.tagOffsetY > 0f)
        assertFalse(CoverSafeZones.check(fixed, SafeZones.Platform.SHORTS, aspect).any { it.item == CoverSafeZones.Item.TAG })
        assertEquals(fixed, CoverSafeZones.fix(fixed, SafeZones.Platform.SHORTS, aspect))
    }

    @Test
    fun oldProjectsKeepThePlainLineAndNoTag() {
        val old = CoverStageJson.read(org.json.JSONObject("{}"))
        assertEquals(CoverProgressStyle.LINE, old.progressStyle)
        assertFalse(old.progressTimer)
        assertFalse(old.tagEnabled)
        val c = CoverStageControls(progressBar = true, progressStyle = CoverProgressStyle.NEON, progressTimer = true,
            tagEnabled = true, tagKey = false, tagNotation = KeyNotation.SOLFEGE, tagCorner = CoverCorner.BOTTOM_LEFT,
            tagSize = .9f, tagOffsetY = .3f, tagColorHex = "#FF00AA")
        assertEquals(c, CoverStageJson.read(CoverStageJson.write(c)))
    }

    @Test
    fun shadersKeepTheProjectRules() {
        val tags = CoverTagsShader.FRAGMENT
        assertFalse(tags.contains("pow(") || tags.contains("gl_FragCoord"))
        listOf("uText", "uRes", "uTag", "uTagColor", "uBeat", "uTimer", "uClockA", "uClockB", "uTimerY", "uRowA", "uRowW")
            .forEach { assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(tags)) }
        assertTrue(Regex("uniform float uProgressStyle;").containsMatchIn(CoverStageShader.FRAGMENT))
        assertTrue(Regex("uniform float uBarKick;").containsMatchIn(CoverStageShader.FRAGMENT))
    }

    @Test
    fun clockDigitsAreExactAndTextCacheKeyTracksTheInputs() {
        val d = FloatArray(4)
        CoverTags.clockDigits(59.999f, d); assertTrue(d.contentEquals(floatArrayOf(-1f, 0f, 5f, 9f)))
        CoverTags.clockDigits(60f, d); assertTrue(d.contentEquals(floatArrayOf(-1f, 1f, 0f, 0f)))
        CoverTags.clockDigits(754f, d); assertTrue(d.contentEquals(floatArrayOf(1f, 2f, 3f, 4f)))
        CoverTags.clockDigits(Float.NaN, d); assertTrue(d.contentEquals(floatArrayOf(-1f, 0f, 0f, 0f)))
        val c = CoverStageControls(tagEnabled = true)
        val k = CoverTags.stateKey(c, 128f, 21)
        assertEquals(k, CoverTags.stateKey(c, 128.2f, 21))
        assertTrue(k != CoverTags.stateKey(c, 129f, 21))
        assertTrue(k != CoverTags.stateKey(c, 128f, 9))
        assertTrue(k != CoverTags.stateKey(c.copy(tagNotation = KeyNotation.CAMELOT), 128f, 21))
        assertTrue(k != CoverTags.stateKey(c.copy(tagKey = false), 128f, 21))
    }
}
