package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The import path the app runs (AveeFullVizArchive.importStream) and the
 * settings it produces. The founder's exem.viz and visualizer_19(2).viz both
 * import through this code (52 and 29 compositions, checked 22/11/2026);
 * they are not committed as fixtures because of their size (~6 MB each).
 */
class AveeVizImportFlowTest {
    private fun viz(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private val scene = """
    {"objType":"Root","ver":10,"compositions":[
      {"elements":[
        {"objType":"PixelEffect","visible":{"v":1},"TargetImage":{"v":"composition:1"},
         "amount":{"v":"Constant 0.7 0.5"}}]},
      {"elements":[
        {"objType":"Image","visible":{"v":1},"customImage":{"v":"12"}}]}
    ]}
    """.trimIndent().toByteArray()

    @Test fun importStoresTheSceneAndEveryEntry() {
        val tmp = kotlin.io.path.createTempDirectory("viz").toFile()
        try {
            val result = AveeFullVizArchive.importStream(
                viz("scene.json" to scene, "12" to ByteArray(64) { it.toByte() },
                    "visualizer_88.json" to "{}".toByteArray()).inputStream(),
                File(tmp, "root"), File(tmp, "cache").apply { mkdirs() })
            assertEquals(2, result.compositionCount)
            assertEquals(2, result.elementCount)
            assertEquals(3, result.archiveEntries)
            assertTrue(result.graphEditable)
            assertTrue(result.sceneFile.isFile)
            assertEquals(String(scene), result.sceneFile.readText())
            // Temporary folder is moved, never left behind in the cache.
            assertEquals(0, File(tmp, "cache").listFiles()!!.size)
        } finally { tmp.deleteRecursively() }
    }

    @Test fun archiveWithoutSceneIsRejectedAndCleanedUp() {
        val tmp = kotlin.io.path.createTempDirectory("viz").toFile()
        try {
            val error = runCatching {
                AveeFullVizArchive.importStream(viz("12" to ByteArray(4)).inputStream(),
                    File(tmp, "root"), File(tmp, "cache").apply { mkdirs() })
            }.exceptionOrNull()
            assertEquals("O .viz não contém scene.json.", error?.message)
            assertEquals(0, File(tmp, "cache").listFiles()!!.size)
        } finally { tmp.deleteRecursively() }
    }

    @Test fun importTurnsOnTheRealRendererAndGpu() {
        val after = AveeVizImportSettings.afterImport(VisualizerSettings(),
            "/data/scene.json", null, null)
        assertEquals(StudioScene.REFERENCE, after.scene)
        assertTrue("imported layers must go through the composition renderer",
            after.nativeVizPreviewEnabled)
        assertTrue("the composition renderer only exists on the GPU path",
            after.gpuPreviewEnabled)
        assertEquals("/data/scene.json", after.referenceScenePath)
        assertEquals(0, after.nativeVizPreviewComposition)
        assertEquals(0, after.nativeVizDebugMode)
        assertEquals("", after.referenceSceneEditsPath)
    }
}
