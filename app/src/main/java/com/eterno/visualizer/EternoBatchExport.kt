package com.eterno.visualizer

import java.util.Date

/** One song in the TikTok export queue. */
internal data class BatchItem(val source: String, val musicName: String, val fileName: String)

/** Pure planning for "Exportar várias músicas": names, per-song settings, progress. */
internal object EternoBatchExport {
    const val MAX_SONGS = 20

    /** File names from the template and each song; duplicates get _2, _3… */
    fun plan(templateLabel: String, songs: List<Pair<String, String>>, now: Date = Date()): List<BatchItem> {
        val used = HashMap<String, Int>()
        return songs.take(MAX_SONGS).map { (source, music) ->
            val base = EternoTikTokExport.autoFileName(templateLabel, music, now) + "_TikTok"
            val n = (used[base] ?: 0) + 1
            used[base] = n
            BatchItem(source, music, if (n == 1) base else "${base}_$n")
        }
    }

    /** The shared look, adapted to one song: its own title card, no clock. */
    fun settingsFor(base: VisualizerSettings, musicName: String): VisualizerSettings {
        val title = musicName.substringBeforeLast('.')
            .replace(Regex("\\s*[\\(\\[]\\d+[\\)\\]]"), "").trim().take(40)
        // The Cover Stage draws its own song name from the same fields.
        val perTrack = base.songCardEnabled ||
            (base.isCoverStage && (base.cover.songTextEnabled || base.cover.openEnabled))
        // A mix's track list belongs to the mix, not to each single song (1.31.0).
        return base.copy(showTimecode = false, cover = base.cover.copy(trackEnabled = false),
            songTitle = if (perTrack) title else base.songTitle,
            songArtist = if (perTrack) "" else base.songArtist)
    }

    /** Overall 0..100 across the queue. */
    fun overall(index: Int, count: Int, itemPercent: Int): Int {
        if (count <= 0) return 0
        return ((index * 100 + itemPercent.coerceIn(0, 100)) / count).coerceIn(0, 100)
    }

    fun summary(saved: Int, total: Int): String = when {
        total == 0 -> "Nenhuma música na fila"
        saved == total -> if (total == 1) "1 vídeo salvo" else "$total vídeos salvos"
        saved == 0 -> "Nenhum vídeo foi salvo"
        else -> "$saved de $total vídeos salvos"
    }
}
