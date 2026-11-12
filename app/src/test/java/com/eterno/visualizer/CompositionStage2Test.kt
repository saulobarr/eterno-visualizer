package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CompositionStage2Test {
    @Test fun effectsAreUniqueAndOldLayersPreserved() {
        val project = CompositionProject().addEffect(EffectKind.HALO).addEffect(EffectKind.SHAPE)
        assertEquals(5, project.layers.size)
        assertEquals(2, project.effects.size)
        assertEquals("fx1", project.effects[0].key)
        assertEquals("fx2", project.effects[1].key)
        assertEquals(listOf("SPECTRUM", "PARTICLES", "TITLE", "fx1", "fx2"), project.orderedVisualKeys())
    }

    @Test fun renderingOrderMovesOnlySelectedKey() {
        val project = CompositionProject().addEffect(EffectKind.HALO)
        val moved = project.shift("fx1", -1)
        assertEquals(listOf("SPECTRUM", "PARTICLES", "fx1", "TITLE"), moved.orderedVisualKeys())
        assertEquals(project, project.shift("SPECTRUM", -1))
        assertEquals(project, project.shift("CAMERA", 1))
    }

    @Test fun deletingEffectAlsoRemovesOrderEntry() {
        val project = CompositionProject().addEffect(EffectKind.HALO).removeEffect("fx1")
        assertTrue(project.effects.isEmpty())
        assertFalse("fx1" in project.orderedVisualKeys())
    }

    @Test fun keyframesInterpolateAgainstBasePose() {
        val start = LayerConfig(LayerId.TITLE, x = -1f, scale = 1f, opacity = .25f)
        val end = start.copy(x = 1f, scale = 3f, opacity = .75f).keyframeAt(1000L)
        val combined = start.copy(keyframes = end.keyframes)
        val middle = combined.poseAt(500L)
        assertEquals(0f, middle.x, .0001f)
        assertEquals(2f, middle.scale, .0001f)
        assertEquals(.5f, middle.opacity, .0001f)
        assertEquals(-1f, combined.poseAt(0L).x, .0001f)
        assertEquals(1f, combined.poseAt(1500L).x, .0001f)
    }

    @Test fun recordingAtIntermediateTimePreservesVisiblePose() {
        val layer = LayerConfig(LayerId.SPECTRUM, x = 0f,
            keyframes = listOf(LayerKeyframe(1000L, LayerPose(x = 1f))))
        val before = layer.poseAt(500L)
        val withNewKeyframe = layer.keyframeAt(500L)
        assertEquals(before.x, withNewKeyframe.poseAt(500L).x, .00001f)
        assertEquals(2, withNewKeyframe.keyframes.size)
        assertEquals(2, withNewKeyframe.keyframeAt(500L).keyframes.size)
    }

    @Test fun editingNearPlayheadChangesKeyframeInsteadOfBase() {
        val original = LayerConfig(LayerId.SPECTRUM, x = -.5f).keyframeAt(1000L)
        val changed = original.editPoseNear(1000L) { it.copy(x = .9f) }
        assertEquals(-.5f, changed.x, .0001f)
        assertEquals(.9f, changed.poseAt(1000L).x, .0001f)
        val changedBase = changed.editPoseNear(500L) { it.copy(x = -.8f) }
        assertEquals(-.8f, changedBase.x, .0001f)
    }

    @Test fun audioRouteDoesNotDependOnLayerPosition() {
        val effect = CompositionProject().addEffect(EffectKind.HALO).effects.first()
        val route = effect.config.copy(audioRoute = AudioRoute.KICK, reactivity = 1f)
        assertEquals(0f, CompositionAudio.sample(route, bass = 1f, kick = 0f).total, .0001f)
        assertTrue(CompositionAudio.sample(route, bass = 0f, kick = 1f).total > .1f)
    }
}
