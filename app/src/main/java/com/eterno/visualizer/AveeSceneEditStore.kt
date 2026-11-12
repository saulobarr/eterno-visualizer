package com.eterno.visualizer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Copy-on-write editing for a VIZ composition graph.
 *
 * Source scene.json is immutable. Every edit produces a new private snapshot,
 * so duplicating projects or importing the same archive again cannot corrupt
 * previously saved projects. The complete raw tree and unknown properties stay.
 */
internal object AveeSceneEditStore {
    fun load(context: Context, sourcePath: String, editPath: String): AveeCompositionGraph? {
        val source = AveeFullVizArchive.checkedScene(context, sourcePath) ?: return null
        val edited = checkedEdit(context, editPath)
        return AveeCompositionGraph.parse((edited ?: source).readText(Charsets.UTF_8))
    }

    fun edit(
        context: Context,
        sourcePath: String,
        editPath: String,
        compositionIndex: Int,
        elementIndex: Int,
        propertyPath: List<String>,
        replacement: String
    ): String {
        require(propertyPath.isNotEmpty() && propertyPath.size <= 13)
        require(replacement.length <= 1024) { "Valor muito longo." }
        val source = AveeFullVizArchive.checkedScene(context, sourcePath)
            ?: error("Reimporte o arquivo .viz original neste aparelho.")
        val current = checkedEdit(context, editPath) ?: source
        val updatedJson = applyEditToJson(
            current.readText(Charsets.UTF_8), compositionIndex,
            elementIndex, propertyPath, replacement
        )
        val outputRoot = File(context.filesDir, "avee_scene_edits").apply { mkdirs() }
        val folder = File(outputRoot, UUID.randomUUID().toString())
        check(folder.mkdirs()) { "Não foi possível preparar o projeto editado." }
        try {
            val dst = File(folder, "scene.json")
            File(folder, "scene.json.tmp").also { temp ->
                temp.writeText(updatedJson, Charsets.UTF_8)
                check(temp.renameTo(dst)) { "Não foi possível salvar a edição." }
            }
            return dst.absolutePath
        } catch (error: Exception) {
            folder.deleteRecursively()
            throw error
        }
    }

    /** Pure patch function for unit tests and future undo/redo history. */
    fun applyEditToJson(
        jsonText: String,
        compositionIndex: Int,
        elementIndex: Int,
        propertyPath: List<String>,
        replacement: String
    ): String {
        require(propertyPath.isNotEmpty() && propertyPath.size <= 13)
        require(replacement.length <= 1024)
            val root = JSONObject(jsonText)
            val comps = root.getJSONArray("compositions")
            val element = comps.getJSONObject(compositionIndex)
                .getJSONArray("elements").getJSONObject(elementIndex)
            var part: Any = element
            for (key in propertyPath) {
                part = when (part) {
                    is JSONObject -> part.get(key)
                    is JSONArray -> part.get(key.toInt())
                    else -> error("Propriedade não é um grupo válido.")
                }
            }
            require(part is JSONObject && part.has("v")) {
                "Esta propriedade não pode ser editada diretamente."
            }
            val field = part as JSONObject
            val original = field.get("v")
            require(original !is JSONObject && original !is JSONArray) {
                "Use as propriedades internas deste grupo."
            }
            val type = field.optString("t", "")
            val newValue: Any = when {
                type == "b" || original is Boolean -> {
                    when (replacement.lowercase().trim()) {
                        "1", "true", "sim", "on" -> 1
                        "0", "false", "não", "nao", "off" -> 0
                        else -> error("Use Sim ou Não.")
                    }
                }
                original is Int || original is Long ->
                    replacement.trim().toLongOrNull()
                        ?: error("Informe um número inteiro.")
                original is Number -> {
                    val number = replacement.trim().toDoubleOrNull()
                        ?: error("Informe um número.")
                    require(number.isFinite() && number in -1_000_000.0..1_000_000.0) {
                        "Número fora do limite de segurança."
                    }
                    number
                }
                else -> replacement
            }
            field.put("v", newValue)
            return root.toString()
    }

    fun checkedEdit(context: Context, path: String): File? {
        if (path.isBlank()) return null
        return runCatching {
            val base = File(context.filesDir, "avee_scene_edits").canonicalFile
            val file = File(path).canonicalFile
            file.takeIf {
                it.name == "scene.json" && it.isFile &&
                    it.parentFile?.parentFile == base
            }
        }.getOrNull()
    }
}
