package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Cover Stage (1.1.0): YouTube-first templates built around the song's cover art.
 *
 * The cover sits sharp in the centre; the same cover, enlarged and blurred, fills
 * the frame behind it. Every value here is read identically by the live preview
 * and the MP4 export: motion and beat responses are pure functions of media time
 * and of the analysed kick, never of the wall clock.
 */
enum class CoverLayout(val label: String, val subtitle: String) {
    SPOTLIGHT("Capa em Destaque", "Capa nítida no centro sobre ela mesma, ampliada e desfocada"),
    VITRINE("Vitrine Eterna", "Capa em 3D sobre piso de vidro, reflexo, ecos no kick e espectro na cor da capa")
}

/** Which part of the picture answers the kick. */
enum class CoverBeatTarget(val label: String, val background: Boolean, val cover: Boolean) {
    BOTH("Fundo e capa", true, true),
    BACKGROUND("Só o fundo", true, false),
    COVER("Só a capa", false, true),
    NONE("Nenhum", false, false)
}

/** Which part of the picture drifts slowly on its own. */
enum class CoverMotionTarget(val label: String, val background: Boolean, val cover: Boolean) {
    OFF("Parado", false, false),
    BACKGROUND("Só o fundo", true, false),
    COVER("Só a capa", false, true),
    BOTH("Os dois", true, true)
}

/** Corner of the frame for an overlay text. */
enum class CoverCorner(val label: String, val left: Boolean, val top: Boolean) {
    TOP_LEFT("Sup. esq.", true, true),
    TOP_RIGHT("Sup. dir.", false, true),
    BOTTOM_LEFT("Inf. esq.", true, false),
    BOTTOM_RIGHT("Inf. dir.", false, false)
}

/** Light effects for the overlay texts; all driven by media time and the analysed kick. */
enum class CoverTextFx(val label: String) {
    /** Broadcast-style: an accent line draws first, then the text rises and wipes in. */
    REVEAL("Revelar"),
    NONE("Fixo"),
    FADE_IN("Entra suave"),
    BREATHE("Respira"),
    BEAT("Pulsa no beat"),
    SHEEN("Brilho passando")
}

/** When the song name is on screen. */
enum class CoverTextTiming(val label: String) {
    ALWAYS("Sempre"),
    START("No início"),
    END("No final"),
    START_END("Início e final"),
    REPEAT("Repetir"),
    AT_TIME("Num momento")
}

/**
 * All Cover Stage controls. Floats are 0..1 unless the range says otherwise;
 * 0 always means "effect off", so every effect can be removed one by one.
 */
data class CoverStageControls(
    val layout: CoverLayout = CoverLayout.SPOTLIGHT,
    // Cover square.
    /** Side of the square as a fraction of the frame height (.35..1). */
    val coverSize: Float = .84f,
    val coverRadius: Float = 0f,
    val coverShadow: Float = .70f,
    val coverBorder: Float = 0f,
    val coverBorderColor: String = "#FFFFFF",
    /** Halo around the square in the cover's own average colour. */
    val coverGlow: Float = .22f,
    /** 3D angle of the square (0 = flat). */
    val coverTilt: Float = 0f,
    // Background: the same cover, enlarged and blurred.
    val bgBlur: Float = .60f,
    /** Enlargement of the background cover (1..2.5). */
    val bgZoom: Float = 1.60f,
    /** Brightness of the background (.1..1.2). */
    val bgBrightness: Float = .80f,
    /** Colour saturation of the background (0..1.6). */
    val bgSaturation: Float = .95f,
    val bgVignette: Float = .55f,
    // Beat.
    val beatTarget: CoverBeatTarget = CoverBeatTarget.BOTH,
    /** Master strength of every beat response (0..1.5). */
    val beatAmount: Float = .75f,
    /** How much the square grows on the kick. */
    val coverPulse: Float = .45f,
    /** Background beat effects on/off; the amounts below are kept when off. */
    val bgBeatFx: Boolean = true,
    val bgBeatZoom: Float = .45f,
    val bgBeatFlash: Float = .30f,
    /** The blur briefly clears on the kick. */
    val bgBeatFocus: Float = .30f,
    /** A ring wave that runs through the background. */
    val bgBeatShock: Float = 0f,
    val bgBeatSplit: Float = .18f,
    // Slow random drift.
    val motionTarget: CoverMotionTarget = CoverMotionTarget.BOTH,
    val motionAmount: Float = .30f,
    val motionSpeed: Float = .40f,
    val motionRotation: Float = .25f,
    // Light background distortions (0 = off).
    val distortWave: Float = 0f,
    val distortLiquid: Float = .12f,
    val distortSwirl: Float = 0f,
    val distortHeat: Float = 0f,
    val distortSpeed: Float = .40f,
    // Extra effects (0 = off).
    val fxDust: Float = 0f,
    val fxLightLeak: Float = 0f,
    val fxSheen: Float = 0f,
    val fxGrain: Float = .10f,
    /** Frames that leave the square on each kick. */
    val fxEcho: Float = 0f,
    /** Mirror image of the square on a glass floor. */
    val fxReflection: Float = 0f,
    /** Thin spectrum on both sides of the square, in the cover's colour. */
    val fxSpectrum: Float = 0f,
    // Song name and artist (the strings are VisualizerSettings.songTitle / songArtist).
    val songTextEnabled: Boolean = true,
    val songCorner: CoverCorner = CoverCorner.BOTTOM_LEFT,
    val songSize: Float = .35f,
    val songMargin: Float = .45f,
    val songOpacity: Float = .92f,
    val songFx: CoverTextFx = CoverTextFx.REVEAL,
    val songTiming: CoverTextTiming = CoverTextTiming.START_END,
    /** Seconds the name stays on screen each time it appears (2..30). */
    val songShowSeconds: Float = 8f,
    /** REPEAT: seconds between appearances (20..600). */
    val songRepeatSeconds: Float = 90f,
    /** AT_TIME: media second where it appears (0..3600). */
    val songAtSeconds: Float = 30f,
    // The video author's small signature.
    val authorEnabled: Boolean = true,
    val authorText: String = "Saulo Xongs",
    val authorCorner: CoverCorner = CoverCorner.TOP_RIGHT,
    val authorSize: Float = .30f,
    val authorMargin: Float = .45f,
    val authorOpacity: Float = .60f,
    val authorFx: CoverTextFx = CoverTextFx.BREATHE,
    // Automatic intro and outro (seconds of media time).
    val introOutro: Boolean = true,
    val introSeconds: Float = 2f,
    val outroSeconds: Float = 2.5f,
    // Thin progress line at the bottom of the frame (off by default).
    val progressBar: Boolean = false
) {
    fun sanitized() = copy(
        coverSize = coverSize.valid(.35f, 1f, .84f),
        coverRadius = coverRadius.unit(0f),
        coverShadow = coverShadow.unit(.70f),
        coverBorder = coverBorder.unit(0f),
        coverBorderColor = StudioHex.safe(coverBorderColor, "#FFFFFF"),
        coverGlow = coverGlow.unit(.22f),
        coverTilt = coverTilt.unit(0f),
        bgBlur = bgBlur.unit(.60f),
        bgZoom = bgZoom.valid(1f, 2.5f, 1.60f),
        bgBrightness = bgBrightness.valid(.1f, 1.2f, .80f),
        bgSaturation = bgSaturation.valid(0f, 1.6f, .95f),
        bgVignette = bgVignette.unit(.55f),
        beatAmount = beatAmount.valid(0f, 1.5f, .75f),
        coverPulse = coverPulse.unit(.45f),
        bgBeatZoom = bgBeatZoom.unit(.45f),
        bgBeatFlash = bgBeatFlash.unit(.30f),
        bgBeatFocus = bgBeatFocus.unit(.30f),
        bgBeatShock = bgBeatShock.unit(0f),
        bgBeatSplit = bgBeatSplit.unit(.18f),
        motionAmount = motionAmount.unit(.30f),
        motionSpeed = motionSpeed.unit(.40f),
        motionRotation = motionRotation.unit(.25f),
        distortWave = distortWave.unit(0f),
        distortLiquid = distortLiquid.unit(.12f),
        distortSwirl = distortSwirl.unit(0f),
        distortHeat = distortHeat.unit(0f),
        distortSpeed = distortSpeed.unit(.40f),
        fxDust = fxDust.unit(0f),
        fxLightLeak = fxLightLeak.unit(0f),
        fxSheen = fxSheen.unit(0f),
        fxGrain = fxGrain.unit(.10f),
        fxEcho = fxEcho.unit(0f),
        fxReflection = fxReflection.unit(0f),
        fxSpectrum = fxSpectrum.unit(0f),
        songSize = songSize.unit(.35f),
        songMargin = songMargin.unit(.45f),
        songOpacity = songOpacity.unit(.92f),
        songShowSeconds = songShowSeconds.valid(2f, 30f, 8f),
        songRepeatSeconds = songRepeatSeconds.valid(20f, 600f, 90f),
        songAtSeconds = songAtSeconds.valid(0f, 3600f, 30f),
        authorText = authorText.replace('\n', ' ').trim().take(MAX_AUTHOR),
        authorSize = authorSize.unit(.30f),
        authorMargin = authorMargin.unit(.45f),
        authorOpacity = authorOpacity.unit(.60f),
        introSeconds = introSeconds.valid(.5f, 6f, 2f),
        outroSeconds = outroSeconds.valid(.5f, 8f, 2.5f)
    )

    companion object {
        const val MAX_AUTHOR = 40

        /** The founder's template: the reference look, lively but clean. */
        fun spotlight() = CoverStageControls()

        /**
         * Vitrine Eterna: the cover as a product on a glass stage. A slight 3D angle,
         * a reflection, echo frames on the kick and a spectrum drawn in the cover's colour.
         */
        fun vitrine() = CoverStageControls(
            layout = CoverLayout.VITRINE,
            coverSize = .56f, coverRadius = .18f, coverShadow = .80f, coverGlow = .55f,
            coverTilt = .45f,
            bgBlur = .82f, bgZoom = 1.35f, bgBrightness = .42f, bgSaturation = 1.15f, bgVignette = .70f,
            beatTarget = CoverBeatTarget.BOTH, beatAmount = .85f, coverPulse = .35f,
            bgBeatZoom = .30f, bgBeatFlash = .35f, bgBeatFocus = .20f, bgBeatShock = .45f, bgBeatSplit = .12f,
            motionTarget = CoverMotionTarget.BOTH, motionAmount = .40f, motionSpeed = .35f, motionRotation = .20f,
            distortLiquid = .25f, distortSpeed = .30f,
            fxDust = .45f, fxLightLeak = .40f, fxSheen = .55f, fxGrain = .08f,
            fxEcho = .60f, fxReflection = .60f, fxSpectrum = .75f
        )
    }
}

/** Pure Cover Stage math, shared by the renderer and the JVM tests. */
internal object CoverStageMath {
    /** Kick envelope decay (ms). */
    const val KICK_DECAY_MS = 170f
    /** The ring wave and the echo frames live this long after a kick (s). */
    const val SHOCK_SECONDS = 1.2f
    const val ECHO_SECONDS = .9f

    /** 1 at the kick, falling exponentially; 0 when there is no kick. */
    fun kickEnvelope(kickAgeMs: Float, confidence: Float): Float {
        if (kickAgeMs < 0f || !kickAgeMs.isFinite()) return 0f
        return confidence.coerceIn(0f, 1f) * exp(-kickAgeMs / KICK_DECAY_MS)
    }

    /**
     * Beat response for the background and for the square, with the master amount
     * and the chosen target applied. A small share of the bass keeps the picture
     * breathing between kicks.
     */
    fun beatResponse(c: CoverStageControls, kickEnv: Float, bass: Float, out: FloatArray) {
        val drive = (kickEnv + .22f * bass.coerceIn(0f, 1f)).coerceIn(0f, 1.2f) * c.beatAmount
        out[0] = if (c.beatTarget.background) drive else 0f
        out[1] = if (c.beatTarget.cover) drive else 0f
    }

    /**
     * Smooth, bounded (-1..1) drift for x, y and rotation. Three incommensurate
     * sines per axis: it never visibly repeats, and it depends only on media time.
     */
    fun drift(timeSec: Float, speed: Float, seed: Int, out: FloatArray, offset: Int = 0) {
        val rate = .25f + 1.75f * speed.coerceIn(0f, 1f)
        val t = timeSec * rate
        val s = seed * 1.618034f
        for (axis in 0..2) {
            val k = axis * 2.399963f + s
            val v = .55f * sin(t * (.31f + .07f * axis) + k) +
                .30f * sin(t * (.53f + .05f * axis) + 2.1f * k) +
                .15f * sin(t * (.97f + .03f * axis) + 3.7f * k)
            out[offset + axis] = v.coerceIn(-1f, 1f)
        }
    }

    /** Background drift in frame-height units and radians. */
    fun backgroundMotion(c: CoverStageControls, timeSec: Float, out: FloatArray) {
        if (!c.motionTarget.background || c.motionAmount <= 0f) { out.fill(0f, 0, 3); return }
        drift(timeSec, c.motionSpeed, 1, out)
        out[0] *= .045f * c.motionAmount
        out[1] *= .030f * c.motionAmount
        out[2] *= (2.5f * PI.toFloat() / 180f) * c.motionRotation * c.motionAmount
    }

    /** Square drift in frame-height units and radians, plus a 3D sway (yaw, pitch). */
    fun coverMotion(c: CoverStageControls, timeSec: Float, out: FloatArray) {
        val tiltBase = c.coverTilt * .30f
        if (!c.motionTarget.cover || c.motionAmount <= 0f) {
            out.fill(0f, 0, 5); out[3] = tiltBase; out[4] = -tiltBase * .25f; return
        }
        drift(timeSec, c.motionSpeed, 2, out)
        val a = c.motionAmount
        val sway0 = out[0]; val sway1 = out[1]
        out[0] *= .022f * a
        out[1] *= .018f * a
        out[2] *= (3f * PI.toFloat() / 180f) * c.motionRotation * a
        out[3] = tiltBase + c.coverTilt * .16f * a * sway0
        out[4] = -tiltBase * .25f + c.coverTilt * .10f * a * sway1
    }

    /**
     * Square side (frame-height units) for a frame of aspect [aspect] (w/h). In a
     * portrait frame the square is limited by the width, so it never leaves the frame.
     */
    fun coverSide(c: CoverStageControls, aspect: Float): Float =
        min(c.coverSize, aspect * .80f).coerceAtLeast(.1f)

    /**
     * Blur size as a mip level of the cover ([lods] = index of its 1x1 level). On the
     * kick the background focus effect briefly shrinks it.
     */
    fun blurLod(c: CoverStageControls, kickBg: Float, bgFx: Boolean, lods: Float): Float {
        val focus = if (bgFx) (1f - kickBg * c.bgBeatFocus * .65f).coerceIn(0f, 1f) else 1f
        return c.bgBlur * focus * (lods - 1.5f).coerceAtLeast(0f)
    }

    /** Side of the pre-blur target: a sharp background needs more pixels. */
    fun blurTargetSide(c: CoverStageControls): Int = if (c.bgBlur < .2f) 1024 else 512

    /**
     * Intro/outro visibility (0 = black, 1 = fully shown) at [timeSec] for a track of
     * [durationSec]. The outro is skipped when the duration is unknown or too short.
     */
    fun show(c: CoverStageControls, timeSec: Float, durationSec: Float): Float {
        if (!c.introOutro) return 1f
        val t = timeSec.coerceAtLeast(0f)
        var v = smooth(t / c.introSeconds)
        if (durationSec > c.introSeconds + c.outroSeconds + 1f)
            v = min(v, smooth((durationSec - t) / c.outroSeconds))
        return v
    }

    /** Seconds for the song name to come in or go out. */
    const val TEXT_TRANSITION = .9f

    /**
     * How much the song name is on screen (0 hidden .. 1 shown) for its timing.
     * Every appearance has a [TEXT_TRANSITION] in and out, all from media time.
     */
    fun songVisibility(c: CoverStageControls, timeSec: Float, durationSec: Float): Float {
        val first = if (c.introOutro) c.introSeconds * .6f else .4f
        val len = c.songShowSeconds
        // The last appearance ends a little before the outro starts.
        val lastEnd = if (durationSec > 0f)
            durationSec - (if (c.introOutro) c.outroSeconds else 0f) - .5f else -1f
        fun window(start: Float, length: Float) =
            smooth((timeSec - start) / TEXT_TRANSITION) * smooth((start + length - timeSec) / TEXT_TRANSITION)
        return when (c.songTiming) {
            CoverTextTiming.ALWAYS -> smooth((timeSec - first) / TEXT_TRANSITION)
            CoverTextTiming.START -> window(first, len)
            CoverTextTiming.END -> if (lastEnd > len) window(lastEnd - len, len) else 0f
            CoverTextTiming.START_END -> max(window(first, len),
                if (lastEnd > first + 2f * len) window(lastEnd - len, len) else 0f)
            CoverTextTiming.REPEAT -> {
                val period = c.songRepeatSeconds.coerceAtLeast(len + 2f * TEXT_TRANSITION)
                val k = kotlin.math.floor((timeSec - first) / period).coerceAtLeast(0f)
                val start = first + k * period
                if (lastEnd > 0f && start + len > lastEnd + TEXT_TRANSITION) 0f else window(start, len)
            }
            CoverTextTiming.AT_TIME -> window(c.songAtSeconds, len)
        }
    }

    /** Opacity of an overlay text: its own fade, its effect and the intro/outro. */
    fun textAlpha(fx: CoverTextFx, opacity: Float, c: CoverStageControls, timeSec: Float,
                  kickEnv: Float, show: Float): Float {
        val effect = when (fx) {
            CoverTextFx.NONE, CoverTextFx.SHEEN, CoverTextFx.REVEAL -> 1f
            CoverTextFx.FADE_IN -> {
                // Arrives a little after the picture, so the cover is seen first.
                val start = if (c.introOutro) c.introSeconds * .6f else .4f
                smooth((timeSec - start) / 1.2f)
            }
            CoverTextFx.BREATHE -> .62f + .38f * (.5f + .5f * sin(timeSec * (2f * PI.toFloat() / 6f)))
            CoverTextFx.BEAT -> .72f + .28f * kickEnv.coerceIn(0f, 1f)
        }
        return (opacity * effect * show).coerceIn(0f, 1f)
    }

    /**
     * Rectangle (x0, y0, x1, y1) of an overlay text in frame-height units, centre 0,
     * y up. [texAspect] = texture width / height; [height] = text block height.
     */
    fun textRect(corner: CoverCorner, height: Float, margin: Float, texAspect: Float,
                 aspect: Float, out: FloatArray, offset: Int = 0) {
        val m = .02f + .08f * margin
        val w = min(height * texAspect, aspect - 2f * m)
        val h = w / texAspect.coerceAtLeast(.01f)
        val x0 = if (corner.left) -aspect / 2f + m else aspect / 2f - m - w
        val y0 = if (corner.top) .5f - m - h else -.5f + m
        out[offset] = x0; out[offset + 1] = y0; out[offset + 2] = x0 + w; out[offset + 3] = y0 + h
    }

    /** Height of the song block (title + artist) and of the author line. */
    fun songHeight(c: CoverStageControls) = .07f + .13f * c.songSize
    fun authorHeight(c: CoverStageControls) = .022f + .05f * c.authorSize

    private fun smooth(x: Float): Float {
        val k = x.coerceIn(0f, 1f)
        return k * k * (3f - 2f * k)
    }

    /** Square centre height: the Vitrine lifts it to leave room for the floor. */
    fun coverCenterY(c: CoverStageControls, aspect: Float): Float =
        if (c.layout == CoverLayout.VITRINE) .07f * min(1f, coverSide(c, aspect) / .56f) else 0f
}

private fun Float.valid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

private fun Float.unit(fallback: Float): Float = valid(0f, 1f, fallback)

/** Nested "cover" object of the project JSON. Missing keys fall back to the defaults. */
internal object CoverStageJson {
    fun write(c: CoverStageControls): org.json.JSONObject = org.json.JSONObject().apply {
        put("layout", c.layout.name)
        put("coverSize", c.coverSize.toDouble())
        put("coverRadius", c.coverRadius.toDouble())
        put("coverShadow", c.coverShadow.toDouble())
        put("coverBorder", c.coverBorder.toDouble())
        put("coverBorderColor", c.coverBorderColor)
        put("coverGlow", c.coverGlow.toDouble())
        put("coverTilt", c.coverTilt.toDouble())
        put("bgBlur", c.bgBlur.toDouble())
        put("bgZoom", c.bgZoom.toDouble())
        put("bgBrightness", c.bgBrightness.toDouble())
        put("bgSaturation", c.bgSaturation.toDouble())
        put("bgVignette", c.bgVignette.toDouble())
        put("beatTarget", c.beatTarget.name)
        put("beatAmount", c.beatAmount.toDouble())
        put("coverPulse", c.coverPulse.toDouble())
        put("bgBeatFx", c.bgBeatFx)
        put("bgBeatZoom", c.bgBeatZoom.toDouble())
        put("bgBeatFlash", c.bgBeatFlash.toDouble())
        put("bgBeatFocus", c.bgBeatFocus.toDouble())
        put("bgBeatShock", c.bgBeatShock.toDouble())
        put("bgBeatSplit", c.bgBeatSplit.toDouble())
        put("motionTarget", c.motionTarget.name)
        put("motionAmount", c.motionAmount.toDouble())
        put("motionSpeed", c.motionSpeed.toDouble())
        put("motionRotation", c.motionRotation.toDouble())
        put("distortWave", c.distortWave.toDouble())
        put("distortLiquid", c.distortLiquid.toDouble())
        put("distortSwirl", c.distortSwirl.toDouble())
        put("distortHeat", c.distortHeat.toDouble())
        put("distortSpeed", c.distortSpeed.toDouble())
        put("fxDust", c.fxDust.toDouble())
        put("fxLightLeak", c.fxLightLeak.toDouble())
        put("fxSheen", c.fxSheen.toDouble())
        put("fxGrain", c.fxGrain.toDouble())
        put("fxEcho", c.fxEcho.toDouble())
        put("fxReflection", c.fxReflection.toDouble())
        put("fxSpectrum", c.fxSpectrum.toDouble())
        put("songTextEnabled", c.songTextEnabled)
        put("songCorner", c.songCorner.name)
        put("songSize", c.songSize.toDouble())
        put("songMargin", c.songMargin.toDouble())
        put("songOpacity", c.songOpacity.toDouble())
        put("songFx", c.songFx.name)
        put("songTiming", c.songTiming.name)
        put("songShowSeconds", c.songShowSeconds.toDouble())
        put("songRepeatSeconds", c.songRepeatSeconds.toDouble())
        put("songAtSeconds", c.songAtSeconds.toDouble())
        put("authorEnabled", c.authorEnabled)
        put("authorText", c.authorText)
        put("authorCorner", c.authorCorner.name)
        put("authorSize", c.authorSize.toDouble())
        put("authorMargin", c.authorMargin.toDouble())
        put("authorOpacity", c.authorOpacity.toDouble())
        put("authorFx", c.authorFx.name)
        put("introOutro", c.introOutro)
        put("introSeconds", c.introSeconds.toDouble())
        put("outroSeconds", c.outroSeconds.toDouble())
        put("progressBar", c.progressBar)
    }

    fun read(o: org.json.JSONObject?): CoverStageControls {
        val d = CoverStageControls()
        if (o == null) return d
        fun f(name: String, base: Float) = o.optDouble(name, base.toDouble()).toFloat()
        return CoverStageControls(
            layout = CoverLayout.values().firstOrNull { it.name == o.optString("layout") } ?: d.layout,
            coverSize = f("coverSize", d.coverSize),
            coverRadius = f("coverRadius", d.coverRadius),
            coverShadow = f("coverShadow", d.coverShadow),
            coverBorder = f("coverBorder", d.coverBorder),
            coverBorderColor = o.optString("coverBorderColor", d.coverBorderColor),
            coverGlow = f("coverGlow", d.coverGlow),
            coverTilt = f("coverTilt", d.coverTilt),
            bgBlur = f("bgBlur", d.bgBlur),
            bgZoom = f("bgZoom", d.bgZoom),
            bgBrightness = f("bgBrightness", d.bgBrightness),
            bgSaturation = f("bgSaturation", d.bgSaturation),
            bgVignette = f("bgVignette", d.bgVignette),
            beatTarget = CoverBeatTarget.values().firstOrNull { it.name == o.optString("beatTarget") }
                ?: d.beatTarget,
            beatAmount = f("beatAmount", d.beatAmount),
            coverPulse = f("coverPulse", d.coverPulse),
            bgBeatFx = o.optBoolean("bgBeatFx", d.bgBeatFx),
            bgBeatZoom = f("bgBeatZoom", d.bgBeatZoom),
            bgBeatFlash = f("bgBeatFlash", d.bgBeatFlash),
            bgBeatFocus = f("bgBeatFocus", d.bgBeatFocus),
            bgBeatShock = f("bgBeatShock", d.bgBeatShock),
            bgBeatSplit = f("bgBeatSplit", d.bgBeatSplit),
            motionTarget = CoverMotionTarget.values().firstOrNull { it.name == o.optString("motionTarget") }
                ?: d.motionTarget,
            motionAmount = f("motionAmount", d.motionAmount),
            motionSpeed = f("motionSpeed", d.motionSpeed),
            motionRotation = f("motionRotation", d.motionRotation),
            distortWave = f("distortWave", d.distortWave),
            distortLiquid = f("distortLiquid", d.distortLiquid),
            distortSwirl = f("distortSwirl", d.distortSwirl),
            distortHeat = f("distortHeat", d.distortHeat),
            distortSpeed = f("distortSpeed", d.distortSpeed),
            fxDust = f("fxDust", d.fxDust),
            fxLightLeak = f("fxLightLeak", d.fxLightLeak),
            fxSheen = f("fxSheen", d.fxSheen),
            fxGrain = f("fxGrain", d.fxGrain),
            fxEcho = f("fxEcho", d.fxEcho),
            fxReflection = f("fxReflection", d.fxReflection),
            fxSpectrum = f("fxSpectrum", d.fxSpectrum),
            songTextEnabled = o.optBoolean("songTextEnabled", false),
            songCorner = CoverCorner.values().firstOrNull { it.name == o.optString("songCorner") } ?: d.songCorner,
            songSize = f("songSize", d.songSize),
            songMargin = f("songMargin", d.songMargin),
            songOpacity = f("songOpacity", d.songOpacity),
            songFx = CoverTextFx.values().firstOrNull { it.name == o.optString("songFx") } ?: d.songFx,
            songTiming = CoverTextTiming.values().firstOrNull { it.name == o.optString("songTiming") }
                ?: d.songTiming,
            songShowSeconds = f("songShowSeconds", d.songShowSeconds),
            songRepeatSeconds = f("songRepeatSeconds", d.songRepeatSeconds),
            songAtSeconds = f("songAtSeconds", d.songAtSeconds),
            // Projects saved before these keys existed keep their look: no
            // signature, no fades, no song name unless the user turns them on.
            authorEnabled = o.optBoolean("authorEnabled", false),
            authorText = o.optString("authorText", d.authorText),
            authorCorner = CoverCorner.values().firstOrNull { it.name == o.optString("authorCorner") } ?: d.authorCorner,
            authorSize = f("authorSize", d.authorSize),
            authorMargin = f("authorMargin", d.authorMargin),
            authorOpacity = f("authorOpacity", d.authorOpacity),
            authorFx = CoverTextFx.values().firstOrNull { it.name == o.optString("authorFx") } ?: d.authorFx,
            introOutro = o.optBoolean("introOutro", false),
            introSeconds = f("introSeconds", d.introSeconds),
            outroSeconds = f("outroSeconds", d.outroSeconds),
            progressBar = o.optBoolean("progressBar", d.progressBar)
        ).sanitized()
    }
}
