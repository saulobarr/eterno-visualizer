package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.Normalizer
import java.util.Locale

/**
 * L2.3 — the synced lyrics leave the app as standard files: LRC, Enhanced LRC (a time
 * per word), SRT and ASS (with the main style: font, size, colours, outline, position,
 * and karaoke \k timing when words have times). Pure text functions, unit-tested.
 * Lines without a time are skipped (they cannot be placed in any of these formats).
 */
internal object LyricsExport {
    enum class Format(val label: String, val extension: String, val mime: String) {
        LRC("LRC", "lrc", "text/plain"),
        ELRC("LRC por palavra", "lrc", "text/plain"),
        SRT("SRT", "srt", "application/x-subrip"),
        ASS("ASS (com estilo)", "ass", "text/plain"),
    }

    fun export(track: LyricsTrack, format: Format, title: String = ""): String = when (format) {
        Format.LRC -> lrc(track, enhanced = false, title)
        Format.ELRC -> lrc(track, enhanced = true, title)
        Format.SRT -> srt(track)
        Format.ASS -> ass(track, title)
    }

    fun fileName(title: String, format: Format): String {
        val base = title.substringBeforeLast('.').ifBlank { "letra" }
            .replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(60).ifBlank { "letra" }
        return "$base.${format.extension}"
    }

    private fun timed(track: LyricsTrack) = track.lines.filter { it.timed }.sortedBy { it.startMs }

    /** [mm:ss.xx] (LRC centiseconds). */
    fun lrcTime(ms: Long): String {
        val cs = (ms.coerceAtLeast(0L) + 5) / 10
        return "%02d:%02d.%02d".format(Locale.US, cs / 6000, (cs / 100) % 60, cs % 100)
    }

    private fun lrc(track: LyricsTrack, enhanced: Boolean, title: String): String = buildString {
        if (title.isNotBlank()) append("[ti:").append(title.substringBeforeLast('.')).append("]\n")
        append("[re:Eterno Studio]\n")
        val lines = timed(track)
        lines.forEachIndexed { i, l ->
            append('[').append(lrcTime(l.startMs)).append(']')
            if (enhanced) {
                val words = l.text.split(' ').filter { it.isNotEmpty() }
                val starts = LyricsTools.wordStarts(l)
                words.forEachIndexed { k, w ->
                    if (k > 0) append(' ')
                    append('<').append(lrcTime(starts.getOrElse(k) { l.startMs })).append('>').append(w)
                }
            } else append(l.text)
            append('\n')
            // LRC only stores starts: close the line with an empty stamp when a gap follows.
            val next = lines.getOrNull(i + 1)
            if (next == null || next.startMs > l.endMs + 50) append('[').append(lrcTime(l.endMs)).append("]\n")
        }
    }

    /** 00:00:01,234 */
    fun srtTime(ms: Long): String {
        val t = ms.coerceAtLeast(0L)
        return "%02d:%02d:%02d,%03d".format(Locale.US, t / 3_600_000, (t / 60_000) % 60, (t / 1000) % 60, t % 1000)
    }

    private fun srt(track: LyricsTrack): String = buildString {
        timed(track).forEachIndexed { i, l ->
            append(i + 1).append('\n')
            append(srtTime(l.startMs)).append(" --> ").append(srtTime(l.endMs)).append('\n')
            append(l.text).append("\n\n")
        }
    }

    /** 0:00:01.23 (ASS centiseconds). */
    fun assTime(ms: Long): String {
        val cs = (ms.coerceAtLeast(0L) + 5) / 10
        return "%d:%02d:%02d.%02d".format(Locale.US, cs / 360_000, (cs / 6000) % 60, (cs / 100) % 60, cs % 100)
    }

    /** ARGB int → ASS &HAABBGGRR (ASS alpha is inverted: 00 = opaque). */
    fun assColor(argb: Int, opacity: Float = 1f): String {
        val a = (255 - ((argb ushr 24 and 0xFF) * opacity.coerceIn(0f, 1f)).toInt()).coerceIn(0, 255)
        val r = argb shr 16 and 0xFF; val g = argb shr 8 and 0xFF; val b = argb and 0xFF
        return "&H%02X%02X%02X%02X".format(Locale.US, a, b, g, r)
    }

    private fun ass(track: LyricsTrack, title: String): String = buildString {
        val st = track.style
        val w = 1080; val h = 1920
        val font = when (st.font) {
            LyricFont.SERIF, LyricFont.SERIF_BOLD -> "Noto Serif"
            LyricFont.MONO -> "Droid Sans Mono"
            LyricFont.CONDENSED -> "Roboto Condensed"
            else -> "Roboto"
        }
        val bold = if (st.font.bold || st.font == LyricFont.BLACK) -1 else 0
        val size = (h * .045f * st.size).toInt().coerceIn(20, 300)
        val outline = "%.1f".format(Locale.US, st.strokeWidth * size)
        val shadow = "%.1f".format(Locale.US, (st.shadowDy * size).coerceAtLeast(0f) * st.shadowOpacity)
        // Numpad alignment: bottom 1-3, middle 4-6, top 7-9.
        val col = when (st.align) { LyricAlign.LEFT -> 1; LyricAlign.CENTER -> 2; LyricAlign.RIGHT -> 3 }
        val row = when { st.y > .62f -> 0; st.y < .38f -> 6; else -> 3 }
        val marginV = when (row) { 0 -> ((1f - st.y) * h - size / 2).toInt(); 6 -> (st.y * h - size / 2).toInt(); else -> 0 }
            .coerceIn(0, h / 2)
        append("[Script Info]\n")
        append("Title: ").append(title.substringBeforeLast('.').ifBlank { "Eterno Studio" }).append('\n')
        append("ScriptType: v4.00+\nPlayResX: $w\nPlayResY: $h\nWrapStyle: 0\nScaledBorderAndShadow: yes\n\n")
        append("[V4+ Styles]\n")
        append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n")
        append("Style: Eterno,$font,$size,${assColor(st.fill, st.opacity)},${assColor(st.fill2, st.opacity)},")
        append("${assColor(st.strokeColor)},${assColor(st.shadowColor, st.shadowOpacity)},$bold,0,0,0,100,100,")
        append("%.1f".format(Locale.US, st.letterSpacing * size)).append(",0,1,$outline,$shadow,${row + col},60,60,$marginV,1\n\n")
        append("[Events]\n")
        append("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n")
        // Upper-case only the words: an upper-cased tag (\K) is a different ASS effect.
        fun shown(w: String) = escapeAss(if (st.uppercase) w.uppercase(Locale.getDefault()) else w)
        for (l in timed(track)) {
            val text = if (l.hasWordTimes) {
                // Karaoke: \k = duration of each word in centiseconds.
                val words = l.text.split(' ').filter { it.isNotEmpty() }
                val starts = LyricsTools.wordStarts(l)
                words.indices.joinToString(" ") { k ->
                    val end = if (k + 1 < words.size) starts[k + 1] else l.endMs
                    "{\\k" + ((end - starts[k]).coerceAtLeast(0L) / 10) + "}" + shown(words[k])
                }
            } else shown(l.text)
            append("Dialogue: 0,${assTime(l.startMs)},${assTime(l.endMs)},Eterno,,0,0,0,,$text\n")
        }
    }

    private fun escapeAss(s: String) = s.replace("\\", "\\\\").replace("{", "(").replace("}", ")")
}

/**
 * L2.3 — "cache por música": the synced lines of a song are kept on the phone, keyed by
 * the song's name and length, so a new Lyrics project with the same song can start
 * already synced. Only the lines (text and times) travel, never the visual style.
 */
internal object LyricsSongCache {
    private const val DIR = "lyrics_by_song"

    /** Same song = same normalised name and the same length to the second. */
    fun key(songName: String, durationMs: Long): String? {
        if (songName.isBlank() || durationMs <= 0L) return null
        val base = Normalizer.normalize(songName.substringBeforeLast('.').lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9]+"), "_").trim('_').take(60)
        if (base.isEmpty()) return null
        return base + "_" + (durationMs + 500) / 1000
    }

    fun encode(lines: List<LyricLine>): String =
        JSONObject().put("v", 1).put("lines", LyricsTrack(lines = lines).toJson().optJSONArray("lines") ?: JSONArray()).toString()

    fun decode(raw: String): List<LyricLine> = runCatching {
        val json = JSONObject(raw)
        LyricsTrack.fromJson(JSONObject().put("lines", json.optJSONArray("lines") ?: JSONArray())).lines
    }.getOrDefault(emptyList())

    fun save(filesDir: File, key: String, lines: List<LyricLine>) {
        if (lines.none { it.timed }) return
        runCatching {
            val dir = File(filesDir, DIR).apply { mkdirs() }
            val tmp = File(dir, "$key.json.tmp")
            tmp.writeText(encode(lines))
            tmp.renameTo(File(dir, "$key.json"))
        }
    }

    fun load(filesDir: File, key: String): List<LyricLine> {
        val f = File(File(filesDir, DIR), "$key.json")
        if (!f.isFile || f.length() > 2_000_000L) return emptyList()
        return decode(runCatching { f.readText() }.getOrDefault(""))
    }
}
