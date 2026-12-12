package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/** A timed line. [role] and [move] are optional per-line overrides set in the Lyrics Studio. */
data class LyricLine(
    val startMs: Long, val endMs: Long, val text: String,
    val role: LyricRole? = null,
    val move: LyricMove? = null,
    /** Start of each word (ms), from Enhanced LRC or word Tap-Sync; null = estimated. */
    val words: List<Long>? = null,
    /** L2.4: per-word overrides by word index (colour, size); null = none. */
    val looks: Map<Int, WordLook>? = null,
    /** 1.15.0: the line in another language, shown under it when the track's translation is on. */
    val translation: String? = null,
) {
    val timed: Boolean get() = startMs >= 0 && endMs > startMs
    val wordCount: Int get() = text.split(' ').count { it.isNotEmpty() }
    /** Word times are used only when they match the words of the current text. */
    val hasWordTimes: Boolean get() = words != null && words.size == wordCount && words.isNotEmpty()
}

/** L2.4: one word's own look. [color] 0 = keep the line's colour; [size] multiplies the text size. */
data class WordLook(val color: Int = 0, val size: Float = 1f) {
    val isDefault: Boolean get() = color == 0 && kotlin.math.abs(size - 1f) < 1e-3f
    fun sanitized() = copy(size = size.coerceIn(.5f, 2f))

    companion object {
        fun toJson(looks: Map<Int, WordLook>?): JSONObject = JSONObject().apply {
            looks?.forEach { (i, l) -> if (!l.isDefault) put(i.toString(), JSONObject().put("c", l.color).put("s", l.size.toDouble())) }
        }
        fun fromJson(json: JSONObject?): Map<Int, WordLook>? {
            if (json == null || json.length() == 0) return null
            val out = HashMap<Int, WordLook>()
            json.keys().forEach { k ->
                val i = k.toIntOrNull() ?: return@forEach
                val o = json.optJSONObject(k) ?: return@forEach
                val l = WordLook(o.optInt("c", 0), o.optDouble("s", 1.0).toFloat()).sanitized()
                if (i in 0..200 && !l.isDefault) out[i] = l
            }
            return out.takeIf { it.isNotEmpty() }
        }
    }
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
    /** Words in (parentheses) are backing vocals: smaller and softer, parentheses hidden. */
    val adlibs: Boolean = true,
    /** Real text effects (Deep Glow, Motion Blur, Eco, RGB Split, Light Sweep, Liquid Warp). */
    val fx: List<LyricFx> = emptyList(),
    /** 1.15.0: second line with each phrase's translation (off by default). */
    val translation: LyricTranslation = LyricTranslation(),
    /** 1.61.0: countdown and other scene-wide extras. */
    val extras: LyricExtras = LyricExtras(),
) {
    fun sanitized(): LyricsTrack = copy(
        lines = lines.filter { it.text.isNotBlank() }.take(MAX_LINES)
            .map { l -> l.copy(text = l.text.trim().take(MAX_CHARS),
                translation = l.translation?.replace('\n', ' ')?.trim()?.take(MAX_CHARS)?.ifEmpty { null }) },
        translation = translation.sanitized(),
        size = size.coerceIn(.6f, 1.6f), style = style.sanitized(), animation = animation.sanitized(),
        beat = beat.sanitized(), background = background.sanitized(),
        fx = fx.take(LyricFx.MAX).map { it.sanitized() }, extras = extras.sanitized())

    val timedCount: Int get() = lines.count { it.timed }

    /** How many lines carry a translation. */
    val translatedCount: Int get() = lines.count { !it.translation.isNullOrBlank() }

    fun roleOf(line: LyricLine): LyricRole = line.role ?: LyricRole.VERSE

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled); put("effect", effect.name); put("position", position.name); put("size", size.toDouble())
        put("snap", snapToBeat); put("v", 2)
        put("style", style.toJson()); put("anim", animation.toJson()); put("beat", beat.toJson())
        put("bg", background.toJson()); put("emph", emphasis); put("adlib", adlibs)
        put("tr", translation.toJson()); put("x", extras.toJson())
        put("fx", JSONArray().apply { fx.forEach { put(it.toJson()) } })
        put("roles", JSONObject().apply { roles.forEach { (r, l) -> put(r.name, l.toJson()) } })
        put("lines", JSONArray().apply { lines.forEach {
            put(JSONArray().put(it.startMs).put(it.endMs).put(it.text).put(it.role?.name ?: "").put(it.move?.name ?: "")
                .put(JSONArray().apply { it.words?.forEach { w -> put(w) } })
                .put(WordLook.toJson(it.looks)).put(it.translation ?: ""))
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
                val w = l.optJSONArray(5)
                LyricLine(l.optLong(0, -1), l.optLong(1, -1), l.optString(2),
                    enumValues<LyricRole>().firstOrNull { it.name == l.optString(3) },
                    enumValues<LyricMove>().firstOrNull { it.name == l.optString(4) },
                    if (w == null || w.length() == 0) null else (0 until w.length()).map { w.optLong(it, 0L) },
                    WordLook.fromJson(l.optJSONObject(6)),
                    l.optString(7, "").ifBlank { null })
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
            val beat = LyricBeat.fromJson(json.optJSONObject("beat"))
            var bg = LyricBackground.fromJson(json.optJSONObject("bg"))
            // 0.9.7.x kept "fundo pulsa" with the text reactions; it now lives with the background.
            if (json.optJSONObject("bg")?.has("beat") != true && beat.enabled && beat.background > 0f)
                bg = bg.copy(beat = BgBeat(enabled = true, pulse = beat.background, threshold = beat.threshold))
            return LyricsTrack(json.optBoolean("enabled", false), lines, effect, position, size,
                json.optBoolean("snap", true), style, anim, beat.copy(background = 0f),
                bg, roles,
                json.optBoolean("emph", true), json.optBoolean("adlib", true),
                json.optJSONArray("fx")?.let { a -> (0 until a.length()).mapNotNull { LyricFx.fromJson(a.optJSONObject(it)) } }
                    ?: emptyList(),
                LyricTranslation.fromJson(json.optJSONObject("tr")), LyricExtras.fromJson(json.optJSONObject("x"))).sanitized()
        }
    }
}

/** 1.15.0: how the translation line looks. Size is relative to the main text. */
data class LyricTranslation(
    val enabled: Boolean = false,
    val size: Float = .55f,
    val opacity: Float = .85f,
    val color: Int = 0xFFE6E1F5.toInt(),
    /** Space between the phrase and its translation, in the phrase's em. */
    val gap: Float = .30f,
    /** Above the phrase instead of under it. */
    val above: Boolean = false,
) {
    fun sanitized() = copy(size = size.coerceIn(.3f, 1f), opacity = opacity.coerceIn(.1f, 1f),
        gap = gap.coerceIn(0f, 1.5f), color = color or (0xFF shl 24))

    fun toJson(): JSONObject = JSONObject().apply {
        put("on", enabled); put("size", size.toDouble()); put("op", opacity.toDouble()); put("color", color)
        put("gap", gap.toDouble()); put("above", above)
    }

    companion object {
        fun fromJson(j: JSONObject?): LyricTranslation {
            val d = LyricTranslation()
            if (j == null) return d
            return LyricTranslation(j.optBoolean("on", d.enabled), j.optDouble("size", d.size.toDouble()).toFloat(),
                j.optDouble("op", d.opacity.toDouble()).toFloat(), j.optInt("color", d.color),
                j.optDouble("gap", d.gap.toDouble()).toFloat(), j.optBoolean("above", d.above)).sanitized()
        }

        /**
         * Pasted translation, one line per phrase in order. Blank lines are skipped, so a
         * pasted block with empty lines between stanzas still lines up; extra lines are dropped.
         */
        fun paste(lines: List<LyricLine>, text: String): List<LyricLine> {
            val rows = text.replace("\r", "").lines().map { it.trim() }.filter { it.isNotEmpty() }
            return lines.mapIndexed { i, l -> l.copy(translation = rows.getOrNull(i)?.take(LyricsTrack.MAX_CHARS) ?: l.translation) }
        }
    }
}

object LyricsParser {
    private val lrcTag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val srtTime = Regex("""(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})""")

    /** Detects LRC, SRT or plain text (plain lines come untimed, ready for Tap-to-Sync). */
    fun parse(raw: String, songMs: Long = 0L): List<LyricLine> {
        val text = raw.replace("\r", "").removePrefix("\uFEFF")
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
        stamped.sortBy { it.first }   // stable: same-time lines keep the file order
        // 1.15.0: a second line with the same time is that line's translation (LRC convention).
        // Further same-time lines (a romanisation and then the translation, or a blank) are
        // dropped: they would start with the phrase and squeeze it to nothing.
        val merged = ArrayList<Triple<Long, String, String?>>()
        for ((start, words) in stamped) {
            val last = merged.lastOrNull()
            if (last != null && last.first == start && last.second.isNotBlank()) {
                if (last.third == null && words.isNotBlank())
                    merged[merged.lastIndex] = Triple(start, last.second, enhanced(words).first.ifBlank { null })
                continue
            }
            if (last != null && last.first == start && words.isNotBlank()) {
                merged[merged.lastIndex] = Triple(start, words, null)   // a blank came first
                continue
            }
            merged.add(Triple(start, words, null))
        }
        val raw = merged.mapIndexedNotNull { i, (start, rawWords, translation) ->
            val (words, times) = enhanced(rawWords)
            if (words.isEmpty()) return@mapIndexedNotNull null   // empty LRC line = a pause marker
            val next = merged.getOrNull(i + 1)?.first
            val end = next ?: if (songMs > start) minOf(songMs, start + 5000) else start + 4000
            LyricLine(start, maxOf(end, start + 300), words, words = times, translation = translation)
        }
        return capInstrumentalHolds(raw)
    }

    private val wordTag = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>""")

    /** Splits an Enhanced LRC body ("<00:12.00>I <00:12.40>need") into text + word starts. */
    fun enhanced(body: String): Pair<String, List<Long>?> {
        if (!wordTag.containsMatchIn(body)) return body to null
        val words = ArrayList<String>(); val times = ArrayList<Long>()
        val parts = wordTag.split(body)
        val tags = wordTag.findAll(body).toList()
        // parts[0] = text before the first tag; parts[k+1] = text after tag k.
        parts.forEachIndexed { k, chunk ->
            val t = if (k == 0) null else tags[k - 1].let { ms(it.groupValues[1], it.groupValues[2], it.groupValues[3].ifEmpty { null }) }
            val ws = chunk.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            ws.forEachIndexed { j, w -> words.add(w); times.add(if (j == 0 && t != null) t else (times.lastOrNull() ?: t ?: 0L)) }
        }
        return words.joinToString(" ") to (if (times.size == words.size && words.isNotEmpty()) times else null)
    }

    /** Word Tap-Sync: word [wordIndex] of line [index] starts at [timeMs]. */
    fun markWord(lines: List<LyricLine>, index: Int, wordIndex: Int, timeMs: Long): List<LyricLine> {
        val l = lines.getOrNull(index) ?: return lines
        val n = l.wordCount
        if (wordIndex !in 0 until n) return lines
        val base = if (l.hasWordTimes) l.words!!.toMutableList() else LyricsTools.wordStarts(l).toMutableList()
        base[wordIndex] = timeMs
        for (k in wordIndex + 1 until n) if (base[k] < timeMs) base[k] = timeMs   // keep order
        var start = l.startMs; var end = l.endMs
        if (wordIndex == 0 || !l.timed) start = if (l.timed) minOf(l.startMs, timeMs) else timeMs
        if (!l.timed) end = timeMs + 3000
        return lines.toMutableList().also { it[index] = l.copy(startMs = start, endMs = maxOf(end, timeMs + 200), words = base) }
    }

    /** Back to estimated word timing for line [index]. */
    fun clearWords(lines: List<LyricLine>, index: Int): List<LyricLine> =
        lines.toMutableList().also { if (index in it.indices) it[index] = it[index].copy(words = null) }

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
        val prev = out[index]
        out[index] = prev.copy(startMs = timeMs, endMs = end,
            words = if (prev.timed && prev.hasWordTimes) prev.words!!.map { it + (timeMs - prev.startMs) } else null)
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
        return lines.toMutableList().also { it[index] = l.copy(startMs = start, endMs = start + (l.endMs - l.startMs),
            words = l.words?.map { w -> w + (start - l.startMs) }) }
    }

    /** Trim independently, keeping a positive duration within the known song. */
    fun trim(lines: List<LyricLine>, index: Int, startMs: Long, endMs: Long, songMs: Long): List<LyricLine> {
        if (index !in lines.indices || !lines[index].timed) return lines
        val limit = if (songMs > 0) songMs else Long.MAX_VALUE
        val start = startMs.coerceIn(0L, limit - 1)
        val end = endMs.coerceIn(start + 1, limit)
        return lines.toMutableList().also {
            it[index] = it[index].copy(startMs = start, endMs = end, words = it[index].words?.map { w -> w.coerceIn(start, end) })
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

/** Block 9: the song's lyrics over the Cover Stage (the Lyrics Studio engine, no background). */
internal object CoverLyrics {
    /** Drawn over the cover only when switched on and there is text. */
    fun visible(s: VisualizerSettings): Boolean =
        s.scene == StudioScene.COVER_STAGE && s.lyrics.enabled && s.lyrics.lines.isNotEmpty()

    /** An edit in the cover's lyrics panel: the first lines pasted switch the lyrics on. */
    fun onEdit(before: LyricsTrack, after: LyricsTrack): LyricsTrack =
        if (before.lines.isEmpty() && after.lines.isNotEmpty() && !before.enabled) after.copy(enabled = true) else after
}
