package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

/**
 * Feline Reborn (item 636): a new scene on the Feline pipeline. The approved
 * Feline template must stay exactly where it was, with its own shaders.
 */
class FelineRebornTest {
    @Test fun reviveKeepsCreatorIdentityAndDoesNotTouchFeline() {
        val current = VisualizerSettings(centerText = "SAULO SONGS",
            centerLogoUri = "content://logo/ss", profileNameImageUri = "content://logo/name",
            backgroundImageUri = "content://bg/skulls")
        val visual = StudioPreset.FELINE_REBORN.curatedFor(current)
        assertEquals(StudioScene.FELINE_REBORN, visual.scene)
        assertEquals("", visual.templateId)
        assertEquals("SAULO SONGS", visual.centerText)
        assertEquals("content://logo/ss", visual.centerLogoUri)
        assertEquals("content://logo/name", visual.profileNameImageUri)
        assertEquals("content://bg/skulls", visual.backgroundImageUri)
        assertTrue(visual.centerTextEnabled)
        // Same rule as Feline: the shader owns the visuals, no stacked warps.
        assertTrue(visual.composition.effects.isEmpty())
        assertTrue(visual.composition.elements.isEmpty())
    }

    @Test fun originalFelineRemainsItsOwnTemplate() {
        assertEquals(StudioScene.FELINE, StudioPreset.FELINE.apply().scene)
        assertEquals(StudioScene.FELINE, StudioPreset.FELINE.curatedFor(VisualizerSettings()).scene)
        assertTrue(FelineAveeShader.MASK.contains("uEarMode"))
    }

    @Test fun logoAndNameAreSeparateSwitchesThatSurviveTheProject() {
        // Defaults keep every existing project unchanged: both identity parts on.
        val defaults = VisualizerSettings()
        assertTrue(defaults.centerLogoEnabled)
        assertTrue(defaults.centerNameTextEnabled)

        val onlyLogo = defaults.copy(centerNameTextEnabled = false)
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(onlyLogo))
        assertFalse(restored.centerNameTextEnabled)
        assertTrue(restored.centerLogoEnabled)
        assertTrue(restored.centerTextEnabled)

        val onlyText = defaults.copy(centerLogoEnabled = false)
        val restoredText = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(onlyText))
        assertFalse(restoredText.centerLogoEnabled)
        assertTrue(restoredText.centerNameTextEnabled)
    }

    @Test fun projectRoundTripKeepsTheNewScene() {
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(StudioPreset.FELINE_REBORN.apply()))
        assertEquals(StudioScene.FELINE_REBORN, restored.scene)
        assertEquals(StudioPreset.FELINE_REBORN.apply().radius, restored.radius, 1e-6f)
    }

    @Test fun everyRebornPassDeclaresTheUniformsTheRendererSets() {
        val mask = FelineRebornShader.MASK
        listOf("uLowHist", "uHasLow", "uBands", "uAspect", "uOffset", "uScale", "uEarLevel",
            "uBeat", "uKick", "uKickAge", "uIntensity", "uMediaSec", "uThickness", "uEarMode",
            "uEarA", "uEarB").forEach { name ->
            assertTrue("MASK:$name",
                Regex("uniform \\w+ $name(\\[\\d+\\])?;").containsMatchIn(mask))
        }
        val compose = FelineRebornShader.COMPOSE
        listOf("uMask", "uGlow", "uGlowWide", "uBg", "uAtmos", "uLogoA", "uLogoB", "uHasAtmos",
            "uHasBg", "uHasLogoA", "uHasLogoB", "uLogoBIsText", "uBgMirror", "uAspect", "uOffset",
            "uMaskPixel", "uScale", "uTime", "uMediaSec", "uLogoPeriod", "uBeat", "uIntensity",
            "uKick", "uKickAge", "uRainLevel", "uRainPhase", "uWindPhase", "uSmokeLevel",
            "uLogoScale", "uLogoScaleB", "uImpact", "uMotion", "uLayerOpacity", "uSpectrumOpacity",
            "uThickness", "uColor0", "uColor1", "uColor2", "uFlash").forEach { name ->
            assertTrue("COMPOSE:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(compose))
        }
        assertTrue(mask.startsWith("#version 300 es"))
        assertTrue(compose.startsWith("#version 300 es"))
    }

    @Test fun rebornKeepsTheSoftCeilingAndSharesFelinesBeatPost() {
        listOf(FelineRebornShader.MASK).forEach {
            assertTrue(it.contains("float capTop("))
            assertTrue(it.contains("top = capTop("))
        }
        // One beat post for both scenes: no duplicated camera/impact logic.
        assertTrue(FelineAveeShader.POST.contains("uImpactFrame"))
        assertTrue(FelineAveeShader.POST.contains("uSplit"))
    }

    @Test fun rodadaADeclaresShapePeakAndDropControls() {
        val mask = FelineRebornShader.MASK
        listOf("uShape", "uPeak", "uDrop").forEach { name ->
            assertTrue("MASK:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(mask))
        }
        // The collapse and the held peak are real geometry, not dead uniforms.
        assertTrue(mask.contains("float dropPull"))
        assertTrue(mask.contains("float dotMask"))
        assertTrue(FelineRebornShader.DROP_RESPONSE.attackMs > 0f)
        assertTrue(FelineRebornShader.DROP_RESPONSE.releaseMs > 0f)
        assertEquals(listOf("BARS", "WAVE", "DOTS"), RebornShape.values().map { it.name })
    }

    @Test fun rodadaADefaultsKeepTheApprovedRebornAndSurviveTheProject() {
        val defaults = VisualizerSettings()
        assertEquals(RebornShape.BARS, defaults.rebornShape)
        assertTrue(defaults.rebornPeakHold)
        assertTrue(defaults.rebornDropCollapse)

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(
            defaults.copy(rebornShape = RebornShape.DOTS, rebornPeakHold = false,
                rebornDropCollapse = false)))
        assertEquals(RebornShape.DOTS, restored.rebornShape)
        assertFalse(restored.rebornPeakHold)
        assertFalse(restored.rebornDropCollapse)

        // Projects saved before Rodada A open exactly like the approved Reborn.
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(
            defaults.copy(rebornShape = RebornShape.WAVE)))
        json.remove("rebornShape")
        json.remove("rebornPeakHold")
        json.remove("rebornDropCollapse")
        val old = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(RebornShape.BARS, old.rebornShape)
        assertTrue(old.rebornPeakHold)
        assertTrue(old.rebornDropCollapse)
    }

    @Test fun rodadaBDeclaresBackgroundFloorAndDolly() {
        // The Reborn gained its own atmosphere pass with selectable scenery.
        val atmos = FelineRebornShader.ATMOS
        assertTrue(atmos.startsWith("#version 300 es"))
        listOf("uBgMode", "uBeat", "uBg", "uHasBg", "uBgMirror", "uAspect", "uTime", "uMotion")
            .forEach { name ->
                assertTrue("ATMOS:$name", Regex("uniform \\w+ $name;").containsMatchIn(atmos))
            }
        assertTrue(atmos.contains("Parallax starfield"))
        assertTrue(atmos.contains("Perspective floor grid"))
        // The reflection is geometry in COMPOSE, not a dead uniform.
        assertTrue(FelineRebornShader.COMPOSE.contains("uniform float uFloor;"))
        assertTrue(FelineRebornShader.COMPOSE.contains("Floor reflection"))
        assertEquals(listOf("ATMOS", "GRID", "STARS"),
            RebornBackground.values().map { it.name })
    }

    @Test fun rodadaBDefaultsAndProjectRoundTrip() {
        val defaults = VisualizerSettings()
        assertEquals(RebornBackground.ATMOS, defaults.rebornBackground)
        assertFalse(defaults.rebornFloorReflection)
        assertEquals(0f, defaults.rebornDolly, 0f)

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(
            defaults.copy(rebornBackground = RebornBackground.GRID,
                rebornFloorReflection = true, rebornDolly = .65f)))
        assertEquals(RebornBackground.GRID, restored.rebornBackground)
        assertTrue(restored.rebornFloorReflection)
        assertEquals(.65f, restored.rebornDolly, 1e-4f)

        // Out-of-range values are clamped on load.
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(
            defaults.copy(rebornDolly = .4f)))
        json.put("rebornDolly", 3.0)
        assertEquals(1f, VisualizerProjectStore.deserialize(json.toString()).rebornDolly, 1e-4f)

        // Older projects have no Rodada B keys: they open as the approved look.
        val old = org.json.JSONObject(VisualizerProjectStore.serialize(
            defaults.copy(rebornBackground = RebornBackground.STARS)))
        old.remove("rebornBackground")
        old.remove("rebornFloorReflection")
        old.remove("rebornDolly")
        val loaded = VisualizerProjectStore.deserialize(old.toString())
        assertEquals(RebornBackground.ATMOS, loaded.rebornBackground)
        assertFalse(loaded.rebornFloorReflection)
        assertEquals(0f, loaded.rebornDolly, 0f)
    }

    @Test fun rodadaDDeclaresTheEffectsPass() {
        val fx = FelineRebornShader.FX
        assertTrue(fx.startsWith("#version 300 es"))
        listOf("uSrc", "uAspect", "uTime", "uMediaSec", "uBeat", "uKick",
            "uDistort", "uGlitch", "uEmbers", "uEmberColor").forEach { name ->
            assertTrue("FX:$name", Regex("uniform \\w+ $name;").containsMatchIn(fx))
        }
        // The pass copies the composed frame forward, so all-zero amounts are a no-op.
        assertTrue(fx.contains("texture(uSrc"))
        assertTrue(fx.contains("Glass"))
        assertTrue(fx.contains("Embers"))
    }

    @Test fun rodadaDEffectsAreOffByDefaultAndClamped() {
        val defaults = VisualizerSettings()
        assertEquals(0f, defaults.rebornDistortion, 0f)
        assertEquals(0f, defaults.rebornGlitch, 0f)
        assertEquals(0f, defaults.rebornEmbers, 0f)

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(
            defaults.copy(rebornDistortion = .3f, rebornGlitch = .6f, rebornEmbers = .9f)))
        assertEquals(.3f, restored.rebornDistortion, 1e-4f)
        assertEquals(.6f, restored.rebornGlitch, 1e-4f)
        assertEquals(.9f, restored.rebornEmbers, 1e-4f)

        val json = org.json.JSONObject(VisualizerProjectStore.serialize(defaults))
        json.put("rebornGlitch", -4.0)
        json.put("rebornEmbers", 7.0)
        val clamped = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(0f, clamped.rebornGlitch, 1e-4f)
        assertEquals(1f, clamped.rebornEmbers, 1e-4f)
    }

    @Test fun rodadaCDeclaresTheLivingPalette() {
        val compose = FelineRebornShader.COMPOSE
        listOf("uAccentColor", "uAccent", "uHue").forEach { name ->
            assertTrue("COMPOSE:$name",
                Regex("uniform \\w+ $name;").containsMatchIn(compose))
        }
        // The accent and the drift are real shading, not dead uniforms.
        assertTrue(compose.contains("vec3 hueRotate("))
        assertTrue(compose.contains("barCol = mix(barCol, accent"))
        assertTrue(compose.contains("shockCol = mix(shockCol, uAccentColor"))
        assertEquals(listOf("MAGENTA", "GOLD", "CYAN", "BLOOD", "SILVER"),
            RebornAccent.values().map { it.name })
    }

    @Test fun rodadaCDefaultsKeepTheApprovedPaletteAndSurviveTheProject() {
        val defaults = VisualizerSettings()
        assertEquals(RebornAccent.MAGENTA, defaults.rebornAccent)
        assertEquals(0f, defaults.rebornAccentMix, 0f)
        assertEquals(0f, defaults.rebornHueDrift, 0f)

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(
            defaults.copy(rebornAccent = RebornAccent.CYAN, rebornAccentMix = .4f,
                rebornHueDrift = .7f)))
        assertEquals(RebornAccent.CYAN, restored.rebornAccent)
        assertEquals(.4f, restored.rebornAccentMix, 1e-4f)
        assertEquals(.7f, restored.rebornHueDrift, 1e-4f)

        val json = org.json.JSONObject(VisualizerProjectStore.serialize(defaults))
        json.put("rebornAccentMix", 5.0)
        json.put("rebornHueDrift", -2.0)
        val clamped = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(1f, clamped.rebornAccentMix, 1e-4f)
        assertEquals(0f, clamped.rebornHueDrift, 1e-4f)

        // Older projects have no Rodada C keys: the approved palette is untouched.
        val old = org.json.JSONObject(VisualizerProjectStore.serialize(
            defaults.copy(rebornAccent = RebornAccent.GOLD, rebornAccentMix = .8f)))
        old.remove("rebornAccent")
        old.remove("rebornAccentMix")
        old.remove("rebornHueDrift")
        val loaded = VisualizerProjectStore.deserialize(old.toString())
        assertEquals(RebornAccent.MAGENTA, loaded.rebornAccent)
        assertEquals(0f, loaded.rebornAccentMix, 0f)
        assertEquals(0f, loaded.rebornHueDrift, 0f)
    }

    @Test fun musicProfileReadsTheAnalyzedTimeline() {
        val timeline = BeatSyncTimeline(
            timesUs = longArrayOf(0, 1_000_000, 2_000_000),
            bass = floatArrayOf(.2f, .4f, .6f),
            kickTimesUs = longArrayOf(0, 500_000, 1_000_000, 1_500_000),
            kickStrengths = floatArrayOf(.5f, .6f, .7f, .8f),
            sampleRate = 48_000,
            durationUs = 2_000_000L,
            rhythm = BeatSyncRhythm(dropTimesUs = longArrayOf(1_000_000), bpm = 128f),
            intensity = floatArrayOf(.3f, .6f, .9f)
        )
        val profile = MusicProfile.from(timeline)
        assertEquals(128f, profile.bpm, 1e-4f)
        assertEquals(.6f, profile.intensity, 1e-4f)
        assertEquals(.4f, profile.bass, 1e-4f)
        assertEquals(2f, profile.kicksPerSecond, 1e-4f)
        assertEquals(1, profile.drops)
        assertEquals(2f, profile.durationSec, 1e-4f)
    }

    @Test fun autoPresetChoosesTheTemplateFromTheTrack() {
        fun profile(bpm: Float, intensity: Float, bass: Float, kicks: Float, drops: Int) =
            MusicProfile(bpm, intensity, bass, kicks, drops, 180f)
        assertEquals(StudioPreset.AURA,
            AutoPreset.choose(profile(92f, .22f, .30f, .8f, 0)).preset)
        assertEquals(StudioPreset.PHONK_PULSE,
            AutoPreset.choose(profile(140f, .62f, .68f, 2.2f, 1)).preset)
        assertEquals(StudioPreset.FELINE_REBORN,
            AutoPreset.choose(profile(128f, .55f, .40f, 2.4f, 0)).preset)
        assertEquals(StudioPreset.FELINE,
            AutoPreset.choose(profile(122f, .45f, .40f, 1.2f, 0)).preset)
    }

    @Test fun autoPresetKeepsTheSwitchAndTheCreatorsIdentity() {
        val current = VisualizerSettings(autoPresetOnImport = true,
            centerText = "SAULO SONGS", centerLogoUri = "content://logo/ss")
        val choice = AutoPreset.choose(MusicProfile(128f, .55f, .40f, 2.4f, 0, 180f))
        val applied = AutoPreset.apply(current, choice)
        assertTrue(applied.autoPresetOnImport)
        assertEquals(StudioScene.FELINE_REBORN, applied.scene)
        assertEquals("SAULO SONGS", applied.centerText)
        assertEquals("content://logo/ss", applied.centerLogoUri)
        assertEquals(RebornAccent.MAGENTA, applied.rebornAccent)
        assertEquals(.35f, applied.rebornAccentMix, 1e-4f)
        // Applying a template by hand keeps the switch too.
        assertTrue(StudioPreset.AURA.curatedFor(current).autoPresetOnImport)
    }

    @Test fun sequenceCutsOnMediaTimeAndStartsWithTheCreatorsLook() {
        val base = RebornLook(RebornShape.DOTS, RebornBackground.STARS, RebornAccent.SILVER)
        assertEquals(base, RebornSequence.lookAt(0f, 8f, base))
        assertEquals(base, RebornSequence.lookAt(7.9f, 8f, base))
        assertEquals(1, RebornSequence.blockAt(8.1f, 8f))
        // Same input, same shot: preview and MP4 stay identical.
        assertEquals(RebornSequence.lookAt(37.4f, 8f, base), RebornSequence.lookAt(37.4f, 8f, base))
        // The shot list actually moves away from the creator's look.
        assertTrue((1..8).any { RebornSequence.lookAt(it * 8.5f, 8f, base) != base })
        // The period is clamped to a sane edit length.
        assertEquals(1, RebornSequence.blockAt(4.1f, .1f))
        assertEquals(0, RebornSequence.blockAt(-3f, 8f))
    }

    @Test fun rodadaCDefaultsAndProjectRoundTripForSequencing() {
        val defaults = VisualizerSettings()
        assertFalse(defaults.rebornSequence)
        assertEquals(8f, defaults.rebornSequenceSeconds, 0f)
        assertFalse(defaults.autoPresetOnImport)

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(
            defaults.copy(rebornSequence = true, rebornSequenceSeconds = 12f,
                autoPresetOnImport = true)))
        assertTrue(restored.rebornSequence)
        assertEquals(12f, restored.rebornSequenceSeconds, 1e-4f)
        assertTrue(restored.autoPresetOnImport)

        val json = org.json.JSONObject(VisualizerProjectStore.serialize(defaults))
        json.put("rebornSequenceSeconds", 90.0)
        assertEquals(24f, VisualizerProjectStore.deserialize(json.toString())
            .rebornSequenceSeconds, 1e-4f)
        json.put("rebornSequenceSeconds", .5)
        assertEquals(3f, VisualizerProjectStore.deserialize(json.toString())
            .rebornSequenceSeconds, 1e-4f)

        // Older projects open with both features off.
        val old = org.json.JSONObject(VisualizerProjectStore.serialize(
            defaults.copy(rebornSequence = true, autoPresetOnImport = true)))
        old.remove("rebornSequence")
        old.remove("rebornSequenceSeconds")
        old.remove("autoPresetOnImport")
        val loaded = VisualizerProjectStore.deserialize(old.toString())
        assertFalse(loaded.rebornSequence)
        assertEquals(8f, loaded.rebornSequenceSeconds, 0f)
        assertFalse(loaded.autoPresetOnImport)
    }

    @Test fun novaStyleLayerIsOffByDefaultAndStaysInRange() {
        val defaults = VisualizerSettings()
        assertEquals(0f, defaults.rebornMirror, 0f)
        assertEquals(0f, defaults.rebornSweep, 0f)
        assertEquals(0f, defaults.rebornScan, 0f)
        // 0.9.22.0: each effect lives on its own layer in COMPOSE (background / logos), not in
        // the full-frame FX pass, so the spectrum is never mirrored, scanned or swept.
        listOf("uMirror", "uSweep", "uScan", "uSweepColor").forEach { name ->
            assertTrue("COMPOSE sem $name", Regex("uniform \\w+ $name;").containsMatchIn(FelineRebornShader.COMPOSE))
            assertTrue("FX ainda tem $name", !FelineRebornShader.FX.contains(name))
        }

        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(
            defaults.copy(rebornMirror = .5f, rebornSweep = .25f, rebornScan = .8f)))
        assertEquals(.5f, restored.rebornMirror, 1e-4f)
        assertEquals(.25f, restored.rebornSweep, 1e-4f)
        assertEquals(.8f, restored.rebornScan, 1e-4f)

        val json = org.json.JSONObject(VisualizerProjectStore.serialize(defaults))
        json.put("rebornMirror", 4.0)
        json.put("rebornSweep", -2.0)
        json.put("rebornScan", 9.0)
        val clamped = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(1f, clamped.rebornMirror, 1e-4f)
        assertEquals(0f, clamped.rebornSweep, 1e-4f)
        assertEquals(1f, clamped.rebornScan, 1e-4f)

        // Older projects have no keys: the approved frame is untouched.
        val old = org.json.JSONObject(VisualizerProjectStore.serialize(
            defaults.copy(rebornMirror = .7f, rebornSweep = .7f, rebornScan = .7f)))
        old.remove("rebornMirror")
        old.remove("rebornSweep")
        old.remove("rebornScan")
        val loaded = VisualizerProjectStore.deserialize(old.toString())
        assertEquals(0f, loaded.rebornMirror, 0f)
        assertEquals(0f, loaded.rebornSweep, 0f)
        assertEquals(0f, loaded.rebornScan, 0f)
    }

    @Test fun costMeterTimesTheFxLayerOnItsOwnLine() {
        val passes = EffectCostMeter.PASSES.toList()
        assertEquals(listOf("Bars", "Brilho", "Fundo", "Composição", "FX (Reborn)", "Pós/câmera"),
            passes)
        // The renderer closes the passes in this order (indices 0..5).
        assertEquals(6, EffectCostMeter.PASSES.size)
    }

    @Test fun fxLayerRunsAtHalfSizeOnlyInEco() {
        assertEquals(2, RenderQuality.ECO.fxDivisor)
        assertEquals(1, RenderQuality.BALANCED.fxDivisor)
        assertEquals(1, RenderQuality.HIGH.fxDivisor)
        // Sanity: the divisor leaves a usable target at the smallest preview size.
        assertEquals(2, maxOf(2, 2 / RenderQuality.ECO.fxDivisor))
    }

    @Test fun spectrumStylesNoLongerOfferTheRemovedAveeStyle() {
        assertTrue(SpectrumStyle.values().none { it.name == "AVEE" })
        assertEquals(listOf("LINEAR", "MIRROR", "CIRCULAR", "RING", "WAVE", "ORBIT"),
            SpectrumStyle.values().map { it.name })
    }
}
