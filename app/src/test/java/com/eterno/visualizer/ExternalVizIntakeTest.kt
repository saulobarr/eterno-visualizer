package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ExternalVizIntakeTest {
    private val viewAction = ExternalVizIntake.ACTION_VIEW
    private val sendAction = ExternalVizIntake.ACTION_SEND

    @Test fun viewTakesDataUri() {
        assertEquals("content://downloads/42",
            ExternalVizIntake.candidate(viewAction, "content://downloads/42", null))
    }

    @Test fun sendTakesStreamUri() {
        assertEquals("content://chat/files/tema.viz",
            ExternalVizIntake.candidate(sendAction, null, "content://chat/files/tema.viz"))
    }

    @Test fun fileSchemeAndOtherActionsAreIgnored() {
        assertNull(ExternalVizIntake.candidate(viewAction, "file:///sdcard/a.viz", null))
        assertNull(ExternalVizIntake.candidate(viewAction, "https://x.com/a.viz", null))
        assertNull(ExternalVizIntake.candidate("android.intent.action.MAIN", "content://a", null))
        assertNull(ExternalVizIntake.candidate(null, null, null))
        assertNull(ExternalVizIntake.candidate(sendAction, "content://a", null))
    }

    @Test fun zipHeaderIsRequired() {
        assertTrue(ExternalVizIntake.looksLikeZip(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertFalse(ExternalVizIntake.looksLikeZip(byteArrayOf(0x50, 0x4B, 0x05, 0x06)))
        assertFalse(ExternalVizIntake.looksLikeZip("ID3\u0004".toByteArray()))
        assertFalse(ExternalVizIntake.looksLikeZip(byteArrayOf(0x50, 0x4B, 0x03, 0x04), length = 3))
        assertFalse(ExternalVizIntake.looksLikeZip(ByteArray(0)))
    }

    @Test fun realVizSamplesInRepositoryAreZip() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }
            .firstOrNull { File(it, "exem.viz").isFile } ?: return
        for (name in listOf("exem.viz", "visualizer_19(2).viz")) {
            val file = File(root, name)
            if (!file.isFile) continue
            val header = file.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
            assertTrue(name, ExternalVizIntake.looksLikeZip(header))
        }
    }

    @Test fun projectNameComesFromFileName() {
        assertEquals("meu tema", ExternalVizIntake.projectNameFor("meu tema.viz"))
        assertEquals("visualizer_19(2)", ExternalVizIntake.projectNameFor("visualizer_19(2).viz"))
        assertEquals("X", ExternalVizIntake.projectNameFor("/storage/emulated/0/Download/X.VIZ"))
        assertEquals("Tema .viz", ExternalVizIntake.projectNameFor(null))
        assertEquals("Tema .viz", ExternalVizIntake.projectNameFor("  .viz "))
        assertEquals(40, ExternalVizIntake.projectNameFor("a".repeat(80) + ".viz").length)
    }
}
