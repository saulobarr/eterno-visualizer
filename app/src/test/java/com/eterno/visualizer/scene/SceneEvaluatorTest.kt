package com.eterno.visualizer.scene

import com.eterno.visualizer.KeyEase
import com.eterno.visualizer.MusicEventBus
import com.eterno.visualizer.ParamKey
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin

class SceneEvaluatorTest {
    /** Deterministic fake: a level that depends only on time and source. */
    private val fake = object : SceneMusic {
        override fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float): Float =
            if (source == SceneSource.NONE) 0f else ((sin(timeUs / 1e5) + 1) / 2).toFloat()
    }
    private val constant = { v: Float -> object : SceneMusic {
        override fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float) = v
    } }

    @Test fun noMusicMeansBaseValues() {
        val p = SceneParam(.4f, 0f, 1f, SceneReaction(SceneSource.KICK, gain = 1f))
        assertEquals(.4f, SceneEvaluator.value(p, 1_000_000, SceneMusic.Silent), 0f)
        // Real adapter with no analysis loaded: also silent, never crashes.
        val empty = BeatSyncSceneMusic(MusicEventBus.empty(), null)
        for (s in SceneSource.values().filter { it != SceneSource.TIME })
            assertEquals(s.name, 0f, empty.level(s, 2_000_000, 8f, 220f), 1e-6f)
    }

    @Test fun reactionAddsLevelTimesGainAndIsClamped() {
        val p = SceneParam(.5f, 0f, 1f, SceneReaction(SceneSource.BASS, gain = .2f))
        assertEquals(.6f, SceneEvaluator.value(p, 0, constant(.5f)), 1e-6f)
        val loud = p.copy(reaction = SceneReaction(SceneSource.BASS, gain = 10f))
        assertEquals(1f, SceneEvaluator.value(loud, 0, constant(1f)), 0f)
        val negative = p.copy(reaction = SceneReaction(SceneSource.BASS, gain = -10f))
        assertEquals(0f, SceneEvaluator.value(negative, 0, constant(1f)), 0f)
    }

    @Test fun keyframesReplaceBase() {
        val p = SceneParam(.1f, 0f, 1f, keys = listOf(
            ParamKey(0, 0f, KeyEase.LINEAR), ParamKey(1000, 1f, KeyEase.LINEAR)))
        assertEquals(.5f, SceneEvaluator.value(p, 500_000, SceneMusic.Silent), 1e-3f)
        assertEquals(1f, SceneEvaluator.value(p, 5_000_000, SceneMusic.Silent), 1e-6f)
    }

    @Test fun evaluationOrderDoesNotMatter() {
        val p = SceneParam(.2f, 0f, 2f, SceneReaction(SceneSource.KICK, gain = .7f),
            keys = listOf(ParamKey(0, .2f), ParamKey(3000, .9f)))
        val times = (0..300).map { it * 16_667L }
        val forward = times.associateWith { SceneEvaluator.value(p, it, fake) }
        val shuffled = times.shuffled(java.util.Random(7)).associateWith { SceneEvaluator.value(p, it, fake) }
        assertEquals(forward, shuffled)
    }

    @Test fun nonFiniteInputsNeverLeak() {
        val p = SceneParam(.3f, 0f, 1f, SceneReaction(SceneSource.HIGH, gain = 1f))
        assertEquals(.3f, SceneEvaluator.value(p, 0, constant(Float.NaN)), 0f)
        assertEquals(.3f, SceneEvaluator.value(p, 0, constant(Float.POSITIVE_INFINITY)), 0f)
        assertEquals(.5f, SceneEvaluator.value(SceneParam(.5f, 1f, 0f), 0, SceneMusic.Silent), 0f)
    }

    @Test fun trackPositionAndTimeSources() {
        val m = BeatSyncSceneMusic(MusicEventBus.empty(), null)
        assertEquals(2.5f, m.level(SceneSource.TIME, 2_500_000, 0f, 1f), 1e-6f)
        assertEquals(0f, m.level(SceneSource.TRACK_POSITION, 2_500_000, 0f, 1f), 0f)
    }
}
