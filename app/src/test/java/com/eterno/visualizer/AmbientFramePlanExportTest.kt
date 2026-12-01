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
    @Test fun exportFramePlans() {
        val dir = File("build/ambient-preview").apply { mkdirs() }
        for (art in listOf(AmbientArt.SANTA, AmbientArt.FIREPLACE, AmbientArt.VILLAGE)) {
            val cfg = AmbientConfig.preset(art)
            val frames = JSONArray()
            for (t in doubleArrayOf(0.0, 3.7, 7.5, 11.2)) {
                val u = AmbientMotion.phase(t, cfg.loopSeconds)
                val pose = FloatArray(4); val st = FloatArray(5)
                frames.put(JSONObject().apply {
                    put("t", t)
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
            File(dir, art.name.lowercase() + ".json").writeText(JSONObject().apply {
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
