package com.eterno.visualizer

/**
 * Founder test build (Eterno Teste Sync): sync laboratory. Avee modes
 * follow the direct spectrum only; native live (block 88) brings back
 * the app's own Tempo real sync with an upgraded analyzer. The PCM pass
 * extracts spectrum/envelope at media time (preview = MP4).
 */
/** Sync lab modes (Teste Sync only): comparable ways to shake, same stretch. */
enum class SyncLabMode(val label: String, val subtitle: String) {
    AVEE_PURE("1 · Avee puro", "Contínuo proporcional ao envelope, como na primeira versão do teste: só treme, sem soco"),
    AVEE_PUNCH("2 · Avee + soco", "Envelope Avee mais soco no ataque real do som (fluxo), sem lista de kicks nem grade"),
    ETERNO_PUNCH("3 · Soco Eterno", "Soco no ataque mais tremida contínua por cima: a nossa mistura para comparar"),
    // Block 88: the app's own live sync (Tempo real) back in the lab,
    // with its band/hit/release/gain options, analyzer upgraded from
    // studying the founder's ten tracks. Chosen in the Áudio tab.
    NATIVE_LIVE("4 · Nativo ao vivo", "A sincronização em tempo real do próprio app, de antes do AveePlayer, com analisador aperfeiçoado e opções de banda, golpe, soltura e ganho")
}

internal object AveeSyncTest {
    val enabled: Boolean get() = BuildConfig.AVEE_SYNC_TEST

    fun controls(c: CoverStageControls, on: Boolean = enabled): CoverStageControls =
        if (!on) c else c.copy(
            // Native live keeps the app's own Tempo real path and the
            // band the creator picked; the Avee modes listen to all.
            reactMode = if (c.player3d.custom.syncLabMode == SyncLabMode.NATIVE_LIVE)
                CoverReactMode.DIRECT else CoverReactMode.AVEE,
            reactBand = if (c.player3d.custom.syncLabMode == SyncLabMode.NATIVE_LIVE)
                c.reactBand else PunchBand.FULL,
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

    /**
     * Block 88: the timeline keeps its kicks/rhythm so the native live
     * mode can use the app's own analysis as fallback. The Avee modes
     * never read them: drive/fx overwrite the kick envelopes and the
     * shake hit list comes from the direct signal (see CoverShakeHits,
     * which no longer falls back to detected kicks in the test app).
     */
    fun timeline(t: BeatSyncTimeline?, on: Boolean = enabled): BeatSyncTimeline? = t
}
