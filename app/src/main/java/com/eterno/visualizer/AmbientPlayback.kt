package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

/**
 * Preview playback of an Ambient playlist: every track clipped to its trim,
 * played back to back, with a global position matching the exported video
 * (gaps between songs are applied only in the export).
 */
internal class AmbientPlayback(context: Context) {
    val player: ExoPlayer = ExoPlayer.Builder(context).build()
    private var tracks: List<AmbientTrack> = emptyList()
    private var offsetsUs = LongArray(0)
    private var key = ""

    init {
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { applyVolume() }
        })
    }

    /** Rebuilds the queue only when files or trims change (titles do not interrupt playback). */
    fun setPlaylist(list: List<AmbientTrack>) {
        val newKey = list.joinToString("|") { "${it.uri}#${it.startUs}-${it.endUs}" }
        tracks = list
        offsetsUs = LongArray(list.size).also { var t = 0L; for (i in list.indices) { it[i] = t; t += list[i].durationUs } }
        if (newKey == key) { applyVolume(); return }
        key = newKey
        val wasPlaying = player.isPlaying
        player.stop(); player.clearMediaItems()
        if (list.isEmpty()) return
        player.setMediaItems(list.map { t ->
            val clip = MediaItem.ClippingConfiguration.Builder().setStartPositionMs(t.startUs / 1000)
                .apply { if (t.endUs > 0) setEndPositionMs(t.endUs / 1000) }.build()
            MediaItem.Builder().setUri(Uri.parse(t.uri)).setClippingConfiguration(clip).build()
        })
        player.prepare()
        if (wasPlaying) player.play()
        applyVolume()
    }

    private fun applyVolume() {
        val i = player.currentMediaItemIndex
        player.volume = tracks.getOrNull(i)?.volume?.coerceIn(0f, 1f) ?: 1f
    }

    val playing: Boolean get() = player.isPlaying
    fun toggle() { if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_ENDED) seekGlobal(0); player.play() } }
    fun pause() = player.pause()

    /** Position in the exported video's timeline (µs). */
    fun globalPositionUs(): Long {
        val i = player.currentMediaItemIndex
        if (i !in offsetsUs.indices) return 0L
        return offsetsUs[i] + player.currentPosition.coerceAtLeast(0L) * 1000L
    }

    fun totalUs(): Long = tracks.sumOf { it.durationUs }

    fun seekGlobal(us: Long) {
        if (tracks.isEmpty()) return
        var i = offsetsUs.indexOfLast { it <= us }.coerceAtLeast(0)
        if (i > tracks.lastIndex) i = tracks.lastIndex
        player.seekTo(i, ((us - offsetsUs[i]) / 1000L).coerceAtLeast(0L))
    }

    /** Plays one song from its start. */
    fun playTrack(index: Int) { if (index in tracks.indices) { player.seekTo(index, 0L); player.play() } }

    fun release() = player.release()
}
