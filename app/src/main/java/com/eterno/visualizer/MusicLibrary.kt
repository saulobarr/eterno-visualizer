package com.eterno.visualizer

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.text.Normalizer
import java.util.Locale

/** A song indexed by Android's MediaStore (read only; never an absolute path). */
internal data class LocalTrack(
    val id: Long,
    /** content:// URI as text (kept as a string so the logic is plain-JVM testable). */
    val uriString: String,
    val title: String,
    val artist: String,
    val album: String,
    val folder: String,
    val durationMs: Long,
    val dateAddedSec: Long,
    val fileName: String,
) {
    val uri: Uri get() = Uri.parse(uriString)
}

/** Redesign "Músicas": the phone's audio library, without importing songs one by one. */
internal object MusicLibrary {
    val permission: String =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    /** Off the UI thread. Songs (or long audio files) only; voice notes and ringtones are skipped. */
    fun query(context: Context): List<LocalTrack> {
        val collection = if (Build.VERSION.SDK_INT >= 29)
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val folderCol = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH
            else @Suppress("DEPRECATION") MediaStore.Audio.Media.DATA
        val projection = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DISPLAY_NAME, folderCol)
        val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.DURATION} >= 30000)" +
            " AND ${MediaStore.Audio.Media.DURATION} >= 10000"
        val out = ArrayList<LocalTrack>()
        context.contentResolver.query(collection, projection, selection, null,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val iDate = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val iFolder = c.getColumnIndexOrThrow(folderCol)
            while (c.moveToNext() && out.size < 5000) {
                val id = c.getLong(iId)
                val name = c.getString(iName) ?: ""
                out.add(LocalTrack(
                    id = id,
                    uriString = ContentUris.withAppendedId(collection, id).toString(),
                    title = MusicLibraryLogic.cleanTitle(c.getString(iTitle), name),
                    artist = MusicLibraryLogic.cleanTag(c.getString(iArtist)) ?: "Artista desconhecido",
                    album = MusicLibraryLogic.cleanTag(c.getString(iAlbum)) ?: "Sem álbum",
                    folder = MusicLibraryLogic.folderName(c.getString(iFolder)),
                    durationMs = c.getLong(iDur),
                    dateAddedSec = c.getLong(iDate),
                    fileName = name))
            }
        }
        return out
    }
}

internal object MusicLibraryLogic {
    enum class View(val label: String) { ALL("Todas"), RECENT("Recentes"), ARTISTS("Artistas"), ALBUMS("Álbuns"), FOLDERS("Pastas") }
    enum class Sort(val label: String) { RECENT("Recentes"), NAME("Nome"), DURATION("Duração") }

    /** MediaStore reports missing tags as "<unknown>". */
    fun cleanTag(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }

    fun cleanTitle(title: String?, fileName: String): String =
        cleanTag(title) ?: fileName.substringBeforeLast('.').ifBlank { "Faixa sem nome" }

    fun folderName(raw: String?): String {
        val path = raw?.trimEnd('/') ?: return "Outras"
        // RELATIVE_PATH is "Music/Phonk/"; DATA is the file path: take its parent folder.
        val parts = path.split('/').filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "Outras"
            raw.endsWith("/") -> parts.last()
            parts.size >= 2 -> parts[parts.size - 2]
            else -> parts.last()
        }
    }

    /** Accent- and case-insensitive, so "insomnia" finds "Insómnia (Slowed)". */
    fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").replace('_', ' ')

    fun search(tracks: List<LocalTrack>, query: String): List<LocalTrack> {
        val words = normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return tracks
        return tracks.filter { t ->
            val hay = normalize(t.title + " " + t.artist + " " + t.album + " " + t.fileName)
            words.all { hay.contains(it) }
        }
    }

    fun sort(tracks: List<LocalTrack>, sort: Sort): List<LocalTrack> = when (sort) {
        Sort.RECENT -> tracks.sortedByDescending { it.dateAddedSec }
        Sort.NAME -> tracks.sortedBy { normalize(it.title) }
        Sort.DURATION -> tracks.sortedByDescending { it.durationMs }
    }

    /** Groups for Artistas / Álbuns / Pastas: name -> songs, largest first then by name. */
    fun groups(tracks: List<LocalTrack>, view: View): List<Pair<String, List<LocalTrack>>> {
        val key: (LocalTrack) -> String = when (view) {
            View.ARTISTS -> { t -> t.artist }
            View.ALBUMS -> { t -> t.album }
            View.FOLDERS -> { t -> t.folder }
            else -> return emptyList()
        }
        return tracks.groupBy(key).toList()
            .sortedWith(compareBy({ -it.second.size }, { normalize(it.first) }))
    }

    /** Recently added: the newest 60 songs. */
    fun recent(tracks: List<LocalTrack>): List<LocalTrack> = tracks.sortedByDescending { it.dateAddedSec }.take(60)

    fun clock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return "%d:%02d".format(s / 60, s % 60)
    }
}
