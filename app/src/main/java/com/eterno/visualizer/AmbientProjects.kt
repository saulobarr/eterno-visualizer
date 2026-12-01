package com.eterno.visualizer

import org.json.JSONObject
import java.io.File

internal data class AmbientProject(val id: String, val name: String, val updatedAt: Long, val config: AmbientConfig)

/**
 * Ambient Studio projects saved on the phone, one JSON file each, written atomically
 * (temp file + rename) so an interrupted save never corrupts a project.
 * New projects are named "Eterno 00", "Eterno 01", …
 */
internal class AmbientProjectStore(private val dir: File) {
    init { dir.mkdirs() }

    fun list(): List<AmbientProject> = (dir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray())
        .mapNotNull { read(it) }.sortedByDescending { it.updatedAt }

    fun load(id: String): AmbientProject? = read(File(dir, safe(id) + ".json"))

    fun save(p: AmbientProject) {
        val out = File(dir, safe(p.id) + ".json")
        val tmp = File(dir, safe(p.id) + ".tmp")
        tmp.writeText(JSONObject().apply {
            put("format", 1); put("id", p.id); put("name", p.name); put("updatedAt", p.updatedAt)
            put("config", JSONObject(p.config.json()))
        }.toString())
        if (!tmp.renameTo(out)) { out.delete(); check(tmp.renameTo(out)) { "Não foi possível salvar o projeto" } }
    }

    fun delete(id: String) { File(dir, safe(id) + ".json").delete() }

    fun create(config: AmbientConfig, now: Long): AmbientProject {
        val names = list().map { it.name }
        val p = AmbientProject("p$now", nextName(names), now, config)
        save(p); return p
    }

    fun duplicate(id: String, now: Long): AmbientProject? {
        val src = load(id) ?: return null
        val p = AmbientProject("p$now", src.name + " cópia", now, src.config)
        save(p); return p
    }

    /** One-time migration of the single draft used before projects existed. */
    fun migrateDraft(draftJson: String?, now: Long): AmbientProject? {
        if (draftJson.isNullOrBlank() || list().isNotEmpty()) return null
        return create(AmbientConfig.fromJson(draftJson), now)
    }

    private fun read(f: File): AmbientProject? = runCatching {
        val j = JSONObject(f.readText())
        AmbientProject(j.getString("id"), j.optString("name").ifBlank { "Eterno" }.take(60),
            j.optLong("updatedAt", f.lastModified()), AmbientConfig.fromJson(j.optJSONObject("config")?.toString()))
    }.getOrNull()

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.take(40).ifBlank { "p" }

    companion object {
        /** Smallest free "Eterno NN" (two digits, then three after 99). */
        fun nextName(taken: Collection<String>): String {
            var n = 0
            while ("Eterno %02d".format(n) in taken) n++
            return "Eterno %02d".format(n)
        }
    }
}
