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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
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
        CrashLog.install(this)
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
        // A process restored from the background must not import the same file twice.
        if (savedInstanceState == null) ExternalVizIntake.fromIntent(intent)?.let(ExternalVizInbox::post)
        setContent {
            EternoTheme { EternoApp() }
        }
    }

    // singleTask: a .viz opened while the app is running arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ExternalVizIntake.fromIntent(intent)?.let(ExternalVizInbox::post)
    }
}

@OptIn(UnstableApi::class)
@Composable
fun EternoApp() {
    val context = LocalContext.current
    val exportScope = rememberCoroutineScope()
    val progressHandler = remember { Handler(Looper.getMainLooper()) }
    val player = remember { ExoPlayer.Builder(context).build() }
    val audioLevels = remember { MutableStateFlow(List(64) { 0f }) }
    val beatSyncSession = remember { BeatSyncSession(context.applicationContext) }
    val beatSyncStatus by beatSyncSession.status.collectAsState()
    DisposableEffect(beatSyncSession) {
        onDispose { beatSyncSession.close() }
    }
    // Não coletar o FFT como estado Compose: isso recompunha o player/Studio em cada captura.
    // O Visual Engine lê o StateFlow diretamente no seu frame loop.

    var currentScreen by remember { mutableStateOf("home") }
    // Phase 3 (550): main areas; the editor and player open full screen outside them.
    var mainTab by remember { mutableStateOf(MainTab.HOME) }
    var exportingProjectId by remember { mutableStateOf<String?>(null) }
    var settings by remember { mutableStateOf(VisualizerProjectStore.load(context)) }
    var workspaceProjects by remember { mutableStateOf(StudioProjectLibrary.list(context)) }
    var activeProjectId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        StudioProjectLibrary.migrateLegacyOnce(context)
        workspaceProjects = StudioProjectLibrary.list(context)
    }
    var musicName by remember { mutableStateOf("Nenhuma música selecionada") }
    // Rodada C: waiting for the analysis of a freshly imported track to choose
    // the template. Cleared as soon as it is applied (or the analysis fails).
    var pendingAutoPreset by remember { mutableStateOf<String?>(null) }
    var audioSessionId by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var selectedMusicUri by remember { mutableStateOf<Uri?>(null) }
    // .viz album-art images show the cover embedded in the chosen song.
    LaunchedEffect(selectedMusicUri) {
        val uri = selectedMusicUri
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            AlbumArtStore.loadFrom(context.applicationContext, uri)
        }
    }
    var exportStatus by remember { mutableStateOf(EternoExportStatus()) }
    val serviceExportStatus by EternoExportMonitor.status.collectAsState()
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
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var pendingExport by remember { mutableStateOf<EternoExportOptions?>(null) }
    var lastExportUri by remember { mutableStateOf<Uri?>(null) }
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
    var askedForAudioCapture by remember { mutableStateOf(false) }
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

    val restoreBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            exportScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val input = context.contentResolver.openInputStream(uri)
                            ?: error("Arquivo não encontrado.")
                        val raw = input.use(::readLimitedBackup)
                        StudioProjectLibrary.importBackup(context, raw)
                    }
                }.onSuccess { count ->
                    workspaceProjects = StudioProjectLibrary.list(context)
                    Toast.makeText(context,
                        count.toString() + " projeto(s) restaurado(s). Revincule os áudios.",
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
        val items = EternoBatchExport.plan(label, named)
        EternoExportMonitor.lastBatchUri.value = null
        lastExportUri = null
        exportStatus = EternoExportStatus(true, 0, "Preparando fila de ${items.size} músicas…")
        EternoExportMonitor.status.value = exportStatus
        runCatching {
            ContextCompat.startForegroundService(context,
                EternoExportForegroundService.batchIntent(context.applicationContext, items,
                    folder, settings, options))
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
        val project = StudioProjectLibrary.create(context, name, initial)
        if (project == null) {
            Toast.makeText(context, "Não foi possível criar o projeto (limite de 60).",
                Toast.LENGTH_LONG).show()
            return
        }
        workspaceProjects = StudioProjectLibrary.list(context)
        openProject(project.id)
    }

    // The previous run crashed: show the report once so it can be copied and sent.
    var crashReport by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        crashReport = withContext(Dispatchers.IO) { CrashLog.read(context) }
    }
    crashReport?.let { report ->
        val dismiss: () -> Unit = {
            crashReport = null
            exportScope.launch(Dispatchers.IO) { CrashLog.clear(context) }
        }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("O app fechou na última vez") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    Text("Toque em Copiar e envie este texto para corrigirmos.", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(report, fontSize = 10.sp, lineHeight = 13.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("Erro do Eterno Studio", report))
                    Toast.makeText(context, "Erro copiado", Toast.LENGTH_SHORT).show()
                    dismiss()
                }) { Text("Copiar") }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text("Fechar") } }
        )
    }

    // A .viz received from another app becomes a new project and is imported
    // by the editor through the same path as its own "Importar .viz" button.
    var incomingVizUri by remember { mutableStateOf<Uri?>(null) }
    val externalViz by ExternalVizInbox.uri.collectAsState()
    LaunchedEffect(externalViz) {
        val uri = externalViz ?: return@LaunchedEffect
        ExternalVizInbox.consume()
        val (isZip, name) = withContext(Dispatchers.IO) {
            ExternalVizIntake.isZip(context, uri) to ExternalVizIntake.displayName(context, uri)
        }
        if (!isZip) {
            Toast.makeText(context, "Este arquivo não é um tema .viz válido.", Toast.LENGTH_LONG).show()
            return@LaunchedEffect
        }
        val before = activeProjectId
        createProject(ExternalVizIntake.projectNameFor(name))
        // Never import over the open project when creation failed (60-project limit).
        if (activeProjectId != null && activeProjectId != before && currentScreen == "editor")
            incomingVizUri = uri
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
                player.playbackParameters.speed
            )
            delay(25L)
        }
    }

    Box(Modifier.fillMaxSize().background(Night).statusBarsPadding()) {
        when (currentScreen) {
            "editor" -> VisualizerEditor(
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
                musicUri = selectedMusicUri,
                projectId = activeProjectId,
                incomingVizUri = incomingVizUri,
                onIncomingVizConsumed = { incomingVizUri = null },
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
                }
            )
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
                    createProject(preset.label, preset.curatedFor(VisualizerSettings()))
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
                        onBackup = {
                            if (activeProjectId != null && !saveActiveProject()) {
                                Toast.makeText(context, "Salve o projeto antes de criar o backup.",
                                    Toast.LENGTH_LONG).show()
                            } else {
                                saveBackup.launch("EternoStudio-Backup.json")
                            }
                        },
                        onRestore = { restoreBackup.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        hasProjects = workspaceProjects.isNotEmpty())
                }
            }
        }
    }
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
