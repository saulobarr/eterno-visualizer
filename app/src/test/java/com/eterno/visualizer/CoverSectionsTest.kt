package com.eterno.visualizer

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

@org.junit.Ignore("diagnostic") class CoverSectionsTest {
    private val hop = 11_610L

    /** Intensity per second ranges: calm .25 with a 2 s loud blip, drop, calm, drop. */
    private fun song(level: (Double) -> Float, seconds: Int = 90): BeatSyncTimeline {
        val n = (seconds * 1_000_000L / hop).toInt()
        val times = LongArray(n) { it * hop }
        val intensity = FloatArray(n) { level(times[it] / 1e6) }
        val grid = LongArray(seconds * 2) { 100_000L + it * 500_000L }
        return BeatSyncTimeline(times, intensity, LongArray(0), FloatArray(0), 44_100, n * hop,
            rhythm = BeatSyncRhythm(beatGridUs = grid, bpm = 120f), intensity = intensity)
    }

    private val phonk = song({ t ->
        when {
            t < 8.0 -> .25f
            t < 10.0 -> .90f           // short loud blip: not a section
            t < 20.0 -> .25f
            t < 50.0 -> .85f
            t < 62.0 -> .30f
            else -> .88f
        }
    })

    @Test fun findsDropsOnTheBeatAndIgnoresShortBlips() {
        val map = SectionMap.from(phonk)
        assertArrayEquals(longArrayOf(20_100_000L, 50_100_000L, 62_100_000L), map.boundariesUs)
        assertEquals(2, map.drops)
        assertEquals(0f, map.heaviness(9_000_000L), 0f)
        assertEquals(1f, map.heaviness(30_000_000L), 0f)
        assertEquals(0f, map.heaviness(56_000_000L), 0f)
        assertEquals(1f, map.heaviness(80_000_000L), 0f)
    }

    @Test fun dropLandsAtOnceAndCalmEasesIn() {
        val map = SectionMap.from(phonk)
        // On the drop: full within 120 ms.
        assertTrue(map.heaviness(20_100_000L + 130_000L) > .99f)
        assertEquals(0f, map.heaviness(20_099_000L), 0f)
        // Leaving the drop takes about 1.2 s, with no jump at 60 fps.
        assertTrue(map.heaviness(50_100_000L + 600_000L) in .3f..0.7f)
        var last = map.heaviness(0L)
        var t = 0L
        while (t < 90_000_000L) {
            val v = map.heaviness(t)
            assertTrue("salto em $t", abs(v - last) < .25f)
            last = v; t += 16_667L
        }
    }

    @Test fun flatTrackHasNoSections() {
        val map = SectionMap.from(song({ .7f }))
        assertEquals(0, map.boundariesUs.size)
        assertEquals(1f, map.heaviness(30_000_000L), 0f)
        val out = FloatArray(CoverSectionFx.SIZE)
        CoverSectionFx.evaluate(CoverStageControls(sectionsEnabled = true, transitionStyle = CoverTransitionStyle.FLASH),
            map, 30_000_000L, out)
        assertEquals(1f, out[0], 0f); assertEquals(0f, out[1], 0f)
    }

    @Test fun transitionsHitTheChosenBoundaries() {
        val map = SectionMap.from(phonk)
        val flash = CoverTransitionStyle.FLASH
        assertEquals(1f, map.transition(20_100_000L, flash, CoverTransitionWhen.DROPS), 1e-6f)
        assertTrue("começa um pouco antes", map.transition(20_080_000L, flash, CoverTransitionWhen.DROPS) > 0f)
        assertTrue(map.transition(21_300_000L, flash, CoverTransitionWhen.DROPS) < .02f)
        // The end of a drop is not a drop...
        assertEquals(0f, map.transition(50_100_000L, flash, CoverTransitionWhen.DROPS), 0f)
        // ...but it is a section change.
        assertEquals(1f, map.transition(50_100_000L, flash, CoverTransitionWhen.ALL), 1e-6f)
        for (style in CoverTransitionStyle.values()) {
            var t = 19_000_000L
            var last = 0f
            while (t < 22_000_000L) {
                val v = map.transition(t, style, CoverTransitionWhen.DROPS)
                assertTrue("$style limite", v in 0f..1f)
                // DIP recovers fast but is still a curve, never a one-frame cut back.
                // The strobe (1.23.0) is made of hard pulses on purpose.
                if (style != CoverTransitionStyle.STROBE) assertTrue("$style salto em $t", abs(v - last) < .6f)
                last = v; t += 16_667L
            }
        }
    }

    @Test fun calmPartsKeepTheChosenShare() {
        val map = SectionMap.from(phonk)
        val c = CoverStageControls(sectionsEnabled = true, sectionCalm = .3f,
            transitionStyle = CoverTransitionStyle.GLITCH, transitionStrength = .5f)
        val out = FloatArray(CoverSectionFx.SIZE)
        CoverSectionFx.evaluate(c, map, 14_000_000L, out)
        assertEquals(.3f, out[0], 1e-6f)
        CoverSectionFx.evaluate(c, map, 35_000_000L, out)
        assertEquals(1f, out[0], 1e-6f)
        CoverSectionFx.evaluate(c, map, 20_250_000L, out)
        assertTrue(out[4] > .2f && out[4] <= .5f)
        assertEquals(0f, out[1] + out[2] + out[3], 0f)
        CoverSectionFx.evaluate(c.copy(sectionsEnabled = false), map, 14_000_000L, out)
        assertEquals(1f, out[0], 0f); assertEquals(0f, out[4], 0f)
    }

    @Test fun sectionSettingsRoundTripAndOldProjectsStayOff() {
        val old = CoverStageJson.read(JSONObject().put("fxGrain", .1))
        assertEquals(false, old.sectionsEnabled)
        assertEquals(CoverTransitionStyle.OFF, old.transitionStyle)
        val c = CoverStageControls(sectionsEnabled = true, sectionCalm = .15f,
            transitionStyle = CoverTransitionStyle.ZOOM, transitionWhen = CoverTransitionWhen.ALL,
            transitionStrength = .4f)
        assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
    }
}
