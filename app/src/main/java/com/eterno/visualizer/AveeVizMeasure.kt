package com.eterno.visualizer

import com.eterno.visualizer.render.DeterministicElementNoise
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What Avee's Meter reads each frame: media time, track progress and the audio "beat" (RMS). */
internal data class AveeMeter(
    val timeSeconds: Float,
    val durationSeconds: Float,
    /** Avee frameDataRmsValue: the provider's normalized beat-range level, 0..1. */
    val rms: Float,
    val playing: Boolean = true
) {
    val progress: Float get() = AveeVizAnimation.playbackProgress(timeSeconds, durationSeconds)
    fun at(time: Float) = copy(timeSeconds = time)
}

/**
 * Avee v10 "measure" modifiers (MeasurePos / measureScale / measureRot) and
 * "mvarf" values ("Beat 0.4 1.0;TotalTime 0.1 0"), following AVRX 1.1.6
 * (com.daaw.avee.Design.VisualizerDesign measure handler, MeasuredVar,
 * MVariableFloat, Element.measureDrawRect).
 *
 * Differences kept on purpose (preview = MP4, every value is a pure function
 * of media time):
 *  - Avee smooths shakes with the previous frame (Lerp 0.1/0.8) and takes the
 *    motion from motion-capture tables; here shakes are stateless value noise
 *    whose amplitude and oscillation rate were measured from those two tables.
 *  - TotalTimeAndBeat / BeatTriggerAnim / PeakBarIndex accumulate per frame in
 *    Avee; they are approximated (see [evaluate]).
 */
internal object AveeVizMeasure {
    /** Measured from AVRX HandheldMotion presets (normalized 0..1 positions). */
    private class ShakeProfile(val posStd: Float, val rotStd: Float, val crossingsPerCycle: Float)
    private val SMOOTH = ShakeProfile(posStd = .187f, rotStd = .255f, crossingsPerCycle = 8f)
    private val LOTS = ShakeProfile(posStd = .229f, rotStd = .709f, crossingsPerCycle = 14.5f)
    /** Std of DeterministicElementNoise (smoothstep value noise on [-1,1]); measured in AveeVizMeasureTest. */
    internal const val NOISE_STD = .49f

    private fun clamp01(v: Float) = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
    private fun wrap1(v: Float): Float { val r = v - floor(v); return if (r.isFinite()) r else 0f }

    private fun noise(seed: Int, salt: Int, timeSeconds: Float, hz: Float): Float =
        DeterministicElementNoise.sample(seed, salt, (timeSeconds * 1000f).toLong().coerceAtLeast(0L), hz)

    /** One handheld-shake axis: zero-mean, profile std, Avee's (pos-0.5) range. */
    private fun shakeAxis(profile: ShakeProfile, seed: Int, salt: Int, t: Float, speed: Float): Float {
        // getPos((t*0.5*B)%1): one table cycle every 1/(0.5*B) s.
        val hz = (profile.crossingsPerCycle * .5f * speed.coerceAtLeast(0f)).coerceIn(.1f, 4f)
        return noise(seed, salt, t, hz) * (profile.posStd / NOISE_STD)
    }

    private fun shakeRot(profile: ShakeProfile, seed: Int, t: Float, speed: Float): Float {
        val hz = (profile.crossingsPerCycle * .5f * speed.coerceAtLeast(0f)).coerceIn(.1f, 4f)
        return noise(seed, 977, t, hz) * (profile.rotStd / NOISE_STD)
    }

    /** Avee "beat camera" gain: clamp(rms*2.5)^2 while playing. */
    private fun beatGain(m: AveeMeter) = if (m.playing) clamp01(m.rms * 2.5f) else 0f

    /**
     * Value of one measure for the frame, as Avee's handler returns it (x, y).
     * [seed] keeps every element's shake independent.
     */
    fun evaluate(mode: String, a: Float, b: Float, m: AveeMeter, seed: Int, out: FloatArray = FloatArray(2)): FloatArray {
        val t = m.timeSeconds.takeIf { it.isFinite() }?.coerceAtLeast(0f) ?: 0f
        val rms = clamp01(m.rms)
        fun set(x: Float, y: Float): FloatArray { out[0] = if (x.isFinite()) x else 0f; out[1] = if (y.isFinite()) y else 0f; return out }
        return when (mode) {
            "", "Nothing" -> set(0f, 0f)
            "Constant" -> set(a, b)
            "IsPlaying" -> if (m.playing) set(1f, 1f) else set(0f, 0f)
            "Beat" -> set(rms * a, rms * b)
            "TotalTime", "TotalTimeWhenPlaying" -> set(wrap1(a * t), wrap1(b * t))
            "TotalTimeBackward" -> set(1f - wrap1(a * t), 1f - wrap1(b * t))
            "TotalTimeAndBack" -> set(a * sin(t), b * cos(t))
            "TrackPosition" -> set(a * m.progress, b * m.progress)
            // Avee integrates A per second plus 0.1*B*rms per frame; the media-time
            // integral of the A term is exact, the frame-rate dependent beat term is dropped.
            "TotalTimeAndBeat" -> set(a * t, a * t)
            "ConstantShakeMore", "ConstantShake", "BeatCamShakeMore", "BeatCamShakeLess" -> {
                val lots = mode == "ConstantShakeMore" || mode == "BeatCamShakeMore"
                val p = if (lots) LOTS else SMOOTH
                val g = if (mode.startsWith("Beat")) beatGain(m).let { it * it } else 1f
                set(shakeAxis(p, seed, 11, t, b) * a * g * .06f, shakeAxis(p, seed, 23, t, b) * a * g * .06f)
            }
            "BeatRandomShake" -> {
                // Avee: a random unit direction re-picked as the smoothed point reaches it.
                val k = beatGain(m).let { it * it * it }
                val angle = noise(seed, 41, t, 3f) * PI.toFloat() * 2f
                set(cos(angle) * k * a * .025f, sin(angle) * k * a * .025f)
            }
            "ConstantShakeRotMore", "ConstantShakeRotLess", "BeatCamShakeRotMore", "BeatCamShakeRotLess" -> {
                val lots = mode.endsWith("More")
                val p = if (lots) LOTS else SMOOTH
                val g = if (mode.startsWith("Beat")) beatGain(m).let { it * it } else 1f
                val turns = shakeRot(p, seed, t, b) / (2f * PI.toFloat()) * a * .5f * g
                set(turns, turns)
            }
            "TrackSetPosition" -> {
                // MyModLogic.checkTrackPos: A = M.SS start, smoothstep to B over 300 ms.
                val startMs = ((100f * a) % 100f + a.toInt() * 60f) * 1000f
                val nowMs = t * 1000f
                when {
                    nowMs < startMs -> set(0f, 0f)
                    nowMs >= startMs + 300f -> set(b, b)
                    else -> { val f = (nowMs - startMs) / 300f; val v = f * f * (3f - 2f * f) * b; set(v, v) }
                }
            }
            // Stateful/peak-tracking modes: no stable media-time equivalent yet.
            else -> set(0f, 0f)
        }
    }

    internal data class Term(val mode: String, val a: Float, val b: Float)

    /** "Beat 0.4 1.0;Constant 0.1 0.1" -> terms. Malformed parts are skipped (Avee does the same). */
    fun parseMvar(raw: String?): List<Term> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(';').mapNotNull { part ->
            val tokens = part.trim().split(Regex("\\s+"))
            if (tokens.size < 3) return@mapNotNull null
            val a = tokens[1].toFloatOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
            val b = tokens[2].toFloatOrNull()?.takeIf { it.isFinite() } ?: return@mapNotNull null
            Term(tokens[0], a, b)
        }
    }

    /** Sum of the terms' x (MVariableFloat.getValueAsFloat); [default] when nothing parses. */
    fun mvarFloat(raw: String?, m: AveeMeter, default: Float, seed: Int = 0): Float {
        val terms = parseMvar(raw)
        if (terms.isEmpty()) return default
        val tmp = FloatArray(2)
        var sum = 0f
        for (term in terms) sum += evaluate(term.mode, term.a, term.b, m, seed, tmp)[0]
        return sum
    }

    fun mvarVec(raw: String?, m: AveeMeter, defaultX: Float, defaultY: Float, seed: Int = 0): FloatArray {
        val terms = parseMvar(raw)
        if (terms.isEmpty()) return floatArrayOf(defaultX, defaultY)
        val tmp = FloatArray(2)
        var x = 0f; var y = 0f
        for (term in terms) { evaluate(term.mode, term.a, term.b, m, seed, tmp); x += tmp[0]; y += tmp[1] }
        return floatArrayOf(x, y)
    }

    /** A node's MeasurePos / measureScale / measureRot child: {measureWhat, A, B}. */
    fun nodeMeasure(node: AveeGraphNode, key: String, m: AveeMeter, out: FloatArray = FloatArray(2)): FloatArray {
        val child = node.rawProperty(key)
        val mode = child?.optJSONObject("measureWhat")?.optString("v").orEmpty()
        if (mode.isEmpty() || mode == "Nothing") { out[0] = 0f; out[1] = 0f; return out }
        val a = child?.optJSONObject("A")?.optDouble("v", 0.0)?.toFloat() ?: 0f
        val b = child?.optJSONObject("B")?.optDouble("v", 0.0)?.toFloat() ?: 0f
        return evaluate(mode, a, b, m, seedOf(node) + key.hashCode(), out)
    }

    fun seedOf(node: AveeGraphNode): Int = node.compositionIndex * 7919 + node.elementIndex * 104729 + 17

    /**
     * Element.measureDrawRect + measureDrawRot in this app's image/effect
     * convention: position in 0..1 (y down), scale as fraction of the
     * width/height, rotation in degrees.
     */
    internal data class Transform(val x: Float, val y: Float, val scaleX: Float, val scaleY: Float, val rotationDeg: Float)

    fun transform(node: AveeGraphNode, m: AveeMeter, width: Int, height: Int, baseScaleX: Float = 1f, baseScaleY: Float = 1f): Transform {
        val base = AveeVizAnimation.pair(node.propertyValue("position"), .5f, .5f)
        val scale = AveeVizAnimation.pair(node.propertyValue("scale"), baseScaleX, baseScaleY)
        val w = max(width, 1).toFloat(); val h = max(height, 1).toFloat()
        val minSide = min(w, h)
        val pos = nodeMeasure(node, "MeasurePos", m)
        val px = base[0] + pos[0] * minSide / w
        val py = base[1] + pos[1] * minSide / h
        val sc = nodeMeasure(node, "measureScale", m)
        val sx = scale[0] + sc[0]
        val sy = scale[1] + sc[1]
        val rot = nodeMeasure(node, "measureRot", m)
        val degrees = (node.propertyValue("rotation")?.toFloatOrNull()?.takeIf { it.isFinite() } ?: 0f) + rot[0] * 360f
        return Transform(px, py, sx, sy, degrees % 360f)
    }

    /**
     * Avee's frame RMS for the Beat measures: the AudioProvider's mean
     * normalized level over its beat range (beatRangeBarFirst..Last).
     */
    fun rmsFromBands(bands: FloatArray, first: Float, last: Float): Float {
        if (bands.isEmpty()) return 0f
        val n = bands.size
        val i0 = (first.coerceIn(0f, 1f) * n).toInt().coerceIn(0, n - 1)
        val i1 = (max(first + .01f, last).coerceIn(0f, 1f) * n).toInt().coerceIn(i0, n - 1)
        var sum = 0f
        for (i in i0..i1) sum += clamp01(bands[i])
        return sum / (i1 - i0 + 1)
    }

    fun length(x: Float, y: Float) = sqrt(x * x + y * y)
}

/**
 * AVRX MotionBlurEffectElement: the blur follows how the effect's rect moved
 * since the previous frame. Avee keeps that delta in fields; here both rects
 * are evaluated at media times t and t - [FRAME_SECONDS], so the result is
 * the same for preview and export at any seek order.
 */
internal object AveeVizMotionBlur {
    /** Avee measures the delta per rendered frame; the reference frame is 30 fps (export default). */
    const val FRAME_SECONDS = 1f / 30f

    private class Rect(val cx: Float, val cy: Float, val w: Float, val h: Float)

    private fun effectRect(node: AveeGraphNode, m: AveeMeter, width: Int, height: Int): Rect {
        val xf = AveeVizMeasure.transform(node, m, width, height)
        return Rect(xf.x * width, xf.y * height, xf.scaleX * width, xf.scaleY * height)
    }

    /** measureDrawRectVar(posBlurAmount, scaleBlurAmount) of the "Manual" motion source. */
    private fun manualRect(node: AveeGraphNode, m: AveeMeter, width: Int, height: Int): Rect {
        val source = node.rawProperty("motionSource")
        val seed = AveeVizMeasure.seedOf(node)
        val pos = AveeVizMeasure.mvarVec(source?.optJSONObject("posBlurAmount")?.optString("v"), m, .5f, .5f, seed)
        val size = AveeVizMeasure.mvarVec(source?.optJSONObject("scaleBlurAmount")?.optString("v"), m, 0f, 0f, seed)
        val minSide = kotlin.math.min(width, height).toFloat()
        return Rect(.5f * minSide - pos[0] * minSide, .5f * minSide - pos[1] * minSide,
            size[0] * width, size[1] * height)
    }

    /** [posAmount.x, posAmount.y, scaleAmount.x, scaleAmount.y] as Avee sets the uniforms. */
    fun amounts(node: AveeGraphNode, m: AveeMeter, width: Int, height: Int): FloatArray {
        val w = kotlin.math.max(width, 1).toFloat(); val h = kotlin.math.max(height, 1).toFloat()
        val manual = node.propertyValue("motionSource") == "Manual"
        val relative = !manual || node.propertyValue("relativeMotionMode") != "0"
        val rect = { mm: AveeMeter -> if (manual) manualRect(node, mm, width, height) else effectRect(node, mm, width, height) }
        val now = rect(m)
        val dx: Float; val dy: Float; val dw: Float; val dh: Float
        if (relative) {
            val before = rect(m.at(m.timeSeconds - FRAME_SECONDS))
            dx = before.cx - now.cx; dy = before.cy - now.cy
            dw = before.w - now.w; dh = before.h - now.h
        } else { dx = now.cx; dy = now.cy; dw = now.w; dh = now.h }
        val amount = AveeVizMeasure.mvarFloat(node.propertyValue("blurAmountMultiplier"), m, 1f, AveeVizMeasure.seedOf(node))
        var px = dx * amount / w; var py = dy * amount / h
        val len = AveeVizMeasure.length(px, py)
        if (len > 4f) { px = px / len * 4f; py = py / len * 4f }
        val sx = dw * amount / w; val sy = dh * amount / h
        val out = floatArrayOf(-px * 2f, py * 2f, -sx * 2f, sy * 2f)
        for (i in out.indices) if (!out[i].isFinite()) out[i] = 0f
        return out
    }
}
