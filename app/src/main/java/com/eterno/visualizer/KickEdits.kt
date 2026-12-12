package com.eterno.visualizer

import kotlin.math.abs

/**
 * B2.1 — the creator's hand edits on top of the detected kicks. Saved in the project
 * and applied over the analysis everywhere the kicks are read (preview, export), so
 * the MP4 reacts to exactly the hits shown in the editor.
 *
 * [removedUs] hides detected kicks (within [MATCH_US]); [addedUs] adds new ones at
 * [ADDED_STRENGTH]. Moving a detected kick = remove it + add it at the new time.
 */
internal data class KickEdits(
    val addedUs: List<Long> = emptyList(),
    val removedUs: List<Long> = emptyList(),
) {
    val isEmpty get() = addedUs.isEmpty() && removedUs.isEmpty()
    val count get() = addedUs.size + removedUs.size

    /** Kicks after the edits, sorted by time, strengths kept for detected ones. */
    fun apply(timesUs: LongArray, strengths: FloatArray): Pair<LongArray, FloatArray> {
        if (isEmpty) return timesUs to strengths
        val t = ArrayList<Long>(timesUs.size + addedUs.size)
        val s = ArrayList<Float>(timesUs.size + addedUs.size)
        for (i in timesUs.indices) {
            if (removedUs.any { abs(it - timesUs[i]) <= MATCH_US }) continue
            t.add(timesUs[i]); s.add(strengths.getOrElse(i) { 0f })
        }
        for (a in addedUs) { t.add(a); s.add(ADDED_STRENGTH) }
        val order = t.indices.sortedBy { t[it] }
        return LongArray(order.size) { t[order[it]] } to FloatArray(order.size) { s[order[it]] }
    }

    /** Adds a kick at [us] (or brings back a removed detected kick there). */
    fun add(us: Long): KickEdits {
        val restored = removedUs.filterNot { abs(it - us) <= MATCH_US }
        return if (restored.size != removedUs.size) copy(removedUs = restored)
        else copy(addedUs = (addedUs + us.coerceAtLeast(0L)).sorted())
    }

    /** Deletes the kick at [us]: an added one disappears, a detected one is hidden. */
    fun remove(us: Long): KickEdits {
        val kept = addedUs.filterNot { abs(it - us) <= MATCH_US }
        return if (kept.size != addedUs.size) copy(addedUs = kept)
        else copy(removedUs = (removedUs + us).sorted())
    }

    fun move(fromUs: Long, toUs: Long): KickEdits =
        if (abs(fromUs - toUs) <= MATCH_US / 4) this else remove(fromUs).add(toUs)

    fun isAdded(us: Long) = addedUs.any { abs(it - us) <= MATCH_US }

    fun encode(): String = if (isEmpty) "" else
        "a:" + addedUs.joinToString(",") + ";r:" + removedUs.joinToString(",")

    companion object {
        const val MATCH_US = 40_000L
        const val ADDED_STRENGTH = .90f
        const val MAX = 4000
        val NONE = KickEdits()

        fun decode(raw: String?): KickEdits {
            if (raw.isNullOrBlank()) return NONE
            var a = emptyList<Long>(); var r = emptyList<Long>()
            raw.split(';').forEach { part ->
                val list = part.substringAfter(':', "").split(',')
                    .mapNotNull { it.trim().toLongOrNull() }.filter { it >= 0L }.take(MAX).sorted()
                when (part.substringBefore(':').trim()) { "a" -> a = list; "r" -> r = list }
            }
            return KickEdits(a, r)
        }
    }
}

/**
 * The kicks as they play. Without the 1.46.0 grid lock: the hand edits. With it: the
 * removals first (on the detected kicks, so a kick the creator deleted never takes a
 * neighbour with it after a snap), then the lock over the kept and added kicks (a placed
 * kick near the grid lands on the same point as a locked one, never 8 ms beside it; one
 * placed off the grid stays).
 */
internal fun BeatSyncTimeline.withKickEdits(edits: KickEdits, gridLock: Boolean = false): BeatSyncTimeline {
    if (edits.isEmpty && !gridLock) return this
    // KickEdits.apply removes from the detected kicks before it adds the placed ones.
    val (et, es) = edits.apply(kickTimesUs, kickStrengths)
    val (t, s) = if (gridLock) BeatGridLock.apply(et, es, rhythm.beatGridUs, durationUs) else et to es
    return copy(kickTimesUs = t, kickStrengths = s)
}
