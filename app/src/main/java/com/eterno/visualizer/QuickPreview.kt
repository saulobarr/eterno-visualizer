package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.eterno.visualizer.ui.theme.EternoColors
import java.io.File

/**
 * E2.2 — a 5 s low-resolution render made by the real export engine, saved in the
 * app cache (no file picker) and played on the export screen. Same motor and same
 * kicks as the final MP4, only smaller and lighter, so it is ready in seconds.
 */
internal object QuickPreview {
    const val CLIP_MS = 5_000L
    const val MBPS = 4

    /** Lightest size of the same shape as [size]. */
    fun sizeFor(size: ExportSize): ExportSize =
        ExportSize.values().filter { it.layout == size.layout }.minByOrNull { it.width * it.height } ?: size

    fun options(full: EternoExportOptions, startMs: Long, durationMs: Long): EternoExportOptions {
        val start = startMs.coerceIn(0L, (durationMs - 1_000L).coerceAtLeast(0L))
        return EternoExportOptions(size = sizeFor(full.size), fps = 30, bitrateMbps = MBPS,
            exportAudio = true, audioBitrateKbps = 128, startMs = start,
            endMs = minOf(start + CLIP_MS, durationMs), fileName = "quick_preview.mp4",
            codec = ExportCodec.AVC, hideTimecode = full.hideTimecode)
    }

    suspend fun render(context: Context, music: Uri, settings: VisualizerSettings, bridge: BeatSyncBridge,
                       options: EternoExportOptions, onProgress: (Int) -> Unit): Uri {
        val file = File(context.cacheDir, "quick_preview.mp4")
        file.delete(); file.createNewFile()
        val uri = Uri.fromFile(file)
        val look = if (options.hideTimecode) settings.copy(showTimecode = false) else settings
        EternoExportEngine.export(context, music, uri, look, bridge, options, onProgress)
        return uri
    }
}

@Composable
internal fun QuickPreviewDialog(uri: Uri, onClose: () -> Unit) {
    AlertDialog(onDismissRequest = onClose,
        containerColor = EternoColors.Surface,
        title = { Text("Prévia de 5 s", color = EternoColors.Text) },
        text = {
            Column {
                AndroidView(factory = { ctx ->
                    VideoView(ctx).apply {
                        setOnPreparedListener { it.isLooping = true; start() }
                        setVideoURI(uri)
                    }
                }, modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp).aspectRatio(9f / 16f, matchHeightConstraintsFirst = true))
                Spacer(Modifier.height(8.dp))
                Text("Baixa resolução só para conferir o movimento e os kicks. O vídeo final sai na qualidade escolhida.",
                    color = EternoColors.Muted, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Fechar") } })
}
