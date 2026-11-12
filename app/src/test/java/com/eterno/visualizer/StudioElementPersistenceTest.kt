package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class StudioElementPersistenceTest {
    @Test fun allElevenKindsAreDefinedWithoutPlaceholderRenames() {
        assertEquals(11, NativeElementKind.values().size)
        assertEquals("3DBOX", NativeElementKind.BOX3D.displayName)
    }

    @Test fun editableElementsRoundTripWithinVersionThree() {
        var project = CompositionProject().addElement(NativeElementKind.IMAGE)
            .addElement(NativeElementKind.BOX3D)
            .addElement(NativeElementKind.AUDIOPROVIDER)
        val first = project.elements.first().copy(
            imageUri = "content://media/external/images/media/1",
            content = "visualizer")
        project = project.withElement(first)
        val restored = VisualizerProjectStore.deserialize(
            VisualizerProjectStore.serialize(VisualizerSettings(composition = project)))
        assertEquals(project.elements, restored.composition.elements)
        assertEquals(project.orderedVisualKeys(), restored.composition.orderedVisualKeys())
        assertTrue(restored.composition.elements.any { it.kind == NativeElementKind.BOX3D })
    }

    @Test fun legacyProjectsHaveNoNativeElements() {
        val empty = VisualizerProjectStore.serialize(VisualizerSettings())
        val restored = VisualizerProjectStore.deserialize(empty)
        assertTrue(restored.composition.elements.isEmpty())
    }

    @Test fun maliciousArbitraryImageUriNotRestored() {
        val original = VisualizerSettings(composition = CompositionProject()
            .addElement(NativeElementKind.IMAGE))
        val json = org.json.JSONObject(VisualizerProjectStore.serialize(original))
        val arr = json.getJSONArray("elements")
        arr.getJSONObject(0).put("imageUri", "/sdcard/untrusted.png")
        val restored = VisualizerProjectStore.deserialize(json.toString())
        assertEquals("", restored.composition.elements[0].imageUri)
    }
}
