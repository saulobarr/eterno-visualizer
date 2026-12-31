package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

@org.junit.Ignore("diagnostic") class CoverLyricsTest {
    private val lines = listOf(LyricLine(1_000, 3_000, "primeira linha"), LyricLine(3_000, 5_000, "segunda"))
    private val cover = VisualizerSettings(scene = StudioScene.COVER_STAGE)

    @Test fun hiddenUntilSwitchedOnWithText() {
        assertFalse(CoverLyrics.visible(cover))
        assertFalse(CoverLyrics.visible(cover.copy(lyrics = LyricsTrack(enabled = true))))
        assertFalse(CoverLyrics.visible(cover.copy(lyrics = LyricsTrack(enabled = false, lines = lines))))
        assertTrue(CoverLyrics.visible(cover.copy(lyrics = LyricsTrack(enabled = true, lines = lines))))
        // Other scenes draw lyrics their own way (or not at all).
        assertFalse(CoverLyrics.visible(VisualizerSettings(scene = StudioScene.LYRICS,
            lyrics = LyricsTrack(enabled = true, lines = lines))))
    }

    @Test fun firstPasteSwitchesOnLaterEditsKeepTheChoice() {
        val pasted = CoverLyrics.onEdit(LyricsTrack(), LyricsTrack(lines = lines))
        assertTrue(pasted.enabled)
        // The user switched it off: editing the text does not switch it back on.
        val off = pasted.copy(enabled = false)
        assertFalse(CoverLyrics.onEdit(off, off.copy(lines = lines + LyricLine(5_000, 6_000, "mais"))).enabled)
        // Clearing everything and pasting again counts as a first paste only if it was on before.
        assertEquals(false, CoverLyrics.onEdit(LyricsTrack(enabled = false), LyricsTrack(enabled = false)).enabled)
    }

    @Test fun coverProjectKeepsItsLyricsInTheSavedFile() {
        val s = cover.copy(lyrics = LyricsTrack(enabled = true, lines = lines))
        val back = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(s))
        assertEquals(StudioScene.COVER_STAGE, back.scene)
        assertTrue(back.lyrics.enabled)
        assertEquals(lines.map { it.text }, back.lyrics.lines.map { it.text })
        assertTrue(CoverLyrics.visible(back))
    }

    @Test fun rendererDrawsTheOverlayInTheStageTargetAndTheThumbnailSkipsIt() {
        fun root(): File { val here = File(".").canonicalFile; return if (File(here, "README.md").isFile) here else File("..").canonicalFile }
        val src = File(root(), "app/src/main/java/com/eterno/visualizer")
        val preview = File(src, "EternoGpuPreview.kt").readText()
        // After the background (the stage) and before the Studio layers and the final composite.
        val frame = preview.substringAfter("drawBackground(s)\n        } else {")
        val overlayAt = frame.indexOf("lyricsRenderer.drawOverlay")
        assertTrue(overlayAt in 0 until frame.indexOf("orderedVisualKeys()"))
        // The overlay never binds the window framebuffer: the stage's target carries the text.
        val renderer = File(src, "LyricsRenderer.kt").readText()
        val overlay = renderer.substringAfter("fun drawOverlay(").substringBefore("private fun drawLyrics(")
        assertFalse(overlay.contains("glBindFramebuffer"))
        assertTrue(File(src, "CoverThumbnail.kt").readText().contains("lyrics = settings.lyrics.copy(enabled = false)"))
    }
}
