package com.eterno.visualizer

import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test fun reportHasContextAndCause() {
        val error = IllegalStateException("outer", IllegalArgumentException("root cause"))
        val report = CrashLog.format("0.9.28.0", "Xiaomi Redmi", 34, "GLThread 12", error)
        assertTrue(report.startsWith("Eterno Studio 0.9.28.0\n"))
        assertTrue(report.contains("Aparelho: Xiaomi Redmi · Android API 34"))
        assertTrue(report.contains("Thread: GLThread 12"))
        assertTrue(report.contains("IllegalStateException: outer"))
        assertTrue(report.contains("Caused by: java.lang.IllegalArgumentException: root cause"))
    }

    @Test fun reportIsBounded() {
        var error: Throwable = RuntimeException("leaf")
        repeat(400) { error = RuntimeException("level $it", error) }
        assertTrue(CrashLog.format("v", "d", 1, "t", error).length <= 16_000)
    }

    @Test fun freezeReportListsMainThenGlThread() {
        val frame = StackTraceElement("com.eterno.X", "draw", "X.kt", 10)
        val report = CrashLog.formatFreeze("1.0", "Xiaomi", 36, 5200L,
            linkedMapOf("worker" to arrayOf(frame), "GLThread 7" to arrayOf(frame), "main" to arrayOf(frame)))
        assertTrue(report.contains("5200 ms sem responder"))
        val main = report.indexOf("Thread: main"); val gl = report.indexOf("Thread: GLThread 7")
        val worker = report.indexOf("Thread: worker")
        assertTrue(main in 0 until gl && gl < worker)
        assertTrue(report.contains("at com.eterno.X.draw(X.kt:10)"))
    }
}
