package com.eterno.visualizer

import org.json.JSONObject

/** 1.61.0: "3, 2, 1" on the beats before the singing starts. New entries go at the end (stored by name). */
enum class LyricCountdown(val label: String, val hint: String) {
    OFF("Desligada", "Sem contagem"),
    FIRST("Antes da 1ª frase", "Conta 3, 2, 1 nas batidas antes da primeira frase"),
    GAPS("Depois das pausas", "Conta antes da 1ª frase e de cada frase que volta depois de uma pausa longa"),
}

/**
 * 1.61.0: scene-wide extras of a Lyrics video that are not text, background or logo.
 * Grouped here so [LyricsTrack] stays readable as the scene gains more of them.
 */
data class LyricExtras(
    val countdown: LyricCountdown = LyricCountdown.OFF,
    /** Colour of the countdown digit's ring. */
    val countColor: Int = 0xFFF8910E.toInt(),
    /** Silence before a line, seconds, that brings the countdown back ([LyricCountdown.GAPS]). */
    val countGapSec: Float = 8f,
    /** 1.62.0: camera over the whole frame. */
    val camera: LyricCamera = LyricCamera(),
    /** 1.63.0: transitions between stanzas. */
    val transition: LyricTransition = LyricTransition(),
    /** 1.64.0: key words of each line. */
    val keyword: LyricKeyword = LyricKeyword(),
    /** 1.65.0: audio visualizer behind the text. */
    val viz: LyricViz = LyricViz(),
    /** 1.66.0: cinema bars, light rays and lens flare. */
    val cinema: LyricCinema = LyricCinema(),
    /** 1.67.0: a different background world during the chorus. */
    val chorusBg: LyricSectionBg = LyricSectionBg(),
) {
    fun sanitized() = copy(countColor = countColor or (0xFF shl 24),
        countGapSec = if (countGapSec.isFinite()) countGapSec.coerceIn(MIN_GAP, MAX_GAP) else 8f,
        camera = camera.sanitized(), transition = transition.sanitized(), keyword = keyword.sanitized(), viz = viz.sanitized(),
        cinema = cinema.sanitized(), chorusBg = chorusBg.sanitized())

    fun toJson(): JSONObject = JSONObject().apply {
        put("count", countdown.name); put("countC", countColor); put("countGap", countGapSec.toDouble())
        put("cam", camera.toJson()); put("tr", transition.toJson()); put("kw", keyword.toJson()); put("viz", viz.toJson())
        put("cine", cinema.toJson()); put("secBg", chorusBg.toJson())
    }

    companion object {
        const val MIN_GAP = 4f
        const val MAX_GAP = 30f

        fun fromJson(j: JSONObject?): LyricExtras {
            if (j == null) return LyricExtras()
            val d = LyricExtras()
            return LyricExtras(
                LyricCountdown.values().firstOrNull { it.name == j.optString("count") } ?: d.countdown,
                j.optInt("countC", d.countColor), j.optDouble("countGap", d.countGapSec.toDouble()).toFloat(),
                LyricCamera.fromJson(j.optJSONObject("cam")), LyricTransition.fromJson(j.optJSONObject("tr")),
                LyricKeyword.fromJson(j.optJSONObject("kw")), LyricViz.fromJson(j.optJSONObject("viz")),
                LyricCinema.fromJson(j.optJSONObject("cine")),
                LyricSectionBg.fromJson(j.optJSONObject("secBg"))).sanitized()
        }
    }
}

/** Where the Lyrics countdown lands: the start of the singing, in microseconds of media time. */
internal object LyricCountdownCues {
    /** Three beats before the line must fit after 0 (three beats at 80 BPM ≈ 2.25 s); an earlier line gets none. */
    const val MIN_LEAD_MS = 2_300L

    /**
     * Sorted cue times (µs): the first timed line and, with [LyricCountdown.GAPS], every
     * line that starts at least [LyricExtras.countGapSec] after the previous line ended.
     */
    fun cues(lines: List<LyricLine>, extras: LyricExtras): LongArray {
        if (extras.countdown == LyricCountdown.OFF) return CoverHook.NO_TIMES
        val timed = lines.filter { it.timed }.sortedBy { it.startMs }
        if (timed.isEmpty()) return CoverHook.NO_TIMES
        val gapMs = (extras.countGapSec * 1000f).toLong()
        val out = ArrayList<Long>()
        var prevEnd = Long.MIN_VALUE
        for (l in timed) {
            val first = prevEnd == Long.MIN_VALUE
            if (l.startMs >= MIN_LEAD_MS && (first || (extras.countdown == LyricCountdown.GAPS && l.startMs - prevEnd >= gapMs)))
                out += l.startMs * 1000L
            if (first && extras.countdown == LyricCountdown.FIRST) break
            prevEnd = maxOf(prevEnd, l.endMs)
        }
        return out.toLongArray()
    }

    /** The countdown only (no hook, no loop), every cue: [cues] already picked which ones. */
    val FX = CoverHookFx(count = CoverCountStyle.EVERY)
}
