package com.eterno.visualizer

/**
 * Founder test build (Eterno Teste Sync): AveePlayer-style audio only.
 * No kick list, beat grid, prediction or realtime beat analyzer reaches the
 * renderer. The PCM pass still extracts the spectrum/envelope at media time
 * (that is what makes preview and MP4 read the same sound), then every
 * discrete event is stripped before the timeline is published.
 */
/** Sync lab modes (Teste Sync only): three ways to shake, same stretch. */
enum class SyncLabMode(val label: String, val subtitle: String) {
    AVEE_PURE("1 · Avee puro", "Contínuo proporcional ao envelope, como na primeira versão do teste: só treme, sem soco"),
    AVEE_PUNCH("2 · Avee + soco", "Envelope Avee mais soco no ataque real do som (fluxo), sem lista de kicks nem grade"),
    ETERNO_PUNCH("3 · Soco Eterno", "Soco no ataque mais tremida contínua por cima: a nossa mistura para comparar")
}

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
            dropFx = c.dropFx.copy(amount = 0f),
            // The cover liquid outline in Infinito mode drew two extra
            // straight pink lines hugging the cover, duplicating the
            // wavy infinite ring lines (founder video 2027-01-01).
            // In the test app the outline stays Circular (round the
            // cover, as originally designed); the ring keeps Infinito.
            player3d = c.player3d.copy(
                custom = c.player3d.custom.copy(
                    borderLineMode = CoverBorderLineMode.CIRCULAR))
        )

    fun timeline(t: BeatSyncTimeline?, on: Boolean = enabled): BeatSyncTimeline? =
        if (!on || t == null) t else t.copy(
            kickTimesUs = LongArray(0),
            kickStrengths = FloatArray(0),
            rhythm = BeatSyncRhythm()
        )
}
