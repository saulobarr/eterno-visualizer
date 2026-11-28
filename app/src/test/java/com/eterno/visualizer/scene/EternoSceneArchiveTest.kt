package com.eterno.visualizer.scene

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EternoSceneArchiveTest {
    private fun tmp() = kotlin.io.path.createTempDirectory("eterno").toFile()

    @Test fun writeThenReadRoundTrip() {
        val dir = tmp()
        try {
            val scene = SceneTemplates.starter().let { s -> s.replace(s.layer("layer-2")!!.withText("image", "capa.png")) }
            val png = ByteArray(1000) { (it * 7).toByte() }
            val out = ByteArrayOutputStream()
            EternoSceneArchive.write(scene, mapOf("capa.png" to png), out)
            val file = EternoSceneArchive.read(out.toByteArray().inputStream(), dir)
            assertEquals(scene, file.scene)
            assertArrayEquals(png, file.assets.getValue("capa.png").readBytes())
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsArchiveWithoutScene() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { it.putNextEntry(ZipEntry("assets/x.png")); it.write(1); it.closeEntry() }
        val e = runCatching { EternoSceneArchive.read(out.toByteArray().inputStream(), tmp()) }.exceptionOrNull()
        assertEquals("O arquivo .eterno não contém scene.json.", e?.message)
    }

    @Test fun entryNamesNeverBecomePaths() {
        val root = tmp()
        try {
            val dir = File(root, "assets").apply { mkdirs() }
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("scene.json")); zip.write(EternoSceneCodec.encode(EternoScene()).toByteArray()); zip.closeEntry()
                zip.putNextEntry(ZipEntry("assets/../../evil.sh")); zip.write(byteArrayOf(1, 2)); zip.closeEntry()
                zip.putNextEntry(ZipEntry("../outside.txt")); zip.write(byteArrayOf(3)); zip.closeEntry()
            }
            val file = EternoSceneArchive.read(out.toByteArray().inputStream(), dir)
            val stored = file.assets.getValue("../../evil.sh")
            assertEquals(dir.canonicalFile, stored.canonicalFile.parentFile)
            assertEquals(listOf("assets"), root.list()!!.toList())   // nothing written outside
            assertEquals(1, dir.list()!!.size)
        } finally { root.deleteRecursively() }
    }

    @Test fun starterTemplateReactsToMusic() {
        val s = SceneTemplates.starter()
        assertEquals(listOf(SceneLayerKind.SPECTRUM, SceneLayerKind.IMAGE, SceneLayerKind.EFFECT), s.layers.map { it.kind })
        val reactive = s.layers.flatMap { it.params.values } + s.camera.values
        assertTrue(reactive.count { it.reaction != null } >= 3)
        val loud = object : SceneMusic {
            override fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float) = 1f
        }
        val spectrum = s.layers[0]
        assertTrue(SceneEvaluator.value(spectrum.param("height")!!, 0, loud) >
            SceneEvaluator.value(spectrum.param("height")!!, 0, SceneMusic.Silent))
    }
}
