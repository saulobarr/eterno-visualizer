package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Lossless archive ingestion: every original entry, every scene composition and
 * every effect property is stored, including unknown effect types and auxiliary
 * filenames such as visualizer_v318.json and '21548 (1)null'.
 *
 * Importing and rendering are intentionally separate guarantees: the archive
 * is lossless; OpenGL parity is tracked by the renderer-coverage audit.
 */
internal data class AveeFullVizResult(
    val sceneFile: File,
    val visualizerFile: File?,
    val assetsDirectory: File,
    val compositionCount: Int,
    val elementCount: Int,
    val elementTypes: Map<String, Int>,
    val unavailableExternalImages: List<String>,
    val archiveEntries: Int,
    val assetNames: List<String>,
    val schemaVersion: String,
    val graphEditable: Boolean
)

internal object AveeFullVizArchive {
    private const val MAX_ENTRIES = 512
    private const val MAX_ENTRY_BYTES = 48L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 160L * 1024 * 1024
    private const val MAX_SCENE_BYTES = 12L * 1024 * 1024
    private const val MANIFEST_NAME = "eterno_asset_manifest.json"
    private val HASH_NAME = Regex("^[a-f0-9]{64}\\.dat$")

    fun import(context: Context, uri: Uri): AveeFullVizResult {
        require(uri.scheme == "content") {
            "Selecione o projeto .viz pelo gerenciador de arquivos."
        }
        val stream = context.contentResolver.openInputStream(uri)
            ?: error("Não foi possível abrir o arquivo .viz.")
        return stream.use { ingest(context, it) }
    }

    /** A .viz shipped in assets/ goes through exactly the same lossless ingestion. */
    fun importAsset(context: Context, assetName: String): AveeFullVizResult =
        context.assets.open(assetName).use { ingest(context, it) }

    private fun ingest(context: Context, stream: InputStream): AveeFullVizResult {
        val root = File(context.filesDir, "avee_scene_archives").apply { mkdirs() }
        val temporary = File(context.cacheDir, "viz_import_${UUID.randomUUID()}").apply {
            require(mkdirs()) { "Não foi possível preparar a importação." }
        }
        var committed = false
        try {
            val files = LinkedHashMap<String, JSONObject>()
            var totalBytes = 0L
            stream.use { input ->
                ZipInputStream(input.buffered()).use { zip ->
                    var count = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        ++count
                        require(count <= MAX_ENTRIES) {
                            "O arquivo .viz contém entradas demais."
                        }
                        val originalName = entry.name
                        require(originalName.isNotBlank() &&
                            originalName.length <= 512 &&
                            !originalName.contains(0.toChar())) {
                            "Nome de recurso inválido no arquivo .viz."
                        }
                        require(originalName !in files) {
                            "O .viz contém um recurso duplicado: $originalName"
                        }
                        // Source entry names are never used as disk paths.
                        // Hashing also handles spaces, parentheses and slashes
                        // without Zip Slip or collisions from sanitization.
                        val outputName = if (originalName == "scene.json")
                            "scene.json" else safeDiskName(originalName)
                        val dest = File(temporary, outputName)
                        var length = 0L
                        val digest = MessageDigest.getInstance("SHA-256")
                        if (!entry.isDirectory) {
                            FileOutputStream(dest).use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val n = zip.read(buffer)
                                    if (n < 0) break
                                    length += n
                                    totalBytes += n
                                    require(length <= MAX_ENTRY_BYTES &&
                                        totalBytes <= MAX_TOTAL_BYTES &&
                                        (originalName != "scene.json" ||
                                            length <= MAX_SCENE_BYTES)) {
                                        "O projeto tem recursos que excedem os limites de importação."
                                    }
                                    output.write(buffer, 0, n)
                                    digest.update(buffer, 0, n)
                                }
                            }
                        }
                        files[originalName] = JSONObject().apply {
                            put("originalName", originalName)
                            put("storedName", if (entry.isDirectory) "" else outputName)
                            put("length", length)
                            put("sha256", digest.digest().toHex())
                            put("directory", entry.isDirectory)
                        }
                        zip.closeEntry()
                    }
                }
            }
            val scene = File(temporary, "scene.json")
            require(scene.isFile) { "O .viz não contém scene.json." }
            val jsonText = scene.readText(Charsets.UTF_8)
            val sceneRoot = JSONObject(jsonText)
            require(sceneRoot.optString("objType") == "Root") {
                "O .viz não possui uma cena Avee reconhecível."
            }
            // Unknown Avee schema revisions must not cause data loss:
            // preserve every archive entry and report "not editable yet".
            // Only the v10 graph has a verified element/property inspector.
            val graph = runCatching { AveeCompositionGraph.parse(jsonText) }.getOrNull()
            if (graph != null) require(graph.elements.size <= 4000) {
                "O arquivo contém elementos demais."
            }
            val missing = linkedSetOf<String>()
            graph?.elements?.forEach { node ->
                // Observe every asset reference, but do not discard effects that
                // use non-standard image properties or unsupported source modes.
                val raw = node.properties
                listOf("customImage", "MaskImage", "TargetImage", "targetImage").forEach { key ->
                    val value = raw.optJSONObject(key)?.optString("v").orEmpty()
                    if (value.isNotBlank() &&
                        !value.startsWith("internalres:") &&
                        !value.startsWith("composition:") &&
                        value !in files) {
                        // Only indicate likely external image paths.
                        if (value.contains('/') || value.contains(92.toChar()) ||
                            value.startsWith("content:")) missing.add(value.take(256))
                    }
                }
            }
            val manifest = JSONObject().apply {
                put("format", 2)
                put("entries", JSONArray().apply {
                    files.values.forEach { put(it) }
                })
            }
            File(temporary, MANIFEST_NAME).writeText(manifest.toString(), Charsets.UTF_8)
            val destination = File(root, UUID.randomUUID().toString())
            require(temporary.renameTo(destination)) {
                "Não foi possível guardar o pacote importado."
            }
            committed = true
            val secondary = files.keys.firstOrNull {
                it != "scene.json" && it.endsWith(".json", ignoreCase = true) &&
                    files[it]?.optBoolean("directory") == false
            }
            return AveeFullVizResult(
                sceneFile = File(destination, "scene.json"),
                visualizerFile = secondary?.let {
                    File(destination, files.getValue(it).getString("storedName"))
                },
                assetsDirectory = destination,
                compositionCount = graph?.compositions?.size ?:
                    sceneRoot.optJSONArray("compositions")?.length() ?: 0,
                elementCount = graph?.elements?.size ?: 0,
                elementTypes = graph?.countByType() ?: emptyMap(),
                unavailableExternalImages = missing.toList(),
                archiveEntries = files.size,
                assetNames = files.keys.toList(),
                schemaVersion = sceneRoot.optString("ver", "desconhecido"),
                graphEditable = graph != null
            )
        } finally {
            if (!committed) temporary.deleteRecursively()
        }
    }

    /** Original Avee filename -> safe on-disk image/auxiliary file, if present. */
    fun resolveAsset(context: Context, scenePath: String, originalName: String): File? {
        if (originalName.isBlank()) return null
        val scene = checkedScene(context, scenePath) ?: return null
        val manifestFile = File(scene.parentFile, MANIFEST_NAME)
        val manifest = runCatching { JSONObject(manifestFile.readText(Charsets.UTF_8)) }
            .getOrNull() ?: return null
        val entries = manifest.optJSONArray("entries") ?: return null
        for (i in 0 until entries.length()) {
            val entry = entries.optJSONObject(i) ?: continue
            if (entry.optString("originalName") != originalName) continue
            val diskName = entry.optString("storedName")
            if (diskName.isEmpty() || !HASH_NAME.matches(diskName)) return null
            val target = File(scene.parentFile, diskName).canonicalFile
            return target.takeIf { it.parentFile == scene.parentFile && it.isFile }
        }
        return null
    }

    /** Strict canonical-path guard; scene paths in backup JSON are untrusted. */
    fun checkedScene(context: Context, scenePath: String): File? {
        return runCatching {
            val base = File(context.filesDir, "avee_scene_archives").canonicalFile
            val scene = File(scenePath).canonicalFile
            scene.takeIf {
                it.name == "scene.json" &&
                    it.isFile && it.parentFile?.parentFile == base
            }
        }.getOrNull()
    }

    internal fun safeDiskName(name: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(name.toByteArray(Charsets.UTF_8)).toHex() + ".dat"

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it.toInt() and 0xff) }
}
