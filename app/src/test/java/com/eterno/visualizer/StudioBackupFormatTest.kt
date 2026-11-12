package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioBackupFormatTest {
    private fun snapshot(): String = JSONObject().apply {
        put("version", 3)
        put("scene", "CLASSIC")
        put("palette", "NEON")
        put("layers", JSONArray())
        put("drawOrder", JSONArray())
    }.toString()

    @Test fun backupRoundTripRetainsSettingsAndName() {
        val original = StudioBackupEntry("  Meu   Projeto  ", snapshot(), "música.mp3")
        val encoded = StudioBackupFormat.encode(listOf(original))
        val decoded = StudioBackupFormat.decode(encoded)
        assertEquals(1, decoded.size)
        assertEquals("Meu Projeto", decoded[0].name)
        assertEquals("música.mp3", decoded[0].audioName)
        assertEquals(JSONObject(snapshot()).toString(), JSONObject(decoded[0].settingsJson).toString())
    }

    @Test fun exportDoesNotIncludeSourceUriField() {
        val encoded = StudioBackupFormat.encode(listOf(
            StudioBackupEntry("Sem áudio", snapshot(), "nome-de-musica.mp3")
        ))
        assertFalse(encoded.contains("audioUri"))
        assertTrue(encoded.contains("nome-de-musica.mp3"))
    }

    @Test fun otherBackupFormatsAreRejected() {
        val source = StudioBackupFormat.encode(listOf(
            StudioBackupEntry("Teste", snapshot(), null)
        ))
        val altered = JSONObject(source).put("format", "foreign-app-backup").toString()
        assertThrowsIllegalArgument { StudioBackupFormat.decode(altered) }
    }

    @Test fun corruptedJsonIsRejected() {
        assertThrowsIllegalArgument { StudioBackupFormat.decode("Isso não é JSON") }
    }

    @Test fun absentVisualLayersAreRejected() {
        val bad = JSONObject(snapshot()).apply { remove("layers") }
        assertThrowsIllegalArgument {
            StudioBackupFormat.encode(listOf(StudioBackupEntry("Quebrado", bad.toString(), null)))
        }
    }

    @Test fun emptyBackupCannotBeExported() {
        assertThrowsIllegalArgument { StudioBackupFormat.encode(emptyList()) }
    }

    @Test fun hugeUntrustedFileIsRejected() {
        assertThrowsIllegalArgument {
            StudioBackupFormat.decode("X".repeat(StudioBackupFormat.MAX_BYTES + 1))
        }
    }

    @Test fun excessiveProjectEntriesAreRejected() {
        val examples = List(61) { StudioBackupEntry("Project", snapshot(), null) }
        assertThrowsIllegalArgument { StudioBackupFormat.encode(examples) }
    }

    @Test fun unsupportedSnapshotVersionIsRejected() {
        val changed = JSONObject(snapshot()).put("version", 99).toString()
        assertThrowsIllegalArgument {
            StudioBackupFormat.encode(listOf(StudioBackupEntry("Futuro", changed, null)))
        }
    }

    private fun assertThrowsIllegalArgument(action: () -> Unit) {
        try {
            action()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // Correct: rejected before any data can be imported.
        }
    }
}
