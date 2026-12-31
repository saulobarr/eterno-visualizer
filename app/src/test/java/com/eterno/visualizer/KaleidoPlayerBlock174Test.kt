package com.eterno.visualizer

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 74 (1.74.0-player-caleidoscopio): the founder's reference video
 * recreated original — dark glass player card over a kaleidoscope folded
 * from the song cover, cover left, NOW PLAYING + mini EQ, title/artist,
 * live waveform with clocks, drawn buttons, volume bar, card shaking /
 * warping / splitting RGB on the kick, fade in/out — with the Saulo Songs
 * identity and total customization. Old projects open unchanged: the
 * kaleido JSON object is absent there and reads as defaults while the
 * saved scene stays whatever it was.
 */
@org.junit.Ignore("diagnostic") class KaleidoPlayerBlock174Test {
    private fun src(name: String) =
        (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
            ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun presetsAreTheReferenceLookInBothFormats() {
        val long = StudioPreset.KALEIDO_PLAYER.apply()
        val short = StudioPreset.SHORT_KALEIDO_PLAYER.apply()
        assertEquals(StudioScene.KALEIDO_PLAYER, long.scene)
        assertEquals(StudioScene.KALEIDO_PLAYER, short.scene)
        assertEquals(ExportSize.LANDSCAPE_1080, long.exportSize)
        assertEquals(ExportSize.PORTRAIT_1080, short.exportSize)
        assertTrue(StudioPreset.KALEIDO_PLAYER.isCoverLong)
        assertTrue(StudioPreset.SHORT_KALEIDO_PLAYER.isShort)
        assertTrue(long.isKaleidoPlayer && long.supportsLyricsOverlay)
        // Reference defaults: kaleidoscope of the cover, art = cover,
        // everything visible, moderate shake/distort/RGB, fade on.
        val c = long.kaleidoPlayer
        assertEquals(KaleidoBackground.CALEIDOSCOPIO, c.background)
        assertEquals(KaleidoArtMode.CAPA, c.artMode)
        assertTrue(c.wave.show && c.wave.showProgress && c.wave.showTimes)
        assertTrue(c.buttons.heart && c.buttons.previous &&
            c.buttons.pause && c.buttons.next && c.buttons.earbuds &&
            c.buttons.volume)
        assertTrue(c.text.showNowPlaying && c.text.showEq &&
            c.text.showTitle && c.text.showArtist)
        assertEquals("NOW PLAYING", c.text.nowPlayingText)
        // 1.75.0: founder found the shake weak; new templates start stronger.
        assertTrue("stronger shake", c.motion.shake in 0.9f..1.4f)
        assertTrue("stronger distort", c.motion.distort in 0.7f..1.2f)
        assertTrue("stronger rgb", c.motion.rgbSplit in 0.7f..1.2f)
        assertTrue(c.fade.enabled)
        // No flash or strobe by default, ever.
        assertEquals(0f, long.beatFlash, 0f)
        assertEquals(0f, long.flashStrength, 0f)
        assertFalse(long.impactFrames)
        // Switching formats keeps every manual adjustment.
        val manual = long.copy(kaleidoPlayer = c.copy(
            card = c.card.copy(scale = 0.8f, offsetY = 0.1f),
            buttons = c.buttons.copy(heart = false)),
            songTitle = "Minha música", songArtist = "MC Teste")
        val switched = StudioPreset.SHORT_KALEIDO_PLAYER.curatedFor(manual)
        assertEquals(0.8f, switched.kaleidoPlayer.card.scale, 0f)
        assertFalse(switched.kaleidoPlayer.buttons.heart)
        assertEquals("Minha música", switched.songTitle)
        assertEquals(ExportSize.PORTRAIT_1080, switched.exportSize)
    }

    @Test fun galleryCategoriesAndSearch() {
        val long = StudioPreset.KALEIDO_PLAYER
        val short = StudioPreset.SHORT_KALEIDO_PLAYER
        assertTrue(long in MainScreensLogic.gallery)
        assertTrue(short in MainScreensLogic.gallery)
        assertTrue(long in MainScreensLogic.featured)
        assertTrue(short in MainScreensLogic.featured)
        assertTrue(long in MainScreensLogic.signature)
        assertEquals(MainScreensLogic.CreateCategory.LONG,
            MainScreensLogic.categoryOf(long))
        assertEquals(MainScreensLogic.CreateCategory.SHORTS,
            MainScreensLogic.categoryOf(short))
        assertTrue(long in MainScreensLogic.templates(
            MainScreensLogic.CreateCategory.LONG))
        assertTrue(short in MainScreensLogic.templates(
            MainScreensLogic.CreateCategory.SHORTS))
        for (query in listOf("caleidoscopio", "Caleidoscópio", "vidro",
            "now playing", "player caleidoscopio")) {
            assertTrue("$query finds long",
                long in MainScreensLogic.searchTemplates(query))
            assertTrue("$query finds short",
                short in MainScreensLogic.searchTemplates(query))
        }
        // The black player search stays exactly the black pair.
        assertEquals(setOf(StudioPreset.COVER_BLACK_PLAYER,
            StudioPreset.SHORT_BLACK_PLAYER),
            MainScreensLogic.searchTemplates("player preto").toSet())
        assertEquals(long, MainScreensLogic.presetFor(
            StudioScene.KALEIDO_PLAYER))
        assertEquals("Player Caleidoscópio",
            MainScreensLogic.sceneLabel(StudioScene.KALEIDO_PLAYER))
    }

    @Test fun fadeAndShakeAreDeterministicFromMediaTime() {
        val fade = KaleidoFade(enabled = true, inSeconds = 1.2f,
            outSeconds = 1.2f)
        assertEquals(0f, KaleidoPlayerLogic.fadeAlpha(0f, 0f, 60f, fade), 0f)
        assertEquals(1f, KaleidoPlayerLogic.fadeAlpha(30f, 0f, 60f, fade), 0f)
        assertEquals(0f, KaleidoPlayerLogic.fadeAlpha(60f, 0f, 60f, fade), 0f)
        // Export hook window: fade follows the window, not the song.
        assertEquals(0f, KaleidoPlayerLogic.fadeAlpha(20f, 20f, 35f, fade), 0f)
        assertEquals(1f, KaleidoPlayerLogic.fadeAlpha(27f, 20f, 35f, fade), 0f)
        // Disabled or zero durations: always fully visible.
        assertEquals(1f, KaleidoPlayerLogic.fadeAlpha(0f, 0f, 60f,
            fade.copy(enabled = false)), 0f)
        assertEquals(1f, KaleidoPlayerLogic.fadeAlpha(0f, 0f, 60f,
            KaleidoFade(true, 0f, 0f)), 0f)
        // Unknown duration: no fade-out trap.
        assertEquals(1f, KaleidoPlayerLogic.fadeAlpha(600f, 0f,
            Float.POSITIVE_INFINITY, fade), 0f)
        // Shake: still without kick or strength; 1.75.0 doubled the
        // amplitude (founder found it weak), still a small offset.
        assertEquals(0f to 0f,
            KaleidoPlayerLogic.shakeOffset(1000L, 0f, 0.55f))
        assertEquals(0f to 0f,
            KaleidoPlayerLogic.shakeOffset(1000L, 1f, 0f))
        val (x, y) = KaleidoPlayerLogic.shakeOffset(1234L, 1f, 0.55f)
        assertTrue(kotlin.math.abs(x) < 0.04f && kotlin.math.abs(y) < 0.04f) // 1.78.0 doubled again: alive, not stiff
        assertEquals(KaleidoPlayerLogic.shakeOffset(1234L, 1f, 0.55f),
            KaleidoPlayerLogic.shakeOffset(1234L, 1f, 0.55f))
        // Card framing: 9:16 above the caption zone, inside the width.
        assertTrue(KaleidoPlayerLogic.cardHalfW(true, 1f) < 0.5625f)
        assertTrue(KaleidoPlayerLogic.centerY(true, 0f) -
            KaleidoPlayerLogic.cardHalfH(true, 1f) > -0.62f)
        assertTrue(KaleidoPlayerLogic.cardHalfW(false, 1f) < 1.78f)
    }

    @Test fun oneTapPresetsKeepFramingTextsAndButtons() {
        val manual = KaleidoPlayerControls(
            card = KaleidoCard(scale = 0.8f, offsetX = 0.1f, coverScale = 0.9f),
            buttons = KaleidoButtons(heart = false, volumeLevel = 0.4f),
            text = KaleidoText(nowPlayingText = "SAULO SONGS"),
            fade = KaleidoFade(enabled = false))
        for (preset in KaleidoPreset.values()) {
            val applied = preset.applyTo(manual)
            assertEquals("$preset keeps card scale", 0.8f,
                applied.card.scale, 0f)
            assertEquals("$preset keeps offset", 0.1f,
                applied.card.offsetX, 0f)
            assertEquals("$preset keeps cover size", 0.9f,
                applied.card.coverScale, 0f)
            assertFalse("$preset keeps heart hidden", applied.buttons.heart)
            assertEquals("$preset keeps volume", 0.4f,
                applied.buttons.volumeLevel, 0f)
            assertEquals("$preset keeps kicker", "SAULO SONGS",
                applied.text.nowPlayingText)
            assertFalse("$preset keeps fade off", applied.fade.enabled)
        }
        val clean = KaleidoPreset.LIMPO.applyTo(manual)
        assertEquals(0f, clean.motion.shake, 0f)
        assertEquals(0f, clean.motion.rgbSplit, 0f)
        assertEquals(KaleidoBackground.CAPA_DESFOCADA, clean.background)
        assertEquals(KaleidoSeries.ROXO,
            KaleidoPreset.ROXO_VIDEO.applyTo(manual).series)
    }

    @Test fun jsonRoundTripAndOldProjectOpensUnchanged() {
        val custom = KaleidoPlayerControls(
            series = KaleidoSeries.CUSTOM, accentHex = "#00FFAA",
            supportHex = "#123456",
            background = KaleidoBackground.PRETO,
            artMode = KaleidoArtMode.SS,
            card = KaleidoCard(scale = 0.8f, offsetX = -0.2f, offsetY = 0.15f,
                coverScale = 1.1f, glass = 0.6f, borderGlow = 1.2f),
            backdrop = KaleidoBackdrop(intensity = 1.4f, speed = -0.5f,
                mirrors = 12, darkness = 0.5f),
            motion = KaleidoMotion(shake = 1.1f, distort = 0.2f,
                rgbSplit = 1.5f, pulse = 0f),
            wave = KaleidoWave(show = true, height = 1.6f,
                showProgress = false, showTimes = true,
                useAccent = false, waveHex = "#FFD700"),
            buttons = KaleidoButtons(heart = false, earbuds = false,
                volumeLevel = 0.33f),
            text = KaleidoText(nowPlayingText = "TOCANDO AGORA",
                showEq = false, titleScale = 1.3f),
            fade = KaleidoFade(enabled = true, inSeconds = 2.5f,
                outSeconds = 0.5f))
        val restored = KaleidoPlayerJson.read(KaleidoPlayerJson.write(custom))
        assertEquals(custom.sanitized(), restored)
        // Absent object (old project) reads as defaults, scene untouched.
        assertEquals(KaleidoPlayerControls(), KaleidoPlayerJson.read(null))
        val oldJson = org.json.JSONObject(VisualizerProjectStore.serialize(
            StudioPreset.SPECTRUM_RING.apply()))
            .apply { remove("kaleidoPlayer") }.toString()
        val old = VisualizerProjectStore.deserialize(oldJson)
        assertEquals(StudioScene.SPECTRUM_RING, old.scene)
        assertEquals(KaleidoPlayerControls(), old.kaleidoPlayer)
        // Full project round trip keeps the kaleido choices.
        val project = StudioPreset.KALEIDO_PLAYER.apply()
            .copy(kaleidoPlayer = custom, songTitle = "Teste")
        val back = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(project))
        assertEquals(StudioScene.KALEIDO_PLAYER, back.scene)
        assertEquals(custom.sanitized(), back.kaleidoPlayer)
        // Sanitizing clamps wild values instead of crashing the shader.
        val wild = KaleidoPlayerControls(
            card = KaleidoCard(scale = Float.NaN),
            backdrop = KaleidoBackdrop(mirrors = 99),
            motion = KaleidoMotion(shake = 99f)).sanitized()
        assertEquals(1f, wild.card.scale, 0f)
        assertEquals(16, wild.backdrop.mirrors)
        assertEquals(KaleidoMotion.MAX_FORCE, wild.motion.shake, 0f)
    }

    @Test fun shaderRendererPanelAndThumbnailAreWired() {
        val shader = src("KaleidoPlayerShader.kt")
        val renderer = src("EternoGpuPreview.kt")
        val panel = src("KaleidoPlayerStudioControls.kt")
        val thumb = src("StudioTemplateThumbnail.kt")
        // Kaleidoscope fold, glass card, waveform tape, buttons, RGB split.
        for (needle in listOf("mirrorUv", "uBackdrop", "renderCard",
            "uTape[48]", "buttonMask", "speakerMask", "clockMask",
            "ssMask", "uFade", "uWaveColor")) {
            assertTrue("shader has $needle", shader.contains(needle))
        }
        assertFalse("no flash uniform", shader.contains("uFlash"))
        for (uniform in listOf("uBands", "uCover", "uLogoTex", "uText",
            "uCardHalf", "uCardCenter", "uBgMode", "uBackdrop", "uMotion",
            "uWave", "uButtons", "uButtons2", "uVolumeLevel", "uTextCtl",
            "uArtMode", "uProgress", "uElapsed", "uRemaining", "uTape",
            "uTapeShift", "uFade", "uAccent", "uSupport", "uWaveColor",
            "uRowA", "uRowW")) {
            assertTrue("shader declares $uniform", shader.contains(uniform))
            assertTrue("renderer sets $uniform",
                renderer.contains("\"$uniform\""))
        }
        assertTrue(renderer.contains("drawKaleidoPlayer(s)"))
        assertTrue(renderer.contains("link:KALEIDO_PLAYER"))
        assertTrue(renderer.contains(
            "KaleidoPlayerLogic.shakeOffset(mediaTimeMs"))
        assertTrue(renderer.contains("KaleidoPlayerLogic.fadeAlpha(mediaSec"))
        assertTrue(renderer.contains("beatSync.playerTape(mediaTimeMs"))
        // Panel: one holder, PT-BR sections for practically everything.
        assertTrue(panel.contains(
            "fun KaleidoPlayerStudioControls(args: KaleidoPanelArgs)"))
        for (label in listOf("VISUAL PRONTO (UM TOQUE)", "COR DE DESTAQUE",
            "CARTÃO DE VIDRO", "Tamanho do cartão", "Posição horizontal",
            "Posição vertical", "Tamanho da capa", "FUNDO",
            "Intensidade do fundo", "Velocidade do caleidoscópio",
            "Espelhos do caleidoscópio", "IMAGEM DO CARTÃO",
            "FORMA DE ONDA", "Altura da onda", "Mostrar o progresso",
            "Mostrar os tempos", "BOTÕES E VOLUME", "Coração", "Voltar",
            "Pausar", "Avançar", "Fone de ouvido", "Barra de volume",
            "TEXTOS", "Texto do NOW PLAYING", "Equalizadorzinho",
            "REAÇÃO AO GRAVE", "Tremida do cartão", "Distorção no grave",
            "RGB split no grave", "FADE IN / OUT")) {
            assertTrue("panel label $label", panel.contains(label))
        }
        assertTrue(thumb.contains("StudioPreset.KALEIDO_PLAYER"))
        assertTrue(thumb.contains("StudioPreset.SHORT_KALEIDO_PLAYER"))
        // Inert generic controls stay hidden for this scene too.
        assertTrue(TemplateControlVisibility.isCoverOrParedao(
            StudioScene.KALEIDO_PLAYER))
        assertFalse(TemplateControlVisibility.showGenericRhythm(
            StudioScene.KALEIDO_PLAYER))
    }

    @Test fun versionIs1770PersonalizacaoTotal220() {
        val gradle = (File("app/build.gradle.kts").takeIf { it.exists() }
            ?: File("build.gradle.kts")).readText()
        assertTrue(gradle.contains("versionCode = 221"))
        assertTrue(gradle.contains(
            "versionName = \"1.78.0-catalogo-copiado\""))
    }
}
