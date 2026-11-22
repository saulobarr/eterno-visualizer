package com.eterno.visualizer

/**
 * Project settings right after a successful .viz import.
 *
 * The imported scene is shown through the real composition renderer
 * ([AveeGlesCompositionRunner], GPU only). Up to 0.9.29.0 the import selected
 * the old approximation (`nativeVizPreviewEnabled = false`), so none of the
 * file's layers or effects appeared unless a hidden switch in Composições was
 * turned on. If the renderer fails, the preview shows its diagnostic instead
 * of silently falling back.
 */
internal object AveeVizImportSettings {
    fun afterImport(
        current: VisualizerSettings,
        scenePath: String,
        profileLogo: String?,
        profileNameArt: String?
    ): VisualizerSettings {
        val base = if (current.scene == StudioScene.REFERENCE) current
            else StudioPreset.AVEE_REFERENCE.curatedFor(current)
        return base.copy(
            referenceScenePath = scenePath,
            referenceSceneEditsPath = "",
            gpuPreviewEnabled = true,
            nativeVizPreviewEnabled = true,
            nativeVizPreviewComposition = 0,
            nativeVizDebugMode = 0,
            centerLogoUri = profileLogo ?: "",
            profileNameImageUri = profileNameArt ?: "",
            centerTextEnabled = true,
            showTimecode = true
        )
    }
}
