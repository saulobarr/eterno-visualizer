package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioQuickPalettesTest {
    @Test fun everyPaletteIsValidHexAndUnique() {
        val ids = StudioQuickPalettes.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        StudioQuickPalettes.all.forEach {
            listOf(it.top, it.middle, it.bottom).forEach { hex ->
                assertEquals(hex, StudioHex.normalize(hex))
            }
        }
    }

    @Test fun highlightIsBrighterThanCoreAndShadow() {
        fun lum(hex: String): Int { val v = hex.removePrefix("#").toInt(16)
            return (v shr 16 and 255) + (v shr 8 and 255) + (v and 255) }
        StudioQuickPalettes.all.forEach {
            assertTrue(it.label, lum(it.top) > lum(it.middle))
            assertTrue(it.label, lum(it.middle) > lum(it.bottom))
        }
    }

    @Test fun applySetsGradientAndIsRecognised() {
        val ice = StudioQuickPalettes.all.first { it.id == "ice" }
        val s = StudioQuickPalettes.apply(VisualizerSettings(), ice)
        assertEquals(StudioColorMode.GRADIENT, s.colorMode)
        assertEquals("ice", StudioQuickPalettes.selected(s)?.id)
        assertNotNull(StudioQuickPalettes.selected(s.copy(customColorTop = "#e8f8ff")))
        assertNull(StudioQuickPalettes.selected(s.copy(customColorMiddle = "#000000")))
    }
}
