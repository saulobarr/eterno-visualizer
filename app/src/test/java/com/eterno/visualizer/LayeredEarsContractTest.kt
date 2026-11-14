package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test

class LayeredEarsContractTest {
    @Test fun phonkMaskWritesBodyStripesAndSheen() {
        assertTrue(FelineAveeShader.MASK_LIQUID.contains("frag = vec4(m, stripes, sheen, 1.0);"))
    }

    @Test fun felineMaskLeavesContourChannelsEmpty() {
        assertTrue(FelineAveeShader.MASK.contains("frag = vec4(m, 0.0, 0.0, 1.0);"))
    }

    @Test fun composeDrawsContrastRimAndStripes() {
        val c = FelineAveeShader.COMPOSE
        assertTrue(c.contains("float rim = exp("))
        assertTrue(c.contains("stripeLight"))
    }
}
