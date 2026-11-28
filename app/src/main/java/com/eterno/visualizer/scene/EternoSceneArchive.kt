package com.eterno.visualizer.scene

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A .eterno file opened on disk: the scene plus its images by asset name. */
data class EternoSceneFile(val scene: EternoScene, val assets: Map<String, File>)

/**
 * .eterno = zip with `scene.json` and `assets/<name>` images. Entry names are
 * never used as disk paths: each asset is saved under the SHA-256 of its name.
 */
object EternoSceneArchive {
    const val SCENE_ENTRY = "scene.json"
    private const val ASSET_PREFIX = "assets/"
    private const val MAX_ENTRIES = 256
    private const val MAX_ENTRY_BYTES = 48L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 160L * 1024 * 1024
    private const val MAX_SCENE_BYTES = 4L * 1024 * 1024

    fun write(scene: EternoScene, images: Map<String, ByteArray>, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(SCENE_ENTRY))
            zip.write(EternoSceneCodec.encode(scene).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for ((name, bytes) in images) {
                require(name.isNotBlank() && name.length <= 128) { "Nome de imagem inválido." }
                zip.putNextEntry(ZipEntry(ASSET_PREFIX + name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    /** Reads [input] (always closed) and stores assets inside [assetsDir]. */
    fun read(input: InputStream, assetsDir: File): EternoSceneFile {
        assetsDir.mkdirs()
        var sceneText: String? = null
        val assets = LinkedHashMap<String, File>()
        var total = 0L
        var count = 0
        input.use { raw ->
            ZipInputStream(raw.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    require(++count <= MAX_ENTRIES) { "O arquivo .eterno tem entradas demais." }
                    if (entry.isDirectory) continue
                    val name = entry.name
                    val limit = if (name == SCENE_ENTRY) MAX_SCENE_BYTES else MAX_ENTRY_BYTES
                    val bytes = readLimited(zip, limit) { total += it; require(total <= MAX_TOTAL_BYTES) {
                        "O arquivo .eterno é grande demais." } }
                    when {
                        name == SCENE_ENTRY -> sceneText = String(bytes, Charsets.UTF_8)
                        name.startsWith(ASSET_PREFIX) && name.length > ASSET_PREFIX.length -> {
                            val assetName = name.removePrefix(ASSET_PREFIX).take(128)
                            val file = File(assetsDir, sha256(assetName) + ".bin")
                            file.writeBytes(bytes)
                            assets[assetName] = file
                        }
                        // Anything else is ignored: not ours, never written to disk.
                    }
                }
            }
        }
        val text = sceneText ?: error("O arquivo .eterno não contém scene.json.")
        return EternoSceneFile(EternoSceneCodec.decode(text), assets)
    }

    private fun readLimited(zip: ZipInputStream, limit: Long, onBytes: (Int) -> Unit): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var length = 0L
        while (true) {
            val n = zip.read(buffer)
            if (n < 0) break
            length += n
            require(length <= limit) { "Um recurso do arquivo .eterno excede o limite." }
            onBytes(n)
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

/** Ready-made scenes. Every starting point must already look good and react to music. */
object SceneTemplates {
    fun starter(): EternoScene {
        val spectrum = SceneLayer("layer-1", "Espectro", SceneLayerKind.SPECTRUM).let { l ->
            l.withParam("height", l.param("height")!!.copy(
                reaction = SceneReaction(SceneSource.BASS, gain = .8f)))
                .withParam("scale", l.param("scale")!!.copy(
                    reaction = SceneReaction(SceneSource.KICK, gain = .12f, attackMs = 6f, releaseMs = 260f)))
        }
        val image = SceneLayer("layer-2", "Capa", SceneLayerKind.IMAGE)
        val glow = SceneLayer("layer-3", "Brilho", SceneLayerKind.EFFECT, blend = SceneBlend.ADD).let { l ->
            l.withParam("amount", l.param("amount")!!.copy(base = .35f,
                reaction = SceneReaction(SceneSource.KICK, gain = .5f, attackMs = 4f, releaseMs = 320f)))
        }
        val base = EternoScene(layers = listOf(spectrum, image, glow))
        return base.copy(camera = base.camera + ("zoom" to base.camera.getValue("zoom").copy(
            reaction = SceneReaction(SceneSource.KICK, gain = .04f, attackMs = 6f, releaseMs = 300f))))
    }
}
