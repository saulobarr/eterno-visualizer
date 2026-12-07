package com.eterno.visualizer

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log

/**
 * Fase 0.4: in Avee, an Image whose customImage is empty shows the album art of
 * the song that is playing. We keep the embedded cover of the current music here
 * (preview and export use the same song) for the .viz image pass.
 */
internal object AlbumArtStore {
    /** Picture and version are published together, so a reader never pairs new and old. */
    class Snapshot(val picture: ByteArray?, val version: Int)
    @Volatile var current: Snapshot = Snapshot(null, 0)
        private set
    val picture: ByteArray? get() = current.picture
    /** Bumped on every change so the GL side re-uploads its texture. */
    val version: Int get() = current.version
    @Volatile private var sourceKey: String = ""

    /** Blocking (call off the main thread). Clears the art when the song has none. */
    fun loadFrom(context: Context, uri: Uri?) {
        val key = uri?.toString().orEmpty()
        if (key == sourceKey) return
        val bytes = if (uri == null) null else runCatching {
            MediaMetadataRetriever().run {
                try { setDataSource(context, uri); embeddedPicture } finally { release() }
            }
        }.onFailure { Log.w("EternoAlbumArt", "capa indisponível", it) }.getOrNull()
        current = Snapshot(bytes, current.version + 1)
        sourceKey = key
    }
}
