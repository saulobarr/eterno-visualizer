package com.eterno.visualizer

/**
 * Item 515: the way out of the Lyrics Studio. The track is stored in our own JSON,
 * so a creator who syncs here could not take the timing anywhere else. LRC (plain or
 * Enhanced LRC with word tags) and SRT are what every player and video editor reads.
 *
 * Pure Kotlin, no Android and no GL: the same text goes to the file the user picks.
 */
enum class LyricFormat(val label: String, val extension: String) {
    LRC("LRC (letra sincronizada)", "lrc"),
    SRT("SRT (legenda)", "srt"),
    /** L2.3: subtitle with the main text style and \k karaoke (see [LyricsExport.ass]). */
    ASS("ASS (legenda com estilo)", "ass"),
}

object LyricsWriter {
    /** Only timed lines can be exported; the order on screen is not the order in time. */
    fun timed(track: LyricsTrack): List<LyricLine> =
        track.lines.filter { it.timed && it.text.isNotBlank() }.sortedBy { it.startMs }

    fun write(track: LyricsTrack, format: LyricFormat): String = when (format) {
        LyricFormat.LRC -> toLrc(track)
        LyricFormat.SRT -> toSrt(track)
        LyricFormat.ASS -> LyricsExport.ass(track)
    }

    /**
     * LRC. Lines carry a start time only (a player keeps a line until the next one), and
     * word times become Enhanced LRC tags — the same format the importer reads back.
     */
    fun toLrc(track: LyricsTrack): String = buildString {
        timed(track).forEach { line ->
            append('[').append(lrcTime(line.startMs)).append(']')
            val words = line.text.split(' ').filter { it.isNotEmpty() }
            if (line.hasWordTimes && line.words!!.size == words.size) {
                line.words.forEachIndexed { i, at -> append('<').append(lrcTime(at)).append('>').append(words[i]).append(' ') }
                setLength(length - 1)
            } else {
                append(plain(line.text))
            }
            append('\n')
            // 1.15.0: the translation as a second line with the same time (read back by the importer).
            line.translation?.takeIf { it.isNotBlank() }?.let {
                append('[').append(lrcTime(line.startMs)).append(']').append(plain(it)).append('\n')
            }
        }
    }

    /** SRT: numbered blocks with a start and an end, so players can also fade a line out. */
    fun toSrt(track: LyricsTrack): String = buildString {
        timed(track).forEachIndexed { i, line ->
            append(i + 1).append('\n')
            append(srtTime(line.startMs)).append(" --> ").append(srtTime(line.endMs)).append('\n')
            // SRT stays one language: its importer joins wrapped lines, so a second line
            // would come back glued to the phrase. The translation travels in the LRC.
            append(plain(line.text)).append("\n\n")
        }
    }

    /**
     * *ênfase* is our own markup: outside the app the asterisks would be read aloud as
     * characters, so they leave the text here. (Parentheses stay: they are real lyrics.)
     */
    private fun plain(text: String): String = text.replace("*", "").trim()

    /** [mm:ss.cc] — minutes are not wrapped at 60, so a long mix still reads correctly. */
    private fun lrcTime(ms: Long): String {
        // Round to whole hundredths first so 12.996 s becomes 00:13.00, not 00:12.00.
        val cs = (ms.coerceAtLeast(0L) + 5) / 10
        return "%02d:%02d.%02d".format(cs / 6000, (cs / 100) % 60, cs % 100)
    }

    /** HH:MM:SS,mmm — SRT wants milliseconds and a comma. */
    private fun srtTime(ms: Long): String {
        val t = ms.coerceAtLeast(0L)
        return "%02d:%02d:%02d,%03d".format(t / 3_600_000, (t / 60_000) % 60, (t / 1000) % 60, t % 1000)
    }

}
