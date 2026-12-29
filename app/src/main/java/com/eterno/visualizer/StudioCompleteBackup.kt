package com.eterno.visualizer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Complete project backup (1.63.0): one ZIP file with every project plus the
 * media those projects reference (song, cover/background/logo images,
 * background video, element images, custom lyric font). It exists so projects
 * can move between the three Eterno Studio packages on the founder's phone
 * (stable / Alpha / Beta) without losing anything, even when an old install
 * was signed with a key that no longer exists and Android refuses to update
 * it in place.
 *
 * The settings-only JSON backup (format version 1, [StudioBackupFormat])
 * keeps working for import; this archive is format version 2 of the same
 * family. Inside the settings JSON, every media reference is replaced by an
 * `eterno-media:<entry>` token; on import the media is extracted into the
 * app's private `backup_media/` folder and the tokens become `file://` URIs
 * (or plain paths, for references that were plain paths, like the font).
 * Anything that cannot be embedded (unreadable file, imported .viz scene
 * folder, oversized media) is listed in the report warnings instead of
 * failing silently or aborting the whole backup.
 */
internal data class BackupReport(
    val projects: Int,
    val mediaFiles: Int,
    val warnings: List<String>,
    /** Block 66: visible check after a restore (what really arrived). */
    val projectsWithAudio: Int = 0,
    val projectsWithCover: Int = 0,
    val projectNames: List<String> = emptyList()
)

internal data class CompleteBackupMedia(
    val entry: String,
    /** "uri" when the reference was a content:// or file:// URI, "path" for a plain file path. */
    val form: String,
    val displayName: String,
    val sizeBytes: Long
)

internal data class CompleteBackupProject(
    val name: String,
    val audioName: String?,
    val audioEntry: String?,
    val settingsJson: String
)

internal data class CompleteBackupManifest(
    val projects: List<CompleteBackupProject>,
    val media: List<CompleteBackupMedia>,
    val warnings: List<String>
)

internal object StudioCompleteBackupFormat {
    private const val TYPE = "eterno-workspace-backup"
    const val VERSION = 2
    const val MANIFEST_ENTRY = "backup.json"
    const val TOKEN_PREFIX = "eterno-media:"
    const val MAX_MANIFEST_BYTES = 4_000_000
    const val MAX_MEDIA_FILES = 512
    const val MAX_MEDIA_FILE_BYTES = 512L * 1024 * 1024
    const val MAX_TOTAL_MEDIA_BYTES = 2L * 1024 * 1024 * 1024
    private val ENTRY_REGEX = Regex("media/[0-9]{4}\\.[a-z0-9]{1,8}")
    /** Settings keys whose value is a plain file path instead of a URI. */
    private val PATH_KEYS = setOf(
        "referenceScenePath", "referenceSceneEditsPath", "fontPath", "customFontPath"
    )
    private val LABELS = mapOf(
        "centerLogoUri" to "logo",
        "profileNameImageUri" to "imagem do nome",
        "backgroundImageUri" to "imagem de capa/fundo",
        "bgMediaUri" to "mídia de fundo",
        "imageUri" to "imagem de elemento",
        "fontPath" to "fonte da letra",
        "customFontPath" to "fonte da letra",
        "referenceScenePath" to "cena importada (.viz)",
        "referenceSceneEditsPath" to "edições da cena importada (.viz)"
    )

    fun isSafeMediaEntry(name: String): Boolean = ENTRY_REGEX.matches(name)

    /**
     * True when the settings carry a cover/background image of their own
     * (backgroundImageUri at the top, bgMediaUri nested in the cover).
     * The cover embedded in the song file is not a setting and is not
     * counted here; the check card says "capa/imagem própria".
     */
    fun hasCoverImage(settingsJson: String): Boolean {
        val root = runCatching { JSONObject(settingsJson) }.getOrNull()
            ?: return false
        fun walk(node: Any?): Boolean = when (node) {
            is JSONObject -> {
                val keys = node.keys().asSequence().toList()
                keys.any { key ->
                    val value = node.opt(key)
                    ((key == "backgroundImageUri" || key == "bgMediaUri") &&
                        value is String && value.isNotBlank()) || walk(value)
                }
            }
            is JSONArray -> (0 until node.length()).any { walk(node.opt(it)) }
            else -> false
        }
        return walk(root)
    }

    fun tokenFor(entry: String): String = TOKEN_PREFIX + entry

    fun encodeManifest(manifest: CompleteBackupManifest): String {
        require(manifest.projects.size in 1..StudioBackupFormat.MAX_ITEMS) {
            "Não há projetos válidos para exportar."
        }
        val body = JSONObject().apply {
            put("format", TYPE)
            put("version", VERSION)
            put("createdAt", System.currentTimeMillis())
            put("notice", "Backup completo: configurações, músicas e imagens dos projetos.")
            put("warnings", JSONArray(manifest.warnings))
            put("media", JSONArray().apply {
                manifest.media.forEach { item ->
                    put(JSONObject().apply {
                        put("entry", item.entry)
                        put("form", item.form)
                        put("displayName", item.displayName)
                        put("sizeBytes", item.sizeBytes)
                    })
                }
            })
            put("projects", JSONArray().apply {
                manifest.projects.forEach { project ->
                    put(JSONObject().apply {
                        put("name", StudioProjectLibrary.normalizeName(project.name))
                        put("audioName", project.audioName ?: "")
                        put("audioEntry", project.audioEntry ?: "")
                        put("settings", JSONObject(project.settingsJson))
                    })
                }
            })
        }.toString()
        require(body.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES) {
            "Backup excedeu o limite de configurações."
        }
        return body
    }

    fun decodeManifest(raw: String): CompleteBackupManifest {
        require(raw.toByteArray(Charsets.UTF_8).size <= MAX_MANIFEST_BYTES) {
            "Arquivo muito grande para ser um backup do Eterno."
        }
        val root = try {
            JSONObject(raw)
        } catch (_: Exception) {
            throw IllegalArgumentException("Backup completo inválido (manifesto ilegível).")
        }
        require(root.optString("format") == TYPE && root.optInt("version", -1) == VERSION) {
            "Formato de backup não reconhecido."
        }
        val mediaArray = root.optJSONArray("media") ?: JSONArray()
        require(mediaArray.length() <= MAX_MEDIA_FILES) { "Mídias demais no backup." }
        val media = (0 until mediaArray.length()).map { i ->
            val item = mediaArray.optJSONObject(i)
                ?: throw IllegalArgumentException("Mídia $i inválida no backup.")
            val entry = item.optString("entry")
            require(isSafeMediaEntry(entry)) { "Nome de mídia inválido no backup." }
            CompleteBackupMedia(
                entry = entry,
                form = item.optString("form").takeIf { it == "path" } ?: "uri",
                displayName = item.optString("displayName").take(120),
                sizeBytes = item.optLong("sizeBytes").coerceAtLeast(0L)
            )
        }
        require(media.map { it.entry }.distinct().size == media.size) {
            "Mídias duplicadas no backup."
        }
        val array = root.optJSONArray("projects")
            ?: throw IllegalArgumentException("O backup não contém uma lista de projetos.")
        require(array.length() in 1..StudioBackupFormat.MAX_ITEMS) {
            "Quantidade de projetos inválida."
        }
        val knownEntries = media.map { it.entry }.toSet()
        val projects = (0 until array.length()).map { i ->
            val item = array.optJSONObject(i)
                ?: throw IllegalArgumentException("Entrada $i inválida.")
            val snapshot = item.optJSONObject("settings")
                ?: throw IllegalArgumentException("Projeto sem configurações.")
            val serialized = snapshot.toString()
            StudioBackupFormat.parseSnapshot(serialized)
            CompleteBackupProject(
                name = StudioProjectLibrary.normalizeName(item.optString("name")),
                audioName = item.optString("audioName").takeIf { it.isNotBlank() }?.take(96),
                audioEntry = item.optString("audioEntry")
                    .takeIf { it in knownEntries },
                settingsJson = serialized
            )
        }
        val warnings = root.optJSONArray("warnings")?.let { list ->
            (0 until minOf(list.length(), 40)).mapNotNull {
                list.optString(it).takeIf { text -> text.isNotBlank() }?.take(240)
            }
        } ?: emptyList()
        return CompleteBackupManifest(projects, media, warnings)
    }

    /**
     * Replaces every media reference inside the settings JSON with a token.
     * [register] receives the original reference, its form ("uri"/"path") and
     * a friendly PT-BR label, and returns the token to store, or null when the
     * media cannot be embedded (the reference is then blanked and the caller
     * is responsible for the warning).
     */
    fun rewriteForExport(
        settingsJson: String,
        filesDirPath: String,
        register: (source: String, form: String, label: String) -> String?
    ): String {
        val root = JSONObject(settingsJson)
        rewriteNode(root, filesDirPath, register)
        return root.toString()
    }

    private fun rewriteNode(
        node: Any?,
        filesDirPath: String,
        register: (String, String, String) -> String?
    ) {
        when (node) {
            is JSONObject -> {
                val keys = node.keys().asSequence().toList()
                for (key in keys) {
                    val value = node.opt(key)
                    if (value is String) {
                        val form = mediaForm(key, value, filesDirPath)
                        if (form != null) {
                            val label = LABELS[key] ?: "mídia do projeto"
                            node.put(key, register(value, form, label) ?: "")
                        }
                    } else {
                        rewriteNode(value, filesDirPath, register)
                    }
                }
            }
            is JSONArray -> for (i in 0 until node.length()) {
                rewriteNode(node.opt(i), filesDirPath, register)
            }
        }
    }

    private fun mediaForm(key: String, value: String, filesDirPath: String): String? = when {
        value.startsWith("content://") || value.startsWith("file://") -> "uri"
        value.startsWith("$filesDirPath/") -> "path"
        key in PATH_KEYS && value.startsWith("/") -> "path"
        else -> null
    }

    /**
     * Turns tokens back into real references. [resolve] maps a media entry to
     * the replacement string (file:// URI or plain path), or null when that
     * media is missing from the archive (reference blanked + warning).
     */
    fun rewriteForImport(
        settingsJson: String,
        projectName: String,
        resolve: (entry: String) -> String?
    ): Pair<String, List<String>> {
        val warnings = mutableListOf<String>()
        val root = JSONObject(settingsJson)
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    val keys = node.keys().asSequence().toList()
                    for (key in keys) {
                        val value = node.opt(key)
                        if (value is String && value.startsWith(TOKEN_PREFIX)) {
                            val entry = value.removePrefix(TOKEN_PREFIX)
                            val resolved = resolve(entry)
                            if (resolved == null) {
                                warnings += "Projeto \"$projectName\": " +
                                    (LABELS[key] ?: "mídia") +
                                    " não veio no backup e foi removida do projeto."
                            }
                            node.put(key, resolved ?: "")
                        } else {
                            walk(value)
                        }
                    }
                }
                is JSONArray -> for (i in 0 until node.length()) walk(node.opt(i))
            }
        }
        walk(root)
        return root.toString() to warnings
    }

    /** Writes manifest + media files as one ZIP. Media already spooled to disk. */
    fun writeArchive(
        output: OutputStream,
        manifest: CompleteBackupManifest,
        mediaFiles: Map<String, File>
    ) {
        ZipOutputStream(output.buffered()).use { zip ->
            // Songs and photos are already compressed; spend CPU on speed.
            zip.setLevel(1)
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(encodeManifest(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            for (item in manifest.media) {
                val file = mediaFiles[item.entry]
                    ?: throw IllegalStateException("Mídia ausente ao gravar o backup.")
                zip.putNextEntry(ZipEntry(item.entry))
                file.inputStream().buffered().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Extracts an archive into [extractDir] (created by the caller) with hard
     * size/count caps and no path traversal: only `backup.json` and
     * `media/NNNN.ext` entries are accepted, everything else is rejected.
     */
    fun readArchive(
        input: InputStream,
        extractDir: File
    ): Pair<CompleteBackupManifest, Map<String, File>> {
        var manifest: CompleteBackupManifest? = null
        val extracted = LinkedHashMap<String, File>()
        var totalBytes = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when {
                    entry.name == MANIFEST_ENTRY -> {
                        val raw = readCapped(zip, MAX_MANIFEST_BYTES.toLong(),
                            "Manifesto do backup grande demais.")
                        manifest = decodeManifest(String(raw, Charsets.UTF_8))
                    }
                    isSafeMediaEntry(entry.name) -> {
                        require(extracted.size < MAX_MEDIA_FILES) {
                            "Mídias demais no backup."
                        }
                        require(entry.name !in extracted) {
                            "Mídia duplicada no backup."
                        }
                        val target = File(extractDir, entry.name.substringAfter('/'))
                        val written = copyCapped(zip, target, MAX_MEDIA_FILE_BYTES,
                            "Uma mídia do backup é grande demais.")
                        totalBytes += written
                        require(totalBytes <= MAX_TOTAL_MEDIA_BYTES) {
                            "Backup grande demais para restaurar com segurança."
                        }
                        extracted[entry.name] = target
                    }
                    entry.isDirectory -> Unit
                    else -> throw IllegalArgumentException(
                        "Arquivo não reconhecido dentro do backup: " + entry.name.take(80))
                }
                zip.closeEntry()
            }
        }
        val decoded = manifest
            ?: throw IllegalArgumentException("Backup completo sem manifesto (backup.json).")
        return decoded to extracted
    }

    private fun readCapped(input: InputStream, cap: Long, message: String): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            require(total <= cap) { message }
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun copyCapped(input: InputStream, target: File, cap: Long, message: String): Long {
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        target.outputStream().buffered().use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= cap) { message }
                output.write(buffer, 0, read)
            }
        }
        return total
    }
}

/**
 * Opens media references the app itself owns: SAF content:// URIs the user
 * picked, and file:// URIs inside the app's private folders (imported backup
 * media and .viz reference assets). Arbitrary external file paths from an
 * untrusted project/backup are never opened.
 */
internal object StudioMediaFiles {
    const val BACKUP_MEDIA_DIR = "backup_media"

    fun ownFile(context: Context, uriString: String): File? {
        if (!uriString.startsWith("file://")) return null
        val path = runCatching { Uri.parse(uriString).path }.getOrNull() ?: return null
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return null
        val roots = listOf(BACKUP_MEDIA_DIR, "eterno_reference_assets").map {
            File(context.filesDir, it).canonicalFile
        }
        return file.takeIf { candidate ->
            roots.any { root -> candidate.path.startsWith(root.path + File.separator) }
        }
    }

    fun open(context: Context, uriString: String): InputStream? = when {
        uriString.startsWith("content://") ->
            context.contentResolver.openInputStream(Uri.parse(uriString))
        uriString.startsWith("file://") -> ownFile(context, uriString)?.inputStream()
        else -> null
    }
}

internal object StudioCompleteBackup {

    private class Collected(
        val entry: String,
        val form: String,
        val displayName: String,
        val spool: File,
        val sizeBytes: Long
    )

    /** Blocking, streaming export. Call off the main thread. */
    fun export(context: Context, output: OutputStream): BackupReport {
        val rawProjects = StudioProjectLibrary.rawProjects(context)
        require(rawProjects.isNotEmpty()) { "Nenhum projeto para salvar." }
        val spoolDir = File(context.cacheDir, "backup-export-" + UUID.randomUUID())
        check(spoolDir.mkdirs()) { "Sem espaço temporário para montar o backup." }
        try {
            val warnings = mutableListOf<String>()
            val collected = LinkedHashMap<String, Collected>()
            var totalBytes = 0L

            fun register(
                projectName: String,
                source: String,
                form: String,
                label: String,
                knownName: String?
            ): String? {
                val key = form + "|" + source
                collected[key]?.let { return StudioCompleteBackupFormat.tokenFor(it.entry) }
                if (collected.size >= StudioCompleteBackupFormat.MAX_MEDIA_FILES) {
                    warnings += "Projeto \"$projectName\": $label ficou de fora " +
                        "(mídias demais no backup)."
                    return null
                }
                val displayName = knownName?.takeIf { it.isNotBlank() }
                    ?: displayNameFor(context, source, form) ?: label
                val spool = File(spoolDir, "spool-" + collected.size)
                val size = runCatching {
                    openSource(context, source, form).use { input ->
                        copyCapped(input, spool,
                            StudioCompleteBackupFormat.MAX_MEDIA_FILE_BYTES)
                    }
                }.getOrNull()
                if (size == null) {
                    spool.delete()
                    warnings += "Projeto \"$projectName\": não consegui ler $label " +
                        "(\"$displayName\"); ele não vai no backup. " +
                        "Selecione o arquivo de novo no projeto e refaça o backup."
                    return null
                }
                if (totalBytes + size > StudioCompleteBackupFormat.MAX_TOTAL_MEDIA_BYTES) {
                    spool.delete()
                    warnings += "Projeto \"$projectName\": $label ficou de fora " +
                        "(backup passaria do limite de tamanho)."
                    return null
                }
                totalBytes += size
                val entry = "media/" + (collected.size + 1).toString().padStart(4, '0') +
                    "." + extensionFor(displayName, context, source, form)
                collected[key] = Collected(entry, form, displayName, spool, size)
                return StudioCompleteBackupFormat.tokenFor(entry)
            }

            val projects = rawProjects.map { (project, snapshot) ->
                val audioToken = project.audioUri?.let { uri ->
                    register(project.name, uri, "uri", "a música", project.audioName)
                }
                val settings = StudioCompleteBackupFormat.rewriteForExport(
                    snapshot, context.filesDir.absolutePath
                ) { source, form, label ->
                    register(project.name, source, form, label, null)
                }
                CompleteBackupProject(
                    name = project.name,
                    audioName = project.audioName,
                    audioEntry = audioToken
                        ?.removePrefix(StudioCompleteBackupFormat.TOKEN_PREFIX),
                    settingsJson = settings
                )
            }
            val media = collected.values.map {
                CompleteBackupMedia(it.entry, it.form, it.displayName, it.sizeBytes)
            }
            val manifest = CompleteBackupManifest(projects, media, warnings)
            StudioCompleteBackupFormat.writeArchive(
                output, manifest, collected.values.associate { it.entry to it.spool })
            return BackupReport(
                projects = projects.size,
                mediaFiles = media.size,
                warnings = warnings,
                projectsWithAudio = projects.count { it.audioEntry != null },
                projectsWithCover = projects.count {
                    StudioCompleteBackupFormat.hasCoverImage(it.settingsJson)
                },
                projectNames = projects.map { it.name }
            )
        } finally {
            spoolDir.deleteRecursively()
        }
    }

    /**
     * Blocking, additive import: existing projects are never replaced or
     * deleted. Extracted media stays in private `backup_media/<id>/`.
     * Call off the main thread.
     */
    fun import(context: Context, input: InputStream): BackupReport {
        val importDir = File(
            File(context.filesDir, StudioMediaFiles.BACKUP_MEDIA_DIR),
            UUID.randomUUID().toString()
        )
        check(importDir.mkdirs()) { "Sem espaço para restaurar o backup." }
        try {
            val (manifest, extracted) =
                StudioCompleteBackupFormat.readArchive(input, importDir)
            val forms = manifest.media.associate { it.entry to it.form }
            val warnings = manifest.warnings.toMutableList()
            fun resolve(entry: String): String? {
                val file = extracted[entry] ?: return null
                return if (forms[entry] == "path") file.absolutePath
                else Uri.fromFile(file).toString()
            }
            val items = manifest.projects.map { project ->
                val (settings, missing) = StudioCompleteBackupFormat.rewriteForImport(
                    project.settingsJson, project.name, ::resolve)
                warnings += missing
                val audioUri = project.audioEntry?.let { entry ->
                    resolve(entry).also { resolved ->
                        if (resolved == null) {
                            warnings += "Projeto \"${project.name}\": a música " +
                                "não veio no backup; selecione a música de novo."
                        }
                    }
                }
                StudioProjectLibrary.ImportedProject(
                    name = project.name,
                    settingsJson = settings,
                    audioUri = audioUri,
                    audioName = project.audioName
                )
            }
            val count = StudioProjectLibrary.addImported(context, items)
            // Block 66: the check counts what is linked in the restored
            // projects themselves, not what the archive claimed to hold.
            return BackupReport(
                projects = count,
                mediaFiles = extracted.size,
                warnings = warnings,
                projectsWithAudio = items.count { it.audioUri != null },
                projectsWithCover = items.count {
                    StudioCompleteBackupFormat.hasCoverImage(it.settingsJson)
                },
                projectNames = items.map { it.name }
            )
        } catch (error: Exception) {
            importDir.deleteRecursively()
            throw error
        }
    }

    private fun openSource(context: Context, source: String, form: String): InputStream {
        if (form == "path") {
            val file = File(source).canonicalFile
            val filesRoot = context.filesDir.canonicalFile
            require(file.path.startsWith(filesRoot.path + File.separator)) {
                "Caminho fora do aplicativo."
            }
            require(file.isFile) {
                // Imported .viz scenes are folders; they are reported, not embedded.
                "Não é um arquivo único."
            }
            return file.inputStream()
        }
        return StudioMediaFiles.open(context, source)
            ?: throw IllegalStateException("Mídia inacessível.")
    }

    private fun displayNameFor(context: Context, source: String, form: String): String? {
        if (form == "path") return File(source).name
        if (source.startsWith("file://")) {
            return runCatching { File(Uri.parse(source).path ?: "").name }
                .getOrNull()?.takeIf { it.isNotBlank() }
        }
        return runCatching {
            context.contentResolver.query(
                Uri.parse(source), arrayOf(OpenableColumns.DISPLAY_NAME),
                null, null, null
            )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun extensionFor(
        displayName: String,
        context: Context,
        source: String,
        form: String
    ): String {
        val fromName = displayName.substringAfterLast('.', "")
            .lowercase().filter { it.isLetterOrDigit() }.take(8)
        if (fromName.isNotEmpty()) return fromName
        val mime = if (form == "uri" && source.startsWith("content://")) {
            runCatching { context.contentResolver.getType(Uri.parse(source)) }.getOrNull()
        } else null
        return when (mime) {
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/x-m4a" -> "m4a"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/flac" -> "flac"
            "audio/ogg" -> "ogg"
            "image/png" -> "png"
            "image/jpeg" -> "jpg"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            else -> "bin"
        }
    }

    private fun copyCapped(input: InputStream, target: File, cap: Long): Long {
        var total = 0L
        val buffer = ByteArray(64 * 1024)
        target.outputStream().buffered().use { output ->
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                require(total <= cap) { "Arquivo grande demais para o backup." }
                output.write(buffer, 0, read)
            }
        }
        return total
    }
}
