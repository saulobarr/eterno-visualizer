package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * Stores the complete user-selected Avee .viz archive as data, not executable code.
 *
 * Unlike the earlier partial importer this retains EVERY composition, its original
 * property tree and ordering, all numeric embedded assets and visualizer_1.json.
 * No filtering to six Bars, two logos or a preselected set of effect types.
 *
 * This is the full source-data layer for a subsequent per-element renderer;
 * importing an effect does not, by itself, mean that it renders correctly.
 */
internal data class AveeFullVizResult(
    val sceneFile: File,
    val visualizerFile: File?,
    val assetsDirectory: File,
    val compositionCount: Int,
    val elementCount: Int,
    val elementTypes: Map<String, Int>,
    val unavailableExternalImages: List<String>
)

internal object AveeFullVizArchive {
    private const val MAX_ENTRIES = 128
    private const val MAX_SCENE = 6 * 1024 * 1024
    private const val MAX_ENTRY = 10 * 1024 * 1024
    private const val MAX_ARCHIVE_INFLATED = 40 * 1024 * 1024
    private val resourceName = Regex("^[0-9]{1,16}$")

    fun import(context: Context, uri: Uri): AveeFullVizResult {
        require(uri.scheme == "content") { "Selecione um arquivo .viz com o gerenciador de arquivos." }
        val files = LinkedHashMap<String, ByteArray>()
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Não foi possível abrir o projeto .viz.")
        var total = 0
        stream.use { input ->
            ZipInputStream(input.buffered()).use { zip ->
                var entries = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries++
                    require(entries <= MAX_ENTRIES) { "Arquivo .viz contém entradas demais." }
                    val name = entry.name
                    // ZIP entry paths are NEVER used as file paths. Numeric source
                    // assets are retained under a trusted app-owned directory.
                    val allowed = name == "scene.json" || name == "visualizer_1.json" ||
                        resourceName.matches(name)
                    if (allowed && !entry.isDirectory) {
                        val limit = if (name == "scene.json") MAX_SCENE else MAX_ENTRY
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= MAX_ARCHIVE_INFLATED) {
                                "O conteúdo extraído excede o limite de segurança."
                            }
                            require(out.size() + n <= limit) {
                                "Arquivo interno .viz muito grande: $name"
                            }
                            out.write(buffer, 0, n)
                        }
                        require(name !in files) { "Entrada duplicada no .viz: $name" }
                        files[name] = out.toByteArray()
                    }
                    zip.closeEntry()
                }
            }
        }
        val sourceScene = requireNotNull(files["scene.json"]) {
            "O arquivo selecionado não contém scene.json"
        }
        val root = JSONObject(sourceScene.toString(Charsets.UTF_8))
        require(root.optString("objType") == "Root") { "Cena Avee inválida." }
        // Only this schema is known. Newer/older schemas need explicit parsing.
        require(root.optString("ver") == "10") {
            "Este importador suporta scene.json versão 10."
        }
        val comps = root.optJSONArray("compositions")
            ?: error("A cena não possui composições.")
        require(comps.length() in 1..128) { "Quantidade inválida de composições." }
        val counts = linkedMapOf<String, Int>()
        var elementCount = 0
        val external = linkedSetOf<String>()
        for (i in 0 until comps.length()) {
            val comp = comps.optJSONObject(i)
                ?: error("Composição $i não é um objeto.")
            val elements = comp.optJSONArray("elements")
                ?: error("Composição $i não possui lista de elementos.")
            for (j in 0 until elements.length()) {
                val e = elements.optJSONObject(j)
                    ?: error("Elemento $i:$j inválido.")
                val type = e.optString("objType").ifBlank { "Unknown" }
                counts[type] = (counts[type] ?: 0) + 1
                elementCount++
                require(elementCount <= 2000) { "Cena com elementos demais." }
                if (type == "Image") {
                    val image = e.optJSONObject("customImage")?.optString("v").orEmpty()
                    if (image.isNotBlank() && !image.startsWith("internalres:") &&
                        !resourceName.matches(image) && !files.containsKey(image)) {
                        external.add(image.take(256))
                    }
                }
            }
        }
        // A scene digest yields a stable folder for a repeated import while
        // allowing another .viz to coexist without replacing previous projects.
        val digest = MessageDigest.getInstance("SHA-256").digest(sourceScene)
            .take(12).joinToString("") { "%02x".format(it) }
        val folder = File(context.filesDir, "avee_scene_archives/$digest").apply { mkdirs() }
        require(folder.isDirectory) { "Não foi possível criar o diretório do projeto." }

        // Save source scene and EVERY numeric asset. The importer does not
        // transform/flatten the graph; masks, FX parameters and hidden layers
        // remain available to future render stages.
        for ((name, bytes) in files) {
            File(folder, name).let { destination ->
                if (!destination.exists() || destination.length() != bytes.size.toLong()) {
                    val tmp = File(folder, "$name.part")
                    tmp.outputStream().use { it.write(bytes) }
                    if (!tmp.renameTo(destination)) {
                        tmp.copyTo(destination, overwrite = true)
                        tmp.delete()
                    }
                }
            }
        }
        return AveeFullVizResult(
            sceneFile = File(folder, "scene.json"),
            visualizerFile = File(folder, "visualizer_1.json").takeIf { it.isFile },
            assetsDirectory = folder,
            compositionCount = comps.length(),
            elementCount = elementCount,
            elementTypes = counts.toMap(),
            unavailableExternalImages = external.toList()
        )
    }
}
