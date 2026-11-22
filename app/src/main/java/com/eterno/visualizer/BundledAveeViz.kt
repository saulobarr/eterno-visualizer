package com.eterno.visualizer

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * The .viz that ships inside the APK, in the `assets/avee` folder.
 *
 * The founder asked for the original Avee scene inside the app instead of a
 * hand-drawn recreation of it, so the asset is ingested through the same
 * lossless archive used by an imported file: the native renderer reads the
 * untouched `scene.json` and its assets, and the template keeps working when a
 * new .viz replaces this one.
 */
internal object BundledAveeViz {
    internal const val DIRECTORY = "avee"
    private const val MARKER = "avee_bundled_scenes.json"

    internal data class Entry(val asset: String, val scenePath: String)

    /** Every .viz in the APK, in a stable order (the first one is the default). */
    fun assets(context: Context): List<String> = runCatching {
        context.assets.list(DIRECTORY).orEmpty()
            .filter { it.endsWith(".viz", ignoreCase = true) }
            .sorted()
    }.getOrDefault(emptyList())

    fun ensureAll(context: Context): List<Entry> =
        assets(context).mapNotNull { asset -> runCatching { ensure(context, asset) }.getOrNull() }

    /** The scene path of the first shipped .viz, ingested once. */
    fun firstScenePath(context: Context): String? =
        assets(context).firstOrNull()?.let { runCatching { ensure(context, it) }.getOrNull() }?.scenePath

    /**
     * Ingests [asset] the first time and reuses the stored archive afterwards: the
     * marker keeps an app restart from extracting the same .viz again.
     */
    fun ensure(context: Context, asset: String): Entry {
        val marker = markerFile(context)
        val known = runCatching { JSONObject(marker.readText(Charsets.UTF_8)) }.getOrNull()
        val cached = known?.optString(asset).orEmpty()
        if (cached.isNotBlank() && AveeFullVizArchive.checkedScene(context, cached) != null)
            return Entry(asset, File(cached).absolutePath)
        val result = AveeFullVizArchive.importAsset(context, "$DIRECTORY/$asset")
        val json = known ?: JSONObject()
        json.put(asset, result.sceneFile.absolutePath)
        runCatching { marker.writeText(json.toString(), Charsets.UTF_8) }
        return Entry(asset, result.sceneFile.absolutePath)
    }

    private fun markerFile(context: Context) =
        File(context.filesDir, MARKER).apply { parentFile?.mkdirs() }
}
