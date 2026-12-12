package com.eterno.visualizer

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** 1.64.0: which words are the line's key words. Stored by name. */
enum class LyricKeywordPick(val label: String, val hint: String) {
    MARKED("Só as marcadas", "As palavras entre *asteriscos* e EM CAIXA ALTA (com a ênfase ligada)"),
    LONGEST("A maior de cada frase", "A palavra mais longa de cada frase (4 letras ou mais)"),
    REPEATED("As que mais se repetem", "As 3 palavras que mais aparecem na letra (o gancho da música)"),
}

/** What the key word does when it is sung. Stored by name. */
enum class LyricKeywordFx(val label: String) {
    NONE("Só o visual"),
    POP("Pulo"),
    SHAKE("Tremida"),
    BOUNCE("Quicar"),
    WAVE("Onda"),
    GLOW_PULSE("Brilho pulsando"),
}

data class LyricKeyword(
    val enabled: Boolean = false,
    val pick: LyricKeywordPick = LyricKeywordPick.MARKED,
    /** Size of the key word, × the line. */
    val size: Float = 1.25f,
    /** Own colour (ARGB); 0 = the style's highlight colour. */
    val color: Int = 0,
    val glow: Float = .4f,
    val fx: LyricKeywordFx = LyricKeywordFx.POP,
    val fxAmount: Float = .7f,
) {
    fun sanitized() = copy(size = fin(size, 1.25f).coerceIn(1f, 2f), glow = fin(glow, .4f).coerceIn(0f, 1.5f),
        fxAmount = fin(fxAmount, .7f).coerceIn(0f, 1f), color = if (color == 0) 0 else color or (0xFF shl 24))

    fun toJson(): JSONObject = JSONObject().apply {
        put("on", enabled); put("pick", pick.name); put("size", size.toDouble()); put("color", color)
        put("glow", glow.toDouble()); put("fx", fx.name); put("amt", fxAmount.toDouble())
    }

    companion object {
        private fun fin(v: Float, d: Float) = if (v.isFinite()) v else d

        fun fromJson(j: JSONObject?): LyricKeyword {
            if (j == null) return LyricKeyword()
            val d = LyricKeyword()
            return LyricKeyword(j.optBoolean("on", false),
                LyricKeywordPick.values().firstOrNull { it.name == j.optString("pick") } ?: d.pick,
                j.optDouble("size", d.size.toDouble()).toFloat(), j.optInt("color", 0),
                j.optDouble("glow", d.glow.toDouble()).toFloat(),
                LyricKeywordFx.values().firstOrNull { it.name == j.optString("fx") } ?: d.fx,
                j.optDouble("amt", d.fxAmount.toDouble()).toFloat()).sanitized()
        }
    }
}

internal object LyricKeywords {
    /** Common words that are never a song's hook, even when they repeat. */
    private val STOP = setOf(
        "para", "como", "quando", "esse", "essa", "isso", "este", "esta", "isto", "mais", "mas", "porque", "pra",
        "você", "voce", "vocês", "minha", "meu", "seu", "sua", "nossa", "nosso", "pelo", "pela", "com", "sem",
        "todo", "toda", "tudo", "nada", "aqui", "agora", "ainda", "então", "onde", "cada", "também", "sobre",
        "that", "this", "with", "your", "from", "what", "when", "they", "them", "have", "just", "like", "been",
        "will", "were", "there", "their", "into", "about", "cause", "gonna", "wanna", "yeah",
        "para", "pero", "como", "cuando", "esta", "este", "todo", "nada")

    /** Lower-case letters of a word (no *markers*, punctuation or parentheses). */
    fun norm(word: String): String = word.filter { it.isLetter() }.lowercase()

    private class Hook(val lines: List<LyricLine>, val words: Set<String>)
    @Volatile private var hookCache: Hook? = null

    /** The song's three most repeated words (at least three times, four letters or more). */
    fun hookWords(lines: List<LyricLine>): Set<String> {
        hookCache?.let { if (it.lines === lines) return it.words }
        val counts = HashMap<String, Int>()
        for (l in lines) if (l.timed) for (w in LyricsTools.words(l.text)) {
            val n = norm(w)
            if (n.length >= 4 && n !in STOP) counts[n] = (counts[n] ?: 0) + 1
        }
        val words = counts.entries.filter { it.value >= 3 }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(3).map { it.key }.toSet()
        hookCache = Hook(lines, words)
        return words
    }

    /**
     * Word indices of [text] that are key words for [kw] (marked words are handled by the
     * existing emphasis flag, so [LyricKeywordPick.MARKED] adds none).
     */
    fun pick(text: String, kw: LyricKeyword, hook: Set<String>): Set<Int> {
        if (!kw.enabled) return emptySet()
        val ws = LyricsTools.words(text)
        return when (kw.pick) {
            LyricKeywordPick.MARKED -> emptySet()
            LyricKeywordPick.LONGEST -> {
                var best = -1; var bestLen = 3
                ws.forEachIndexed { i, w -> val n = norm(w).length; if (n > bestLen) { best = i; bestLen = n } }
                if (best >= 0) setOf(best) else emptySet()
            }
            LyricKeywordPick.REPEATED -> if (hook.isEmpty()) emptySet()
                else ws.indices.filter { norm(ws[it]) in hook }.toSet()
        }
    }

    /**
     * The key word's motion once it is sung: [ageMs] since its start (negative = not yet),
     * [timeS] media seconds, [gi] glyph index. Writes scale, dx, dy (em) and glow into [out].
     */
    fun motion(kw: LyricKeyword, ageMs: Float, timeS: Float, gi: Int, out: FloatArray) {
        out[0] = 1f; out[1] = 0f; out[2] = 0f; out[3] = 0f
        val a = kw.fxAmount
        if (a <= 0f) return
        val age = ageMs.coerceAtLeast(0f)
        val sung = ageMs >= 0f
        when (kw.fx) {
            LyricKeywordFx.NONE -> Unit
            LyricKeywordFx.POP -> if (sung) out[0] = 1f + .4f * a * exp(-age / 170f)
            LyricKeywordFx.SHAKE -> if (sung) {
                val e = exp(-age / 320f) * .05f * a
                out[1] = e * sin(age / 1000f * 2f * PI.toFloat() * 11f + gi * .9f)
                out[2] = e * .6f * sin(age / 1000f * 2f * PI.toFloat() * 9f + gi * 1.7f)
            }
            LyricKeywordFx.BOUNCE -> if (sung) out[2] = -.28f * a * abs(sin(age / 1000f * PI.toFloat() * 3.2f)) * exp(-age / 420f)
            LyricKeywordFx.WAVE -> out[2] = .07f * a * sin(timeS * 6f + gi * .7f)
            LyricKeywordFx.GLOW_PULSE -> out[3] = .9f * a * (.5f + .5f * sin(timeS * 6.5f))
        }
    }
}
