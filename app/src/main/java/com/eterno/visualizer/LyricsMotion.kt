package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lyrics Studio motion engine. Pure Kotlin (no Android, no GL): it turns the track
 * and the media time into a list of glyphs to draw. Preview and export call it with
 * the same media time, so the MP4 matches the preview frame for frame.
 */

/** Horizontal advance of one character, in em. The renderer measures with the real font. */
fun interface GlyphMeasure { fun advance(c: Char): Float }

/** One glyph on screen, in frame pixels (y grows downwards). */
class GlyphDraw(
    val ch: Char, val x: Float, val y: Float, val em: Float,
    val sx: Float, val sy: Float, val rot: Float, val alpha: Float,
    val blur: Float, val glitch: Float, val highlight: Float, val glow: Float,
    /** Position inside the text block (0..1), for gradients. */
    val u: Float, val v: Float,
    /** Song-part colour (ARGB; alpha = how much it replaces the fill), 0 = none. */
    val tint: Int,
)

/** Background box behind one text line. */
class BoxDraw(val cx: Float, val cy: Float, val w: Float, val h: Float, val rot: Float, val alpha: Float)

class LyricsFrame(val glyphs: List<GlyphDraw>, val boxes: List<BoxDraw>, val width: Float, val height: Float)

/**
 * Deterministic beat clock from the analysed kicks. [env] is the strong-kick envelope;
 * [phase] is a time that runs faster right after strong kicks (for "acelerar no beat").
 */
class LyricBeatClock(private val kickUs: LongArray, private val strength: FloatArray, threshold: Float) {
    private val idx: IntArray = kickUs.indices.filter { strength.getOrElse(it) { 0f } >= threshold }.toIntArray()
    private val t = DoubleArray(idx.size) { kickUs[idx[it]] / 1_000_000.0 }
    private val s = DoubleArray(idx.size) { strength[idx[it]].toDouble().coerceIn(0.0, 1.0) }
    /** prefix[i] = sum of s[0 until i] (each settled kick adds s·TAU of extra time). */
    private val prefix = DoubleArray(idx.size + 1).also { p -> for (i in s.indices) p[i + 1] = p[i] + s[i] }

    val empty: Boolean get() = idx.isEmpty()

    /** Count of strong kicks at or before [sec]. */
    private fun upTo(sec: Double): Int {
        var lo = 0; var hi = t.size
        while (lo < hi) { val m = (lo + hi) ushr 1; if (t[m] <= sec) lo = m + 1 else hi = m }
        return lo
    }

    fun env(timeMs: Long, decayMs: Float = 180f): Float {
        val sec = timeMs / 1000.0
        val n = upTo(sec)
        var e = 0.0
        var i = n - 1
        while (i >= 0 && sec - t[i] < decayMs / 1000.0 * 6) {
            e = maxOf(e, s[i] * exp(-(sec - t[i]) * 1000.0 / decayMs)); i--
        }
        return e.toFloat()
    }

    /** Index of the last strong kick at or before [timeMs], or -1. */
    fun lastKickIndex(timeMs: Long): Int = upTo(timeMs / 1000.0) - 1
    fun kickAgeMs(index: Int, timeMs: Long): Float = if (index < 0) Float.MAX_VALUE else (timeMs / 1000.0 - t[index]).toFloat() * 1000f
    fun kickStrength(index: Int): Float = if (index < 0) 0f else s[index].toFloat()

    /** Seconds of "musical" time: real time plus [boost] × the settled kick integrals. */
    fun phase(timeMs: Long, boost: Float): Double {
        val sec = timeMs / 1000.0
        if (boost <= 0f || t.isEmpty()) return sec
        val n = upTo(sec)
        val far = upTo(sec - TAU * 8)
        var extra = prefix[far] * TAU
        for (i in far until n) extra += s[i] * TAU * (1 - exp(-(sec - t[i]) / TAU))
        return sec + boost * extra
    }

    companion object {
        const val TAU = .35
        val NONE = LyricBeatClock(LongArray(0), FloatArray(0), 1f)
    }
}

/** Automatic helpers: the "make it flow" tools of the Lyrics Studio. */
object LyricsTools {
    private val fillers = setOf("and", "but", "yes", "yeah", "oh", "cause", "so", "e", "mas", "sim", "ai", "ah")

    /**
     * Comparable form of a line: ad-libs in parentheses and a leading filler word
     * ("But", "Yes", "'Cause"…) are ignored, so the same chorus line sung with small
     * variations is still recognised (seen on a real LRC).
     */
    fun norm(s: String): String {
        val words = s.lowercase().replace(Regex("\\([^)]*\\)"), " ").replace(Regex("[^\\p{L}\\p{N} ]"), "")
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        return words.dropWhile { it in fillers }.joinToString(" ")
    }

    /** Lines that repeat become the chorus; the rest keep their manual role (or verse). */
    fun autoRoles(lines: List<LyricLine>): List<LyricLine> {
        val counts = lines.groupingBy { norm(it.text) }.eachCount()
        return lines.map { l ->
            if (l.role != null && l.role != LyricRole.CHORUS && l.role != LyricRole.VERSE) l
            else l.copy(role = if ((counts[norm(l.text)] ?: 0) >= 2 && norm(l.text).isNotEmpty()) LyricRole.CHORUS else LyricRole.VERSE)
        }
    }

    /**
     * Places lines from [fromMs] onwards, one every [beatsPerLine] beats of the grid
     * (or every [fallbackMs] without a grid). [onlyUntimed] keeps lines already synced.
     */
    fun distribute(lines: List<LyricLine>, gridUs: LongArray, fromMs: Long, beatsPerLine: Int,
                   songMs: Long, onlyUntimed: Boolean, fallbackMs: Long = 2000L): List<LyricLine> {
        val targets = lines.indices.filter { !onlyUntimed || !lines[it].timed }
        if (targets.isEmpty()) return lines
        val beats = gridUs.map { it / 1000L }.filter { it >= fromMs }
        val starts = LongArray(targets.size + 1) { k ->
            val b = k * beatsPerLine.coerceAtLeast(1)
            if (beats.size > b) beats[b]
            else if (beats.size >= 2) {
                val step = (beats.last() - beats.first()) / (beats.size - 1).coerceAtLeast(1)
                beats.last() + (b - beats.lastIndex) * step
            } else fromMs + k * fallbackMs
        }
        val out = lines.toMutableList()
        targets.forEachIndexed { k, i ->
            val limit = if (songMs > 0) songMs else Long.MAX_VALUE
            val s = starts[k].coerceAtMost(limit - 200)
            out[i] = out[i].copy(startMs = s, endMs = starts[k + 1].coerceIn(s + 200, limit))
        }
        return out
    }

    /** Each line ends where the next begins (minus a hair), never longer than [maxMs]. */
    fun closeGaps(lines: List<LyricLine>, maxMs: Long = 8000L, gapMs: Long = 30L): List<LyricLine> {
        val order = lines.indices.filter { lines[it].timed }.sortedBy { lines[it].startMs }
        val out = lines.toMutableList()
        order.forEachIndexed { k, i ->
            val next = order.getOrNull(k + 1)?.let { lines[it].startMs }
            val l = lines[i]
            val end = if (next != null) minOf(next - gapMs, l.startMs + maxMs) else minOf(l.endMs, l.startMs + maxMs)
            out[i] = l.copy(endMs = maxOf(end, l.startMs + 150))
        }
        return out
    }

    /** Lines longer than [maxChars] split at the space nearest the middle (timing shared by length). */
    fun splitLong(lines: List<LyricLine>, maxChars: Int = 32): List<LyricLine> = lines.flatMap { l ->
        if (l.text.length <= maxChars || !l.text.contains(' ')) return@flatMap listOf(l)
        val mid = l.text.length / 2
        val cut = l.text.indices.filter { l.text[it] == ' ' }.minByOrNull { abs(it - mid) } ?: mid
        val a = l.text.substring(0, cut).trim(); val b = l.text.substring(cut).trim()
        // Per-word looks follow their words (word numbers restart in the second half).
        val n = a.split(' ').count { it.isNotEmpty() }
        val lookA = l.looks?.filterKeys { it < n }?.takeIf { it.isNotEmpty() }
        val lookB = l.looks?.filterKeys { it >= n }?.mapKeys { it.key - n }?.takeIf { it.isNotEmpty() }
        // The translation is of the whole phrase: it stays with the first half only.
        if (!l.timed) return@flatMap listOf(l.copy(text = a, looks = lookA),
            l.copy(text = b, looks = lookB, translation = null))
        val at = l.startMs + (l.endMs - l.startMs) * a.length / (a.length + b.length).coerceAtLeast(1)
        listOf(l.copy(endMs = at, text = a, looks = lookA), l.copy(startMs = at, text = b, looks = lookB, translation = null))
    }

    /** Shift every timed line by [deltaMs] (global sync fix). */
    fun shiftAll(lines: List<LyricLine>, deltaMs: Long): List<LyricLine> = lines.map {
        if (!it.timed) it else {
            val s = (it.startMs + deltaMs).coerceAtLeast(0)
            it.copy(startMs = s, endMs = s + (it.endMs - it.startMs), words = it.words?.map { w -> w + (s - it.startMs) })
        }
    }

    /** Words of a line without the *emphasis* markers. */
    fun words(text: String): List<String> = text.split(' ').filter { it.isNotEmpty() }

    fun isEmphasis(word: String, lineHasLower: Boolean): Boolean {
        if (word.length >= 3 && word.startsWith('*') && word.endsWith('*')) return true
        val letters = word.filter { it.isLetter() }
        return lineHasLower && letters.length >= 2 && letters.all { it.isUpperCase() }
    }

    fun clean(word: String) = word.trim('*')

    /**
     * Automatic word timing: the singing window (first 85% of the line) is shared by
     * word length, so karaoke and word-by-word entries follow the voice roughly.
     */
    fun wordStarts(line: LyricLine): LongArray {
        if (line.hasWordTimes) return line.words!!.toLongArray()
        val ws = words(line.text)
        if (ws.isEmpty() || !line.timed) return LongArray(ws.size) { line.startMs }
        val window = ((line.endMs - line.startMs) * .85f).coerceAtMost(ws.size * 650f)
        val weights = ws.map { clean(it).length + 1.5f }
        val total = weights.sum()
        var acc = 0f
        return LongArray(ws.size) { i -> (line.startMs + window * acc / total).toLong().also { acc += weights[i] } }
    }
}

object LyricsMotion {
    /** Atlas cells are square and this many em wide (glyph + room for outline and soft shadow). */
    const val CELL_EM = 1.7f
    /** Size of 1 em at style size 1 on a 1080-px-wide frame. */
    const val BASE_EM_PX = 74f
    const val ADLIB_SCALE = .72f
    const val ADLIB_ALPHA = .62f
    const val SCRAMBLE_SET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789#%&@$"

    fun hash(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777215f
    }

    fun ease(e: LyricEase, t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (e) {
            LyricEase.LINEAR -> x
            LyricEase.SMOOTH -> x * x * (3 - 2 * x)
            LyricEase.OUT -> 1 - (1 - x).pow(3)
            LyricEase.EXPO -> if (x >= 1f) 1f else 1 - 2f.pow(-10 * x)
            LyricEase.BACK -> { val c = 1.70158f; val u = x - 1; 1 + (c + 1) * u * u * u + c * u * u }
            LyricEase.ELASTIC -> if (x <= 0f || x >= 1f) x
                else (2f.pow(-10 * x) * sin((x * 10 - .75f) * (2 * PI.toFloat() / 3)) + 1)
            LyricEase.BOUNCE -> bounce(x)
        }
    }

    private fun bounce(x: Float): Float {
        val n = 7.5625f; val d = 2.75f
        return when {
            x < 1 / d -> n * x * x
            x < 2 / d -> { val u = x - 1.5f / d; n * u * u + .75f }
            x < 2.5 / d -> { val u = x - 2.25f / d; n * u * u + .9375f }
            else -> { val u = x - 2.625f / d; n * u * u + .984375f }
        }
    }

    /** Mutable per-glyph accumulator (in em and radians). */
    private class T {
        var dx = 0f; var dy = 0f; var sx = 1f; var sy = 1f; var rot = 0f; var alpha = 1f
        var blur = 0f; var glitch = 0f; var highlight = 0f; var glow = 0f; var scramble = false
        fun reset() { dx = 0f; dy = 0f; sx = 1f; sy = 1f; rot = 0f; alpha = 1f; blur = 0f; glitch = 0f; highlight = 0f; glow = 0f; scramble = false }
    }

    /**
     * Applies [move] at progress [r] (raw) / [e] (eased); 0 = hidden start, 1 = settled.
     * [gx]/[gy] = glyph offset from the block centre (em), [i] = glyph index, [timeS] = seconds.
     */
    private fun apply(move: LyricMove, r: Float, e: Float, a: Float, gx: Float, gy: Float, i: Int, timeS: Float, o: T) {
        val k = 1f - e
        val rnd = hash(i * 31 + 7); val rnd2 = hash(i * 17 + 3)
        val fade = r.coerceIn(0f, 1f)
        when (move) {
            LyricMove.NONE -> {}
            LyricMove.FADE -> o.alpha *= fade
            LyricMove.RISE -> { o.dy += .7f * k * a; o.alpha *= fade }
            LyricMove.DROP -> { o.dy -= .9f * k * a; o.alpha *= fade }
            LyricMove.SLIDE_LEFT -> { o.dx += 1.6f * k * a; o.alpha *= fade }
            LyricMove.SLIDE_RIGHT -> { o.dx -= 1.6f * k * a; o.alpha *= fade }
            LyricMove.POP -> { val s = e.coerceAtLeast(0f); o.sx *= s; o.sy *= s; o.alpha *= (r * 3).coerceIn(0f, 1f) }
            LyricMove.ZOOM_IN -> { val s = 1 + 1.6f * k * a; o.sx *= s; o.sy *= s; o.alpha *= fade }
            LyricMove.ZOOM_OUT -> { val s = 1 - .7f * k * a.coerceAtMost(1.3f); o.sx *= s; o.sy *= s; o.alpha *= fade }
            LyricMove.STRETCH -> { o.sx *= 1 + 1.6f * k * a; o.sy *= (1 - .6f * k).coerceAtLeast(.05f); o.alpha *= fade }
            LyricMove.SQUASH -> { o.sx *= (1 - .6f * k).coerceAtLeast(.05f); o.sy *= 1 + 1.6f * k * a; o.alpha *= fade }
            LyricMove.SPIN -> { o.rot -= k * PI.toFloat() * a; val s = .3f + .7f * e; o.sx *= s; o.sy *= s; o.alpha *= fade }
            LyricMove.SWING -> { o.rot += sin((1 - r) * 11f) * .7f * (1 - r) * a; o.dy += .2f * k; o.alpha *= fade }
            LyricMove.FLIP_X -> o.sx *= cos(k * PI.toFloat() / 2)
            LyricMove.FLIP_Y -> o.sy *= cos(k * PI.toFloat() / 2)
            LyricMove.BLUR -> { o.blur = maxOf(o.blur, k); o.alpha *= fade; val s = 1 + .15f * k; o.sx *= s; o.sy *= s }
            LyricMove.BLUR_RISE -> { o.blur = maxOf(o.blur, k); o.dy += .5f * k * a; o.alpha *= fade }
            LyricMove.TYPEWRITER -> o.alpha *= if (r > 0f) 1f else 0f
            LyricMove.SCRAMBLE -> { o.alpha *= (r * 5).coerceIn(0f, 1f); if (r < 1f) o.scramble = true }
            LyricMove.GLITCH -> {
                val step = floor(timeS * 24).toInt()
                o.dx += (hash(step * 13 + i) - .5f) * .5f * k * a; o.glitch = maxOf(o.glitch, k)
                o.alpha *= if (r >= 1f || hash(step + i * 7) < .25f + .75f * r) fade.coerceAtLeast(.2f) else 0f
            }
            LyricMove.SHAKE -> { o.dx += sin(timeS * 70 + rnd * 9) * .25f * k * a; o.dy += cos(timeS * 61 + rnd2 * 9) * .15f * k * a; o.alpha *= fade }
            LyricMove.SCATTER -> {
                val ang = rnd * 2 * PI.toFloat(); val dist = (1.5f + rnd2 * 2f) * k * a
                o.dx += cos(ang) * dist; o.dy += sin(ang) * dist; o.rot += (rnd2 - .5f) * 3 * k; o.alpha *= fade
            }
            LyricMove.IMPLODE -> { o.dx -= gx * k; o.dy -= gy * k; val s = .2f + .8f * e; o.sx *= s; o.sy *= s; o.alpha *= fade }
            LyricMove.SPIRAL -> {
                val ang = k * 4f + rnd * 6.28f; val rad = k * 2.2f * a
                o.dx += cos(ang) * rad; o.dy += sin(ang) * rad; o.rot += k * 2; o.alpha *= fade
            }
            LyricMove.WAVE -> { o.dy -= sin(r * PI.toFloat()) * .5f * a; o.alpha *= fade }
            LyricMove.BOUNCE_IN -> { o.dy -= 1.3f * (1 - bounce(r)) * a; o.alpha *= (r * 4).coerceIn(0f, 1f) }
            LyricMove.ELASTIC_IN -> { val s = ease(LyricEase.ELASTIC, r); o.sx *= s; o.sy *= s; o.alpha *= (r * 4).coerceIn(0f, 1f) }
            LyricMove.RAIN -> { o.dy -= (2.4f + rnd * 1.5f) * k * a; o.alpha *= fade }
            LyricMove.UNFOLD -> { o.sy *= e; o.dy -= .35f * k }
            LyricMove.SLAM -> { val s = 1 + 2.4f * k * a; o.sx *= s; o.sy *= s; o.alpha *= (r * 5).coerceIn(0f, 1f) }
            LyricMove.FLICKER -> o.alpha *= if (r >= 1f) 1f else if (hash(floor(timeS * 30).toInt() * 7 + i) < r) 1f else .08f
            LyricMove.SPLIT -> { o.dx += (if (gx < 0) -1f else 1f) * 2f * k * a; o.alpha *= fade }
            LyricMove.TILT -> { o.rot += .6f * k * a; o.dy += .3f * k; o.alpha *= fade }
            LyricMove.ORBIT -> { o.dx += sin(k * PI.toFloat() * 2) * 1.3f * k * a; o.dy += cos(k * PI.toFloat() * 2) * .7f * k * a; o.alpha *= fade }
            LyricMove.STAMP -> { val s = 1 + 1.3f * k * a; o.sx *= s; o.sy *= s; o.rot -= .3f * k; o.alpha *= (r * 4).coerceIn(0f, 1f) }
            LyricMove.SWEEP -> { o.alpha *= fade; o.highlight = maxOf(o.highlight, (1 - r) * (if (r > 0f) 1f else 0f)) }
            LyricMove.ZIGZAG -> { o.dx += (if (i % 2 == 0) 1f else -1f) * 1.3f * k * a; o.alpha *= fade }
            LyricMove.PENDULUM -> { o.rot += sin(r * 13f) * .8f * (1 - r) * (1 - r) * a; o.alpha *= fade }
            LyricMove.GROW -> { o.sy *= e; o.dy += .4f * k }
            LyricMove.CASCADE -> { o.dy -= .9f * k * a; o.rot += .35f * k; o.alpha *= fade }
            LyricMove.HOLOGRAM -> {
                o.alpha *= fade * (if (r >= 1f) 1f else .7f + .3f * sin(timeS * 40f + i.toFloat()))
                o.dx += sin(timeS * 90f + rnd * 9f) * .04f * (1 - r); o.dy += (1 - r) * .15f
            }
            LyricMove.SHATTER -> { o.dx += (rnd - .5f) * 3f * (1 - r); o.dy += (rnd2 - .5f) * 2f * (1 - r); o.rot += (rnd2 - .5f) * 2.5f * (1 - r); o.alpha *= fade }
            LyricMove.COLOR_WAVE -> { o.highlight = maxOf(o.highlight, (.5f + .5f * sin(i * .6f - timeS * 6f)) * (1 - r)); o.alpha *= fade }
            LyricMove.NEON_ON -> {
                o.glow += (1 - r) * .8f
                o.alpha *= if (r >= .7f) 1f else if (hash(floor(timeS * 18).toInt() * 5 + i) < r / .7f) 1f else .1f
            }
            LyricMove.SIDE_SPRING -> { o.dx += (if (gx < 0) -1f else 1f) * 2.2f * (1 - e.coerceIn(0f, 1f)); o.alpha *= fade }
            LyricMove.KINETIC_SLAM -> {
                // Physical elastic overshoot slam: drops from 2.8x with damped harmonic ring.
                val ring = exp(-r * 6.5f) * cos(r * 18f) * (1f - r)
                val s = (1f + 1.8f * k * a + 0.35f * ring * a).coerceAtLeast(0.2f)
                o.sx *= s; o.sy *= s
                o.rot += (if (i % 2 == 0) 1f else -1f) * 0.22f * k * a
                o.glow += (1f - r) * 0.75f
                o.alpha *= (r * 6f).coerceIn(0f, 1f)
            }
            LyricMove.GLITCH_SLICE -> {
                // Synchronized alternating horizontal RGB slice per glyph/word.
                val dir = if (i % 2 == 0) 1f else -1f
                val step = floor(timeS * 28f).toInt()
                val jitter = (hash(step * 17 + i) - 0.5f) * 0.35f
                o.dx += (dir * 1.15f + jitter) * k * a
                o.glitch = maxOf(o.glitch, (k * 1.3f).coerceAtMost(1.4f))
                o.alpha *= (r * 4f).coerceIn(0f, 1f)
            }
            LyricMove.LIQUID_REVEAL -> {
                // Blur-to-sharp organic melt with smooth vertical wave settle.
                o.blur = maxOf(o.blur, (k * 1.35f).coerceAtMost(1.5f))
                o.dy += sin(r * PI.toFloat() * 1.5f + i * 0.45f) * 0.28f * k * a
                val s = 1f + 0.22f * k * a
                o.sx *= s; o.sy *= (2f - s).coerceAtLeast(0.55f)
                o.alpha *= fade
            }
            LyricMove.KINETIC_BOUNCE -> {
                // Parabolic drop with area-preserving squash & stretch at impact.
                val b = bounce(r)
                val h = (1f - b) * a
                o.dy -= 1.45f * h
                val impact = exp(-abs(b - 1f) * 18f) * (1f - r) * a
                val sx = (1f + 0.32f * impact).coerceIn(0.6f, 1.5f)
                val sy = (1f / sx).coerceIn(0.65f, 1.5f)
                o.sx *= sx; o.sy *= sy
                o.alpha *= (r * 5f).coerceIn(0f, 1f)
            }
        }
    }

    private fun loop(loop: LyricLoop, tau: Float, lineS: Float, a: Float, u: Float, i: Int, o: T, sungHl: Float) {
        when (loop) {
            LyricLoop.NONE -> {}
            LyricLoop.FLOAT -> o.dy += sin(tau * 1.6f) * .06f * a
            LyricLoop.WAVE -> o.dy += sin(tau * 4f + i * .55f) * .12f * a
            LyricLoop.PULSE -> { val s = 1 + .07f * a * sin(tau * 5f); o.sx *= s; o.sy *= s }
            LyricLoop.BREATHE -> o.glow += (.5f + .5f * sin(tau * 2.2f)) * .8f * a
            LyricLoop.JITTER -> { val st = floor(tau * 12).toInt(); o.dx += (hash(st * 5 + i) - .5f) * .06f * a; o.dy += (hash(st * 9 + i) - .5f) * .06f * a }
            LyricLoop.WOBBLE -> o.rot += sin(tau * 3f + i * .4f) * .13f * a
            LyricLoop.SWAY -> o.dx += sin(tau * 2f) * .07f * a
            LyricLoop.FLICKER -> o.alpha *= 1 - .3f * a.coerceAtMost(1f) * hash(floor(tau * 20).toInt() * 3 + i)
            LyricLoop.BOUNCE -> o.dy -= abs(sin(tau * 3f + i * .3f)) * .13f * a
            LyricLoop.ROTATE -> o.rot += sin(tau * .6f) * .08f * a
            LyricLoop.KARAOKE -> o.highlight = maxOf(o.highlight, sungHl)
            LyricLoop.SHIMMER -> {
                val band = ((tau * .45f) % 1.6f) - .3f
                o.highlight = maxOf(o.highlight, exp(-(u - band) * (u - band) / .006f) * .85f * a.coerceAtMost(1f))
            }
            LyricLoop.DRIFT -> o.dx += lineS * .05f * a
            LyricLoop.GLITCH -> {
                val st = floor(tau * 6).toInt()
                if (hash(st * 11) > .82f) { o.glitch = maxOf(o.glitch, .7f * a.coerceAtMost(1f)); o.dx += (hash(st * 3 + i) - .5f) * .2f * a }
            }
        }
    }

    private class Piece(val ch: Char, val x: Float, val line: Int, val word: Int, val emph: Boolean, val adlib: Boolean)

    /** Which words sit inside (parentheses) — backing vocals / ad-libs. */
    fun adlibFlags(raw: List<String>): BooleanArray {
        val out = BooleanArray(raw.size); var inside = false
        raw.forEachIndexed { i, w ->
            if (w.startsWith("(")) inside = true
            out[i] = inside
            if (w.endsWith(")") || w.endsWith("),") || w.endsWith(").")) inside = false
        }
        return out
    }

    /** Wraps [text] into lines no wider than [maxEm]; returns glyph pieces (x = glyph centre, em). */
    private fun layout(text: String, style: LyricTextStyle, measure: GlyphMeasure, maxEm: Float,
                       emphasisOn: Boolean, adlibsOn: Boolean = false,
                       looks: Map<Int, WordLook>? = null,
                       keys: Set<Int> = emptySet(), keyScale: Float = 1f): Pair<List<Piece>, List<Float>> {
        val raw = LyricsTools.words(text)
        val adlib = if (adlibsOn) adlibFlags(raw) else BooleanArray(raw.size)
        val hasLower = text.any { it.isLowerCase() }
        // 1.64.0: marked words and the picked key words; with a key-word size they take that room.
        val emphW = BooleanArray(raw.size) { (emphasisOn && LyricsTools.isEmphasis(raw[it], hasLower)) || it in keys }
        val space = measure.advance(' ') + style.letterSpacing
        fun wordWidth(w: String, k: Float = 1f) = w.sumOf { (measure.advance(it) + style.letterSpacing).toDouble() }.toFloat() * k
        val rows = ArrayList<MutableList<Int>>()
        var cur = ArrayList<Int>(); var curW = 0f
        val shown = raw.mapIndexed { i, w ->
            var c = LyricsTools.clean(w)
            if (adlibsOn) c = c.replace("(", "").replace(")", "")
            if (style.uppercase) c.uppercase() else c
        }
        // L2.4: a word with its own size takes that room in the line (wrapping included).
        val scaleOf = { i: Int -> (if (adlib[i]) ADLIB_SCALE else 1f) * (looks?.get(i)?.size ?: 1f) * (if (emphW[i]) keyScale else 1f) }
        shown.forEachIndexed { wi, w ->
            val ww = wordWidth(w, scaleOf(wi))
            if (cur.isNotEmpty() && curW + space + ww > maxEm) { rows.add(cur); cur = ArrayList(); curW = 0f }
            curW += (if (cur.isEmpty()) 0f else space) + ww; cur.add(wi)
        }
        if (cur.isNotEmpty()) rows.add(cur)
        val pieces = ArrayList<Piece>()
        val widths = ArrayList<Float>()
        rows.forEachIndexed { li, row ->
            val width = row.sumOf { wordWidth(shown[it], scaleOf(it)).toDouble() }.toFloat() + space * (row.size - 1)
            widths.add(width)
            var pen = when (style.align) {
                LyricAlign.LEFT -> -maxEm / 2; LyricAlign.CENTER -> -width / 2; LyricAlign.RIGHT -> maxEm / 2 - width
            }
            row.forEachIndexed { k, wi ->
                if (k > 0) pen += space
                val emph = emphW[wi]
                val k = scaleOf(wi)
                for (c in shown[wi]) {
                    val adv = (measure.advance(c) + style.letterSpacing) * k
                    pieces.add(Piece(c, pen + (adv - style.letterSpacing * k) / 2, li, wi, emph, adlib[wi])); pen += adv
                }
            }
        }
        return pieces to widths
    }

    private fun rank(order: LyricOrder, k: Int, n: Int, seed: Int): Float {
        if (n <= 1) return 0f
        val f = k / (n - 1f)
        return when (order) {
            LyricOrder.FORWARD -> f
            LyricOrder.BACKWARD -> 1 - f
            LyricOrder.CENTER -> abs(f - .5f) * 2
            LyricOrder.EDGES -> 1 - abs(f - .5f) * 2
            LyricOrder.RANDOM -> hash(k * 97 + seed)
        }
    }

    /** Everything visible at [timeMs] for a frame of [aspect] = width / height. */
    fun frame(track: LyricsTrack, timeMs: Long, aspect: Float, measure: GlyphMeasure,
              clock: LyricBeatClock = LyricBeatClock.NONE): LyricsFrame {
        val w = 1080f; val h = w / aspect.coerceIn(.3f, 3f)
        val glyphs = ArrayList<GlyphDraw>(); val boxes = ArrayList<BoxDraw>()
        val out = LyricsFrame(glyphs, boxes, w, h)
        if (track.lines.isEmpty()) return out
        val st = track.style; val an = track.animation; val bt = track.beat
        val timed = track.lines.filter { it.timed }.sortedBy { it.startMs }
        val beatOn = bt.enabled && !clock.empty
        val env = if (beatOn) clock.env(timeMs) else 0f
        val boost = if (beatOn) bt.speedUp else 0f
        val nowPhase = clock.phase(timeMs, boost)
        val o = T()
        // 1.64.0: key words (picked per line) and their look.
        val kw = track.extras.keyword
        val hook = if (kw.enabled && kw.pick == LyricKeywordPick.REPEATED) LyricKeywords.hookWords(track.lines) else emptySet()
        val keyFx = FloatArray(4)
        val keyTint = if (kw.enabled && kw.color != 0) (kw.color and 0x00FFFFFF) or (0xFF shl 24) else 0
        for ((li, line) in timed.withIndex()) {
            if (timeMs < line.startMs) break
            val next = timed.getOrNull(li + 1)
            val exitStart = if (an.fluid && next != null && next.startMs - line.endMs < 400) next.startMs
                else line.endMs - an.outMs
            val exitEnd = if (an.fluid && next != null && next.startMs - line.endMs < 400) exitStart + an.outMs
                else line.endMs
            if (timeMs >= exitEnd) continue
            val role = track.roleOf(line)
            val look = track.roles[role]?.takeIf { it.enabled }
            val move = line.move ?: look?.move ?: an.move
            val typewriter = move == LyricMove.TYPEWRITER
            val emPx = BASE_EM_PX * st.size * (look?.sizeMul ?: 1f) * (w / 1080f)
            val maxEm = st.maxWidth * w / emPx
            val (pieces, widths) = layout(line.text, st, measure, maxEm, track.emphasis, track.adlibs, line.looks,
                LyricKeywords.pick(line.text, kw, hook), if (kw.enabled) kw.size else 1f)
            if (pieces.isEmpty()) continue
            val rows = widths.size
            val blockW = widths.maxOrNull() ?: 1f
            val blockH = rows * st.lineHeight
            val wordStarts = LyricsTools.wordStarts(line)
            val ageMs = if (boost > 0f) ((nowPhase - clock.phase(line.startMs, boost)) * 1000).toFloat()
                else (timeMs - line.startMs).toFloat()
            val lineS = (timeMs - line.startMs) / 1000f
            val exitR = if (timeMs < exitStart || an.outMs <= 0) 0f else ((timeMs - exitStart).toFloat() / an.outMs).coerceIn(0f, 1f)
            val tau = (clock.phase(timeMs, boost) * an.loopSpeed).toFloat()
            // Block-level transform: style rotation plus the beat reactions.
            var blockScale = 1f; var bdx = 0f; var bdy = 0f
            if (beatOn) {
                blockScale += .14f * bt.pulse * env
                if (bt.shake > 0f) {
                    // Impact shake locked to the kick: a hit in a direction chosen per kick at the
                    // exact kick time, then a short damped rebound (no free-running wobble).
                    val k = clock.lastKickIndex(timeMs)
                    val age = clock.kickAgeMs(k, timeMs)
                    if (age < 420f) {
                        val amp = clock.kickStrength(k) * exp(-age / 95f) * cos(age / 1000f * 2f * PI.toFloat() * 8f) * .2f * bt.shake
                        val dir = hash(k * 7 + 3) * 2f * PI.toFloat()
                        bdx += cos(dir) * amp; bdy += sin(dir) * amp * .7f
                    }
                }
            }
            val blockRot = st.rotation * PI.toFloat() / 180f
            val cx = st.x * w; val cy = st.y * h
            val unitCount = when {
                typewriter || an.stagger == LyricStagger.LETTER -> pieces.size
                an.stagger == LyricStagger.WORD -> (pieces.maxOf { it.word } + 1)
                else -> rows
            }
            val spread = if (typewriter) .95f else an.spread
            val inMs = if (typewriter) maxOf(an.inMs, pieces.size * 45) else an.inMs
            val tint = look?.let { (it.color and 0x00FFFFFF) or (0xD9 shl 24) } ?: 0
            for ((gi, p) in pieces.withIndex()) {
                o.reset()
                val gx = p.x; val gy = (p.line - (rows - 1) / 2f) * st.lineHeight
                val unit = when {
                    typewriter || an.stagger == LyricStagger.LETTER -> gi
                    an.stagger == LyricStagger.WORD -> p.word
                    else -> p.line
                }
                // Entry progress.
                val r = if (an.followWords && wordStarts.isNotEmpty()) {
                    val ws = (wordStarts.getOrElse(p.word) { line.startMs } - line.startMs).toFloat()
                    val within = if (an.stagger == LyricStagger.LETTER) {
                        val inWord = pieces.count { it.word == p.word }; val idx = pieces.subList(0, gi).count { it.word == p.word }
                        idx / inWord.coerceAtLeast(1).toFloat() * 120f
                    } else 0f
                    ((ageMs - ws - within) / (inMs * (1 - spread).coerceAtLeast(.15f))).coerceIn(0f, 1f)
                } else if (inMs <= 0) 1f else {
                    val rk = rank(an.order, unit, unitCount, line.startMs.toInt())
                    ((ageMs / inMs - rk * spread) / (1 - spread).coerceAtLeast(.05f)).coerceIn(0f, 1f)
                }
                val e = if (typewriter) r else ease(an.ease, r)
                apply(move, r, e, an.amount, gx, gy, gi, timeMs / 1000f, o)
                // Exit: the exit move played backwards, with the same stagger order.
                if (exitR > 0f) {
                    val rk = rank(an.order, unit, unitCount, line.startMs.toInt() + 1)
                    val xr = ((exitR - rk * an.spread * .6f) / (1 - an.spread * .6f)).coerceIn(0f, 1f)
                    val q = 1 - xr
                    apply(an.outMove, q, ease(LyricEase.SMOOTH, q), an.amount, gx, gy, gi + 1000, timeMs / 1000f, o)
                    if (an.outMove == LyricMove.NONE) o.alpha *= q
                }
                // Karaoke: how much of this glyph has been sung.
                val wStart = wordStarts.getOrElse(p.word) { line.startMs }
                val wEnd = wordStarts.getOrElse(p.word + 1) { (line.startMs + (line.endMs - line.startMs) * .85f).toLong() }
                val inWord = pieces.count { it.word == p.word }
                val idxInWord = pieces.subList(0, gi).count { it.word == p.word }
                val glyphSung = wStart + (wEnd - wStart) * idxInWord / inWord.coerceAtLeast(1)
                val sungHl = ((timeMs - glyphSung) / 90f).coerceIn(0f, 1f)
                loop(an.loop, tau, lineS, an.loopAmount, (gx + blockW / 2) / blockW.coerceAtLeast(.01f), gi, o, sungHl)
                if (p.emph && kw.enabled) {
                    LyricKeywords.motion(kw, (timeMs - wStart).toFloat(), timeMs / 1000f, gi, keyFx)
                    val ks = kw.size * keyFx[0]
                    o.sx *= ks; o.sy *= ks; o.dx += keyFx[1]; o.dy += keyFx[2]
                    o.glow += kw.glow + keyFx[3]
                    if (kw.color == 0) o.highlight = 1f
                } else if (p.emph) { o.sx *= 1.12f; o.sy *= 1.12f; o.highlight = maxOf(o.highlight, .9f) }
                if (p.adlib) { o.sx *= ADLIB_SCALE; o.sy *= ADLIB_SCALE; o.alpha *= ADLIB_ALPHA }
                val wordLook = line.looks?.get(p.word)
                if (wordLook != null) { o.sx *= wordLook.size; o.sy *= wordLook.size }
                if (beatOn) {
                    o.glow += bt.glow * env * 1.2f
                    if (bt.emphasis > 0f && timeMs in wStart until wEnd) {
                        val s = 1 + .4f * bt.emphasis * env; o.sx *= s; o.sy *= s
                    }
                }
                if (o.alpha <= .002f) continue
                // Glyph centre in frame pixels.
                val lx = (gx + o.dx) * blockScale; val ly = (gy + o.dy) * blockScale
                val c = cos(blockRot); val s = sin(blockRot)
                val px = cx + (lx * c - ly * s + bdx) * emPx
                val py = cy + (lx * s + ly * c + bdy) * emPx
                var ch = p.ch
                if (o.scramble && ch != ' ') ch = SCRAMBLE_SET[(hash(gi * 131 + (timeMs / 55).toInt()) * SCRAMBLE_SET.length).toInt().coerceIn(0, SCRAMBLE_SET.length - 1)]
                glyphs.add(GlyphDraw(ch, px, py, emPx, o.sx * blockScale, o.sy * blockScale, o.rot + blockRot,
                    (o.alpha * st.opacity).coerceIn(0f, 1f), o.blur.coerceIn(0f, 1f), o.glitch.coerceIn(0f, 1f),
                    o.highlight.coerceIn(0f, 1f), o.glow,
                    ((gx + blockW / 2) / blockW.coerceAtLeast(.01f)).coerceIn(0f, 1f),
                    ((gy + blockH / 2) / blockH.coerceAtLeast(.01f)).coerceIn(0f, 1f),
                    // L2.4: the word's own colour replaces the fill (and the song-part tint).
                    if (wordLook != null && wordLook.color != 0) (wordLook.color and 0x00FFFFFF) or (0xFF shl 24)
                    else if (p.emph && keyTint != 0) keyTint else tint))
            }
            translation(track, line, measure, emPx, maxEm, blockH, blockScale, blockRot, cx, cy, bdx, bdy,
                ageMs, inMs, exitR, if (beatOn) bt.glow * env * .6f else 0f, glyphs, boxes)
            if (st.boxOpacity > .001f) {
                val lineAlpha = minOf((ageMs / 160f).coerceIn(0f, 1f), 1 - exitR) * st.opacity
                for ((ri, rw) in widths.withIndex()) {
                    val gy = (ri - (rows - 1) / 2f) * st.lineHeight
                    val bxc = when (st.align) {
                        LyricAlign.LEFT -> -maxEm / 2 + rw / 2; LyricAlign.CENTER -> 0f; LyricAlign.RIGHT -> maxEm / 2 - rw / 2
                    }
                    val c = cos(blockRot); val s = sin(blockRot)
                    boxes.add(BoxDraw(cx + (bxc * c - gy * s + bdx) * emPx * blockScale,
                        cy + (bxc * s + gy * c + bdy) * emPx * blockScale,
                        (rw + .5f) * emPx * blockScale, st.lineHeight * .98f * emPx * blockScale, blockRot,
                        lineAlpha.coerceIn(0f, 1f)))
                }
            }
        }
        return out
    }

    /**
     * 1.15.0: the phrase's translation, a smaller second block under (or above) it. It moves
     * with the phrase block (scale, rotation, beat shake) and fades with the phrase's entry
     * and exit, but has no per-letter motion: it is there to be read. Media time only.
     */
    private fun translation(track: LyricsTrack, line: LyricLine, measure: GlyphMeasure, emPx: Float, maxEm: Float,
                            blockH: Float, blockScale: Float, blockRot: Float, cx: Float, cy: Float,
                            bdx: Float, bdy: Float, ageMs: Float, inMs: Int, exitR: Float, glow: Float,
                            glyphs: MutableList<GlyphDraw>, boxes: MutableList<BoxDraw>) {
        val tr = track.translation
        val text = line.translation
        if (!tr.enabled || text.isNullOrBlank()) return
        val st = track.style; val an = track.animation
        val k = tr.size
        val (pieces, widths) = layout(text, st, measure, maxEm / k, emphasisOn = false)
        if (pieces.isEmpty()) return
        // Same entry length as the phrase (the typewriter stretches it).
        val fadeIn = if (inMs <= 0) 1f else (ageMs / inMs).coerceIn(0f, 1f)
        val alpha = (minOf(fadeIn, 1f - exitR) * tr.opacity * st.opacity).coerceIn(0f, 1f)
        if (alpha <= .002f) return
        val rows = widths.size
        val lh = st.lineHeight * k                       // in the phrase's em
        val blockW = (widths.maxOrNull() ?: 1f) * k
        val trH = rows * lh
        val centre = (if (tr.above) -1f else 1f) * (blockH / 2f + tr.gap + trH / 2f)
        val c = cos(blockRot); val s = sin(blockRot)
        val tint = (tr.color and 0x00FFFFFF) or (0xFF shl 24)
        for (p in pieces) {
            val gx = p.x * k
            val gy = centre + (p.line - (rows - 1) / 2f) * lh
            val lx = gx * blockScale; val ly = gy * blockScale
            glyphs.add(GlyphDraw(p.ch, cx + (lx * c - ly * s + bdx) * emPx, cy + (lx * s + ly * c + bdy) * emPx,
                emPx * k, blockScale, blockScale, blockRot, alpha, 0f, 0f, 0f, glow,
                ((gx + blockW / 2) / blockW.coerceAtLeast(.01f)).coerceIn(0f, 1f),
                ((gy - centre + trH / 2) / trH.coerceAtLeast(.01f)).coerceIn(0f, 1f), tint))
        }
        if (st.boxOpacity > .001f) {
            for ((ri, rw) in widths.withIndex()) {
                val gy = centre + (ri - (rows - 1) / 2f) * lh
                val w = rw * k
                val bxc = when (st.align) {
                    LyricAlign.LEFT -> -maxEm / 2 + w / 2; LyricAlign.CENTER -> 0f; LyricAlign.RIGHT -> maxEm / 2 - w / 2
                }
                boxes.add(BoxDraw(cx + (bxc * c - gy * s + bdx) * emPx * blockScale,
                    cy + (bxc * s + gy * c + bdy) * emPx * blockScale,
                    (w + .5f * k) * emPx * blockScale, lh * .98f * emPx * blockScale, blockRot, alpha))
            }
        }
    }

    /** Distance helper for tests and the editor (unused by the renderer). */
    fun dist(a: GlyphDraw, b: GlyphDraw) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
}
