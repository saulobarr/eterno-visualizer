package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.56.0: three thumbnail variants for YouTube's "Test & compare". */
class ThumbnailAbTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun threeClearlyDifferentVariants() {
        val v = CoverThumbnailMath.AB_VARIANTS
        assertEquals(3, v.size)
        assertEquals(listOf("A", "B", "C"), v.map { it.first })
        // Each pair differs in at least two of: frame, title place, font.
        for (i in v.indices) for (j in i + 1 until v.size) {
            val a = v[i].second; val b = v[j].second
            val diff = listOf(a.moment != b.moment, a.place != b.place, a.font != b.font).count { it }
            assertTrue("${v[i].first}/${v[j].first}", diff >= 2)
        }
        assertTrue(v.all { it.second.title })
    }

    @Test fun namesAndTheOtherMoment() {
        assertEquals("Minha_thumb_B.jpg", CoverThumbnailMath.variantName("Minha_thumb.jpg", "B"))
        assertEquals("x_A.jpg", CoverThumbnailMath.variantName("x", "A"))
        val moments = listOf(30_000L..45_000L, 98_000L..113_000L, 150_000L..165_000L)
        assertEquals(30_000L, CoverThumbnailMath.otherMoment(moments, 98_000L))
        assertEquals(98_000L, CoverThumbnailMath.otherMoment(moments, 31_000L))
        assertEquals(30_000L, CoverThumbnailMath.otherMoment(moments, null))
        assertNull(CoverThumbnailMath.otherMoment(listOf(0L..15_000L), 2_000L))
        assertTrue(src("EternoExportDialog.kt").contains("CoverThumbnailMath.AB_VARIANTS"))
    }
}
