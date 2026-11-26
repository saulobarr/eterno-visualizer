package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsKineticTest {
    private val measure = GlyphMeasure { if (it == ' ') 0.3f else 0.6f }

    @Test
    fun newKineticMovesProduceDeterministicPhysicalGlyphTransforms() {
        val moves = listOf(
            LyricMove.KINETIC_SLAM,
            LyricMove.GLITCH_SLICE,
            LyricMove.LIQUID_REVEAL,
            LyricMove.KINETIC_BOUNCE
        )
        for (move in moves) {
            val track = LyricsTrack(
                enabled = true,
                lines = listOf(LyricLine(0L, 4_000L, "ETERNO STUDIO")),
                animation = LyricAnimation(move = move, inMs = 500, outMs = 200, stagger = LyricStagger.WORD)
            )
            val f1 = LyricsMotion.frame(track, 180L, 9f / 16f, measure)
            val f2 = LyricsMotion.frame(track, 180L, 9f / 16f, measure)
            assertEquals(f1.glyphs.size, f2.glyphs.size)
            assertTrue(f1.glyphs.isNotEmpty())
            assertEquals(f1.glyphs[0].sx, f2.glyphs[0].sx, 0f)
            assertEquals(f1.glyphs[0].x, f2.glyphs[0].x, 0f)
        }
    }

    @Test
    fun lyricsStudioIncludesGenerativeWorldBackdropsAndStudioPresets() {
        assertTrue(LyricBackgroundMode.VOID_SINGULARITY.ordinal == 5)
        assertTrue(LyricBackgroundMode.LIQUID_CHROME.ordinal == 6)
        assertTrue(LyricBackgroundMode.CYBER_OVERDRIVE.ordinal == 7)
        assertTrue(LyricBackgroundMode.VHS_ANALOG_HELL.ordinal == 8)

        val amber = LyricStylePreset.STUDIO_AMBER.apply(LyricTextStyle())
        assertEquals(0xFFF8910E.toInt(), amber.glowColor)
        assertTrue(amber.uppercase)
    }
}
