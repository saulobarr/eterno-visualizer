package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class EternoExportPresetsTest {
    @Test fun userPresetsRoundTripThroughStorage() {
        val presets = listOf(
            EternoExportPreset("user_1", "Meu 4K", size = ExportSize.LANDSCAPE_2160,
                fps = 30, codec = ExportCodec.HEVC, quality = ExportQuality.MAX,
                manualBitrateMbps = 60, audioKbps = 256,
                rateMode = ExportRateMode.CBR, gopSeconds = 2,
                encoderName = "c2.mtk.hevc.encoder"),
            EternoExportPreset("user_2", "H.263 pequeno", codec = ExportCodec.H263,
                customWidth = 176, customHeight = 144, audio = false)
        )
        assertEquals(presets, EternoExportPresets.decode(EternoExportPresets.encode(presets)))
    }

    @Test fun corruptOrHostileStorageIsIgnored() {
        assertTrue(EternoExportPresets.decode(null).isEmpty())
        assertTrue(EternoExportPresets.decode("not json").isEmpty())
        // Odd custom size and unknown codec are dropped, the valid one survives.
        val mixed = """[{"id":"a","name":"x","size":"PORTRAIT_1080","fps":30,"codec":"AVC",
            "width":1081,"height":1920},
            {"id":"b","name":"y","size":"PORTRAIT_1080","fps":30,"codec":"NOPE"},
            {"id":"c","name":"ok","size":"SQUARE_1080","fps":60,"codec":"AVC"}]"""
        val decoded = EternoExportPresets.decode(mixed)
        assertEquals(listOf("c"), decoded.map { it.id })
    }

    @Test fun builtInPresetsAreValidExportOptions() {
        val ids = EternoExportPresets.builtIn.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals("social_1080_30", ids.first())
        for (p in EternoExportPresets.builtIn) {
            val options = EternoExportOptions(size = p.size, fps = p.fps,
                bitrateMbps = p.bitrateMbps, exportAudio = p.audio,
                audioBitrateKbps = p.audioKbps, endMs = 5_000L, codec = p.codec)
            assertEquals(p.width, options.plan().outputWidth)
        }
    }
}
