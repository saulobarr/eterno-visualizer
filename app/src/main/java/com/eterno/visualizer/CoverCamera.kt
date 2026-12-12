package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.cos
import kotlin.math.sin

/** Continuous cinema camera moves (1.33.0). */
enum class CoverCameraMove(val label: String, val subtitle: String) {
    OFF("Desligada", "Sem câmera de cinema"),
    PUSH("Aproximação", "Avança devagar em cada trecho e corta de volta na mudança, como numa edição"),
    ORBIT("Órbita 3D", "Gira devagar em volta da capa; o fundo corre para o outro lado"),
    CRANE("Grua", "Sobe e desce devagar, inclinando para continuar olhando a capa"),
    DRONE("Drone", "Voo lento para frente, com curvas suaves e a câmera inclinando na curva"),
    CUTS("Cortes no beat", "Um enquadramento novo a cada compasso (ou mais), como cortes de edição")
}

/**
 * The cut times of [CoverCameraMove.CUTS]: every [bars]-th downbeat of the track.
 * Built once when the analysis or the setting changes, never per frame.
 */
internal class CoverCameraCuts(val timesUs: LongArray) {
    companion object {
        val EMPTY = CoverCameraCuts(LongArray(0))
        val BAR_CHOICES = intArrayOf(1, 2, 4, 8)

        fun build(bus: MusicEventBus?, bars: Int): CoverCameraCuts {
            if (bus == null) return EMPTY
            val n = bars.coerceIn(1, 8)
            val count = bus.count(MusicEventKind.DOWNBEAT)
            if (count == 0) return EMPTY
            val kept = (0 until count).filter { it % n == 0 }
            return CoverCameraCuts(LongArray(kept.size) { bus.timeOf(MusicEventKind.DOWNBEAT, kept[it]) })
        }
    }
}

/**
 * Cinema camera (1.33.0): a slow move that keeps the cover framed while the
 * background, further away, travels more (parallax). Pure function of the media
 * time, the analysed sections and the downbeats: the preview and the MP4 agree.
 *
 * out (SIZE): cover x, y (frame-height units), roll (rad), zoom (fraction),
 * cover yaw, pitch (rad), then background x, y, roll, zoom.
 */
internal object CoverCamera {
    const val SIZE = 10
    /** Longest stretch one push lasts before a cut, at the slowest speed. */
    const val MAX_PUSH_SEC = 14f
    /** Cut length when there are no downbeats (no analysis yet). */
    const val FALLBACK_CUT_SEC = 4f
    private const val TAU = 2f * PI.toFloat()

    /** One cycle every 16 s (slowest) to 5 s (fastest). */
    fun cycleSec(speed: Float) = 16f - 11f * speed.coerceIn(0f, 1f)

    /**
     * Constant extra zoom of the background so its own camera travel, roll and pull-back
     * never reveal the frame edge (the mirrored seam of the background media). Constant,
     * so the framing doesn't breathe with the move.
     */
    fun bgGuard(c: CoverStageControls, aspect: Float): Float {
        if (c.cameraMove == CoverCameraMove.OFF || c.cameraAmount <= 0f) return 1f
        val a = c.cameraAmount.coerceIn(0f, 1f)
        val far = .35f + 1.65f * c.cameraDepth.coerceIn(0f, 1f)
        val asp = aspect.coerceIn(.3f, 3f)
        val travel = .06f * a * far
        val roll = .02f * a
        val deficit = .02f * a
        return 1f + 2f * max(travel / asp, travel) * 1.1f + roll * (asp + 1f / asp) * .5f + deficit
    }

    /** [scratch] holds at least one float owned by the caller (no state shared between renderers). */
    fun evaluate(c: CoverStageControls, timeUs: Long, sections: SectionMap, cuts: CoverCameraCuts,
                 out: FloatArray, scratch: FloatArray) {
        out.fill(0f, 0, SIZE)
        if (c.cameraMove == CoverCameraMove.OFF || c.cameraAmount <= 0f) return
        val a = c.cameraAmount.coerceIn(0f, 1f)
        val depth = c.cameraDepth.coerceIn(0f, 1f)
        val t = timeUs.coerceAtLeast(0L) / 1_000_000f
        val w = TAU * t / cycleSec(c.cameraSpeed)
        // The far layer travels more as the depth goes up; the cover stays the subject.
        val far = .35f + 1.65f * depth
        when (c.cameraMove) {
            CoverCameraMove.OFF -> Unit
            CoverCameraMove.PUSH -> {
                val seg = pushSegment(c, timeUs, sections, scratch)
                val p = scratch[0]
                // Every stretch pushes in from the wide shot; the side flips at each cut.
                val side = if (seg % 2 == 0) 1f else -1f
                val k = p
                val z = .18f * a * k
                out[3] = z * (1f + .6f * depth)
                out[9] = z * (1f - .45f * depth)
                out[0] = side * .010f * a * p
                out[4] = side * .10f * a * depth * (p - .5f)
                out[6] = -side * .030f * a * far * p
            }
            CoverCameraMove.ORBIT -> {
                val s = sin(w); val q = cos(w)
                out[4] = .38f * a * (.45f + .55f * depth) * s
                out[5] = .06f * a * cos(w * .5f)
                out[0] = .012f * a * s
                out[3] = .025f * a * q
                out[6] = -.050f * a * far * s
                out[9] = .02f * a * q
            }
            CoverCameraMove.CRANE -> {
                val s = sin(w)
                out[1] = .014f * a * s
                out[5] = -.26f * a * (.45f + .55f * depth) * s
                out[3] = .03f * a * (.5f + .5f * cos(w))
                out[7] = -.045f * a * far * s
                out[9] = .04f * a * (.5f + .5f * cos(w))
            }
            CoverCameraMove.DRONE -> {
                val turn = sin(w * .7f)
                val fly = .5f - .5f * cos(w * .5f)
                out[3] = .10f * a * fly
                out[9] = .06f * a * fly
                out[4] = .22f * a * (.45f + .55f * depth) * turn
                out[5] = .07f * a * sin(w * .4f + 1f)
                out[2] = .035f * a * sin(w * .7f + .8f)
                out[8] = out[2] * .6f
                out[0] = .008f * a * turn
                out[6] = -.045f * a * far * turn
            }
            CoverCameraMove.CUTS -> {
                val shot = cutShot(cuts, timeUs, scratch)
                val p = scratch[0]
                val h1 = hash(shot, 3) * 2f - 1f
                val h2 = hash(shot, 5) * 2f - 1f
                val h3 = hash(shot, 7) * 2f - 1f
                // Shot 0 is the wide framing; the others pick a closer, angled one.
                val close = if (shot == 0) 0f else .35f + .65f * hash(shot, 11)
                val z = a * (.20f * close + .035f * p)
                out[3] = z * (1f + .5f * depth)
                out[9] = z * (1f - .4f * depth)
                out[0] = .020f * a * h1 * close
                out[1] = .012f * a * h2 * close
                out[2] = .030f * a * h3 * close
                out[4] = .30f * a * depth * h2 * close
                out[5] = .14f * a * depth * h1 * close
                out[6] = -.05f * a * far * h1 * close - .010f * a * far * p
                out[8] = out[2] * .5f
            }
        }
    }

    /**
     * Index of the push stretch at [timeUs] and its progress (0..1) in [out][0].
     * Stretches are the analysed sections, split evenly when longer than the
     * speed allows; without a section map, the whole track is split the same way.
     */
    fun pushSegment(c: CoverStageControls, timeUs: Long, sections: SectionMap, out: FloatArray): Int {
        val maxUs = ((MAX_PUSH_SEC - 8f * c.cameraSpeed.coerceIn(0f, 1f)) * 1_000_000f).toLong()
        val b = sections.boundariesUs
        val t = timeUs.coerceAtLeast(0L)
        val i = MusicEventBus.floor(b, t)
        val start = if (i < 0) 0L else b[i]
        // Stretches before this section, each split the same way (stable indices).
        var index = 0
        var prev = 0L
        for (j in 0..i) {
            index += parts(b[j] - prev, maxUs)
            prev = b[j]
        }
        val openEnded = i + 1 >= b.size
        val n = if (openEnded) Int.MAX_VALUE else parts(b[i + 1] - start, maxUs)
        val partUs = (if (openEnded) maxUs else (b[i + 1] - start) / n).coerceAtLeast(1L)
        val into = (t - start).coerceAtLeast(0L)
        val k = (into / partUs).coerceAtMost((n - 1).toLong()).toInt()
        out[0] = ((into - k * partUs).toFloat() / partUs).coerceIn(0f, 1f)
        return index + k
    }

    private fun parts(lenUs: Long, maxUs: Long): Int =
        if (lenUs <= 0L) 0 else ((lenUs + maxUs - 1) / maxUs).toInt().coerceAtLeast(1)

    /** Shot index at [timeUs] (0 before the first cut) and its progress (0..1) in [out][0]. */
    fun cutShot(cuts: CoverCameraCuts, timeUs: Long, out: FloatArray): Int {
        val times = cuts.timesUs
        if (times.isEmpty()) {
            val lenUs = (FALLBACK_CUT_SEC * 1_000_000f).toLong()
            val k = (timeUs.coerceAtLeast(0L) / lenUs).toInt()
            out[0] = ((timeUs.coerceAtLeast(0L) - k * lenUs).toFloat() / lenUs).coerceIn(0f, 1f)
            return k
        }
        val i = MusicEventBus.floor(times, timeUs)
        val start = if (i < 0) 0L else times[i]
        val end = if (i + 1 < times.size) times[i + 1]
            else start + (if (i >= 1) times[i] - times[i - 1] else (FALLBACK_CUT_SEC * 1_000_000f).toLong())
        out[0] = ((timeUs - start).toFloat() / (end - start).coerceAtLeast(1L)).coerceIn(0f, 1f)
        return i + 1
    }

    /** Deterministic 0..1 per (index, salt). */
    private fun hash(index: Int, salt: Int): Float {
        var h = index * 0x27d4eb2d + salt * 0x165667b1
        h = (h xor (h ushr 15)) * 0x2c1b3c6d
        h = (h xor (h ushr 12)) * 0x297a2d39
        h = h xor (h ushr 15)
        return (h ushr 8) / 16777216f
    }
}
