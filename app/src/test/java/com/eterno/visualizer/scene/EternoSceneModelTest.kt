package com.eterno.visualizer.scene

import org.junit.Assert.*
import org.junit.Test

class EternoSceneModelTest {
    private fun scene() = EternoScene()
        .add(SceneLayer("a", "Espectro", SceneLayerKind.SPECTRUM))
        .add(SceneLayer("b", "Capa", SceneLayerKind.IMAGE))
        .add(SceneLayer("c", "Brilho", SceneLayerKind.EFFECT))

    @Test fun addRemoveReplace() {
        val s = scene()
        assertEquals(listOf("a", "b", "c"), s.layers.map { it.id })
        assertEquals(listOf("a", "c"), s.remove("b").layers.map { it.id })
        assertFalse(s.replace(s.layer("a")!!.copy(visible = false)).layer("a")!!.visible)
        assertThrows(IllegalArgumentException::class.java) { s.add(SceneLayer("a", "x", SceneLayerKind.TEXT)) }
    }

    @Test fun duplicateGoesRightAboveWithFreshIdAndName() {
        val s = scene().duplicate("a")
        assertEquals(4, s.layers.size)
        val copy = s.layers[1]
        assertNotEquals("a", copy.id)
        assertEquals("Espectro cópia", copy.name)
        assertEquals(s.layer("a")!!.params, copy.params)
        assertSame(scene().layers.size, scene().duplicate("missing").layers.size)
    }

    @Test fun moveClampsIndex() {
        assertEquals(listOf("b", "c", "a"), scene().move("a", 99).layers.map { it.id })
        assertEquals(listOf("c", "a", "b"), scene().move("c", -5).layers.map { it.id })
    }

    @Test fun nextIdIsUnused() {
        val s = EternoScene().add(SceneLayer("layer-1", "x", SceneLayerKind.TEXT))
        assertEquals("layer-2", s.nextId())
    }

    @Test fun everyKindHasDefaultsInsideTheirRange() {
        for (kind in SceneLayerKind.values()) {
            val params = SceneParams.defaults(kind)
            assertTrue(kind.name, params.keys.containsAll(listOf("x", "y", "scale", "rotation", "opacity")))
            for ((id, p) in params) assertTrue("$kind.$id", p.base in p.min..p.max)
        }
        for ((id, p) in SceneParams.camera()) assertTrue(id, p.base in p.min..p.max)
    }
}
