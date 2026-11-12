package com.eterno.visualizer.render

/**
 * Explicit mobile memory guard for the legacy CPU-generated triangle path.
 *
 * The historical fixed 100,000-float buffer silently truncated rich compositions.
 * Expand geometrically, with a documented upper bound of 6 MiB of vertex floats
 * (additional off-heap staging and GL upload buffers are allocated separately).
 *
 * Rendering code must surface any vertices refused above [MAX_FLOATS] in debug UI.
 * Instanced geometry is a separate upgrade, not a requirement for basic correctness.
 */
internal object GeometryBufferPlanner {
    const val INITIAL_FLOATS = 100_000
    const val MAX_FLOATS = 1_572_864 // 6 MiB; 6 floats per vertex

    fun grow(current: Int, required: Int): Int {
        require(current >= 0 && required >= 0)
        if (required <= current) return current
        if (required > MAX_FLOATS) return MAX_FLOATS
        var capacity = current.coerceAtLeast(6)
        while (capacity < required) capacity = (capacity.toLong() * 2)
            .coerceAtMost(MAX_FLOATS.toLong()).toInt()
        return capacity
    }
}
