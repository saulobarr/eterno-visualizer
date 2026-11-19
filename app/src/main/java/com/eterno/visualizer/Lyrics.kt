package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/** A timed line. [role] and [move] are optional per-line overrides set in the Lyrics Studio. */
data class LyricLine(
    val startMs: Long, val endMs: Long, val text: String,
    val role: LyricRole? = null,
    val move: LyricMove? = null,
) {
    val timed: Boolean get() = startMs >= 0 && endMs > startMs
}

/** Etapa 1 effects, kept only to read old projects (mapped to [LyricMove]). */
enum class LyricEffect(val label: String, val move: LyricMove) {
    FADE("Aparecer", LyricMove.FADE), TYPEWRITER("Máquina de escrever", LyricMove.TYPEWRITER),
    POP("Pop", LyricMove.POP), SLAM("Slam no kick", LyricMove.SLAM), RISE("Subir", LyricMove.RISE),
    ZOOM("Zoom suave", LyricMove.ZOOM_OUT), GLITCH("Glitch", LyricMove.GLITCH), WAVE("Onda", LyricMove.WAVE),
    KARAOKE("Karaokê", LyricMove.FADE), FLASH("Flash", LyricMove.FADE)
}

/** Etapa 1 positions, kept only to read old projects. */
enum class LyricPosition(val label: String, val y: Float) {
    LOW("Embaixo (área segura)", .70f), CENTER("Centro", .50f), HIGH("Em cima", .24f)
}

data class LyricsTrack(
    val enabled: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
    val effect: LyricEffect = LyricEffect.POP,
    val position: LyricPosition = LyricPosition.LOW,
    val size: Float = 1f,
    /** Item 507: Tap-to-Sync snaps to the beat grid. */
    val snapToBeat: Boolean = true,
    val style: LyricTextStyle = LyricTextStyle(),
    val animation: LyricAnimation = LyricAnimation(),
    val beat: LyricBeat = LyricBeat(),
    val background: LyricBackground = LyricBackground(),
    val roles: Map<LyricRole, RoleLook> = mapOf(LyricRole.CHORUS to RoleLook.CHORUS_DEFAULT),
    /** *palavra* and ALL-CAPS words get the highlight colour and a little size. */
    val emphasis: Boolean = true,
) {
    fun sanitized(): LyricsTrack = copy(
        lines = lines.filter { it.text.isNotBlank() }.take(MAX_LINES)
            .map { it.copy(text = it.text.trim().take(MAX_CHARS)) },
        size = size.coerceIn(.6f, 1.6f), style = style.sanitized(), animation = animation.sanitized(),
        beat = beat.sanitized(), background = background.sanitized())

    val timedCount: Int get() = lines.count { it.timed }

    fun roleOf(line: LyricLine): LyricRole = line.role ?: LyricRole.VERSE

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled); put("effect", effect.name); put("position", position.name); put("size", size.toDouble())
        put("snap", snapToBeat); put("v", 2)
        put("style", style.toJson()); put("anim", animation.toJson()); put("beat", beat.toJson())
        put("bg", background.toJson()); put("emph", emphasis)
        put("roles", JSONObject().apply { roles.forEach { (r, l) -> put(r.name, l.toJson()) } })
        put("lines", JSONArray().apply { lines.forEach {
            put(JSONArray().put(it.startMs).put(it.endMs).put(it.text).put(it.role?.name ?: "").put(it.move?.name ?: ""))
        } })
    }

    companion object {
        const val MAX_LINES = 400
        const val MAX_CHARS = 120

        fun fromJson(json: JSONObject?): LyricsTrack {
            if (json == null) return LyricsTrack()
            val arr = json.optJSONArray("lines") ?: JSONArray()
            val lines = (0 until arr.length()).mapNotNull { i ->
                val l = arr.optJSONArray(i) ?: return@mapNotNull null
                LyricLine(l.optLong(0, -1), l.optLong(1, -1), l.optString(2),
                    enumValues<LyricRole>().firstOrNull { it.name == l.optString(3) },
                    enumValues<LyricMove>().firstOrNull { it.name == l.optString(4) })
            }
            val effect = LyricEffect.values().firstOrNull { it.name == json.optString("effect") } ?: LyricEffect.POP
            val position = LyricPosition.values().firstOrNull { it.name == json.optString("position") } ?: LyricPosition.LOW
            val size = json.optDouble("size", 1.0).toFloat()
            val v2 = json.has("style")
            // Etapa 1 projects: carry the chosen effect, position and size into the new model.
            val style = if (v2) LyricTextStyle.fromJson(json.optJSONObject("style"))
                else LyricTextStyle(y = position.y, size = size)
            val anim = if (v2) LyricAnimation.fromJson(json.optJSONObject("anim"))
                else LyricAnimation(move = effect.move,
                    loop = if (effect == LyricEffect.KARAOKE) LyricLoop.KARAOKE
                        else if (effect == LyricEffect.WAVE) LyricLoop.WAVE else LyricLoop.NONE)
            val roles = json.optJSONObject("roles")?.let { r ->
                LyricRole.values().filter { r.has(it.name) }.associateWith { RoleLook.fromJson(r.optJSONObject(it.name)) }
            } ?: mapOf(LyricRole.CHORUS to RoleLook.CHORUS_DEFAULT)
            return LyricsTrack(json.optBoolean("enabled", false), lines, effect, position, size,
                json.optBoolean("snap", true), style, anim, LyricBeat.fromJson(json.optJSONObject("beat")),
                LyricBackground.fromJson(json.optJSONObject("bg")), roles,
                json.optBoolean("emph", true)).sanitized()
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
        val raw = stamped.mapIndexedNotNull { i, (start, words) ->
            if (words.isEmpty()) return@mapIndexedNotNull null   // empty LRC line = a pause marker
            val next = stamped.getOrNull(i + 1)?.first
            val end = next ?: if (songMs > start) minOf(songMs, start + 5000) else start + 4000
            LyricLine(start, maxOf(end, start + 300), words)
        }
        return capInstrumentalHolds(raw)
    }

    /**
     * LRC only stores starts, so the line before an instrumental break would stay on
     * screen through the whole break (seen on a real file: 37 s). A line much longer
     * than the song's typical line is cut to 1.3× that typical length.
     */
    fun capInstrumentalHolds(lines: List<LyricLine>): List<LyricLine> {
        val durations = lines.filter { it.timed }.map { it.endMs - it.startMs }.sorted()
        if (durations.size < 3) return lines
        val median = durations[durations.size / 2]
        val limit = maxOf(median * 13 / 10, 4000L)
        return lines.map { l ->
            if (l.timed && l.endMs - l.startMs > maxOf(median * 2, 8000L)) l.copy(endMs = l.startMs + limit) else l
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

    /**
     * Item 507: snap a tap to the nearest beat or half beat of the grid, but only
     * when it is close (≤ 120 ms), so an intentional off-beat entry is kept.
     */
    fun snap(timeMs: Long, gridUs: LongArray, maxMs: Long = 120L): Long {
        if (gridUs.size < 2) return timeMs
        val t = timeMs * 1000L
        var lo = 0; var hi = gridUs.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) / 2; if (gridUs[mid] <= t) lo = mid else hi = mid - 1 }
        val cands = ArrayList<Long>(4)
        cands.add(gridUs[lo])
        if (lo + 1 < gridUs.size) { cands.add(gridUs[lo + 1]); cands.add((gridUs[lo] + gridUs[lo + 1]) / 2) }
        if (lo > 0) cands.add((gridUs[lo - 1] + gridUs[lo]) / 2)
        val best = cands.minByOrNull { kotlin.math.abs(it - t) } ?: return timeMs
        return if (kotlin.math.abs(best - t) <= maxMs * 1000L) best / 1000L else timeMs
    }

    /** Move one line's start by [deltaMs] (its end keeps its length; neighbours untouched). */
    fun nudge(lines: List<LyricLine>, index: Int, deltaMs: Long): List<LyricLine> {
        if (index !in lines.indices || !lines[index].timed) return lines
        val l = lines[index]
        val start = (l.startMs + deltaMs).coerceAtLeast(0L)
        return lines.toMutableList().also { it[index] = l.copy(startMs = start, endMs = start + (l.endMs - l.startMs)) }
    }

    /** Trim independently, keeping a positive duration within the known song. */
    fun trim(lines: List<LyricLine>, index: Int, startMs: Long, endMs: Long, songMs: Long): List<LyricLine> {
        if (index !in lines.indices || !lines[index].timed) return lines
        val limit = if (songMs > 0) songMs else Long.MAX_VALUE
        val start = startMs.coerceIn(0L, limit - 1)
        val end = endMs.coerceIn(start + 1, limit)
        return lines.toMutableList().also {
            it[index] = it[index].copy(startMs = start, endMs = end)
        }
    }

    /** The first line still waiting for a tap. */
    fun nextToMark(lines: List<LyricLine>): Int = lines.indexOfFirst { !it.timed }.let { if (it < 0) lines.size else it }

    fun unmark(lines: List<LyricLine>, index: Int): List<LyricLine> =
        if (index !in lines.indices) lines else lines.toMutableList().also { it[index] = it[index].copy(startMs = -1, endMs = -1) }
}

object LyricsAnimator {
    fun active(lines: List<LyricLine>, timeMs: Long): LyricLine? =
        lines.filter { it.timed && it.startMs <= timeMs }.maxByOrNull { it.startMs }
            ?.takeIf { timeMs < it.endMs }
}
