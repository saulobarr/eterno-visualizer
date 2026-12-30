package com.eterno.visualizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Salva somente o visual (configurações), não a música ou os assets. */
internal object VisualizerProjectStore {
    private const val PREFS = "eterno_projects_v1"
    private const val KEY = "active_visual"

    private fun readLayerConfig(obj: JSONObject, fallback: LayerConfig): LayerConfig {
        val route = runCatching { enumValueOf<AudioRoute>(obj.optString("audio")) }
            .getOrDefault(fallback.audioRoute)
        val frames = mutableListOf<LayerKeyframe>()
        obj.optJSONArray("keyframes")?.let { array ->
            for (i in 0 until array.length().coerceAtMost(96)) {
                val k = array.optJSONObject(i) ?: continue
                val timeMs = k.optLong("timeMs", -1L)
                if (timeMs !in 0L..86_400_000L) continue
                frames += LayerKeyframe(timeMs, LayerPose(
                    k.optDouble("x", 0.0).toFloat(), k.optDouble("y", 0.0).toFloat(),
                    k.optDouble("scale", 1.0).toFloat(), k.optDouble("rotation", 0.0).toFloat(),
                    k.optDouble("opacity", 1.0).toFloat()
                ))
            }
        }
        return fallback.copy(
            visible = obj.optBoolean("visible", fallback.visible),
            locked = obj.optBoolean("locked", fallback.locked),
            opacity = obj.optDouble("opacity", fallback.opacity.toDouble()).toFloat(),
            audioRoute = route,
            reactivity = obj.optDouble("reactivity", fallback.reactivity.toDouble()).toFloat(),
            x = obj.optDouble("x", fallback.x.toDouble()).toFloat(),
            y = obj.optDouble("y", fallback.y.toDouble()).toFloat(),
            scale = obj.optDouble("scale", fallback.scale.toDouble()).toFloat(),
            rotation = obj.optDouble("rotation", fallback.rotation.toDouble()).toFloat(),
            softMask = obj.optDouble("softMask", fallback.softMask.toDouble()).toFloat(),
            keyframes = frames
        ).sanitized()
    }

    private fun readComposition(json: JSONObject): CompositionProject {
        var project = CompositionProject()
        json.optJSONArray("layers")?.let { entries ->
            for (index in 0 until entries.length()) {
                val obj = entries.optJSONObject(index) ?: continue
                val id = runCatching { enumValueOf<LayerId>(obj.optString("id")) }.getOrNull() ?: continue
                project = project.withLayer(readLayerConfig(obj, project.layer(id)))
            }
        }
        val extras = mutableListOf<EffectLayer>()
        json.optJSONArray("effects")?.let { entries ->
            for (i in 0 until entries.length().coerceAtMost(32)) {
                val obj = entries.optJSONObject(i) ?: continue
                val key = obj.optString("key")
                if (!key.matches(Regex("fx[0-9]{1,5}")) || extras.any { it.key == key }) continue
                val kind = runCatching { enumValueOf<EffectKind>(obj.optString("kind")) }.getOrNull() ?: continue
                val defaultConfig = LayerConfig(LayerId.PARTICLES, audioRoute = AudioRoute.KICK)
                extras += EffectLayer(key, kind, obj.optString("name", kind.label).take(30),
                    readLayerConfig(obj, defaultConfig))
            }
        }
        val nativeElements = mutableListOf<StudioElement>()
        json.optJSONArray("elements")?.let { entries ->
            for (i in 0 until entries.length().coerceAtMost(32)) {
                val obj = entries.optJSONObject(i) ?: continue
                val key = obj.optString("key")
                if (!key.matches(Regex("el[0-9]{1,5}")) ||
                    nativeElements.any { it.key == key }) continue
                val kind = runCatching {
                    enumValueOf<NativeElementKind>(obj.optString("kind"))
                }.getOrNull() ?: continue
                val defaults = LayerConfig(LayerId.PARTICLES)
                nativeElements += StudioElement(
                    key, kind, obj.optString("name", kind.displayName).take(40),
                    readLayerConfig(obj, defaults),
                    obj.optString("content", "").take(200),
                    obj.optString("imageUri", "").take(1024)
                        .takeIf { it.isBlank() || it.startsWith("content://") ||
                            it.startsWith("file://") } ?: ""
                )
            }
        }
        val order = mutableListOf<String>()
        json.optJSONArray("drawOrder")?.let { entries ->
            for (i in 0 until entries.length().coerceAtMost(80)) {
                val key = entries.optString(i)
                if (key !in order) order += key
            }
        }
        return project.copy(effects = extras, elements = nativeElements,
            drawOrder = if (order.isEmpty()) project.drawOrder +
                extras.map { it.key } + nativeElements.map { it.key } else order)
    }

    private fun writeConfig(obj: JSONObject, layer: LayerConfig) {
        obj.put("visible", layer.visible)
        obj.put("locked", layer.locked)
        obj.put("opacity", layer.opacity.toDouble())
        obj.put("audio", layer.audioRoute.name)
        obj.put("reactivity", layer.reactivity.toDouble())
        obj.put("x", layer.x.toDouble())
        obj.put("y", layer.y.toDouble())
        obj.put("scale", layer.scale.toDouble())
        obj.put("rotation", layer.rotation.toDouble())
        obj.put("softMask", layer.softMask.toDouble())
        obj.put("keyframes", JSONArray().apply {
            layer.keyframes.forEach { frame -> put(JSONObject().apply {
                put("timeMs", frame.timeMs)
                put("x", frame.pose.x.toDouble())
                put("y", frame.pose.y.toDouble())
                put("scale", frame.pose.scale.toDouble())
                put("rotation", frame.pose.rotation.toDouble())
                put("opacity", frame.pose.opacity.toDouble())
            }) }
        })
    }

    fun serialize(s: VisualizerSettings): String {
        val json = JSONObject().apply {
            put("version", 3)
            put("barCount", s.barCount)
            put("sensitivity", s.sensitivity.toDouble())
            put("palette", s.palette.name)
            put("colorMode", s.colorMode.name)
            put("customColorTop", s.customColorTop)
            put("customColorMiddle", s.customColorMiddle)
            put("customColorBottom", s.customColorBottom)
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
            put("cameraPreset", s.cameraPreset.name)
            put("beatFlash", s.beatFlash.toDouble())
            put("impactFrames", s.impactFrames)
            put("sparkEmitter", s.sparkEmitter.name)
            put("sparkDensity", s.sparkDensity.toDouble())
            put("effectStack", s.effectStack.toJson())
            put("automation", Automation.toJson(s.automation))
            put("kickEdits", s.kickEdits)
            put("beatGridLock", s.beatGridLock)
            put("lyrics", s.lyrics.toJson())
            put("scene", s.scene.name)
            put("zoomStrength", s.zoomStrength.toDouble())
            put("chromaticStrength", s.chromaticStrength.toDouble())
            put("trailStrength", s.trailStrength.toDouble())
            put("flashStrength", s.flashStrength.toDouble())
            put("vignetteStrength", s.vignetteStrength.toDouble())
            put("lensBarrel", s.lensBarrel.toDouble())
            put("filmGrain", s.filmGrain.toDouble())
            put("posterize", s.posterize.toDouble())
            put("postShockwave", s.postShockwave.toDouble())
            put("postLensRain", s.postLensRain.toDouble())
            put("particlesEnabled", s.particlesEnabled)
            put("particleCount", s.particleCount)
            put("quality", s.quality.name)
            put("gpuPreviewEnabled", s.gpuPreviewEnabled)
            put("showPerformanceHud", s.showPerformanceHud)
            put("beatSyncEnabled", s.beatSyncEnabled)
            put("beatSyncSensitivity", s.beatSyncSensitivity.toDouble())
            put("beatSyncImpact", s.beatSyncImpact.toDouble())
            put("spectrumPunch", s.spectrumPunch.toDouble())
            put("beatSyncOffsetMs", s.beatSyncOffsetMs)
            put("sceneSpeed", s.sceneSpeed.toDouble())
            put("fluidStrength", s.fluidStrength.toDouble())
            put("shakeFrequency", s.shakeFrequency.toDouble())
            put("shakeDecayMs", s.shakeDecayMs.toDouble())
            put("shakeRotation", s.shakeRotation.toDouble())
            put("beatSyncStrictness", s.beatSyncStrictness.toDouble())
            put("centerText", s.centerText)
            put("centerTextEnabled", s.centerTextEnabled)
            put("centerLogoEnabled", s.centerLogoEnabled)
            put("centerNameTextEnabled", s.centerNameTextEnabled)
            put("centerLogoUri", s.centerLogoUri)
            put("profileNameImageUri", s.profileNameImageUri)
            put("backgroundImageUri", s.backgroundImageUri)
            put("backgroundMirrored", s.backgroundMirrored)
            put("felineEarStyle", s.felineEarStyle.name)
            put("rebornShape", s.rebornShape.name)
            put("rebornPeakHold", s.rebornPeakHold)
            put("rebornDropCollapse", s.rebornDropCollapse)
            put("rebornBackground", s.rebornBackground.name)
            put("rebornFloorReflection", s.rebornFloorReflection)
            put("rebornDolly", s.rebornDolly.toDouble())
            put("rebornDistortion", s.rebornDistortion.toDouble())
            put("rebornGlitch", s.rebornGlitch.toDouble())
            put("rebornEmbers", s.rebornEmbers.toDouble())
            put("rebornMirror", s.rebornMirror.toDouble())
            put("rebornSweep", s.rebornSweep.toDouble())
            put("rebornScan", s.rebornScan.toDouble())
            put("rebornAccent", s.rebornAccent.name)
            put("rebornAccentMix", s.rebornAccentMix.toDouble())
            put("rebornHueDrift", s.rebornHueDrift.toDouble())
            put("rebornSequence", s.rebornSequence)
            put("rebornSequenceSeconds", s.rebornSequenceSeconds.toDouble())
            put("cinemaMode", s.cinemaMode.name)
            put("cinemaFlare", s.cinemaFlare.toDouble())
            put("cinemaBars", s.cinemaBars)
            put("generativeWorld", s.generativeWorld.name)
            put("worldEnergy", s.worldEnergy.toDouble())
            put("worldChaos", s.worldChaos.toDouble())
            put("autoPresetOnImport", s.autoPresetOnImport)
            put("referenceScenePath", s.referenceScenePath)
            put("referenceSceneEditsPath", s.referenceSceneEditsPath)
            put("nativeVizPreviewEnabled", s.nativeVizPreviewEnabled)
            put("vizAlphaFix", s.vizAlphaFix)
            put("vizSkipIntroCurtain", s.vizSkipIntroCurtain)
            put("nativeVizPreviewComposition", s.nativeVizPreviewComposition)
            put("nativeVizDebugMode", s.nativeVizDebugMode)
            put("logoPeriodSeconds", s.logoPeriodSeconds.toDouble())
            put("showTimecode", s.showTimecode)
            put("timerStyle", s.timerStyle.name)
            put("timerFx", s.timerFx.name)
            put("timerProgress", s.timerProgress)
            put("songCardEnabled", s.songCardEnabled)
            put("songTitle", s.songTitle)
            put("songArtist", s.songArtist)
            put("songCardMode", s.songCardMode.name)
            put("crimson", JSONObject().apply {
                put("ringLevel", s.crimson.ringLevel.toDouble())
                put("outerBarsLevel", s.crimson.outerBarsLevel.toDouble())
                put("outerBarsWidth", s.crimson.outerBarsWidth.toDouble())
                put("ribbonLevel", s.crimson.ribbonLevel.toDouble())
                put("particleLevel", s.crimson.particleLevel.toDouble())
                put("atmosphereLevel", s.crimson.atmosphereLevel.toDouble())
                put("logoScale", s.crimson.logoScale.toDouble())
                put("kickRippleLevel", s.crimson.kickRippleLevel.toDouble())
                put("secondLogoScale", s.crimson.secondLogoScale.toDouble())
                put("motionLevel", s.crimson.motionLevel.toDouble())
            })
            // Paredão de Som (1.65.0 + 1.69.0): grouped controls; absent in old
            // projects, which then open with the defaults.
            put("paredao", JSONObject().apply {
                val pc = s.paredao.sanitized()
                put("series", pc.series.name)
                put("centerMode", pc.centerMode.name)
                put("conePush", pc.conePush.toDouble())
                put("ledIntensity", pc.ledIntensity.toDouble())
                put("dropOpen", pc.dropOpen)
                put("dropOpenStrength", pc.dropOpenStrength.toDouble())
                put("choreography", pc.choreography.toDouble())
                put("camera", pc.camera.toDouble())
                put("smoke", pc.smoke.toDouble())
                put("embers", pc.embers.toDouble())
                put("maxQualitySsaa", pc.maxQualitySsaa)
                put("showTitle", pc.showTitle)
                put("customPrimaryHex", pc.customPrimaryHex)
                put("customSupportHex", pc.customSupportHex)
                put("shockwave", pc.shockwave.toDouble())
                put("preDropSuction", pc.preDropSuction.toDouble())
                put("lensRain", pc.lensRain.toDouble())
            })
            // 1.69.0: grouped controls for Turbo Dash & Laser Cage stages.
            put("signatureStage", JSONObject().apply {
                val sc = s.signatureStage.sanitized()
                put("palette", sc.palette.name)
                put("centerMode", sc.centerMode.name)
                put("bassDrive", sc.bassDrive.toDouble())
                put("lightLevel", sc.lightLevel.toDouble())
                put("atmosphere", sc.atmosphere.toDouble())
                put("impactFx", sc.impactFx.toDouble())
                put("showTitle", sc.showTitle)
                put("customPrimaryHex", sc.customPrimaryHex)
                put("customSupportHex", sc.customSupportHex)
            })
            // Spectrum Circular (1.70.0): grouped controls; absent in old
            // projects, which then open with the defaults.
            put("spectrumRing", JSONObject().apply {
                val rc = s.spectrumRing.sanitized()
                put("series", rc.series.name)
                put("centerMode", rc.centerMode.name)
                put("barCount", rc.barCount)
                put("barThickness", rc.barThickness.toDouble())
                put("barLength", rc.barLength.toDouble())
                put("circleSize", rc.circleSize.toDouble())
                put("glow", rc.glow.toDouble())
                put("particles", rc.particles.toDouble())
                put("bassPunch", rc.bassPunch.toDouble())
                put("mirrored", rc.mirrored)
                put("peakDots", rc.peakDots)
                put("showTitle", rc.showTitle)
                put("customPrimaryHex", rc.customPrimaryHex)
                put("customSupportHex", rc.customSupportHex)
            })
            put("exportSize", s.exportSize.name)
            put("exportFps", s.exportFps)
            put("cover", CoverStageJson.write(s.cover))
            put("templateId", s.templateId)
            put("templateTransition", s.templateTransition.name)
            put("templateTransitionDurationMs", s.templateTransitionDurationMs)
            put("templateTransitionEasing", s.templateTransitionEasing.name)
            put("layers", JSONArray().apply {
                s.composition.layers.forEach { layer -> put(JSONObject().apply {
                    put("id", layer.id.name)
                    writeConfig(this, layer)
                }) }
            })
            put("effects", JSONArray().apply {
                s.composition.effects.forEach { layer -> put(JSONObject().apply {
                    put("key", layer.key)
                    put("kind", layer.kind.name)
                    put("name", layer.name)
                    writeConfig(this, layer.config)
                }) }
            })
            put("elements", JSONArray().apply {
                s.composition.elements.forEach { item -> put(JSONObject().apply {
                    put("key", item.key)
                    put("kind", item.kind.name)
                    put("name", item.name)
                    put("content", item.content)
                    put("imageUri", item.imageUri)
                    writeConfig(this, item.config)
                }) }
            })
            put("drawOrder", JSONArray().apply {
                s.composition.orderedVisualKeys().forEach { key -> put(key) }
            })
        }
        return json.toString()
    }

    // Keep the legacy active visual key for upgrades from 5.3.
    fun save(context: Context, s: VisualizerSettings): Boolean = runCatching {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, serialize(s)).commit()
    }.getOrDefault(false)

    fun hasLegacyVisual(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY)

    /**
     * Fail closed on unreadable/future projects. Returning a brand-new preset here would
     * allow the editor's autosave to overwrite an existing project within 900 ms.
     * Known fields remain backward-compatible with the v3 JSON format.
     */
    fun deserialize(saved: String): VisualizerSettings {
            val json = try { JSONObject(saved) }
                catch (error: Exception) { throw IllegalArgumentException("Projeto JSON inválido", error) }
            require(json.optInt("version", -1) == 3) {
                "Versão do projeto não suportada: gravação cancelada para proteger os dados"
            }
            val d = VisualizerSettings()
            fun <T: Enum<T>> enumOr(raw: String, values: Array<T>, fallback: T): T =
                values.firstOrNull { it.name == raw } ?: fallback
            fun number(name: String, fallback: Float): Float =
                json.optDouble(name, fallback.toDouble()).toFloat().takeIf { it.isFinite() } ?: fallback
            // An unknown scene is not a safe default: future versions must not lose its identity.
            val sceneName = json.optString("scene", d.scene.name)
            val restoredScene = StudioScene.values().firstOrNull { it.name == sceneName }
                ?: throw IllegalArgumentException("Cena desconhecida: $sceneName. Projeto preservado.")
            val restored = VisualizerSettings(
                barCount = json.optInt("barCount", d.barCount).coerceIn(16, 192),
                sensitivity = number("sensitivity", d.sensitivity).coerceIn(.25f, 2.5f),
                palette = enumOr(json.optString("palette", d.palette.name), SpectrumPalette.values(), d.palette),
                colorMode = runCatching {
                    enumValueOf<StudioColorMode>(json.optString("colorMode", d.colorMode.name))
                }.getOrDefault(d.colorMode),
                customColorTop = StudioHex.safe(json.optString("customColorTop"), d.customColorTop),
                customColorMiddle = StudioHex.safe(json.optString("customColorMiddle"), d.customColorMiddle),
                customColorBottom = StudioHex.safe(json.optString("customColorBottom"), d.customColorBottom),
                style = enumOr(json.optString("style", d.style.name), SpectrumStyle.values(), d.style),
                radius = number("radius", d.radius).coerceIn(.22f, .70f),
                thickness = number("thickness", d.thickness).coerceIn(.15f, 1f),
                bassStrength = number("bassStrength", d.bassStrength).coerceIn(0f, 1f),
                glowStrength = number("glowStrength", d.glowStrength).coerceIn(0f, 1f),
                attack = number("attack", d.attack).coerceIn(0f, 1f),
                release = number("release", d.release).coerceIn(0f, 1f),
                floorLevel = number("floorLevel", d.floorLevel).coerceIn(0f, 1f),
                shakeStrength = number("shakeStrength", d.shakeStrength).coerceIn(0f, 5f),
                shakeMode = enumOr(json.optString("shakeMode", d.shakeMode.name), ShakeMode.values(), d.shakeMode),
                cameraPreset = enumOr(json.optString("cameraPreset", d.cameraPreset.name), CameraShakePreset.values(), d.cameraPreset),
                beatFlash = number("beatFlash", 0f).coerceIn(0f, 1f),
                impactFrames = json.optBoolean("impactFrames", false),
                sparkEmitter = enumOr(json.optString("sparkEmitter", d.sparkEmitter.name), SparkEmitter.values(), d.sparkEmitter),
                sparkDensity = number("sparkDensity", 1f).coerceIn(0f, 2f),
                effectStack = EffectStack.fromJson(json.optJSONObject("effectStack")),
                automation = Automation.fromJson(json.optJSONObject("automation")),
                kickEdits = KickEdits.decode(json.optString("kickEdits")).encode(),
                beatGridLock = json.optBoolean("beatGridLock", false),
                lyrics = LyricsTrack.fromJson(json.optJSONObject("lyrics")),
                scene = restoredScene,
                zoomStrength = number("zoomStrength", d.zoomStrength).coerceIn(0f, 1f),
                chromaticStrength = number("chromaticStrength", d.chromaticStrength).coerceIn(0f, 1f),
                trailStrength = number("trailStrength", d.trailStrength).coerceIn(0f, 1f),
                flashStrength = number("flashStrength", d.flashStrength).coerceIn(0f, 1f),
                vignetteStrength = number("vignetteStrength", d.vignetteStrength).coerceIn(0f, 1f),
                lensBarrel = number("lensBarrel", d.lensBarrel).coerceIn(0f, 1f),
                filmGrain = number("filmGrain", d.filmGrain).coerceIn(0f, 1f),
                posterize = number("posterize", d.posterize).coerceIn(0f, 1f),
                postShockwave = number("postShockwave", 0f).coerceIn(0f, 1.5f),
                postLensRain = number("postLensRain", 0f).coerceIn(0f, 1.5f),
                particlesEnabled = json.optBoolean("particlesEnabled", d.particlesEnabled),
                particleCount = json.optInt("particleCount", d.particleCount).coerceIn(0, 96),
                quality = enumOr(json.optString("quality", d.quality.name), RenderQuality.values(), d.quality),
                gpuPreviewEnabled = json.optBoolean("gpuPreviewEnabled", d.gpuPreviewEnabled),
                showPerformanceHud = json.optBoolean("showPerformanceHud", d.showPerformanceHud),
                // Obsolete since 1.16.0: old "false" values must never come back to life.
                beatSyncEnabled = true,
                beatSyncSensitivity = number("beatSyncSensitivity", d.beatSyncSensitivity).coerceIn(.5f, 2f),
                beatSyncImpact = number("beatSyncImpact", d.beatSyncImpact).coerceIn(0f, 1.6f),
                spectrumPunch = number("spectrumPunch", d.spectrumPunch).coerceIn(0f, 2.5f),
                beatSyncOffsetMs = json.optInt("beatSyncOffsetMs", d.beatSyncOffsetMs).coerceIn(-250, 350),
                sceneSpeed = number("sceneSpeed", d.sceneSpeed).coerceIn(.2f, 2.5f),
                fluidStrength = number("fluidStrength", d.fluidStrength).coerceIn(0f, 1.5f),
                shakeFrequency = number("shakeFrequency", d.shakeFrequency).coerceIn(2f, 20f),
                shakeDecayMs = number("shakeDecayMs", d.shakeDecayMs).coerceIn(40f, 400f),
                shakeRotation = number("shakeRotation", d.shakeRotation).coerceIn(0f, 1f),
                beatSyncStrictness = number("beatSyncStrictness", d.beatSyncStrictness).coerceIn(0f, 1f),
                centerText = json.optString("centerText", d.centerText).take(24),
                centerTextEnabled = json.optBoolean("centerTextEnabled", d.centerTextEnabled),
                centerLogoEnabled = json.optBoolean("centerLogoEnabled", d.centerLogoEnabled),
                centerNameTextEnabled = json.optBoolean("centerNameTextEnabled", d.centerNameTextEnabled),
                centerLogoUri = json.optString("centerLogoUri", "").take(1024)
                    .takeIf { it.isEmpty() || it.startsWith("content://") ||
                        it.startsWith("file://") } ?: "",
                profileNameImageUri = json.optString("profileNameImageUri", "").take(1024)
                    .takeIf { it.isEmpty() || it.startsWith("content://") ||
                        it.startsWith("file://") } ?: "",
                backgroundImageUri = json.optString("backgroundImageUri", "").take(1024)
                    .takeIf { it.isEmpty() || it.startsWith("content://") ||
                        it.startsWith("file://") } ?: "",
                backgroundMirrored = json.optBoolean("backgroundMirrored", false),
                felineEarStyle = enumOr(json.optString("felineEarStyle", FelineEarStyle.CLASSIC.name),
                    FelineEarStyle.values(), FelineEarStyle.CLASSIC),
                rebornShape = enumOr(json.optString("rebornShape", d.rebornShape.name),
                    RebornShape.values(), d.rebornShape),
                rebornPeakHold = json.optBoolean("rebornPeakHold", d.rebornPeakHold),
                rebornDropCollapse = json.optBoolean("rebornDropCollapse", d.rebornDropCollapse),
                rebornBackground = enumOr(json.optString("rebornBackground", d.rebornBackground.name),
                    RebornBackground.values(), d.rebornBackground),
                rebornFloorReflection = json.optBoolean("rebornFloorReflection", d.rebornFloorReflection),
                rebornDolly = number("rebornDolly", d.rebornDolly).coerceIn(0f, 1f),
                rebornDistortion = number("rebornDistortion", d.rebornDistortion).coerceIn(0f, 1f),
                rebornGlitch = number("rebornGlitch", d.rebornGlitch).coerceIn(0f, 1f),
                rebornEmbers = number("rebornEmbers", d.rebornEmbers).coerceIn(0f, 1f),
                rebornMirror = number("rebornMirror", d.rebornMirror).coerceIn(0f, 1f),
                rebornSweep = number("rebornSweep", d.rebornSweep).coerceIn(0f, 1f),
                rebornScan = number("rebornScan", d.rebornScan).coerceIn(0f, 1f),
                rebornAccent = enumOr(json.optString("rebornAccent", d.rebornAccent.name),
                    RebornAccent.values(), d.rebornAccent),
                rebornAccentMix = number("rebornAccentMix", d.rebornAccentMix).coerceIn(0f, 1f),
                rebornHueDrift = number("rebornHueDrift", d.rebornHueDrift).coerceIn(0f, 1f),
                rebornSequence = json.optBoolean("rebornSequence", d.rebornSequence),
                rebornSequenceSeconds = number("rebornSequenceSeconds", d.rebornSequenceSeconds)
                    .coerceIn(RebornSequence.MIN_SECONDS, RebornSequence.MAX_SECONDS),
                cinemaMode = enumOr(json.optString("cinemaMode", d.cinemaMode.name),
                    CinemaMode.values(), d.cinemaMode),
                cinemaFlare = number("cinemaFlare", d.cinemaFlare).coerceIn(0f, 1.5f),
                cinemaBars = json.optBoolean("cinemaBars", d.cinemaBars),
                generativeWorld = enumOr(json.optString("generativeWorld", d.generativeWorld.name),
                    GenerativeWorld.values(), d.generativeWorld),
                worldEnergy = number("worldEnergy", d.worldEnergy).coerceIn(0.2f, 2f),
                worldChaos = number("worldChaos", d.worldChaos).coerceIn(0f, 2f),
                autoPresetOnImport = json.optBoolean("autoPresetOnImport", d.autoPresetOnImport),
                referenceScenePath = json.optString("referenceScenePath", "").take(1024)
                    .takeIf { it.isEmpty() ||
                        it.contains("/avee_scene_archives/") && it.endsWith("/scene.json") }
                    ?: "",
                referenceSceneEditsPath = json.optString("referenceSceneEditsPath", "").take(1024)
                    .takeIf { it.isEmpty() ||
                        it.contains("/avee_scene_edits/") && it.endsWith("/scene.json") }
                    ?: "",
                nativeVizPreviewEnabled = json.optBoolean("nativeVizPreviewEnabled", false),
                vizAlphaFix = json.optBoolean("vizAlphaFix", true),
                vizSkipIntroCurtain = json.optBoolean("vizSkipIntroCurtain", true),
                nativeVizPreviewComposition =
                    json.optInt("nativeVizPreviewComposition", 0).coerceIn(0, 127),
                nativeVizDebugMode =
                    json.optInt("nativeVizDebugMode", 0).coerceIn(0, 7),
                logoPeriodSeconds = number("logoPeriodSeconds", d.logoPeriodSeconds).coerceIn(2f, 20f),
                showTimecode = json.optBoolean("showTimecode", d.showTimecode),
                timerStyle = enumOr(json.optString("timerStyle", d.timerStyle.name),
                    TimerStyle.values(), d.timerStyle),
                timerFx = enumOr(json.optString("timerFx", d.timerFx.name), TimerFx.values(), d.timerFx),
                timerProgress = json.optBoolean("timerProgress", d.timerProgress),
                songCardEnabled = json.optBoolean("songCardEnabled", d.songCardEnabled),
                songTitle = json.optString("songTitle", "").take(40),
                songArtist = json.optString("songArtist", "").take(40),
                songCardMode = enumOr(json.optString("songCardMode", d.songCardMode.name),
                    SongCardMode.values(), d.songCardMode),
                crimson = json.optJSONObject("crimson")?.let { o ->
                    val defaults = CrimsonControls()
                    fun param(name: String, base: Float) =
                        o.optDouble(name, base.toDouble()).toFloat()
                    CrimsonControls(
                        ringLevel = param("ringLevel", defaults.ringLevel),
                        outerBarsLevel = param("outerBarsLevel", defaults.outerBarsLevel),
                        outerBarsWidth = param("outerBarsWidth", defaults.outerBarsWidth),
                        ribbonLevel = param("ribbonLevel", defaults.ribbonLevel),
                        particleLevel = param("particleLevel", defaults.particleLevel),
                        atmosphereLevel = param("atmosphereLevel", defaults.atmosphereLevel),
                        logoScale = param("logoScale", defaults.logoScale),
                        kickRippleLevel = param("kickRippleLevel", defaults.kickRippleLevel),
                        secondLogoScale = param("secondLogoScale", defaults.secondLogoScale),
                        motionLevel = param("motionLevel", defaults.motionLevel)
                    ).sanitized()
                } ?: CrimsonControls(),
                paredao = json.optJSONObject("paredao")?.let { o ->
                    val defaults = ParedaoControls()
                    fun param(name: String, base: Float) =
                        o.optDouble(name, base.toDouble()).toFloat()
                    ParedaoControls(
                        series = enumOr(o.optString("series", defaults.series.name),
                            ParedaoSeries.values(), defaults.series),
                        centerMode = enumOr(o.optString("centerMode", defaults.centerMode.name),
                            ParedaoCenterMode.values(), defaults.centerMode),
                        conePush = param("conePush", defaults.conePush),
                        ledIntensity = param("ledIntensity", defaults.ledIntensity),
                        dropOpen = o.optBoolean("dropOpen", defaults.dropOpen),
                        dropOpenStrength = param("dropOpenStrength", defaults.dropOpenStrength),
                        // Etapa 2 fields: absent in MVP projects, which open
                        // with the etapa 2 defaults (same series/centre/push).
                        choreography = param("choreography", defaults.choreography),
                        camera = param("camera", defaults.camera),
                        smoke = param("smoke", defaults.smoke),
                        embers = param("embers", defaults.embers),
                        maxQualitySsaa = o.optBoolean("maxQualitySsaa",
                            defaults.maxQualitySsaa),
                        // 1.69.0 fields: safe defaults for older projects.
                        showTitle = o.optBoolean("showTitle", defaults.showTitle),
                        customPrimaryHex = o.optString("customPrimaryHex", defaults.customPrimaryHex),
                        customSupportHex = o.optString("customSupportHex", defaults.customSupportHex),
                        shockwave = param("shockwave", defaults.shockwave),
                        preDropSuction = param("preDropSuction", defaults.preDropSuction),
                        lensRain = param("lensRain", defaults.lensRain)
                    ).sanitized()
                } ?: ParedaoControls(),
                signatureStage = json.optJSONObject("signatureStage")?.let { o ->
                    val defaults = SignatureStageControls()
                    fun param(name: String, base: Float) =
                        o.optDouble(name, base.toDouble()).toFloat()
                    SignatureStageControls(
                        palette = enumOr(o.optString("palette", defaults.palette.name),
                            SignatureStagePalette.values(), defaults.palette),
                        centerMode = enumOr(o.optString("centerMode", defaults.centerMode.name),
                            ParedaoCenterMode.values(), defaults.centerMode),
                        bassDrive = param("bassDrive", defaults.bassDrive),
                        lightLevel = param("lightLevel", defaults.lightLevel),
                        atmosphere = param("atmosphere", defaults.atmosphere),
                        impactFx = param("impactFx", defaults.impactFx),
                        showTitle = o.optBoolean("showTitle", defaults.showTitle),
                        customPrimaryHex = o.optString("customPrimaryHex", defaults.customPrimaryHex),
                        customSupportHex = o.optString("customSupportHex", defaults.customSupportHex)
                    ).sanitized()
                } ?: SignatureStageControls(),
                spectrumRing = json.optJSONObject("spectrumRing")?.let { o ->
                    val defaults = SpectrumRingControls()
                    fun param(name: String, base: Float) =
                        o.optDouble(name, base.toDouble()).toFloat()
                    SpectrumRingControls(
                        series = enumOr(o.optString("series", defaults.series.name),
                            SpectrumRingSeries.values(), defaults.series),
                        centerMode = enumOr(o.optString("centerMode", defaults.centerMode.name),
                            SpectrumRingCenter.values(), defaults.centerMode),
                        barCount = o.optInt("barCount", defaults.barCount),
                        barThickness = param("barThickness", defaults.barThickness),
                        barLength = param("barLength", defaults.barLength),
                        circleSize = param("circleSize", defaults.circleSize),
                        glow = param("glow", defaults.glow),
                        particles = param("particles", defaults.particles),
                        bassPunch = param("bassPunch", defaults.bassPunch),
                        mirrored = o.optBoolean("mirrored", defaults.mirrored),
                        peakDots = o.optBoolean("peakDots", defaults.peakDots),
                        showTitle = o.optBoolean("showTitle", defaults.showTitle),
                        customPrimaryHex = o.optString("customPrimaryHex", defaults.customPrimaryHex),
                        customSupportHex = o.optString("customSupportHex", defaults.customSupportHex)
                    ).sanitized()
                } ?: SpectrumRingControls(),
                cover = CoverStageJson.read(json.optJSONObject("cover")),
                exportSize = runCatching { enumValueOf<ExportSize>(json.optString("exportSize")) }
                    .getOrDefault(d.exportSize),
                exportFps = json.optInt("exportFps", d.exportFps).let { if (it in listOf(24,30,60)) it else 30 },
                templateId = json.optString("templateId","")
                    .takeIf { key -> StudioPreset.values().any { it.name == key } } ?: "",
                templateTransition = runCatching {
                    enumValueOf<StudioTransitionKind>(json.optString("templateTransition",
                        d.templateTransition.name))
                }.getOrDefault(d.templateTransition),
                templateTransitionDurationMs =
                    json.optInt("templateTransitionDurationMs",850).coerceIn(200,2500),
                templateTransitionEasing = runCatching {
                    enumValueOf<StudioTransitionEasing>(json.optString("templateTransitionEasing",
                        d.templateTransitionEasing.name))
                }.getOrDefault(d.templateTransitionEasing),
                composition = readComposition(json)
            )
            // The five 5.6 "premium" templates were removed (stacked distortion
            // effects made them unreadable). Their projects open in Feline with
            // the creator's text, logos and audio settings kept.
            if (json.optString("templateId", "") in REMOVED_TEMPLATES)
                return StudioPreset.FELINE.curatedFor(restored)
            // 1.70.0: Saulo Songs was redesigned off Feline Reborn (bars +
            // echo + ears stacked) onto the clean Spectrum Circular scene.
            // Old projects keep name, logos, background, song and their bar
            // count/thickness/size choices; only the drawing changes.
            if (json.optString("templateId", "") == StudioPreset.SAULO_SONGS.name &&
                restored.scene == StudioScene.FELINE_REBORN) {
                val ring = SpectrumRingControls.sauloSongs().copy(
                    barCount = restored.barCount,
                    barThickness = (0.18f + restored.thickness * 0.45f).coerceIn(0.15f, 0.85f),
                    circleSize = (restored.radius / 0.39f).coerceIn(0.55f, 1.45f),
                    glow = restored.glowStrength.coerceIn(0f, 1.6f)
                ).sanitized()
                return restored.copy(scene = StudioScene.SPECTRUM_RING,
                    spectrumRing = ring, showTimecode = false,
                    beatFlash = 0f, flashStrength = 0f, impactFrames = false)
            }
            return restored
    }

    internal val REMOVED_TEMPLATES = setOf("NEBULA_PULSE", "NEON_GRID",
        "LIQUID_AURA", "KALEIDO_BLOOM", "CINEMATIC_EQ")

    fun load(context: Context): VisualizerSettings =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)?.let { runCatching { deserialize(it) }.getOrNull() }
            ?: VisualizerSettings()
}
