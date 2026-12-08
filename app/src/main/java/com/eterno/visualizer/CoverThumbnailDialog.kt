package com.eterno.visualizer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/** Block 8: the finished thumbnail, with a share button. */
@Composable
internal fun ThumbnailResultDialog(uri: android.net.Uri, onClose: () -> Unit) {
    val context = LocalContext.current
    val image = remember(uri) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull()?.asImageBitmap()
    }
    AlertDialog(onDismissRequest = onClose, containerColor = EternoColors.Surface,
        title = { Text("Thumbnail pronta", color = EternoColors.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (image != null) Image(image, contentDescription = "Thumbnail gerada",
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                Text("1280×720 JPEG, até 2 MB: pronto para enviar no YouTube.", color = EternoColors.Muted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(android.content.Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri("", uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                    context.startActivity(android.content.Intent.createChooser(send, "Compartilhar thumbnail")
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }) { Text("Compartilhar") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Fechar") } })
}
