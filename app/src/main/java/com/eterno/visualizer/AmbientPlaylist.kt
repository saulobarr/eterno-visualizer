package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.min

/**
 * One song of an Ambient playlist. Times are microseconds of the source file.
 * [sourceDurationUs] = 0 means "not measured yet" (the editor measures it).
 */
internal data class AmbientTrack(
    val id: String,
    val uri: String,
    val title: String,
    val sourceDurationUs: Long = 0L,
    val startUs: Long = 0L,
    /** 0 = until the end of the file. */
    val endUs: Long = 0L,
    val volume: Float = 1f,
    val fadeInMs: Int = 0,
    val fadeOutMs: Int = 0
) {
    val effectiveEndUs: Long get() = when {
        endUs <= 0L -> sourceDurationUs
        sourceDurationUs > 0L -> min(endUs, sourceDurationUs)
        else -> endUs
    }
    val durationUs: Long get() = max(0L, effectiveEndUs - startUs)
    /** Unedited: whole file, unity gain, no fades (eligible for AAC copy without re-encoding). */
    val untouched: Boolean get() = startUs == 0L && (endUs == 0L || endUs >= sourceDurationUs) &&
        volume == 1f && fadeInMs == 0 && fadeOutMs == 0
}

/** A chapter inside a single pre-mixed file. */
internal data class AmbientMarker(val title: String, val startMs: Long)

internal data class AmbientSegment(val index: Int, val title: String, val startUs: Long, val endUs: Long) {
    val durationUs: Long get() = endUs - startUs
}

/** Highlight of the song that is playing, in the video's track list. */
internal enum class AmbientHighlight(val label: String) {
    OFF("Desligado"), MINIMAL("Minimalista"), GOLDEN("Dourado"), NOW_PLAYING("Tocando agora"),
    UNDERLINE("Sublinhado animado"), SPOTLIGHT("Holofote"), VINYL("Disco de vinil"), NEON("Neon suave")
}

/**
 * The timeline of a playlist: where each song starts and ends in the video.
 * Several files are laid end to end (with an optional gap). A single
 * pre-mixed file is split by its manual markers.
 */
internal object AmbientPlaylistPlan {
    const val MAX_TRACKS = 200
    /** Longest video (with or without audio): 280 minutes. */
    const val MAX_TOTAL_US = 280L * 60 * 1_000_000

    fun segments(tracks: List<AmbientTrack>, markers: List<AmbientMarker>, gapMs: Int = 0): List<AmbientSegment> {
        if (tracks.isEmpty()) return emptyList()
        if (tracks.size == 1 && markers.isNotEmpty()) {
            val total = tracks[0].durationUs
            val sorted = markers.filter { it.startMs >= 0 && (total == 0L || it.startMs * 1000 < total) }
                .sortedBy { it.startMs }.distinctBy { it.startMs }
            return sorted.mapIndexed { i, m ->
                val start = m.startMs * 1000
                val end = sorted.getOrNull(i + 1)?.startMs?.times(1000) ?: total
                AmbientSegment(i, m.title, start, max(start, end))
            }
        }
        var t = 0L
        val gap = gapMs.coerceIn(0, 10_000) * 1000L
        return tracks.mapIndexed { i, tr ->
            val seg = AmbientSegment(i, tr.title, t, t + tr.durationUs)
            t += tr.durationUs + if (i < tracks.lastIndex) gap else 0L
            seg
        }
    }

    fun totalUs(tracks: List<AmbientTrack>, gapMs: Int = 0): Long =
        tracks.sumOf { it.durationUs } + max(0, tracks.size - 1) * gapMs.coerceIn(0, 10_000) * 1000L

    /** Index of the segment playing at [timeUs]; the last one keeps the highlight to the end. */
    fun activeIndex(segments: List<AmbientSegment>, timeUs: Long): Int {
        if (segments.isEmpty()) return -1
        var lo = 0; var hi = segments.lastIndex; var best = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (segments[mid].startUs <= timeUs) { best = mid; lo = mid + 1 } else hi = mid - 1
        }
        return best
    }

    /** "0:00 Title" lines for a YouTube description (h:mm:ss once the video passes an hour). */
    fun youtubeTimestamps(segments: List<AmbientSegment>): String {
        val long = (segments.lastOrNull()?.startUs ?: 0L) >= 3_600_000_000L
        return segments.joinToString("\n") { s -> clock(s.startUs, long) + " " + s.title }
    }

    fun clock(us: Long, forceHours: Boolean = false): String {
        val total = max(0L, us / 1_000_000L)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return if (h > 0 || forceHours) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    /** "m:ss", "mm:ss" or "h:mm:ss" to milliseconds; null when incomplete or invalid. */
    fun parseClock(text: String): Long? {
        val m = Regex("^\\s*(?:(\\d{1,2}):)?(\\d{1,3}):(\\d{2})\\s*$").find(text) ?: return null
        val sec = m.groupValues[3].toLong(); if (sec >= 60) return null
        val h = m.groupValues[1].toLongOrNull() ?: 0L
        return ((h * 60 + m.groupValues[2].toLong()) * 60 + sec) * 1000
    }

    /** Parses "mm:ss Title" / "h:mm:ss - Title" lines into markers (used for pre-mixed files). */
    fun parseMarkers(text: String): List<AmbientMarker> = text.lines().mapNotNull { raw ->
        val m = Regex("^\\s*(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2})\\s*[-–—|]?\\s*(.+)$").find(raw) ?: return@mapNotNull null
        val h = m.groupValues[1].toLongOrNull() ?: 0L
        val ms = ((h * 60 + m.groupValues[2].toLong()) * 60 + m.groupValues[3].toLong()) * 1000
        AmbientMarker(m.groupValues[4].trim().take(120), ms)
    }

    /** Title from a file name: no extension, no track number prefix, separators to spaces. */
    fun titleFromFileName(name: String): String {
        val base = name.substringAfterLast('/').substringBeforeLast('.')
        val clean = base.replace(Regex("^\\s*\\d{1,3}\\s*[-_.)]+\\s*"), "").replace('_', ' ').trim()
        return clean.ifBlank { base }.take(120)
    }
}

/** Gain envelope of a track (volume × fade in × fade out), at a time inside its trimmed range. */
internal object AmbientGain {
    fun at(track: AmbientTrack, offsetUs: Long): Float {
        val dur = track.durationUs
        var g = track.volume.coerceIn(0f, 2f)
        val fi = track.fadeInMs * 1000L; val fo = track.fadeOutMs * 1000L
        if (fi > 0 && offsetUs < fi) g *= (offsetUs.toFloat() / fi).coerceIn(0f, 1f)
        if (fo > 0 && dur - offsetUs < fo) g *= ((dur - offsetUs).toFloat() / fo).coerceIn(0f, 1f)
        return g
    }
}

/**
 * Streaming linear resampler for interleaved stereo float frames. Keeps its
 * phase between buffers so a long file never needs to be held in memory.
 */
internal class AmbientResampler(private val inRate: Int, private val outRate: Int) {
    private val step = inRate.toDouble() / outRate
    private var pos = 0.0          // position in input frames relative to the previous buffer's tail
    private var lastL = 0f; private var lastR = 0f
    private var primed = false
    private var out = FloatArray(8192)

    /** Converts [frames] stereo frames from [input]; returns output frame count; data in [output]. */
    fun process(input: FloatArray, frames: Int): Int {
        if (inRate == outRate) {
            ensure(frames * 2); System.arraycopy(input, 0, out, 0, frames * 2); return frames
        }
        var n = 0
        if (!primed && frames > 0) { lastL = input[0]; lastR = input[1]; primed = true }
        ensure(((frames + 2) / step + 4).toInt() * 2)
        // Sample k of this buffer is at index k; index -1 is the previous tail (lastL/lastR).
        while (true) {
            val i = kotlin.math.floor(pos).toInt()
            if (i + 1 >= frames) break
            val f = (pos - i).toFloat()
            val l0 = if (i < 0) lastL else input[i * 2]; val r0 = if (i < 0) lastR else input[i * 2 + 1]
            val l1 = input[(i + 1) * 2]; val r1 = input[(i + 1) * 2 + 1]
            out[n * 2] = l0 + (l1 - l0) * f; out[n * 2 + 1] = r0 + (r1 - r0) * f
            n++; pos += step
        }
        if (frames > 0) { lastL = input[(frames - 1) * 2]; lastR = input[(frames - 1) * 2 + 1] }
        pos -= frames
        return n
    }

    val output: FloatArray get() = out
    private fun ensure(size: Int) { if (out.size < size) out = FloatArray(max(size, out.size * 2)) }
}

/** JSON of the playlist fields stored in [AmbientConfig]. */
internal object AmbientPlaylistJson {
    fun tracks(list: List<AmbientTrack>) = JSONArray().apply {
        list.forEach { t -> put(JSONObject().apply {
            put("id", t.id); put("uri", t.uri); put("title", t.title); put("dur", t.sourceDurationUs)
            put("start", t.startUs); put("end", t.endUs); put("volume", t.volume.toDouble())
            put("fadeIn", t.fadeInMs); put("fadeOut", t.fadeOutMs)
        }) }
    }

    fun readTracks(a: JSONArray?): List<AmbientTrack> {
        if (a == null) return emptyList()
        val out = ArrayList<AmbientTrack>(); val ids = HashSet<String>()
        for (i in 0 until min(a.length(), AmbientPlaylistPlan.MAX_TRACKS)) {
            val o = a.optJSONObject(i) ?: continue
            val uri = o.optString("uri").take(1024); if (uri.isBlank()) continue
            var id = o.optString("id").take(40).ifBlank { "t$i" }
            while (!ids.add(id)) id += "+"
            val dur = o.optLong("dur", 0L).coerceIn(0L, AmbientPlaylistPlan.MAX_TOTAL_US)
            val start = o.optLong("start", 0L).coerceIn(0L, if (dur > 0) dur else AmbientPlaylistPlan.MAX_TOTAL_US)
            val end = o.optLong("end", 0L).coerceIn(0L, if (dur > 0) dur else AmbientPlaylistPlan.MAX_TOTAL_US)
            out += AmbientTrack(id, uri, o.optString("title").take(120).ifBlank { "Faixa ${i + 1}" }, dur, start,
                if (end in 1..start) 0L else end,
                o.optDouble("volume", 1.0).toFloat().let { if (it.isFinite()) it.coerceIn(0f, 2f) else 1f },
                o.optInt("fadeIn", 0).coerceIn(0, 30_000), o.optInt("fadeOut", 0).coerceIn(0, 30_000))
        }
        return out
    }

    fun markers(list: List<AmbientMarker>) = JSONArray().apply {
        list.forEach { put(JSONObject().apply { put("title", it.title); put("ms", it.startMs) }) }
    }

    fun readMarkers(a: JSONArray?): List<AmbientMarker> {
        if (a == null) return emptyList()
        return (0 until min(a.length(), 500)).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val ms = o.optLong("ms", -1L); if (ms < 0) return@mapNotNull null
            AmbientMarker(o.optString("title").take(120), ms)
        }
    }
}

/** Pure playlist editing (unit-tested; the editor only calls these). */
internal object AmbientPlaylistEdit {
    fun add(list: List<AmbientTrack>, items: List<Pair<String, String>>, durations: (String) -> Long = { 0L }): List<AmbientTrack> {
        val taken = list.map { it.id }.toMutableSet()
        val out = list.toMutableList()
        for ((uri, name) in items) {
            if (out.size >= AmbientPlaylistPlan.MAX_TRACKS) break
            var n = out.size + 1
            while ("t$n" in taken) n++
            val id = "t$n"; taken += id
            out += AmbientTrack(id, uri, AmbientPlaylistPlan.titleFromFileName(name), durations(uri))
        }
        return out
    }
    fun remove(list: List<AmbientTrack>, ids: Set<String>) = list.filterNot { it.id in ids }
    fun move(list: List<AmbientTrack>, id: String, delta: Int): List<AmbientTrack> {
        val i = list.indexOfFirst { it.id == id }; val j = i + delta
        if (i < 0 || j !in list.indices) return list
        return list.toMutableList().apply { add(j, removeAt(i)) }
    }
    fun moveTo(list: List<AmbientTrack>, id: String, index: Int): List<AmbientTrack> {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return list
        return list.toMutableList().apply { val t = removeAt(i); add(index.coerceIn(0, size), t) }
    }
    fun update(list: List<AmbientTrack>, t: AmbientTrack) = list.map { if (it.id == t.id) t else it }
    /** New file for a track: keeps title edits only when the user had renamed it. */
    fun replace(list: List<AmbientTrack>, id: String, uri: String, name: String, durationUs: Long) = list.map {
        if (it.id != id) it else it.copy(uri = uri, title = AmbientPlaylistPlan.titleFromFileName(name),
            sourceDurationUs = durationUs, startUs = 0L, endUs = 0L)
    }
}
