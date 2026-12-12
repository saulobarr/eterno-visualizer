package com.eterno.visualizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Meus estilos": the whole look (template, colors, logos, texts, sliders)
 * saved under a name, to apply to another song with one tap. The song's own
 * title and artist are not part of a style.
 */
internal data class StudioStyle(val id: String, val name: String, val createdMs: Long, val settings: VisualizerSettings)

internal object StudioStyles {
    private const val PREFS = "eterno_styles_v1"
    private const val KEY = "styles"
    const val MAX = 40

    /** The look only: strips what belongs to one song. */
    fun capture(settings: VisualizerSettings): VisualizerSettings =
        settings.copy(songTitle = "", songArtist = "",
            cover = settings.cover.copy(openFx = settings.cover.openFx.copy(title = "", subtitle = ""), trackList = ""))

    /** Applies a style but keeps the current song's texts. */
    fun apply(current: VisualizerSettings, style: StudioStyle): VisualizerSettings =
        style.settings.copy(songTitle = current.songTitle, songArtist = current.songArtist,
            cover = style.settings.cover.copy(openFx = style.settings.cover.openFx.copy(title = current.cover.openTitle,
                subtitle = current.cover.openSubtitle),
                trackList = current.cover.trackList))

    fun encode(styles: List<StudioStyle>): String = JSONArray().apply {
        styles.forEach {
            put(JSONObject().put("id", it.id).put("name", it.name).put("created", it.createdMs)
                .put("settings", VisualizerProjectStore.serialize(it.settings)))
        }
    }.toString()

    fun decode(raw: String?): List<StudioStyle> = runCatching {
        val array = JSONArray(raw ?: return emptyList())
        (0 until array.length()).mapNotNull { i ->
            runCatching {
                val o = array.getJSONObject(i)
                StudioStyle(o.getString("id"), o.getString("name").take(32), o.optLong("created"),
                    VisualizerProjectStore.deserialize(o.getString("settings")))
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun add(list: List<StudioStyle>, name: String, settings: VisualizerSettings, nowMs: Long): List<StudioStyle> {
        val clean = name.trim().ifEmpty { "Meu estilo" }.take(32)
        // Same name replaces, so "salvar de novo" updates the style.
        val rest = list.filterNot { it.name.equals(clean, ignoreCase = true) }
        return (listOf(StudioStyle("s$nowMs", clean, nowMs, capture(settings))) + rest).take(MAX)
    }

    fun load(context: Context): List<StudioStyle> =
        decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

    fun save(context: Context, styles: List<StudioStyle>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, encode(styles)).apply()
    }
}
