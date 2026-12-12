package com.eterno.visualizer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoIcons
import java.io.File
import kotlin.math.roundToInt

private val LText = EternoColors.Text
private val LMuted = EternoColors.Muted
private val LAccent = EternoColors.Accent
private val LCard = EternoColors.Card
private val LEdge = EternoColors.Border
private val LAccentSoft = EternoColors.AccentSoft
/** Lyrics Studio signature: iris → cyan. */
// Design 1: solid amber (no iris → cyan gradient); the name stays so every use switches at once.
private val LGlow: Brush = androidx.compose.ui.graphics.SolidColor(EternoColors.Accent)

internal enum class LyricsTab(val label: String, val icon: ImageVector) {
    TEXT("Letra", EternoIcons.Content),
    STYLE("Estilo", EternoIcons.Styles),
    MOTION("Animação", EternoIcons.Play),
    FX("Efeitos", EternoIcons.Effects),
    BEAT("Ritmo", EternoIcons.Rhythm),
    BACKGROUND("Fundo", EternoIcons.Image),
    /** 1.61.0: what is not text or background (title card, countdown, subscribe…). */
    SCENE("Cena", EternoIcons.Visual),
}

/**
 * The Lyrics Studio editor: its own tabs, separate from the spectrum editor. Every
 * control writes [LyricsTrack], which the renderer reads for preview and export.
 */
@Composable
internal fun LyricsStudioPanel(
    settings: VisualizerSettings,
    timeMs: Long,
    songMs: Long,
    beatGridUs: () -> LongArray,
    onSeekTo: (Long) -> Unit,
    advanced: Boolean,
    onAdvancedChange: (Boolean) -> Unit,
    canUndo: Boolean, canRedo: Boolean, onUndo: () -> Unit, onRedo: () -> Unit,
    onSettingsChange: (VisualizerSettings) -> Unit,
    // L2.2 "Experimentar": edits go to a temporary copy while the preview repeats a phrase.
    trying: Boolean = false,
    canTry: Boolean = false,
    onTryStart: () -> Unit = {},
    onTryApply: () -> Unit = {},
    onTryDiscard: () -> Unit = {},
    /** L2.3: the song's file name (export title and the per-song lyrics cache). */
    songName: String = "",
    /** L2.5: guide over the preview + warning when the lyrics sit under it. */
    safeZone: SafeZones.Platform = SafeZones.Platform.NONE,
    onSafeZone: (SafeZones.Platform) -> Unit = {},
    /** Block 9: lyrics over the Cover Stage. The cover is the background: no Fundo tab. */
    overlay: Boolean = false,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Over the cover, the Cover Stage already has its own background, card and subscribe button.
    val tabs = LyricsTab.values().filter { !overlay || (it != LyricsTab.BACKGROUND && it != LyricsTab.SCENE) }
    if (tab !in tabs.indices) tab = 0
    val track = settings.lyrics
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    fun set(t: LyricsTrack) {
        // Over the cover, the first lines pasted switch the lyrics on (they start off).
        val on = if (overlay) CoverLyrics.onEdit(track, t) else t
        onSettingsChange(settings.copy(lyrics = on.sanitized()))
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Header: the Lyrics Studio has its own identity (iris → cyan), not the spectrum chrome.
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Design 1: solid amber is for the main action and selection only; the badge is quiet.
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(EternoColors.Elevated), contentAlignment = Alignment.Center) {
                Icon(EternoIcons.Content, null, tint = EternoColors.AccentSoft, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (overlay) "Letra na capa" else "Lyrics Studio", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = LText,
                    fontFamily = com.eterno.visualizer.ui.theme.EternoFonts.Display)
                Text(if (track.lines.isEmpty()) "Comece pela letra" else "${track.timedCount}/${track.lines.size} linhas no tempo",
                    color = LMuted, fontSize = 11.sp)
            }
            Chip("FPS", settings.showPerformanceHud) { onSettingsChange(settings.copy(showPerformanceHud = !settings.showPerformanceHud)) }
            IconBtn(EternoIcons.Undo, "Desfazer", canUndo, onUndo)
            IconBtn(EternoIcons.Redo, "Refazer", canRedo, onRedo)
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { index, item ->
                val selected = index == tab
                Row(Modifier.clip(RoundedCornerShape(14.dp))
                    .then(if (selected) Modifier.background(LGlow) else Modifier.background(EternoColors.Surface).border(1.dp, LEdge, RoundedCornerShape(14.dp)))
                    .clickable { haptics.tick(); tab = index }.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Icon(item.icon, null, tint = if (selected) EternoColors.OnAccent else LMuted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(item.label, color = if (selected) EternoColors.OnAccent else LText, fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        // Simple / Advanced as one segmented control.
        Row(Modifier.clip(RoundedCornerShape(12.dp)).background(EternoColors.Surface).border(1.dp, LEdge, RoundedCornerShape(12.dp)).padding(3.dp)) {
            listOf(false to "Simples", true to "Avançado").forEach { (adv, label) ->
                val on = advanced == adv
                Box(Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) EternoColors.Selected else Color.Transparent)
                    .clickable { onAdvancedChange(adv) }.padding(horizontal = 16.dp, vertical = 7.dp)) {
                    Text(label, color = if (on) LAccentSoft else LMuted, fontSize = 12.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
        if (overlay) {
            Toggle("Mostrar a letra no vídeo", track.enabled) { set(track.copy(enabled = it)) }
            if (track.lines.isEmpty()) Text("Cole a letra na aba Letra e marque o tempo de cada linha. Ela aparece por cima da capa, na prévia e no MP4.",
                color = LMuted, fontSize = 12.sp)
        }
        TryBar(trying, canTry, tabs[tab] != LyricsTab.TEXT, onTryStart, onTryApply, onTryDiscard)
        when (tabs[tab]) {
            LyricsTab.TEXT -> TextTab(track, timeMs, songMs, beatGridUs, onSeekTo, advanced, ::set, songName)
            LyricsTab.STYLE -> StyleTab(track, advanced, ::set, safeZone = safeZone, onSafeZone = onSafeZone, k =
                KeyCtx(settings, timeMs, onSettingsChange))
            LyricsTab.MOTION -> MotionTab(track, advanced, ::set)
            LyricsTab.FX -> FxTab(track, ::set)
            LyricsTab.BEAT -> BeatTab(track, ::set, overlay)
            LyricsTab.BACKGROUND -> BackgroundTab(track, advanced, ::set, KeyCtx(settings, timeMs, onSettingsChange))
            LyricsTab.SCENE -> SceneTab(track, ::set, settings.cover) { onSettingsChange(settings.copy(cover = it)) }
        }
        Spacer(Modifier.height(12.dp))
    }
}

/**
 * L2.2: "Experimentar" bar. Off: one button to start trying (hidden on the Letra tab,
 * where timing edits are not a matter of taste). On: a glowing bar with Descartar/Aplicar.
 */
@Composable
private fun TryBar(trying: Boolean, canTry: Boolean, show: Boolean,
                   onStart: () -> Unit, onApply: () -> Unit, onDiscard: () -> Unit) {
    val haptics = com.eterno.visualizer.ui.theme.rememberEternoHaptics()
    if (trying) {
        Surface(shape = RoundedCornerShape(16.dp), color = EternoColors.Selected, border = BorderStroke(1.dp, LGlow)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.eterno.visualizer.ui.components.LiveBars(active = true)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Experimentando", color = LText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text("A frase repete na prévia. Mude o que quiser: nada é salvo até Aplicar.",
                            color = LMuted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { haptics.tick(); onDiscard() }, modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, LEdge)) { Text("Descartar", color = LText) }
                    Button(onClick = { haptics.confirm(); onApply() }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = EternoColors.OnAccent)) {
                        Text("Aplicar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    } else if (show) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(EternoColors.Surface)
            .border(1.dp, LEdge, RoundedCornerShape(14.dp)).clickable(enabled = canTry) { haptics.tick(); onStart() }
            .padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(EternoIcons.Play, null, tint = if (canTry) LAccent else LMuted, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Experimentar sem aplicar", color = if (canTry) LText else LMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(if (canTry) "Teste estilos e efeitos com a frase repetindo; aplique só se gostar."
                    else "Sincronize pelo menos uma linha para experimentar.", color = LMuted, fontSize = 11.sp)
            }
        }
    }
}

/* =================================================================== LETRA */

@Composable
private fun TextTab(track: LyricsTrack, timeMs: Long, songMs: Long, beatGridUs: () -> LongArray,
                    onSeekTo: (Long) -> Unit, advanced: Boolean, set: (LyricsTrack) -> Unit, songName: String = "") {
    val context = LocalContext.current
    // Item 515: what was synced here can leave the app as LRC or SRT.
    var saving by remember { mutableStateOf<LyricFormat?>(null) }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        val format = saving
        if (uri != null && format != null) runCatching {
            val text = LyricsWriter.write(track, format)
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
        }
        saving = null
    }
    var pasting by remember { mutableStateOf(false) }
    // L2.3: per-song cache (keep the synced lines; offer them to a new project with this song).
    val songKey = remember(songName, songMs) { LyricsSongCache.key(songName, songMs) }
    val cached by produceState(emptyList<LyricLine>(), songKey, track.lines.isEmpty()) {
        value = if (songKey == null || track.lines.isNotEmpty()) emptyList()
            else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { LyricsSongCache.load(context.filesDir, songKey) }
    }
    LaunchedEffect(songKey, track.lines) {
        if (songKey != null && track.timedCount > 0) {
            kotlinx.coroutines.delay(1500)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { LyricsSongCache.save(context.filesDir, songKey, track.lines) }
        }
    }
    var lastMarked by remember { mutableIntStateOf(-1) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes().take(400_000).toByteArray() }
                ?.toString(Charsets.UTF_8).orEmpty()
            val lines = LyricsParser.parse(raw, songMs)
            if (lines.isNotEmpty()) set(track.copy(enabled = true, lines = LyricsTools.autoRoles(lines)))
        }
    }
    if (pasting) PasteDialog(onDismiss = { pasting = false }) { text ->
        val lines = LyricsParser.parse(text, songMs)
        if (lines.isNotEmpty()) set(track.copy(enabled = true, lines = LyricsTools.autoRoles(lines)))
        pasting = false
    }
    if (track.lines.isEmpty()) {
        if (cached.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(16.dp), color = EternoColors.Selected, border = BorderStroke(1.dp, LGlow)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Esta música já tem letra sincronizada", color = LText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text("${cached.count { it.timed }} linhas no tempo, de outro projeto com a mesma música. Só a letra e os tempos vêm junto; o visual continua o deste projeto.",
                        color = LMuted, fontSize = 12.sp, lineHeight = 16.sp)
                    Button(onClick = { set(track.copy(enabled = true, lines = cached)) }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = EternoColors.OnAccent)) {
                        Text("Usar esta letra", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        Group("01", "Sua letra", "Cole o texto ou importe .lrc, .srt ou .txt", true) {
            Text("Uma frase por linha. Com LRC/SRT a letra já entra sincronizada. Use *palavra* para dar ênfase.",
                color = LMuted, fontSize = 12.sp)
            Button(onClick = { pasting = true }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = EternoColors.OnAccent)) {
                Text("Colar letra")
            }
            OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, LEdge)) { Text("Importar arquivo", color = LText) }
        }
        return
    }
    val next = LyricsParser.nextToMark(track.lines)
    // L2.1: the phrases as blocks on the song's timeline (drag, trim, split, words).
    Group("01", "Linha do tempo", "${track.timedCount} blocos · arraste, apare e abra as palavras", true) {
        LyricsBlockTimeline(track, timeMs, songMs, beatGridUs, onSeekTo, set)
    }
    Group("02", "Sincronizar", "${track.timedCount} de ${track.lines.size} linhas no tempo", true) {
        if (next < track.lines.size) {
            Text("Dê play e toque MARCAR quando cada linha começar.", color = LMuted, fontSize = 12.sp)
            Text("Próxima: " + track.lines[next].text, color = LText, fontSize = 14.sp, maxLines = 2)
            Button(onClick = {
                val t = if (track.snapToBeat) LyricsParser.snap(timeMs, beatGridUs()) else timeMs
                set(track.copy(enabled = true, lines = LyricsParser.mark(track.lines, next, t, songMs))); lastMarked = next
            }, modifier = Modifier.fillMaxWidth().height(56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LAccent, contentColor = EternoColors.OnAccent)) {
                Text("MARCAR", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        } else Text("Todas as linhas estão no tempo.", color = EternoColors.Success, fontSize = 12.sp)
        if (lastMarked >= 0) TextButton(onClick = { set(track.copy(lines = LyricsParser.unmark(track.lines, lastMarked))); lastMarked = -1 }) {
            Text("Desfazer última marcação", color = LAccent, fontSize = 12.sp)
        }
        Toggle("Encaixar na batida (até 0,12 s)", track.snapToBeat) { set(track.copy(snapToBeat = it)) }
    }
    Group("03", "Deixar fluido automaticamente", "Ferramentas que ajustam a letra inteira", advanced) {
        Text("Distribuir as linhas sem tempo a partir de agora, no ritmo:", color = LMuted, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(2, 4, 8).forEach { n ->
                Chip("$n batidas") {
                    set(track.copy(enabled = true, lines = LyricsTools.distribute(track.lines, beatGridUs(), timeMs, n, songMs, onlyUntimed = true)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Chip("Fechar lacunas") { set(track.copy(lines = LyricsTools.closeGaps(track.lines))) }
            Chip("Dividir linhas longas") { set(track.copy(lines = LyricsTools.splitLong(track.lines))) }
            Chip("Detectar refrão") { set(track.copy(lines = LyricsTools.autoRoles(track.lines))) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Deslocar tudo", color = LText, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Chip("−0,1 s") { set(track.copy(lines = LyricsTools.shiftAll(track.lines, -100))) }
            Chip("+0,1 s") { set(track.copy(lines = LyricsTools.shiftAll(track.lines, 100))) }
        }
    }
    Group("04", "Editar frases", "Texto, entrada, saída, parte e efeito de cada linha", advanced) {
        LyricsLineEditor(track, timeMs, songMs, onSeekTo, set)
    }
    TranslationGroup(track, set)
    if (track.timedCount > 0) {
        Group("05", "Levar a letra para fora", "${track.timedCount} linhas no tempo", advanced) {
            Text("Salva só as linhas sincronizadas. O .lrc leva também as palavras marcadas; o .srt serve de legenda; o .ass é a legenda com o estilo do texto (cor, contorno, posição e karaokê).",
                color = LMuted, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricFormat.values().forEach { format ->
                    OutlinedButton(onClick = { saving = format; saver.launch("letra." + format.extension) },
                        border = BorderStroke(1.dp, LEdge), modifier = Modifier.weight(1f)) {
                        Text("Salvar ." + format.extension, color = LText, fontSize = 12.sp)
                    }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { pasting = true }) { Text("Substituir letra", color = LAccent, fontSize = 12.sp) }
        TextButton(onClick = { importer.launch(arrayOf("*/*")) }) { Text("Importar", color = LAccent, fontSize = 12.sp) }
        TextButton(onClick = { set(track.copy(lines = emptyList())); lastMarked = -1 }) {
            Text("Apagar letra", color = EternoColors.Error, fontSize = 12.sp)
        }
    }
}

@Composable
private fun PasteDialog(onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Colar letra") },
        text = {
            OutlinedTextField(text, { text = it.take(30_000) }, modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp),
                placeholder = { Text("Uma frase por linha…") })
        },
        confirmButton = { TextButton(onClick = { onDone(text) }, enabled = text.isNotBlank()) { Text("Usar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } })
}

/* ================================================================== ESTILO */

@Composable
private fun StyleTab(track: LyricsTrack, advanced: Boolean, set: (LyricsTrack) -> Unit,
                     safeZone: SafeZones.Platform = SafeZones.Platform.NONE, onSafeZone: (SafeZones.Platform) -> Unit = {},
                     k: KeyCtx) {
    val context = LocalContext.current
    val st = track.style
    fun s(v: LyricTextStyle) = set(track.copy(style = v))
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val dir = File(context.filesDir, "fonts").apply { mkdirs() }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching
            require(bytes.size in 1..15_000_000)
            val file = File(dir, "font_" + bytes.contentHashCode().toUInt().toString(16) + ".ttf")
            file.writeBytes(bytes)
            // Validate before using: a broken file falls back to the system font.
            android.graphics.Typeface.createFromFile(file)
            s(st.copy(font = LyricFont.CUSTOM, customFontPath = file.absolutePath))
        }
    }
    Group("01", "Estilos prontos", "Um toque aplica fonte, cor, contorno e sombra", true) {
        ScrollRow {
            LyricStylePreset.values().forEach { p -> Chip(p.label) { s(p.apply(st)) } }
        }
    }
    Group("02", "Fonte e texto", st.font.label, true) {
        ScrollRow {
            LyricFont.values().filter { it != LyricFont.CUSTOM || st.customFontPath.isNotBlank() }.forEach { f ->
                Chip(f.label, st.font == f) { s(st.copy(font = f)) }
            }
        }
        OutlinedButton(onClick = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")) },
            border = BorderStroke(1.dp, LEdge)) { Text("Importar fonte (.ttf / .otf)", color = LText, fontSize = 12.sp) }
        KeyLevel(k, AnimatableParam.TEXT_SIZE, default = 1f, display = { "×%.2f".format(it) })
        Toggle("MAIÚSCULAS", st.uppercase) { s(st.copy(uppercase = it)) }
        if (advanced) {
            KeyLevel(k, AnimatableParam.TEXT_SPACING, default = 0f, display = { "%.2f".format(it) })
            Level("Altura da linha", st.lineHeight, .7f..2f, default = 1.12f, display = "%.2f".format(st.lineHeight)) { s(st.copy(lineHeight = it)) }
            Level("Largura máxima", st.maxWidth, .3f..1f, default = .86f) { s(st.copy(maxWidth = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricAlign.values().forEach { a -> Chip(a.label, st.align == a) { s(st.copy(align = a)) } }
            }
        }
    }
    Group("03", "Cor", if (st.gradient == LyricGradient.NONE) "Sólida" else st.gradient.label, true) {
        ColorSetting("Cor do texto", st.fill, allowAlpha = true) { s(st.copy(fill = it)) }
        ScrollRow { LyricGradient.values().forEach { g -> Chip(g.label, st.gradient == g) { s(st.copy(gradient = g)) } } }
        if (st.gradient != LyricGradient.NONE) ColorSetting("Segunda cor", st.fill2) { s(st.copy(fill2 = it)) }
        ColorSetting("Cor de destaque (karaokê e ênfase)", st.highlight) { s(st.copy(highlight = it)) }
        Toggle("Ênfase em *palavra* e PALAVRAS EM CAIXA ALTA", track.emphasis) { set(track.copy(emphasis = it)) }
        Toggle("Ad-libs (entre parênteses) menores e suaves", track.adlibs) { set(track.copy(adlibs = it)) }
        KeyLevel(k, AnimatableParam.TEXT_OPACITY, default = 1f)
    }
    val kw = track.extras.keyword
    fun kk(v: LyricKeyword) = set(track.copy(extras = track.extras.copy(keyword = v)))
    Group("03", "Palavra-chave", if (kw.enabled) "${kw.pick.label} · ${kw.fx.label}" else "Destaque a palavra mais forte de cada frase", kw.enabled) {
        Toggle("Destacar palavras-chave", kw.enabled) { kk(kw.copy(enabled = it)) }
        if (kw.enabled) {
            Text("Quais palavras", color = LText, fontSize = 12.sp)
            ScrollRow { LyricKeywordPick.values().forEach { m -> Chip(m.label, kw.pick == m) { kk(kw.copy(pick = m)) } } }
            Text(kw.pick.hint, color = LMuted, fontSize = 11.sp)
            if (kw.pick != LyricKeywordPick.MARKED && track.emphasis)
                Text("As palavras marcadas com *asteriscos* continuam destacadas junto.", color = LMuted, fontSize = 11.sp)
            if (kw.pick == LyricKeywordPick.MARKED && !track.emphasis)
                Text("Ligue a ênfase em *palavra* (em Cor) para marcar as palavras.", color = LMuted, fontSize = 11.sp)
            Level("Tamanho", kw.size, 1f..2f, default = 1.25f, display = "×%.2f".format(kw.size)) { kk(kw.copy(size = it)) }
            Toggle("Cor própria (desligado = cor de destaque)", kw.color != 0) {
                kk(kw.copy(color = if (it) 0xFFF8910E.toInt() else 0))
            }
            if (kw.color != 0) ColorSetting("Cor da palavra-chave", kw.color) { kk(kw.copy(color = it)) }
            Level("Brilho", kw.glow, 0f..1.5f, default = .4f) { kk(kw.copy(glow = it)) }
            Text("Quando é cantada", color = LText, fontSize = 12.sp)
            ScrollRow { LyricKeywordFx.values().forEach { m -> Chip(m.label, kw.fx == m) { kk(kw.copy(fx = m)) } } }
            if (kw.fx != LyricKeywordFx.NONE) Level("Força do efeito", kw.fxAmount, 0f..1f, default = .7f) { kk(kw.copy(fxAmount = it)) }
        }
    }
    Group("04", "Contorno", if (st.strokeWidth > 0f) "Ligado" else "Sem contorno", advanced) {
        Level("Espessura", st.strokeWidth, 0f..0.2f, default = 0f, display = "${(st.strokeWidth * 500).roundToInt()}") { s(st.copy(strokeWidth = it)) }
        if (st.strokeWidth > 0f) ColorSetting("Cor do contorno", st.strokeColor) { s(st.copy(strokeColor = it)) }
    }
    Group("05", "Sombra", "${(st.shadowOpacity * 100).roundToInt()}%", advanced) {
        KeyLevel(k, AnimatableParam.TEXT_SHADOW, default = .55f)
        Level("Suavidade", st.shadowBlur, 0f..0.3f, default = .10f, display = "${(st.shadowBlur * 333).roundToInt()}%") { s(st.copy(shadowBlur = it)) }
        Level("Deslocar X", st.shadowDx, -.3f..0.3f, default = 0f, display = "%.2f".format(st.shadowDx)) { s(st.copy(shadowDx = it)) }
        Level("Deslocar Y", st.shadowDy, -.3f..0.3f, default = .06f, display = "%.2f".format(st.shadowDy)) { s(st.copy(shadowDy = it)) }
        ColorSetting("Cor da sombra", st.shadowColor) { s(st.copy(shadowColor = it)) }
    }
    Group("06", "Brilho (glow)", if (st.glow > 0f) "${(st.glow * 100).roundToInt()}%" else "Desligado", advanced) {
        KeyLevel(k, AnimatableParam.TEXT_GLOW, default = 0f)
        ColorSetting("Cor do brilho", st.glowColor) { s(st.copy(glowColor = it)) }
    }
    Group("07", "Caixa de fundo", if (st.boxOpacity > 0f) "Ligada" else "Desligada", advanced) {
        Level("Opacidade", st.boxOpacity, 0f..1f, default = 0f) { s(st.copy(boxOpacity = it)) }
        ColorSetting("Cor da caixa", st.boxColor) { s(st.copy(boxColor = it)) }
    }
    Group("08", "Posição", "X ${(st.x * 100).roundToInt()} · Y ${(st.y * 100).roundToInt()}", true) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Em cima") { s(st.copy(y = .24f)) }
            Chip("Centro") { s(st.copy(y = .5f)) }
            Chip("Embaixo (área segura)") { s(st.copy(y = .70f)) }
        }
        Text("“Embaixo” fica acima da faixa onde TikTok, Reels e Shorts põem botões e legendas.", color = LMuted, fontSize = 11.sp)
        // L2.5: guide over the preview (never exported) and a warning with a one-tap fix.
        Label("Guia de área segura na prévia (não sai no vídeo)")
        ScrollRow { SafeZones.Platform.values().forEach { p -> Chip(p.label, safeZone == p) { onSafeZone(p) } } }
        if (safeZone != SafeZones.Platform.NONE) {
            val (chars, lines) = SafeZones.measure(track)
            val hit = SafeZones.covered(st, safeZone, lines, chars)
            if (hit.isEmpty()) Text("A letra está livre dos botões do ${safeZone.label}.", color = EternoColors.Success, fontSize = 11.sp)
            else {
                Text("A letra fica sob “${hit.joinToString(", ") { it.label }}” do ${safeZone.label}.",
                    color = EternoColors.Warning, fontSize = 11.sp)
                val y = SafeZones.safeY(st, safeZone, lines, chars)
                if (kotlin.math.abs(y - st.y) > .005f) Chip("Mover para a área segura") { s(st.copy(y = y)) }
            }
            Text("Proporções aproximadas: cada app muda o próprio layout de tempos em tempos.", color = LMuted, fontSize = 10.sp)
        }
        KeyLevel(k, AnimatableParam.TEXT_X, default = .5f)
        KeyLevel(k, AnimatableParam.TEXT_Y, default = .66f)
        KeyLevel(k, AnimatableParam.TEXT_ROTATION, default = 0f, display = { "${it.roundToInt()}°" })
        Text("◇ cria um keyframe no ponto atual da música. Com dois ou mais, o valor anima sozinho entre eles (como no After Effects).",
            color = LMuted, fontSize = 11.sp)
    }
    Group("09", "Refrão e outras partes", "Visual próprio para cada parte da música", advanced) {
        Text("As partes vêm do “Detectar refrão” (aba Letra) ou da escolha em cada frase.", color = LMuted, fontSize = 11.sp)
        LyricRole.values().filter { it != LyricRole.VERSE }.forEach { role ->
            val look = track.roles[role] ?: RoleLook()
            fun r(l: RoleLook) = set(track.copy(roles = track.roles + (role to l)))
            Toggle(role.label + ": visual próprio", look.enabled) { r(look.copy(enabled = it)) }
            if (look.enabled) {
                ColorSetting("Cor · " + role.label, look.color) { r(look.copy(color = it)) }
                Level("Tamanho · " + role.label, look.sizeMul, .5f..2f, default = 1f, display = "×%.2f".format(look.sizeMul)) { r(look.copy(sizeMul = it)) }
                ScrollRow {
                    Chip("Entrada igual", look.move == null) { r(look.copy(move = null)) }
                    LyricMove.values().filter { it != LyricMove.NONE }.forEach { m -> Chip(m.label, look.move == m) { r(look.copy(move = m)) } }
                }
            }
        }
    }
}

/* ================================================================ ANIMAÇÃO */

@Composable
private fun MotionTab(track: LyricsTrack, advanced: Boolean, set: (LyricsTrack) -> Unit) {
    val an = track.animation
    fun a(v: LyricAnimation) = set(track.copy(animation = v))
    Group("01", "Entrada", an.move.label, true) {
        MovePicker(an.move) { a(an.copy(move = it)) }
        Level("Duração", an.inMs / 1000f, 0f..3f, default = .42f, display = "%.2f s".format(an.inMs / 1000f)) { a(an.copy(inMs = (it * 1000).roundToInt())) }
        Level("Intensidade", an.amount, 0f..3f, default = 1f) { a(an.copy(amount = it)) }
        if (advanced) {
            Label("Curva")
            ScrollRow { LyricEase.values().forEach { e -> Chip(e.label, an.ease == e) { a(an.copy(ease = e)) } } }
            Label("Animar por")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LyricStagger.values().forEach { g -> Chip(g.label, an.stagger == g) { a(an.copy(stagger = g)) } }
            }
            Label("Ordem")
            ScrollRow { LyricOrder.values().forEach { o -> Chip(o.label, an.order == o) { a(an.copy(order = o)) } } }
            Level("Espalhamento", an.spread, 0f..0.95f, default = .55f) { a(an.copy(spread = it)) }
            Toggle("Seguir as palavras cantadas", an.followWords) { a(an.copy(followWords = it)) }
            Text("Cada palavra entra quando é cantada (tempo estimado pela duração da linha).", color = LMuted, fontSize = 11.sp)
        }
    }
    Group("02", "Enquanto aparece", an.loop.label, true) {
        Grid(LyricLoop.values().toList(), { it.label }, { it == an.loop }) { a(an.copy(loop = it)) }
        if (an.loop != LyricLoop.NONE) {
            Level("Velocidade", an.loopSpeed, .1f..4f, default = 1f, display = "×%.1f".format(an.loopSpeed)) { a(an.copy(loopSpeed = it)) }
            Level("Intensidade", an.loopAmount, 0f..3f, default = 1f) { a(an.copy(loopAmount = it)) }
        }
    }
    Group("03", "Saída", an.outMove.label, true) {
        MovePicker(an.outMove) { a(an.copy(outMove = it)) }
        Level("Duração", an.outMs / 1000f, 0f..3f, default = .26f, display = "%.2f s".format(an.outMs / 1000f)) { a(an.copy(outMs = (it * 1000).roundToInt())) }
        Toggle("Transição fluida (a próxima entra enquanto esta sai)", an.fluid) { a(an.copy(fluid = it)) }
    }
}

/**
 * Effects by family, plus favourites (kept on this phone, not in the project), so 40
 * moves stay easy to browse.
 */
@Composable
private fun MovePicker(current: LyricMove, onPick: (LyricMove) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("lyrics_studio", android.content.Context.MODE_PRIVATE) }
    var favs by remember { mutableStateOf(prefs.getStringSet("favMoves", emptySet())!!.toSet()) }
    // -2 = all, -1 = favourites, else a family ordinal.
    var filter by rememberSaveable { mutableIntStateOf(-2) }
    ScrollRow {
        Chip("Todos", filter == -2) { filter = -2 }
        Chip("★ Favoritos", filter == -1) { filter = -1 }
        LyricMoveFamily.values().forEach { f -> Chip(f.label, filter == f.ordinal) { filter = f.ordinal } }
    }
    val list = LyricMove.values().filter { m ->
        when (filter) { -2 -> true; -1 -> m.name in favs; else -> LyricMoveFamily.of(m).ordinal == filter && m != LyricMove.NONE }
    }
    if (list.isEmpty()) Text("Nenhum favorito ainda: escolha um efeito e toque em ☆.", color = LMuted, fontSize = 11.sp)
    else Grid(list, { (if (it.name in favs) "★ " else "") + it.label }, { it == current }, onPick)
    if (current != LyricMove.NONE) {
        val fav = current.name in favs
        Chip(if (fav) "★ ${current.label} nos favoritos" else "☆ Favoritar ${current.label}", fav) {
            favs = if (fav) favs - current.name else favs + current.name
            prefs.edit().putStringSet("favMoves", favs).apply()
        }
    }
}

/* ================================================================= EFEITOS */

@Composable
private fun FxTab(track: LyricsTrack, set: (LyricsTrack) -> Unit) {
    fun put(list: List<LyricFx>) = set(track.copy(fx = list))
    Text("Efeitos de verdade sobre o texto, somados à animação. Todos seguem o tempo da música, então o MP4 sai igual à prévia.",
        color = LMuted, fontSize = 12.sp)
    track.fx.forEachIndexed { i, f ->
        fun upd(n: LyricFx) = put(track.fx.toMutableList().also { it[i] = n })
        Group("%02d".format(i + 1), f.type.label, if (f.enabled) f.type.hint else "Desligado", true) {
            Toggle("Ligado", f.enabled) { upd(f.copy(enabled = it)) }
            Level("Intensidade", f.amount, 0f..1f, default = .6f) { upd(f.copy(amount = it)) }
            f.type.p1Label?.let { l -> Level(l, f.p1, 0f..1f, default = .5f) { upd(f.copy(p1 = it)) } }
            f.type.p2Label?.let { l -> Level(l, f.p2, 0f..1f, default = .5f) { upd(f.copy(p2 = it)) } }
            Level("Reage ao beat", f.beat, 0f..1f, default = 0f,
                display = if (f.beat <= 0f) "Não" else "${(f.beat * 100).roundToInt()}%") { upd(f.copy(beat = it)) }
            TextButton(onClick = { put(track.fx.filterIndexed { k, _ -> k != i }) }) {
                Text("Remover efeito", color = EternoColors.Error, fontSize = 12.sp)
            }
        }
    }
    val available = LyricFxType.values().filter { t -> track.fx.none { it.type == t } }
    if (available.isNotEmpty()) {
        Label("Adicionar efeito")
        Grid(available, { it.label }, { false }) { t -> put(track.fx + LyricFx(t)) }
    }
}

/* =================================================================== RITMO */

@Composable
private fun BeatTab(track: LyricsTrack, set: (LyricsTrack) -> Unit, overlay: Boolean = false) {
    val b = track.beat
    fun s(v: LyricBeat) = set(track.copy(beat = v))
    Text(if (overlay) "A letra reage ao beat por conta própria; a capa segue os ajustes dela. Desligado, a letra segue só o tempo."
        else "Letra e fundo reagem ao beat separadamente: ligue só um, os dois ou nenhum. Desligado, tudo é artificial e segue só o tempo.",
        color = LMuted, fontSize = 12.sp)
    Group("01", "Letra", if (b.enabled) "Reage ao beat" else "Artificial", true) {
        Toggle("A letra reage ao beat", b.enabled) { s(b.copy(enabled = it)) }
        if (b.enabled) {
            Level("Acelerar nos beats fortes", b.speedUp, 0f..3f, default = 0f, display = "×%.1f".format(1 + b.speedUp)) { s(b.copy(speedUp = it)) }
            Level("Pulso no kick", b.pulse, 0f..1f, default = 0f) { s(b.copy(pulse = it)) }
            Level("Tremor no kick", b.shake, 0f..1f, default = 0f) { s(b.copy(shake = it)) }
            Level("Brilho no kick", b.glow, 0f..1f, default = 0f) { s(b.copy(glow = it)) }
            Level("Ênfase na palavra cantada", b.emphasis, 0f..1f, default = 0f) { s(b.copy(emphasis = it)) }
            Level("Força mínima do kick", b.threshold, 0f..0.95f, default = .55f) { s(b.copy(threshold = it)) }
        }
    }
    if (overlay) return
    val g = track.background.beat
    fun bg(v: BgBeat) = set(track.copy(background = track.background.copy(beat = v)))
    Group("02", "Fundo, partículas e logo", if (g.enabled) "Reage ao beat" else "Artificial", true) {
        Toggle("O fundo reage ao beat", g.enabled) { bg(g.copy(enabled = it)) }
        if (g.enabled) {
            Level("Partículas aceleram", g.particleSpeed, 0f..3f, default = 0f, display = "×%.1f".format(1 + g.particleSpeed)) { bg(g.copy(particleSpeed = it)) }
            Level("Partículas brilham", g.particleFlash, 0f..1f, default = 0f) { bg(g.copy(particleFlash = it)) }
            Level("Partículas crescem", g.particleSize, 0f..1f, default = 0f) { bg(g.copy(particleSize = it)) }
            Level("Fundo pulsa", g.pulse, 0f..1f, default = 0f) { bg(g.copy(pulse = it)) }
            Level("Logo pulsa", g.logoPulse, 0f..1f, default = 0f) { bg(g.copy(logoPulse = it)) }
            Level("Força mínima do kick", g.threshold, 0f..0.95f, default = .55f) { bg(g.copy(threshold = it)) }
        }
    }
}

/* ==================================================================== FUNDO */

/** Background world picker and its settings; shared by the main and the chorus background. */
@Composable
private fun BgModeControls(bg: LyricBackground, s: (LyricBackground) -> Unit, dim: @Composable () -> Unit) {
    val context = LocalContext.current
    fun persist(uri: Uri) = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) { persist(uri); s(bg.copy(mode = LyricBackgroundMode.IMAGE, imageUri = uri.toString())) }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) { persist(uri); s(bg.copy(mode = LyricBackgroundMode.VIDEO, videoUri = uri.toString())) }
    }
    ScrollRow { LyricBackgroundMode.values().forEach { m -> Chip(m.label, bg.mode == m) {
        // 1.59.0 worlds open with colours that fit them (the user can change them after).
        val pal = m.palette
        s(if (pal != null && bg.mode != m) bg.copy(mode = m, color1 = pal[0], color2 = pal[1], color3 = pal[2]) else bg.copy(mode = m))
    } } }
    when (bg.mode) {
        LyricBackgroundMode.SOLID -> ColorSetting("Cor", bg.color1) { s(bg.copy(color1 = it)) }
        LyricBackgroundMode.GRADIENT -> {
            ColorSetting("Cor 1", bg.color1) { s(bg.copy(color1 = it)) }
            ColorSetting("Cor 2", bg.color2) { s(bg.copy(color2 = it)) }
            Level("Ângulo", bg.angle, 0f..359f, default = 90f, display = "${bg.angle.roundToInt()}°") { s(bg.copy(angle = it)) }
        }
        LyricBackgroundMode.ANIMATED -> {
            ColorSetting("Base", bg.color1) { s(bg.copy(color1 = it)) }
            ColorSetting("Cor 2", bg.color2) { s(bg.copy(color2 = it)) }
            ColorSetting("Cor 3", bg.color3) { s(bg.copy(color3 = it)) }
            Level("Velocidade", bg.speed, 0f..2f, default = .4f) { s(bg.copy(speed = it)) }
        }
        LyricBackgroundMode.IMAGE -> {
            OutlinedButton(onClick = { picker.launch(arrayOf("image/*")) }, border = BorderStroke(1.dp, LEdge)) {
                Text(if (bg.imageUri.isBlank()) "Escolher imagem" else "Trocar imagem", color = LText, fontSize = 12.sp)
            }
            dim()
            Level("Desfoque", bg.blur, 0f..1f, default = 0f) { s(bg.copy(blur = it)) }
            Level("Movimento lento (Ken Burns)", bg.kenBurns, 0f..1f, default = 0f) { s(bg.copy(kenBurns = it)) }
        }
        LyricBackgroundMode.VOID_SINGULARITY,
        LyricBackgroundMode.LIQUID_CHROME,
        LyricBackgroundMode.CYBER_OVERDRIVE,
        LyricBackgroundMode.VHS_ANALOG_HELL,
        LyricBackgroundMode.AURORA, LyricBackgroundMode.RETRO_SUN, LyricBackgroundMode.PLASMA, LyricBackgroundMode.NEBULA,
        LyricBackgroundMode.OCEAN, LyricBackgroundMode.LAVA_LAMP, LyricBackgroundMode.KALEIDOSCOPE, LyricBackgroundMode.SILK,
        LyricBackgroundMode.WARP, LyricBackgroundMode.CLOUDS -> {
            ColorSetting("Base", bg.color1) { s(bg.copy(color1 = it)) }
            ColorSetting("Cor 2", bg.color2) { s(bg.copy(color2 = it)) }
            ColorSetting("Brilho", bg.color3) { s(bg.copy(color3 = it)) }
            dim()
            Level("Velocidade", bg.speed, 0f..2f, default = .5f) { s(bg.copy(speed = it)) }
        }
        LyricBackgroundMode.VIDEO -> {
            OutlinedButton(onClick = { videoPicker.launch(arrayOf("video/*")) }, border = BorderStroke(1.dp, LEdge)) {
                Text(if (bg.videoUri.isBlank()) "Escolher vídeo" else "Trocar vídeo", color = LText, fontSize = 12.sp)
            }
            Level("Velocidade do vídeo", bg.videoSpeed, CoverBgMedia.MIN_SPEED..CoverBgMedia.MAX_SPEED, default = 1f,
                display = "%.2f×".format(bg.videoSpeed)) { s(bg.copy(videoSpeed = it)) }
            dim()
            Level("Desfoque", bg.blur, 0f..1f, default = 0f) { s(bg.copy(blur = it)) }
            Level("Movimento lento (Ken Burns)", bg.kenBurns, 0f..1f, default = 0f) { s(bg.copy(kenBurns = it)) }
            Text("Um vídeo curto repete em loop, no tempo da música (a prévia e o MP4 mostram o mesmo quadro).",
                color = LMuted, fontSize = 11.sp)
        }
        LyricBackgroundMode.NONE -> {}
    }
}

@Composable
private fun BackgroundTab(track: LyricsTrack, advanced: Boolean, set: (LyricsTrack) -> Unit, k: KeyCtx) {
    val context = LocalContext.current
    val bg = track.background
    fun s(v: LyricBackground) = set(track.copy(background = v))
    fun persist(uri: Uri) = runCatching {
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) { persist(uri); s(bg.copy(logo = bg.logo.copy(uri = uri.toString()))) }
    }
    Group("01", "Fundo", bg.mode.label, true) {
        BgModeControls(bg, ::s) { KeyLevel(k, AnimatableParam.BG_DIM, default = .35f) }
    }
    val sec = track.extras.chorusBg
    fun sc(v: LyricSectionBg) = set(track.copy(extras = track.extras.copy(chorusBg = v)))
    Group("01", "Fundo do refrão", if (sec.enabled) sec.background.mode.label else "Outro fundo quando o refrão começa", sec.enabled) {
        Toggle("Trocar o fundo no refrão", sec.enabled) { sc(sec.copy(enabled = it)) }
        if (sec.enabled) {
            BgModeControls(sec.background, { sc(sec.copy(background = it)) }) {
                Level("Escurecer", sec.background.dim, 0f..0.95f, default = .35f) { sc(sec.copy(background = sec.background.copy(dim = it))) }
            }
            Level("Tempo da troca", sec.fadeSec, LyricSectionBg.MIN_FADE..LyricSectionBg.MAX_FADE, default = .8f,
                display = "%.1f s".format(sec.fadeSec)) { sc(sec.copy(fadeSec = kotlin.math.round(it * 10f) / 10f)) }
            Text("O fundo do refrão entra se misturando com o principal quando o refrão começa e sai quando ele termina. " +
                "Usa as partes marcadas na aba Letra. Partículas, logo e fade continuam os do fundo principal.", color = LMuted, fontSize = 11.sp)
        }
    }
    Group("02", "Efeitos de fundo", if (bg.particles.isEmpty()) "Chuva, neve, estrelas, partículas…" else bg.particles.joinToString(" + ") { it.type.label }, true) {
        bg.particles.forEachIndexed { i, layer ->
            fun upd(n: BgParticles) = s(bg.copy(particles = bg.particles.toMutableList().also { it[i] = n }))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(layer.color)))
                Spacer(Modifier.width(8.dp))
                Text(layer.type.label, color = LText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Switch(checked = layer.enabled, onCheckedChange = { upd(layer.copy(enabled = it)) }, colors = switchColors())
                TextButton(onClick = { s(bg.copy(particles = bg.particles.filterIndexed { k2, _ -> k2 != i })) }) {
                    Text("Remover", color = EternoColors.Error, fontSize = 12.sp)
                }
            }
            if (layer.enabled) {
                Level("Quantidade", layer.density, 0f..1f, default = .5f) { upd(layer.copy(density = it)) }
                if (layer.type != BgParticleType.STARS) Level("Velocidade", layer.speed, 0f..1f, default = .5f) { upd(layer.copy(speed = it)) }
                Level("Tamanho", layer.size, 0f..1f, default = .5f) { upd(layer.copy(size = it)) }
                Level("Opacidade", layer.opacity, 0f..1f, default = .8f) { upd(layer.copy(opacity = it)) }
                if (layer.type.windy)
                    Level("Ângulo (vento)", layer.angle, -60f..60f, default = 0f, display = "${layer.angle.roundToInt()}°") { upd(layer.copy(angle = it)) }
                if (advanced) Level("Profundidade", layer.depth, 0f..1f, default = .6f) { upd(layer.copy(depth = it)) }
                if (layer.type == BgParticleType.RAYS) {
                    Level("Posição X do raio", layer.centerX, 0f..1f, default = .5f) { upd(layer.copy(centerX = it)) }
                    Level("Posição Y do raio", layer.centerY, 0f..1f, default = .5f) { upd(layer.copy(centerY = it)) }
                }
                ColorSetting("Cor", layer.color) { upd(layer.copy(color = it)) }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(EternoColors.Divider))
        }
        if (bg.particles.size < BgParticles.MAX) {
            Label(if (bg.particles.isEmpty()) "Adicionar efeito (até ${BgParticles.MAX} juntos)" else "Adicionar outro")
            Grid(BgParticleType.values().toList(), { it.label }, { false }) { t -> s(bg.copy(particles = bg.particles + BgParticles(t))) }
        }
        Text("O movimento é artificial. Para as partículas seguirem o beat (sem mexer na letra), use a aba Ritmo → Fundo.",
            color = LMuted, fontSize = 11.sp)
    }
    val vz = track.extras.viz
    fun vv(v: LyricViz) = set(track.copy(extras = track.extras.copy(viz = v)))
    Group("02", "Visualizador de áudio", if (vz.active) vz.style.label else "Barras, onda ou anel que dançam com a música", vz.active) {
        ScrollRow { LyricVizStyle.values().forEach { m -> Chip(m.label, vz.style == m) { vv(vz.copy(style = m)) } } }
        if (vz.style != LyricVizStyle.NONE) {
            ScrollRow {
                Chip("Embaixo", vz.y == .86f && vz.x == .5f) { vv(vz.copy(x = .5f, y = .86f)) }
                Chip("No meio", vz.y == .5f && vz.x == .5f) { vv(vz.copy(x = .5f, y = .5f)) }
                Chip("Em cima", vz.y == .2f && vz.x == .5f) { vv(vz.copy(x = .5f, y = .2f)) }
            }
            Level("Posição horizontal", vz.x, 0f..1f, default = .5f) { vv(vz.copy(x = it)) }
            Level("Posição vertical", vz.y, 0f..1f, default = .86f) { vv(vz.copy(y = it)) }
            Level(if (vz.style == LyricVizStyle.RING) "Tamanho do anel" else "Largura", vz.width, .1f..1f, default = .8f) { vv(vz.copy(width = it)) }
            Level("Altura das barras", vz.height, .02f..0.4f, default = .12f) { vv(vz.copy(height = it)) }
            if (vz.style != LyricVizStyle.WAVE)
                Level("Quantidade de barras", vz.bars.toFloat(), LyricViz.MIN_BARS.toFloat()..LyricViz.MAX_BARS.toFloat(), default = 48f,
                    display = "${vz.bars}") { vv(vz.copy(bars = it.roundToInt())) }
            if (vz.style != LyricVizStyle.RING) Toggle("Graves no meio (espelhado)", vz.mirror) { vv(vz.copy(mirror = it)) }
            ColorSetting("Cor 1", vz.color1) { vv(vz.copy(color1 = it)) }
            ColorSetting("Cor 2", vz.color2) { vv(vz.copy(color2 = it)) }
            Level("Opacidade", vz.opacity, 0f..1f, default = .85f) { vv(vz.copy(opacity = it)) }
            Level("Brilho", vz.glow, 0f..1f, default = .5f) { vv(vz.copy(glow = it)) }
            Text("Fica atrás da letra e segue o áudio analisado (prévia = MP4). Aparece parado até a análise da música terminar. " +
                "Com o Anel, a capa ou o logo no centro ficam bonitos por dentro.", color = LMuted, fontSize = 11.sp)
        }
    }
    Group("03", "Logo", if (bg.logo.enabled) "Ligado" else "Sua marca no vídeo", true) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { logoPicker.launch(arrayOf("image/*")) }, border = BorderStroke(1.dp, LEdge)) {
                Text(if (bg.logo.enabled) "Trocar logo" else "Escolher logo (PNG)", color = LText, fontSize = 12.sp)
            }
            if (bg.logo.enabled) TextButton(onClick = { s(bg.copy(logo = bg.logo.copy(uri = ""))) }) {
                Text("Remover", color = EternoColors.Error, fontSize = 12.sp)
            }
        }
        if (bg.logo.enabled) {
            val lg = bg.logo
            fun l(v: LyricLogo) = s(bg.copy(logo = v))
            ScrollRow {
                Chip("Topo") { l(lg.copy(x = .5f, y = .1f)) }
                Chip("Topo esquerdo") { l(lg.copy(x = .16f, y = .08f)) }
                Chip("Topo direito") { l(lg.copy(x = .84f, y = .08f)) }
                Chip("Centro") { l(lg.copy(x = .5f, y = .5f)) }
                Chip("Embaixo") { l(lg.copy(x = .5f, y = .9f)) }
            }
            Level("Tamanho", lg.size, .04f..1f, default = .22f) { l(lg.copy(size = it)) }
            Level("Horizontal", lg.x, 0f..1f, default = .5f) { l(lg.copy(x = it)) }
            Level("Vertical", lg.y, 0f..1f, default = .1f) { l(lg.copy(y = it)) }
            Level("Opacidade", lg.opacity, 0f..1f, default = 1f) { l(lg.copy(opacity = it)) }
            if (advanced) Level("Rotação", lg.rotation, -180f..180f, default = 0f, display = "${lg.rotation.roundToInt()}°") { l(lg.copy(rotation = it)) }
            Toggle("Na frente da letra", lg.front) { l(lg.copy(front = it)) }
            Label("Animação")
            ScrollRow { LogoAnim.values().forEach { m -> Chip(m.label, lg.anim == m) { l(lg.copy(anim = m)) } } }
            if (lg.anim != LogoAnim.NONE) Level("Força da animação", lg.animAmount, 0f..2f, default = 1f) { l(lg.copy(animAmount = it)) }
            if (lg.anim.kick) Text("Reage aos kicks analisados da música (prévia = MP4).", color = LMuted, fontSize = 11.sp)
            Label("Entrada")
            ScrollRow { LogoIntro.values().forEach { m -> Chip(m.label, lg.intro == m) { l(lg.copy(intro = m)) } } }
            Label("Saída no fim do vídeo")
            ScrollRow { LogoIntro.values().forEach { m -> Chip(m.label, lg.outro == m) { l(lg.copy(outro = m)) } } }
            if (lg.intro != LogoIntro.NONE || lg.outro != LogoIntro.NONE)
                Level("Duração da entrada e da saída", lg.introSec, .2f..3f, default = .8f, display = "%.1f s".format(lg.introSec)) { l(lg.copy(introSec = it)) }
            Level("Aparecer depois de", lg.delaySec, 0f..30f, default = 0f, display = "%.1f s".format(lg.delaySec)) { l(lg.copy(delaySec = it)) }
            Label("Acabamento do logo")
            Level("Brilho neon", lg.glow, 0f..1f, default = 0f) { l(lg.copy(glow = it)) }
            if (lg.glow > 0f) ColorSetting("Cor do brilho", lg.glowColor) { l(lg.copy(glowColor = it)) }
            Level("Sombra", lg.shadow, 0f..1f, default = 0f) { l(lg.copy(shadow = it)) }
            Level("Reflexo de luz", lg.shine, 0f..1f, default = 0f) { l(lg.copy(shine = it)) }
        }
    }
    Group("04", "Fade in e fade out", fadeSubtitle(bg.fade), bg.fade.active) {
        val fd = bg.fade
        fun f(v: LyricFade) = s(bg.copy(fade = v))
        ScrollRow {
            Chip("Sem fade", !fd.active) { f(fd.copy(inSec = 0f, outSec = 0f)) }
            Chip("Suave", fd.inSec == 1.5f && fd.outSec == 3f) { f(fd.copy(inSec = 1.5f, outSec = 3f)) }
            Chip("Cinema", fd.inSec == 3f && fd.outSec == 5f) { f(fd.copy(inSec = 3f, outSec = 5f)) }
            Chip("Rápido", fd.inSec == .5f && fd.outSec == 1f) { f(fd.copy(inSec = .5f, outSec = 1f)) }
        }
        Level("Fade in (começo)", fd.inSec, 0f..8f, default = 0f, display = "%.1f s".format(fd.inSec)) { f(fd.copy(inSec = it)) }
        Level("Fade out (final)", fd.outSec, 0f..12f, default = 0f, display = "%.1f s".format(fd.outSec)) { f(fd.copy(outSec = it)) }
        ScrollRow {
            Chip("Preto", fd.color == 0xFF000000.toInt()) { f(fd.copy(color = 0xFF000000.toInt())) }
            Chip("Branco", fd.color == 0xFFFFFFFF.toInt()) { f(fd.copy(color = 0xFFFFFFFF.toInt())) }
        }
        ColorSetting("Cor do fade", fd.color) { f(fd.copy(color = it)) }
        Toggle("O áudio também faz fade", fd.audio) { f(fd.copy(audio = it)) }
        if (fd.audio) Text("O fade do som entra no vídeo exportado; a prévia toca o áudio normal.", color = LMuted, fontSize = 11.sp)
        Text("O fade acontece no começo e no fim do vídeo exportado. Num corte (Shorts, gancho), vale para as bordas do corte; na prévia, para o começo e o fim da música.",
            color = LMuted, fontSize = 11.sp)
    }
    Group("04", "Cor e luz", "Saturação, tom e luz vazada", advanced) {
        Level("Saturação", bg.saturation, 0f..2f, default = 1f) { s(bg.copy(saturation = it)) }
        Level("Tom de cor", bg.tintAmount, 0f..1f, default = 0f) { s(bg.copy(tintAmount = it)) }
        if (bg.tintAmount > 0f || bg.lightLeak > 0f) ColorSetting("Cor do tom", bg.tint) { s(bg.copy(tint = it)) }
        Level("Luz vazada (light leak)", bg.lightLeak, 0f..1f, default = 0f) { s(bg.copy(lightLeak = it)) }
    }
    Group("05", "Acabamento", "Vinheta e granulado", advanced) {
        Level("Vinheta", bg.vignette, 0f..1f, default = .45f) { s(bg.copy(vignette = it)) }
        Level("Granulado", bg.grain, 0f..0.3f, default = .05f) { s(bg.copy(grain = it)) }
    }
}

private fun fadeSubtitle(f: LyricFade): String = if (!f.active) "Entrar e sair do preto, do branco ou de uma cor"
    else "Entrada ${"%.1f".format(f.inSec)} s · saída ${"%.1f".format(f.outSec)} s" + if (f.audio) " · com áudio" else ""

/* ===================================================================== CENA */

@Composable
private fun SceneTab(track: LyricsTrack, set: (LyricsTrack) -> Unit, c: CoverStageControls, setCover: (CoverStageControls) -> Unit) {
    var lastTemplate by remember { mutableStateOf<LyricSceneTemplate?>(null) }
    Group("00", "Modelos completos", lastTemplate?.label ?: "Um toque monta o vídeo inteiro", true) {
        ScrollRow { LyricSceneTemplate.values().forEach { m -> Chip(m.label, lastTemplate == m) {
            lastTemplate = m; set(m.applyTo(track)) } } }
        Text(lastTemplate?.hint ?: "Aplica estilo do texto, animação, fundo, partículas, câmera, transições, palavra-chave, " +
            "visualizador, cinema, luz e fade de uma vez.", color = LMuted, fontSize = 11.sp)
        Text("A letra, os tempos, as partes, a tradução e a logo ficam como estão. Dá para desfazer no botão Desfazer " +
            "e ajustar tudo depois nas outras abas.", color = LMuted, fontSize = 11.sp)
    }
    val ex = track.extras
    fun x(v: LyricExtras) = set(track.copy(extras = v))
    val cam = ex.camera
    fun cm(v: LyricCamera) = x(ex.copy(camera = v))
    Group("00", "Câmera", LyricCamera.Preset.values().firstOrNull { it.camera == cam }?.label ?: "Personalizada", cam.active) {
        ScrollRow { LyricCamera.Preset.values().forEach { pr -> Chip(pr.label, cam == pr.camera) { cm(pr.camera) } } }
        Level("Zoom no kick", cam.punch, 0f..1f, default = 0f) { cm(cam.copy(punch = it)) }
        Level("Tremida nos kicks fortes", cam.shake, 0f..1f, default = 0f) { cm(cam.copy(shake = it)) }
        Level("Giro na troca de parte", cam.tilt, 0f..1f, default = 0f) { cm(cam.copy(tilt = it)) }
        Level("Flutuar (câmera na mão)", cam.drift, 0f..1f, default = 0f) { cm(cam.copy(drift = it)) }
        if (cam.punch > 0f) Level("Força mínima do kick", cam.threshold, 0f..0.95f, default = .55f) { cm(cam.copy(threshold = it)) }
        Text("A cena inteira se move junto: fundo, partículas, logo e letra. O giro acontece quando a música muda de parte " +
            "(verso → refrão…), marcada na aba Letra. O zoom e a tremida seguem os kicks da análise. Para não aparecer a borda, " +
            "a imagem fica um pouco mais perto quanto mais forte for o giro e a tremida.", color = LMuted, fontSize = 11.sp)
    }
    val tr = ex.transition
    fun tt(v: LyricTransition) = x(ex.copy(transition = v))
    Group("00", "Transições entre estrofes", if (tr.active) "${tr.style.label} · ${tr.cue.label}" else "Clarão, faixa de luz, zoom, glitch…", tr.active) {
        ScrollRow { LyricTransitionStyle.values().forEach { m -> Chip(m.label, tr.style == m) { tt(tr.copy(style = m)) } } }
        Text(tr.style.hint, color = LMuted, fontSize = 11.sp)
        if (tr.style != LyricTransitionStyle.NONE) {
            Text("Quando", color = LText, fontSize = 12.sp)
            ScrollRow { LyricTransitionCue.values().forEach { m -> Chip(m.label, tr.cue == m) { tt(tr.copy(cue = m)) } } }
            if (tr.cue == LyricTransitionCue.PAUSES)
                Level("Pausa mínima", tr.gapSec, .5f..10f, default = 1.5f, display = "%.1f s".format(tr.gapSec)) {
                    tt(tr.copy(gapSec = kotlin.math.round(it * 2f) / 2f)) }
            Level("Duração", tr.seconds, LyricTransition.MIN_SEC..LyricTransition.MAX_SEC, default = .6f,
                display = "%.1f s".format(tr.seconds)) { tt(tr.copy(seconds = kotlin.math.round(it * 10f) / 10f)) }
            Level("Intensidade", tr.amount, 0f..1f, default = 1f) { tt(tr.copy(amount = it)) }
            Text("A transição acontece em volta do começo da frase nova. \"Troca de parte\" usa as partes marcadas na aba Letra " +
                "(verso, refrão…). O cartão, a contagem, o botão e o fade ficam por cima, sem a transição.", color = LMuted, fontSize = 11.sp)
        }
    }
    val cn = ex.cinema
    fun cc(v: LyricCinema) = x(ex.copy(cinema = v))
    Group("00", "Cinema e luz", when {
        cn.hasBars && cn.hasLight -> "Faixas ${cn.bars.label.lowercase()} · raios e flare"
        cn.hasBars -> "Faixas ${cn.bars.label.lowercase()}"
        cn.hasLight -> "Raios de luz e flare"
        else -> "Faixas de cinema, raios de luz e flare"
    }, cn.active) {
        Text("Faixas de cinema", color = LText, fontSize = 12.sp)
        ScrollRow { LyricCinemaBars.values().forEach { m -> Chip(m.label, cn.bars == m) { cc(cn.copy(bars = m)) } } }
        Text(cn.bars.hint, color = LMuted, fontSize = 11.sp)
        if (cn.bars != LyricCinemaBars.OFF) {
            Level("Altura das faixas", cn.barSize, LyricCinema.MIN_BAR..LyricCinema.MAX_BAR, default = .12f,
                display = "${(cn.barSize * 100).roundToInt()}%") { cc(cn.copy(barSize = it)) }
            if (cn.bars == LyricCinemaBars.CHORUS)
                Level("Tempo para entrar e sair", cn.slideSec, .1f..2f, default = .6f, display = "%.1f s".format(cn.slideSec)) {
                    cc(cn.copy(slideSec = kotlin.math.round(it * 10f) / 10f)) }
            ColorSetting("Cor das faixas", cn.barColor) { cc(cn.copy(barColor = it)) }
        }
        Text("Luz", color = LText, fontSize = 12.sp)
        Level("Raios de luz", cn.rays, 0f..1f, default = 0f) { cc(cn.copy(rays = it)) }
        Level("Flare de lente", cn.flare, 0f..1f, default = 0f) { cc(cn.copy(flare = it)) }
        if (cn.hasLight) {
            ScrollRow { LyricCinema.LightSpot.values().forEach { m ->
                Chip(m.label, cn.lightX == m.x && cn.lightY == m.y) { cc(cn.copy(lightX = m.x, lightY = m.y)) } } }
            Level("Luz na horizontal", cn.lightX, -.2f..1.2f, default = .5f) { cc(cn.copy(lightX = it)) }
            Level("Luz na vertical", cn.lightY, -.2f..1.2f, default = .05f) { cc(cn.copy(lightY = it)) }
            Level("Brilha no kick", cn.beat, 0f..1f, default = .5f) { cc(cn.copy(beat = it)) }
            ColorSetting("Cor da luz", cn.lightColor) { cc(cn.copy(lightColor = it)) }
        }
        Text("As faixas e a luz ficam paradas por cima da cena, mesmo com a câmera se mexendo. \"No refrão\" usa as partes " +
            "marcadas na aba Letra. O cartão, a contagem e o botão Inscreva-se ficam por cima das faixas.", color = LMuted, fontSize = 11.sp)
    }
    Group("01", "Cartão de título", if (c.openEnabled) "${c.openStyle.label} · ${"%.1f".format(c.openSeconds)} s"
        else "Nome da música e do artista no começo", c.openEnabled) {
        Toggle("Mostrar o cartão de título", c.openEnabled) { setCover(c.copy(openEnabled = it)) }
        if (c.openEnabled) CoverOpeningControls(c, setCover, CoverOpening.LYRICS_NOTE)
    }
    Group("02", "Contagem 3, 2, 1", ex.countdown.label, ex.countdown != LyricCountdown.OFF) {
        ScrollRow { LyricCountdown.values().forEach { m -> Chip(m.label, ex.countdown == m) { x(ex.copy(countdown = m)) } } }
        Text(ex.countdown.hint, color = LMuted, fontSize = 11.sp)
        if (ex.countdown == LyricCountdown.GAPS)
            Level("Pausa que traz a contagem", ex.countGapSec, LyricExtras.MIN_GAP..LyricExtras.MAX_GAP, default = 8f,
                display = "%.0f s".format(ex.countGapSec)) { x(ex.copy(countGapSec = kotlin.math.round(it))) }
        if (ex.countdown != LyricCountdown.OFF) {
            ColorSetting("Cor da contagem", ex.countColor) { x(ex.copy(countColor = it)) }
            Text("Os números caem nas batidas da música: aparecem quando a análise do ritmo termina. " +
                "Uma frase que começa antes de uns 2 segundos fica sem contagem.", color = LMuted, fontSize = 11.sp)
        }
    }
    Group("03", "Botão Inscreva-se", if (c.subEnabled) CoverSubscribe.summary(c) else "Um botão animado que aparece, é clicado e toca o sino",
        c.subEnabled) {
        Toggle("Mostrar o botão", c.subEnabled) { setCover(c.copy(subEnabled = it)) }
        if (c.subEnabled) CoverSubscribeControls(c, setCover, CoverStageControls.spotlight())
    }
}

/* ================================================================ keyframes */

internal class KeyCtx(val settings: VisualizerSettings, val timeMs: Long, val onSettingsChange: (VisualizerSettings) -> Unit)

/**
 * A slider that can be animated: ◇ adds a keyframe at the playhead, ◆ removes it; with
 * keyframes, moving the slider writes the key here. Same Automation as the spectrum, so
 * preview, export and the timeline diamonds all agree.
 */
@Composable
private fun KeyLevel(k: KeyCtx, param: AnimatableParam, default: Float? = null,
                     display: ((Float) -> String)? = null) {
    val settings = k.settings; val timeMs = k.timeMs
    val keys = settings.automation[param.id].orEmpty()
    val animated = keys.isNotEmpty()
    val value = if (animated) Automation.valueAt(keys, timeMs) ?: param.read(settings) else param.read(settings)
    val here = Automation.keyNear(keys, timeMs)
    fun withKeys(list: List<ParamKey>) = settings.copy(automation =
        if (list.isEmpty()) settings.automation - param.id else settings.automation + (param.id to list))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(param.label + if (animated) " · animado" else "", color = LText, fontSize = 12.sp, modifier = Modifier.weight(1f))
        if (!animated && default != null && kotlin.math.abs(value - default) > 1e-3f)
            Text("↺", color = LAccent, fontSize = 14.sp, modifier = Modifier.clickable { k.onSettingsChange(param.write(settings, default)) }.padding(horizontal = 6.dp))
        Text(display?.invoke(value) ?: "${(value * 100f).roundToInt()}%", color = LAccent, fontSize = 11.sp)
        Text(if (here != null) "◆" else "◇", color = if (here != null || animated) LAccent else LMuted, fontSize = 18.sp,
            modifier = Modifier.clickable {
                k.onSettingsChange(withKeys(if (here != null) Automation.removeKey(keys, timeMs) else Automation.setKey(keys, timeMs, value)))
            }.padding(horizontal = 8.dp, vertical = 4.dp))
    }
    Slider(value = value.coerceIn(param.min, param.max), valueRange = param.min..param.max, modifier = Modifier.fillMaxWidth(), colors = sliderColors(),
        onValueChange = { v -> k.onSettingsChange(if (animated) withKeys(Automation.setKey(keys, timeMs, v)) else param.write(settings, v)) })
    if (here != null) {
        ScrollRow {
            Text("Curva até o próximo:", color = LMuted, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterVertically))
            KeyEase.values().forEach { e ->
                Chip(e.label, here.ease == e) { k.onSettingsChange(withKeys(Automation.setKey(keys, here.timeMs, here.value, e))) }
            }
        }
    }
}

/* =============================================================== controles */

@Composable
private fun Group(number: String, title: String, subtitle: String, initiallyExpanded: Boolean,
                  content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    // Design 1: groups are not a sequence, so no "01/02" badges; an open group gets a quiet amber edge.
    val edge = androidx.compose.ui.graphics.SolidColor(if (expanded) LAccent.copy(alpha = .40f) else LEdge)
    Surface(shape = RoundedCornerShape(20.dp), color = LCard, border = BorderStroke(1.dp, edge)) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = LText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(subtitle, color = LMuted, fontSize = 11.sp, maxLines = 1)
                }
                Text(if (expanded) "−" else "+", color = if (expanded) LAccent else LMuted, fontSize = 22.sp)
            }
            if (expanded) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

@Composable
private fun switchColors() = SwitchDefaults.colors(
    checkedThumbColor = EternoColors.OnAccent, checkedTrackColor = LAccent, checkedBorderColor = LAccent,
    uncheckedThumbColor = LMuted, uncheckedTrackColor = EternoColors.Surface, uncheckedBorderColor = LEdge)

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = LAccentSoft, activeTrackColor = LAccent, inactiveTrackColor = LEdge,
    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)

@Composable
internal fun LyricsChip(label: String, selected: Boolean = false, onClick: () -> Unit) = Chip(label, selected, onClick)

@Composable
private fun Chip(label: String, selected: Boolean = false, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(12.dp), color = if (selected) EternoColors.Selected else EternoColors.Surface,
        border = if (selected) BorderStroke(1.dp, LGlow) else BorderStroke(1.dp, LEdge), modifier = Modifier.clickable(onClick = onClick)) {
        Text(label, color = if (selected) LAccentSoft else LText, fontSize = 12.sp, maxLines = 1,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
    }
}

@Composable
private fun ScrollRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)

/** All options visible at once, three per row (so 40 effects stay easy to scan). */
@Composable
private fun <T> Grid(items: List<T>, label: (T) -> String, selected: (T) -> Boolean, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { item ->
                    val on = selected(item)
                    Surface(shape = RoundedCornerShape(10.dp), color = if (on) EternoColors.Selected else EternoColors.Surface,
                        border = BorderStroke(1.dp, if (on) LAccent else LEdge),
                        modifier = Modifier.weight(1f).clickable { onPick(item) }) {
                        Text(label(item), color = if (on) LAccent else LText, fontSize = 11.sp, maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp))
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, color = LMuted, fontSize = 11.sp)

/** 1.15.0: the translation line under each phrase (on/off, look, paste all at once). */
@Composable
private fun TranslationGroup(track: LyricsTrack, set: (LyricsTrack) -> Unit) {
    val tr = track.translation
    val count = track.translatedCount
    Group("T", "Tradução", if (tr.enabled) "Ligada · $count de ${track.lines.size} frases"
        else "Uma segunda linha menor com a frase em outra língua", tr.enabled) {
        Toggle("Mostrar a tradução", tr.enabled) { set(track.copy(translation = tr.copy(enabled = it))) }
        Text("Escreva a tradução de cada frase em Editar frases, ou cole tudo aqui: uma linha por frase, na ordem. " +
            "Um .lrc com duas linhas no mesmo tempo já entra com a tradução.", color = LMuted, fontSize = 12.sp)
        var pasted by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(value = pasted, onValueChange = { pasted = it.take(LyricsTrack.MAX_LINES * 130) },
            label = { Text("Colar a tradução") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Aplicar nas frases") {
                if (pasted.isNotBlank()) {
                    set(track.copy(lines = LyricTranslation.paste(track.lines, pasted),
                        translation = tr.copy(enabled = true)))
                    pasted = ""
                }
            }
            if (count > 0) Chip("Apagar as traduções") {
                set(track.copy(lines = track.lines.map { it.copy(translation = null) }))
            }
        }
        if (tr.enabled) {
            Toggle("Em cima da frase", tr.above) { set(track.copy(translation = tr.copy(above = it))) }
            Level("Tamanho", tr.size, .3f..1f, default = .55f) { set(track.copy(translation = tr.copy(size = it))) }
            Level("Distância da frase", tr.gap, 0f..1.5f, default = .30f, display = "%.2f".format(tr.gap)) {
                set(track.copy(translation = tr.copy(gap = it)))
            }
            Level("Opacidade", tr.opacity, .1f..1f, default = .85f) { set(track.copy(translation = tr.copy(opacity = it))) }
            ColorSetting("Cor da tradução", tr.color) { set(track.copy(translation = tr.copy(color = it))) }
        }
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = LText, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = change, colors = switchColors())
    }
}

@Composable
private fun Level(label: String, value: Float, range: ClosedFloatingPointRange<Float>, default: Float? = null,
                  display: String = "${(value * 100f).roundToInt()}%", change: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = LText, fontSize = 12.sp, modifier = Modifier.weight(1f))
        if (default != null && kotlin.math.abs(value - default) > 1e-3f)
            Text("↺", color = LAccent, fontSize = 14.sp, modifier = Modifier.clickable { change(default) }.padding(horizontal = 6.dp))
        Text(display, color = LAccent, fontSize = 11.sp)
    }
    Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = change, valueRange = range,
        modifier = Modifier.fillMaxWidth(), colors = sliderColors())
}

@Composable
private fun IconBtn(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(enabled = enabled, onClickLabel = description, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, description, tint = if (enabled) LText else LMuted.copy(alpha = .35f), modifier = Modifier.size(22.dp))
    }
}

/** Swatches plus hue / saturation / brightness (and opacity when allowed). */
@Composable
private fun ColorSetting(label: String, color: Int, allowAlpha: Boolean = false, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = LText, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text("#" + Integer.toHexString(color).padStart(8, '0').uppercase().let { if (allowAlpha) it else it.drop(2) },
            color = LMuted, fontSize = 11.sp)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(color)).border(1.dp, LEdge, CircleShape))
    }
    if (!open) return
    ScrollRow {
        LyricsPalette.swatches.forEach { sw ->
            Box(Modifier.size(28.dp).clip(CircleShape).background(Color(sw))
                .border(if ((sw or 0xFF000000.toInt()) == (color or 0xFF000000.toInt())) 2.dp else 1.dp,
                    if ((sw or 0xFF000000.toInt()) == (color or 0xFF000000.toInt())) LAccent else LEdge, CircleShape)
                .clickable { onChange((sw and 0x00FFFFFF) or (color and 0xFF000000.toInt())) })
        }
    }
    val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }
    val alpha = (color ushr 24) and 255
    fun emit(h: Float = hsv[0], s: Float = hsv[1], v: Float = hsv[2], a: Int = alpha) =
        onChange(android.graphics.Color.HSVToColor(a, floatArrayOf(h, s, v)))
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
        .background(Brush.horizontalGradient((0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) })))
    Level("Matiz", hsv[0], 0f..360f, display = "${hsv[0].roundToInt()}°") { emit(h = it) }
    Level("Saturação", hsv[1], 0f..1f) { emit(s = it) }
    Level("Luminosidade", hsv[2], 0f..1f) { emit(v = it) }
    if (allowAlpha) Level("Opacidade", alpha / 255f, 0f..1f) { emit(a = (it * 255).roundToInt()) }
}

internal object LyricsPalette {
    val swatches: List<Int> = listOf(
        0xFFFFFFFF, 0xFFF1F4FA, 0xFF9BA8B8, 0xFF303949, 0xFF000000,
        0xFFAC94FF, 0xFFD2C7FF, 0xFF70E7EC, 0xFF7FDDB8, 0xFFFFE14D,
        0xFFFFC978, 0xFFFF8A3D, 0xFFFF4F8B, 0xFFFF2E4D, 0xFFFF4FD8,
        0xFF4F7CFF, 0xFF2EC4FF, 0xFF3DDC84,
    ).map { it.toInt() }
}

