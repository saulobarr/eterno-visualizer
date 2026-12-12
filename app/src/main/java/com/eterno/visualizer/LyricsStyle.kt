package com.eterno.visualizer

import org.json.JSONObject

/**
 * Lyrics Studio (separate workspace): the look of the text, its animation, how it
 * follows the beat and what sits behind it. Everything here is plain data, saved
 * with the project and read by the same renderer for preview and export.
 */

/** System families only (no download), plus a font file the creator imports. */
enum class LyricFont(val label: String, val family: String, val bold: Boolean, val resId: Int = 0) {
    MONTSERRAT_BLACK("Montserrat Black", "Montserrat", false, com.eterno.visualizer.R.font.montserrat_black),
    MONTSERRAT_BOLD("Montserrat Bold", "Montserrat", true, com.eterno.visualizer.R.font.montserrat_bold),
    POPPINS_BOLD("Poppins Bold", "Poppins", true, com.eterno.visualizer.R.font.poppins_bold),
    OSWALD_BOLD("Oswald Bold", "Oswald", true, com.eterno.visualizer.R.font.oswald_bold),
    ANTON("Anton", "Anton", false, com.eterno.visualizer.R.font.anton_regular),
    BEBAS("Bebas Neue", "Bebas Neue", false, com.eterno.visualizer.R.font.bebas_neue),
    BANGERS("Bangers", "Bangers", false, com.eterno.visualizer.R.font.bangers_regular),
    MARKER("Marcador", "Permanent Marker", false, com.eterno.visualizer.R.font.permanent_marker),
    BLACK("Impacto", "sans-serif-black", false),
    BOLD("Negrito", "sans-serif", true),
    MEDIUM("Médio", "sans-serif-medium", false),
    LIGHT("Fino", "sans-serif-light", false),
    CONDENSED("Condensado", "sans-serif-condensed", true),
    SERIF("Serifa", "serif", false),
    SERIF_BOLD("Serifa forte", "serif", true),
    MONO("Mono", "monospace", true),
    CASUAL("Casual", "casual", false),
    SCRIPT("Manuscrito", "cursive", false),
    SMALLCAPS("Versalete", "sans-serif-smallcaps", false),
    CUSTOM("Minha fonte", "sans-serif", true),
}

enum class LyricAlign(val label: String) { LEFT("Esquerda"), CENTER("Centro"), RIGHT("Direita") }

enum class LyricGradient(val label: String) {
    NONE("Cor sólida"), VERTICAL("Degradê vertical"), HORIZONTAL("Degradê horizontal"), DIAGONAL("Degradê diagonal")
}

data class LyricTextStyle(
    val font: LyricFont = LyricFont.BLACK,
    /** App-private copy of an imported .ttf/.otf (only used with [LyricFont.CUSTOM]). */
    val customFontPath: String = "",
    val size: Float = 1f,
    /** Extra space between letters, in em. */
    val letterSpacing: Float = 0f,
    val lineHeight: Float = 1.12f,
    val uppercase: Boolean = false,
    val align: LyricAlign = LyricAlign.CENTER,
    val fill: Int = 0xFFFFFFFF.toInt(),
    val fill2: Int = 0xFFD2C7FF.toInt(),
    val gradient: LyricGradient = LyricGradient.NONE,
    /** Outline thickness in em (0 = none). */
    val strokeWidth: Float = 0f,
    val strokeColor: Int = 0xFF000000.toInt(),
    val shadowColor: Int = 0xFF000000.toInt(),
    val shadowOpacity: Float = .55f,
    /** Shadow softness, in em. */
    val shadowBlur: Float = .10f,
    val shadowDx: Float = 0f,
    val shadowDy: Float = .06f,
    val glowColor: Int = 0xFFAC94FF.toInt(),
    val glow: Float = 0f,
    val opacity: Float = 1f,
    /** Centre of the text block, as fractions of the frame. */
    val x: Float = .5f,
    val y: Float = .66f,
    val rotation: Float = 0f,
    /** Wrap width, fraction of the frame width. */
    val maxWidth: Float = .86f,
    val boxColor: Int = 0xFF000000.toInt(),
    val boxOpacity: Float = 0f,
    /** Karaoke / highlight colour (also used by emphasis). */
    val highlight: Int = 0xFF70E7EC.toInt(),
) {
    fun sanitized() = copy(
        size = size.coerceIn(.3f, 3f), letterSpacing = letterSpacing.coerceIn(-.1f, .6f),
        lineHeight = lineHeight.coerceIn(.7f, 2f), strokeWidth = strokeWidth.coerceIn(0f, .2f),
        shadowOpacity = shadowOpacity.coerceIn(0f, 1f), shadowBlur = shadowBlur.coerceIn(0f, .3f),
        shadowDx = shadowDx.coerceIn(-.3f, .3f), shadowDy = shadowDy.coerceIn(-.3f, .3f),
        glow = glow.coerceIn(0f, 1.5f), opacity = opacity.coerceIn(0f, 1f),
        x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f), rotation = rotation.coerceIn(-45f, 45f),
        maxWidth = maxWidth.coerceIn(.3f, 1f), boxOpacity = boxOpacity.coerceIn(0f, 1f))

    /** What forces the glyph atlas to be rasterized again (colours never do). */
    fun atlasKey(): String = "${font.name}|$customFontPath|" +
        "${(strokeWidth * 200).toInt()}|${(shadowBlur * 100).toInt()}|$uppercase"

    fun toJson(): JSONObject = JSONObject().apply {
        put("font", font.name); put("fontPath", customFontPath); put("size", size.toDouble())
        put("ls", letterSpacing.toDouble()); put("lh", lineHeight.toDouble()); put("upper", uppercase)
        put("align", align.name); put("fill", fill); put("fill2", fill2); put("grad", gradient.name)
        put("sw", strokeWidth.toDouble()); put("sc", strokeColor)
        put("shc", shadowColor); put("sho", shadowOpacity.toDouble()); put("shb", shadowBlur.toDouble())
        put("shx", shadowDx.toDouble()); put("shy", shadowDy.toDouble())
        put("gc", glowColor); put("glow", glow.toDouble()); put("op", opacity.toDouble())
        put("x", x.toDouble()); put("y", y.toDouble()); put("rot", rotation.toDouble()); put("mw", maxWidth.toDouble())
        put("bc", boxColor); put("bo", boxOpacity.toDouble()); put("hl", highlight)
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricTextStyle {
            if (j == null) return LyricTextStyle()
            val d = LyricTextStyle()
            fun f(k: String, v: Float) = j.optDouble(k, v.toDouble()).toFloat()
            return LyricTextStyle(
                enumOr(j.optString("font"), d.font), j.optString("fontPath", ""), f("size", d.size),
                f("ls", d.letterSpacing), f("lh", d.lineHeight), j.optBoolean("upper", d.uppercase),
                enumOr(j.optString("align"), d.align), j.optInt("fill", d.fill), j.optInt("fill2", d.fill2),
                enumOr(j.optString("grad"), d.gradient), f("sw", d.strokeWidth), j.optInt("sc", d.strokeColor),
                j.optInt("shc", d.shadowColor), f("sho", d.shadowOpacity), f("shb", d.shadowBlur),
                f("shx", d.shadowDx), f("shy", d.shadowDy), j.optInt("gc", d.glowColor), f("glow", d.glow),
                f("op", d.opacity), f("x", d.x), f("y", d.y), f("rot", d.rotation), f("mw", d.maxWidth),
                j.optInt("bc", d.boxColor), f("bo", d.boxOpacity), j.optInt("hl", d.highlight)).sanitized()
        }
    }
}

/** Ready-made looks ("Estilos prontos"); each one only fills the style fields. */
enum class LyricStylePreset(val label: String, val apply: (LyricTextStyle) -> LyricTextStyle) {
    CLEAN("Limpo", { it.copy(font = LyricFont.BOLD, fill = W, gradient = LyricGradient.NONE, strokeWidth = 0f, glow = 0f, shadowOpacity = .5f, boxOpacity = 0f) }),
    IMPACT("Impacto", { it.copy(font = LyricFont.BLACK, uppercase = true, fill = W, strokeWidth = .06f, strokeColor = K, shadowOpacity = .7f, glow = 0f, boxOpacity = 0f) }),
    NEON("Neon", { it.copy(font = LyricFont.MEDIUM, fill = 0xFFF4EEFF.toInt(), glowColor = 0xFFFF4FD8.toInt(), glow = 1.1f, strokeWidth = 0f, shadowOpacity = 0f, boxOpacity = 0f) }),
    OUTLINE("Contorno", { it.copy(font = LyricFont.BLACK, uppercase = true, fill = 0x00FFFFFF, strokeWidth = .05f, strokeColor = W, glow = 0f, shadowOpacity = 0f, boxOpacity = 0f) }),
    GOLD("Dourado", { it.copy(font = LyricFont.SERIF_BOLD, fill = 0xFFFFE7A3.toInt(), fill2 = 0xFFC8871E.toInt(), gradient = LyricGradient.VERTICAL, strokeWidth = 0f, glowColor = 0xFFFFB648.toInt(), glow = .35f, shadowOpacity = .6f, boxOpacity = 0f) }),
    SUNSET("Pôr do sol", { it.copy(font = LyricFont.BLACK, fill = 0xFFFFD36E.toInt(), fill2 = 0xFFFF4F8B.toInt(), gradient = LyricGradient.DIAGONAL, strokeWidth = 0f, glow = .2f, glowColor = 0xFFFF6A5A.toInt(), shadowOpacity = .45f, boxOpacity = 0f) }),
    ICE("Gelo", { it.copy(font = LyricFont.CONDENSED, uppercase = true, fill = W, fill2 = 0xFF70E7EC.toInt(), gradient = LyricGradient.VERTICAL, glowColor = 0xFF70E7EC.toInt(), glow = .5f, strokeWidth = 0f, shadowOpacity = .3f, boxOpacity = 0f) }),
    CAPTION("Legenda", { it.copy(font = LyricFont.BOLD, fill = W, strokeWidth = 0f, glow = 0f, shadowOpacity = 0f, boxColor = K, boxOpacity = .62f) }),
    HIGHLIGHT("Marca-texto", { it.copy(font = LyricFont.BLACK, fill = K, strokeWidth = 0f, glow = 0f, shadowOpacity = 0f, boxColor = 0xFFFFE14D.toInt(), boxOpacity = 1f) }),
    TYPEWRITER("Datilografia", { it.copy(font = LyricFont.MONO, uppercase = false, fill = 0xFFEDE6D6.toInt(), strokeWidth = 0f, glow = 0f, shadowOpacity = .35f, boxOpacity = 0f) }),
    ELEGANT("Elegante", { it.copy(font = LyricFont.SERIF, fill = W, letterSpacing = .04f, strokeWidth = 0f, glow = .15f, glowColor = W, shadowOpacity = .4f, boxOpacity = 0f) }),
    HANDWRITTEN("Manuscrito", { it.copy(font = LyricFont.SCRIPT, fill = W, strokeWidth = 0f, glow = .25f, glowColor = 0xFFD2C7FF.toInt(), shadowOpacity = .45f, boxOpacity = 0f) }),
    PHONK("Phonk", { it.copy(font = LyricFont.BLACK, uppercase = true, letterSpacing = .06f, fill = 0xFFFF2E4D.toInt(), strokeWidth = .03f, strokeColor = K, glowColor = 0xFFFF2E4D.toInt(), glow = .6f, shadowOpacity = .5f, boxOpacity = 0f) }),
    STUDIO_AMBER("Estúdio Noturno", { it.copy(font = LyricFont.MONTSERRAT_BLACK, uppercase = true, letterSpacing = .05f, fill = 0xFFFFF2DE.toInt(), fill2 = 0xFFF8910E.toInt(), gradient = LyricGradient.VERTICAL, strokeWidth = .03f, strokeColor = K, glowColor = 0xFFF8910E.toInt(), glow = .85f, shadowOpacity = .65f, boxOpacity = 0f, highlight = 0xFF58E5ED.toInt()) }),
    CYBER_GLITCH("Cyber Glitch", { it.copy(font = LyricFont.OSWALD_BOLD, uppercase = true, letterSpacing = .08f, fill = 0xFF58E5ED.toInt(), fill2 = 0xFFFF4FD8.toInt(), gradient = LyricGradient.DIAGONAL, strokeWidth = .04f, strokeColor = K, glowColor = 0xFF58E5ED.toInt(), glow = .95f, shadowOpacity = .55f, boxOpacity = 0f, highlight = 0xFFF8910E.toInt()) }),
    PHONK_HELL("Phonk VHS", { it.copy(font = LyricFont.ANTON, uppercase = true, letterSpacing = .04f, fill = 0xFFFF3B30.toInt(), fill2 = 0xFFF8910E.toInt(), gradient = LyricGradient.VERTICAL, strokeWidth = .05f, strokeColor = K, glowColor = 0xFFFF2E4D.toInt(), glow = .80f, shadowOpacity = .80f, boxOpacity = 0f, highlight = W) }),
    CHROME_LUX("Chrome Lux", { it.copy(font = LyricFont.BEBAS, uppercase = true, letterSpacing = .07f, fill = W, fill2 = 0xFF9FB4C8.toInt(), gradient = LyricGradient.VERTICAL, strokeWidth = .02f, strokeColor = 0xFF100B07.toInt(), glowColor = 0xFF58E5ED.toInt(), glow = .45f, shadowOpacity = .60f, boxOpacity = 0f, highlight = 0xFFF8910E.toInt()) }),
}

private const val W = 0xFFFFFFFF.toInt()
private const val K = 0xFF000000.toInt()

internal inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: fallback

/* ----------------------------------------------------------------- animation */

enum class LyricEase(val label: String) {
    LINEAR("Linear"), SMOOTH("Suave"), OUT("Desacelerar"), EXPO("Expo"), BACK("Passar e voltar"),
    ELASTIC("Elástico"), BOUNCE("Quicar")
}

/** What each piece of text does while it enters (the exit plays the same move in reverse). */
enum class LyricMove(val label: String) {
    NONE("Nenhum"),
    FADE("Aparecer"), RISE("Subir"), DROP("Cair"), SLIDE_LEFT("Deslizar ←"), SLIDE_RIGHT("Deslizar →"),
    POP("Pop"), ZOOM_IN("Zoom de perto"), ZOOM_OUT("Zoom de longe"), STRETCH("Esticar"), SQUASH("Achatar"),
    SPIN("Girar"), SWING("Balançar"), FLIP_X("Virar (horizontal)"), FLIP_Y("Virar (vertical)"),
    BLUR("Desfoque"), BLUR_RISE("Desfoque subindo"), TYPEWRITER("Máquina de escrever"),
    SCRAMBLE("Decodificar"), GLITCH("Glitch"), SHAKE("Tremer"), SCATTER("Espalhar"),
    IMPLODE("Implodir"), SPIRAL("Espiral"), WAVE("Onda"), BOUNCE_IN("Quicar"), ELASTIC_IN("Elástico"),
    RAIN("Chuva de letras"), UNFOLD("Desdobrar"), SLAM("Slam"), FLICKER("Piscar suave"),
    SPLIT("Separar"), TILT("Inclinar"), ORBIT("Órbita"), STAMP("Carimbo"), SWEEP("Varredura"),
    ZIGZAG("Zigue-zague"), PENDULUM("Pêndulo"), GROW("Crescer de baixo"), CASCADE("Cascata"),
    HOLOGRAM("Holograma"), SHATTER("Estilhaçar"), COLOR_WAVE("Onda de cor"),
    NEON_ON("Neon ligando"), SIDE_SPRING("Mola lateral"),
    KINETIC_SLAM("Slam Elástico"), GLITCH_SLICE("Fatiar RGB"),
    LIQUID_REVEAL("Revelação Líquida"), KINETIC_BOUNCE("Quique Cinético"),
}

/** Families of moves (GPT blueprint: group variations instead of a long flat list). */
enum class LyricMoveFamily(val label: String) {
    SMOOTH("Suave"), CINEMATIC("Cinematográfico"), AGGRESSIVE("Agressivo"), GLITCH("Glitch"), FUN("Divertido");

    companion object {
        fun of(m: LyricMove): LyricMoveFamily = when (m) {
            LyricMove.NONE, LyricMove.FADE, LyricMove.RISE, LyricMove.DROP, LyricMove.SLIDE_LEFT, LyricMove.SLIDE_RIGHT,
            LyricMove.ZOOM_OUT, LyricMove.BLUR, LyricMove.BLUR_RISE, LyricMove.UNFOLD, LyricMove.GROW, LyricMove.SWEEP,
            LyricMove.TYPEWRITER -> SMOOTH
            LyricMove.ZOOM_IN, LyricMove.FLIP_X, LyricMove.FLIP_Y, LyricMove.SPIN, LyricMove.TILT, LyricMove.ORBIT,
            LyricMove.SPIRAL, LyricMove.CASCADE, LyricMove.IMPLODE, LyricMove.STRETCH -> CINEMATIC
            LyricMove.SLAM, LyricMove.STAMP, LyricMove.POP, LyricMove.SQUASH, LyricMove.SHAKE, LyricMove.SPLIT,
            LyricMove.ZIGZAG -> AGGRESSIVE
            LyricMove.GLITCH, LyricMove.SCRAMBLE, LyricMove.FLICKER -> GLITCH
            LyricMove.BOUNCE_IN, LyricMove.ELASTIC_IN, LyricMove.WAVE, LyricMove.SWING, LyricMove.PENDULUM,
            LyricMove.RAIN, LyricMove.SCATTER -> FUN
            LyricMove.HOLOGRAM -> GLITCH
            LyricMove.SHATTER -> AGGRESSIVE
            LyricMove.COLOR_WAVE, LyricMove.NEON_ON -> FUN
            LyricMove.SIDE_SPRING -> SMOOTH
            LyricMove.KINETIC_SLAM -> AGGRESSIVE
            LyricMove.GLITCH_SLICE -> GLITCH
            LyricMove.LIQUID_REVEAL -> CINEMATIC
            LyricMove.KINETIC_BOUNCE -> FUN
        }
    }
}

/** Movement while the line stays on screen. */
enum class LyricLoop(val label: String) {
    NONE("Parado"), FLOAT("Flutuar"), WAVE("Onda"), PULSE("Pulsar"), BREATHE("Brilho respirando"),
    JITTER("Tremido"), WOBBLE("Balanço"), SWAY("Sacudir leve"), FLICKER("Cintilar"), BOUNCE("Saltitar"),
    ROTATE("Girar devagar"), KARAOKE("Karaokê"), SHIMMER("Reflexo"), DRIFT("Deriva"), GLITCH("Glitch leve"),
}

enum class LyricStagger(val label: String) { LETTER("Letra"), WORD("Palavra"), LINE("Linha inteira") }
enum class LyricOrder(val label: String) {
    FORWARD("Do início"), BACKWARD("Do fim"), CENTER("Do centro"), EDGES("Das pontas"), RANDOM("Aleatório")
}

data class LyricAnimation(
    val move: LyricMove = LyricMove.POP,
    val outMove: LyricMove = LyricMove.FADE,
    val loop: LyricLoop = LyricLoop.NONE,
    val ease: LyricEase = LyricEase.BACK,
    val inMs: Int = 420,
    val outMs: Int = 260,
    val stagger: LyricStagger = LyricStagger.LETTER,
    val order: LyricOrder = LyricOrder.FORWARD,
    /** Fraction of the entry used to spread the pieces (0 = all together). */
    val spread: Float = .55f,
    /** Words enter as they are sung (uses each line's word timing). */
    val followWords: Boolean = false,
    /** Strength of the move (distance, angle, zoom). */
    val amount: Float = 1f,
    val loopSpeed: Float = 1f,
    val loopAmount: Float = 1f,
    /** The previous line leaves while the next enters (no empty gap). */
    val fluid: Boolean = true,
) {
    fun sanitized() = copy(inMs = inMs.coerceIn(0, 3000), outMs = outMs.coerceIn(0, 3000),
        spread = spread.coerceIn(0f, .95f), amount = amount.coerceIn(0f, 3f),
        loopSpeed = loopSpeed.coerceIn(.1f, 4f), loopAmount = loopAmount.coerceIn(0f, 3f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("move", move.name); put("out", outMove.name); put("loop", loop.name); put("ease", ease.name)
        put("in", inMs); put("outMs", outMs); put("stag", stagger.name); put("ord", order.name)
        put("spread", spread.toDouble()); put("words", followWords); put("amt", amount.toDouble())
        put("ls", loopSpeed.toDouble()); put("la", loopAmount.toDouble()); put("fluid", fluid)
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricAnimation {
            if (j == null) return LyricAnimation()
            val d = LyricAnimation()
            return LyricAnimation(enumOr(j.optString("move"), d.move), enumOr(j.optString("out"), d.outMove),
                enumOr(j.optString("loop"), d.loop), enumOr(j.optString("ease"), d.ease),
                j.optInt("in", d.inMs), j.optInt("outMs", d.outMs), enumOr(j.optString("stag"), d.stagger),
                enumOr(j.optString("ord"), d.order), j.optDouble("spread", d.spread.toDouble()).toFloat(),
                j.optBoolean("words", d.followWords), j.optDouble("amt", 1.0).toFloat(),
                j.optDouble("ls", 1.0).toFloat(), j.optDouble("la", 1.0).toFloat(),
                j.optBoolean("fluid", d.fluid)).sanitized()
        }
    }
}

/**
 * Beat reaction. Off by default: effects are "artificial" (they run on time alone).
 * Each reaction only acts when the creator turns it on.
 */
data class LyricBeat(
    val enabled: Boolean = false,
    /** Loops and moves speed up on strong kicks, then settle. */
    val speedUp: Float = 0f,
    val pulse: Float = 0f,
    val shake: Float = 0f,
    val glow: Float = 0f,
    /** The word being sung pops when a strong kick lands on it. */
    val emphasis: Float = 0f,
    /** The background zooms/brightens on kicks. */
    val background: Float = 0f,
    /** Only kicks at least this strong count (0..1). */
    val threshold: Float = .55f,
) {
    fun sanitized() = copy(speedUp = speedUp.coerceIn(0f, 3f), pulse = pulse.coerceIn(0f, 1f),
        shake = shake.coerceIn(0f, 1f), glow = glow.coerceIn(0f, 1f), emphasis = emphasis.coerceIn(0f, 1f),
        background = background.coerceIn(0f, 1f), threshold = threshold.coerceIn(0f, .95f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("on", enabled); put("speed", speedUp.toDouble()); put("pulse", pulse.toDouble())
        put("shake", shake.toDouble()); put("glow", glow.toDouble()); put("emph", emphasis.toDouble())
        put("bg", background.toDouble()); put("thr", threshold.toDouble())
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricBeat {
            if (j == null) return LyricBeat()
            fun f(k: String, v: Double = 0.0) = j.optDouble(k, v).toFloat()
            return LyricBeat(j.optBoolean("on", false), f("speed"), f("pulse"), f("shake"), f("glow"),
                f("emph"), f("bg"), f("thr", .55)).sanitized()
        }
    }
}

/**
 * The shader's uMode is the ordinal: new modes go at the end. [palette] (base, colour 2,
 * glow) is applied when the user picks a 1.59.0 world, so it opens with colours that fit.
 */
enum class LyricBackgroundMode(val label: String, val palette: IntArray? = null) {
    SOLID("Cor"),
    GRADIENT("Degradê"),
    ANIMATED("Degradê animado"),
    IMAGE("Imagem"),
    NONE("Transparente (preto)"),
    VOID_SINGULARITY("Void Singularity"),
    LIQUID_CHROME("Liquid Chrome"),
    CYBER_OVERDRIVE("Cyber Overdrive"),
    VHS_ANALOG_HELL("VHS Analog Hell"),
    AURORA("Aurora boreal", intArrayOf(0xFF050B1A.toInt(), 0xFF2BFFA8.toInt(), 0xFF8A5CFF.toInt())),
    RETRO_SUN("Pôr do sol retrô", intArrayOf(0xFF140A2E.toInt(), 0xFFFF3D7F.toInt(), 0xFFFF9A3D.toInt())),
    PLASMA("Plasma", intArrayOf(0xFF120B2E.toInt(), 0xFFE0389E.toInt(), 0xFF22D3EE.toInt())),
    NEBULA("Nebulosa", intArrayOf(0xFF05060F.toInt(), 0xFF6B2FBF.toInt(), 0xFFFF6B9A.toInt())),
    OCEAN("Oceano ao pôr do sol", intArrayOf(0xFF0B2A4A.toInt(), 0xFF3A2B6B.toInt(), 0xFFFF8A4C.toInt())),
    LAVA_LAMP("Lâmpada de lava", intArrayOf(0xFF1A0612.toInt(), 0xFFFF4D2E.toInt(), 0xFFFFC23D.toInt())),
    KALEIDOSCOPE("Caleidoscópio", intArrayOf(0xFF0B0E1A.toInt(), 0xFF7C3AED.toInt(), 0xFFF8910E.toInt())),
    SILK("Seda", intArrayOf(0xFF0A0A14.toInt(), 0xFFC9A7FF.toInt(), 0xFFFFD6A5.toInt())),
    WARP("Dobra estelar", intArrayOf(0xFF02030A.toInt(), 0xFF9FD8FF.toInt(), 0xFFFFFFFF.toInt())),
    CLOUDS("Céu com nuvens", intArrayOf(0xFF4A6FA5.toInt(), 0xFFFFB878.toInt(), 0xFFFFE2C8.toInt())),
    /** 1.67.0: a video clip looping with the song (drawn by the image branch, see [shaderMode]). */
    VIDEO("Vídeo em loop"),
    ;

    /** The 0.9.x generative worlds pulse with the text's beat by default; nothing else does. */
    val legacyWorld: Boolean get() = ordinal in 5..8
    /** Procedural worlds with base / colour 2 / glow, dim and speed controls. */
    val world: Boolean get() = ordinal >= 5 && this != VIDEO
    /** The background shader's uMode: a video frame is drawn like an image. */
    val shaderMode: Int get() = if (this == VIDEO) IMAGE.ordinal else ordinal
}

/** Procedural layers drawn over the background (deterministic by media time). */
enum class BgParticleType(val label: String, val defaultColor: Int) {
    RAIN("Chuva", 0xFFBFD4FF.toInt()),
    SNOW("Neve", 0xFFFFFFFF.toInt()),
    STARS("Estrelas", 0xFFFFF4D6.toInt()),
    DUST("Partículas", 0xFFD2C7FF.toInt()),
    BOKEH("Bokeh", 0xFFAC94FF.toInt()),
    FIREFLIES("Vagalumes", 0xFFE8FF8A.toInt()),
    EMBERS("Brasas", 0xFFFF9A3D.toInt()),
    SCANLINES("Linhas de TV", 0xFF9FE8FF.toInt()),
    GRID("Grade em perspectiva", 0xFFFF4FD8.toInt()),
    RAYS("Raios de luz", 0xFFFFE9A8.toInt()),
    FOG("Névoa", 0xFFB8C4D9.toInt()),
    LIGHTNING("Relâmpago", 0xFFCFE7FF.toInt()),
    PETALS("Pétalas", 0xFFFFB7D5.toInt()),
    CONFETTI("Confete", 0xFFFFFFFF.toInt()),
    BUBBLES("Bolhas", 0xFFBFEFFF.toInt()),
    DIGITAL_RAIN("Chuva digital", 0xFF3DFF8A.toInt()),
    SPARKLES("Brilhos", 0xFFFFF1B8.toInt()),
    HEARTS("Corações", 0xFFFF5C8A.toInt()),
    ;
    /** Layers that drift with the wind angle. */
    val windy: Boolean get() = this == RAIN || this == SNOW || this == EMBERS || this == PETALS || this == CONFETTI
}

data class BgParticles(
    val type: BgParticleType,
    val enabled: Boolean = true,
    val density: Float = .5f,
    val speed: Float = .5f,
    val size: Float = .5f,
    val opacity: Float = .8f,
    val color: Int = type.defaultColor,
    /** Wind / fall angle in degrees (rain, snow, embers). */
    val angle: Float = 0f,
    /** How far apart the near and far layers are (parallax). */
    val depth: Float = .6f,
    /** Where light rays start (0..1 across the frame). */
    val centerX: Float = .5f,
    val centerY: Float = .5f,
) {
    fun sanitized() = copy(density = density.coerceIn(0f, 1f), speed = speed.coerceIn(0f, 1f), size = size.coerceIn(0f, 1f),
        opacity = opacity.coerceIn(0f, 1f), angle = angle.coerceIn(-60f, 60f), depth = depth.coerceIn(0f, 1f),
        centerX = centerX.coerceIn(0f, 1f), centerY = centerY.coerceIn(0f, 1f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.name); put("on", enabled); put("den", density.toDouble()); put("spd", speed.toDouble())
        put("size", size.toDouble()); put("op", opacity.toDouble()); put("color", color); put("angle", angle.toDouble())
        put("depth", depth.toDouble()); put("cx", centerX.toDouble()); put("cy", centerY.toDouble())
    }

    companion object {
        const val MAX = 3
        fun fromJson(j: JSONObject?): BgParticles? {
            val type = enumValues<BgParticleType>().firstOrNull { it.name == j?.optString("type") } ?: return null
            fun f(k: String, v: Double) = j!!.optDouble(k, v).toFloat()
            return BgParticles(type, j!!.optBoolean("on", true), f("den", .5), f("spd", .5), f("size", .5), f("op", .8),
                j.optInt("color", type.defaultColor), f("angle", 0.0), f("depth", .6), f("cx", .5), f("cy", .5)).sanitized()
        }
    }
}

/** A logo / watermark image over the video. New entries go at the end (stored by name). */
enum class LogoAnim(val label: String, val kick: Boolean = false) {
    NONE("Parada"), FLOAT("Flutuar"), GLITCH("Glitch"),
    PULSE("Pulsar no kick", true), BREATHE("Respirar"), SPIN("Girar"), SWING("Balançar"),
    SHAKE("Tremer no kick", true), HEARTBEAT("Batimento"), RGB_KICK("RGB no kick", true), NEON_FLICKER("Neon falhando"),
}

/** How the logo enters (and, reversed, leaves) the video. */
enum class LogoIntro(val label: String) {
    NONE("Nenhuma"), FADE("Aparecer"), POP("Pop"), SLIDE_DOWN("Descer"), SLIDE_UP("Subir"),
    ZOOM_OUT("Zoom de longe"), SPIN_IN("Girar"), BLUR_IN("Desfoque"), GLITCH_IN("Glitch"),
}

data class LyricLogo(
    val uri: String = "",
    val x: Float = .5f,
    val y: Float = .1f,
    /** Width as a fraction of the frame width. */
    val size: Float = .22f,
    val opacity: Float = 1f,
    val rotation: Float = 0f,
    /** Drawn over the lyrics (otherwise behind them). */
    val front: Boolean = false,
    val anim: LogoAnim = LogoAnim.NONE,
    /** 1.58.0: strength of [anim] (1 = the 0.9.8 look of Flutuar and Glitch). */
    val animAmount: Float = 1f,
    /** Neon halo around the logo's shape. */
    val glow: Float = 0f,
    val glowColor: Int = 0xFFF8910E.toInt(),
    /** Soft drop shadow under the logo. */
    val shadow: Float = 0f,
    /** A band of light crossing the logo every few seconds. */
    val shine: Float = 0f,
    val intro: LogoIntro = LogoIntro.NONE,
    val outro: LogoIntro = LogoIntro.NONE,
    /** Length of the entrance and of the exit, seconds. */
    val introSec: Float = .8f,
    /** The logo shows up this many seconds after the start. */
    val delaySec: Float = 0f,
) {
    val enabled: Boolean get() = uri.isNotBlank()
    fun sanitized() = copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f), size = size.coerceIn(.04f, 1f),
        opacity = opacity.coerceIn(0f, 1f), rotation = rotation.coerceIn(-180f, 180f), animAmount = animAmount.coerceIn(0f, 2f),
        glow = glow.coerceIn(0f, 1f), shadow = shadow.coerceIn(0f, 1f), shine = shine.coerceIn(0f, 1f),
        introSec = introSec.coerceIn(.2f, 3f), delaySec = delaySec.coerceIn(0f, 30f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("uri", uri); put("x", x.toDouble()); put("y", y.toDouble()); put("size", size.toDouble())
        put("op", opacity.toDouble()); put("rot", rotation.toDouble()); put("front", front); put("anim", anim.name)
        put("amt", animAmount.toDouble()); put("glow", glow.toDouble()); put("glowC", glowColor)
        put("shadow", shadow.toDouble()); put("shine", shine.toDouble()); put("intro", intro.name); put("outro", outro.name)
        put("inSec", introSec.toDouble()); put("delay", delaySec.toDouble())
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricLogo {
            if (j == null) return LyricLogo()
            fun f(k: String, v: Double) = j.optDouble(k, v).toFloat()
            return LyricLogo(j.optString("uri", ""), f("x", .5), f("y", .1), f("size", .22), f("op", 1.0), f("rot", 0.0),
                j.optBoolean("front", false),
                LogoAnim.values().firstOrNull { it.name == j.optString("anim") } ?: LogoAnim.NONE,
                f("amt", 1.0), f("glow", 0.0), j.optInt("glowC", 0xFFF8910E.toInt()), f("shadow", 0.0), f("shine", 0.0),
                LogoIntro.values().firstOrNull { it.name == j.optString("intro") } ?: LogoIntro.NONE,
                LogoIntro.values().firstOrNull { it.name == j.optString("outro") } ?: LogoIntro.NONE,
                f("inSec", .8), f("delay", 0.0)).sanitized()
        }
    }
}

/**
 * 1.58.0: fade of the whole Lyrics video from / to a colour at the start and end of
 * the exported window (the whole song in the preview), and the same fade on the audio.
 */
data class LyricFade(
    val inSec: Float = 0f,
    val outSec: Float = 0f,
    val color: Int = 0xFF000000.toInt(),
    /** The exported audio fades with the picture. */
    val audio: Boolean = true,
) {
    val active: Boolean get() = inSec > 0f || outSec > 0f
    fun sanitized() = copy(inSec = inSec.coerceIn(0f, 8f), outSec = outSec.coerceIn(0f, 12f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("in", inSec.toDouble()); put("out", outSec.toDouble()); put("color", color); put("audio", audio)
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricFade {
            if (j == null) return LyricFade()
            return LyricFade(j.optDouble("in", 0.0).toFloat(), j.optDouble("out", 0.0).toFloat(),
                j.optInt("color", 0xFF000000.toInt()), j.optBoolean("audio", true)).sanitized()
        }
    }
}

/**
 * Beat reactions of the background world (background, particles, logo), independent
 * from the text reactions in [LyricBeat]: either, both or none can follow the beat.
 */
data class BgBeat(
    val enabled: Boolean = false,
    val particleSpeed: Float = 0f,
    val particleFlash: Float = 0f,
    val particleSize: Float = 0f,
    val pulse: Float = 0f,
    val logoPulse: Float = 0f,
    val threshold: Float = .55f,
) {
    fun sanitized() = copy(particleSpeed = particleSpeed.coerceIn(0f, 3f), particleFlash = particleFlash.coerceIn(0f, 1f),
        particleSize = particleSize.coerceIn(0f, 1f), pulse = pulse.coerceIn(0f, 1f), logoPulse = logoPulse.coerceIn(0f, 1f),
        threshold = threshold.coerceIn(0f, .95f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("on", enabled); put("pspd", particleSpeed.toDouble()); put("pfl", particleFlash.toDouble())
        put("psz", particleSize.toDouble()); put("pulse", pulse.toDouble()); put("logo", logoPulse.toDouble())
        put("thr", threshold.toDouble())
    }

    companion object {
        fun fromJson(j: JSONObject?): BgBeat {
            if (j == null) return BgBeat()
            fun f(k: String, v: Double = 0.0) = j.optDouble(k, v).toFloat()
            return BgBeat(j.optBoolean("on", false), f("pspd"), f("pfl"), f("psz"), f("pulse"), f("logo"), f("thr", .55)).sanitized()
        }
    }
}

data class LyricBackground(
    val mode: LyricBackgroundMode = LyricBackgroundMode.ANIMATED,
    val color1: Int = 0xFF0B0E1A.toInt(),
    val color2: Int = 0xFF4A2F9E.toInt(),
    val color3: Int = 0xFF0F6E78.toInt(),
    val angle: Float = 90f,
    val speed: Float = .4f,
    val imageUri: String = "",
    val dim: Float = .35f,
    val blur: Float = 0f,
    val vignette: Float = .45f,
    val grain: Float = .05f,
    /** Slow zoom / drift on the image (Ken Burns). */
    val kenBurns: Float = 0f,
    val saturation: Float = 1f,
    val tint: Int = 0xFFAC94FF.toInt(),
    val tintAmount: Float = 0f,
    /** Soft moving light leaks (additive). */
    val lightLeak: Float = 0f,
    val particles: List<BgParticles> = emptyList(),
    val logo: LyricLogo = LyricLogo(),
    val beat: BgBeat = BgBeat(),
    val fade: LyricFade = LyricFade(),
    /** 1.67.0: the looping clip of [LyricBackgroundMode.VIDEO] and its speed. */
    val videoUri: String = "",
    val videoSpeed: Float = 1f,
) {
    fun sanitized() = copy(videoUri = videoUri.trim().take(2048),
        videoSpeed = if (videoSpeed.isFinite()) videoSpeed.coerceIn(CoverBgMedia.MIN_SPEED, CoverBgMedia.MAX_SPEED) else 1f,
        angle = ((angle % 360f) + 360f) % 360f, speed = speed.coerceIn(0f, 2f),
        dim = dim.coerceIn(0f, .95f), blur = blur.coerceIn(0f, 1f), vignette = vignette.coerceIn(0f, 1f),
        grain = grain.coerceIn(0f, .3f), kenBurns = kenBurns.coerceIn(0f, 1f), saturation = saturation.coerceIn(0f, 2f),
        tintAmount = tintAmount.coerceIn(0f, 1f), lightLeak = lightLeak.coerceIn(0f, 1f),
        particles = particles.take(BgParticles.MAX).map { it.sanitized() }, logo = logo.sanitized(), beat = beat.sanitized(),
        fade = fade.sanitized())

    fun toJson(): JSONObject = JSONObject().apply {
        put("mode", mode.name); put("c1", color1); put("c2", color2); put("c3", color3)
        put("angle", angle.toDouble()); put("speed", speed.toDouble()); put("img", imageUri)
        put("dim", dim.toDouble()); put("blur", blur.toDouble()); put("vig", vignette.toDouble())
        put("grain", grain.toDouble()); put("ken", kenBurns.toDouble()); put("sat", saturation.toDouble())
        put("tint", tint); put("tintA", tintAmount.toDouble()); put("leak", lightLeak.toDouble())
        put("parts", org.json.JSONArray().apply { particles.forEach { put(it.toJson()) } })
        put("logo", logo.toJson()); put("beat", beat.toJson()); put("fade", fade.toJson())
        put("vid", videoUri); put("vspd", videoSpeed.toDouble())
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricBackground {
            if (j == null) return LyricBackground()
            val d = LyricBackground()
            fun f(k: String, v: Float) = j.optDouble(k, v.toDouble()).toFloat()
            // 0.9.7.0 defaults were almost black on the phone: projects that kept them get the new ones.
            val old = j.optInt("c1") == 0xFF090C13.toInt() && j.optInt("c2") == 0xFF241F3D.toInt() && j.optInt("c3") == 0xFF0E3A44.toInt()
            val parts = j.optJSONArray("parts")
            return LyricBackground(enumOr(j.optString("mode"), d.mode), if (old) d.color1 else j.optInt("c1", d.color1),
                if (old) d.color2 else j.optInt("c2", d.color2), if (old) d.color3 else j.optInt("c3", d.color3),
                f("angle", d.angle), f("speed", d.speed),
                j.optString("img", ""), f("dim", d.dim), f("blur", d.blur), f("vig", d.vignette),
                f("grain", d.grain), f("ken", 0f), f("sat", 1f), j.optInt("tint", d.tint), f("tintA", 0f), f("leak", 0f),
                if (parts == null) emptyList() else (0 until parts.length()).mapNotNull { BgParticles.fromJson(parts.optJSONObject(it)) },
                LyricLogo.fromJson(j.optJSONObject("logo")), BgBeat.fromJson(j.optJSONObject("beat")),
                LyricFade.fromJson(j.optJSONObject("fade")), j.optString("vid", ""), f("vspd", 1f)).sanitized()
        }
    }
}

/** Song parts. Repeated lines become CHORUS automatically (see [LyricsTools.autoRoles]). */
enum class LyricRole(val label: String) { VERSE("Verso"), CHORUS("Refrão"), BRIDGE("Ponte"), HOOK("Gancho") }

/** How a song part differs from the base style. */
data class RoleLook(
    val enabled: Boolean = false,
    val color: Int = 0xFFFFFFFF.toInt(),
    val sizeMul: Float = 1f,
    val move: LyricMove? = null,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("on", enabled); put("color", color); put("size", sizeMul.toDouble()); put("move", move?.name ?: "")
    }

    companion object {
        fun fromJson(j: JSONObject?): RoleLook {
            if (j == null) return RoleLook()
            return RoleLook(j.optBoolean("on", false), j.optInt("color", -1),
                j.optDouble("size", 1.0).toFloat().coerceIn(.5f, 2f),
                enumValues<LyricMove>().firstOrNull { it.name == j.optString("move") })
        }
        val CHORUS_DEFAULT = RoleLook(true, 0xFFD2C7FF.toInt(), 1.15f, null)
    }
}

/* ------------------------------------------------------------- effect stack */

/**
 * Real text effects (shader/compositing, not just motion). [p1]/[p2] meaning per type
 * is given by [p1Label]/[p2Label]; null = the effect has no such control.
 */
enum class LyricFxType(val label: String, val hint: String, val p1Label: String?, val p2Label: String?) {
    DEEP_GLOW("Deep Glow", "Brilho largo em camadas, além do brilho normal", "Alcance", null),
    MOTION_BLUR("Motion Blur", "Rastro real do movimento (amostras no tempo)", "Obturador", null),
    ECHO("Eco", "Cópias atrasadas que vão sumindo", "Cópias", "Intervalo"),
    RGB_SPLIT("RGB Split", "Separa vermelho e azul nas bordas", null, null),
    LIGHT_SWEEP("Light Sweep", "Faixa de luz que atravessa o texto", "Velocidade", "Largura"),
    LIQUID_WARP("Liquid Warp", "Ondula as letras como líquido", "Frequência", "Velocidade"),
    LONG_SHADOW("Sombra longa", "Sombra arrastada na diagonal, com profundidade de cena", "Comprimento", null),
    SCAN_LINES("Linhas de TV", "Faixas escuras que passam pelo texto, estilo tubo", "Densidade", null),
    HOLOGRAM("Holograma", "Texto ciano translúcido com linhas que sobem", "Densidade", "Velocidade"),
    NEON_FLICKER("Neon falhando", "A letra apaga e volta como letreiro com defeito", "Frequência", null),
    GRADIENT_FLOW("Degradê em movimento", "As cores correm pelas letras (cor 1 ↔ cor 2 ou arco-íris)", "Velocidade", "Arco-íris"),
    CHROME("Cromado", "Metal espelhado com horizonte brilhante", "Brilho", null),
    PIXELATE("Pixelado", "Letras em pixels grandes, estilo videogame", "Tamanho do pixel", null),
    FIRE("Fogo", "Letras em chamas: amarelo embaixo, vermelho em cima, tremulando", "Velocidade", null),
    GLITCH_BLOCKS("Glitch em blocos", "Faixas da letra deslizam de lado por instantes", "Frequência", null),
}

data class LyricFx(
    val type: LyricFxType,
    val enabled: Boolean = true,
    val amount: Float = .6f,
    val p1: Float = .5f,
    val p2: Float = .5f,
    /** How much a strong kick boosts [amount] (0 = artificial, ignores the beat). */
    val beat: Float = 0f,
) {
    fun sanitized() = copy(amount = amount.coerceIn(0f, 1f), p1 = p1.coerceIn(0f, 1f), p2 = p2.coerceIn(0f, 1f),
        beat = beat.coerceIn(0f, 1f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("type", type.name); put("on", enabled); put("amt", amount.toDouble()); put("p1", p1.toDouble())
        put("p2", p2.toDouble()); put("beat", beat.toDouble())
    }

    companion object {
        const val MAX = 8
        fun fromJson(j: JSONObject?): LyricFx? {
            val type = enumValues<LyricFxType>().firstOrNull { it.name == j?.optString("type") } ?: return null
            return LyricFx(type, j!!.optBoolean("on", true), j.optDouble("amt", .6).toFloat(), j.optDouble("p1", .5).toFloat(),
                j.optDouble("p2", .5).toFloat(), j.optDouble("beat", 0.0).toFloat()).sanitized()
        }
    }
}
