package com.eterno.visualizer

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private sealed interface LibraryState {
    data object Loading : LibraryState
    data class Ready(val tracks: List<LocalTrack>) : LibraryState
    data class Failed(val message: String) : LibraryState
}

/**
 * Redesign "Músicas": the phone's own library (MediaStore), searchable and
 * playable, with "Usar no visualizer". Permission is asked only here, with a
 * reason, and the file picker stays as the fallback.
 */
@Composable
internal fun MusicTab(
    nowPlaying: LocalTrack?, isPlaying: Boolean,
    onPlay: (LocalTrack) -> Unit, onTogglePlay: () -> Unit,
    onUse: (LocalTrack) -> Unit, onPickFile: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, MusicLibrary.permission) ==
            PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok; asked = true
    }
    val state by produceState<LibraryState>(LibraryState.Loading, granted, refresh) {
        value = if (!granted) LibraryState.Ready(emptyList()) else LibraryState.Loading
        if (!granted) return@produceState
        value = runCatching { withContext(Dispatchers.IO) { MusicLibrary.query(context) } }
            .fold({ LibraryState.Ready(it) }, { LibraryState.Failed(it.message ?: "erro desconhecido") })
    }
    var query by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(MusicLibraryLogic.View.ALL) }
    var sort by remember { mutableStateOf(MusicLibraryLogic.Sort.RECENT) }
    var group by remember { mutableStateOf<String?>(null) }
    var sortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Músicas", color = EternoColors.Text, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                    Text("Biblioteca do seu celular", color = EternoColors.Muted, fontSize = 13.sp)
                }
                TextButton(onClick = onPickFile) {
                    Icon(EternoIcons.Projects, contentDescription = null, tint = EternoColors.Accent,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Arquivo", color = EternoColors.Accent, fontSize = 13.sp)
                }
            }
            if (granted) {
                OutlinedTextField(value = query, onValueChange = { query = it.take(60); group = null },
                    leadingIcon = { Icon(EternoIcons.Search, contentDescription = null, tint = EternoColors.Muted) },
                    placeholder = { Text("Buscar título, artista ou arquivo") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MusicLibraryLogic.View.values().forEach { v ->
                        MusicChip(v.label, v == view) { view = v; group = null }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !granted -> PermissionCard(asked, onAsk = { ask.launch(MusicLibrary.permission) }, onPickFile = onPickFile)
                state is LibraryState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = EternoColors.Accent)
                }
                state is LibraryState.Failed -> Message("Não foi possível ler a biblioteca",
                    (state as LibraryState.Failed).message + ". Tente de novo ou escolha um arquivo.",
                    "Tentar de novo") { refresh++ }
                else -> {
                    val all = (state as LibraryState.Ready).tracks
                    if (all.isEmpty()) {
                        Message("Nenhuma música encontrada",
                            "O Android não listou músicas neste aparelho. Arquivos fora da biblioteca podem ser escolhidos pelo botão Arquivo.",
                            "Escolher arquivo", onPickFile)
                    } else {
                        val searched = MusicLibraryLogic.search(all, query)
                        val grouped = view in setOf(MusicLibraryLogic.View.ARTISTS, MusicLibraryLogic.View.ALBUMS,
                            MusicLibraryLogic.View.FOLDERS) && group == null
                        val list = when {
                            group != null -> MusicLibraryLogic.groups(searched, view).firstOrNull { it.first == group }?.second ?: emptyList()
                            view == MusicLibraryLogic.View.RECENT -> MusicLibraryLogic.recent(searched)
                            else -> searched
                        }.let { if (view == MusicLibraryLogic.View.RECENT && group == null) it else MusicLibraryLogic.sort(it, sort) }
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp,
                            top = 8.dp, bottom = 12.dp)) {
                            item {
                                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (group != null) {
                                        TextButton(onClick = { group = null }) {
                                            Icon(EternoIcons.Back, contentDescription = null, tint = EternoColors.Accent,
                                                modifier = Modifier.size(18.dp))
                                            Text(group!!, color = EternoColors.Accent, fontSize = 13.sp,
                                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Spacer(Modifier.weight(1f))
                                    } else {
                                        Text(if (grouped) "${MusicLibraryLogic.groups(searched, view).size} grupos"
                                            else "${list.size} músicas", color = EternoColors.Muted, fontSize = 12.sp,
                                            modifier = Modifier.weight(1f))
                                    }
                                    if (!grouped && view != MusicLibraryLogic.View.RECENT) Box {
                                        TextButton(onClick = { sortMenu = true }) {
                                            Text("Ordenar: " + sort.label, color = EternoColors.Muted, fontSize = 12.sp)
                                        }
                                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                            MusicLibraryLogic.Sort.values().forEach { s ->
                                                DropdownMenuItem(text = { Text(s.label) }, onClick = { sort = s; sortMenu = false })
                                            }
                                        }
                                    }
                                }
                            }
                            if (grouped) {
                                items(MusicLibraryLogic.groups(searched, view), key = { "g:" + it.first }) { (name, songs) ->
                                    GroupRow(name, songs.size) { group = name }
                                }
                            } else {
                                items(list, key = { it.id }) { track ->
                                    TrackRow(track, playing = nowPlaying?.id == track.id && isPlaying,
                                        onPlay = { onPlay(track) }, onUse = { onUse(track) })
                                }
                            }
                        }
                    }
                }
            }
        }
        nowPlaying?.let { MiniPlayer(it, isPlaying, onTogglePlay) { onUse(it) } }
    }
}

@Composable
private fun MusicChip(label: String, on: Boolean, onClick: () -> Unit) {
    Surface(Modifier.height(36.dp).clickable(onClick = onClick), shape = RoundedCornerShape(18.dp),
        color = if (on) EternoColors.Accent else EternoColors.Surface,
        border = BorderStroke(1.dp, if (on) EternoColors.Accent else EternoColors.Border)) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (on) EternoColors.OnAccent else EternoColors.Text, fontSize = 13.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

/** Small cache of decoded covers so scrolling back does not decode again. */
private object CoverCache {
    private val cache = android.util.LruCache<Long, android.graphics.Bitmap>(80)
    private val missing = java.util.Collections.synchronizedSet(HashSet<Long>())
    fun get(id: Long) = cache.get(id)
    fun isMissing(id: Long) = id in missing
    fun put(id: Long, bmp: android.graphics.Bitmap?) { if (bmp != null) cache.put(id, bmp) else missing.add(id) }
}

@Composable
private fun TrackArt(track: LocalTrack?, seed: Long, size: Int = 48) {
    val context = LocalContext.current
    // The song's own cover (Android 10+ thumbnail); a quiet tile when there is none.
    val cover by produceState(track?.let { CoverCache.get(it.id) }, track?.id) {
        val t = track ?: return@produceState
        if (value != null || CoverCache.isMissing(t.id) || android.os.Build.VERSION.SDK_INT < 29) return@produceState
        val bmp = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(t.uri, android.util.Size(144, 144), null) }.getOrNull()
        }
        CoverCache.put(t.id, bmp)
        value = bmp
    }
    val img = cover
    if (img != null) {
        androidx.compose.foundation.Image(img.asImageBitmap(), contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)))
        return
    }
    val tints = listOf(EternoColors.Accent, EternoColors.Live, EternoColors.AccentSoft)
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(10.dp)).background(EternoColors.Elevated),
        contentAlignment = Alignment.Center) {
        Icon(EternoIcons.Waveform, contentDescription = null, tint = tints[(seed % tints.size).toInt()],
            modifier = Modifier.size((size * .5f).dp))
    }
}

@Composable
private fun TrackRow(track: LocalTrack, playing: Boolean, onPlay: () -> Unit, onUse: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        TrackArt(track, track.id)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = if (playing) EternoColors.Accent else EternoColors.Text, fontSize = 15.sp,
                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist + " · " + track.album, color = EternoColors.Muted, fontSize = 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(MusicLibraryLogic.clock(track.durationMs), color = EternoColors.Muted, fontSize = 12.sp)
        Box {
            TextButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = "Mais ações" }) {
                Icon(EternoIcons.More, contentDescription = null, tint = EternoColors.Muted)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Tocar") }, onClick = { menu = false; onPlay() })
                DropdownMenuItem(text = { Text("Usar no visualizer") }, onClick = { menu = false; onUse() })
            }
        }
    }
}

@Composable
private fun GroupRow(name: String, count: Int, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(EternoColors.Elevated),
            contentAlignment = Alignment.Center) {
            Icon(EternoIcons.Music, contentDescription = null, tint = EternoColors.Muted, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, color = EternoColors.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$count " + if (count == 1) "música" else "músicas", color = EternoColors.Muted, fontSize = 12.sp)
        }
        Icon(EternoIcons.Chevron, contentDescription = null, tint = EternoColors.Muted, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun MiniPlayer(track: LocalTrack, isPlaying: Boolean, onToggle: () -> Unit, onUse: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), shape = RoundedCornerShape(16.dp),
        color = EternoColors.Elevated, border = BorderStroke(1.dp, EternoColors.Border)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            TrackArt(track, track.id, 40)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(track.title, color = EternoColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Usar no visualizer", color = EternoColors.Accent, fontSize = 12.sp,
                    modifier = Modifier.clickable(onClick = onUse))
            }
            Surface(Modifier.size(44.dp).clickable(onClick = onToggle)
                .semantics { contentDescription = if (isPlaying) "Pausar" else "Tocar" },
                shape = RoundedCornerShape(22.dp), color = EternoColors.Accent) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(if (isPlaying) EternoIcons.Pause else EternoIcons.Play, contentDescription = null,
                        tint = EternoColors.OnAccent, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(asked: Boolean, onAsk: () -> Unit, onPickFile: () -> Unit) {
    Message(
        if (asked) "Acesso às músicas negado" else "Veja todas as suas músicas aqui",
        if (asked) "Sem o acesso, escolha as faixas uma por uma pelo botão Arquivo. Você pode liberar depois nas configurações do Android."
        else "O Eterno Studio só lê a lista e toca as faixas. Nada é enviado para fora do celular.",
        if (asked) "Escolher arquivo" else "Permitir acesso às músicas",
        if (asked) onPickFile else onAsk)
}

@Composable
private fun Message(title: String, body: String, action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Icon(EternoIcons.Music, contentDescription = null, tint = EternoColors.Accent, modifier = Modifier.size(40.dp))
        Spacer(Modifier.height(14.dp))
        Text(title, color = EternoColors.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = EternoColors.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(16.dp))
        Surface(Modifier.height(48.dp).clickable(onClick = onAction), shape = RoundedCornerShape(14.dp),
            color = EternoColors.Accent) {
            Box(Modifier.padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                Text(action, color = EternoColors.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
