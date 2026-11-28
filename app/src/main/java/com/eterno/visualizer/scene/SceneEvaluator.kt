package com.eterno.visualizer.scene

import com.eterno.visualizer.Automation
import com.eterno.visualizer.BeatSyncFrame
import com.eterno.visualizer.BeatSyncTimeline
import com.eterno.visualizer.MusicEventBus
import com.eterno.visualizer.MusicEventKind

/** Music levels at a media time. Implementations must be pure functions of [timeUs]. */
internal interface SceneMusic {
    fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float): Float

    /** No analysis yet: every reaction contributes 0. */
    object Silent : SceneMusic {
        override fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float) = 0f
    }
}

/**
 * Production music source: the offline BeatSync analysis. Events (kick, snare,
 * hat, drop, beat) use [MusicEventBus.envelope] with the reaction's own
 * attack/release, computed from event times, so seeking gives the same value
 * as playing in order. Not thread-safe (reuses buffers): one per render thread.
 */
internal class BeatSyncSceneMusic(
    private val bus: MusicEventBus,
    private val timeline: BeatSyncTimeline?
) : SceneMusic {
    private val frame = BeatSyncFrame()
    private val bands = FloatArray(64)
    private var bandsTimeUs = Long.MIN_VALUE

    override fun level(source: SceneSource, timeUs: Long, attackMs: Float, releaseMs: Float): Float {
        val t = timeUs.coerceAtLeast(0L)
        fun event(kind: MusicEventKind) = bus.envelope(kind, t,
            MusicEventBus.Response(attackMs.coerceAtLeast(0f), releaseMs.coerceAtLeast(1f)))
        return when (source) {
            SceneSource.NONE -> 0f
            SceneSource.KICK -> event(MusicEventKind.KICK)
            SceneSource.SNARE -> event(MusicEventKind.SNARE)
            SceneSource.HAT -> event(MusicEventKind.HAT)
            SceneSource.DROP -> event(MusicEventKind.DROP)
            SceneSource.BEAT -> event(MusicEventKind.BEAT)
            SceneSource.ENERGY -> bus.energy(t)
            SceneSource.BASS -> timeline?.let { it.sample(t, 1f, frame); frame.bass } ?: 0f
            SceneSource.MID -> band(t, 16, 40)
            SceneSource.HIGH -> band(t, 40, 64)
            SceneSource.TRACK_POSITION -> timeline?.durationUs?.takeIf { it > 0 }
                ?.let { (t.toDouble() / it).toFloat().coerceIn(0f, 1f) } ?: 0f
            SceneSource.TIME -> (t / 1_000_000.0).toFloat()
        }
    }

    private fun band(timeUs: Long, from: Int, to: Int): Float {
        val tl = timeline ?: return 0f
        if (bandsTimeUs != timeUs) { tl.sampleSpectrum(timeUs, bands); bandsTimeUs = timeUs }
        var sum = 0f
        for (i in from until to) sum += bands[i]
        return (sum / (to - from)).coerceIn(0f, 1f)
    }
}

/**
 * The single rule for every number in a scene:
 * value = clamp(keyframes-or-base + level × gain, min, max).
 */
internal object SceneEvaluator {
    fun value(p: SceneParam, timeUs: Long, music: SceneMusic): Float {
        val keyed = if (p.keys.isEmpty()) null
            else Automation.valueAt(p.keys, timeUs.coerceAtLeast(0L) / 1000L)
        val base = (keyed ?: p.base).finiteOr(0f)
        val r = p.reaction
        val reaction = if (r == null || r.source == SceneSource.NONE) 0f
            else music.level(r.source, timeUs, r.attackMs, r.releaseMs).finiteOr(0f) * r.gain.finiteOr(0f)
        val lo = minOf(p.min, p.max)
        val hi = maxOf(p.min, p.max)
        return (base + reaction).finiteOr(base).coerceIn(lo, hi)
    }

    fun layer(layer: SceneLayer, timeUs: Long, music: SceneMusic): Map<String, Float> =
        layer.params.mapValues { (_, p) -> value(p, timeUs, music) }

    fun camera(scene: EternoScene, timeUs: Long, music: SceneMusic): Map<String, Float> =
        scene.camera.mapValues { (_, p) -> value(p, timeUs, music) }

    private fun Float.finiteOr(fallback: Float) = if (isFinite()) this else fallback
}
