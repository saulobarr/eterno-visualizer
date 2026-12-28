package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 1.52.0: ready-to-paste YouTube title, description and hashtags. */
@org.junit.Ignore("diagnosis")
class YouTubeDescriptionTest {
    private fun src(name: String) = (File("app/src/main/java/com/eterno/visualizer/$name").takeIf { it.exists() }
        ?: File("src/main/java/com/eterno/visualizer/$name")).readText()

    @Test fun hashtagsAreCleanAndUnique() {
        assertEquals("#DJMarola", YouTubeDescription.tag(" DJ Marola! "))
        assertEquals("#Coração", YouTubeDescription.tag("#Coração"))
        assertNull(YouTubeDescription.tag("2024"))
        assertNull(YouTubeDescription.tag("  !! "))
        val tags = YouTubeDescription.hashtags("Noite Fria", "DJ Marola", "#funk, phonk  #FUNK\nnoitefria", shorts = true)
        assertEquals(listOf("#Shorts", "#DJMarola", "#NoiteFria", "#funk", "#phonk"), tags)
        val many = YouTubeDescription.hashtags("", "", (1..40).joinToString(" ") { "tag$it" }, shorts = false)
        assertEquals(YouTubeDescription.MAX_HASHTAGS, many.size)
    }

    @Test fun titleUsesArtistAndFallsBackToTheFile() {
        assertEquals("DJ X - Noite", YouTubeDescription.title("Noite", "DJ X"))
        assertEquals("Noite #Shorts", YouTubeDescription.title("Noite", "", shorts = true))
        assertEquals("minha_faixa", YouTubeDescription.title("", "", "minha_faixa.mp3"))
        val long = "x".repeat(98)
        assertEquals(long, YouTubeDescription.title(long, "", shorts = true))
        assertTrue(YouTubeDescription.title("y".repeat(200), "").length <= YouTubeDescription.MAX_TITLE)
    }

    @Test fun descriptionHasChaptersFooterAndTags() {
        val tracks = CoverTrackList.parse("0:00 Intro\n2:00 Meio\n4:30 Fim")
        val tags = listOf("#Shorts", "#Mix")
        val d = YouTubeDescription.description("Mix de Verão", "DJ X", tracks, "Spotify: link\nInstagram: link", tags,
            YouTubeDescription.Language.PT)
        assertEquals("DJ X - Mix de Verão\n\nFaixas:\n0:00 Intro\n2:00 Meio\n4:30 Fim\n\nSpotify: link\nInstagram: link\n\n#Shorts #Mix", d)
        // One song: no chapter list.
        val one = YouTubeDescription.description("Noite", "", emptyList(), "", emptyList(), YouTubeDescription.Language.EN)
        assertEquals("Noite", one)
        val huge = YouTubeDescription.description("a", "", emptyList(), "z".repeat(9000), emptyList(), YouTubeDescription.Language.EN)
        assertTrue(huge.length <= YouTubeDescription.MAX_DESCRIPTION)
    }

    @Test fun issuesPointAtWhatYouTubeRejects() {
        val tracks = CoverTrackList.parse("0:05 A\n1:00 B")
        val issues = YouTubeDescription.issues("", "a <b>", emptyList(), tracks)
        assertTrue(issues.any { it.contains("título") })
        assertTrue(issues.any { it.contains("< ou >") })
        assertTrue(issues.any { it.contains("0:00") })
        assertTrue(YouTubeDescription.issues("Ok", "Ok", listOf("#a"), emptyList()).isEmpty())
    }

    @Test fun panelOffersTheCopyButtons() {
        val p = src("CoverStagePanelSections.kt")
        assertTrue(p.contains("YouTubeDescription.description("))
        assertTrue(p.contains("YouTubeDescription.save("))
        assertFalse(src("YouTubeDescription.kt").contains("http"))
    }
}
