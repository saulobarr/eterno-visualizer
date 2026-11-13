package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ExportAudioSpoolTest {
    @Test fun spooledSamplesPreserveBytesWithoutStoringThemOnMetadata() {
        val file=File.createTempFile("eterno-test-aac-",".spool")
        val spool=ExportAudioSpool(file)
        val one=byteArrayOf(1,2,3,4,5,6)
        val two=byteArrayOf(9,8,7,6)
        val a=spool.append(one,0L,0)
        val b=spool.append(two,24_000L,1)
        spool.finish()
        assertEquals(0L,a.offset)
        assertEquals(6L,b.offset)
        val reader=ExportAudioSpoolReader(file)
        val outputA=ByteArray(a.size)
        reader.data(a).get(outputA)
        assertArrayEquals(one,outputA)
        val outputB=ByteArray(b.size)
        reader.data(b).get(outputB)
        assertArrayEquals(two,outputB)
        reader.close()
        file.delete()
    }

    @Test fun rejectsOversizedPacketAndDiscardsTemporaryFile() {
        val file=File.createTempFile("eterno-test-invalid-",".spool")
        val spool=ExportAudioSpool(file)
        try {
            spool.append(ByteArray(2_097_153),0L,0)
            fail("oversized audio packet must be rejected")
        } catch (_:IllegalArgumentException) { }
        spool.discard()
        assertFalse(file.exists())
    }
}
