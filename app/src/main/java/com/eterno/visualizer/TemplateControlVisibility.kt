package com.eterno.visualizer

/**
 * Block 68 (1.68.0-polimento): which generic control groups actually do
 * something in each template, so Personalizar stops showing inert sliders.
 *
 * Audited against the renderer (EternoGpuPreview):
 * - Cover Stage and Paredão de Som own their reaction, particles, texts
 *   and images in the Visual tab. The generic bass/zoom sliders, the
 *   impact macro (effect-stack shake/zoom/split/blur gains are Feline-only
 *   in the composite), the particles toggle, the centre-text/song-card
 *   group (song card is explicitly skipped for both scenes) and the
 *   generic images group do nothing there, so they are hidden. What still
 *   works everywhere stays: beat-sync impact (kick confidence feeds every
 *   scene) and the advanced post controls (camera shake, vignette, lens,
 *   grain, posterize, flash run in the shared composite pass).
 * - The REBORN groups (background/effects/logo) only exist in Feline
 *   Reborn and Cyber Reactor; elsewhere they were a placeholder sentence,
 *   so the whole group is hidden instead of showing dead space.
 * - The generic images group only appears where an image control really
 *   renders (reference/crimson/premium/feline scenes).
 *
 * Nothing is deleted: values stay saved in the project and reappear when
 * a template that uses them is chosen again.
 */
internal object TemplateControlVisibility {

    /** Scenes with their own complete panel in the Visual tab. */
    fun isCoverOrParedao(scene: StudioScene): Boolean =
        scene == StudioScene.COVER_STAGE || scene == StudioScene.PAREDAO ||
            scene == StudioScene.TURBO_DASH || scene == StudioScene.LASER_CAGE ||
            scene == StudioScene.SPECTRUM_RING ||
            scene == StudioScene.KALEIDO_PLAYER

    /** REBORN background/effects/logo groups. */
    fun showRebornGroups(scene: StudioScene): Boolean =
        scene == StudioScene.FELINE_REBORN || scene == StudioScene.CYBER_REACTOR

    /** Generic "Resposta aos graves" / "Zoom no kick" (classic/aura/crimson paths). */
    fun showGenericRhythm(scene: StudioScene): Boolean = !isCoverOrParedao(scene)

    /** Simple-mode impact macro: its stack gains only move Feline scenes. */
    fun showImpactMacro(scene: StudioScene): Boolean = !isCoverOrParedao(scene)

    /** Generic particles toggle; Cover/Paredão have their own particle controls. */
    fun showParticlesToggle(scene: StudioScene): Boolean = !isCoverOrParedao(scene)

    /**
     * "Câmera e atmosfera" group: shown when it holds at least one working
     * control (particles toggle, Feline camera/rain/smoke, or the advanced
     * post sliders that run for every scene).
     */
    fun showCameraAtmosphere(scene: StudioScene, advanced: Boolean,
                             isFeline: Boolean): Boolean =
        advanced || isFeline || showParticlesToggle(scene)

    /** Centre text + song card group (both skipped by Cover/Paredão). */
    fun showContentTexts(scene: StudioScene): Boolean = !isCoverOrParedao(scene)

    /** Generic images group, only where an image really renders. */
    fun showContentImages(scene: StudioScene, anyImageScene: Boolean): Boolean =
        anyImageScene && !isCoverOrParedao(scene)

    /** Note shown where the hidden controls used to sit (Cover/Paredão). */
    const val COVER_PAREDAO_NOTE = "Neste template, a reação à música, os textos, a capa e as imagens ficam na aba Visual, no grupo do próprio template."
}
