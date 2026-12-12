package com.eterno.visualizer

import android.content.Context

/**
 * Ready-to-paste YouTube text (1.52.0): a title, a description with the mix's chapters and
 * the channel's fixed footer (links, credits), and hashtags. Pure text, shared by the panel
 * and the JVM tests; the footer and the channel's hashtags are saved once per device, since
 * they repeat in every video.
 */
internal object YouTubeDescription {
    /** YouTube's limits. */
    const val MAX_TITLE = 100
    const val MAX_DESCRIPTION = 5000
    /** YouTube ignores every hashtag of a video with more than 60; a handful works best. */
    const val YT_MAX_HASHTAGS = 60
    const val MAX_HASHTAGS = 15
    /** The first three hashtags show above the title. */
    const val SHOWN_HASHTAGS = 3
    const val MAX_FOOTER = 1500
    const val MAX_TAG = 40

    enum class Language(val label: String, val tracklist: String, val listen: String) {
        PT("Português", "Faixas", "Ouça até o fim"),
        EN("English", "Tracklist", "Listen to the end")
    }

    /** "#Word" from free text: letters and digits of any script, spaces and symbols dropped. */
    fun tag(text: String): String? {
        val body = buildString {
            for (ch in text.trim().removePrefix("#")) if (ch.isLetterOrDigit() || ch == '_') append(ch)
        }.take(MAX_TAG)
        return if (body.isEmpty() || body.all { it.isDigit() }) null else "#$body"
    }

    /**
     * Hashtags in order: #Shorts first for a vertical video, then artist, title and the
     * channel's own (typed with spaces, commas or #). Case-insensitive duplicates dropped,
     * at most [MAX_HASHTAGS].
     */
    fun hashtags(title: String, artist: String, channelTags: String, shorts: Boolean): List<String> {
        val out = LinkedHashMap<String, String>()
        fun add(t: String?) { if (t != null && out.size < MAX_HASHTAGS) out.putIfAbsent(t.lowercase(), t) }
        if (shorts) add("#Shorts")
        add(tag(artist))
        add(tag(title))
        for (w in channelTags.split(',', ' ', '\n', '\t', ';')) add(tag(w))
        return out.values.toList()
    }

    /** "Artist - Title", the title alone, or [fallback] (the file name). */
    fun title(title: String, artist: String, fallback: String = "", shorts: Boolean = false): String {
        val t = title.trim().ifEmpty { fallback.trim().substringBeforeLast('.') }
        val a = artist.trim()
        val base = when {
            t.isEmpty() -> a
            a.isEmpty() -> t
            else -> "$a - $t"
        }
        val full = if (shorts && base.isNotEmpty()) "$base #Shorts" else base
        return if (full.length <= MAX_TITLE) full else base.take(MAX_TITLE)
    }

    /** The whole description, cut to YouTube's limit. */
    fun description(
        title: String, artist: String, tracks: List<CoverTrackList.Track>, footer: String,
        tags: List<String>, lang: Language, fallback: String = "",
    ): String {
        val parts = ArrayList<String>()
        val head = title(title, artist, fallback)
        if (head.isNotEmpty()) parts += head
        if (tracks.size >= 2) parts += lang.tracklist + ":\n" + CoverTrackList.chapters(tracks)
        footer.trim().take(MAX_FOOTER).takeIf { it.isNotEmpty() }?.let { parts += it }
        if (tags.isNotEmpty()) parts += tags.joinToString(" ")
        return parts.joinToString("\n\n").take(MAX_DESCRIPTION)
    }

    /** What may keep YouTube from showing the text as meant. */
    fun issues(title: String, description: String, tags: List<String>, tracks: List<CoverTrackList.Track>): List<String> {
        val out = ArrayList<String>()
        if (title.isBlank()) out += "Preencha o nome da música (ou do mix) para o título."
        if (title.length > MAX_TITLE) out += "O título passa de $MAX_TITLE caracteres."
        if (description.length >= MAX_DESCRIPTION) out += "A descrição foi cortada em $MAX_DESCRIPTION caracteres."
        if (tags.size > YT_MAX_HASHTAGS) out += "Mais de $YT_MAX_HASHTAGS hashtags: o YouTube ignora todas."
        if (description.contains('<') || description.contains('>')) out += "O YouTube não aceita < ou > na descrição."
        if (tracks.size >= 2) out += CoverTrackList.chapterIssues(tracks, 0f)
        return out
    }

    // Channel-wide text kept on the device (the footer and the hashtags repeat in every video).
    private const val PREFS = "eterno_youtube_text_v1"

    fun loadFooter(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("footer", "") ?: ""

    fun loadTags(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("tags", "") ?: ""

    fun save(context: Context, footer: String, tags: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("footer", footer.take(MAX_FOOTER)).putString("tags", tags.take(MAX_FOOTER)).apply()
    }
}
