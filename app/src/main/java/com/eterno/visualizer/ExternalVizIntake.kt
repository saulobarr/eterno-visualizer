package com.eterno.visualizer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Receiving a .viz from outside the app ("Abrir com", "Compartilhar", a browser
 * download). The manifest filters are deliberately wide (file managers label an
 * unknown extension as application/octet-stream and content URIs rarely carry
 * the file name), so every candidate is checked by content here, never by the
 * extension alone: a ZIP whose local header is "PK\u0003\u0004". The full
 * scene.json validation stays in [AveeFullVizArchive.import].
 */
internal object ExternalVizIntake {
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_SEND = "android.intent.action.SEND"

    /** Pure routing: which URI (if any) an incoming intent hands us. */
    fun candidate(action: String?, data: String?, stream: String?): String? = when (action) {
        ACTION_VIEW -> data?.takeIf(::isReadableScheme)
        ACTION_SEND -> stream?.takeIf(::isReadableScheme)
        else -> null
    }

    /** Only provider URIs: file:// is blocked across apps since Android 7 and
     *  the archive importer reads through the content resolver. */
    private fun isReadableScheme(uri: String): Boolean = uri.startsWith("content://")

    /** ZIP local file header, the container every .viz uses. */
    fun looksLikeZip(header: ByteArray, length: Int = header.size): Boolean =
        length >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() && header[3] == 0x04.toByte()

    /** Project name from the shared file name: "meu tema.viz" -> "meu tema". */
    fun projectNameFor(displayName: String?): String {
        val base = displayName?.substringAfterLast('/')?.trim().orEmpty()
            .removeSuffix(".viz").removeSuffix(".VIZ").trim()
        return (if (base.isEmpty()) "Tema .viz" else base).take(40)
    }

    fun fromIntent(intent: Intent?): Uri? {
        intent ?: return null
        val stream: Uri? = if (intent.action == ACTION_SEND) {
            if (Build.VERSION.SDK_INT >= 33)
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
        } else null
        return candidate(intent.action, intent.dataString, stream?.toString())?.let(Uri::parse)
    }

    /** Blocking (call on IO): reads only the first 4 bytes. */
    fun isZip(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val header = ByteArray(4)
            var read = 0
            while (read < 4) {
                val n = input.read(header, read, 4 - read)
                if (n < 0) break
                read += n
            }
            looksLikeZip(header, read)
        } ?: false
    }.getOrDefault(false)

    /** Blocking (call on IO). */
    fun displayName(context: Context, uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
            null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment
}

/** One-slot inbox between MainActivity (onCreate/onNewIntent) and Compose. */
internal object ExternalVizInbox {
    private val pending = MutableStateFlow<Uri?>(null)
    val uri: StateFlow<Uri?> = pending.asStateFlow()
    fun post(uri: Uri) { pending.value = uri }
    fun consume() { pending.value = null }

    /** Second slot: a validated .viz waiting for the editor of its new project. */
    private val editorPending = MutableStateFlow<Uri?>(null)
    val editorUri: StateFlow<Uri?> = editorPending.asStateFlow()
    fun postToEditor(uri: Uri) { editorPending.value = uri }
    fun consumeEditor() { editorPending.value = null }
}
