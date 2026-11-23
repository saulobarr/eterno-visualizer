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

    /** Pure: the report written when the main thread stops answering. */
    fun formatFreeze(versionName: String, device: String, sdk: Int, blockedMs: Long,
                     stacks: Map<String, Array<StackTraceElement>>): String = buildString {
        append("Eterno Studio ").append(versionName).append('\n')
        append("Aparelho: ").append(device).append(" · Android API ").append(sdk).append('\n')
        append("Travamento: a tela ficou ").append(blockedMs).append(" ms sem responder\n\n")
        // Main first, then GL and the rest: the GL thread is the usual partner of a freeze.
        val ordered = stacks.entries.sortedBy { (name, _) ->
            when { name == "main" -> 0; name.startsWith("GLThread") -> 1; else -> 2 } }
        for ((name, frames) in ordered) {
            if (frames.isEmpty()) continue
            append("Thread: ").append(name).append('\n')
            for (frame in frames.take(40)) append("\tat ").append(frame).append('\n')
            append('\n')
        }
    }.take(MAX_CHARS)

    /**
     * ANR watchdog: posts a tick to the main thread every second; if a tick waits
     * more than [thresholdMs] the stacks of every thread are written once as the
     * "last crash", so the founder can copy it on the next launch (no adb).
     */
    fun installFreezeWatch(context: Context, thresholdMs: Long = 4000L) {
        val app = context.applicationContext
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Thread({
            var reported = false
            while (true) {
                val answered = java.util.concurrent.atomic.AtomicBoolean(false)
                val posted = android.os.SystemClock.uptimeMillis()
                main.post { answered.set(true) }
                try { Thread.sleep(thresholdMs) } catch (_: InterruptedException) { return@Thread }
                if (answered.get()) { reported = false; continue }
                if (reported) continue
                reported = true
                runCatching {
                    val version = runCatching {
                        app.packageManager.getPackageInfo(app.packageName, 0).versionName
                    }.getOrNull() ?: "?"
                    val stacks = Thread.getAllStackTraces().mapKeys { it.key.name }
                    File(app.filesDir, FILE_NAME).writeText(formatFreeze(version,
                        "${Build.MANUFACTURER} ${Build.MODEL}", Build.VERSION.SDK_INT,
                        android.os.SystemClock.uptimeMillis() - posted, stacks))
                }
            }
        }, "EternoFreezeWatch").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
    }

    /** Blocking (call on IO). */
    fun read(context: Context): String? =
        File(context.filesDir, FILE_NAME).takeIf { it.isFile }?.readText()?.takeIf { it.isNotBlank() }

    /** Blocking (call on IO). */
    fun clear(context: Context) { File(context.filesDir, FILE_NAME).delete() }
}
