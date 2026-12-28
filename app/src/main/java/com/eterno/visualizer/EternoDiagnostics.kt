package com.eterno.visualizer

import android.content.Context
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 1.61.0: on-device diagnostic log for studio-entry failures.
 *
 * The founder's phone closed the app with no visible error when opening the
 * visualizer or the lyrics studio, and nothing was left behind to read. Every
 * guarded failure now appends one entry here (stage, scene, driver info log
 * and stack trace) so the next test build explains itself. The file lives in
 * the app's external files folder, which the founder can open with a file
 * manager and send by hand: nothing leaves the phone on its own and no new
 * permission is requested.
 */
internal object EternoDiagnostics {
    const val FILE_NAME = "diagnostico-eterno.txt"
    private const val MAX_BYTES = 256_000L
    private var crashRecorderInstalled = false

    /** Where the founder finds the file: Android/data/<package>/files/. */
    fun file(context: Context): File {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        return File(dir, FILE_NAME)
    }

    fun formatEntry(
        timestamp: String,
        stage: String,
        scene: String,
        detail: String,
        errorText: String
    ): String = buildString {
        append("==== ").append(timestamp).append(" ====\n")
        append("Etapa: ").append(stage).append('\n')
        append("Cena: ").append(scene).append('\n')
        if (detail.isNotBlank()) append("Detalhe: ").append(detail).append('\n')
        if (errorText.isNotBlank()) append(errorText).append('\n')
        append('\n')
    }

    /** Appends one entry; never throws, whatever the storage does. */
    fun record(
        context: Context?,
        stage: String,
        scene: String,
        error: Throwable? = null,
        detail: String = ""
    ) {
        runCatching { Log.e("EternoDiag", "Falha em $stage (cena $scene) $detail", error) }
        val ctx = context ?: return
        runCatching {
            val target = file(ctx)
            target.parentFile?.mkdirs()
            // Keep the log bounded: a fresh file once it grows past the cap.
            if (target.length() > MAX_BYTES) target.writeText("")
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val trace = error?.let {
                val writer = StringWriter()
                it.printStackTrace(PrintWriter(writer))
                writer.toString().trimEnd()
            } ?: ""
            target.appendText(formatEntry(stamp, stage, scene, detail, trace))
        }
    }

    /**
     * Last resort for failures outside the renderer guards (for example a
     * composition exception when a studio opens, which Compose runs outside
     * the caller's stack and cannot be caught around the editor call): the
     * entry is written first, then the previous handler decides as before.
     */
    fun installCrashRecorder(context: Context) {
        if (crashRecorderInstalled) return
        crashRecorderInstalled = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            record(app, "crash:${thread.name}", "-", error)
            if (previous != null) previous.uncaughtException(thread, error)
            else android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
}
