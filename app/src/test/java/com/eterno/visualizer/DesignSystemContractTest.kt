package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Item 541: editor chrome takes colours from EternoColors, not literals. */
class DesignSystemContractTest {
    private val root = listOf("src/main/java/com/eterno/visualizer", "app/src/main/java/com/eterno/visualizer")
        .map(::File).first { it.isDirectory }

    /** Visual identity colours (template palettes, thumbnails, brand art) that stay literal. */
    private val allowed = mapOf(
        "StudioWorkspace.kt" to 10,      // per-template accent colours and card art
        "MainActivity.kt" to 4,          // brand gradient art on the home screen (until item 542)
        "CrimsonStudioControls.kt" to 1, // Crimson template title colour
    )

    @Test fun editorChromeUsesTokens() {
        val chrome = listOf("VisualizerEditor.kt", "EternoPersonalizationPanel.kt", "MainActivity.kt",
            "StudioWorkspace.kt", "AveeCompositionsPanel.kt", "CrimsonStudioControls.kt", "EternoExportDialog.kt",
            "LyricsStudioPanel.kt", "LyricsLineEditor.kt", "EternoMainScreens.kt", "MusicScreen.kt",
            "ui/components/EternoAlive.kt")
        for (name in chrome) {
            val count = Regex("""Color\(0x""").findAll(File(root, name).readText()).count()
            val max = allowed[name] ?: 0
            assertTrue("$name has $count colour literals (max $max): use EternoColors", count <= max)
        }
    }
}
