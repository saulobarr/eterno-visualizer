package com.eterno.visualizer

import org.json.JSONObject

/** 1.63.0: full-frame transitions between stanzas. Stored by name; [shader] is fixed per entry. */
enum class LyricTransitionStyle(val label: String, val hint: String, val shader: Float) {
    NONE("Nenhuma", "Sem transição", 0f),
    FLASH("Clarão", "Um flash branco na virada", 1f),
    LIGHT_WIPE("Faixa de luz", "Uma faixa de luz atravessa a tela", 2f),
    ZOOM_BLUR("Zoom borrado", "A imagem corre para o centro, como um zoom rápido", 3f),
    GLITCH("Glitch", "Fatias deslizam e as cores se separam", 4f),
    WHIP("Chicote", "Borrão de movimento de lado, como um giro rápido da câmera", 5f),
    DIP("Piscar no preto", "A tela apaga e volta", 6f),
    MIX("Variado", "Alterna entre as transições a cada virada", 0f),
}

/** Where the transitions happen. */
enum class LyricTransitionCue(val label: String) {
    PARTS("Troca de parte"),
    PAUSES("Depois de pausas"),
    LINES("Toda frase"),
}

data class LyricTransition(
    val style: LyricTransitionStyle = LyricTransitionStyle.NONE,
    val cue: LyricTransitionCue = LyricTransitionCue.PARTS,
    /** Whole length, seconds, centred on the line that starts. */
    val seconds: Float = .6f,
    val amount: Float = 1f,
    /** Silence before a line, seconds, that counts as a pause ([LyricTransitionCue.PAUSES]). */
    val gapSec: Float = 1.5f,
) {
    val active: Boolean get() = style != LyricTransitionStyle.NONE && amount > 0f

    fun sanitized() = copy(seconds = fin(seconds, .6f).coerceIn(MIN_SEC, MAX_SEC), amount = fin(amount, 1f).coerceIn(0f, 1f),
        gapSec = fin(gapSec, 1.5f).coerceIn(.5f, 10f))

    fun toJson(): JSONObject = JSONObject().apply {
        put("style", style.name); put("cue", cue.name); put("sec", seconds.toDouble()); put("amt", amount.toDouble())
        put("gap", gapSec.toDouble())
    }

    companion object {
        const val MIN_SEC = .2f
        const val MAX_SEC = 1.5f
        private fun fin(v: Float, d: Float) = if (v.isFinite()) v else d

        fun fromJson(j: JSONObject?): LyricTransition {
            if (j == null) return LyricTransition()
            val d = LyricTransition()
            return LyricTransition(
                LyricTransitionStyle.values().firstOrNull { it.name == j.optString("style") } ?: d.style,
                LyricTransitionCue.values().firstOrNull { it.name == j.optString("cue") } ?: d.cue,
                j.optDouble("sec", d.seconds.toDouble()).toFloat(), j.optDouble("amt", d.amount.toDouble()).toFloat(),
                j.optDouble("gap", d.gapSec.toDouble()).toFloat()).sanitized()
        }
    }
}

/** Transition state at one media time. Pure maths, media time only (preview = MP4). */
internal object LyricTransitionMath {
    const val STYLE = 0  // shader value, 0 = none
    const val AMOUNT = 1 // 0..1 envelope × amount
    const val PHASE = 2  // -1 at the start of the window, 0 at the line, 1 at the end
    const val SEED = 3   // glitch: pattern seed (0..7) + 8 × pattern changes per window (2..8)
    const val SIZE = 4

    private val CYCLE = LyricTransitionStyle.values().filter { it.shader > 0f }

    /** Cue times (ms): the lines a transition leads into. Never the very first line. */
    fun cues(track: LyricsTrack, tr: LyricTransition): LongArray {
        val timed = track.lines.filter { it.timed }.sortedBy { it.startMs }
        val out = ArrayList<Long>()
        val gapMs = (tr.gapSec * 1000f).toLong()
        var prevEnd = Long.MIN_VALUE
        for (i in timed.indices) {
            val l = timed[i]
            if (i > 0) {
                val take = when (tr.cue) {
                    LyricTransitionCue.PARTS -> track.roleOf(l) != track.roleOf(timed[i - 1])
                    LyricTransitionCue.PAUSES -> l.startMs - prevEnd >= gapMs
                    LyricTransitionCue.LINES -> true
                }
                if (take && (out.isEmpty() || l.startMs > out.last())) out += l.startMs
            }
            prevEnd = maxOf(prevEnd, l.endMs)
        }
        return out.toLongArray()
    }

    fun styleAt(tr: LyricTransition, index: Int): LyricTransitionStyle =
        if (tr.style == LyricTransitionStyle.MIX) CYCLE[Math.floorMod(index, CYCLE.size)] else tr.style

    fun evaluate(tr: LyricTransition, cues: LongArray, timeMs: Long, out: FloatArray) {
        out.fill(0f)
        if (!tr.active || cues.isEmpty()) return
        val full = (tr.seconds * 500f).toLong().coerceAtLeast(1L)
        // The cue whose window holds t. Windows of close cues are shortened to meet halfway,
        // so one never cuts the other off in the middle (no one-frame jump).
        val i = MusicEventBus.floor(cues, timeMs + full)
        if (i < 0) return
        var k0 = i
        if (i > 0 && timeMs - cues[i - 1] < cues[i] - timeMs) k0 = i - 1
        val half = halfWindow(cues, k0, full)
        val d = timeMs - cues[k0]
        if (d < -half || d > half) return
        val u = d.toFloat() / half
        val k = 1f - kotlin.math.abs(u)
        out[STYLE] = styleAt(tr, k0).shader
        out[AMOUNT] = k * k * (3f - 2f * k) * tr.amount
        out[PHASE] = u
        // Glitch pattern changes at most ~10 per second (under 12 Hz: the 30 fps MP4 shows what the preview shows).
        val steps = Math.round(half * 2f / 100f).coerceIn(2, 8)
        out[SEED] = (k0 % 8 + 8 * steps).toFloat()
    }

    /** Half the window of cue [k], ms: never past halfway to its neighbours. */
    fun halfWindow(cues: LongArray, k: Int, full: Long): Long {
        var h = full
        if (k > 0) h = minOf(h, (cues[k] - cues[k - 1]) / 2)
        if (k < cues.size - 1) h = minOf(h, (cues[k + 1] - cues[k]) / 2)
        return h.coerceAtLeast(1L)
    }
}
