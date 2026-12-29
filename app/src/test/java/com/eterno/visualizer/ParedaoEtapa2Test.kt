package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 1.67.0 Paredão de Som, etapa 2 (qualidade): section choreography as pure
 * media-time logic, TikTok-safe 9:16 layout, layered atmosphere/embers in
 * the shader, SSAA only on Máximo export, new controls with defaults that
 * keep MVP projects opening with the same series/centre/push.
 */
class ParedaoEtapa2Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    // Calm intro 0-20s, heavy 20-60s (drop at 20s), calm break 60-80s,
    // heavy again from 80s (second drop).
    private fun map() = SectionMap(
        longArrayOf(20_000_000L, 60_000_000L, 80_000_000L),
        booleanArrayOf(false, true, false, true))

    private fun at(sec: Float, intensity: Float = 0.5f, drop: Float = 0f,
                   kick: Float = 0f, controls: ParedaoControls = ParedaoControls()) =
        ParedaoChoreography.evaluate(map(), (sec * 1_000_000f).toLong(),
            intensity, drop, kick, controls)

    @Test fun sectionsHaveDistinctBehaviour() {
        // Intro: calm start, cones held back, smoke dense, camera far.
        val intro = at(2f, intensity = 0.15f)
        assertTrue(intro.intro > 0.6f)
        assertTrue(intro.coneCalm < 0.75f)
        assertTrue(intro.smoke > 1.1f)
        assertTrue(intro.camZoom < 0f)
        assertEquals(0f, intro.build, 0.01f)
        // Build: last seconds before the drop, chase/beams/embers up,
        // camera pushing in with roll.
        val build = at(17f, intensity = 0.75f)
        assertTrue(build.build > 0.4f)
        assertTrue(build.ledChase > intro.ledChase)
        assertTrue(build.beam > intro.beam)
        assertTrue(build.embers > intro.embers)
        assertTrue(build.camZoom > intro.camZoom)
        // Drop: the drop envelope dominates, embers burst, smoke clears.
        val drop = at(20.2f, intensity = 0.95f, drop = 0.9f, kick = 1f)
        assertTrue(drop.drop > 0.8f)
        assertTrue(drop.energy > 0.85f)
        assertTrue(drop.embers > build.embers)
        assertTrue(drop.smoke < intro.smoke)
        // Verse: steady heavy section, no section weight stealing the show.
        val verse = at(40f, intensity = 0.8f)
        assertTrue(verse.verse > 0.8f)
        assertEquals(0f, verse.intro, 0.01f)
        assertEquals(0f, verse.breakW, 0.01f)
        // Break: calm after the drop, wall relaxes, fog returns.
        val breakW = at(65f, intensity = 0.25f)
        assertTrue(breakW.breakW > 0.5f)
        assertTrue(breakW.coneCalm < 1f)
        assertTrue(breakW.smoke > verse.smoke)
        assertTrue(breakW.energy < verse.energy)
    }

    @Test fun choreographyIsDeterministicAndZeroMeansMvp() {
        // Same media time, same frame: preview = MP4.
        assertEquals(at(17f, 0.75f), at(17f, 0.75f))
        assertEquals(at(20.2f, 0.95f, 0.9f, 1f), at(20.2f, 0.95f, 0.9f, 1f))
        // Choreography 0 locks the camera (shader zeroes section effects).
        val off = at(17f, 0.75f, controls = ParedaoControls(choreography = 0f))
        assertEquals(0f, off.camZoom, 0f)
        assertEquals(0f, off.camX, 0f)
        assertEquals(0f, off.camRoll, 0f)
        // Camera 0 alone also locks it, choreography untouched.
        val locked = at(17f, 0.75f, controls = ParedaoControls(camera = 0f))
        assertEquals(0f, locked.camZoom, 0f)
        assertTrue(locked.build > 0.4f)
        // No section map (analysis pending / flat track): verse, never frozen.
        val flat = ParedaoChoreography.evaluate(SectionMap.NONE, 5_000_000L,
            0.6f, 0f, 0f, ParedaoControls())
        assertTrue(flat.verse > 0.8f)
        assertTrue(flat.energy > 0.4f)
        // Garbage inputs never produce NaN camera/weights.
        val wild = ParedaoChoreography.evaluate(map(), -5L, Float.NaN,
            Float.POSITIVE_INFINITY, Float.NaN, ParedaoControls())
        assertTrue(wild.camZoom.isFinite() && wild.energy.isFinite())
    }

    @Test fun portraitLayoutClearsTikTokSafeZones() {
        val aspect = 9f / 16f
        val zones = SafeZones.Platform.TIKTOK.zones
        fun clear(box: FloatArray, label: String) {
            zones.forEach { z ->
                assertFalse("$label under ${z.label}",
                    z.overlaps(box[0], box[1], box[2], box[3]))
            }
        }
        val f = ParedaoLayout.PORTRAIT
        // SS panel: clear of top tabs, caption and the right button column.
        clear(ParedaoLayout.boxFrac(f.panelHalfX, f.panelHalfY, f.panelCenterY,
            aspect), "SS panel")
        // Title/artist text: above the caption zone, left of the buttons.
        clear(ParedaoLayout.titleTextBox(true, aspect), "title")
        // The wall itself stays inside the frame width (no ugly cut).
        val wall = ParedaoLayout.boxFrac(f.wallHalfX, f.wallHalfY,
            f.wallCenterY, aspect)
        assertTrue(wall[0] >= 0.05f && wall[2] <= 0.95f)
        // 16:9 keeps the approved MVP composition exactly.
        val land = ParedaoLayout.LANDSCAPE
        assertEquals(0.80f, land.wallHalfX, 0f)
        assertEquals(0.40f, land.wallHalfY, 0f)
        assertEquals(0.06f, land.wallCenterY, 0f)
        assertEquals(0.24f, land.panelHalfX, 0f)
        assertEquals(-0.37f, land.titleCenterY, 0f)
        assertEquals(1.45f, land.titleScale, 0f)
    }

    @Test fun ssaaOnlyOnMaximoExportWithinCaps() {
        // Máximo export at 1080p: SSAA on.
        assertEquals(1.5f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1.5f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 1080, 1920, 8192), 0f)
        // Preview never pays; lower qualities never pay; switch off never pays.
        assertEquals(1f, ParedaoQuality.ssaaFactor(false, RenderQuality.HIGH,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.BALANCED,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.ECO,
            true, 1920, 1080, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            false, 1920, 1080, 8192), 0f)
        // 4K-class output and tiny max-texture drivers stay 1x (encoder and
        // memory untouched), instead of risking the export.
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 3840, 2160, 8192), 0f)
        assertEquals(1f, ParedaoQuality.ssaaFactor(true, RenderQuality.HIGH,
            true, 1920, 1080, 2048), 0f)
    }

    @Test fun newControlsDefaultsRangesAndOldProjects() {
        val d = ParedaoControls()
        assertEquals(1f, d.choreography, 0f)
        assertEquals(1f, d.camera, 0f)
        assertEquals(1f, d.smoke, 0f)
        assertEquals(1f, d.embers, 0f)
        assertTrue(d.maxQualitySsaa)
        val wild = ParedaoControls(choreography = 9f, camera = -1f,
            smoke = Float.NaN, embers = 7f).sanitized()
        assertEquals(1.5f, wild.choreography, 0f)
        assertEquals(0f, wild.camera, 0f)
        assertEquals(1f, wild.smoke, 0f)
        assertEquals(2f, wild.embers, 0f)
        // Round-trip with every etapa 2 control moved.
        val original = StudioPreset.SHORT_PAREDAO.apply().copy(
            paredao = ParedaoControls(series = ParedaoSeries.FUNK,
                choreography = 0.4f, camera = 1.3f, smoke = 1.8f,
                embers = 0.2f, maxQualitySsaa = false))
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(original))
        assertEquals(original.paredao, restored.paredao)
        // An MVP project (paredao without the etapa 2 fields) opens with the
        // same series/centre/push and the etapa 2 defaults.
        val mvp = VisualizerProjectStore.serialize(StudioPreset.PAREDAO.apply()
            .copy(paredao = ParedaoControls(series = ParedaoSeries.HARDTEKK,
                conePush = 1.4f)))
            .replace(Regex(""","choreography":[^,}]*"""), "")
            .replace(Regex(""","camera":[^,}]*"""), "")
            .replace(Regex(""","smoke":[^,}]*"""), "")
            .replace(Regex(""","embers":[^,}]*"""), "")
            .replace(Regex(""","maxQualitySsaa":[^,}]*"""), "")
        assertFalse(mvp.contains("choreography"))
        val migrated = VisualizerProjectStore.deserialize(mvp)
        assertEquals(ParedaoSeries.HARDTEKK, migrated.paredao.series)
        assertEquals(1.4f, migrated.paredao.conePush, 0.001f)
        assertEquals(1f, migrated.paredao.choreography, 0f)
        assertTrue(migrated.paredao.maxQualitySsaa)
    }

    @Test fun shaderAndRendererWireEtapa2() {
        val fs = ParedaoShader.FRAGMENT
        listOf("uniform vec4 uSections;", "uniform vec4 uCamera;",
            "uniform vec4 uEchoAge;", "uniform vec4 uEchoStrength;",
            "uniform float uChoreo;", "uniform float uSmokeCtl;",
            "uniform float uEmberCtl;", "uniform vec2 uWallHalf;",
            "uniform vec2 uPanelC;")
            .forEach { assertTrue(it, fs.contains(it)) }
        // Layered fog, embers, echo rings, beat chase, reflective floor.
        assertTrue(fs.contains("fogFar") && fs.contains("groundFog"))
        assertTrue(fs.contains("float embers("))
        assertTrue(fs.contains("uEchoAge[i]"))
        assertTrue(fs.contains("beatChase"))
        assertTrue(fs.contains("centreRefl"))
        assertTrue(fs.contains("camP(pRaw, 0.42)"))
        // No strobe/flash machinery in the scene shader.
        assertFalse(fs.contains("strobe", ignoreCase = true))
        val r = src("EternoGpuPreview.kt")
        assertTrue(r.contains("ParedaoChoreography.evaluate("))
        assertTrue(r.contains("beatFrame.recentKickAgesMs"))
        assertTrue(r.contains("ParedaoLayout.frame(height > width)"))
        assertTrue(r.contains("ParedaoQuality.ssaaFactor("))
        assertTrue(r.contains("paredaoSsaa && requestedUs != null"))
        // Panel: new controls present, holder signature still tiny.
        val panel = src("ParedaoStudioControls.kt")
        assertTrue(panel.contains("Coreografia por trecho"))
        assertTrue(panel.contains("Qualidade máxima na exportação"))
        assertTrue(panel.contains("internal fun ParedaoStudioControls(args: ParedaoPanelArgs)"))
        assertTrue(panel.lines().size <= 220)
        // Switching Paredão format keeps series/controls, changes framing.
        val tuned = StudioPreset.PAREDAO.apply().copy(
            paredao = ParedaoControls(series = ParedaoSeries.HARDTEKK,
                choreography = 0.5f), songTitle = "Teste")
        val shorts = StudioPreset.SHORT_PAREDAO.curatedFor(tuned)
        assertEquals(ParedaoSeries.HARDTEKK, shorts.paredao.series)
        assertEquals(0.5f, shorts.paredao.choreography, 0f)
        assertEquals(ExportSize.PORTRAIT_1080, shorts.exportSize)
        // Preset POST: a whisper of grain, still no flash.
        val preset = StudioPreset.PAREDAO.apply()
        assertTrue(preset.filmGrain > 0f)
        assertEquals(0f, preset.beatFlash, 0f)
        assertEquals(0f, preset.flashStrength, 0f)
    }
}
