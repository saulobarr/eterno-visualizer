package com.eterno.visualizer

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * L2.1 — the Lyrics timeline as blocks: every timed line is a block you drag, trim,
 * split, duplicate or nudge in milliseconds, with snapping to the beat grid. Pure
 * functions over the line list (no Android), so every edit is unit-tested and the
 * renderer keeps reading the same [LyricLine] data. Vocal timing stays independent
 * of the kicks: snapping only helps while editing, nothing re-snaps later.
 *
 * Line indices never change on a move or trim (the phrase editor and Tap-Sync keep
 * pointing at the same lines); only split, duplicate and delete insert or remove.
 */
internal object LyricsTimeline {
    const val MIN_BLOCK_MS = 150L

    /** What a drag snaps to. BAR = every 4 beats of the tracked grid (estimated, no downbeat detection yet). */
    enum class Snap(val label: String) {
        OFF("Livre"), BEAT("Batida"), HALF("½ batida"), BAR("Compasso");
    }

    /** Visible window of the song in ms. */
    data class View(val startMs: Long, val endMs: Long) {
        val spanMs: Long get() = endMs - startMs
        fun xOf(timeMs: Long, widthPx: Float): Float = ((timeMs - startMs).toFloat() / spanMs) * widthPx
        fun timeAt(x: Float, widthPx: Float): Long = startMs + (x / widthPx * spanMs).toLong()
    }

    const val MIN_SPAN_MS = 2_000L
    const val DEFAULT_SPAN_MS = 12_000L

    fun initialView(timeMs: Long, songMs: Long): View {
        val span = if (songMs > 0) min(DEFAULT_SPAN_MS, songMs) else DEFAULT_SPAN_MS
        return clampView(View(timeMs - span / 3, timeMs - span / 3 + span), songMs)
    }

    /** Keeps the window inside the song and its span between [MIN_SPAN_MS] and the song length. */
    fun clampView(v: View, songMs: Long): View {
        val maxSpan = if (songMs > 0) max(songMs, MIN_SPAN_MS) else max(v.spanMs, MIN_SPAN_MS)
        val span = v.spanMs.coerceIn(MIN_SPAN_MS, maxSpan)
        var start = v.startMs
        if (songMs > 0) start = start.coerceIn(0L, max(0L, songMs - span)) else start = max(0L, start)
        return View(start, start + span)
    }

    /** Pinch: scale the span around [focusMs] (factor > 1 zooms in). */
    fun zoom(v: View, focusMs: Long, factor: Float, songMs: Long): View {
        if (factor <= 0f) return v
        val newSpan = (v.spanMs / factor).toLong()
        val rel = (focusMs - v.startMs).toDouble() / v.spanMs
        val start = focusMs - (rel * newSpan).toLong()
        return clampView(View(start, start + newSpan), songMs)
    }

    /** Opening a phrase: zoom so it fills ~80% of the width (words get room to read and drag). */
    fun fit(line: LyricLine, songMs: Long): View {
        if (!line.timed) return clampView(View(0, DEFAULT_SPAN_MS), songMs)
        val len = line.endMs - line.startMs
        val span = max(MIN_SPAN_MS, (len * 1.25f).toLong())
        val start = line.startMs - (span - len) / 2
        return clampView(View(start, start + span), songMs)
    }

    fun pan(v: View, deltaMs: Long, songMs: Long): View = clampView(View(v.startMs + deltaMs, v.endMs + deltaMs), songMs)

    /** Scroll so [timeMs] stays visible, with a margin, while playing. */
    fun follow(v: View, timeMs: Long, songMs: Long): View {
        val margin = v.spanMs / 6
        return when {
            timeMs < v.startMs + margin / 2 || timeMs > v.endMs - margin -> clampView(View(timeMs - margin, timeMs - margin + v.spanMs), songMs)
            else -> v
        }
    }

    /** Snap targets near [timeMs] for [snap]; empty when OFF or no grid. */
    fun candidates(timeMs: Long, gridUs: LongArray, snap: Snap): LongArray {
        if (snap == Snap.OFF || gridUs.size < 2) return LongArray(0)
        val t = timeMs * 1000L
        var lo = 0; var hi = gridUs.size - 1
        while (lo < hi) { val mid = (lo + hi + 1) / 2; if (gridUs[mid] <= t) lo = mid else hi = mid - 1 }
        val out = ArrayList<Long>(6)
        when (snap) {
            Snap.BEAT, Snap.HALF -> {
                for (k in max(0, lo - 1)..min(gridUs.lastIndex, lo + 2)) out.add(gridUs[k] / 1000L)
                if (snap == Snap.HALF) for (k in max(0, lo - 1) until min(gridUs.lastIndex, lo + 2)) out.add((gridUs[k] + gridUs[k + 1]) / 2000L)
            }
            Snap.BAR -> {
                val bar = lo - lo % 4
                for (b in listOf(bar - 4, bar, bar + 4)) if (b in gridUs.indices) out.add(gridUs[b] / 1000L)
            }
            Snap.OFF -> Unit
        }
        return out.toLongArray()
    }

    /** Nearest snap target within [toleranceMs], else [timeMs] unchanged. */
    fun snap(timeMs: Long, gridUs: LongArray, snap: Snap, toleranceMs: Long): Long {
        val best = candidates(timeMs, gridUs, snap).minByOrNull { abs(it - timeMs) } ?: return timeMs
        return if (abs(best - timeMs) <= toleranceMs) best else timeMs
    }

    /** Offset to the nearest target within [toleranceMs] (0 when already on one), or null. */
    private fun snapOffset(timeMs: Long, gridUs: LongArray, snap: Snap, toleranceMs: Long): Long? {
        val best = candidates(timeMs, gridUs, snap).minByOrNull { abs(it - timeMs) } ?: return null
        return (best - timeMs).takeIf { abs(it) <= toleranceMs }
    }

    private fun shifted(l: LyricLine, delta: Long) =
        l.copy(startMs = l.startMs + delta, endMs = l.endMs + delta, words = l.words?.map { it + delta })

    /**
     * Drag [selected] blocks together by [deltaMs] from the [original] state. The block
     * [primary] (the one under the finger) decides the snap of its start (or its end, when
     * that is closer to a target). Nothing leaves the song.
     */
    fun move(original: List<LyricLine>, selected: Set<Int>, primary: Int, deltaMs: Long, songMs: Long,
             gridUs: LongArray, snap: Snap, toleranceMs: Long): List<LyricLine> {
        val sel = selected.filter { it in original.indices && original[it].timed }
        if (sel.isEmpty()) return original
        var delta = deltaMs
        original.getOrNull(primary)?.takeIf { it.timed && primary in sel }?.let { p ->
            // Whichever edge is nearer a grid line wins (the start on a tie, and a start
            // already sitting on a beat counts as distance 0, so it is never pulled off).
            val start = p.startMs + delta
            val end = p.endMs + delta
            val dStart = snapOffset(start, gridUs, snap, toleranceMs)
            val dEnd = snapOffset(end, gridUs, snap, toleranceMs)
            delta += when {
                dStart != null && (dEnd == null || abs(dStart) <= abs(dEnd)) -> dStart
                dEnd != null -> dEnd
                else -> 0L
            }
        }
        val minStart = sel.minOf { original[it].startMs }
        val maxEnd = sel.maxOf { original[it].endMs }
        delta = max(delta, -minStart)
        if (songMs > 0) delta = min(delta, songMs - maxEnd)
        return original.mapIndexed { i, l -> if (i in sel) shifted(l, delta) else l }
    }

    /** Drag the left edge of [index] to [startMs] (snapped); words outside are pulled in. */
    fun trimStart(lines: List<LyricLine>, index: Int, startMs: Long, gridUs: LongArray, snap: Snap, toleranceMs: Long): List<LyricLine> {
        val l = lines.getOrNull(index)?.takeIf { it.timed } ?: return lines
        val s = snap(startMs, gridUs, snap, toleranceMs).coerceIn(0L, l.endMs - MIN_BLOCK_MS)
        return lines.toMutableList().also { it[index] = l.copy(startMs = s, words = l.words?.map { w -> w.coerceIn(s, l.endMs) }) }
    }

    /** Drag the right edge of [index] to [endMs] (snapped). */
    fun trimEnd(lines: List<LyricLine>, index: Int, endMs: Long, songMs: Long, gridUs: LongArray, snap: Snap, toleranceMs: Long): List<LyricLine> {
        val l = lines.getOrNull(index)?.takeIf { it.timed } ?: return lines
        var e = max(snap(endMs, gridUs, snap, toleranceMs), l.startMs + MIN_BLOCK_MS)
        if (songMs > 0) e = min(e, songMs)
        return lines.toMutableList().also { it[index] = l.copy(endMs = e, words = l.words?.map { w -> w.coerceIn(l.startMs, e) }) }
    }

    /** Nudge every selected block by [deltaMs] (the ± ms buttons), no snapping. */
    fun nudge(lines: List<LyricLine>, selected: Set<Int>, deltaMs: Long, songMs: Long): List<LyricLine> =
        move(lines, selected, -1, deltaMs, songMs, LongArray(0), Snap.OFF, 0L)

    /**
     * Split [index] at [atMs]: words that start before it stay left, the rest go right.
     * Needs at least one word on each side; returns the list unchanged otherwise.
     */
    fun split(lines: List<LyricLine>, index: Int, atMs: Long): List<LyricLine> {
        val l = lines.getOrNull(index)?.takeIf { it.timed } ?: return lines
        if (atMs <= l.startMs + MIN_BLOCK_MS / 2 || atMs >= l.endMs - MIN_BLOCK_MS / 2) return lines
        val words = l.text.split(' ').filter { it.isNotEmpty() }
        if (words.size < 2) return lines
        val starts = LyricsTools.wordStarts(l)
        var cut = starts.indexOfFirst { it >= atMs }
        if (cut < 0) cut = words.size - 1
        cut = cut.coerceIn(1, words.size - 1)
        // Per-word looks follow their words to each side.
        val leftLooks = l.looks?.filterKeys { it < cut }?.takeIf { it.isNotEmpty() }
        val rightLooks = l.looks?.filterKeys { it >= cut }?.mapKeys { it.key - cut }?.takeIf { it.isNotEmpty() }
        val left = l.copy(endMs = atMs, text = words.take(cut).joinToString(" "),
            words = if (l.hasWordTimes) starts.take(cut).map { min(it, atMs) } else null, looks = leftLooks)
        val right = l.copy(startMs = atMs, text = words.drop(cut).joinToString(" "),
            words = if (l.hasWordTimes) starts.drop(cut).map { max(it, atMs) } else null, looks = rightLooks)
        return lines.toMutableList().also { it[index] = left; it.add(index + 1, right) }
    }

    /**
     * Duplicate [selected] (keeping their spacing) right after the last selected block.
     * Copies go after the last selected index; returns the new list and the copies' indices.
     */
    fun duplicate(lines: List<LyricLine>, selected: Set<Int>, songMs: Long): Pair<List<LyricLine>, Set<Int>> {
        val sel = selected.filter { it in lines.indices && lines[it].timed }.sorted()
        if (sel.isEmpty() || lines.size + sel.size > LyricsTrack.MAX_LINES) return lines to selected
        val first = sel.minOf { lines[it].startMs }
        val last = sel.maxOf { lines[it].endMs }
        var delta = last - first
        if (songMs > 0 && last + delta > songMs) delta = max(0L, songMs - last)
        if (delta <= 0L) return lines to selected
        val copies = sel.map { shifted(lines[it], delta) }
        val at = sel.last() + 1
        val out = lines.toMutableList().also { it.addAll(at, copies) }
        return out to (at until at + copies.size).toSet()
    }

    fun delete(lines: List<LyricLine>, selected: Set<Int>): List<LyricLine> =
        lines.filterIndexed { i, _ -> i !in selected }

    /** Open phrase: move word [wordIndex] of line [index] to [timeMs], kept between its neighbours. */
    fun moveWord(lines: List<LyricLine>, index: Int, wordIndex: Int, timeMs: Long): List<LyricLine> {
        val l = lines.getOrNull(index)?.takeIf { it.timed } ?: return lines
        val starts = LyricsTools.wordStarts(l).toMutableList()
        if (wordIndex !in starts.indices) return lines
        val lo = if (wordIndex == 0) l.startMs else starts[wordIndex - 1] + 30
        val hi = if (wordIndex == starts.lastIndex) l.endMs - 30 else starts[wordIndex + 1] - 30
        if (hi < lo) return lines
        starts[wordIndex] = timeMs.coerceIn(lo, hi)
        return lines.toMutableList().also { it[index] = l.copy(words = starts) }
    }

    /** L2.4: give word [wordIndex] of line [index] its own look (a default look removes it). */
    fun setWordLook(lines: List<LyricLine>, index: Int, wordIndex: Int, look: WordLook): List<LyricLine> {
        val l = lines.getOrNull(index) ?: return lines
        if (wordIndex !in 0 until l.wordCount) return lines
        val map = (l.looks ?: emptyMap()).toMutableMap()
        val clean = look.sanitized()
        if (clean.isDefault) map.remove(wordIndex) else map[wordIndex] = clean
        return lines.toMutableList().also { it[index] = l.copy(looks = map.takeIf { m -> m.isNotEmpty() }) }
    }

    /** Index of the word being sung at [timeMs] inside line [l] (by word starts), or -1. */
    fun wordAt(l: LyricLine, timeMs: Long): Int {
        if (!l.timed || timeMs < l.startMs || timeMs > l.endMs) return -1
        val starts = LyricsTools.wordStarts(l)
        var k = -1
        for (i in starts.indices) if (starts[i] <= timeMs) k = i
        return k.coerceAtLeast(0)
    }

    /**
     * Two lanes so overlapping lines (ad-libs over a phrase) stay visible: a block goes to
     * lane 1 when it starts before the previous lane-0 block ends.
     */
    fun lanes(lines: List<LyricLine>): IntArray {
        val out = IntArray(lines.size)
        var lane0End = Long.MIN_VALUE
        lines.indices.filter { lines[it].timed }.sortedBy { lines[it].startMs }.forEach { i ->
            if (lines[i].startMs < lane0End) out[i] = 1 else { out[i] = 0; lane0End = lines[i].endMs }
        }
        return out
    }

    /**
     * Index of the timed block under [timeMs] in [lane], or -1. A block that really
     * contains the point always wins (latest start on overlap); the [slopMs] margin only
     * helps when the finger lands just outside every block, and then the nearest wins.
     */
    fun blockAt(lines: List<LyricLine>, lanes: IntArray, timeMs: Long, lane: Int, slopMs: Long = 0L): Int {
        var inside = -1
        var near = -1
        var nearDist = Long.MAX_VALUE
        for (i in lines.indices) {
            val l = lines[i]
            if (!l.timed || lanes.getOrElse(i) { 0 } != lane) continue
            if (timeMs in l.startMs..l.endMs) {
                if (inside < 0 || l.startMs > lines[inside].startMs) inside = i
            } else {
                val d = if (timeMs < l.startMs) l.startMs - timeMs else timeMs - l.endMs
                if (d <= slopMs && d < nearDist) { near = i; nearDist = d }
            }
        }
        return if (inside >= 0) inside else near
    }

    /** A selected block whose start or end is within [edgeMs] of [timeMs] (the trim handles), or null. */
    fun edgeAt(lines: List<LyricLine>, selected: Set<Int>, timeMs: Long, edgeMs: Long): Pair<Int, Boolean>? {
        var best: Pair<Int, Boolean>? = null
        var bestD = Long.MAX_VALUE
        for (i in selected) {
            val l = lines.getOrNull(i)?.takeIf { it.timed } ?: continue
            val ds = abs(timeMs - l.startMs); val de = abs(timeMs - l.endMs)
            if (ds <= edgeMs && ds < bestD) { best = i to true; bestD = ds }
            if (de <= edgeMs && de < bestD) { best = i to false; bestD = de }
        }
        return best
    }
}
