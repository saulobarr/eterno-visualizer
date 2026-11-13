package com.eterno.visualizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * A complete export recipe. Built-in presets cover the common destinations;
 * creators can save their own so they never have to rebuild a working
 * combination for their phone.
 */
internal data class EternoExportPreset(
    val id: String,
    val name: String,
    val description: String = "",
    val size: ExportSize = ExportSize.PORTRAIT_1080,
    val customWidth: Int? = null,
    val customHeight: Int? = null,
    val fps: Int = 30,
    val codec: ExportCodec = ExportCodec.AVC,
    val quality: ExportQuality = ExportQuality.HIGH,
    val manualBitrateMbps: Int? = null,
    val audio: Boolean = true,
    val audioKbps: Int = 192,
    val rateMode: ExportRateMode? = null,
    val gopSeconds: Int = 1,
    val encoderName: String? = null,
    val builtIn: Boolean = false
) {
    val width: Int get() = customWidth ?: size.width
    val height: Int get() = customHeight ?: size.height
    val bitrateMbps: Int get() = manualBitrateMbps
        ?: EternoBitratePlanner.recommend(width, height, fps, quality, codec)

    fun summary(): String = "$width × $height · $fps FPS · ${codec.label.substringBefore(" ·")}"
}

internal object EternoExportPresets {
    /** Order matters: the first one this device supports exactly is "Recomendado". */
    val builtIn: List<EternoExportPreset> = listOf(
        EternoExportPreset("social_1080_30", "Reels · TikTok · Shorts",
            "Vertical Full HD, o mais compatível", ExportSize.PORTRAIT_1080, builtIn = true),
        EternoExportPreset("social_1080_60", "Reels · TikTok 60 FPS",
            "Vertical Full HD mais fluido", ExportSize.PORTRAIT_1080, fps = 60, builtIn = true),
        EternoExportPreset("youtube_1080", "YouTube 1080p",
            "Horizontal Full HD", ExportSize.LANDSCAPE_1080, builtIn = true),
        EternoExportPreset("youtube_4k", "YouTube 4K",
            "Horizontal 4K UHD, arquivo grande", ExportSize.LANDSCAPE_2160, builtIn = true),
        EternoExportPreset("vertical_2k", "Vertical 2K",
            "Mais nitidez no vertical", ExportSize.PORTRAIT_1440, builtIn = true),
        EternoExportPreset("square_1080", "Instagram quadrado",
            "1:1 para feed", ExportSize.SQUARE_1080, builtIn = true),
        EternoExportPreset("light_720", "Leve · WhatsApp",
            "720p compacto, envio rápido", ExportSize.PORTRAIT_720,
            quality = ExportQuality.COMPACT, audioKbps = 128, builtIn = true)
    )

    // ---- JSON (pure, unit tested) ----
    fun toJson(p: EternoExportPreset): JSONObject = JSONObject().apply {
        put("id", p.id); put("name", p.name); put("description", p.description)
        put("size", p.size.name)
        p.customWidth?.let { put("width", it) }
        p.customHeight?.let { put("height", it) }
        put("fps", p.fps); put("codec", p.codec.name); put("quality", p.quality.name)
        p.manualBitrateMbps?.let { put("bitrate", it) }
        put("audio", p.audio); put("audioKbps", p.audioKbps)
        p.rateMode?.let { put("rateMode", it.name) }
        put("gop", p.gopSeconds)
        p.encoderName?.let { put("encoder", it) }
    }

    fun fromJson(o: JSONObject): EternoExportPreset? = runCatching {
        val w = if (o.has("width")) o.getInt("width") else null
        val h = if (o.has("height")) o.getInt("height") else null
        EternoExportPreset(
            id = o.getString("id"), name = o.getString("name").take(40),
            description = o.optString("description", ""),
            size = ExportSize.valueOf(o.getString("size")),
            customWidth = w, customHeight = h,
            fps = o.getInt("fps").takeIf { it in listOf(24, 25, 30, 48, 50, 60) } ?: 30,
            codec = ExportCodec.valueOf(o.getString("codec")),
            quality = ExportQuality.valueOf(o.optString("quality", ExportQuality.HIGH.name)),
            manualBitrateMbps = if (o.has("bitrate")) o.getInt("bitrate").coerceIn(2, 90) else null,
            audio = o.optBoolean("audio", true),
            audioKbps = o.optInt("audioKbps", 192).coerceIn(96, 384),
            rateMode = o.optString("rateMode", "").takeIf { it.isNotBlank() }
                ?.let { ExportRateMode.valueOf(it) },
            gopSeconds = o.optInt("gop", 1).coerceIn(1, 10),
            encoderName = o.optString("encoder", "").takeIf { it.isNotBlank() }
        ).takeIf { (w == null) == (h == null) &&
            (w == null || EternoCustomDimensions.problem(w, h) == null) }
    }.getOrNull()

    fun encode(list: List<EternoExportPreset>): String =
        JSONArray().apply { list.forEach { put(toJson(it)) } }.toString()

    fun decode(text: String?): List<EternoExportPreset> {
        if (text.isNullOrBlank()) return emptyList()
        val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            array.optJSONObject(i)?.let(::fromJson)
        }
    }

    // ---- Storage ----
    private const val PREFS = "eterno_export_presets_v1"
    private const val KEY = "user_presets"
    private const val LAST = "last_preset_id"

    fun loadUser(context: Context): List<EternoExportPreset> = decode(
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

    fun saveUser(context: Context, list: List<EternoExportPreset>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encode(list.take(30))).apply()
    }

    fun lastUsed(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST, null)

    fun rememberLast(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(LAST, id).apply()
    }

    // ---- Device compatibility (Android runtime only) ----
    fun fit(p: EternoExportPreset): EncoderFit =
        EternoEncoderSupport.bestFit(p.codec, p.width, p.height, p.fps)

    /** First built-in that this device declares exactly; falls back to 720p. */
    fun recommended(): EternoExportPreset =
        builtIn.firstOrNull { fit(it) == EncoderFit.EXACT } ?: builtIn.last()
}
