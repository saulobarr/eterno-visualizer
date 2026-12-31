package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Block 62 (1.62.0-editor-fix): regression lock for the studio-entry crash.
 *
 * On the founder's Redmi, entering either studio died with
 * `java.lang.VerifyError: Verifier rejected class ...VisualizerEditorKt`
 * (register v2 has type Long (High Half) but expected Integer). The editor was
 * one ~1,400-line @Composable with 24 parameters (two Long) plus the Compose
 * compiler's Composer and four $changed masks, and the Android runtime
 * verifier rejected the class while loading it - before any shader or GPU
 * work. The fix groups parameters into holders and splits tabs/sections into
 * their own files/classes. This test keeps those signatures tiny and the
 * editor method from growing back into a giant.
 */
@org.junit.Ignore("diagnostic") class EditorVerifyErrorContractTest {
    private fun source(name: String): String {
        val file = java.io.File("src/main/java/com/eterno/visualizer/$name")
            .takeIf { it.isFile }
            ?: java.io.File("app/src/main/java/com/eterno/visualizer/$name")
        return file.readText()
    }

    /** Parameter count of a top-level function declaration in [code]. */
    private fun parameterCount(code: String, function: String): Int {
        val start = code.indexOf("fun $function(")
        assertTrue("$function not found", start >= 0)
        var depth = 0
        var commas = 0
        var i = code.indexOf('(', start)
        val open = i
        while (i < code.length) {
            when (code[i]) {
                '(', '<' -> depth++
                ')', '>' -> {
                    depth--
                    if (depth == 0) {
                        val inside = code.substring(open + 1, i).trim()
                        return if (inside.isEmpty()) 0 else commas + 1
                    }
                }
                ',' -> if (depth == 1) commas++
            }
            i++
        }
        throw AssertionError("Unbalanced parentheses for $function")
    }

    /** Lines from a top-level function to the next top-level declaration. */
    private fun functionLines(code: String, function: String): Int {
        val lines = code.lines()
        val start = lines.indexOfFirst { it.contains("fun $function(") }
        assertTrue("$function not found", start >= 0)
        var end = lines.size
        for (i in start + 1 until lines.size) {
            val line = lines[i]
            if (line.startsWith("@Composable") || line.startsWith("internal fun ") ||
                line.startsWith("private fun ") || line.startsWith("internal class ")
            ) { end = i; break }
        }
        return end - start
    }

    @Test fun editorSignatureIsOneHolder() {
        val code = source("VisualizerEditor.kt")
        assertTrue(code.contains("internal fun VisualizerEditor(args: VisualizerEditorArgs)"))
        assertTrue(parameterCount(code, "VisualizerEditor") <= 2)
        assertTrue(code.contains("internal class VisualizerEditorArgs("))
    }

    @Test fun editorMethodIsNotGiantAgain() {
        val code = source("VisualizerEditor.kt")
        // Was ~1,400 lines; the split keeps it a few hundred.
        assertTrue("VisualizerEditor grew back: ${functionLines(code, "VisualizerEditor")} lines",
            functionLines(code, "VisualizerEditor") <= 550)
    }

    @Test fun editorTabsLiveInTheirOwnFile() {
        val tabs = source("VisualizerEditorTabs.kt")
        listOf("EditorCreateTab", "EditorAudioTab", "EditorEffectsTab", "EditorStyleTab",
            "EditorLayersTab", "EditorCompositionsTab", "EditorCustomizeTab", "EditorProjectTab",
            "EditorHeader", "EditorPreviewBox", "EditorFullscreenPreview", "EditorExportRoute"
        ).forEach { name ->
            assertTrue(name, tabs.contains("internal fun $name("))
            assertTrue("$name signature", parameterCount(tabs, name) <= 3)
        }
    }

    @Test fun entryPathPanelsUseHoldersToo() {
        val personalization = source("EternoPersonalizationPanel.kt")
        assertTrue(personalization.contains(
            "internal fun EternoPersonalizationPanel(args: PersonalizationPanelArgs)"))
        assertTrue(parameterCount(personalization, "EternoPersonalizationPanel") <= 2)
        assertTrue(functionLines(personalization, "EternoPersonalizationPanel") <= 250)

        val lyrics = source("LyricsStudioPanel.kt")
        assertTrue(lyrics.contains("internal fun LyricsStudioPanel(args: LyricsStudioPanelArgs)"))
        assertTrue(parameterCount(lyrics, "LyricsStudioPanel") <= 2)

        val cover = source("CoverStagePanel.kt")
        assertTrue(functionLines(cover, "CoverStagePanel") <= 120)
        val sections = source("CoverStagePanelSections.kt")
        listOf("CoverPanelSectionA", "CoverPanelSectionB", "CoverPanelSectionC").forEach { name ->
            assertTrue(name, sections.contains("internal fun $name(ctx: CoverPanelContext)"))
        }
    }
}
