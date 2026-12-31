package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Efeitos 2.0 (1.18.0): background, cover and front effects, also in the Shorts. */
@org.junit.Ignore("diagnostic") class CoverExtrasTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    private val all = CoverStageControls().copy(fxGrid = .7f, fxFloaters = .5f, fxFloaterSize = .2f,
        fxAurora = .4f, fxOutline = .9f, fxOutlineWave = .8f, fxRays = .3f, fxBokeh = .6f,
        extrasColor = CoverFxColor.CUSTOM, extrasColorHex = "#123456", extrasSpeed = .9f, extrasReact = .1f)

    @Test fun offByDefaultAndOldProjectsHaveNone() {
        val d = CoverStageControls()
        assertFalse(CoverExtras.backgroundOn(d) || CoverExtras.frontOn(d) || d.fxOutline > 0f)
        val keys = listOf("fxGrid", "fxFloaters", "fxFloaterSize", "fxAurora", "fxOutline", "fxOutlineWave",
            "fxRays", "fxBokeh", "extrasColor", "extrasColorHex", "extrasSpeed", "extrasReact")
        val old = CoverStageJson.write(all).apply { keys.forEach { remove(it) } }
        val read = CoverStageJson.read(old)
        assertEquals(0f, read.fxGrid); assertEquals(0f, read.fxOutline); assertEquals(0f, read.fxBokeh)
        assertEquals(CoverFxColor.COVER, read.extrasColor)
    }

    @Test fun survivesSaveAndOpenAndIsSanitized() {
        assertEquals(all.sanitized(), CoverStageJson.read(CoverStageJson.write(all)))
        val bad = all.copy(fxGrid = 7f, fxRays = -1f, extrasSpeed = Float.NaN, extrasColorHex = "zz")
            .sanitized()
        assertEquals(1f, bad.fxGrid); assertEquals(0f, bad.fxRays)
        assertEquals(.40f, bad.extrasSpeed); assertEquals("#8FB8FF", bad.extrasColorHex)
    }

    @Test fun drivesArePureFunctionsOfMediaTimeAndTheAnalysis() {
        val c = all.sanitized()
        assertEquals(CoverExtras.time(c, 12.5f), CoverExtras.time(c, 12.5f))
        assertTrue(CoverExtras.time(c, 20f) > CoverExtras.time(c, 10f))
        assertEquals(0f, CoverExtras.time(c, -3f))
        // Faster slider, faster clock.
        assertTrue(CoverExtras.time(c.copy(extrasSpeed = 1f), 10f) > CoverExtras.time(c.copy(extrasSpeed = 0f), 10f))
        // Reaction 0 means still; the drives stay in range.
        assertEquals(0f, CoverExtras.kick(c.copy(extrasReact = 0f), 1.4f))
        assertTrue(CoverExtras.kick(c.copy(extrasReact = 1f), 9f) <= 1.4f)
        assertTrue(CoverExtras.bass(c, 3f) in 0f..1f)
    }

    @Test fun shortsBlackBackdropRunsTheStageOnlyWhenSomethingShows() {
        // The Shorts templates as shipped keep the plain black clear (no extra cost).
        assertFalse(CoverExtras.stageOnBlack(CoverStageControls.shortPreview()))
        assertFalse(CoverExtras.stageOnBlack(CoverStageControls.shortCapsule()))
        assertTrue(CoverExtras.stageOnBlack(CoverStageControls.shortPreview().copy(fxGrid = .5f)))
        assertTrue(CoverExtras.stageOnBlack(CoverStageControls.shortPreview().copy(fxDust = .5f)))
        assertTrue(CoverExtras.stageOnBlack(CoverStageControls.shortPreview().copy(logoEnabled = true)))
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("if (onBlack && c.bgMode == CoverBgMode.PHOTO && !CoverExtras.stageOnBlack(c))"))
        // Kick particles are no longer hidden behind a Shorts card.
        assertFalse(r.contains("if (!(player && c.playerBackdrop) &&"))
    }

    @Test fun shadersAndRendererAgree() {
        val stage = CoverStageShader.FRAGMENT
        listOf("uBlackBg", "uBgFx", "uExtra", "uExtraDrive", "uOutline").forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(stage))
        }
        // Over black (or under media that covers it) the blurred cover is not even read.
        assertTrue(stage.contains("if (uBlackBg < 0.5 && uMediaA.x < 0.999) {"))
        val card = CoverPlayerShader.FRAGMENT
        listOf("uOutline", "uExtra", "uExtraDrive").forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(card))
        }
        // The outline goes round the cover of all three Shorts players.
        assertEquals(3, Regex("o = coverOutline\\(o, ").findAll(card).count())
        val front = CoverFrontShader.FRAGMENT
        assertTrue(front.startsWith("#version 300 es"))
        listOf("uCover", "uCoverLods", "uAspect", "uExtra", "uExtraDrive", "uFront", "uShow").forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(front))
        }
        for (fs in listOf(stage, card, front)) {
            // pow() with a negative base is undefined in GLSL ES; no wall clock either.
            assertFalse(fs.contains("pow(")); assertFalse(fs.contains("gl_FragCoord"))
        }
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("uniform2f(p, \"uFront\", c.fxRays, c.fxBokeh)"))
        // The front light comes after the Shorts card, over everything.
        assertTrue(r.indexOf("drawCoverFront(c, previousFbo[0], viewport, show)") >
            r.indexOf("if (player) drawCoverPlayer("))
        assertTrue(r.contains("coverExtraDrive[0] = CoverExtras.time(c, mediaSec)"))
    }

    @Test fun looksSwitchTheNewEffectsLikeTheOldOnes() {
        // A look is a full effect set: it does not keep stray new effects on.
        val looked = CoverLooks.apply(CoverLook.values().first(), all)
        assertEquals(CoverStageControls().fxGrid, looked.fxGrid)
    }
}
