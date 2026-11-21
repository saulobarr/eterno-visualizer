package com.eterno.visualizer

import kotlin.math.max

/**
 * Feline Reborn · Rodada C: a tiny fingerprint of an analyzed track.
 *
 * Built once per import from the timeline the analyser already produces, never
 * per frame and never on the GL thread. Everything here is plain data, so the
 * decision can be tested without decoding audio.
 */
internal data class MusicProfile(
    val bpm: Float,
    /** Average section intensity 0..1 (falls back to bass on old caches). */
    val intensity: Float,
    /** Average low-band energy 0..1. */
    val bass: Float,
    val kicksPerSecond: Float,
    val drops: Int,
    val durationSec: Float
) {
    companion object {
        fun from(timeline: BeatSyncTimeline): MusicProfile {
            val n = timeline.timesUs.size
            val energy = if (timeline.intensity.size == n) timeline.intensity else timeline.bass
            var e = 0f
            var b = 0f
            for (i in 0 until n) {
                e += energy[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
                b += timeline.bass[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
            }
            val inv = if (n > 0) 1f / n else 0f
            val durationSec = max(timeline.durationUs / 1_000_000f, 0f)
            return MusicProfile(
                bpm = timeline.rhythm.bpm.takeIf { it.isFinite() }?.coerceIn(0f, 300f) ?: 0f,
                intensity = e * inv,
                bass = b * inv,
                kicksPerSecond =
                    if (durationSec > 1f) timeline.kickTimesUs.size / durationSec else 0f,
                drops = timeline.rhythm.dropTimesUs.size,
                durationSec = durationSec
            )
        }
    }
}

/**
 * Rodada C: chooses a template for a freshly imported track.
 *
 * Pure function of [MusicProfile]: the same audio always lands on the same look,
 * preview and export included, and the choice is exhaustively testable. It only
 * runs when the creator turns the switch on; otherwise nothing changes.
 */
internal object AutoPreset {
    data class Choice(
        val preset: StudioPreset,
        val accent: RebornAccent,
        /** Accent amount for the Reborn, or null to keep the template palette. */
        val accentMix: Float?,
        val reason: String
    )

    fun choose(p: MusicProfile): Choice = when {
        // Calm and sparse: the soft Aura ring reads better than a wall of bars.
        p.intensity < 0.30f && p.bpm in 1f..110f ->
            Choice(StudioPreset.AURA, RebornAccent.CYAN, null, "faixa calma")
        // Bass-driven edits: the Phonk pipeline exists for exactly this.
        p.bass >= 0.55f && p.intensity >= 0.50f ->
            Choice(StudioPreset.PHONK_PULSE, RebornAccent.BLOOD, null, "graves fortes")
        // Dense kicks or drops: the Reborn with a hot contrast stop.
        p.kicksPerSecond >= 1.8f || p.drops >= 2 ->
            Choice(StudioPreset.FELINE_REBORN, RebornAccent.MAGENTA, 0.35f, "muitos kicks")
        else -> Choice(StudioPreset.FELINE, RebornAccent.GOLD, null, "faixa equilibrada")
    }

    /** Applies the chosen template while keeping the creator's identity and switch. */
    fun apply(current: VisualizerSettings, choice: Choice): VisualizerSettings {
        val base = choice.preset.curatedFor(current)
        return if (base.scene == StudioScene.FELINE_REBORN && choice.accentMix != null)
            base.copy(rebornAccent = choice.accent, rebornAccentMix = choice.accentMix)
        else base
    }
}
