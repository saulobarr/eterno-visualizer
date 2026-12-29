package com.eterno.visualizer

import org.json.JSONArray
import org.json.JSONObject

/**
 * Settings-only backup (format v1). Songs are not embedded and the audio SAF
 * URI is dropped (only its name travels); image references inside the
 * settings JSON travel as-is, so they only resolve again in the same package.
 * The complete backup with embedded media is [StudioCompleteBackup] (v2).
 */
internal data class StudioBackupEntry(
    val name: String,
    val settingsJson: String,
    val audioName: String?
)

internal object StudioBackupFormat {
    private const val TYPE = "eterno-workspace-backup"
    const val MAX_BYTES = 4_000_000
    const val MAX_ITEMS = 60
    private const val MAX_SNAPSHOT_CHARS = 180_000

    fun encode(entries: List<StudioBackupEntry>): String {
        require(entries.size in 1..MAX_ITEMS) { "Não há projetos válidos para exportar." }
        val body = JSONObject().apply {
            put("format", TYPE)
            put("version", 1)
            put("createdAt", System.currentTimeMillis())
            put("notice", "Somente configurações. Músicas devem ser vinculadas novamente.")
            put("projects", JSONArray().apply {
                entries.forEach { project ->
                    val snapshot = parseSnapshot(project.settingsJson)
                    put(JSONObject().apply {
                        put("name", StudioProjectLibrary.normalizeName(project.name))
                        put("audioName", project.audioName ?: "")
                        put("settings", snapshot)
                    })
                }
            })
        }.toString()
        require(body.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) {
            "Backup excedeu o limite de 4 MB."
        }
        return body
    }

    fun decode(raw: String): List<StudioBackupEntry> {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) {
            "Arquivo muito grande para ser um backup do Eterno."
        }
        val root = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw IllegalArgumentException("Arquivo JSON inválido.")
        }
        require(root.optString("format") == TYPE && root.optInt("version", -1) == 1) {
            "Formato de backup não reconhecido."
        }
        val array = root.optJSONArray("projects")
            ?: throw IllegalArgumentException("O backup não contém uma lista de projetos.")
        require(array.length() in 1..MAX_ITEMS) { "Quantidade de projetos inválida." }
        return (0 until array.length()).map { i ->
            val item = array.optJSONObject(i)
                ?: throw IllegalArgumentException("Entrada $i inválida.")
            val snapshot = item.optJSONObject("settings")
                ?: throw IllegalArgumentException("Projeto sem configurações.")
            val serialized = snapshot.toString()
            parseSnapshot(serialized)
            StudioBackupEntry(
                name = StudioProjectLibrary.normalizeName(item.optString("name")),
                settingsJson = serialized,
                audioName = item.optString("audioName").takeIf { it.isNotBlank() }
                    ?.take(96)
            )
        }
    }

    internal fun parseSnapshot(raw: String): JSONObject {
        require(raw.length in 2..MAX_SNAPSHOT_CHARS) {
            "Configurações grandes demais ou vazias."
        }
        val obj = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw IllegalArgumentException("Configurações do projeto inválidas.")
        }
        require(obj.optInt("version", -1) == 3) {
            "Versão das configurações não suportada."
        }
        require(obj.has("scene") && obj.has("palette") && obj.has("layers")
                && obj.has("drawOrder")) {
            "Projeto incompleto: faltam camadas ou cena."
        }
        return obj
    }
}
