package com.eterno.visualizer

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Last-crash report so a crash on the founder's phone can be read without adb:
 * an uncaught Java/Kotlin exception (UI or GL thread) is written to a small file
 * and shown on the next launch with a "Copiar" button. Native crashes (SIGSEGV
 * inside the GPU driver) do not reach this handler.
 */
internal object CrashLog {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_CHARS = 16_000

    fun format(versionName: String, device: String, sdk: Int, threadName: String, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            append("Eterno Studio ").append(versionName).append('\n')
            append("Aparelho: ").append(device).append(" · Android API ").append(sdk).append('\n')
            append("Thread: ").append(threadName).append("\n\n")
            append(trace)
        }.take(MAX_CHARS)
    }

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val version = runCatching {
                    app.packageManager.getPackageInfo(app.packageName, 0).versionName
                }.getOrNull() ?: "?"
                File(app.filesDir, FILE_NAME).writeText(format(version,
                    "${Build.MANUFACTURER} ${Build.MODEL}", Build.VERSION.SDK_INT, thread.name, error))
            }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Blocking (call on IO). */
    fun read(context: Context): String? =
        File(context.filesDir, FILE_NAME).takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }

    /** Blocking (call on IO). */
    fun clear(context: Context) { File(context.filesDir, FILE_NAME).delete() }
}
