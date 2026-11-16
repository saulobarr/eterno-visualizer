package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.exp

/** Lyrics Studio, etapa 1 (no AI): timed lines, 10 effects, safe-zone positions. */
data class LyricLine(val startMs: Long, val endMs: Long, val text: String) {
    val timed: Boolean get() = startMs >= 0 && endMs > startMs
}

enum class LyricEffect(val label: String) {
    FADE("Aparecer"), TYPEWRITER("Máquina de escrever"), POP("Pop"), SLAM("Slam no kick"),
    RISE("Subir"), ZOOM("Zoom suave"), GLITCH("Glitch"), WAVE("Onda"), KARAOKE("Karaokê"), FLASH("Flash")
}

/** Vertical centre of the text (fraction of the frame from the top). LOW stays above the
 *  bottom ~22% where TikTok/Reels/Shorts put captions and buttons (item 512). */
enum class LyricPosition(val label: String, val y: Float) {
    LOW("Embaixo (área segura)", .70f), CENTER("Centro", .50f), HIGH("Em cima", .24f)
}

data class LyricsTrack(
    val enabled: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
    val effect: LyricEffect = LyricEffect.POP,
    val position: LyricPosition = LyricPosition.LOW,
    val size: Float = 1f,
) {
    fun sanitized(): LyricsTrack = copy(
        lines = lines.filter { it.text.isNotBlank() }.take(MAX_LINES)
            .map { it.copy(text = it.text.trim().take(MAX_CHARS)) },
        size = size.coerceIn(.6f, 1.6f))

    val timedCount: Int get() = lines.count { it.timed }

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled); put("effect", effect.name); put("position", position.name); put("size", size.toDouble())
        put("lines", JSONArray().apply { lines.forEach { put(JSONArray().put(it.startMs).put(it.endMs).put(it.text)) } })
    }

    companion object {
        const val MAX_LINES = 400
        const val MAX_CHARS = 80

        fun fromJson(json: JSONObject?): LyricsTrack {
            if (json == null) return LyricsTrack()
            val arr = json.optJSONArray("lines") ?: JSONArray()
            val lines = (0 until arr.length()).mapNotNull { i ->
                val l = arr.optJSONArray(i) ?: return@mapNotNull null
                LyricLine(l.optLong(0, -1), l.optLong(1, -1), l.optString(2))
            }
            return LyricsTrack(json.optBoolean("enabled", false), lines,
                LyricEffect.values().firstOrNull { it.name == json.optString("effect") } ?: LyricEffect.POP,
                LyricPosition.values().firstOrNull { it.name == json.optString("position") } ?: LyricPosition.LOW,
                json.optDouble("size", 1.0).toFloat()).sanitized()
        }
    }
}

object LyricsParser {
    private val lrcTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val srtTime = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")

    /** Detects LRC, SRT or plain text (plain lines come untimed, ready for Tap-to-Sync). */
    fun parse(raw: String, songMs: Long = 0L): List<LyricLine> {
        val text = raw.replace("\r", "").removePrefix("﻿")
        return when {
            srtTime.containsMatchIn(text) -> parseSrt(text)
            lrcTag.containsMatchIn(text) -> parseLrc(text, songMs)
            else -> text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(-1, -1, it) }
        }.take(LyricsTrack.MAX_LINES)
    }

    private fun ms(min: String, sec: String, frac: String?): Long {
        val f = frac ?: "0"
        val fracMs = when (f.length) { 1 -> f.toLong() * 100; 2 -> f.toLong() * 10; else -> f.take(3).toLong() }
        return min.toLong() * 60_000 + sec.toLong() * 1000 + fracMs
    }

    fun parseLrc(text: String, songMs: Long = 0L): List<LyricLine> {
        val stamped = ArrayList<Pair<Long, String>>()
        for (line in text.lines()) {
            val tags = lrcTag.findAll(line).toList()
            if (tags.isEmpty()) continue
            val words = line.substring(tags.last().range.last + 1).trim()
            for (t in tags) stamped.add(ms(t.groupValues[1], t.groupValues[2], t.groupValues[3].ifEmpty { null }) to words)
        }
        stamped.sortBy { it.first }
        return stamped.mapIndexedNotNull { i, (start, words) ->
            if (words.isEmpty()) return@mapIndexedNotNull null   // empty LRC line = a pause marker
            val next = stamped.getOrNull(i + 1)?.first
            val end = next ?: if (songMs > start) minOf(songMs, start + 5000) else start + 4000
            LyricLine(start, maxOf(end, start + 300), words)
        }
    }

    fun parseSrt(text: String): List<LyricLine> = text.split(Regex("\n\\s*\n")).mapNotNull { block ->
        val m = srtTime.find(block) ?: return@mapNotNull null
        val g = m.groupValues
        val start = g[1].toLong() * 3_600_000 + ms(g[2], g[3], g[4])
        val end = g[5].toLong() * 3_600_000 + ms(g[6], g[7], g[8])
        val words = block.substring(m.range.last + 1).lines().map { it.trim() }.filter { it.isNotEmpty() }
            .joinToString(" ")
        if (words.isEmpty() || end <= start) null else LyricLine(start, end, words)
    }

    /** Tap-to-Sync: line [index] starts at [timeMs]; the previous one ends there. */
    fun mark(lines: List<LyricLine>, index: Int, timeMs: Long, songMs: Long): List<LyricLine> {
        if (index !in lines.indices) return lines
        val out = lines.toMutableList()
        if (index > 0 && out[index - 1].startMs >= 0) out[index - 1] = out[index - 1].copy(endMs = maxOf(timeMs, out[index - 1].startMs + 200))
        val end = if (songMs > timeMs) minOf(songMs, timeMs + 4000) else timeMs + 4000
        out[index] = out[index].copy(startMs = timeMs, endMs = end)
        return out
    }

    /** The first line still waiting for a tap. */
    fun nextToMark(lines: List<LyricLine>): Int = lines.indexOfFirst { !it.timed }.let { if (it < 0) lines.size else it }

    fun unmark(lines: List<LyricLine>, index: Int): List<LyricLine> =
        if (index !in lines.indices) lines else lines.toMutableList().also { it[index] = it[index].copy(startMs = -1, endMs = -1) }
}

/** Per-frame look of the active line. Pure, so preview and export match. */
data class LyricFrame(
    val text: String, val alpha: Float, val scale: Float, val offsetY: Float,
    val reveal: Float, val glitch: Float, val wave: Float, val bright: Float,
)

object LyricsAnimator {
    fun active(lines: List<LyricLine>, timeMs: Long): LyricLine? =
        lines.lastOrNull { it.timed && it.startMs <= timeMs && timeMs < it.endMs }

    fun frame(track: LyricsTrack, timeMs: Long, kick: Float, waveTime: Float): LyricFrame? {
        if (!track.enabled) return null
        val line = active(track.lines, timeMs) ?: return null
        val age = (timeMs - line.startMs).toFloat()
        val left = (line.endMs - timeMs).toFloat()
        val span = (line.endMs - line.startMs).coerceAtLeast(1).toFloat()
        val fadeIn = (age / 220f).coerceIn(0f, 1f)
        val fadeOut = (left / 180f).coerceIn(0f, 1f)
        var alpha = minOf(fadeIn, fadeOut)
        var scale = 1f; var dy = 0f; var reveal = 1f; var glitch = 0f; var wave = 0f; var bright = 1f
        val k = kick.coerceIn(0f, 1f)
        when (track.effect) {
            LyricEffect.FADE -> Unit
            LyricEffect.TYPEWRITER -> { reveal = (age / (line.text.length * 45f + 200f)).coerceIn(0f, 1f); alpha = fadeOut }
            LyricEffect.POP -> { val t = (age / 220f).coerceIn(0f, 1f); scale = .6f + .4f * backOut(t) }
            LyricEffect.SLAM -> { scale = 1f + .6f * exp(-age / 90f) + .08f * k; alpha = fadeOut }
            LyricEffect.RISE -> { val t = (age / 320f).coerceIn(0f, 1f); dy = .05f * (1f - smooth(t)) }
            LyricEffect.ZOOM -> { val t = (age / 400f).coerceIn(0f, 1f); scale = 1.15f - .15f * smooth(t) }
            LyricEffect.GLITCH -> glitch = .02f * exp(-age / 220f) + .012f * k
            LyricEffect.WAVE -> wave = 1f
            LyricEffect.KARAOKE -> { reveal = (age / span).coerceIn(0f, 1f) }
            LyricEffect.FLASH -> bright = 1f + .8f * exp(-age / 140f)   // mild: never a full-white strobe
        }
        return LyricFrame(line.text, alpha.coerceIn(0f, 1f), scale, dy, reveal, glitch, wave, bright)
    }

    private fun smooth(t: Float) = t * t * (3f - 2f * t)
    private fun backOut(t: Float): Float { val c = 1.7f; val u = t - 1f; return 1f + (c + 1f) * u * u * u + c * u * u }
}
