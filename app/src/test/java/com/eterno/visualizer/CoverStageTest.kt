package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

@org.junit.Ignore("diagnostic") class CoverStageTest {
    private val removed = listOf("REBORN_CINEMA", "VOID_SINGULARITY", "LIQUID_CHROME",
        "CYBER_OVERDRIVE", "VHS_ANALOG_HELL")

    @Test
    fun removedTemplatesAreGoneFromEnumAndGallery() {
        val names = StudioPreset.values().map { it.name }
        removed.forEach { assertFalse(it, it in names) }
        assertEquals(StudioPreset.COVER_SPOTLIGHT, MainScreensLogic.gallery[0])
        assertEquals(StudioPreset.COVER_VITRINE, MainScreensLogic.gallery[1])
        assertTrue(StudioPreset.COVER_SPOTLIGHT in MainScreensLogic.featured)
        assertTrue(StudioPreset.COVER_VITRINE in MainScreensLogic.featured)
    }

    @Test
    fun coverPresetsApplyTheirSceneAndStyle() {
        val spot = StudioPreset.COVER_SPOTLIGHT.apply()
        val vit = StudioPreset.COVER_VITRINE.apply()
        assertEquals(StudioScene.COVER_STAGE, spot.scene)
        assertEquals(StudioScene.COVER_STAGE, vit.scene)
        assertEquals(CoverLayout.SPOTLIGHT, spot.cover.layout)
        assertEquals(CoverLayout.VITRINE, vit.cover.layout)
        listOf(spot, vit).forEach {
            assertTrue(it.gpuPreviewEnabled)
            assertEquals(CameraShakePreset.OFF, it.cameraPreset)
            assertFalse(it.centerTextEnabled)
            assertFalse(it.showTimecode)
            assertEquals(0f, it.vignetteStrength, 0f)
        }
    }

    @Test
    fun curatedCoverTemplateKeepsCreatorImageButHidesTitle() {
        val current = StudioPreset.COVER_SPOTLIGHT.apply()
            .copy(backgroundImageUri = "content://cover/1", centerText = "MINHA MUSICA")
        val next = StudioPreset.COVER_VITRINE.curatedFor(current)
        assertEquals("content://cover/1", next.backgroundImageUri)
        assertEquals("MINHA MUSICA", next.centerText)
        assertFalse(next.centerTextEnabled)
        assertEquals(StudioScene.COVER_STAGE, next.scene)
    }

    @Test
    fun projectJsonRoundTripKeepsEveryCoverControl() {
        val custom = CoverStageControls.vitrine().copy(
            beatTarget = CoverBeatTarget.BACKGROUND, motionTarget = CoverMotionTarget.COVER,
            bgBeatFx = false, coverBorder = .3f, coverBorderColor = "#FF8800",
            distortHeat = .4f, distortSwirl = .2f, bgZoom = 2.2f)
        val settings = StudioPreset.COVER_VITRINE.apply().copy(cover = custom,
            templateId = StudioPreset.COVER_VITRINE.name)
        val back = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(settings))
        assertEquals(StudioScene.COVER_STAGE, back.scene)
        assertEquals(StudioPreset.COVER_VITRINE.name, back.templateId)
        assertEquals(custom.sanitized(), back.cover)
    }

    @Test
    fun legacyProjectWithoutCoverObjectGetsDefaults() {
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(VisualizerSettings()))
            .apply { remove("cover") }.toString()
        assertEquals(CoverStageControls(), VisualizerProjectStore.deserialize(json).cover)
    }

    @Test
    fun projectOfARemovedTemplateKeepsItsScene() {
        val legacy = org.json.JSONObject(VisualizerProjectStore.serialize(
            VisualizerSettings(scene = StudioScene.GENERATIVE_WORLD,
                generativeWorld = GenerativeWorld.LIQUID_CHROME)))
            .put("templateId", "LIQUID_CHROME").toString()
        val back = VisualizerProjectStore.deserialize(legacy)
        assertEquals(StudioScene.GENERATIVE_WORLD, back.scene)
        assertEquals(GenerativeWorld.LIQUID_CHROME, back.generativeWorld)
        assertEquals("", back.templateId)
        assertEquals("Mundos Generativos (legado)", MainScreensLogic.sceneLabel(StudioScene.GENERATIVE_WORLD))
    }

    @Test
    fun sanitizeClampsAndRepairsBadValues() {
        val bad = CoverStageControls(coverSize = 9f, bgZoom = Float.NaN, bgBlur = -1f,
            beatAmount = 7f, coverBorderColor = "verde", fxEcho = Float.POSITIVE_INFINITY)
        val s = bad.sanitized()
        assertEquals(CoverStageControls.MAX_COVER, s.coverSize, 0f)
        assertEquals(CoverStageControls().bgZoom, s.bgZoom, 0f)
        assertEquals(0f, s.bgBlur, 0f)
        assertEquals(1.5f, s.beatAmount, 0f)
        assertEquals("#FFFFFF", s.coverBorderColor)
        assertEquals(0f, s.fxEcho, 0f)
        assertEquals(CoverStageControls.vitrine(), CoverStageControls.vitrine().sanitized())
        assertEquals(CoverStageControls.spotlight(), CoverStageControls.spotlight().sanitized())
    }

    @Test
    fun beatTargetGatesBackgroundAndCover() {
        val out = FloatArray(2)
        val base = CoverStageControls(beatAmount = 1f)
        CoverStageMath.beatResponse(base.copy(beatTarget = CoverBeatTarget.BOTH), 1f, 0f, out)
        assertEquals(1f, out[0], 1e-6f); assertEquals(1f, out[1], 1e-6f)
        CoverStageMath.beatResponse(base.copy(beatTarget = CoverBeatTarget.BACKGROUND), 1f, 0f, out)
        assertEquals(1f, out[0], 1e-6f); assertEquals(0f, out[1], 0f)
        CoverStageMath.beatResponse(base.copy(beatTarget = CoverBeatTarget.COVER), 1f, 0f, out)
        assertEquals(0f, out[0], 0f); assertEquals(1f, out[1], 1e-6f)
        CoverStageMath.beatResponse(base.copy(beatTarget = CoverBeatTarget.NONE), 1f, 1f, out)
        assertEquals(0f, out[0], 0f); assertEquals(0f, out[1], 0f)
        // Drive is bounded even with a full kick and full bass.
        CoverStageMath.beatResponse(base.copy(beatAmount = 1.5f), 1f, 1f, out)
        assertEquals(1.8f, out[0], 1e-5f)
    }

    @Test
    fun kickEnvelopeDecaysAndIsZeroWithoutKick() {
        assertEquals(0f, CoverStageMath.kickEnvelope(-1f, 1f), 0f)
        assertEquals(0f, CoverStageMath.kickEnvelope(Float.NaN, 1f), 0f)
        assertEquals(.8f, CoverStageMath.kickEnvelope(0f, .8f), 1e-6f)
        val a = CoverStageMath.kickEnvelope(50f, 1f)
        val b = CoverStageMath.kickEnvelope(300f, 1f)
        assertTrue(a in 0f..1f && b < a && b < .2f)
    }

    @Test
    fun driftIsBoundedDeterministicAndContinuous() {
        val a = FloatArray(3); val b = FloatArray(3); val prev = FloatArray(3)
        CoverStageMath.drift(0f, 1f, 1, prev)
        var t = 0f
        while (t < 600f) {
            CoverStageMath.drift(t, 1f, 1, a)
            CoverStageMath.drift(t, 1f, 1, b)
            for (i in 0..2) {
                assertTrue(a[i] in -1f..1f)
                assertEquals(a[i], b[i], 0f)
                // 1/60 s apart at full speed: never a visible jump.
                assertTrue(abs(a[i] - prev[i]) < .05f)
            }
            a.copyInto(prev)
            t += 1f / 60f
        }
    }

    @Test
    fun motionTargetsAreRespectedAndStayLight() {
        val bg = FloatArray(3); val cov = FloatArray(5)
        val off = CoverStageControls(motionTarget = CoverMotionTarget.OFF, coverTilt = .5f)
        CoverStageMath.backgroundMotion(off, 12f, bg)
        CoverStageMath.coverMotion(off, 12f, cov)
        assertTrue(bg.all { it == 0f })
        assertEquals(0f, cov[0], 0f); assertEquals(0f, cov[1], 0f); assertEquals(0f, cov[2], 0f)
        assertEquals(.15f, cov[3], 1e-6f) // the static 3D angle stays

        val full = CoverStageControls(motionTarget = CoverMotionTarget.BOTH, motionAmount = 1f,
            motionRotation = 1f, motionSpeed = 1f)
        var t = 0f
        while (t < 120f) {
            CoverStageMath.backgroundMotion(full, t, bg)
            CoverStageMath.coverMotion(full, t, cov)
            assertTrue(abs(bg[0]) <= .045f && abs(bg[1]) <= .030f && abs(bg[2]) <= .0437f)
            assertTrue(abs(cov[0]) <= .022f && abs(cov[1]) <= .018f && abs(cov[2]) <= .0524f)
            t += .37f
        }
        val bgOnly = full.copy(motionTarget = CoverMotionTarget.BACKGROUND)
        CoverStageMath.coverMotion(bgOnly, 5f, cov)
        assertEquals(0f, cov[0], 0f)
    }

    @Test
    fun squareFitsPortraitFrames() {
        val c = CoverStageControls(coverSize = 1f)
        assertEquals(1f, CoverStageMath.coverSide(c, 16f / 9f), 0f)
        val portrait = CoverStageMath.coverSide(c, 9f / 16f)
        assertTrue(portrait <= 9f / 16f * .8f + 1e-6f)
        assertEquals(0f, CoverStageMath.coverCenterY(c, 16f / 9f), 0f)
        assertTrue(CoverStageMath.coverCenterY(CoverStageControls.vitrine(), 16f / 9f) > 0f)
    }

    @Test
    fun coverArtSourceRules() {
        assertEquals(CoverArtSource.CUSTOM, CoverArtSource.pick("content://x", true))
        assertEquals(CoverArtSource.ALBUM, CoverArtSource.pick("", true))
        // 1.63.0: a cover restored from a complete backup lives in the app's
        // private backup_media folder as file:// and must be used. The safety
        // gate is StudioMediaFiles (private folders only), not this pick.
        assertEquals(CoverArtSource.CUSTOM, CoverArtSource.pick(
            "file:///data/data/com.eterno.visualizer.beta/files/backup_media/x/0001.png",
            false))
        assertEquals(CoverArtSource.PLACEHOLDER, CoverArtSource.pick("", false))
        assertEquals(1, CoverArtSource.sampleSize(1000, 1000))
        assertEquals(4, CoverArtSource.sampleSize(3000, 3000))
        assertEquals(9f, CoverArtSource.mipLevels(512, 512), 0f)
        assertEquals(10f, CoverArtSource.mipLevels(1024, 600), 0f)
        val crop = FloatArray(2)
        CoverArtSource.crop(1000, 500, crop)
        assertEquals(.5f, crop[0], 1e-6f); assertEquals(1f, crop[1], 1e-6f)
    }

    @Test
    fun shaderDeclaresEveryUniformTheRendererSets() {
        val fs = CoverStageShader.FRAGMENT
        listOf("uCover", "uBlur", "uSpec", "uAspect", "uCoverCrop", "uCoverLods", "uTime",
            "uKickBg", "uKickCover", "uKickAge", "uEchoGate", "uBgMotion", "uCoverMotion",
            "uTilt", "uCoverSize", "uCoverY", "uCoverRadius", "uCoverShadow", "uCoverBorder",
            "uBorderColor", "uCoverGlow", "uCoverPulse", "uBgZoom", "uBgBright", "uBgSat",
            "uBgVignette", "uFxZoom", "uFxFlash", "uFxShock", "uFxSplit", "uDWave",
            "uDLiquid", "uDSwirl", "uDHeat", "uDSpeed", "uDust", "uLeak", "uSheen", "uGrain",
            "uEcho", "uReflect", "uSpectrum", "uShow", "uSongTex", "uSongRect", "uSongAlpha",
            "uSongSheen", "uAuthorTex", "uAuthorRect", "uAuthorAlpha", "uAuthorSheen",
            "uProgress", "uSongReveal", "uSongLeft").forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(fs))
        }
        assertTrue(fs.startsWith("#version 300 es"))
        val blur = CoverStageShader.BLUR
        assertTrue(blur.startsWith("#version 300 es"))
        listOf("uCover", "uCoverCrop", "uCoverTexel", "uLod").forEach {
            assertTrue(it, Regex("uniform \\w+ $it;").containsMatchIn(blur))
        }
        // pow() with a negative base is undefined in GLSL ES (NaN on some Mali drivers).
        assertFalse(fs.contains("pow(")); assertFalse(blur.contains("pow("))
        // Grain is seeded in frame space, not pixel space: same look in preview and MP4.
        assertFalse(fs.contains("gl_FragCoord"))
    }

    @Test
    fun blurLodFollowsBlurAndFocusOnlyWithBackgroundFx() {
        val c = CoverStageControls(bgBlur = .5f, bgBeatFocus = 1f)
        assertEquals(.5f * 7.5f, CoverStageMath.blurLod(c, 0f, true, 9f), 1e-5f)
        assertTrue(CoverStageMath.blurLod(c, 1f, true, 9f) < CoverStageMath.blurLod(c, 0f, true, 9f))
        assertEquals(CoverStageMath.blurLod(c, 0f, true, 9f), CoverStageMath.blurLod(c, 1f, false, 9f), 0f)
        assertEquals(0f, CoverStageMath.blurLod(c.copy(bgBlur = 0f), 0f, true, 9f), 0f)
        assertEquals(0f, CoverStageMath.blurLod(c, 0f, true, 0f), 0f)
        assertEquals(1024, CoverStageMath.blurTargetSide(c.copy(bgBlur = .1f)))
        assertEquals(512, CoverStageMath.blurTargetSide(c))
    }

    @Test
    fun coverTemplateDoesNotInheritAFelineBackgroundPhoto() {
        val feline = StudioPreset.FELINE.apply().copy(backgroundImageUri = "content://photo/9")
        assertEquals("", StudioPreset.COVER_SPOTLIGHT.curatedFor(feline).backgroundImageUri)
    }

    @Test
    fun textAndIntroDefaultsMatchTheRequest() {
        listOf(CoverStageControls.spotlight(), CoverStageControls.vitrine()).forEach {
            assertTrue(it.songTextEnabled)
            assertTrue(it.authorEnabled)
            assertEquals("Saulo Xongs", it.authorText)
            assertTrue(it.introOutro)
            assertFalse(it.progressBar) // available, off by default
        }
    }

    @Test
    fun introOutroFadesInAndOutAndSkipsUnknownDuration() {
        val c = CoverStageControls(introSeconds = 2f, outroSeconds = 3f)
        assertEquals(0f, CoverStageMath.show(c, 0f, 200f), 0f)
        assertTrue(CoverStageMath.show(c, 1f, 200f) in .1f..0.9f)
        assertEquals(1f, CoverStageMath.show(c, 2f, 200f), 0f)
        assertEquals(1f, CoverStageMath.show(c, 100f, 200f), 0f)
        assertTrue(CoverStageMath.show(c, 198.5f, 200f) < 1f)
        assertEquals(0f, CoverStageMath.show(c, 200f, 200f), 0f)
        // Unknown duration: no outro, never stuck black.
        assertEquals(1f, CoverStageMath.show(c, 100f, 0f), 0f)
        assertEquals(1f, CoverStageMath.show(c.copy(introOutro = false), 0f, 200f), 0f)
        // Continuous: no visible jump between frames.
        var t = 0f; var prev = CoverStageMath.show(c, 0f, 200f)
        while (t < 200f) {
            val v = CoverStageMath.show(c, t, 200f)
            assertTrue(abs(v - prev) < .03f); prev = v; t += 1f / 60f
        }
    }

    @Test
    fun textAlphaEffects() {
        val c = CoverStageControls(introSeconds = 2f)
        assertEquals(.8f, CoverStageMath.textAlpha(CoverTextFx.NONE, .8f, c, 50f, 0f, 1f), 1e-6f)
        assertEquals(0f, CoverStageMath.textAlpha(CoverTextFx.NONE, .8f, c, 50f, 0f, 0f), 0f)
        assertEquals(0f, CoverStageMath.textAlpha(CoverTextFx.FADE_IN, 1f, c, .5f, 0f, 1f), 0f)
        assertEquals(1f, CoverStageMath.textAlpha(CoverTextFx.FADE_IN, 1f, c, 10f, 0f, 1f), 0f)
        val beatLow = CoverStageMath.textAlpha(CoverTextFx.BEAT, 1f, c, 10f, 0f, 1f)
        val beatHigh = CoverStageMath.textAlpha(CoverTextFx.BEAT, 1f, c, 10f, 1f, 1f)
        assertTrue(beatHigh > beatLow)
        var t = 0f
        while (t < 30f) {
            assertTrue(CoverStageMath.textAlpha(CoverTextFx.BREATHE, 1f, c, t, 0f, 1f) in .6f..1f)
            t += .25f
        }
    }

    @Test
    fun textRectSitsInsideTheChosenCorner() {
        val r = FloatArray(4)
        val aspect = 16f / 9f
        CoverStageMath.textRect(CoverCorner.BOTTOM_LEFT, .12f, .5f, 4f, aspect, r)
        assertTrue(r[0] > -aspect / 2 && r[1] > -.5f && r[2] < 0f && r[3] < 0f)
        assertEquals(.12f, r[3] - r[1], 1e-5f)
        CoverStageMath.textRect(CoverCorner.TOP_RIGHT, .05f, .5f, 4f, aspect, r)
        assertTrue(r[2] < aspect / 2 && r[3] < .5f && r[0] > 0f && r[1] > 0f)
        // A very long text shrinks to the frame width instead of leaving it.
        CoverStageMath.textRect(CoverCorner.BOTTOM_LEFT, .2f, 0f, 40f, aspect, r)
        assertTrue(r[2] <= aspect / 2 + 1e-5f)
    }

    @Test
    fun newCoverFieldsRoundTripAndAuthorIsSanitized() {
        val custom = CoverStageControls.spotlight().copy(songCorner = CoverCorner.TOP_LEFT,
            songFx = CoverTextFx.SHEEN, authorText = "Outro Nome", authorCorner = CoverCorner.BOTTOM_RIGHT,
            authorFx = CoverTextFx.BEAT, introSeconds = 4f, outroSeconds = 6f, progressBar = true,
            songTextEnabled = false, songTiming = CoverTextTiming.REPEAT, songShowSeconds = 12f,
            songRepeatSeconds = 120f, songAtSeconds = 75f)
        val back = CoverStageJson.read(CoverStageJson.write(custom))
        assertEquals(custom.sanitized(), back)
        val long = CoverStageControls(authorText = "a\nb" + "x".repeat(100)).sanitized()
        assertFalse(long.authorText.contains('\n'))
        assertTrue(long.authorText.length <= CoverStageControls.MAX_AUTHOR)
    }

    @Test
    fun songNameRevealsAtStartAndEndByDefault() {
        val c = CoverStageControls.spotlight()
        assertEquals(CoverTextFx.REVEAL, c.songFx)
        assertEquals(CoverTextTiming.START_END, c.songTiming)
        assertEquals(8f, c.songShowSeconds, 0f)
        val dur = 240f
        // Hidden under the intro, then shown, then gone in the middle of the song.
        assertEquals(0f, CoverStageMath.songVisibility(c, 0f, dur), 1e-4f)
        assertEquals(1f, CoverStageMath.songVisibility(c, 5f, dur), 1e-4f)
        assertEquals(0f, CoverStageMath.songVisibility(c, 120f, dur), 1e-4f)
        // Back before the outro: last appearance ends at dur - outro - .5.
        val lastEnd = dur - c.outroSeconds - .5f
        assertEquals(1f, CoverStageMath.songVisibility(c, lastEnd - 4f, dur), 1e-4f)
        assertEquals(0f, CoverStageMath.songVisibility(c, lastEnd + .1f, dur), 1e-4f)
    }

    @Test
    fun songTimingModes() {
        val base = CoverStageControls.spotlight().copy(songShowSeconds = 6f)
        fun vis(t: CoverTextTiming, time: Float, dur: Float = 300f, c: CoverStageControls = base) =
            CoverStageMath.songVisibility(c.copy(songTiming = t), time, dur)
        assertEquals(1f, vis(CoverTextTiming.ALWAYS, 150f), 1e-4f)
        assertEquals(1f, vis(CoverTextTiming.START, 4f), 1e-4f)
        assertEquals(0f, vis(CoverTextTiming.START, 290f), 1e-4f)
        assertEquals(0f, vis(CoverTextTiming.END, 4f), 1e-4f)
        assertEquals(1f, vis(CoverTextTiming.END, 300f - base.outroSeconds - 3f), 1e-4f)
        // Unknown duration: END never shows, START_END keeps only the start.
        assertEquals(0f, vis(CoverTextTiming.END, 50f, dur = 0f), 1e-4f)
        assertEquals(1f, vis(CoverTextTiming.START_END, 4f, dur = 0f), 1e-4f)
        val at = base.copy(songAtSeconds = 60f)
        assertEquals(0f, vis(CoverTextTiming.AT_TIME, 59f, c = at), 1e-4f)
        assertEquals(1f, vis(CoverTextTiming.AT_TIME, 63f, c = at), 1e-4f)
        assertEquals(0f, vis(CoverTextTiming.AT_TIME, 67f, c = at), 1e-4f)
        val rep = base.copy(songRepeatSeconds = 60f)
        val first = base.introSeconds * .6f
        assertEquals(1f, vis(CoverTextTiming.REPEAT, first + 3f, c = rep), 1e-4f)
        assertEquals(0f, vis(CoverTextTiming.REPEAT, first + 30f, c = rep), 1e-4f)
        assertEquals(1f, vis(CoverTextTiming.REPEAT, first + 63f, c = rep), 1e-4f)
        // A repeat that would run into the outro is skipped.
        assertEquals(0f, vis(CoverTextTiming.REPEAT, first + 243f, dur = 248f, c = rep), 1e-4f)
    }

    @Test
    fun songVisibilityIsContinuous() {
        CoverTextTiming.values().forEach { timing ->
            val c = CoverStageControls.spotlight().copy(songTiming = timing, songRepeatSeconds = 30f)
            var prev = CoverStageMath.songVisibility(c, 0f, 200f)
            var t = 0f
            while (t < 200f) {
                t += 1f / 60f
                val v = CoverStageMath.songVisibility(c, t, 200f)
                assertTrue("$timing at $t", kotlin.math.abs(v - prev) < .05f)
                assertTrue(v in 0f..1f)
                prev = v
            }
        }
    }

    @Test
    fun oldProjectsKeepTheirLook() {
        // A cover object saved before the text keys existed.
        val old = org.json.JSONObject().put("layout", CoverLayout.values().first().name)
        val c = CoverStageJson.read(old)
        assertFalse(c.songTextEnabled)
        assertFalse(c.authorEnabled)
        assertFalse(c.introOutro)
    }
}
