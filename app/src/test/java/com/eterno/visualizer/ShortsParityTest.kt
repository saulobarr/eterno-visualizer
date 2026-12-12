package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.47.0: the ring visualizer round the Shorts card and the VHS effects over the card. */
class ShortsParityTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private fun box(style: CoverPlayerStyle, aspect: Float, size: Float = 0f, y: Float = 0f, breath: Float = 1f) =
        FloatArray(CoverPlayerMath.BOX_SIZE).also { CoverPlayerMath.ringBox(style, aspect, size, y, breath, it) }

    @Test fun ringBoxMatchesTheCardDesignBoxes() {
        val aspect = 9f / 16f
        // Glass: 0.43 x 0.40 half sizes in design units, centred.
        val s = CoverPlayerMath.scale(CoverPlayerStyle.GLASS, aspect, 0f)
        val g = box(CoverPlayerStyle.GLASS, aspect)
        assertEquals(0f, g[CoverPlayerMath.BOX_X], 0f)
        assertEquals(0f, g[CoverPlayerMath.BOX_Y], 1e-6f)
        assertEquals(.43f * s, g[CoverPlayerMath.BOX_HW], 1e-6f)
        assertEquals(.40f * s, g[CoverPlayerMath.BOX_HH], 1e-6f)
        assertEquals(.05f * s, g[CoverPlayerMath.BOX_R], 1e-6f)
        // Capsule: a pill (radius = half height), a little above the centre.
        val c = box(CoverPlayerStyle.CAPSULE, aspect)
        assertEquals(c[CoverPlayerMath.BOX_HH], c[CoverPlayerMath.BOX_R], 1e-6f)
        assertTrue(c[CoverPlayerMath.BOX_Y] > 0f)
    }

    @Test fun ringBoxFitsTheFrameAndFollowsTheSliders() {
        for (style in listOf(CoverPlayerStyle.PREVIEW, CoverPlayerStyle.GLASS, CoverPlayerStyle.CAPSULE)) {
            for (aspect in listOf(9f / 16f, 1f, 16f / 9f)) {
                val b = box(style, aspect)
                assertTrue("$style $aspect inside", b[CoverPlayerMath.BOX_HW] <= aspect * .5f)
                assertTrue("$style $aspect inside", b[CoverPlayerMath.BOX_HH] <= .5f)
                assertTrue(b[CoverPlayerMath.BOX_HW] > 0f && b[CoverPlayerMath.BOX_HH] > 0f)
            }
            // Position slider moves the box by offsetY; the size slider grows it.
            val base = box(style, 9f / 16f)
            val up = box(style, 9f / 16f, y = 1f)
            assertEquals(.25f, up[CoverPlayerMath.BOX_Y] - base[CoverPlayerMath.BOX_Y], 1e-5f)
            assertTrue(box(style, 9f / 16f, size = 1f)[CoverPlayerMath.BOX_HW] > base[CoverPlayerMath.BOX_HW])
            // The 3D breath grows the box like the card (never past the frame sides).
            val big = box(style, 9f / 16f, breath = 1.03f)
            assertTrue(big[CoverPlayerMath.BOX_HH] >= base[CoverPlayerMath.BOX_HH])
            assertTrue(big[CoverPlayerMath.BOX_HW] <= 9f / 32f + 1e-4f)
        }
    }

    @Test fun ringBoxIsAPureFunction() {
        val a = box(CoverPlayerStyle.PREVIEW, .5625f, .3f, -.2f, 1.02f)
        val b = box(CoverPlayerStyle.PREVIEW, .5625f, .3f, -.2f, 1.02f)
        assertTrue(a.contentEquals(b))
    }

    @Test fun ringFollowsTheCardThroughTheHook() {
        val aspect = 9f / 16f
        val b = box(CoverPlayerStyle.GLASS, aspect)
        val same = b.copyOf()
        CoverPlayerMath.hookAlign(same, 1f, 0f, 0f, aspect)
        assertTrue(same.contentEquals(b))
        // Where the stage shows the card: a card point X sits at stage point X / zoom + shake.
        val z = 1.25f; val sx = .02f; val sy = -.01f
        val a = b.copyOf()
        CoverPlayerMath.hookAlign(a, z, sx, sy, aspect)
        assertEquals(b[CoverPlayerMath.BOX_X] / z + sx * aspect, a[CoverPlayerMath.BOX_X], 1e-6f)
        assertEquals(b[CoverPlayerMath.BOX_Y] / z + sy, a[CoverPlayerMath.BOX_Y], 1e-6f)
        assertEquals(b[CoverPlayerMath.BOX_HW] / z, a[CoverPlayerMath.BOX_HW], 1e-6f)
        assertEquals(b[CoverPlayerMath.BOX_R] / z, a[CoverPlayerMath.BOX_R], 1e-6f)
        // Round trip through the two cameras: screen d -> card point d/zc + sc, stage point d/zp + sp.
        val sp = .03f; val sc = sp - sx; val zc = 1.1f; val zp = zc * z
        val d = .2f
        val cardPt = (d / zc + sc) * aspect   // frame x of a card point under screen d
        val stagePt = (d / zp + sp) * aspect
        val mapped = cardPt / z + sx * aspect
        // Equal up to the card camera's own (1 - 1/zoom) * shake term.
        assertEquals(stagePt, mapped, kotlin.math.abs(sc * (1f - 1f / z) * aspect) + 1e-5f)
        assertTrue(src("EternoGpuPreview.kt").contains("CoverPlayerMath.hookAlign(coverRingBox, coverHook[CoverHook.ZOOM]"))
    }

    @Test fun ringOpensWithTheCardsOwnCurve() {
        assertEquals(0f, CoverPlayerMath.ringOpen(CoverPlayerStyle.GLASS, 0f), 0f)
        assertEquals(1f, CoverPlayerMath.ringOpen(CoverPlayerStyle.GLASS, 1f), 0f)
        assertEquals(.5f, CoverPlayerMath.ringOpen(CoverPlayerStyle.PREVIEW, .5f), 1e-6f)
        // The capsule's ring waits for the pill (the card's smoothstep(.52, .92)).
        assertEquals(0f, CoverPlayerMath.ringOpen(CoverPlayerStyle.CAPSULE, .5f), 0f)
        assertEquals(1f, CoverPlayerMath.ringOpen(CoverPlayerStyle.CAPSULE, .95f), 0f)
    }

    @Test fun shaderRunsTheRingRoundTheCard() {
        val stage = CoverStageShader.FRAGMENT
        assertTrue(stage.contains("uniform vec4 uRingBox;"))
        assertTrue(stage.contains("uniform float uRingBoxR;"))
        assertTrue(stage.contains("rDS = sdRect(rp, uRingBox.zw, uRingBoxR);"))
        assertTrue(stage.contains("float ringO = rDS - "))
        val r = src("EternoGpuPreview.kt")
        // The ring is no longer switched off under the card.
        assertFalse(r.contains("\"uRing\"), if (noSquare) 0f"))
        assertTrue(r.contains("\"uRingBox\""))
        assertTrue(r.contains("uniform1f(p, \"uRingBoxR\""))
        assertTrue(r.contains("CoverPlayerMath.ringBox("))
    }

    @Test fun shortsBlackBackdropRunsTheStageForEveryScreenEffectAndTheRing() {
        val shorts = CoverStageControls.shortPreview()
        assertFalse(CoverExtras.stageOnBlack(shorts.copy(ringStyle = CoverRingStyle.OFF)))
        listOf(
            shorts.copy(vhsTracking = .5f), shorts.copy(vhsJitter = .5f), shorts.copy(vhsChroma = .5f),
            shorts.copy(vhsWarp = .5f), shorts.copy(vhsBars = .5f), shorts.copy(fxLens = .5f),
            shorts.copy(fxCrt = .5f), shorts.copy(fxMosaic = .5f), shorts.copy(fxHalftone = .5f),
            shorts.copy(fxBloom = .5f), shorts.copy(fxDuotone = .5f), shorts.copy(beatColor = .5f),
            shorts.copy(beatVignette = .5f),
            shorts.copy(ringStyle = CoverRingStyle.values().last(), ringAmount = .6f),
        ).forEachIndexed { i, c -> assertTrue("case $i", CoverExtras.stageOnBlack(c)) }
    }

    @Test fun screenEffectsRunAfterTheCardOnlyWhenNeeded() {
        val fx = FloatArray(CoverScreenFx.SIZE)
        assertFalse(CoverScreenFx.active(fx))
        fx[13] = .2f
        assertTrue(CoverScreenFx.active(fx))
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("coverScreenFxOver = player && c.fxLayer == CoverFxLayer.ALL && CoverScreenFx.active(sf)"))
        assertTrue(r.contains("if (player && coverScreenFxOver) drawCoverScreenFx("))
        // The stage pass leaves them out then, so nothing is applied twice.
        assertTrue(r.contains("val sk = if (coverScreenFxOver) 0f else 1f"))
    }

    @Test fun screenFxShaderSharesTheStageMathsAndDeclaresWhatTheRendererSets() {
        val fx = CoverStageShader.SCREEN_FX
        assertTrue(fx.startsWith("#version 300 es"))
        // The checker resolves only expressions that start with a literal.
        assertTrue(src("CoverStageShader.kt").contains("val SCREEN_FX: String = \"\"\"#version 300 es"))
        // The beat vignette is a background vignette: not a screen effect over the card.
        assertFalse(CoverExtras.screenFxOn(CoverStageControls.shortPreview().copy(beatVignette = .5f)))
        // The mosaic reads averaged mips of the copy.
        assertTrue(fx.contains("lod = log2(max(uAspect.y / cells, 1.0));"))
        assertTrue(fx.contains("vec3 screenColor("))
        assertTrue(CoverStageShader.FRAGMENT.contains("vec3 screenColor("))
        assertFalse(fx.contains("gl_FragCoord"))
        assertFalse(fx.contains("pow("))
        listOf("uScene", "uCover", "uCoverLods", "uAspect", "uTime", "uVhsA", "uFxB", "uFxC", "uFxD",
            "uMosaic", "uBeatColor", "uBeatColorMode").forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(fx))
        }
        // Every uniform the after-card pass sets is declared.
        val r = src("EternoGpuPreview.kt")
        val body = r.substringAfter("private fun drawCoverScreenFx(").substringBefore("\n    }\n")
        Regex("\\(p, \"(u\\w+)\"").findAll(body).map { it.groupValues[1] }.toSet().forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(fx))
        }
    }
}
