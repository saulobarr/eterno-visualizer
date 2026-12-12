package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class GlUniformCacheTest {
    private val calls = ArrayList<String>()
    private val cache = GlUniformCache { p, n -> calls.add("$p:$n"); p * 10 + n.length }

    @Test
    fun looksEachNameUpOncePerProgram() {
        repeat(5) {
            assertEquals(14, cache.loc(1, "uRes"))
            assertEquals(25, cache.loc(2, "uTime"))
        }
        assertEquals(listOf("1:uRes", "2:uTime"), calls)
    }

    @Test
    fun missingUniformIsCachedToo() {
        val missing = GlUniformCache { _, _ -> calls.add("x"); -1 }
        repeat(3) { assertEquals(-1, missing.loc(3, "uGone")) }
        assertEquals(1, calls.size)
    }

    @Test
    fun clearAndForgetLookUpAgain() {
        cache.loc(1, "uRes"); cache.loc(2, "uRes")
        cache.forget(1)
        cache.loc(1, "uRes"); cache.loc(2, "uRes")
        assertEquals(3, calls.size)
        cache.clear()
        cache.loc(2, "uRes")
        assertEquals(4, calls.size)
    }

    @Test
    fun invalidProgramNeverReachesTheDriver() {
        assertEquals(-1, cache.loc(0, "uRes"))
        assertEquals(-1, cache.loc(-1, "uRes"))
        assertEquals(0, calls.size)
    }
}
