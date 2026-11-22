package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * The .viz that ships in the APK is the original Avee project, not a recreation:
 * the asset must be a readable ZIP whose scene.json the native renderer can parse.
 * The removed Spectrum Premium scene must never come back by accident.
 */
class BundledAveeVizTest {
    private val assets = File("src/main/assets/avee")

    @Test fun theAppShipsTheOriginalViz() {
        val files = assets.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".viz", ignoreCase = true) }
        assertTrue("assets/avee precisa de pelo menos um .viz", files.isNotEmpty())
        files.forEach { file ->
            ZipFile(file).use { zip ->
                val scene = zip.getEntry("scene.json")
                assertTrue("${file.name} sem scene.json", scene != null)
                val json = zip.getInputStream(scene).bufferedReader().use { it.readText() }
                assertTrue("${file.name} não é uma cena Avee",
                    json.contains("\"objType\"") && json.contains("Root"))
                val graph = AveeCompositionGraph.parse(json)
                assertTrue("${file.name} sem composições", graph.compositions.isNotEmpty())
            }
        }
    }

    @Test fun theShippedVizKeepsItsOwnAssets() {
        val file = assets.resolve("exem.viz")
        assertTrue("o .viz embutido precisa estar no APK", file.isFile)
        ZipFile(file).use { zip ->
            // scene.json + the images the scene references.
            assertTrue("o .viz original traz as artes", zip.size() > 2)
        }
    }

    @Test fun anOldPremiumProjectOpensInFeline() {
        val json = VisualizerProjectStore.serialize(StudioPreset.FELINE.apply())
            .replace("\"scene\":\"FELINE\"", "\"scene\":\"SPECTRUM_PREMIUM\"")
        val restored = VisualizerProjectStore.deserialize(json)
        assertEquals(StudioScene.FELINE, restored.scene)
        assertTrue(StudioScene.values().none { it.name == "SPECTRUM_PREMIUM" })
        assertTrue(StudioPreset.values().none { it.name == "SPECTRUM_PREMIUM" })
    }
}
