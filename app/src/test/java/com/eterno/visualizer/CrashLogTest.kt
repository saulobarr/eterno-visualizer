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
}
