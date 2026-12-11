package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** 1.16.0: a tonal 808 note reacts softer than a clicking kick (KickPicker rule 7). */
class Kick808Test {
    private val rate = 44100

    /** Kicks every 0.5 s (60 Hz body, optional 3.5 kHz beater click) and 808 notes at +0.25 s of every other beat. */
    private fun render(click: Boolean, notes: Boolean): BeatSyncTimeline {
        val a = BeatSyncAnalyzer(rate)
        val total = 12 * rate
        val buf = FloatArray(2048)
        var seed = 12345
        var off = 0
        while (off < total) {
            val len = minOf(buf.size, total - off)
            for (i in 0 until len) {
                val t = (off + i).toDouble() / rate
                val beat = t % .5
                var s = 0.0
                if (beat < .25) {
                    s += .7 * sin(2 * PI * 60 * beat) * exp(-18 * beat)
                    if (click && beat < .006) {
                        seed = seed * 1103515245 + 12345
                        val noise = ((seed ushr 16) and 0x7fff) / 16384.0 - 1.0
                        s += .35 * noise * sin(2 * PI * 3500 * beat) * exp(-600 * beat)
                    }
                }
                // A note after every other kick: a third of the hits, as in the busier real tracks.
                if (notes && beat >= .25 && ((t / .5).toInt() % 2 == 0)) {
                    val age = beat - .25
                    // A held sub note with a fast attack and a 120-300 Hz knock, but no click:
                    // it passes rules 1-5 like the tonal hits measured on real tracks.
                    s += .6 * sin(2 * PI * 49 * age) * minOf(1.0, age / .003) * exp(-1.5 * age)
                    s += .5 * sin(2 * PI * 180 * age) * exp(-45 * age)
                }
                // A faint noise floor (hats, reverb, tape) as every real mix has: without it the
                // click band is digital silence and any onset leak would read as a click.
                seed = seed * 1103515245 + 12345
                s += .012 * (((seed ushr 16) and 0x7fff) / 16384.0 - 1.0)
                buf[i] = s.toFloat()
            }
            a.accept(buf, len)
            off += len
        }
        return a.finish()
    }

    private fun near(tl: BeatSyncTimeline, phase: Double) =
        tl.kickTimesUs.indices.filter { abs((tl.kickTimesUs[it] / 1e6) % .5 - phase) < .04 }
            .map { tl.kickStrengths[it] }

    @Test fun tonalNotesBetweenClickingKicksReactAtMostAboutHalf() {
        val tl = render(click = true, notes = true)
        val kicks = near(tl, 0.0) + near(tl, .5)
        assertTrue("kicks found", kicks.size >= 15)
        val notes = near(tl, .25)
        assertTrue("808 notes picked", notes.size >= 6)
        val kickMedian = kicks.sorted()[kicks.size / 2]
        for (n in notes) assertTrue("808 note $n vs kick $kickMedian", n <= kickMedian * .6f)
    }

    @Test fun aTrackWithoutClicksKeepsItsStrengths() {
        // No kick clicks at all: the rule is off, so the picker is unchanged by the click band.
        val tl = render(click = false, notes = true)
        val again = render(click = false, notes = true)
        assertEquals(tl.kickTimesUs.toList(), again.kickTimesUs.toList())
        val notes = near(tl, .25)
        assertTrue("808 notes picked", notes.size >= 6)
        val kicks = near(tl, 0.0) + near(tl, .5)
        // Nothing halved: the notes keep a strength well above half of the kicks'.
        assertTrue(notes.sorted()[notes.size / 2] > kicks.sorted()[kicks.size / 2] * KickPicker.TONAL_WEIGHT * 1.2f)
    }
}
