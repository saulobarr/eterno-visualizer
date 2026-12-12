package com.eterno.visualizer

/**
 * 1.68.0: whole Lyrics video looks in one tap: text style, animation, beat, background
 * world and particles, camera, transitions, key word, visualizer, cinema/light, chorus
 * background and fade. The song's own content stays: lines and timing, translation,
 * parts, emphasis/ad-lib switches, the logo picture and its placement.
 */
enum class LyricSceneTemplate(val label: String, val hint: String) {
    NIGHT_CINEMA("Cinema noturno", "Nebulosa, faixas de cinema no refrão, luz vindo de cima e câmera suave"),
    PHONK("Phonk pesado", "VHS, brasas, câmera pesada no kick, glitch nas trocas e barras vermelhas"),
    NEON("Neon cyber", "Grade neon, câmera de clipe, chicote nas trocas, flare e barras espelhadas"),
    RETRO_SUNSET("Pôr do sol retrô", "Sol retrô, câmera flutuando, raios de luz e onda do áudio"),
    LOFI_RAIN("Lo-fi na chuva", "Chuva e névoa, máquina de escrever, câmera na mão e pontos do áudio"),
    AURORA("Aurora calma", "Aurora e estrelas, texto elegante, anel do áudio e seda no refrão"),
    LIVE_SHOW("Show ao vivo", "Dobra estelar, confete, flashes nas trocas, raios e flare no kick"),
    ROMANTIC("Romântico", "Seda, pétalas e bokeh, letra manuscrita e brilho na palavra-chave"),
    ;

    fun applyTo(t: LyricsTrack): LyricsTrack {
        val base = t.background
        val keep = { bg: LyricBackground -> bg.copy(logo = base.logo) }
        val track = when (this) {
            NIGHT_CINEMA -> t.copy(
                style = LyricStylePreset.STUDIO_AMBER.apply(t.style),
                animation = t.animation.copy(move = LyricMove.BLUR_RISE, outMove = LyricMove.FADE, loop = LyricLoop.FLOAT, ease = LyricEase.OUT),
                beat = LyricBeat(),
                background = keep(world(LyricBackgroundMode.NEBULA, .4f, parts(BgParticles(BgParticleType.DUST, density = .4f, opacity = .6f)),
                    LyricFade(inSec = 1.5f, outSec = 3f))),
                fx = listOf(LyricFx(LyricFxType.DEEP_GLOW, amount = .45f)),
                extras = t.extras.copy(camera = LyricCamera.Preset.SOFT.camera,
                    transition = LyricTransition(LyricTransitionStyle.LIGHT_WIPE, LyricTransitionCue.PARTS, .8f, .8f),
                    keyword = LyricKeyword(true, LyricKeywordPick.LONGEST, 1.3f, fx = LyricKeywordFx.POP, fxAmount = .6f),
                    viz = LyricViz(),
                    cinema = LyricCinema(bars = LyricCinemaBars.CHORUS, barSize = .11f, rays = .45f, lightX = .5f, lightY = -.05f, beat = .3f),
                    chorusBg = LyricSectionBg()))
            PHONK -> t.copy(
                style = LyricStylePreset.PHONK_HELL.apply(t.style),
                animation = t.animation.copy(move = LyricMove.KINETIC_SLAM, outMove = LyricMove.GLITCH, loop = LyricLoop.JITTER, ease = LyricEase.EXPO),
                beat = LyricBeat(enabled = true, pulse = .6f, shake = .45f, glow = .5f),
                background = keep(world(LyricBackgroundMode.VHS_ANALOG_HELL, .35f, parts(BgParticles(BgParticleType.EMBERS, density = .55f)),
                    LyricFade(inSec = .4f, outSec = 2f))),
                fx = listOf(LyricFx(LyricFxType.RGB_SPLIT, amount = .5f, beat = .6f)),
                extras = t.extras.copy(camera = LyricCamera.Preset.HEAVY.camera,
                    transition = LyricTransition(LyricTransitionStyle.GLITCH, LyricTransitionCue.PARTS, .5f, 1f),
                    keyword = LyricKeyword(true, LyricKeywordPick.REPEATED, 1.4f, color = 0xFFFF2E4D.toInt(), fx = LyricKeywordFx.SHAKE, fxAmount = .8f),
                    viz = LyricViz(LyricVizStyle.BARS, y = .92f, height = .1f, bars = 56, color1 = 0xFFFF2E4D.toInt(), color2 = 0xFFF8910E.toInt(), glow = .6f),
                    cinema = LyricCinema(bars = LyricCinemaBars.KICK, barSize = .08f),
                    chorusBg = LyricSectionBg()))
            NEON -> t.copy(
                style = LyricStylePreset.CYBER_GLITCH.apply(t.style),
                animation = t.animation.copy(move = LyricMove.GLITCH_SLICE, outMove = LyricMove.FADE, loop = LyricLoop.PULSE, ease = LyricEase.BACK),
                beat = LyricBeat(enabled = true, pulse = .4f, glow = .6f),
                background = keep(world(LyricBackgroundMode.CYBER_OVERDRIVE, .3f, parts(BgParticles(BgParticleType.GRID, density = .5f, opacity = .6f)),
                    LyricFade(inSec = .8f, outSec = 2.5f))),
                fx = listOf(LyricFx(LyricFxType.DEEP_GLOW, amount = .6f, beat = .4f)),
                extras = t.extras.copy(camera = LyricCamera.Preset.CLIP.camera,
                    transition = LyricTransition(LyricTransitionStyle.WHIP, LyricTransitionCue.PARTS, .5f, .9f),
                    keyword = LyricKeyword(true, LyricKeywordPick.MARKED, 1.3f, fx = LyricKeywordFx.GLOW_PULSE, fxAmount = .8f),
                    viz = LyricViz(LyricVizStyle.MIRROR, y = .5f, height = .16f, bars = 64, color1 = 0xFF58E5ED.toInt(), color2 = 0xFFFF4FD8.toInt(), opacity = .45f, glow = .8f),
                    cinema = LyricCinema(flare = .55f, lightX = .85f, lightY = .12f, lightColor = 0xFF9FE8FF.toInt(), beat = .6f),
                    chorusBg = LyricSectionBg()))
            RETRO_SUNSET -> t.copy(
                style = LyricStylePreset.SUNSET.apply(t.style),
                animation = t.animation.copy(move = LyricMove.RISE, outMove = LyricMove.FADE, loop = LyricLoop.WAVE, ease = LyricEase.SMOOTH),
                beat = LyricBeat(),
                background = keep(world(LyricBackgroundMode.RETRO_SUN, .2f, emptyList(), LyricFade(inSec = 1.2f, outSec = 3f))),
                fx = emptyList(),
                extras = t.extras.copy(camera = LyricCamera.Preset.FLOAT.camera,
                    transition = LyricTransition(LyricTransitionStyle.DIP, LyricTransitionCue.PAUSES, .8f, .8f, gapSec = 2f),
                    keyword = LyricKeyword(true, LyricKeywordPick.LONGEST, 1.25f, fx = LyricKeywordFx.WAVE, fxAmount = .6f),
                    viz = LyricViz(LyricVizStyle.WAVE, y = .9f, height = .08f, color1 = 0xFFFFD36E.toInt(), color2 = 0xFFFF4F8B.toInt(), opacity = .7f),
                    cinema = LyricCinema(rays = .55f, lightX = .5f, lightY = .42f, lightColor = 0xFFFFB878.toInt(), beat = .3f),
                    chorusBg = LyricSectionBg()))
            LOFI_RAIN -> t.copy(
                style = LyricStylePreset.TYPEWRITER.apply(t.style),
                animation = t.animation.copy(move = LyricMove.TYPEWRITER, outMove = LyricMove.FADE, loop = LyricLoop.NONE, ease = LyricEase.LINEAR),
                beat = LyricBeat(),
                background = keep(world(LyricBackgroundMode.ANIMATED, .45f,
                    parts(BgParticles(BgParticleType.RAIN, density = .45f, opacity = .5f, angle = 12f), BgParticles(BgParticleType.FOG, density = .4f, opacity = .4f)),
                    LyricFade(inSec = 2f, outSec = 4f)).copy(color1 = 0xFF0B1020.toInt(), color2 = 0xFF26365A.toInt(), color3 = 0xFF3E2F5B.toInt(), speed = .25f, grain = .12f)),
                fx = emptyList(),
                extras = t.extras.copy(camera = LyricCamera(drift = .7f),
                    transition = LyricTransition(LyricTransitionStyle.DIP, LyricTransitionCue.PARTS, 1f, .6f),
                    keyword = LyricKeyword(),
                    viz = LyricViz(LyricVizStyle.DOTS, y = .9f, width = .5f, height = .07f, bars = 24, color1 = 0xFFEDE6D6.toInt(), color2 = 0xFF9FB4C8.toInt(), opacity = .5f, glow = .2f, mirror = true),
                    cinema = LyricCinema(),
                    chorusBg = LyricSectionBg()))
            AURORA -> t.copy(
                style = LyricStylePreset.ELEGANT.apply(t.style),
                animation = t.animation.copy(move = LyricMove.BLUR, outMove = LyricMove.BLUR, loop = LyricLoop.BREATHE, ease = LyricEase.SMOOTH),
                beat = LyricBeat(),
                background = keep(world(LyricBackgroundMode.AURORA, .3f, parts(BgParticles(BgParticleType.STARS, density = .5f, opacity = .7f)),
                    LyricFade(inSec = 2f, outSec = 4f))),
                fx = emptyList(),
                extras = t.extras.copy(camera = LyricCamera.Preset.SOFT.camera,
                    transition = LyricTransition(LyricTransitionStyle.LIGHT_WIPE, LyricTransitionCue.PARTS, 1.2f, .6f),
                    keyword = LyricKeyword(),
                    viz = LyricViz(LyricVizStyle.RING, y = .42f, width = .7f, height = .06f, bars = 72, color1 = 0xFF2BFFA8.toInt(), color2 = 0xFF8A5CFF.toInt(), opacity = .35f, glow = .7f),
                    cinema = LyricCinema(),
                    chorusBg = LyricSectionBg(true, world(LyricBackgroundMode.SILK, .3f, emptyList(), LyricFade()), 1.5f)))
            LIVE_SHOW -> t.copy(
                style = LyricStylePreset.IMPACT.apply(t.style),
                animation = t.animation.copy(move = LyricMove.STAMP, outMove = LyricMove.ZOOM_IN, loop = LyricLoop.PULSE, ease = LyricEase.BACK),
                beat = LyricBeat(enabled = true, pulse = .5f, shake = .2f, glow = .4f),
                background = keep(world(LyricBackgroundMode.WARP, .3f, parts(BgParticles(BgParticleType.CONFETTI, density = .35f, opacity = .8f)),
                    LyricFade(inSec = .6f, outSec = 2.5f))),
                fx = emptyList(),
                extras = t.extras.copy(camera = LyricCamera.Preset.CLIP.camera,
                    transition = LyricTransition(LyricTransitionStyle.FLASH, LyricTransitionCue.PARTS, .5f, 1f),
                    keyword = LyricKeyword(true, LyricKeywordPick.REPEATED, 1.35f, fx = LyricKeywordFx.BOUNCE, fxAmount = .7f),
                    viz = LyricViz(LyricVizStyle.BARS, y = .95f, width = 1f, height = .14f, bars = 72, color1 = 0xFFFFFFFF.toInt(), color2 = 0xFF9FD8FF.toInt(), opacity = .55f),
                    cinema = LyricCinema(rays = .6f, flare = .5f, lightX = .5f, lightY = -.08f, lightColor = 0xFFFFF2DE.toInt(), beat = .8f),
                    chorusBg = LyricSectionBg()))
            ROMANTIC -> t.copy(
                style = LyricStylePreset.HANDWRITTEN.apply(t.style),
                animation = t.animation.copy(move = LyricMove.FADE, outMove = LyricMove.FADE, loop = LyricLoop.FLOAT, ease = LyricEase.SMOOTH),
                beat = LyricBeat(),
                background = keep(world(LyricBackgroundMode.SILK, .3f,
                    parts(BgParticles(BgParticleType.PETALS, density = .35f, opacity = .7f, angle = -10f), BgParticles(BgParticleType.BOKEH, density = .3f, opacity = .45f)),
                    LyricFade(inSec = 2f, outSec = 4f))),
                fx = listOf(LyricFx(LyricFxType.DEEP_GLOW, amount = .3f)),
                extras = t.extras.copy(camera = LyricCamera(tilt = .2f, drift = .8f),
                    transition = LyricTransition(LyricTransitionStyle.DIP, LyricTransitionCue.PARTS, 1.2f, .5f),
                    keyword = LyricKeyword(true, LyricKeywordPick.LONGEST, 1.2f, color = 0xFFFFB7D5.toInt(), glow = .8f, fx = LyricKeywordFx.GLOW_PULSE, fxAmount = .5f),
                    viz = LyricViz(),
                    cinema = LyricCinema(flare = .3f, lightX = .15f, lightY = .1f, lightColor = 0xFFFFD6A5.toInt(), beat = .2f),
                    chorusBg = LyricSectionBg()))
        }
        return track.sanitized()
    }

    companion object {
        /** The template whose look [t] carries now, if any. */
        fun matching(t: LyricsTrack): LyricSceneTemplate? = values().firstOrNull { it.applyTo(t) == t.sanitized() }

        private fun parts(vararg p: BgParticles) = p.toList()

        /** A background world with its own palette, a dim, particles and a fade. */
        private fun world(mode: LyricBackgroundMode, dim: Float, particles: List<BgParticles>, fade: LyricFade): LyricBackground {
            val pal = mode.palette
            val d = LyricBackground()
            return LyricBackground(mode = mode, color1 = pal?.get(0) ?: d.color1, color2 = pal?.get(1) ?: d.color2,
                color3 = pal?.get(2) ?: d.color3, dim = dim, particles = particles, fade = fade)
        }
    }
}
