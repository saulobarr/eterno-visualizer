package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioArtColorsTest {
    @Test fun normalizedHexAcceptsOptionalHashAndLowercase() {
        assertEquals("#B5A1FF", StudioHex.normalize(" b5a1ff "))
        assertEquals("#00FF88", StudioHex.normalize("#00fF88"))
    }

    @Test fun invalidHexRejectedWithoutExceptions() {
        for (text in listOf("", "#12345", "#12345678", "#12ZZ34", "blue", "# #0000")) {
            assertNull(StudioHex.normalize(text))
        }
    }

    @Test fun fallbackPreservesValidDefault() {
        assertEquals("#00C0DE", StudioHex.safe("not-a-color", "#00C0DE"))
    }

    @Test fun oldSettingsStillUseCuratedColors() {
        val original = VisualizerSettings(palette = SpectrumPalette.EMBER)
        val colors = original.artPalette()
        assertEquals(original.palette.top, colors.top)
        assertEquals(original.palette.middle, colors.middle)
        assertEquals(original.palette.bottom, colors.bottom)
    }

    @Test fun solidColorIsAppliedToAllThreeStops() {
        val settings = VisualizerSettings(
            colorMode = StudioColorMode.SOLID, customColorMiddle = "#2766AA"
        )
        val colors = settings.artPalette()
        assertEquals(colors.top, colors.middle)
        assertEquals(colors.bottom, colors.middle)
        assertEquals("#2766AA", StudioHex.encode(colors.middle))
    }

    @Test fun gradientStopsAreIndependent() {
        val settings = VisualizerSettings(
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#102030",
            customColorMiddle = "#405060",
            customColorBottom = "#708090"
        )
        val colors = settings.artPalette()
        assertEquals("#102030", StudioHex.encode(colors.top))
        assertEquals("#405060", StudioHex.encode(colors.middle))
        assertEquals("#708090", StudioHex.encode(colors.bottom))
    }

    @Test fun serializationPreservesCustomColorsAndMode() {
        val selected = VisualizerSettings(
            colorMode = StudioColorMode.GRADIENT,
            customColorTop = "#1A2B3C",
            customColorMiddle = "#4D5E6F",
            customColorBottom = "#7A8B9C"
        )
        val restored = VisualizerProjectStore.deserialize(VisualizerProjectStore.serialize(selected))
        assertEquals(selected.colorMode, restored.colorMode)
        assertEquals(selected.customColorTop, restored.customColorTop)
        assertEquals(selected.customColorMiddle, restored.customColorMiddle)
        assertEquals(selected.customColorBottom, restored.customColorBottom)
    }

    @Test fun malformedSavedColorsFallbackIndividually() {
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(VisualizerSettings())).apply {
            put("colorMode", "GRADIENT")
            put("customColorTop", "bad")
            put("customColorMiddle", "#112233")
            put("customColorBottom", "#000000FF")
        }
        val restored = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(StudioColorMode.GRADIENT, restored.colorMode)
        assertEquals("#EBDBFF", restored.customColorTop)
        assertEquals("#112233", restored.customColorMiddle)
        assertEquals("#59D8FF", restored.customColorBottom)
    }

    @Test fun oldSerializedProjectDefaultsToPreset() {
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(VisualizerSettings()))
        json.remove("colorMode")
        json.remove("customColorTop")
        json.remove("customColorMiddle")
        json.remove("customColorBottom")
        val restored = VisualizerProjectStore.deserialize(json.toString())
        assertEquals(StudioColorMode.PRESET, restored.colorMode)
    }

    @Test fun portableBackupPreservesNewSettings() {
        val original = VisualizerProjectStore.serialize(VisualizerSettings(
            colorMode = StudioColorMode.SOLID, customColorMiddle = "#010203"))
        val raw = StudioBackupFormat.encode(listOf(StudioBackupEntry("Arte", original, null)))
        val restored = StudioBackupFormat.decode(raw).single()
        val settings = VisualizerProjectStore.deserialize(restored.settingsJson)
        assertEquals(StudioColorMode.SOLID, settings.colorMode)
        assertEquals("#010203", settings.customColorMiddle)
    }
}
