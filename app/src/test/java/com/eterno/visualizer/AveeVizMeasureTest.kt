package com.eterno.visualizer

import com.eterno.visualizer.render.DeterministicElementNoise
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class AveeVizMeasureTest {
    private val meter = AveeMeter(timeSeconds = 12f, durationSeconds = 120f, rms = .4f)

    private fun eval(mode: String, a: Float, b: Float, m: AveeMeter = meter) =
        AveeVizMeasure.evaluate(mode, a, b, m, seed = 3)

    @Test fun formulasMatchAvee() {
        assertArrayEquals(floatArrayOf(0f, 0f), eval("Nothing", 5f, 5f), 1e-6f)
        assertArrayEquals(floatArrayOf(2f, 3f), eval("Constant", 2f, 3f), 1e-6f)
        assertArrayEquals(floatArrayOf(.4f * 3.6f, .4f * 3.6f), eval("Beat", 3.6f, 3.6f), 1e-5f)
        // TrackPosition: A * progress (12 s of 120 s).
        assertArrayEquals(floatArrayOf(.7f, 0f), eval("TrackPosition", 7f, 0f), 1e-5f)
        // TotalTime wraps (A*t) % 1.
        assertArrayEquals(floatArrayOf(.2f, .6f), eval("TotalTime", .1f, .05f), 1e-4f)
        assertArrayEquals(floatArrayOf(.8f, .4f), eval("TotalTimeBackward", .1f, .05f), 1e-4f)
    }

    @Test fun trackSetPositionStartsAtMinutesSeconds() {
        // A = 0.10 -> 0:10, B = 2 reached 300 ms later with smoothstep.
        assertEquals(0f, eval("TrackSetPosition", .10f, 2f, meter.at(9.9f))[0], 1e-6f)
        assertEquals(1f, eval("TrackSetPosition", .10f, 2f, meter.at(10.15f))[0], 1e-3f)
        assertEquals(2f, eval("TrackSetPosition", .10f, 2f, meter.at(10.4f))[0], 1e-6f)
    }

    @Test fun beatShakesStopInSilenceAndGrowWithTheBeat() {
        val silent = meter.copy(rms = 0f)
        assertArrayEquals(floatArrayOf(0f, 0f), eval("BeatCamShakeMore", 15f, 2f, silent), 0f)
        assertArrayEquals(floatArrayOf(0f, 0f), eval("BeatCamShakeRotMore", 1f, 1f, silent), 0f)
        var quiet = 0f; var loud = 0f
        for (i in 0 until 200) {
            val t = i * .05f
            quiet += abs(eval("BeatCamShakeMore", 15f, 2f, meter.copy(timeSeconds = t, rms = .1f))[0])
            loud += abs(eval("BeatCamShakeMore", 15f, 2f, meter.copy(timeSeconds = t, rms = .4f))[0])
        }
        assertTrue("loud=$loud quiet=$quiet", loud > quiet * 4f)
    }

    @Test fun constantShakeAmplitudeFollowsMeasuredProfile() {
        // ConstantShake (smooth table, pos std .187): x = noise * A * 0.06.
        val n = 4000
        var sum = 0.0; var sq = 0.0
        for (i in 0 until n) {
            val x = eval("ConstantShake", 1f, 2f, meter.at(i * .037f))[0] / .06f
            sum += x; sq += x * x
        }
        val std = sqrt(sq / n - (sum / n) * (sum / n))
        assertEquals(.187, std, .05)
    }

    @Test fun noiseStdConstantIsMeasured() {
        val n = 20000
        var sq = 0.0
        for (i in 0 until n) {
            val v = DeterministicElementNoise.sample(5, 1, i * 37L, 1f).toDouble()
            sq += v * v
        }
        assertEquals(AveeVizMeasure.NOISE_STD.toDouble(), sqrt(sq / n), .04)
    }

    @Test fun deterministicForAnySeekOrder() {
        val a = eval("ConstantShakeRotMore", .2f, .1f, meter.at(33.3f)).copyOf()
        eval("ConstantShakeRotMore", .2f, .1f, meter.at(1f))
        assertArrayEquals(a, eval("ConstantShakeRotMore", .2f, .1f, meter.at(33.3f)), 0f)
    }

    @Test fun mvarSumsTermsAndFallsBack() {
        assertEquals(.4f * .4f, AveeVizMeasure.mvarFloat("Beat 0.4 1.0", meter, 9f), 1e-6f)
        assertEquals(.4f * .4f + .25f, AveeVizMeasure.mvarFloat("Beat 0.4 1.0;Constant 0.25 0", meter, 9f), 1e-6f)
        assertEquals(9f, AveeVizMeasure.mvarFloat("0.5", meter, 9f), 0f)
        assertEquals(9f, AveeVizMeasure.mvarFloat(null, meter, 9f), 0f)
    }

    private fun node(json: String, type: String = "Image") =
        AveeGraphNode(0, 1, type, true, "PreMulAlpha", JSONObject(json))

    @Test fun transformAddsMeasuresLikeElementMeasureDrawRect() {
        val n = node("""{"position":{"v":"0.5 0.5"},"scale":{"v":"0 1"},"rotation":{"v":90},
            "measureScale":{"v":"","measureWhat":{"v":"TrackPosition"},"A":{"v":7},"B":{"v":0}},
            "MeasurePos":{"v":"","measureWhat":{"v":"Constant"},"A":{"v":0.1},"B":{"v":0.1}}}""")
        val xf = AveeVizMeasure.transform(n, meter, 1080, 1920)
        assertEquals(.7f, xf.scaleX, 1e-5f)      // 0 + 7 * 0.1
        assertEquals(1f, xf.scaleY, 1e-5f)
        assertEquals(.6f, xf.x, 1e-5f)            // portrait: x offset in width units
        assertEquals(.5f + .1f * 1080f / 1920f, xf.y, 1e-5f)
        assertEquals(90f, xf.rotationDeg, 1e-4f)
    }

    @Test fun motionBlurIsZeroWhenTheRectDoesNotMove() {
        val still = node("""{"position":{"v":"0.5 0.5"},"scale":{"v":"1 1"},
            "blurAmountMultiplier":{"v":"Beat 0.01 1.0"},"motionSource":{"v":"EffectTransform"}}""", "MotionBlurEffect")
        assertArrayEquals(floatArrayOf(0f, 0f, 0f, 0f), AveeVizMotionBlur.amounts(still, meter, 540, 960), 1e-6f)
    }

    @Test fun motionBlurFollowsBeatZoom() {
        // Beat scale on the effect rect: scale changes between t-1/30 and t when rms changes,
        // but with a constant meter only the shake moves, so check the manual absolute mode instead.
        val manual = node("""{"position":{"v":"0.5 0.5"},"scale":{"v":"1 1"},"relativeMotionMode":{"v":0},
            "blurAmountMultiplier":{"v":"Beat 0.4 1.0"},
            "motionSource":{"v":"Manual","posBlurAmount":{"v":"Constant 0.5 0.5"},
            "scaleBlurAmount":{"v":"Constant 0.05 0.05"}}}""", "MotionBlurEffect")
        val out = AveeVizMotionBlur.amounts(manual, meter, 540, 960)
        // center (0,0) -> no directional blur; width 0.05*W * (0.4*0.4) / W * 2 = 0.016 radial.
        assertEquals(0f, out[0], 1e-6f); assertEquals(0f, out[1], 1e-6f)
        assertEquals(-.016f, out[2], 1e-5f); assertEquals(.016f, out[3], 1e-5f)
    }

    @Test fun rmsIsTheMeanOverTheBeatRange() {
        val bands = FloatArray(64) { if (it < 13) 1f else 0f }
        assertEquals(1f, AveeVizMeasure.rmsFromBands(bands, 0f, .19f), 1e-6f)
        assertEquals(0f, AveeVizMeasure.rmsFromBands(bands, .5f, 1f), 1e-6f)
    }
}
