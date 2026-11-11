package com.eterno.visualizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Salva somente o visual (configurações), não a música ou os assets. */
internal object VisualizerProjectStore {
    private const val PREFS = "eterno_projects_v1"
    private const val KEY = "active_visual"

    private fun readComposition(entries: JSONArray?): CompositionProject {
        var project = CompositionProject()
        if (entries == null) return project
        for (index in 0 until entries.length()) {
            val obj = entries.optJSONObject(index) ?: continue
            val id = runCatching { enumValueOf<LayerId>(obj.optString("id")) }.getOrNull() ?: continue
            val fallback = project.layer(id)
            val route = runCatching { enumValueOf<AudioRoute>(obj.optString("audio")) }
                .getOrDefault(fallback.audioRoute)
            project = project.withLayer(fallback.copy(
                visible = obj.optBoolean("visible", fallback.visible),
                opacity = obj.optDouble("opacity", fallback.opacity.toDouble()).toFloat(),
                audioRoute = route,
                reactivity = obj.optDouble("reactivity", fallback.reactivity.toDouble()).toFloat()
            ))
        }
        return project
    }

    fun save(context: Context, s: VisualizerSettings): Boolean = runCatching {
        val json = JSONObject().apply {
            put("version", 2)
            put("barCount", s.barCount)
            put("sensitivity", s.sensitivity.toDouble())
            put("palette", s.palette.name)
            put("style", s.style.name)
            put("radius", s.radius.toDouble())
            put("thickness", s.thickness.toDouble())
            put("bassStrength", s.bassStrength.toDouble())
            put("glowStrength", s.glowStrength.toDouble())
            put("attack", s.attack.toDouble())
            put("release", s.release.toDouble())
            put("floorLevel", s.floorLevel.toDouble())
            put("shakeStrength", s.shakeStrength.toDouble())
            put("shakeMode", s.shakeMode.name)
            put("scene", s.scene.name)
            put("zoomStrength", s.zoomStrength.toDouble())
            put("chromaticStrength", s.chromaticStrength.toDouble())
            put("trailStrength", s.trailStrength.toDouble())
            put("flashStrength", s.flashStrength.toDouble())
            put("vignetteStrength", s.vignetteStrength.toDouble())
            put("particlesEnabled", s.particlesEnabled)
            put("particleCount", s.particleCount)
            put("quality", s.quality.name)
            put("gpuPreviewEnabled", s.gpuPreviewEnabled)
            put("showPerformanceHud", s.showPerformanceHud)
            put("beatSyncEnabled", s.beatSyncEnabled)
            put("beatSyncSensitivity", s.beatSyncSensitivity.toDouble())
            put("beatSyncImpact", s.beatSyncImpact.toDouble())
            put("beatSyncOffsetMs", s.beatSyncOffsetMs)
            put("sceneSpeed", s.sceneSpeed.toDouble())
            put("fluidStrength", s.fluidStrength.toDouble())
            put("shakeFrequency", s.shakeFrequency.toDouble())
            put("shakeDecayMs", s.shakeDecayMs.toDouble())
            put("shakeRotation", s.shakeRotation.toDouble())
            put("beatSyncStrictness", s.beatSyncStrictness.toDouble())
            put("centerText", s.centerText)
            put("centerTextEnabled", s.centerTextEnabled)
            put("exportSize", s.exportSize.name)
            put("exportFps", s.exportFps)
            put("layers", JSONArray().apply {
                s.composition.layers.forEach { layer ->
                    put(JSONObject().apply {
                        put("id", layer.id.name)
                        put("visible", layer.visible)
                        put("opacity", layer.opacity.toDouble())
                        put("audio", layer.audioRoute.name)
                        put("reactivity", layer.reactivity.toDouble())
                    })
                }
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, json.toString()).commit()
    }.getOrDefault(false)

    fun load(context: Context): VisualizerSettings {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return VisualizerSettings()
        return runCatching {
            val json = JSONObject(saved)
            val d = VisualizerSettings()
            fun number(name: String, fallback: Float): Float = json.optDouble(name, fallback.toDouble()).toFloat()
            VisualizerSettings(
                barCount = json.optInt("barCount", d.barCount).coerceIn(16, 192),
                sensitivity = number("sensitivity", d.sensitivity).coerceIn(.25f, 2.5f),
                palette = enumValueOf<SpectrumPalette>(json.optString("palette", d.palette.name)),
                style = enumValueOf<SpectrumStyle>(json.optString("style", d.style.name)),
                radius = number("radius", d.radius).coerceIn(.22f, .70f),
                thickness = number("thickness", d.thickness).coerceIn(.15f, 1f),
                bassStrength = number("bassStrength", d.bassStrength).coerceIn(0f, 1f),
                glowStrength = number("glowStrength", d.glowStrength).coerceIn(0f, 1f),
                attack = number("attack", d.attack).coerceIn(0f, 1f),
                release = number("release", d.release).coerceIn(0f, 1f),
                floorLevel = number("floorLevel", d.floorLevel).coerceIn(0f, 1f),
                shakeStrength = number("shakeStrength", d.shakeStrength).coerceIn(0f, 5f),
                shakeMode = enumValueOf<ShakeMode>(json.optString("shakeMode", d.shakeMode.name)),
                scene = enumValueOf<StudioScene>(json.optString("scene", d.scene.name)),
                zoomStrength = number("zoomStrength", d.zoomStrength).coerceIn(0f, 1f),
                chromaticStrength = number("chromaticStrength", d.chromaticStrength).coerceIn(0f, 1f),
                trailStrength = number("trailStrength", d.trailStrength).coerceIn(0f, 1f),
                flashStrength = number("flashStrength", d.flashStrength).coerceIn(0f, 1f),
                vignetteStrength = number("vignetteStrength", d.vignetteStrength).coerceIn(0f, 1f),
                particlesEnabled = json.optBoolean("particlesEnabled", d.particlesEnabled),
                particleCount = json.optInt("particleCount", d.particleCount).coerceIn(0, 96),
                quality = enumValueOf<RenderQuality>(json.optString("quality", d.quality.name)),
                gpuPreviewEnabled = json.optBoolean("gpuPreviewEnabled", d.gpuPreviewEnabled),
                showPerformanceHud = json.optBoolean("showPerformanceHud", d.showPerformanceHud),
                beatSyncEnabled = json.optBoolean("beatSyncEnabled", d.beatSyncEnabled),
                beatSyncSensitivity = number("beatSyncSensitivity", d.beatSyncSensitivity).coerceIn(.5f, 2f),
                beatSyncImpact = number("beatSyncImpact", d.beatSyncImpact).coerceIn(0f, 1.6f),
                beatSyncOffsetMs = json.optInt("beatSyncOffsetMs", d.beatSyncOffsetMs).coerceIn(-250, 350),
                sceneSpeed = number("sceneSpeed", d.sceneSpeed).coerceIn(.2f, 2.5f),
                fluidStrength = number("fluidStrength", d.fluidStrength).coerceIn(0f, 1.5f),
                shakeFrequency = number("shakeFrequency", d.shakeFrequency).coerceIn(2f, 20f),
                shakeDecayMs = number("shakeDecayMs", d.shakeDecayMs).coerceIn(40f, 400f),
                shakeRotation = number("shakeRotation", d.shakeRotation).coerceIn(0f, 1f),
                beatSyncStrictness = number("beatSyncStrictness", d.beatSyncStrictness).coerceIn(0f, 1f),
                centerText = json.optString("centerText", d.centerText).take(24),
                centerTextEnabled = json.optBoolean("centerTextEnabled", d.centerTextEnabled),
                exportSize = runCatching { enumValueOf<ExportSize>(json.optString("exportSize")) }
                    .getOrDefault(d.exportSize),
                exportFps = json.optInt("exportFps", d.exportFps).let { if (it in listOf(24,30,60)) it else 30 },
                composition = readComposition(json.optJSONArray("layers"))
            )
        }.getOrElse { VisualizerSettings() }
    }
}
