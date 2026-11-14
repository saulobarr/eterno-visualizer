package com.eterno.visualizer

/**
 * Undo/redo for the Personalizar panel. A slider drag sends dozens of updates;
 * changes closer together than [coalesceMs] become one step.
 */
internal class SettingsHistory<T>(
    private val limit: Int = 60,
    private val coalesceMs: Long = 700L
) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()
    private var lastRecordMs = Long.MIN_VALUE / 2

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** Call with the state *before* a change. */
    fun record(before: T, nowMs: Long) {
        if (nowMs - lastRecordMs >= coalesceMs || past.isEmpty()) {
            if (past.lastOrNull() != before) past.addLast(before)
            while (past.size > limit) past.removeFirst()
        }
        lastRecordMs = nowMs
        future.clear()
    }

    /** Always a separate step (e.g. applying a saved style). */
    fun checkpoint(before: T) {
        if (past.lastOrNull() != before) past.addLast(before)
        while (past.size > limit) past.removeFirst()
        lastRecordMs = Long.MIN_VALUE / 2
        future.clear()
    }

    fun undo(current: T): T? {
        val previous = past.removeLastOrNull() ?: return null
        future.addLast(current)
        lastRecordMs = Long.MIN_VALUE / 2
        return previous
    }

    fun redo(current: T): T? {
        val next = future.removeLastOrNull() ?: return null
        past.addLast(current)
        lastRecordMs = Long.MIN_VALUE / 2
        return next
    }
}
