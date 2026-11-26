package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test

class AveeVizEffectsFidelityTest {
    @Test
    fun effectPassShaderSupportsPixelHorizontalVerticalMirrorAndEdgeAlpha() {
        val src = java.io.File("app/src/main/java/com/eterno/visualizer/AveeGlesEffectPass.kt")
            .takeIf { it.exists() }
            ?: java.io.File("src/main/java/com/eterno/visualizer/AveeGlesEffectPass.kt")
        val text = src.readText()
        assertTrue(text.contains("\"PixelEffect\"->9"))
        assertTrue(text.contains("uMirrorHorizontal"))
        assertTrue(text.contains("uMode==9"))
        assertTrue(text.contains("float edge=clamp(length(gx)+length(gy),0.,1.)"))
    }
}
