package com.eterno.visualizer

import android.content.Context
import org.json.JSONObject

/**
 * Ready-made Cover Stage looks and the channel kit (1.8.0).
 *
 * A look sets only the effects (beat, shake, VHS, colour, sections, particles,
 * ring...). The square and the background (geometry) and the channel's identity
 * (song name, signature, logo, intro/outro) always stay as the creator left them.
 */
enum class CoverLook(val label: String, val subtitle: String) {
    PHONK_DRIFT("Phonk Drift", "Soco no kick, faíscas, vinheta e clarão no drop"),
    VHS_90("VHS 90", "Fita gasta, tela de tubo e glitch na caixa"),
    NEON_CLUB("Neon Club", "Barras em volta da capa, cor arco-íris e chuva neon"),
    LOFI("Lo-fi calmo", "Flutua devagar, poeira, luz vazando e brasas"),
    BRASA("Brasa", "Brasas subindo, contorno laranja e tremor grave"),
    STORM("Tempestade", "Raios nos kicks fortes, chicote e vinheta pesada"),
    DREAM("Sonho 3D", "Fundo fora de foco, brilho, pancada 3D e virada no drop"),
    WORN_TAPE("Fita gasta", "Fita ondulando, interferência e rebobinar no drop")
}

internal object CoverLooks {
    /** The square and the background: a look never moves them. */
    private val GEOMETRY = setOf("layout", "coverSize", "coverFit", "coverVisible", "coverX", "coverY", "bgMode",
        "coverRadius", "coverShadow", "coverBorder",
        "coverBorderColor", "coverGlow", "coverTilt", "bgBlur", "bgZoom", "bgBrightness", "bgSaturation",
        "bgVignette")
    /** Texts, signature, logo and the intro/outro: the channel's identity. */
    private val IDENTITY_PREFIXES = listOf("song", "author", "logo", "intro", "outro", "progress",
        // How the picture follows the audio is the creator's tuning, not part of a look.
        "react")

    // The Shorts player and the end screen are the frame's layout too: a look never
    // removes or restyles them.
    private fun isGeometry(key: String) = key in GEOMETRY || key.startsWith("player") || key.startsWith("end")
    private fun isIdentity(key: String) = IDENTITY_PREFIXES.any { key.startsWith(it) }

    /** [effects] with the geometry (and, if asked, the identity) of [keep]. */
    fun merge(effects: CoverStageControls, keep: CoverStageControls, keepIdentity: Boolean): CoverStageControls {
        val out = CoverStageJson.write(effects)
        val k = CoverStageJson.write(keep)
        k.keys().forEach { key ->
            if (isGeometry(key) || (keepIdentity && isIdentity(key))) out.put(key, k.get(key))
        }
        return CoverStageJson.read(out)
    }

    private fun base(layout: CoverLayout) =
        if (layout == CoverLayout.VITRINE) CoverStageControls.vitrine() else CoverStageControls.spotlight()

    /** The effects of [look] on top of the current square, background and identity. */
    fun apply(look: CoverLook, current: CoverStageControls): CoverStageControls {
        val b = base(current.layout)
        val fx = when (look) {
            CoverLook.PHONK_DRIFT -> b.copy(
                beatAmount = .85f, shakeTrigger = CoverShakeTrigger.KICK, shakeStyle = CoverShakeStyle.PUNCH,
                shakeStrength = .60f, beatVignette = .70f, beatColor = .40f,
                beatColorMode = CoverBeatColorMode.SATURATE, sectionsEnabled = true,
                transitionStyle = CoverTransitionStyle.FLASH, particleStyle = CoverParticleStyle.SPARKS,
                particleAmount = .60f, fxGrain = .14f)
            CoverLook.VHS_90 -> b.copy(
                vhsTracking = .40f, vhsJitter = .35f, vhsChroma = .50f, vhsScanlines = .50f, vhsNoise = .30f,
                vhsTape = .60f, fxCrt = .50f, shakeTrigger = CoverShakeTrigger.SNARE,
                shakeStyle = CoverShakeStyle.GLITCH, shakeStrength = .40f, sectionsEnabled = true,
                transitionStyle = CoverTransitionStyle.GLITCH)
            CoverLook.NEON_CLUB -> b.copy(
                ringStyle = CoverRingStyle.BARS, ringAmount = .70f, beatColor = .50f,
                beatColorMode = CoverBeatColorMode.RAINBOW, particleStyle = CoverParticleStyle.RAIN,
                particleAmount = .50f, shakeTrigger = CoverShakeTrigger.STRONG_KICK,
                shakeStyle = CoverShakeStyle.BOUNCE, shakeStrength = .50f, sectionsEnabled = true,
                transitionStyle = CoverTransitionStyle.ZOOM, fxLightLeak = .30f)
            CoverLook.LOFI -> b.copy(
                beatAmount = .35f, motionTarget = CoverMotionTarget.BOTH, motionStyle = CoverMotionStyle.FLOAT,
                motionAmount = .35f, motionSpeed = .25f, fxGrain = .20f, fxDust = .40f, fxLightLeak = .30f,
                vhsTape = .30f, vhsScanlines = .20f, ringStyle = CoverRingStyle.GLOW, ringAmount = .40f,
                particleStyle = CoverParticleStyle.EMBERS, particleAmount = .30f)
            CoverLook.BRASA -> b.copy(
                particleStyle = CoverParticleStyle.EMBERS, particleAmount = .80f, beatColor = .45f,
                beatColorMode = CoverBeatColorMode.CUSTOM, beatColorHex = "#FF6A2B", beatVignette = .50f,
                ringStyle = CoverRingStyle.GLOW, ringAmount = .60f, ringColor = CoverFxColor.CUSTOM,
                ringColorHex = "#FF8A3D", shakeTrigger = CoverShakeTrigger.KICK,
                shakeStyle = CoverShakeStyle.RUMBLE, shakeStrength = .45f, distortHeat = .30f)
            CoverLook.STORM -> b.copy(
                particleStyle = CoverParticleStyle.LIGHTNING, particleAmount = .80f,
                shakeTrigger = CoverShakeTrigger.STRONG_KICK, shakeStyle = CoverShakeStyle.WHIP,
                shakeStrength = .70f, sectionsEnabled = true, transitionStyle = CoverTransitionStyle.FLASH,
                beatVignette = .80f, ringStyle = CoverRingStyle.WAVE, ringAmount = .60f,
                ringColor = CoverFxColor.WHITE, fxLens = .30f)
            CoverLook.DREAM -> b.copy(
                fxDof = .70f, fxBloom = .40f, fxLightLeak = .25f, shakeTrigger = CoverShakeTrigger.KICK,
                shakeStyle = CoverShakeStyle.SLAM, shakeStrength = .50f, shakeDepth = .60f,
                sectionsEnabled = true, transitionStyle = CoverTransitionStyle.FLIP, fxGrain = .08f)
            CoverLook.WORN_TAPE -> b.copy(
                vhsWarp = .45f, vhsBars = .40f, vhsTape = .55f, vhsScanlines = .35f, vhsNoise = .25f,
                vhsChroma = .40f, shakeTrigger = CoverShakeTrigger.SNARE, shakeStyle = CoverShakeStyle.GLITCH,
                shakeStrength = .35f, sectionsEnabled = true, transitionStyle = CoverTransitionStyle.VHS)
        }
        return merge(fx, current, keepIdentity = true)
    }
}

/**
 * The channel kit: the creator's look and identity (signature, logo, texts),
 * saved once and applied to every new Cover Stage project.
 */
internal data class CoverKit(val cover: CoverStageControls, val logoUri: String)

internal object CoverChannelKit {
    private const val PREFS = "eterno_channel_kit_v1"
    private const val KEY = "kit"

    fun encode(kit: CoverKit): String = JSONObject()
        .put("cover", CoverStageJson.write(kit.cover.sanitized()))
        .put("logoUri", kit.logoUri.take(1024)).toString()

    fun decode(raw: String?): CoverKit? = runCatching {
        val o = JSONObject(raw ?: return null)
        CoverKit(CoverStageJson.read(o.getJSONObject("cover")), o.optString("logoUri", "").take(1024))
    }.getOrNull()

    /** The kit's effects and identity on the project's own square and background. */
    fun applyTo(kit: CoverKit?, settings: VisualizerSettings): VisualizerSettings {
        if (kit == null) return settings
        return settings.copy(cover = CoverLooks.merge(kit.cover, settings.cover, keepIdentity = false),
            centerLogoUri = kit.logoUri.ifEmpty { settings.centerLogoUri })
    }

    fun load(context: Context): CoverKit? =
        decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

    fun save(context: Context, settings: VisualizerSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, encode(CoverKit(settings.cover, settings.centerLogoUri))).apply()
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
    }
}
