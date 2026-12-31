package com.eterno.visualizer

/**
 * Founder test build (Eterno Teste Sync): AveePlayer-style audio only.
 * No kick list, beat grid, prediction or realtime beat analyzer reaches the
 * renderer. The PCM pass still extracts the spectrum/envelope at media time
 * (that is what makes preview and MP4 read the same sound), then every
 * discrete event is stripped before the timeline is published.
 */
internal object AveeSyncTest {
    val enabled: Boolean get() = BuildConfig.AVEE_SYNC_TEST

    fun controls(c: CoverStageControls, on: Boolean = enabled): CoverStageControls =
        if (!on) c else c.copy(
            reactMode = CoverReactMode.AVEE,
            reactBand = PunchBand.FULL,
            shakeTrigger = if (c.shakeTrigger == CoverShakeTrigger.OFF)
                CoverShakeTrigger.OFF else CoverShakeTrigger.KICK,
            shakeEvery = 1,
            // Timing audit: nothing else may gate, delay or re-time the
            // reaction in the test app (sections, transitions, camera
            // cuts/push and drop plans all read analysed events).
            sectionsEnabled = false,
            transitionStyle = CoverTransitionStyle.OFF,
            cameraMove = CoverCameraMove.OFF,
            dropFx = c.dropFx.copy(amount = 0f)
        )

    fun timeline(t: BeatSyncTimeline?, on: Boolean = enabled): BeatSyncTimeline? =
        if (!on || t == null) t else t.copy(
            kickTimesUs = LongArray(0),
            kickStrengths = FloatArray(0),
            rhythm = BeatSyncRhythm()
        )
}
