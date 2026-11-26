package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AveeVizImportAutoPreviewTest {
    @Test
    fun importingVizSwitchesToReferenceAndEnablesNativePreview() {
        val initial = VisualizerSettings(
            scene = StudioScene.FELINE,
            nativeVizPreviewEnabled = false,
            nativeVizPreviewComposition = 3,
            nativeVizDebugMode = 2
        )
        val updated = applyImportedVizSettings(
            current = initial,
            scenePath = "/data/user/0/com.eterno.visualizer/files/viz/scene.json",
            logoUri = "logo.png",
            nameArtUri = "name.png"
        )
        assertEquals(StudioScene.REFERENCE, updated.scene)
        assertTrue(updated.nativeVizPreviewEnabled)
        assertEquals(0, updated.nativeVizPreviewComposition)
        assertEquals(0, updated.nativeVizDebugMode)
        assertEquals("logo.png", updated.centerLogoUri)
        assertEquals("name.png", updated.profileNameImageUri)
    }
}
