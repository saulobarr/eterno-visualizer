package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Multiple isolated visual projects. Existing 5.3 active_visual stays untouched.
 * Audio files are referenced by a persisted SAF document URI; they are not copied.
 */
internal data class StudioProject(
    val id: String,
    val name: String,
    val updatedAt: Long,
    val scene: StudioScene,
    val audioUri: String? = null,
    val audioName: String? = null,
    /** Phase 3 library status: when the last MP4 of this project finished (0 = draft). */
    val exportedAt: Long = 0L
)

internal data class StudioProjectDocument(
    val project: StudioProject,
    val settings: VisualizerSettings
)

internal object StudioProjectLibrary {
    private const val PREFS = "eterno_workspace_v1"
    private const val INDEX = "project_index"
    private const val MIGRATED = "legacy_migrated"
    private const val SNAPSHOT_PREFIX = "snapshot_"
    private const val MAX_PROJECTS = 60

    fun normalizeName(raw: String, fallback: String = "Sem título"): String =
        raw.trim().replace(Regex("\\s+"), " ").take(48).ifBlank { fallback }

    /**
     * A stored song reference is either a persisted SAF document URI picked by
     * the user, or a file restored from a complete backup into the private
     * backup_media folder. Anything else is dropped, never trusted.
     */
    internal fun isStoredAudioUri(raw: String?): Boolean =
        raw != null && (raw.startsWith("content://") ||
            (raw.startsWith("file://") && raw.contains("/" +
                StudioMediaFiles.BACKUP_MEDIA_DIR + "/")))

    private fun preferences(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun parseIndex(raw: String?): List<StudioProject> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList<StudioProject> {
                for (i in 0 until minOf(array.length(), MAX_PROJECTS)) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (!id.matches(Regex("[a-fA-F0-9-]{36}")) || any { it.id == id }) continue
                    add(StudioProject(
                        id = id,
                        name = normalizeName(obj.optString("name")),
                        updatedAt = obj.optLong("updatedAt").coerceAtLeast(0L),
                        scene = runCatching { enumValueOf<StudioScene>(obj.optString("scene")) }
                            .getOrDefault(StudioScene.CLASSIC),
                        audioUri = obj.optString("audioUri").takeIf { isStoredAudioUri(it) },
                        audioName = obj.optString("audioName").takeIf { it.isNotBlank() }?.take(96),
                        exportedAt = obj.optLong("exportedAt").coerceAtLeast(0L)
                    ))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeIndex(projects: List<StudioProject>): String =
        JSONArray().apply {
            projects.take(MAX_PROJECTS).forEach { item ->
                put(JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("updatedAt", item.updatedAt)
                    put("scene", item.scene.name)
                    put("audioUri", item.audioUri ?: "")
                    put("audioName", item.audioName ?: "")
                    put("exportedAt", item.exportedAt)
                })
            }
        }.toString()

    fun list(context: Context): List<StudioProject> =
        parseIndex(preferences(context).getString(INDEX, null))
            .sortedByDescending { it.updatedAt }

    /** Safe one-time migration. Does not remove or overwrite the 5.3 original. */
    fun migrateLegacyOnce(context: Context) {
        val prefs = preferences(context)
        if (prefs.getBoolean(MIGRATED, false)) return
        if (list(context).isEmpty() && VisualizerProjectStore.hasLegacyVisual(context)) {
            val created = create(context, "Visual recuperado · 5.3",
                VisualizerProjectStore.load(context))
            if (created == null) return // retry migration if persistence failed
        }
        prefs.edit().putBoolean(MIGRATED, true).commit()
    }

    fun create(
        context: Context,
        name: String,
        settings: VisualizerSettings = VisualizerSettings()
    ): StudioProject? {
        val existing = list(context)
        if (existing.size >= MAX_PROJECTS) return null
        val item = StudioProject(UUID.randomUUID().toString(), normalizeName(name),
            System.currentTimeMillis(), settings.scene)
        val written = runCatching {
            preferences(context).edit()
                .putString(SNAPSHOT_PREFIX + item.id, VisualizerProjectStore.serialize(settings))
                .putString(INDEX, encodeIndex(existing + item))
                .commit()
        }.getOrDefault(false)
        return item.takeIf { written }
    }

    /** Marks a finished export in the library (status "Exportado"). */
    fun markExported(context: Context, id: String, at: Long = System.currentTimeMillis()): Boolean {
        val existing = list(context)
        if (existing.none { it.id == id }) return false
        val updated = existing.map { if (it.id == id) it.copy(exportedAt = at) else it }
        return runCatching {
            preferences(context).edit().putString(INDEX, encodeIndex(updated)).commit()
        }.getOrDefault(false)
    }

    fun open(context: Context, id: String): StudioProjectDocument? {
        val item = list(context).firstOrNull { it.id == id } ?: return null
        val json = preferences(context).getString(SNAPSHOT_PREFIX + id, null) ?: return null
        // Never open an unreadable snapshot as default settings: autosave would erase it.
        val restored = runCatching { VisualizerProjectStore.deserialize(json) }.getOrNull()
            ?: return null
        return StudioProjectDocument(item, restored)
    }

    /**
     * Updates snapshot and metadata as a single preferences transaction.
     * Blocking: serializes the whole project JSON and calls SharedPreferences.commit().
     * Call it off the main thread (the editor autosave already runs it on Dispatchers.IO).
     */
    fun save(
        context: Context,
        id: String,
        settings: VisualizerSettings,
        audioUri: Uri?,
        audioName: String?
    ): Boolean {
        val existing = list(context)
        if (existing.none { it.id == id }) return false
        val updated = existing.map { item ->
            if (item.id != id) item else item.copy(
                updatedAt = System.currentTimeMillis(),
                scene = settings.scene,
                audioUri = audioUri?.toString()?.takeIf { isStoredAudioUri(it) },
                audioName = audioName?.takeIf { it.isNotBlank() }?.take(96)
            )
        }
        return runCatching {
            preferences(context).edit()
                .putString(SNAPSHOT_PREFIX + id, VisualizerProjectStore.serialize(settings))
                .putString(INDEX, encodeIndex(updated))
                .commit()
        }.getOrDefault(false)
    }

    fun rename(context: Context, id: String, name: String): Boolean {
        val existing = list(context)
        if (existing.none { it.id == id }) return false
        val newName = normalizeName(name)
        return preferences(context).edit().putString(INDEX, encodeIndex(
            existing.map { if (it.id == id) it.copy(name = newName) else it }
        )).commit()
    }

    fun duplicate(context: Context, id: String): StudioProject? {
        val source = open(context, id) ?: return null
        val original = source.project
        val created = create(context, original.name + " · cópia", source.settings) ?: return null
        val updated = list(context).map {
            if (it.id == created.id) it.copy(
                audioUri = original.audioUri, audioName = original.audioName
            ) else it
        }
        val ok = preferences(context).edit().putString(INDEX, encodeIndex(updated)).commit()
        return created.takeIf { ok }
    }

    /** Export snapshots without song bytes or private SAF document URIs. */
    fun exportBackup(context: Context): String {
        val prefs = preferences(context)
        val items = list(context)
        require(items.isNotEmpty()) { "Nenhum projeto para salvar." }
        val entries = items.map { item ->
            val snapshot = prefs.getString(SNAPSHOT_PREFIX + item.id, null)
                ?: throw IllegalStateException("Projeto indisponível: " + item.name)
            StudioBackupEntry(item.name, snapshot, item.audioName)
        }
        return StudioBackupFormat.encode(entries)
    }

    /**
     * Restore is additive: it never deletes or replaces existing work.
     * All new snapshots and the updated index are committed together.
     */
    fun importBackup(context: Context, payload: String): Int {
        val entries = StudioBackupFormat.decode(payload)
        val original = list(context)
        require(original.size + entries.size <= MAX_PROJECTS) {
            "Limite de 60 projetos. Exclua cópias desnecessárias antes de restaurar."
        }
        val items = entries.map { entry ->
            StudioProject(
                id = UUID.randomUUID().toString(),
                name = normalizeName(entry.name),
                updatedAt = System.currentTimeMillis(),
                scene = VisualizerProjectStore.deserialize(entry.settingsJson).scene,
                audioUri = null,
                audioName = entry.audioName
            ) to entry.settingsJson
        }
        val editor = preferences(context).edit()
        items.forEach { (project, snapshot) ->
            editor.putString(SNAPSHOT_PREFIX + project.id, snapshot)
        }
        editor.putString(INDEX, encodeIndex(original + items.map { it.first }))
        check(editor.commit()) { "Falha ao gravar o backup. Dados antigos preservados." }
        return items.size
    }

    /** Projects with their raw settings snapshots, for backup export. */
    fun rawProjects(context: Context): List<Pair<StudioProject, String>> {
        val prefs = preferences(context)
        return list(context).map { item ->
            val snapshot = prefs.getString(SNAPSHOT_PREFIX + item.id, null)
                ?: throw IllegalStateException("Projeto indisponível: " + item.name)
            item to snapshot
        }
    }

    /** One project coming from a backup import (complete or settings-only). */
    internal data class ImportedProject(
        val name: String,
        val settingsJson: String,
        val audioUri: String?,
        val audioName: String?
    )

    /**
     * Additive import shared by both backup formats: never deletes or
     * replaces existing work; all snapshots and the index commit together.
     */
    fun addImported(context: Context, items: List<ImportedProject>): Int {
        val original = list(context)
        require(original.size + items.size <= MAX_PROJECTS) {
            "Limite de 60 projetos. Exclua cópias desnecessárias antes de restaurar."
        }
        val created = items.map { item ->
            StudioProject(
                id = UUID.randomUUID().toString(),
                name = normalizeName(item.name),
                updatedAt = System.currentTimeMillis(),
                scene = VisualizerProjectStore.deserialize(item.settingsJson).scene,
                audioUri = item.audioUri?.takeIf { isStoredAudioUri(it) },
                audioName = item.audioName?.takeIf { it.isNotBlank() }?.take(96)
            ) to item.settingsJson
        }
        val editor = preferences(context).edit()
        created.forEach { (project, snapshot) ->
            editor.putString(SNAPSHOT_PREFIX + project.id, snapshot)
        }
        editor.putString(INDEX, encodeIndex(original + created.map { it.first }))
        check(editor.commit()) { "Falha ao gravar o backup. Dados antigos preservados." }
        return created.size
    }

    fun delete(context: Context, id: String): Boolean {
        val existing = list(context)
        if (existing.none { it.id == id }) return false
        return preferences(context).edit()
            .remove(SNAPSHOT_PREFIX + id)
            .putString(INDEX, encodeIndex(existing.filterNot { it.id == id }))
            .commit()
    }
}
