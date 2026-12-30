package com.eterno.visualizer

import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject

/**
 * Player Caleidoscópio (1.74.0, block 74): a dark glass player card floating
 * over a kaleidoscope made from the song cover itself, mirrored and slowly
 * turning with the bass. Recreated original from the founder's reference
 * video (glass card, cover on the left, NOW PLAYING + mini EQ, title/artist,
 * live waveform with elapsed/remaining, heart/prev/pause/next/earbuds,
 * volume bar, card shaking and splitting RGB on the kick, fade in/out) with
 * the Saulo Songs identity (crowned SS in the card corner, brand pink/purple
 * series) and total customization: practically every element can be shown,
 * hidden, resized, recoloured or calmed down from Personalizar.
 *
 * Controls live in grouped holders inside this data class, outside
 * [CoverStageControls] (JVM constructor limit, block 62 lesson), stored as
 * one JSON object. The defaults are the reference look; an old project has
 * no kaleido object and opens with these defaults while its scene stays
 * whatever it was, so nothing already saved changes picture. Every field is
 * consumed by [KaleidoPlayerShader] through the renderer, in preview and
 * MP4 alike; all motion is a function of media time + analysed audio.
 */

/** Colour series: accent (waveform, EQ, progress, glow) + support. */
enum class KaleidoSeries(
    val label: String,
    val subtitle: String,
    val accent: Color,
    val support: Color
) {
    MARCA("Marca Saulo Songs", "Rosa neon e roxo, a identidade do canal",
        Color(0xFFFF2E88), Color(0xFF7B2FFF)),
    ROXO("Roxo do vídeo", "Roxo e magenta, o clima da referência",
        Color(0xFFB06BFF), Color(0xFFFF4FD8)),
    HARDTEKK("Hardtekk", "Vermelho e laranja brasa, para o hardtekkk pesado",
        Color(0xFFFF1E1E), Color(0xFFFF6A00)),
    FUNK("Funk", "Ciano e verde-água, para funk brasileiro",
        Color(0xFF00E5FF), Color(0xFF00FFB2)),
    CUSTOM("Personalizada", "Escolha as cores livres do destaque e do apoio",
        Color(0xFFFF2E88), Color(0xFF7B2FFF))
}

/** What lives behind the glass card. */
enum class KaleidoBackground(val label: String, val subtitle: String) {
    CALEIDOSCOPIO("Caleidoscópio da capa", "A capa espelhada girando devagar atrás do cartão"),
    CAPA_DESFOCADA("Capa desfocada", "A capa borrada e escurecida atrás do cartão"),
    PRETO("Preto puro", "Preto total atrás do cartão, sem fundo"),
    GRADIENTE("Gradiente da marca", "Rosa e roxo da marca, sem precisar de capa")
}

/** What fills the square art slot inside the card. */
enum class KaleidoArtMode(val label: String, val subtitle: String) {
    CAPA("Capa da música", "A capa quadrada grande, como no vídeo"),
    LOGO("Logo próprio", "Seu logo PNG transparente no lugar da capa"),
    SS("SS com coroa", "O monograma SS coroado do canal no lugar da capa")
}

/** Card framing: whole card, position, cover and glass. */
data class KaleidoCard(
    /** Whole card scale. 1 = reference framing. */
    val scale: Float = 1f,
    /** Horizontal shift, in half-height units. */
    val offsetX: Float = 0f,
    /** Vertical shift, in half-height units (positive = up). */
    val offsetY: Float = 0f,
    /** Cover square scale inside the card. */
    val coverScale: Float = 1f,
    /** Glass darkness/opacity: 1 = dark glass, lower = more see-through. */
    val glass: Float = 1f,
    /** Neon border glow around the card. */
    val borderGlow: Float = 0.7f
) {
    fun sanitized() = copy(
        scale = scale.kaleidoValid(0.45f, 1.25f, 1f),
        offsetX = offsetX.kaleidoValid(-0.6f, 0.6f, 0f),
        offsetY = offsetY.kaleidoValid(-0.45f, 0.45f, 0f),
        coverScale = coverScale.kaleidoValid(0.45f, 1.25f, 1f),
        glass = glass.kaleidoValid(0.25f, 1f, 1f),
        borderGlow = borderGlow.kaleidoValid(0f, 1.6f, 0.7f)
    )
}

/** Kaleidoscope backdrop behaviour. */
data class KaleidoBackdrop(
    /** How strong/bright the kaleidoscope reads. */
    val intensity: Float = 1f,
    /** Slow turning speed; negative turns the other way, 0 = still. */
    val speed: Float = 1f,
    /** Mirror wedges of the kaleidoscope. */
    val mirrors: Int = 8,
    /** Extra darkening so the card pops. */
    val darkness: Float = 0.35f
) {
    fun sanitized() = copy(
        intensity = intensity.kaleidoValid(0f, 1.8f, 1f),
        speed = speed.kaleidoValid(-2f, 2f, 1f),
        mirrors = mirrors.coerceIn(4, 16),
        darkness = darkness.kaleidoValid(0f, 0.85f, 0.35f)
    )
}

/**
 * Kick/drop reaction of the card, each force separate. 1.75.0: the
 * founder found the 1.74.0 shake weak, so a NEW template starts about
 * twice as strong and every force runs 0..300% (0 = off, still card).
 * A saved project carries its own values in JSON and opens as saved.
 * No flash or strobe at any setting: only offset, warp and RGB split.
 */
data class KaleidoMotion(
    val shake: Float = 1.1f,
    val distort: Float = 0.9f,
    val rgbSplit: Float = 0.9f,
    /** Card breathing/pulse on the beat. */
    val pulse: Float = 0.9f
) {
    fun sanitized() = copy(
        shake = shake.kaleidoValid(0f, MAX_FORCE, 1.1f),
        distort = distort.kaleidoValid(0f, MAX_FORCE, 0.9f),
        rgbSplit = rgbSplit.kaleidoValid(0f, MAX_FORCE, 0.9f),
        pulse = pulse.kaleidoValid(0f, MAX_FORCE, 0.9f)
    )

    companion object {
        /** 300%: hardtekkk territory, still offset/warp only. */
        const val MAX_FORCE = 3f
    }
}

/** The live waveform line, its colour and the clocks beside it. */
data class KaleidoWave(
    val show: Boolean = true,
    /** Waveform height. 1 = reference height. */
    val height: Float = 1f,
    /** Paint the played part in the accent colour (progress). */
    val showProgress: Boolean = true,
    /** Elapsed / remaining clocks beside the waveform. */
    val showTimes: Boolean = true,
    /** True = waveform follows the accent; false = free HEX below. */
    val useAccent: Boolean = true,
    val waveHex: String = "#FF2E88"
) {
    fun sanitized() = copy(
        height = height.kaleidoValid(0.25f, 2f, 1f),
        waveHex = StudioHex.safe(waveHex, "#FF2E88")
    )
}

/** Every drawn button can be hidden on its own; volume level is drawable. */
data class KaleidoButtons(
    val heart: Boolean = true,
    val previous: Boolean = true,
    val pause: Boolean = true,
    val next: Boolean = true,
    val earbuds: Boolean = true,
    val volume: Boolean = true,
    /** Where the volume knob sits, 0..1. */
    val volumeLevel: Float = 0.78f
) {
    fun sanitized() = copy(
        volumeLevel = volumeLevel.kaleidoValid(0f, 1f, 0.78f)
    )
}

/** NOW PLAYING line, mini EQ, title and artist. */
data class KaleidoText(
    val showNowPlaying: Boolean = true,
    /** Editable kicker text (drawn uppercase, like the reference). */
    val nowPlayingText: String = "NOW PLAYING",
    /** Mini equalizer bars beside the kicker, driven by the spectrum. */
    val showEq: Boolean = true,
    val showTitle: Boolean = true,
    val showArtist: Boolean = true,
    val titleScale: Float = 1f
) {
    fun sanitized() = copy(
        nowPlayingText = nowPlayingText.take(24),
        titleScale = titleScale.kaleidoValid(0.55f, 1.6f, 1f)
    )
}

/** Fade in/out over the exported window (the whole song in preview). */
data class KaleidoFade(
    val enabled: Boolean = true,
    val inSeconds: Float = 1.2f,
    val outSeconds: Float = 1.2f
) {
    fun sanitized() = copy(
        inSeconds = inSeconds.kaleidoValid(0f, 6f, 1.2f),
        outSeconds = outSeconds.kaleidoValid(0f, 6f, 1.2f)
    )
}

data class KaleidoPlayerControls(
    val series: KaleidoSeries = KaleidoSeries.MARCA,
    val background: KaleidoBackground = KaleidoBackground.CALEIDOSCOPIO,
    val artMode: KaleidoArtMode = KaleidoArtMode.CAPA,
    /** Free colours used when [series] is [KaleidoSeries.CUSTOM]. */
    val accentHex: String = "#FF2E88",
    val supportHex: String = "#7B2FFF",
    val card: KaleidoCard = KaleidoCard(),
    val backdrop: KaleidoBackdrop = KaleidoBackdrop(),
    val motion: KaleidoMotion = KaleidoMotion(),
    val wave: KaleidoWave = KaleidoWave(),
    val buttons: KaleidoButtons = KaleidoButtons(),
    val text: KaleidoText = KaleidoText(),
    val fade: KaleidoFade = KaleidoFade()
) {
    fun resolvedAccent(): Color =
        if (series == KaleidoSeries.CUSTOM)
            StudioHex.color(accentHex, series.accent) else series.accent

    fun resolvedSupport(): Color =
        if (series == KaleidoSeries.CUSTOM)
            StudioHex.color(supportHex, series.support) else series.support

    /** Waveform colour: the accent, or its own free HEX. */
    fun resolvedWave(): Color =
        if (wave.useAccent) resolvedAccent()
        else StudioHex.color(wave.waveHex, resolvedAccent())

    fun sanitized() = copy(
        accentHex = StudioHex.safe(accentHex, "#FF2E88"),
        supportHex = StudioHex.safe(supportHex, "#7B2FFF"),
        card = card.sanitized(),
        backdrop = backdrop.sanitized(),
        motion = motion.sanitized(),
        wave = wave.sanitized(),
        buttons = buttons.sanitized(),
        text = text.sanitized(),
        fade = fade.sanitized()
    )

    companion object {
        /** Template factory: the reference look in the brand series. */
        fun player() = KaleidoPlayerControls()
    }
}

/**
 * One-tap looks inside the customization panel. A preset restyles colours,
 * background and reaction but keeps the creator's framing (card size and
 * position, cover size), texts, button visibility and fade — applying one
 * never wipes manual adjustments of those.
 */
enum class KaleidoPreset(val label: String, val subtitle: String) {
    ROXO_VIDEO("Roxo do vídeo", "O clima roxo da referência, tremida moderada"),
    MARCA("Marca Saulo Songs", "Rosa e roxo do canal, caleidoscópio vivo"),
    HARDTEKK("Hardtekk pesado", "Vermelho, tremida e RGB fortes no grave"),
    LIMPO("Limpo e calmo", "Sem tremida: capa desfocada e cartão parado");

    fun applyTo(current: KaleidoPlayerControls): KaleidoPlayerControls {
        val base = current.sanitized()
        val styled = when (this) {
            ROXO_VIDEO -> base.copy(
                series = KaleidoSeries.ROXO,
                background = KaleidoBackground.CALEIDOSCOPIO,
                backdrop = base.backdrop.copy(intensity = 1.1f, speed = 1f,
                    mirrors = 8, darkness = 0.30f),
                motion = KaleidoMotion(shake = 0.9f, distort = 0.8f,
                    rgbSplit = 0.8f, pulse = 0.8f),
                card = base.card.copy(glass = 1f, borderGlow = 0.6f)
            )
            MARCA -> base.copy(
                series = KaleidoSeries.MARCA,
                background = KaleidoBackground.CALEIDOSCOPIO,
                backdrop = base.backdrop.copy(intensity = 1f, speed = 1f,
                    mirrors = 8, darkness = 0.35f),
                motion = KaleidoMotion(),
                card = base.card.copy(glass = 1f, borderGlow = 0.8f)
            )
            HARDTEKK -> base.copy(
                series = KaleidoSeries.HARDTEKK,
                background = KaleidoBackground.CALEIDOSCOPIO,
                backdrop = base.backdrop.copy(intensity = 1.2f, speed = 1.3f,
                    mirrors = 10, darkness = 0.40f),
                motion = KaleidoMotion(shake = 1.8f, distort = 1.5f,
                    rgbSplit = 1.5f, pulse = 1.4f),
                card = base.card.copy(glass = 1f, borderGlow = 1f)
            )
            LIMPO -> base.copy(
                background = KaleidoBackground.CAPA_DESFOCADA,
                backdrop = base.backdrop.copy(intensity = 0.9f, speed = 0f,
                    darkness = 0.45f),
                motion = KaleidoMotion(shake = 0f, distort = 0f,
                    rgbSplit = 0f, pulse = 0.25f),
                card = base.card.copy(glass = 0.92f, borderGlow = 0.35f)
            )
        }
        return styled.sanitized()
    }
}

/**
 * Pure media-time logic shared by renderer and tests: card framing per
 * format, fade over the exported window and the kick shake offset.
 * Everything is a function of media time + analysed audio, so preview and
 * MP4 land on the same frame. No flash: the shake is a moderate offset
 * driven by the decaying kick envelope.
 */
internal object KaleidoPlayerLogic {
    /** Card half width in half-height units (frame half-height = 1). */
    fun cardHalfW(portrait: Boolean, scale: Float): Float {
        val base = if (portrait) 0.50f else 1.28f
        return (base * scale.coerceIn(0.45f, 1.25f)).coerceIn(0.20f, 1.55f)
    }

    /** Card half height: the reference card is wide; 9:16 stacks taller. */
    fun cardHalfH(portrait: Boolean, scale: Float): Float {
        val base = if (portrait) 0.70f else 0.62f
        return (base * scale.coerceIn(0.45f, 1.25f)).coerceIn(0.24f, 0.80f)
    }

    /** Card centre height: 9:16 sits above the TikTok caption zone. */
    fun centerY(portrait: Boolean, offsetY: Float): Float =
        (if (portrait) 0.12f else 0.0f) + offsetY.coerceIn(-0.45f, 0.45f)

    /**
     * Fade alpha 0..1 at [mediaSec] inside the window [startSec, endSec]
     * (export hook window, or the whole song). Disabled, a zero duration or
     * an unknown end means fully visible; a window shorter than both fades
     * still peaks in the middle instead of staying dark.
     */
    fun fadeAlpha(mediaSec: Float, startSec: Float, endSec: Float,
                  fade: KaleidoFade): Float {
        val f = fade.sanitized()
        if (!f.enabled) return 1f
        val t = mediaSec - startSec
        if (t < 0f) return 0f
        var alpha = 1f
        if (f.inSeconds > 0.01f) {
            val x = (t / f.inSeconds).coerceIn(0f, 1f)
            alpha = minOf(alpha, x * x * (3f - 2f * x))
        }
        if (endSec.isFinite() && endSec > startSec && f.outSeconds > 0.01f) {
            val left = endSec - mediaSec
            if (left < 0f) return 0f
            val x = (left / f.outSeconds).coerceIn(0f, 1f)
            alpha = minOf(alpha, x * x * (3f - 2f * x))
        }
        return alpha.coerceIn(0f, 1f)
    }

    /**
     * Shake offset in half-height units. Amplitude follows the kick
     * envelope (bass/drop hits move, quiet parts rest); direction jitters
     * on incommensurate sines of media time. Moderate by design: at the
     * template default 1.1 and a full kick it is ~1.4% of the frame
     * height; at 300% about 3.9%, a hard punch that never flashes.
     */
    fun shakeOffset(mediaMs: Long, kickEnvelope: Float,
                    strength: Float): Pair<Float, Float> {
        val amp = 0.026f * strength.coerceIn(0f, KaleidoMotion.MAX_FORCE) *
            kickEnvelope.coerceIn(0f, 1.2f)
        if (amp <= 0f) return 0f to 0f
        val t = mediaMs.coerceAtLeast(0L) / 1000f
        val x = (sin(t * 51.7f) + 0.6f * sin(t * 33.1f + 1.7f)) / 1.6f * amp
        val y = (cos(t * 47.9f + 0.4f) + 0.6f * sin(t * 29.7f)) / 1.6f * amp
        return x to y
    }

    /** Card pulse scale on the beat/kick (breathing, never a flash). */
    fun pulseScale(kickEnvelope: Float, beat: Float, amount: Float): Float =
        1f + amount.coerceIn(0f, KaleidoMotion.MAX_FORCE) *
            (0.016f * kickEnvelope.coerceIn(0f, 1.2f) +
                0.006f * beat.coerceIn(0f, 1f))
}

private fun Float.kaleidoValid(low: Float, high: Float, fallback: Float): Float =
    if (isFinite()) coerceIn(low, high) else fallback

/**
 * JSON for [KaleidoPlayerControls], kept out of VisualizerProjectStore so
 * its serialize/deserialize methods stay under the JVM method-size limit.
 * Absent object (old projects) reads as the defaults; absent groups inside
 * it read as the group defaults.
 */
internal object KaleidoPlayerJson {
    fun write(controls: KaleidoPlayerControls): JSONObject {
        val c = controls.sanitized()
        return JSONObject().apply {
            put("series", c.series.name)
            put("background", c.background.name)
            put("artMode", c.artMode.name)
            put("accentHex", c.accentHex)
            put("supportHex", c.supportHex)
            put("card", JSONObject().apply {
                put("scale", c.card.scale.toDouble())
                put("offsetX", c.card.offsetX.toDouble())
                put("offsetY", c.card.offsetY.toDouble())
                put("coverScale", c.card.coverScale.toDouble())
                put("glass", c.card.glass.toDouble())
                put("borderGlow", c.card.borderGlow.toDouble())
            })
            put("backdrop", JSONObject().apply {
                put("intensity", c.backdrop.intensity.toDouble())
                put("speed", c.backdrop.speed.toDouble())
                put("mirrors", c.backdrop.mirrors)
                put("darkness", c.backdrop.darkness.toDouble())
            })
            put("motion", JSONObject().apply {
                put("shake", c.motion.shake.toDouble())
                put("distort", c.motion.distort.toDouble())
                put("rgbSplit", c.motion.rgbSplit.toDouble())
                put("pulse", c.motion.pulse.toDouble())
            })
            put("wave", JSONObject().apply {
                put("show", c.wave.show)
                put("height", c.wave.height.toDouble())
                put("showProgress", c.wave.showProgress)
                put("showTimes", c.wave.showTimes)
                put("useAccent", c.wave.useAccent)
                put("waveHex", c.wave.waveHex)
            })
            put("buttons", JSONObject().apply {
                put("heart", c.buttons.heart)
                put("previous", c.buttons.previous)
                put("pause", c.buttons.pause)
                put("next", c.buttons.next)
                put("earbuds", c.buttons.earbuds)
                put("volume", c.buttons.volume)
                put("volumeLevel", c.buttons.volumeLevel.toDouble())
            })
            put("text", JSONObject().apply {
                put("showNowPlaying", c.text.showNowPlaying)
                put("nowPlayingText", c.text.nowPlayingText)
                put("showEq", c.text.showEq)
                put("showTitle", c.text.showTitle)
                put("showArtist", c.text.showArtist)
                put("titleScale", c.text.titleScale.toDouble())
            })
            put("fade", JSONObject().apply {
                put("enabled", c.fade.enabled)
                put("inSeconds", c.fade.inSeconds.toDouble())
                put("outSeconds", c.fade.outSeconds.toDouble())
            })
        }
    }

    fun read(o: JSONObject?): KaleidoPlayerControls {
        if (o == null) return KaleidoPlayerControls()
        val d = KaleidoPlayerControls()
        fun JSONObject?.param(name: String, base: Float) =
            this?.optDouble(name, base.toDouble())?.toFloat() ?: base
        fun JSONObject?.flag(name: String, base: Boolean) =
            this?.optBoolean(name, base) ?: base
        fun <T : Enum<T>> enumOr(raw: String?, values: Array<T>, fallback: T): T =
            values.firstOrNull { it.name == raw } ?: fallback
        val card = o.optJSONObject("card")
        val backdrop = o.optJSONObject("backdrop")
        val motion = o.optJSONObject("motion")
        val wave = o.optJSONObject("wave")
        val buttons = o.optJSONObject("buttons")
        val text = o.optJSONObject("text")
        val fade = o.optJSONObject("fade")
        return KaleidoPlayerControls(
            series = enumOr(o.optString("series", d.series.name),
                KaleidoSeries.values(), d.series),
            background = enumOr(o.optString("background", d.background.name),
                KaleidoBackground.values(), d.background),
            artMode = enumOr(o.optString("artMode", d.artMode.name),
                KaleidoArtMode.values(), d.artMode),
            accentHex = o.optString("accentHex", d.accentHex),
            supportHex = o.optString("supportHex", d.supportHex),
            card = KaleidoCard(
                scale = card.param("scale", d.card.scale),
                offsetX = card.param("offsetX", d.card.offsetX),
                offsetY = card.param("offsetY", d.card.offsetY),
                coverScale = card.param("coverScale", d.card.coverScale),
                glass = card.param("glass", d.card.glass),
                borderGlow = card.param("borderGlow", d.card.borderGlow)
            ),
            backdrop = KaleidoBackdrop(
                intensity = backdrop.param("intensity", d.backdrop.intensity),
                speed = backdrop.param("speed", d.backdrop.speed),
                mirrors = backdrop?.optInt("mirrors", d.backdrop.mirrors)
                    ?: d.backdrop.mirrors,
                darkness = backdrop.param("darkness", d.backdrop.darkness)
            ),
            motion = KaleidoMotion(
                shake = motion.param("shake", d.motion.shake),
                distort = motion.param("distort", d.motion.distort),
                rgbSplit = motion.param("rgbSplit", d.motion.rgbSplit),
                pulse = motion.param("pulse", d.motion.pulse)
            ),
            wave = KaleidoWave(
                show = wave.flag("show", d.wave.show),
                height = wave.param("height", d.wave.height),
                showProgress = wave.flag("showProgress", d.wave.showProgress),
                showTimes = wave.flag("showTimes", d.wave.showTimes),
                useAccent = wave.flag("useAccent", d.wave.useAccent),
                waveHex = wave?.optString("waveHex", d.wave.waveHex)
                    ?: d.wave.waveHex
            ),
            buttons = KaleidoButtons(
                heart = buttons.flag("heart", d.buttons.heart),
                previous = buttons.flag("previous", d.buttons.previous),
                pause = buttons.flag("pause", d.buttons.pause),
                next = buttons.flag("next", d.buttons.next),
                earbuds = buttons.flag("earbuds", d.buttons.earbuds),
                volume = buttons.flag("volume", d.buttons.volume),
                volumeLevel = buttons.param("volumeLevel", d.buttons.volumeLevel)
            ),
            text = KaleidoText(
                showNowPlaying = text.flag("showNowPlaying", d.text.showNowPlaying),
                nowPlayingText = text?.optString("nowPlayingText",
                    d.text.nowPlayingText) ?: d.text.nowPlayingText,
                showEq = text.flag("showEq", d.text.showEq),
                showTitle = text.flag("showTitle", d.text.showTitle),
                showArtist = text.flag("showArtist", d.text.showArtist),
                titleScale = text.param("titleScale", d.text.titleScale)
            ),
            fade = KaleidoFade(
                enabled = fade.flag("enabled", d.fade.enabled),
                inSeconds = fade.param("inSeconds", d.fade.inSeconds),
                outSeconds = fade.param("outSeconds", d.fade.outSeconds)
            )
        ).sanitized()
    }
}
