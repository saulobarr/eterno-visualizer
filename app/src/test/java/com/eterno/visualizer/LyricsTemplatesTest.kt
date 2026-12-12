package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTemplatesTest {
    private val track = LyricsTrack(enabled = true,
        lines = listOf(LyricLine(1000, 2000, "eu sigo", role = LyricRole.VERSE, translation = "I keep going"),
            LyricLine(3000, 4000, "pra sempre", role = LyricRole.CHORUS)),
        translation = LyricTranslation(),
        background = LyricBackground(logo = LyricLogo(uri = "content://logo", x = .2f)),
        extras = LyricExtras(countdown = LyricCountdown.FIRST)).sanitized()

    @Test
    fun everyTemplateKeepsTheSongsOwnContent() {
        LyricSceneTemplate.values().forEach { m ->
            val out = m.applyTo(track)
            assertEquals(m.name, track.lines, out.lines)
            assertEquals(m.name, track.translation, out.translation)
            assertEquals(m.name, track.background.logo, out.background.logo)
            assertEquals(m.name, LyricCountdown.FIRST, out.extras.countdown)
            assertTrue(m.name, out.enabled)
        }
    }

    @Test
    fun templatesAreIdempotentDistinctAndSurviveSaving() {
        val looks = LyricSceneTemplate.values().map { m ->
            val once = m.applyTo(track)
            assertEquals(m.name, once, m.applyTo(once))
            assertEquals(m.name, once, LyricsTrack.fromJson(once.toJson()))
            assertEquals(m, LyricSceneTemplate.matching(once))
            once
        }
        assertEquals(looks.size, looks.toSet().size)
    }

    @Test
    fun eachTemplateUsesTheNewSceneTools() {
        LyricSceneTemplate.values().forEach { m ->
            val ex = m.applyTo(track).extras
            assertTrue(m.name, ex.camera.active)
            assertTrue(m.name, ex.transition.active)
            assertTrue(m.name, m.applyTo(track).background.fade.active)
        }
    }
}
