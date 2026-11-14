package com.eterno.visualizer

import com.eterno.visualizer.render.AveeVizCircleGeometry
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Pure JVM tests for V2 Phase 0 build reproducibility and gradual refactor. */
class InfrastructureV2Phase0Test {
    private fun root():File {
        val here=File(".").canonicalFile
        return if(File(here,"README.md").isFile)here else File("..").canonicalFile
    }
    @Test fun officialGradleVersionAndPinPersistInRepo() {
        val base=root()
        val p=File(base,"gradle/wrapper/gradle-wrapper.properties").readText()
        assertTrue(p.contains("gradle-8.14.2-bin.zip"))
        assertTrue(p.contains("distributionSha256Sum=7197a12f450794931532469d4ff21a59ea2c1cd59a3ec3f89c035c3c420a6999"))
        assertTrue(File(base,"gradlew").isFile)
        assertTrue(File(base,"gradlew.bat").isFile)
        assertTrue(File(base,"gradle/wrapper/gradle-wrapper.jar").isFile)
        val workflow=File(base,".github/workflows/build.yml").readText()
        assertTrue(workflow.contains("./gradlew :app:testDebugUnitTest :app:assembleDebug"))
    }
    @Test fun androidResourcesRemainIndependentOfProjectSchema() {
        val base=root()
        val xml=File(base,"app/src/main/res/values/strings.xml").readText()
        val beta=File(base,"app/src/debug/res/values/strings.xml").readText()
        val manifest=File(base,"app/src/main/AndroidManifest.xml").readText()
        assertTrue(xml.contains("studio_render_experimental"))
        assertTrue(xml.contains("studio_composition_summary"))
        val panel=File(base,"app/src/main/java/com/eterno/visualizer/AveeCompositionsPanel.kt").readText()
        assertTrue(panel.contains("stringResource(R.string.studio_render_experimental)"))
        assertTrue(panel.contains("stringResource(R.string.studio_frame_inspector)"))
        assertTrue(beta.contains("Eterno Studio Beta"))
        assertTrue(manifest.contains("android:label=\"@string/app_name\""))
        assertTrue(manifest.contains("android:icon=\"@mipmap/ic_launcher\""))
        assertTrue(File(base,"ETERNO_STATE.md").isFile)
        assertTrue(File(base,"CHANGELOG.md").isFile)
    }
    @Test fun pureCircleGeometryIsImportedAcrossRenderPackage() {
        assertEquals(74f,AveeVizCircleGeometry.radiusPixels(400,700,.37f,.37f,1f),0.001f)
    }
}
