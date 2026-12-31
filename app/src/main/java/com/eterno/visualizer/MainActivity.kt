package com.eterno.visualizer

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.content.Intent
import android.database.Cursor
import android.provider.OpenableColumns
import android.widget.Toast
import android.os.Bundle
import android.os.StrictMode
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.eterno.visualizer.ui.theme.EternoTheme
import com.eterno.visualizer.ui.theme.EternoColors
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private val Night = EternoColors.Background
private val SurfaceColor = EternoColors.Surface
private val Purple = EternoColors.Accent
private val White = EternoColors.Text
private val Grey = EternoColors.Muted

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 1.61.0: any failure outside the renderer guards (a studio opening,
        // for example) leaves a diagnostic entry on the phone before the
        // previous handler runs, instead of closing with no trace.
        EternoDiagnostics.installCrashRecorder(this)
        // Debug/Beta builds: any accidental disk read/write on the main thread (SharedPreferences
        // commit, project JSON) is logged with its stack trace instead of showing up only as
        // jank on a slow phone. Log only: release builds are untouched.
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads()
                    .detectDiskWrites()
                    .penaltyLog()
                    .build()
            )
        }
        val appViewModel = ViewModelProvider(this)[EternoAppViewModel::class.java]
        setContent {
            EternoTheme { EternoApp(appViewModel) }
        }
    }
}

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
internal fun EternoApp(viewModel: EternoAppViewModel) {
    val context = LocalContext.current
    val exportScope = rememberCoroutineScope()
    val progressHandler = remember { Handler(Looper.getMainLooper()) }
    val player = remember { ExoPlayer.Builder(context).build() }
    with(viewModel) {
    val beatSyncStatus by beatSyncSession.status.collectAsState()
    // Não coletar o FFT como estado Compose: isso recompunha o player/Studio em cada captura.
    // O Visual Engine lê o StateFlow diretamente no seu frame loop.

    LaunchedEffect(Unit) {
        StudioProjectLibrary.migrateLegacyOnce(context)
        workspaceProjects = StudioProjectLibrary.list(context)
    }
    // .viz album-art images show the cover embedded in the chosen song.
    val serviceExportStatus by EternoExportMonitor.status.collectAsState()
    // An export (or a batch) loads its own songs into the store; when it stops,
    // reload the cover of the song open in the editor.
    LaunchedEffect(selectedMusicUri, serviceExportStatus.running) {
        val uri = selectedMusicUri
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            AlbumArtStore.loadFrom(context.applicationContext, uri)
        }
    }
    LaunchedEffect(serviceExportStatus) {
        if(serviceExportStatus.running || serviceExportStatus.completed ||
            serviceExportStatus.message.isNotBlank())
            exportStatus=serviceExportStatus
    }
    // Phase 3: real thumbnails — capture the live preview a few seconds into playback,
    // then every 20 s while the editor plays (one tiny GPU read each time).
    LaunchedEffect(currentScreen, isPlaying, activeProjectId) {
        val id = activeProjectId ?: return@LaunchedEffect
        if (currentScreen != "editor" || !isPlaying) return@LaunchedEffect
        delay(4_000L)
        while (true) {
            ProjectThumbnails.request(context, id)
            delay(20_000L)
        }
    }
    // Library status: a finished export marks its project "Exportado".
    val appHaptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    LaunchedEffect(exportStatus.completed, exportStatus.running) {
        if (exportStatus.completed) appHaptics.confirm()
        val id = exportingProjectId
        if (exportStatus.completed && id != null) {
            if (StudioProjectLibrary.markExported(context, id))
                workspaceProjects = StudioProjectLibrary.list(context)
            exportingProjectId = null
        } else if (!exportStatus.running && !exportStatus.completed) {
            if (exportStatus.message.isNotBlank()) exportingProjectId = null
        }
    }
    var permissionGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context,
            Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> permissionGranted = granted }
    // Notification permission is requested only when the creator starts export.
    val exportNotificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Export continues even if notification permission is declined. */ }
    // RECORD_AUDIO is only for the live analyser on the player's audio session (AudioPlaybackCapture).
    // The visualizer and the export work from the file's PCM analysis without it, so ask on the first
    // playback instead of on app launch, and only once per process so a "no" is not repeated.
    LaunchedEffect(currentScreen, audioSessionId, permissionGranted) {
        val playingScreen = currentScreen == "player" || currentScreen == "editor"
        if (playingScreen && !permissionGranted && !askedForAudioCapture && audioSessionId > 0) {
            askedForAudioCapture = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Redesign "Músicas": what the library mini-player is playing (outside any project).
    var musicNowPlaying by remember { mutableStateOf<LocalTrack?>(null) }
    fun useTrack(uri: Uri, displayName: String) {
            musicNowPlaying = null
            player.pause()
            player.clearMediaItems()
            // B2.1: hand-edited kicks belong to the old song.
            if (uri != selectedMusicUri && settings.kickEdits.isNotEmpty()) settings = settings.copy(kickEdits = "")
            selectedMusicUri = uri
            musicName = displayName
            beatSyncSession.open(uri)
            pendingAutoPreset = if (settings.autoPresetOnImport && activeProjectId != null)
                uri.toString() else null
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            player.play()
            activeProjectId?.let { id ->
                StudioProjectLibrary.save(context, id, settings, uri, displayName)
                workspaceProjects = StudioProjectLibrary.list(context)
            }
            currentScreen = "editor"
    }
    // Rodada C: the analyzed track picks the template once per import. The
    // profile is built from the same timeline the preview/export already use.
    LaunchedEffect(beatSyncStatus.phase, pendingAutoPreset) {
        if (pendingAutoPreset == null) return@LaunchedEffect
        when (beatSyncStatus.phase) {
            BeatSyncPhase.READY -> {
                val profile = beatSyncSession.bridge.profile() ?: return@LaunchedEffect
                val choice = AutoPreset.choose(profile)
                settings = AutoPreset.apply(settings, choice)
                pendingAutoPreset = null
                Toast.makeText(context, "Auto-preset: " + choice.preset.label +
                    " (" + choice.reason + ")", Toast.LENGTH_SHORT).show()
            }
            BeatSyncPhase.FALLBACK -> pendingAutoPreset = null
            else -> Unit
        }
    }
    LaunchedEffect(settings.kickEdits) {
        beatSyncSession.bridge.setKickEdits(KickEdits.decode(settings.kickEdits))
    }
    LaunchedEffect(settings.beatGridLock) { beatSyncSession.bridge.setGridLock(settings.beatGridLock) }
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            // SAF persisted URI lets a project reopen its track after app restart.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val displayName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME),
                    null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Faixa selecionada"
            useTrack(uri, displayName)
        }
    }

    val saveBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            exportScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val content = StudioProjectLibrary.exportBackup(context)
                        val output = context.contentResolver.openOutputStream(uri, "w")
                            ?: error("Não foi possível abrir o arquivo escolhido.")
                        output.bufferedWriter(Charsets.UTF_8).use { it.write(content) }
                    }
                }.onSuccess {
                    Toast.makeText(context,
                        "Backup salvo! Guarde o JSON. As músicas não são incluídas.",
                        Toast.LENGTH_LONG).show()
                }.onFailure { error ->
                    Toast.makeText(context,
                        "Erro ao exportar backup: " + (error.message ?: "desconhecido"),
                        Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Complete backup (1.63.0): one ZIP with projects, songs and images, so
    // work can move between the stable/Alpha/Beta packages (or phones) even
    // when Android refuses to update an old install in place.
    val saveCompleteBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            exportScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val output = context.contentResolver.openOutputStream(uri, "w")
                            ?: error("Não foi possível abrir o arquivo escolhido.")
                        output.use { StudioCompleteBackup.export(context, it) }
                    }
                }.onSuccess { report ->
                    Toast.makeText(context, backupReportText(
                        "Backup completo salvo", report), Toast.LENGTH_LONG).show()
                }.onFailure { error ->
                    Toast.makeText(context,
                        "Erro ao exportar backup completo: " +
                            (error.message ?: "desconhecido"),
                        Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Block 66: check of the last restore, kept visible in Exportações
    // (migration guide) instead of only flashing in a toast.
    var lastRestoreReport by remember { mutableStateOf<BackupReport?>(null) }
    val restoreBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            exportScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("Arquivo não encontrado.")
                        input.use { stream ->
                            // ZIP (complete backup) or JSON (settings-only,
                            // including backups made by older versions).
                            val buffered = java.io.BufferedInputStream(stream)
                            buffered.mark(4)
                            val magic = ByteArray(4)
                            val read = buffered.read(magic)
                            buffered.reset()
                            if (read == 4 && magic[0] == 'P'.code.toByte() &&
                                magic[1] == 'K'.code.toByte()) {
                                StudioCompleteBackup.import(context, buffered)
                            } else {
                                val count = StudioProjectLibrary.importBackup(
                                    context, readLimitedBackup(buffered))
                                BackupReport(count, 0, listOf(
                                    "Backup só de configurações: selecione as " +
                                        "músicas de novo em cada projeto."))
                            }
                        }
                    }
                }.onSuccess { report ->
                    workspaceProjects = StudioProjectLibrary.list(context)
                    lastRestoreReport = report
                    Toast.makeText(context, backupReportText(
                        "Backup restaurado", report) +
                        " Confira o resumo em Exportações.",
                        Toast.LENGTH_LONG).show()
                }.onFailure { error ->
                    Toast.makeText(context,
                        "Backup não importado: " + (error.message ?: "arquivo inválido"),
                        Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val batchUri by EternoExportMonitor.lastBatchUri.collectAsState()
    LaunchedEffect(batchUri) { batchUri?.let { lastExportUri = it } }

    fun startBatch(items: List<BatchItem>, folder: Uri, options: EternoExportOptions, clipMs: Long, message: String) {
        EternoExportMonitor.lastBatchUri.value = null
        lastExportUri = null
        exportStatus = EternoExportStatus(true, 0, message)
        EternoExportMonitor.status.value = exportStatus
        runCatching {
            ContextCompat.startForegroundService(context,
                EternoExportForegroundService.batchIntent(context.applicationContext, items,
                    folder, settings, options, clipMs))
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) {
                exportNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.onFailure { error ->
            val failed = EternoExportStatus(message =
                "Não foi possível iniciar a fila: " + (error.message ?: "erro"))
            EternoExportMonitor.status.value = failed
            exportStatus = failed
        }
    }

    /** Queue: one TikTok drop clip per song into one folder, rendered by the service. */
    fun exportBatch(songs: List<Uri>, folder: Uri, options: EternoExportOptions) {
        if (songs.isEmpty()) return
        player.pause()
        val resolver = context.contentResolver
        runCatching { resolver.takePersistableUriPermission(folder,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        val named = songs.map { uri ->
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = runCatching {
                resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: "Musica"
            uri.toString() to name
        }
        val label = sceneLabel(settings.scene)
        startBatch(EternoBatchExport.plan(label, named), folder, options, EternoTikTokExport.DEFAULT_CLIP_MS,
            "Preparando fila de ${named.size} músicas…")
    }

    /** 1.54.0: several Shorts of the open song, one per best moment, into one folder. */
    fun exportMoments(count: Int, clipMs: Long, folder: Uri, options: EternoExportOptions) {
        val source = selectedMusicUri
        if (source == null) {
            exportStatus = EternoExportStatus(message = "Selecione uma música antes de exportar")
            return
        }
        player.pause()
        runCatching { context.contentResolver.takePersistableUriPermission(folder,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        runCatching { context.contentResolver.takePersistableUriPermission(source, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val items = EternoBatchExport.moments(sceneLabel(settings.scene), source.toString(), musicName, count)
        startBatch(items, folder, options.copy(endMs = clipMs), clipMs, "Preparando ${items.size} Shorts…")
    }

    fun exportPickedFile(destination: Uri?) {
        val options = pendingExport
        val source = selectedMusicUri
        pendingExport = null
        if (destination != null && options != null && source != null) {
            player.pause()
            lastExportUri = destination
            exportingProjectId = activeProjectId
            val exportSettings = if (options.hideTimecode) settings.copy(showTimecode = false)
                else settings
            if (!exportStatus.running) { // E2.1: a queued video keeps the current progress on screen
                exportStatus = EternoExportStatus(true,0,"Preparando exportação…")
                EternoExportMonitor.status.value=exportStatus
            }
            // The service owns the encoder; it survives navigating away from this screen.
            runCatching {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        destination,Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                }
                ContextCompat.startForegroundService(context,
                    EternoExportForegroundService.startIntent(
                        context.applicationContext,source,destination,exportSettings,options))
                if (Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context,
                        Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED) {
                    exportNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.onFailure { error ->
                val failed=EternoExportStatus(message=
                    "Não foi possível iniciar exportação: "+(error.message ?: "erro"))
                EternoExportMonitor.status.value=failed
                exportStatus=failed
            }
        }
    }

    val saveMp4 = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri: Uri? -> exportPickedFile(uri) }
    val saveWebm = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/webm")
    ) { uri: Uri? -> exportPickedFile(uri) }

    fun saveActiveProject(): Boolean {
        val id = activeProjectId
        val saved = if (id != null) {
            StudioProjectLibrary.save(context, id, settings, selectedMusicUri,
                musicName.takeIf { selectedMusicUri != null })
        } else {
            VisualizerProjectStore.save(context, settings)
        }
        if (saved) workspaceProjects = StudioProjectLibrary.list(context)
        return saved
    }

    fun openProject(id: String) {
        val document = StudioProjectLibrary.open(context, id)
        if (document == null) {
            Toast.makeText(context, "Projeto indisponível. Nenhum dado foi alterado.",
                Toast.LENGTH_LONG).show()
            return
        }
        // Persist the outgoing composition before switching to another saved project.
        if (activeProjectId != null && activeProjectId != id) saveActiveProject()
        musicNowPlaying = null
        player.pause()
        player.clearMediaItems()
        beatSyncSession.clear()
        position = 0L
        duration = 0L
        isPlaying = false
        selectedMusicUri = null
        musicName = "Nenhuma faixa selecionada"
        settings = document.settings
        activeProjectId = id
        document.project.audioUri?.let { savedUri ->
            runCatching {
                val uri = Uri.parse(savedUri)
                player.setMediaItem(MediaItem.fromUri(uri))
                player.prepare()
                beatSyncSession.open(uri)
                selectedMusicUri = uri
                musicName = document.project.audioName ?: "Faixa vinculada"
            }.onFailure {
                player.clearMediaItems()
                beatSyncSession.clear()
                Toast.makeText(context,
                    "Áudio indisponível. Importe a faixa novamente no editor.",
                    Toast.LENGTH_LONG).show()
            }
        }
        currentScreen = "editor"
    }

    fun createProject(name: String, initial: VisualizerSettings = VisualizerSettings()) {
        // Teste Sync leve: um template só, o padrão Shorts Barras do Baile.
        val start = if (AveeSyncTest.enabled && initial.scene != StudioScene.LYRICS)
            StudioPreset.SHORT_BARRAS_BAILE.curatedFor(initial) else initial
        val project = StudioProjectLibrary.create(context, name, start)
        if (project == null) {
            Toast.makeText(context, "Não foi possível criar o projeto (limite de 60).",
                Toast.LENGTH_LONG).show()
            return
        }
        workspaceProjects = StudioProjectLibrary.list(context)
        openProject(project.id)
    }

    // Debounced snapshots: no per-frame writes, and no changes to the audio/GPU engines.
    // Serializar o projeto e gravar no SharedPreferences é I/O de disco; roda em IO para
    // não travar a prévia a cada 900 ms de edição. Só a lista volta para o estado da UI.
    LaunchedEffect(activeProjectId, settings, selectedMusicUri, musicName) {
        val id = activeProjectId ?: return@LaunchedEffect
        delay(900L)
        val snapshot = settings
        val audioUri = selectedMusicUri
        val audioName = musicName.takeIf { selectedMusicUri != null }
        val saved = withContext(Dispatchers.IO) {
            StudioProjectLibrary.save(context, id, snapshot, audioUri, audioName)
        }
        if (saved) workspaceProjects = withContext(Dispatchers.IO) {
            StudioProjectLibrary.list(context)
        }
    }

    // Goal d: an interruption (call, lock, app switch) must not lose the last
    // second of edits waiting in the 900 ms debounce. Save at once on ON_STOP,
    // before Android may kill the process in the background.
    val latestSave = rememberUpdatedState(newValue = {
        val id = activeProjectId
        // Same scope as the debounced autosave: only an open project.
        if (id != null) StudioProjectLibrary.save(context, id, settings, selectedMusicUri,
            musicName.takeIf { selectedMusicUri != null })
    })
    DisposableEffect(context) {
        val lifecycle = (context as? androidx.activity.ComponentActivity)?.lifecycle
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                runCatching { latestSave.value() }
                    .onFailure { android.util.Log.w("EternoSave", "salvar ao sair falhou", it) }
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    // Preserva o modo imersivo validado na versão anterior.
    DisposableEffect(currentScreen) {
        val activity = context as? android.app.Activity
        val window = activity?.window
        if (window != null && currentScreen == "editor") {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.navigationBars())
            }
        }
        onDispose {
            if (window != null && currentScreen == "editor") {
                WindowInsetsControllerCompat(window, window.decorView)
                    .show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onAudioSessionIdChanged(sessionId: Int) { audioSessionId = sessionId }
        }
        player.addListener(listener)
        audioSessionId = player.audioSessionId
        onDispose {
            exportJob?.cancel()
            player.removeListener(listener)
            player.release()
        }
    }

    DisposableEffect(player, permissionGranted, currentScreen, audioSessionId) {
        var analyzer: AudioAnalyzer? = null
        if (permissionGranted && (currentScreen == "player" || currentScreen == "editor") && audioSessionId > 0) {
            try {
                analyzer = AudioAnalyzer(audioSessionId) { samples -> audioLevels.value = samples }
                analyzer?.start()
            } catch (error: Exception) {
                android.util.Log.e("Eterno", "Falha na análise da sessão", error)
                analyzer?.stop()
            }
        }
        onDispose {
            analyzer?.stop()
            audioLevels.value = List(64) { 0f }
        }
    }

    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0L)
            duration = player.duration.coerceAtLeast(0L)
            delay(if (currentScreen == "editor") 120L else 350L)
        }
    }

    // Player reads stay on its application thread (main); the GL thread sees only an atomic anchor.
    LaunchedEffect(player, beatSyncSession) {
        while (true) {
            beatSyncSession.bridge.publishPlayback(
                player.currentPosition.coerceAtLeast(0L),
                player.isPlaying,
                player.playbackParameters.speed,
                player.mediaItemCount > 0
            )
            delay(16L)
        }
    }

    Box(Modifier.fillMaxSize().background(Night).statusBarsPadding()) {
        when (currentScreen) {
            "editor" -> VisualizerEditor(VisualizerEditorArgs(
                levelsFlow = audioLevels, settings = settings, musicName = musicName,
                projectName = workspaceProjects.firstOrNull { it.id == activeProjectId }?.name ?: "Projeto",
                onPickAudio = { pickMusic.launch(arrayOf("audio/*")) },
                beatSync = beatSyncSession.bridge, beatSyncStatus = beatSyncStatus, durationMs = duration,
                positionMs = position, isPlaying = isPlaying,
                onSeekTo = { player.seekTo(it) },
                onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                onSettingsChange = { settings = it },
                onBack = {
                    saveActiveProject()
                    player.pause()
                    currentScreen = "home"
                },
                exportStatus = exportStatus,
                exportedUri = lastExportUri,
                onBatchExport = { songs, folder, options -> exportBatch(songs, folder, options) },
                onMomentsExport = { count, clipMs, folder, options -> exportMoments(count, clipMs, folder, options) },
                musicUri = selectedMusicUri,
                projectId = activeProjectId,
                onExport = { options ->
                    if (selectedMusicUri == null) {
                        exportStatus = EternoExportStatus(message = "Selecione uma música antes de exportar")
                    } else if (!beatSyncSession.bridge.hasTimeline()) {
                        exportStatus = EternoExportStatus(message = "Aguarde a análise PCM terminar")
                    } else {
                        if (!exportStatus.running) exportStatus = EternoExportStatus()
                        pendingExport = options
                        if(options.codec.container == "webm") saveWebm.launch(options.fileName)
                        else saveMp4.launch(options.fileName)
                    }
                },
                onCancelExport = {
                    runCatching { context.startService(
                        EternoExportForegroundService.cancelIntent(context)) }
                    exportStatus=EternoExportStatus(message="Cancelando exportação…")
                },
                onDismissExport = { if (!exportStatus.running) exportStatus = EternoExportStatus() },
                onSave = {
                    activeProjectId?.let { ProjectThumbnails.request(context, it) }
                    saveActiveProject()
                },
                onReanalyzeKicks = { beatSyncSession.reanalyze() }
            ))
            "player" -> EternoPlayer(
                levelsFlow = audioLevels, settings = settings,
                name = musicName, isPlaying = isPlaying,
                position = position, duration = duration,
                onBack = { currentScreen = "home" },
                onEdit = { currentScreen = "editor" },
                onPick = { pickMusic.launch(arrayOf("audio/*")) },
                onPlayPause = { if (player.isPlaying) player.pause() else player.play() },
                onSeek = { fraction ->
                    if (duration > 0L) player.seekTo((duration * fraction).toLong())
                }
            )
            else -> EternoMainShell(tab = mainTab, onTab = { mainTab = it },
                exporting = exportStatus.running) {
                val importMusic = {
                    // A cancelled file picker leaves an editable empty project.
                    val created = StudioProjectLibrary.create(context,
                        "Projeto " + (workspaceProjects.size + 1))
                    if (created != null) {
                        workspaceProjects = StudioProjectLibrary.list(context)
                        openProject(created.id)
                        pickMusic.launch(arrayOf("audio/*"))
                    } else {
                        Toast.makeText(context, "Biblioteca cheia ou armazenamento indisponível.",
                            Toast.LENGTH_LONG).show()
                    }
                }
                val newProject = { createProject("Projeto " + (workspaceProjects.size + 1)) }
                // Lyrics Studio: its own kind of project (background + animated text), then pick the song.
                val newLyrics = {
                    val created = StudioProjectLibrary.create(context,
                        "Lyrics " + (workspaceProjects.count { it.scene == StudioScene.LYRICS } + 1),
                        VisualizerSettings(scene = StudioScene.LYRICS, gpuPreviewEnabled = true, showPerformanceHud = false,
                            lyrics = LyricsTrack(enabled = true)))
                    if (created != null) {
                        workspaceProjects = StudioProjectLibrary.list(context)
                        openProject(created.id)
                        pickMusic.launch(arrayOf("audio/*"))
                    } else {
                        Toast.makeText(context, "Biblioteca cheia ou armazenamento indisponível.",
                            Toast.LENGTH_LONG).show()
                    }
                }
                val fromTemplate = { preset: StudioPreset ->
                    val fresh = preset.curatedFor(VisualizerSettings())
                    // The channel kit dresses every new Cover Stage project.
                    createProject(preset.label,
                        if (fresh.isCoverStage) CoverChannelKit.applyTo(CoverChannelKit.load(context), fresh) else fresh)
                }
                val exportingId = if (exportStatus.running) exportingProjectId else null
                when (mainTab) {
                    MainTab.HOME -> HomeTab(
                        projects = workspaceProjects, exportingId = exportingId,
                        hasSession = player.currentMediaItem != null,
                        onOpen = { openProject(it) }, onNew = newProject, onImport = importMusic,
                        onTemplate = fromTemplate, onGo = { mainTab = it },
                        onResumeSession = { currentScreen = "player" }, onNewLyrics = newLyrics)
                    MainTab.MUSIC -> MusicTab(
                        nowPlaying = musicNowPlaying, isPlaying = isPlaying,
                        onPlay = { track ->
                            // Listening only: no project changes until "Usar no visualizer".
                            if (activeProjectId != null) saveActiveProject()
                            player.pause()
                            player.setMediaItem(MediaItem.fromUri(track.uri))
                            player.prepare()
                            player.play()
                            musicNowPlaying = track
                        },
                        onTogglePlay = { if (player.isPlaying) player.pause() else player.play() },
                        onUse = { track ->
                            val created = StudioProjectLibrary.create(context, track.title.take(40))
                            if (created != null) {
                                workspaceProjects = StudioProjectLibrary.list(context)
                                openProject(created.id)
                                useTrack(track.uri, track.title)
                            } else {
                                Toast.makeText(context, "Biblioteca cheia ou armazenamento indisponível.",
                                    Toast.LENGTH_LONG).show()
                            }
                        },
                        onPickFile = { importMusic() })
                    MainTab.CREATE -> CreateTab(onNew = newProject, onImport = importMusic,
                        onTemplate = fromTemplate, onNewLyrics = newLyrics)
                    MainTab.LIBRARY -> LibraryTab(
                        projects = workspaceProjects, exportingId = exportingId,
                        onOpen = { openProject(it) },
                        onRename = { id, name ->
                            if (StudioProjectLibrary.rename(context, id, name))
                                workspaceProjects = StudioProjectLibrary.list(context)
                        },
                        onDuplicate = { id ->
                            val duplicate = StudioProjectLibrary.duplicate(context, id)
                            if (duplicate != null) workspaceProjects = StudioProjectLibrary.list(context)
                            else Toast.makeText(context, "Não foi possível duplicar.",
                                Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { id ->
                            if (StudioProjectLibrary.delete(context, id)) {
                                ProjectThumbnails.delete(context, id)
                                workspaceProjects = StudioProjectLibrary.list(context)
                                if (activeProjectId == id) activeProjectId = null
                            }
                        },
                        onNew = newProject)
                    MainTab.EXPORTS -> ExportsTab(
                        status = exportStatus, lastExportUri = lastExportUri,
                        exportingName = workspaceProjects.firstOrNull { it.id == exportingProjectId }?.name,
                        exported = workspaceProjects.filter { it.exportedAt > 0L },
                        onOpenExport = { uri ->
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/*")
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }.onFailure {
                                Toast.makeText(context, "Nenhum app para abrir o vídeo.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenProject = { openProject(it) },
                        backup = BackupActions(
                            onCompleteBackup = {
                                if (activeProjectId != null && !saveActiveProject()) {
                                    Toast.makeText(context,
                                        "Salve o projeto antes de criar o backup.",
                                        Toast.LENGTH_LONG).show()
                                } else {
                                    saveCompleteBackup.launch(
                                        "EternoStudio-Backup-completo.zip")
                                }
                            },
                            onSettingsBackup = {
                                if (activeProjectId != null && !saveActiveProject()) {
                                    Toast.makeText(context,
                                        "Salve o projeto antes de criar o backup.",
                                        Toast.LENGTH_LONG).show()
                                } else {
                                    saveBackup.launch("EternoStudio-Backup.json")
                                }
                            },
                            onRestore = {
                                restoreBackup.launch(arrayOf(
                                    "application/zip", "application/json",
                                    "text/plain", "*/*"))
                            },
                            hasProjects = workspaceProjects.isNotEmpty(),
                            lastRestore = lastRestoreReport))
                }
            }
        }
    }
    }
}

/** Honest PT-BR summary: what went in, and exactly what was left out. */
private fun backupReportText(action: String, report: BackupReport): String {
    val base = action + ": " + report.projects + " projeto(s), " +
        report.projectsWithAudio + " com música, " +
        report.projectsWithCover + " com capa" +
        if (report.mediaFiles > 0) ", " + report.mediaFiles + " arquivo(s) de mídia."
        else "."
    if (report.warnings.isEmpty()) return base
    val shown = report.warnings.take(3).joinToString(" ")
    val extra = if (report.warnings.size > 3)
        " (+" + (report.warnings.size - 3) + " avisos)" else ""
    return base + " Atenção: " + shown + extra
}

/** Limit untrusted SAF input before parsing JSON to avoid oversized allocations. */
private fun readLimitedBackup(input: InputStream): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    var total = 0
    while (true) {
        val length = input.read(buffer)
        if (length < 0) break
        if (length == 0) continue
        total += length
        require(total <= StudioBackupFormat.MAX_BYTES) {
            "Arquivo maior que o limite de 4 MB."
        }
        output.write(buffer, 0, length)
    }
    return output.toString(Charsets.UTF_8.name())
}

@Composable
private fun EternoPlayer(
    levelsFlow: StateFlow<List<Float>>, settings: VisualizerSettings,
    name: String, isPlaying: Boolean, position: Long, duration: Long,
    onBack: () -> Unit, onEdit: () -> Unit,
    onPick: () -> Unit, onPlayPause: () -> Unit, onSeek: (Float) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().navigationBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(58.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(onClick = onBack) { Text("‹  Início", color = Grey) }
            Text("ETERNO  /  PLAYER", color = White, fontSize = 13.sp,
                letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
            Text("LIVE", color = EternoColors.Success, fontSize = 10.sp)
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center
        ) {
            val previewSide = maxWidth.coerceAtMost(maxHeight)
            Box(
                Modifier.size(previewSide).clip(RoundedCornerShape(20.dp))
                    .background(SurfaceColor)
            ) {
                AudioVisualizer(Modifier.fillMaxSize(), levelsFlow, settings)
                Text("ETERNO  /  AUDIO REACTIVE",
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
                    color = White.copy(alpha = .48f), fontSize = 9.sp, letterSpacing = 1.3.sp)
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(name, color = White, fontSize = 17.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("PRÉVIA EM TEMPO REAL", color = Grey, fontSize = 10.sp,
            letterSpacing = 1.5.sp)
        Spacer(Modifier.height(12.dp))
        Slider(
            value = if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
            onValueChange = onSeek,
            colors = SliderDefaults.colors(thumbColor = Purple, activeTrackColor = Purple)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(position), color = Grey, fontSize = 11.sp)
            Text(formatTime(duration), color = Grey, fontSize = 11.sp)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlinedButton(onClick = onPick, modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, EternoColors.Border)) {
                Text("Trocar faixa", color = White, fontSize = 12.sp)
            }
            Button(onClick = onPlayPause, modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = SurfaceColor)) {
                Text(if (isPlaying) "❚❚  Pausar" else "▶  Reproduzir",
                    color = White, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onEdit, modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Purple)
        ) {
            Text("✦  Abrir Eterno Studio", color = Night, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(17.dp))
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1000L
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}
