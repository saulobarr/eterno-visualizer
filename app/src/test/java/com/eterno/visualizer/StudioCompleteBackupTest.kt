package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Complete backup (1.63.0): projects travel between the stable/Alpha/Beta
 * packages with their songs and images embedded, so nothing is lost when an
 * old install cannot be updated in place.
 */
class StudioCompleteBackupTest {
    private fun snapshot(): String = JSONObject().apply {
        put("version", 3)
        put("scene", "COVER")
        put("palette", "NEON")
        put("layers", JSONArray())
        put("drawOrder", JSONArray())
        put("centerLogoUri", "content://media/external/images/10")
        put("backgroundImageUri", "content://media/external/images/11")
        put("cover", JSONObject().put(
            "bgMediaUri", "content://media/external/video/12"))
        put("elements", JSONArray().put(JSONObject()
            .put("key", "el1")
            .put("imageUri", "file:///data/data/com.eterno.visualizer.beta" +
                "/files/backup_media/x/0001.png")))
        put("lyrics", JSONObject().put("style", JSONObject()
            .put("fontPath", "/data/data/com.eterno.visualizer.beta/files/fonts/f.ttf")))
        put("referenceScenePath",
            "/data/data/com.eterno.visualizer.beta/files/avee_scene_archives/abc")
        put("centerText", "SAULO SONGS")
    }.toString()

    private val filesDir = "/data/data/com.eterno.visualizer.beta/files"

    @Test fun exportReplacesEveryMediaReferenceWithToken() {
        val registered = mutableListOf<String>()
        val rewritten = StudioCompleteBackupFormat.rewriteForExport(
            snapshot(), filesDir) { source, form, _ ->
            registered += "$form|$source"
            StudioCompleteBackupFormat.tokenFor("media/000${registered.size}.bin")
        }
        assertFalse(rewritten.contains("content://"))
        assertFalse(rewritten.contains(filesDir))
        assertTrue(rewritten.contains("SAULO SONGS"))
        // logo, cover, bg video, element image, font, .viz scene folder
        assertEquals(6, registered.size)
        assertTrue(registered.any { it.startsWith("path|") && it.endsWith("f.ttf") })
    }

    @Test fun unembeddableMediaIsBlankedNotKeptDead() {
        val rewritten = StudioCompleteBackupFormat.rewriteForExport(
            snapshot(), filesDir) { _, _, label ->
            if (label.contains(".viz")) null
            else StudioCompleteBackupFormat.tokenFor("media/0001.bin")
        }
        val json = JSONObject(rewritten)
        assertEquals("", json.optString("referenceScenePath"))
    }

    @Test fun importRestoresReferencesAndWarnsAboutMissingMedia() {
        val exported = StudioCompleteBackupFormat.rewriteForExport(
            snapshot(), filesDir) { source, _, _ ->
            when {
                source.endsWith("10") ->
                    StudioCompleteBackupFormat.tokenFor("media/0001.png")
                else -> StudioCompleteBackupFormat.tokenFor("media/0002.bin")
            }
        }
        val (restored, warnings) = StudioCompleteBackupFormat.rewriteForImport(
            exported, "Meu projeto") { entry ->
            if (entry == "media/0001.png")
                "file:///data/data/com.eterno.visualizer/files/backup_media/y/0001.png"
            else null
        }
        val json = JSONObject(restored)
        assertTrue(json.optString("centerLogoUri").contains("backup_media"))
        assertEquals("", json.optString("backgroundImageUri"))
        assertTrue(warnings.isNotEmpty())
        assertTrue(warnings.all { it.contains("Meu projeto") })
    }

    @Test fun manifestRoundTripKeepsProjectsMediaAndWarnings() {
        val manifest = CompleteBackupManifest(
            projects = listOf(CompleteBackupProject(
                "Funk pesado", "musica.mp3", "media/0001.mp3", snapshot())),
            media = listOf(CompleteBackupMedia(
                "media/0001.mp3", "uri", "musica.mp3", 1234L)),
            warnings = listOf("Projeto \"X\": cena .viz não incluída.")
        )
        val decoded = StudioCompleteBackupFormat.decodeManifest(
            StudioCompleteBackupFormat.encodeManifest(manifest))
        assertEquals(1, decoded.projects.size)
        assertEquals("Funk pesado", decoded.projects[0].name)
        assertEquals("media/0001.mp3", decoded.projects[0].audioEntry)
        assertEquals(1234L, decoded.media[0].sizeBytes)
        assertEquals(1, decoded.warnings.size)
    }

    @Test fun archiveRoundTripExtractsMediaBytes() {
        val dir = Files.createTempDirectory("eterno-backup-test").toFile()
        try {
            val song = File(dir, "song.mp3").apply { writeBytes(ByteArray(2048) { 7 }) }
            val manifest = CompleteBackupManifest(
                projects = listOf(CompleteBackupProject(
                    "Projeto", "song.mp3", "media/0001.mp3", snapshot())),
                media = listOf(CompleteBackupMedia(
                    "media/0001.mp3", "uri", "song.mp3", song.length())),
                warnings = emptyList()
            )
            val bytes = ByteArrayOutputStream().also { out ->
                StudioCompleteBackupFormat.writeArchive(
                    out, manifest, mapOf("media/0001.mp3" to song))
            }.toByteArray()
            val extractDir = File(dir, "out").apply { mkdirs() }
            val (decoded, extracted) = StudioCompleteBackupFormat.readArchive(
                ByteArrayInputStream(bytes), extractDir)
            assertEquals("Projeto", decoded.projects[0].name)
            assertEquals(2048L, extracted.getValue("media/0001.mp3").length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun pathTraversalEntryIsRejected() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("../evil.txt"))
                zip.write(1)
                zip.closeEntry()
            }
        }.toByteArray()
        val dir = Files.createTempDirectory("eterno-backup-evil").toFile()
        try {
            assertThrowsIllegalArgument {
                StudioCompleteBackupFormat.readArchive(ByteArrayInputStream(bytes), dir)
            }
            assertFalse(File(dir.parentFile, "evil.txt").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun archiveWithoutManifestIsRejected() {
        val bytes = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                zip.putNextEntry(ZipEntry("media/0001.mp3"))
                zip.write(1)
                zip.closeEntry()
            }
        }.toByteArray()
        val dir = Files.createTempDirectory("eterno-backup-nomanifest").toFile()
        try {
            assertThrowsIllegalArgument {
                StudioCompleteBackupFormat.readArchive(ByteArrayInputStream(bytes), dir)
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun settingsOnlyBackupV1StillDecodes() {
        // Backups exported by older versions must keep restoring.
        val encoded = StudioBackupFormat.encode(listOf(
            StudioBackupEntry("Antigo", snapshot(), "musica.mp3")))
        val decoded = StudioBackupFormat.decode(encoded)
        assertEquals("Antigo", decoded[0].name)
        assertEquals("musica.mp3", decoded[0].audioName)
    }

    @Test fun restoredAudioUriIsAcceptedAndForeignFileUriIsNot() {
        assertTrue(StudioProjectLibrary.isStoredAudioUri(
            "content://media/external/audio/5"))
        assertTrue(StudioProjectLibrary.isStoredAudioUri(
            "file:///data/data/com.eterno.visualizer/files/backup_media/x/0001.mp3"))
        assertFalse(StudioProjectLibrary.isStoredAudioUri("file:///sdcard/musica.mp3"))
        assertFalse(StudioProjectLibrary.isStoredAudioUri("https://example.com/a.mp3"))
        assertFalse(StudioProjectLibrary.isStoredAudioUri(null))
    }

    private fun assertThrowsIllegalArgument(action: () -> Unit) {
        try {
            action()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // Correct: rejected before anything is imported.
        }
    }
}
