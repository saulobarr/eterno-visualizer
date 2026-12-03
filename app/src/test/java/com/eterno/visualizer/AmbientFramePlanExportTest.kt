package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Test
import java.io.File

/**
 * Writes the frame plan of each Christmas collection (the app's own motion math
 * for elements, lights and particles at sample times) to
 * app/build/ambient-preview/. tools/ambient/preview.py renders these plans
 * with the same sprites for art review. No assertions: the checks live in
 * AmbientChristmasTest; this only feeds the review tool.
 */
class AmbientFramePlanExportTest {
    /** Spectrum of a synthetic song (bass + chord + kick every 0.5 s) through the app's analyser. */
    private val demoSpectrum: AmbientSpectrumTimeline by lazy {
        val rate = 44_100; val a = AmbientSpectrumAnalyzer(rate)
        val buf = FloatArray(rate / 10); var n = 0L
        repeat(130) { // 13 s
            for (k in buf.indices) {
                val t = (n + k).toDouble() / rate; val beat = t % .5
                val kick = Math.exp(-beat * 18) * Math.sin(2 * Math.PI * (55 + 90 * Math.exp(-beat * 30)) * t)
                val chord = listOf(196.0, 247.0, 294.0, 392.0, 587.0, 1175.0, 2350.0).sumOf { Math.sin(2 * Math.PI * it * t) } / 7
                buf[k] = (.6 * kick + .35 * chord * (.6 + .4 * Math.sin(2 * Math.PI * t / 4)) + .02 * Math.sin(t * 91234.0)).toFloat()
            }
            a.feed(buf, buf.size); n += buf.size
        }
        a.finish()
    }

    private fun bars(cfg: AmbientConfig, t: Double): JSONArray {
        val levels = FloatArray(demoSpectrum.bands)
        if (cfg.barsSource == AmbientBarsSource.AUTO) AmbientBarsAuto.levels(AmbientMotion.phase(t, cfg.loopSeconds), cfg.loopSeconds,
            cfg.barsAutoSpeed, cfg.barsAutoEnergy, cfg.barsAutoBeat, cfg.barsAutoBpm, cfg.barsAutoSeed, levels)
        else demoSpectrum.levels((t * 30).toLong(), levels)
        val n = cfg.barsCount; val out = FloatArray(n)
        if (cfg.barsStyle == AmbientBarsStyle.MIRROR) {
            val half = (n + 1) / 2; val tmp = FloatArray(half)
            AmbientBarsLayout.resample(levels, half, tmp, cfg.barsSensitivity); AmbientBarsLayout.mirror(tmp, half, n, out)
        } else AmbientBarsLayout.resample(levels, n, out, cfg.barsSensitivity)
        return JSONArray(out.map { it.toDouble() })
    }

    @Test fun exportFramePlans() {
        val dir = File("build/ambient-preview").apply { mkdirs() }
        val variants = AmbientArt.values().filter { AmbientConfig.preset(it).layered }.map { it.name.lowercase() to AmbientConfig.preset(it) } +
            ("artist_auto" to AmbientConfig.preset(AmbientArt.ARTIST).copy(barsSource = AmbientBarsSource.AUTO, barsStyle = AmbientBarsStyle.MIRROR))
        for ((fileName, cfg) in variants) {
            val frames = JSONArray()
            for (t in doubleArrayOf(0.0, 3.7, 7.5, 11.2)) {
                val u = AmbientMotion.phase(t, cfg.loopSeconds)
                val pose = FloatArray(4); val st = FloatArray(5)
                frames.put(JSONObject().apply {
                    put("t", t)
                    if (cfg.barsEnabled) put("bars", bars(cfg, t))
                    put("elements", JSONObject().apply { cfg.elements.forEach { e ->
                        AmbientMotion.elementPose(e, u, cfg.loopSeconds, pose)
                        put(e.id, JSONArray(pose.map { it.toDouble() }))
                    } })
                    put("lights", JSONObject().apply { cfg.lights.forEach { l ->
                        put(l.id, JSONArray((0 until l.count).map {
                            AmbientMotion.lightLevel(l.mode, it, l.count, u, cfg.loopSeconds, l.speed, l.seed).toDouble() }))
                    } })
                    put("particles", JSONObject().apply { cfg.particleLayers.forEach { layer ->
                        put(layer.id, JSONArray((0 until layer.density).map {
                            AmbientMotion.particle(layer, it, u, cfg.loopSeconds, st); JSONArray(st.take(4).map { v -> v.toDouble() }) }))
                    } })
                })
            }
            val names = cfg.trackTitles
            val plan = if (cfg.listTop >= 0f) AmbientText.layout(names.size, cfg.listTop * 900f, cfg.listBottom * 900f,
                (cfg.textRight - (if (cfg.listLeft >= 0f) cfg.listLeft else cfg.textLeft)) * 1600f, cfg.trackScale) else null
            File(dir, "$fileName.json").writeText(JSONObject().apply {
                put("config", JSONObject(cfg.json())); put("frames", frames); put("names", JSONArray(names))
                put("demoActive", 2) // review frames show the third song as "now playing"
                if (plan != null) put("listPlan", JSONObject().apply {
                    put("columns", plan.columns); put("rows", plan.rows); put("size", plan.size.toDouble())
                    put("spacing", plan.spacing.toDouble()); put("columnWidth", plan.columnWidth.toDouble())
                    put("shown", plan.shown); put("hidden", plan.hidden)
                })
            }.toString())
        }
    }
}
