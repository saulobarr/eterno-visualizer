package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression for the black VIZ final preview (C14/C15/C21).
 *
 * The fragment shader used uSpriteKind without declaring it. Android GLES3
 * rejected the particle shader, so the particle-only FBOs stayed transparent;
 * C6 then composited opaque inverted masks over the underlying content.
 * Shader compilation on real GPU remains part of device QA.
 */
class AveeVizGlesShaderContractTest {
    private fun removeComments(shader: String): String =
        shader.replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("(?m)//.*$"), "")

    private fun missingUniformDeclarations(shader: String): Set<String> {
        val source = removeComments(shader)
        val reads = Regex("\\bu[A-Z][A-Za-z0-9_]*\\b")
            .findAll(source).map { it.value }.toSet()
        val declared = Regex("\\buniform\\s+\\w+\\s+([^;]+);")
            .findAll(source)
            .flatMap { it.groupValues[1].split(',').asSequence().map(String::trim) }
            .toSet()
        return reads - declared
    }

    @Test fun fragmentUsesOnlyDeclaredUniforms() {
        val vertex = AveeGlesParticlesPass.VERT
        val fragment = AveeGlesParticlesPass.FRAG
        assertTrue(fragment.contains("uniform float uSpriteKind;"))
        assertEquals(emptySet<String>(), missingUniformDeclarations(vertex))
        assertEquals(emptySet<String>(), missingUniformDeclarations(fragment))
    }

    @Test fun particleShaderKeepsSoftGlowAndRingSpriteModes() {
        val fragment = AveeGlesParticlesPass.FRAG
        assertTrue(fragment.contains("gl_PointCoord"))
        assertTrue(fragment.contains("exp(-r*4.)"))
        assertTrue(fragment.contains("uSpriteKind>.5"))
        assertTrue(fragment.contains("frag=vec4(vColor.rgb*a,a);"))
    }
}
