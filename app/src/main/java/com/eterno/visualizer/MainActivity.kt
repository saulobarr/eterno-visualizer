
package com.eterno.visualizer

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.flow.MutableStateFlow


private val Background = Color(0xFF0B0B11)
private val CardColor = Color(0xFF181821)
private val Accent = Color(0xFF9B6DFF)
private val Muted = Color(0xFFAAAAB8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                EternoApp()
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun EternoApp() {
    val context = androidx.compose.ui.platform.LocalContext.current

    val player = remember {
        ExoPlayer.Builder(context).build()

    }

val audioLevels = remember {
    MutableStateFlow(List(64) { 0f })
}

val visualizerLevels by audioLevels.collectAsState()

var audioPermissionGranted by remember {
    mutableStateOf(
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    )
}

val audioPermissionLauncher =
    rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        audioPermissionGranted = granted
    }


    var currentScreen by remember { mutableStateOf("home") }

    // No Studio, a barra inferior fica oculta. Um gesto na borda a revela temporariamente.
    DisposableEffect(currentScreen) {
        val activity = context as? android.app.Activity
        val window = activity?.window
        if (window != null && currentScreen == "editor") {
            val controller = WindowInsetsControllerCompat(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        }
        onDispose {
            if (window != null && currentScreen == "editor") {
                WindowInsetsControllerCompat(window, window.decorView)
                    .show(WindowInsetsCompat.Type.navigationBars())
            }
        }
    }
    var studioSettings by remember { mutableStateOf(VisualizerSettings()) }
    var audioSessionId by remember { mutableIntStateOf(0) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var musicName by remember { mutableStateOf("Nenhuma música selecionada") }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }


LaunchedEffect(Unit) {
    if (!audioPermissionGranted) {
        audioPermissionLauncher.launch(
            Manifest.permission.RECORD_AUDIO
        )
    }
}


    val musicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            musicName = uri.lastPathSegment
                ?.substringAfterLast("/")
                ?: "Música selecionada"

            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            player.play()
            isPlaying = true
            currentScreen = "player"
        }
    }

    
    
DisposableEffect(player) {
    val listener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            isPlaying = playing
        }

        override fun onAudioSessionIdChanged(sessionId: Int) {
            audioSessionId = sessionId
        }
    }

    player.addListener(listener)
    audioSessionId = player.audioSessionId

    onDispose {
        player.removeListener(listener)
        player.release()
    }
}


DisposableEffect(
    player,
    audioPermissionGranted,
    currentScreen,
    audioSessionId
) {

    var analyzer: AudioAnalyzer? = null

    if (audioPermissionGranted && (currentScreen == "player" || currentScreen == "editor")) {
        val sessionId = audioSessionId

        if (sessionId > 0) {
            try {
                analyzer = AudioAnalyzer(sessionId) { levels ->
                    audioLevels.value = levels
                }
                analyzer?.start()
            } catch (e: Exception) {
                android.util.Log.e(
                    "EternoVisualizer",
                    "Erro ao iniciar análise de áudio",
                    e
                )
                analyzer?.stop()
            }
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
            delay(500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        if (currentScreen == "editor") {
            VisualizerEditor(
                levels = visualizerLevels,
                settings = studioSettings,
                musicName = musicName,
                onSettingsChange = { studioSettings = it },
                onBack = { currentScreen = "player" }
            )
        } else if (currentScreen == "player") {
            PlayerScreen(
                musicName = musicName,
                isPlaying = isPlaying,
                position = position,
                duration = duration,
                levels = visualizerLevels,
                settings = studioSettings,
                onEdit = { currentScreen = "editor" },
                onBack = { currentScreen = "home" },
                onChooseMusic = {
                    musicPicker.launch(arrayOf("audio/*"))
                },
                onPlayPause = {
                    if (player.isPlaying) player.pause()
                    else player.play()
                },
                onSeek = { fraction ->
                    if (duration > 0) {
                        player.seekTo((duration * fraction).toLong())
                    }
                }
            )
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp)
            ) {
                Spacer(Modifier.height(22.dp))

                Text(
                    "ETERNO",
                    color = Color.White,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 3.sp
                )

                Text(
                    "VISUALIZER",
                    color = Accent,
                    fontSize = 12.sp,
                    letterSpacing = 5.sp
                )

                Spacer(Modifier.height(38.dp))

                Text(
                    "Sua criatividade começa aqui.",
                    color = Color.White,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 32.sp
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    "Transforme suas músicas em experiências visuais.",
                    color = Muted,
                    fontSize = 14.sp
                )

                Spacer(Modifier.height(30.dp))

                Button(
                    onClick = {
                        musicPicker.launch(arrayOf("audio/*"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent
                    )
                ) {
                    Text(
                        "＋  Criar novo projeto",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(38.dp))

                Text(
                    "Ferramentas",
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(16.dp))

                ToolCard(
                    "◉",
                    "Music Visualizer",
                    "Importe uma música para começar."
                ) {
                    musicPicker.launch(arrayOf("audio/*"))
                }

                Spacer(Modifier.height(12.dp))

                ToolCard(
                    "♫",
                    "Lyrics Studio",
                    "Em desenvolvimento."
                ) {}

                Spacer(Modifier.height(12.dp))

                ToolCard(
                    "▣",
                    "Meus projetos",
                    "Em desenvolvimento."
                ) {}

                Spacer(Modifier.height(32.dp))

                Text(
                    "ETERNO VISUALIZER  •  v0.3.0",
                    color = Muted,
                    fontSize = 11.sp
                )
            }

            NavigationBar(containerColor = CardColor) {
                listOf("Início", "Projetos", "Ajustes")
                    .forEachIndexed { index, title ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = {
                                Text(
                                    when (index) {
                                        0 -> "⌂"
                                        1 -> "▣"
                                        else -> "⚙"
                                    },
                                    fontSize = 22.sp
                                )
                            },
                            label = { Text(title) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Accent,
                                selectedTextColor = Accent,
                                indicatorColor = Color(0xFF302445),
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted
                            )
                        )
                    }
            }
        }
    }
}

@Composable
fun ToolCard(
    symbol: String,
    title: String,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = CardColor
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(
                        Color(0xFF302445),
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(symbol, color = Accent, fontSize = 26.sp)
            }

            Spacer(Modifier.width(16.dp))

            Column {
                Text(
                    title,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(Modifier.height(5.dp))

                Text(
                    description,
                    color = Muted,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
fun PlayerScreen(
    levels: List<Float>,
    settings: VisualizerSettings,
    onEdit: () -> Unit,
    musicName: String,
    isPlaying: Boolean,
    position: Long,
    duration: Long,
    onBack: () -> Unit,
    onChooseMusic: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TextButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.Start)
        ) {
            Text("← Voltar", color = Accent)
        }

        Spacer(Modifier.height(32.dp))

        Text(
            "ETERNO PLAYER",
            color = Color.White,
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )

        Spacer(Modifier.height(42.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(
                    CardColor,
                    RoundedCornerShape(24.dp)
                ),
            contentAlignment = Alignment.Center
        
        
    ) {

        AudioVisualizer(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            levels = levels,
            settings = settings
        )

     }

        Spacer(Modifier.height(14.dp))

        OutlinedButton(onClick = onEdit) {
            Text("✦  Abrir Eterno Studio", color = Accent)
        }

        Spacer(Modifier.height(14.dp))

        Text(
            musicName,
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(24.dp))

        Slider(
            value = if (duration > 0)
                (position.toFloat() / duration).coerceIn(0f, 1f)
            else 0f,
            onValueChange = onSeek,
            colors = SliderDefaults.colors(
                thumbColor = Accent,
                activeTrackColor = Accent
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(formatTime(position), color = Muted)
            Text(formatTime(duration), color = Muted)
        }

        Spacer(Modifier.height(24.dp))

        Button(
            onClick = onPlayPause,
            colors = ButtonDefaults.buttonColors(
                containerColor = Accent
            ),
            modifier = Modifier
                .width(160.dp)
                .height(56.dp)
        ) {
            Text(
                if (isPlaying) "❚❚  Pausar" else "▶  Reproduzir",
                color = Color.White
            )
        }

        Spacer(Modifier.height(16.dp))

        TextButton(onClick = onChooseMusic) {
            Text("Escolher outra música", color = Accent)
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = milliseconds.coerceAtLeast(0L) / 1000
    return "%02d:%02d".format(
        seconds / 60,
        seconds % 60
    )
}