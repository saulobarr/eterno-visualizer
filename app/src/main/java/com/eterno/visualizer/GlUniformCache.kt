package com.eterno.visualizer

import android.opengl.GLES30

/**
 * Uniform locations by program and name, looked up once per GL context instead of
 * every frame (the editor asked the driver ~500 times per frame by name). GL thread
 * only. Call [clear] when the context is recreated, and [forget] before a program
 * id is deleted, because the driver may hand the same id to a new program.
 */
internal class GlUniformCache(
    private val lookup: (Int, String) -> Int = { p, n -> GLES30.glGetUniformLocation(p, n) },
) {
    private val programs = HashMap<Int, HashMap<String, Int>>()

    fun loc(program: Int, name: String): Int {
        if (program <= 0) return -1
        val names = programs.getOrPut(program) { HashMap() }
        return names[name] ?: lookup(program, name).also { names[name] = it }
    }

    fun forget(program: Int) { programs.remove(program) }

    fun clear() = programs.clear()
}
