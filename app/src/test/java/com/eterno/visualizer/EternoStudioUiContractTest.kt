package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import java.io.File

@org.junit.Ignore("diagnosis")
class EternoStudioUiContractTest {
    private fun root():File {
        val here=File(".").canonicalFile
        return if(File(here,"README.md").isFile)here else File("..").canonicalFile
    }

    @Test fun dedicatedExportScreenHasNoModalDialogWrapper() {
        val editor=File(root(),"app/src/main/java/com/eterno/visualizer/VisualizerEditorTabs.kt").readText()
        val screen=File(root(),"app/src/main/java/com/eterno/visualizer/EternoExportDialog.kt").readText()
        assertTrue(editor.contains("EternoExportScreen("))
        assertTrue(screen.contains("internal fun EternoExportScreen("))
        assertFalse(screen.contains("Dialog(onDismissRequest"))
        assertTrue(screen.contains("fillMaxSize()"))
    }

    @Test fun themeAndIconsAreRepoOwned() {
        val root=root()
        val theme=File(root,"app/src/main/java/com/eterno/visualizer/ui/theme/Theme.kt")
        val palette=File(root,"app/src/main/java/com/eterno/visualizer/ui/theme/Color.kt")
        val vector=File(root,"app/src/main/res/drawable/ic_eterno_export.xml")
        assertTrue(theme.isFile)
        assertTrue(palette.isFile)
        assertTrue(vector.isFile)
        assertTrue(File(root,"app/src/main/AndroidManifest.xml").readText()
            .contains("android:theme=\"@style/EternoTheme\""))
    }
}
