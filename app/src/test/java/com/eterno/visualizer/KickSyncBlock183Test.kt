package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Block 83 (1.83.0-kicks-no-tempo): founder prints 14:08/14:12 — automatic kicks
 * "na maioria das vezes sai errado e atrasado". Causes fixed: decoder ignored
 * priming/PTS (every kick shifted late), candidate consolidation moved a hit to
 * a stronger frame up to 85 ms later, onset refinement barely looked backwards,
 * snares over a held 808 counted as kicks, and the preview clock slew trailed.
 * Avee study (.viz): continuous beat value, short capture windows, fast
 * attack/slow release — no discrete kick detector in the templates, so the
 * principles were applied originally (short punch window, immediate attack).
 */
class KickSyncBlock183Test {
    private val rate = 44100

    private fun kick(gain: Double): FloatArray {
        val n = (.35 * rate).toInt()
        return FloatArray(n) { i ->
            val t = i.toDouble() / rate
            val phase = 2 * PI * (48.0 * t + 92.0 * (1 - exp(-30.0 * t)) / 30.0)
            (gain * sin(phase) * exp(-9 * t) * minOf(1.0, t / .0008) * minOf(1.0, (.35 - t) / .05)).toFloat()
        }
    }

    private fun add(x: FloatArray, atSec: Double, s: FloatArray) {
        val o = (atSec * rate).toInt()
        for (i in s.indices) if (o + i < x.size) x[o + i] += s[i]
    }

    private fun analyze(x: FloatArray, initialTimeUs: Long = 0L): BeatSyncTimeline {
        val analyzer = BeatSyncAnalyzer(rate, initialTimeUs)
        var off = 0
        while (off < x.size) {
            val n = minOf(4096, x.size - off)
            analyzer.accept(x.copyOfRange(off, off + n), n)
            off += n
        }
        return analyzer.finish()
    }

    @Test fun primingBeforeMediaZeroDoesNotShiftKicksLate() {
        // 46.4 ms of encoder priming, then kicks on the media clock at 1.0/1.5/2.0 s.
        val primingUs = 46_400L
        val x = FloatArray(rate * 3)
        for (t in listOf(1.0, 1.5, 2.0)) add(x, t + primingUs / 1e6, kick(.8))
        val tl = analyze(x, initialTimeUs = -primingUs)
        val found = tl.kickTimesUs.map { it / 1e6 }
        for (t in listOf(1.0, 1.5, 2.0)) {
            val best = found.minByOrNull { abs(it - t) } ?: 99.0
            assertTrue("kick at $t found at $best (all: $found)", abs(best - t) < .01)
        }
        assertTrue("no kick before zero", tl.kickTimesUs.all { it >= 0L })
    }

    @Test fun strongerSecondBumpDoesNotMoveTheAttackLater() {
        // A hit whose second bump 45 ms later is stronger is still one kick, at
        // the first attack — consolidation used to move it to the later frame.
        val x = FloatArray(rate * 6)
        for (t in listOf(1.0, 2.0, 3.0, 4.0)) {
            add(x, t, kick(.45))
            add(x, t + .045, kick(.85))
        }
        val found = analyze(x).kickTimesUs.map { it / 1e6 }
        for (t in listOf(1.0, 2.0, 3.0, 4.0)) {
            val near = found.filter { abs(it - t) < .12 }
            assertEquals("one kick near $t: $found", 1, near.size)
            assertTrue("kick near $t at ${near.first()}, not the later bump",
                near.first() < t + .03)
        }
    }

    @Test fun snareOverAHeld808IsNotAKick() {
        val x = FloatArray(rate * 8)
        var phase = 0.0
        for (i in x.indices) {
            phase += 2 * PI * 41.2 / rate
            x[i] = (.45 * tanh(2.0 * sin(phase))).toFloat()
        }
        for (t in listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0)) add(x, t, kick(.8))
        // Snares halfway between kicks: noise burst, body 180 Hz, no sub jump.
        var seed = 99
        val snare = FloatArray((.18 * rate).toInt()) { i ->
            val t = i.toDouble() / rate
            seed = seed * 1103515245 + 12345
            val noise = ((seed ushr 16) and 0x7fff) / 16384.0 - 1.0
            (.7 * noise * exp(-28 * t) + .5 * sin(2 * PI * 180 * t) * exp(-22 * t)).toFloat()
        }
        for (t in listOf(1.5, 2.5, 3.5, 4.5, 5.5)) add(x, t, snare)
        val tl = analyze(x)
        val visible = tl.kickTimesUs.indices
            .filter { tl.kickStrengths[it] >= BeatSyncLevels.kickFloor(1f, .70f) }
            .map { tl.kickTimesUs[it] / 1e6 }
        val snareHits = visible.count { v -> listOf(1.5, 2.5, 3.5, 4.5, 5.5).any { abs(it - v) < .06 } }
        val kickHits = listOf(1.0, 2.0, 3.0, 4.0, 5.0, 6.0).count { t -> visible.any { abs(it - t) < .06 } }
        assertTrue("kicks found $kickHits/6: $visible", kickHits >= 5)
        assertTrue("snares counted as kicks: $snareHits ($visible)", snareHits <= 1)
    }

    @Test fun pcmAlignerFillsGapsAndSkipsOverlaps() {
        val gap = PcmTimelineAligner.plan(1_000_000L, 1_046_400L, 1024, rate)
        assertEquals(2046L, gap.silenceFrames)
        assertEquals(0, gap.skipFrames)
        val overlap = PcmTimelineAligner.plan(1_000_000L, 976_800L, 2048, rate)
        assertEquals(0L, overlap.silenceFrames)
        assertEquals(1023, overlap.skipFrames)
        val aligned = PcmTimelineAligner.plan(1_000_000L, 1_001_000L, 1024, rate)
        assertEquals(0L, aligned.silenceFrames)
        assertEquals(0, aligned.skipFrames)
    }

    @Test fun previewClockCatchesUpWithoutTrailing() {
        // Steady 30 ms report lag: two corrections must remove most of it.
        var anchor = 1_000_000L
        repeat(2) { anchor = PlaybackClock.slewedUs(anchor + 25_000L, anchor + 55_000L) }
        assertTrue("anchor $anchor", anchor > 1_000_000L + 50_000L)
        // A seek snaps at once; small jitter is smoothed, not followed raw.
        assertEquals(5_000_000L, PlaybackClock.slewedUs(1_000_000L, 5_000_000L))
        assertEquals(1_001_000L, PlaybackClock.slewedUs(1_000_000L, 1_003_000L))
    }

    @Test fun qualityReportReadsTheGrid() {
        val grid = LongArray(32) { 1_000_000L + it * 500_000L }
        val onGrid = LongArray(24) { 1_000_000L + it * 250_000L }
        val tl = BeatSyncTimeline(LongArray(0), FloatArray(0), onGrid,
            FloatArray(onGrid.size) { .9f }, rate, 20_000_000L,
            rhythm = BeatSyncRhythm(beatGridUs = grid, bpm = 120f))
        val report = KickSyncQuality.of(tl)
        assertEquals(24, report.firmKicks)
        assertTrue(report.onGridShare > .95f)
        assertEquals("grade forte", report.label)
    }

    @Test fun reanalyzeAndCacheContracts() {
        fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.exists() } ?: File("src/main/java/com/eterno/visualizer/$name")).readText()
        assertTrue(src("KickEditor.kt").contains("Reanalisar kicks"))
        assertTrue(src("KickEditor.kt").contains("KickSyncQuality.of"))
        assertTrue(src("BeatSyncSession.kt").contains("fun reanalyze()"))
        assertTrue(src("BeatSyncCache.kt").contains("beatsync-v15"))
        assertTrue(src("BeatSyncDecoder.kt").contains("PcmTimelineAligner.plan"))
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("../app/build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionName = \"1.83.0-kicks-no-tempo\""))
        assertTrue(gradle.contains("versionCode = 226"))
    }
}
