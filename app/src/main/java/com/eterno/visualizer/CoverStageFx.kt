package com.eterno.visualizer

import kotlin.math.exp

/**
 * Travel backgrounds (1.48.0): hyperspace stars, a neon tunnel and a laser show behind the
 * cover (or the Shorts card). Grouped: CoverStageControls is at the JVM constructor limit,
 * and later stage effects join this group.
 */
data class CoverStageFx(
    /** Star streaks rushing out of the cover, like a jump to light speed (0 = off). */
    val hyperspace: Float = 0f,
    /** Neon frames flying out of the cover, like a tunnel (0 = off). */
    val tunnel: Float = 0f,
    /** Laser beams sweeping from the bottom of the frame (0 = off). */
    val lasers: Float = 0f,
    /** How much each analysed kick pushes the journey forward (0 = steady speed). */
    val warpKick: Float = .55f,
    /** Base speed of the journey (0..1). */
    val warpSpeed: Float = .40f,
    // 1.49.0 engagement stickers (CoverStickers).
    /** "Ative o som" badge in the first seconds. */
    val soundBadge: Boolean = false,
    val soundText: String = CoverStickers.Language.PT.sound,
    /** Seconds the sound badge stays. */
    val soundSec: Float = 3.5f,
    /** Question bubble that asks for a comment. */
    val askEnabled: Boolean = false,
    val askText: String = CoverStickers.Language.PT.ask,
    /** Media second it pops in. */
    val askAt: Float = 4f,
    /** Seconds between appearances, 0 = once. */
    val askEvery: Float = 0f,
    /** Height of the bubble (frame fraction from the top). */
    val askY: Float = .70f,
    val stickerColorHex: String = "#FF3D7A",
    // 1.51.0 "Agora tocando / A seguir" toast (CoverNowPlaying), from the track list.
    val nowPlaying: Boolean = false,
    /** Also announce the next track a few seconds before it starts. */
    val nowNext: Boolean = true,
    /** Seconds each card stays. */
    val nowSec: Float = 5f,
    /** Card centre (frame fraction from the top). */
    val nowY: Float = .80f,
    val nowLabel: String = "AGORA TOCANDO",
    val nextLabel: String = "A SEGUIR",
) {
    val on: Boolean get() = hyperspace > 0f || tunnel > 0f || lasers > 0f
    val stickersOn: Boolean get() = soundBadge || askEnabled

    fun sanitized() = copy(
        hyperspace = hyperspace.unitOr(0f), tunnel = tunnel.unitOr(0f), lasers = lasers.unitOr(0f),
        warpKick = warpKick.unitOr(.55f), warpSpeed = warpSpeed.unitOr(.40f),
        soundText = soundText.oneLine(), soundSec = CoverStickers.soundLength(this),
        askText = askText.oneLine(), askAt = if (askAt.isFinite()) askAt.coerceIn(0f, CoverStickers.MAX_AT) else 4f,
        stickerColorHex = StudioHex.safe(stickerColorHex, "#FF3D7A"),
        askEvery = CoverStickers.period(this), askY = if (askY.isFinite()) askY.coerceIn(.08f, .92f) else .70f,
        nowSec = CoverNowPlaying.length(this), nowY = if (nowY.isFinite()) nowY.coerceIn(.10f, .92f) else .80f,
        nowLabel = nowLabel.label(), nextLabel = nextLabel.label(),
    )

    private fun String.label() = replace('\n', ' ').replace('\r', ' ').take(CoverNowPlaying.MAX_LABEL)

    private fun String.oneLine() = replace('\n', ' ').replace('\r', ' ').take(CoverStickers.MAX_TEXT)

    private fun Float.unitOr(fallback: Float) = if (isFinite()) coerceIn(0f, 1f) else fallback
}

/**
 * The laser show's beams at a media time (1.48.0): two fans of four from under the frame,
 * crossing towards the middle and sweeping slowly. Same for every pixel, so the CPU works
 * them out once per frame for the shader's uLaser[8]: direction x, y, origin x, hue.
 */
internal object CoverLasers {
    const val BEAMS = 8

    fun beams(aspect: Float, timeSec: Float, out: FloatArray) {
        val t = timeSec.toDouble()
        for (i in 0 until BEAMS) {
            val side = if (i < 4) -1.0 else 1.0
            val k = (i % 4).toDouble()
            // Narrow frames (Shorts) open less, so every beam stays on screen.
            val spread = if (aspect < 1f) .55 else 1.0
            val ang = Math.PI / 2 + side * (.18 + .20 * k) * spread + .30 * spread * kotlin.math.sin(t * (.45 + .07 * k) + i * 1.9)
            out[i * 4] = kotlin.math.cos(ang).toFloat()
            out[i * 4 + 1] = kotlin.math.sin(ang).toFloat()
            out[i * 4 + 2] = (side * aspect * .40).toFloat()
            val h = i * .21 + t * .03
            out[i * 4 + 3] = (h - kotlin.math.floor(h)).toFloat()
        }
    }
}

/**
 * The journey of the travel backgrounds: a distance that grows with media time and surges
 * on every analysed kick and drop, never going back. Built once per analysis (the kick list),
 * then read at any media time: the preview and the MP4 reach the same distance at the same
 * moment, whatever the frame rate or the frames before.
 */
internal class CoverWarp private constructor(
    private val times: LongArray,
    private val gains: FloatArray,
    /** prefix[i] = sum of gains[0 until i]. */
    private val prefix: DoubleArray,
) {
    /**
     * Distance at [timeUs] in journey units: [speed] units per second plus, for each event
     * before it, `push * gain * (1 - exp(-age / tau))` (a surge that eases in, so the
     * distance never jumps). Wrapped to 0..[WRAP) for the shader (every frequency the
     * shader uses is a whole number per unit, so the wrap is invisible).
     */
    fun distance(timeUs: Long, speed: Float, push: Float): Float {
        val t = timeUs.coerceAtLeast(0L)
        var d = t / 1_000_000.0 * speed
        if (push > 0f && times.isNotEmpty()) {
            val n = upperBound(t)
            d += push * prefix[n]
            // Recent events have not finished their surge yet.
            var i = n - 1
            val oldest = t - (TAU_SEC * 8.0 * 1_000_000.0).toLong()
            while (i >= 0 && times[i] >= oldest) {
                val age = (t - times[i]) / 1_000_000.0
                d -= push * gains[i] * exp(-age / TAU_SEC)
                i--
            }
        }
        return (d % WRAP).toFloat()
    }

    /** Number of events at or before [t]. */
    private fun upperBound(t: Long): Int {
        var lo = 0
        var hi = times.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (times[mid] <= t) lo = mid + 1 else hi = mid
        }
        return lo
    }

    companion object {
        /** Surge time constant (seconds). */
        const val TAU_SEC = .16
        /** Distance wrap: a whole number of every shader frequency. */
        const val WRAP = 16.0
        /** A drop pushes like this many strong kicks. */
        const val DROP_GAIN = 4f
        val EMPTY = CoverWarp(LongArray(0), FloatArray(0), DoubleArray(1))

        /** Speed in units per second for the slider (0..1). */
        fun speed(fx: CoverStageFx): Float = .12f + .55f * fx.warpSpeed.coerceIn(0f, 1f)

        /** Push per kick (units) for the slider (0..1). */
        fun push(fx: CoverStageFx): Float = .45f * fx.warpKick.coerceIn(0f, 1f)

        /** Kicks (gain .4..1 by strength) and drops, merged in time order. */
        fun from(bus: MusicEventBus): CoverWarp = build(
            LongArray(bus.count(MusicEventKind.KICK)) { bus.timeOf(MusicEventKind.KICK, it) },
            FloatArray(bus.count(MusicEventKind.KICK)) { bus.strengthOf(MusicEventKind.KICK, it) },
            LongArray(bus.count(MusicEventKind.DROP)) { bus.timeOf(MusicEventKind.DROP, it) },
        )

        fun build(kickUs: LongArray, kickStrength: FloatArray, dropUs: LongArray): CoverWarp {
            val n = kickUs.size + dropUs.size
            if (n == 0) return EMPTY
            val order = (0 until n).sortedWith(compareBy({ if (it < kickUs.size) kickUs[it] else dropUs[it - kickUs.size] }, { it }))
            val t = LongArray(n)
            val g = FloatArray(n)
            order.forEachIndexed { k, i ->
                if (i < kickUs.size) {
                    t[k] = kickUs[i]
                    val s = kickStrength.getOrElse(i) { 1f }
                    g[k] = .40f + .60f * (if (s.isFinite()) s.coerceIn(0f, 1f) else 1f)
                } else {
                    t[k] = dropUs[i - kickUs.size]
                    g[k] = DROP_GAIN
                }
            }
            val p = DoubleArray(n + 1)
            for (i in 0 until n) p[i + 1] = p[i] + g[i]
            return CoverWarp(t, g, p)
        }
    }
}
