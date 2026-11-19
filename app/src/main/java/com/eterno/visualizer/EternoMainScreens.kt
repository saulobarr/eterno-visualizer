package com.eterno.visualizer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import com.eterno.visualizer.ui.theme.EternoIcons
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoRadius
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Item 550: the four main areas. The editor opens full screen, outside this bar. */
internal enum class MainTab(val label: String, val icon: ImageVector) {
    HOME("Início", EternoIcons.Home),
    MUSIC("Músicas", EternoIcons.Music),
    CREATE("Criar", EternoIcons.Create),
    LIBRARY("Projetos", EternoIcons.Projects),
    EXPORTS("Exportações", EternoIcons.Export),
}

/** Library status, shown with text and a symbol, never colour alone. */
internal enum class ProjectStatus(val label: String, val glyph: String) {
    DRAFT("Rascunho", "○"),
    QUEUED("Exportando", "◔"),
    EXPORTED("Exportado", "✓"),
}

internal object MainScreensLogic {
    fun status(project: StudioProject, exportingId: String?): ProjectStatus = when {
        project.id == exportingId -> ProjectStatus.QUEUED
        project.exportedAt > 0L -> ProjectStatus.EXPORTED
        else -> ProjectStatus.DRAFT
    }

    enum class Filter(val label: String) { ALL("Todos"), DRAFTS("Rascunhos"), EXPORTED("Exportados") }
    enum class Sort(val label: String) { RECENT("Recentes"), NAME("Nome") }

    fun filter(projects: List<StudioProject>, query: String, filter: Filter, sort: Sort,
               exportingId: String?): List<StudioProject> {
        val q = query.trim().lowercase(Locale.ROOT)
        return projects.filter { p ->
            (q.isEmpty() || p.name.lowercase(Locale.ROOT).contains(q) ||
                (p.audioName?.lowercase(Locale.ROOT)?.contains(q) == true)) &&
                when (filter) {
                    Filter.ALL -> true
                    Filter.DRAFTS -> status(p, exportingId) == ProjectStatus.DRAFT
                    Filter.EXPORTED -> status(p, exportingId) == ProjectStatus.EXPORTED
                }
        }.let { list ->
            when (sort) {
                Sort.RECENT -> list.sortedByDescending { it.updatedAt }
                Sort.NAME -> list.sortedBy { it.name.lowercase(Locale.ROOT) }
            }
        }
    }

    /** The template thumbnail that represents a project's scene until real captures exist. */
    fun presetFor(scene: StudioScene): StudioPreset = when (scene) {
        StudioScene.PHONK_PULSE -> StudioPreset.PHONK_PULSE
        StudioScene.FELINE -> StudioPreset.FELINE
        StudioScene.REFERENCE -> StudioPreset.AVEE_REFERENCE
        StudioScene.AURA -> StudioPreset.AURA
        StudioScene.PRISM_ORB -> StudioPreset.PRISM_ORB
        StudioScene.CHROME_PULSE -> StudioPreset.CHROME_PULSE
        StudioScene.FLAME_REACTOR -> StudioPreset.FLAME_REACTOR
        StudioScene.TIDAL_FLOW -> StudioPreset.TIDAL_FLOW
        StudioScene.AURORA_DREAM -> StudioPreset.AURORA_DREAM
        StudioScene.CRIMSON -> StudioPreset.CRIMSON
        StudioScene.CLASSIC, StudioScene.LYRICS -> StudioPreset.NIGHTDRIVE
    }

    /** Templates shown first: few, visually distinct. */
    val featured = listOf(StudioPreset.PHONK_PULSE, StudioPreset.FELINE, StudioPreset.AVEE_REFERENCE,
        StudioPreset.AURA, StudioPreset.PRISM_ORB)
    val gallery = listOf(StudioPreset.PHONK_PULSE, StudioPreset.FELINE, StudioPreset.AVEE_REFERENCE,
        StudioPreset.AURA, StudioPreset.PRISM_ORB, StudioPreset.NIGHTDRIVE, StudioPreset.MINIMAL)
}

private val Bg = EternoColors.Background
private val Panel = EternoColors.Surface
private val CardC = EternoColors.Card
private val Edge = EternoColors.Border
private val Brand = EternoColors.Accent
private val OnBrand = EternoColors.OnAccent
private val TextC = EternoColors.Text
private val Dim = EternoColors.Muted

@Composable
internal fun EternoMainShell(tab: MainTab, onTab: (MainTab) -> Unit, exporting: Boolean,
                             content: @Composable () -> Unit) {
    // Back from another area returns to Início before leaving the app.
    BackHandler(enabled = tab != MainTab.HOME) { onTab(MainTab.HOME) }
    Column(Modifier.fillMaxSize().background(Bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        Row(Modifier.fillMaxWidth().background(Panel).navigationBarsPadding().height(72.dp)) {
            MainTab.values().forEach { t ->
                val on = t == tab
                Column(Modifier.weight(1f).height(72.dp).clickable { onTab(t) }
                    .semantics { contentDescription = t.label },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Box(Modifier.width(56.dp).height(28.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (on) EternoColors.Selected else Color.Transparent),
                        contentAlignment = Alignment.Center) {
                        Icon(t.icon, contentDescription = null, tint = if (on) Brand else Dim,
                            modifier = Modifier.size(22.dp))
                        if (t == MainTab.EXPORTS && exporting)
                            Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 12.dp)
                                .size(7.dp).clip(RoundedCornerShape(4.dp)).background(EternoColors.Live))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(t.label, color = if (on) Brand else Dim, fontSize = 11.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = TextC, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f))
        if (action != null && onAction != null)
            TextButton(onClick = onAction) { Text(action, color = Brand, fontSize = 13.sp) }
    }
}

@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.height(56.dp).clickable(onClick = onClick), shape = RoundedCornerShape(16.dp),
        color = Brand) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = OnBrand, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ShortcutCard(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier) {
    Surface(modifier.height(78.dp).clickable(onClick = onClick), shape = RoundedCornerShape(EternoRadius.Medium),
        color = CardC, border = BorderStroke(1.dp, Edge)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, tint = Brand, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, color = TextC, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun StatusLabel(status: ProjectStatus) {
    val color = when (status) {
        ProjectStatus.DRAFT -> Dim
        ProjectStatus.QUEUED -> EternoColors.Warning
        ProjectStatus.EXPORTED -> EternoColors.Success
    }
    Text(status.glyph + "  " + status.label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
}

/** A captured frame of the project when there is one, else its template's art. */
@Composable
private fun ProjectThumb(p: StudioProject, modifier: Modifier) {
    val context = LocalContext.current
    val version by ProjectThumbnails.version.collectAsState()
    val bitmap by produceState<android.graphics.Bitmap?>(null, p.id, version) {
        value = withContext(Dispatchers.IO) { ProjectThumbnails.load(context, p.id) }
    }
    val img = bitmap
    if (img != null) {
        Image(img.asImageBitmap(), contentDescription = "Prévia de " + p.name,
            contentScale = ContentScale.Crop, modifier = modifier.clip(RoundedCornerShape(11.dp)))
    } else if (p.scene == StudioScene.LYRICS) {
        Box(modifier.clip(RoundedCornerShape(11.dp)).background(Brush.linearGradient(
            listOf(EternoColors.Selected, EternoColors.Background))), contentAlignment = Alignment.Center) {
            Text("Aa", color = EternoColors.AccentSoft, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        StudioTemplateThumbnail(MainScreensLogic.presetFor(p.scene), modifier)
    }
}

/** Início/Criar: one card per studio (Spectrum or Lyrics). */
@Composable
private fun CreateKindCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector,
                           primary: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Surface(modifier.clickable(onClick = onClick), shape = RoundedCornerShape(EternoRadius.Medium),
        color = if (primary) EternoColors.Accent else EternoColors.Card,
        border = BorderStroke(1.dp, if (primary) EternoColors.Accent else EternoColors.Border)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = if (primary) EternoColors.OnAccent else EternoColors.Accent,
                modifier = Modifier.size(26.dp))
            Text(title, color = if (primary) EternoColors.OnAccent else EternoColors.Text, fontSize = 17.sp,
                fontWeight = FontWeight.Bold)
            Text(subtitle, color = if (primary) EternoColors.OnAccent.copy(alpha = .75f) else EternoColors.Muted,
                fontSize = 12.sp, maxLines = 2)
        }
    }
}

private fun whenText(ms: Long): String = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date(ms))

// ---------------------------------------------------------------- Início (542)

@Composable
internal fun HomeTab(
    projects: List<StudioProject>, exportingId: String?, hasSession: Boolean,
    onOpen: (String) -> Unit, onNew: () -> Unit, onImport: () -> Unit,
    onTemplate: (StudioPreset) -> Unit, onGo: (MainTab) -> Unit, onResumeSession: () -> Unit,
    onNewLyrics: () -> Unit = {},
) {
    // Redesign: an editorial opening — brand, one idea, one main action, then "continue".
    val last = projects.maxByOrNull { it.updatedAt }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(EternoIcons.Infinity, contentDescription = null, tint = Brand, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("ETERNO", color = TextC, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp)
                Text("STUDIO", color = Dim, fontSize = 10.sp, letterSpacing = 4.sp)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("O som ganha\nforma.", color = TextC, fontSize = 38.sp, lineHeight = 42.sp,
                fontWeight = FontWeight.Bold)
            Text("Crie visuais que se movem com a sua música.", color = Dim, fontSize = 15.sp)
        }
        HomeHero(Modifier.fillMaxWidth().height(250.dp))
        // Two separate studios: the spectrum visualizer and the animated lyrics.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CreateKindCard("Spectrum", "Visual que reage à música", EternoIcons.Waveform, true, onNew, Modifier.weight(1f))
            CreateKindCard("Lyrics", "Letra animada no tempo", EternoIcons.Content, false, onNewLyrics, Modifier.weight(1f))
        }
        Surface(Modifier.fillMaxWidth().height(50.dp).clickable { onGo(MainTab.MUSIC) },
            shape = RoundedCornerShape(16.dp), color = Color.Transparent, border = BorderStroke(1.dp, Edge)) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(EternoIcons.Music, contentDescription = null, tint = TextC, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Minhas músicas", color = TextC, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
        if (last != null) {
            Text("CONTINUAR CRIANDO", color = Dim, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
            Surface(Modifier.fillMaxWidth().clickable { onOpen(last.id) }, shape = RoundedCornerShape(EternoRadius.Medium),
                color = Panel) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ProjectThumb(last, Modifier.width(64.dp).height(64.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(last.name, color = TextC, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text((last.audioName ?: "Sem música") + " · " + whenText(last.updatedAt),
                            color = if (last.audioName == null) EternoColors.Caution else Dim, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Surface(Modifier.size(44.dp).semantics { contentDescription = "Abrir projeto" },
                        shape = RoundedCornerShape(22.dp), color = EternoColors.Selected) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(EternoIcons.Play, contentDescription = null, tint = Brand, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            if (projects.size > 1) {
                TextButton(onClick = { onGo(MainTab.LIBRARY) }) {
                    Text("Ver todos os projetos (" + projects.size + ")", color = Brand, fontSize = 13.sp)
                }
            }
        }
        if (hasSession) {
            TextButton(onClick = onResumeSession) {
                Icon(EternoIcons.Play, contentDescription = null, tint = EternoColors.Live, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retomar sessão de áudio", color = TextC, fontSize = 13.sp)
            }
        }
    }
}

/**
 * Brand hero: a ring of bars breathing slowly around a dark disc with the ∞.
 * One light animation (static when the system turns animations off).
 */
@Composable
private fun HomeHero(modifier: Modifier) {
    val context = LocalContext.current
    val reduced = remember {
        android.provider.Settings.Global.getFloat(context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val t = if (reduced) 0f else {
        val tr = androidx.compose.animation.core.rememberInfiniteTransition(label = "hero")
        val v by tr.animateFloat(0f, (2 * Math.PI).toFloat(),
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core.tween(9000, easing = androidx.compose.animation.core.LinearEasing)),
            label = "phase")
        v
    }
    val brand = Brand; val soft = EternoColors.AccentSoft; val cyan = EternoColors.Live
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = "Arte do Eterno Studio" }) {
        val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * .30f
        val bars = 120
        for (i in 0 until bars) {
            val a = (2 * Math.PI * i / bars).toFloat()
            val wave = .5f + .5f * kotlin.math.sin(a * 3f + t) * kotlin.math.cos(a * 5f - t * .7f)
            val len = r * (.08f + .42f * wave * wave)
            val dx = kotlin.math.sin(a); val dy = -kotlin.math.cos(a)
            val color = if (i % 11 == 0) cyan.copy(alpha = .8f) else brand.copy(alpha = .55f + .45f * wave)
            drawLine(color, androidx.compose.ui.geometry.Offset(c.x + dx * (r + 4.dp.toPx()), c.y + dy * (r + 4.dp.toPx())),
                androidx.compose.ui.geometry.Offset(c.x + dx * (r + 4.dp.toPx() + len), c.y + dy * (r + 4.dp.toPx() + len)),
                strokeWidth = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        drawCircle(brand.copy(alpha = .18f), r * 1.02f, c)
        drawCircle(Color(0xFF05060B), r, c)
        drawCircle(soft.copy(alpha = .9f), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        // ∞ drawn with the same curve as the icon
        val s = r * .055f
        val path = androidx.compose.ui.graphics.Path().apply {
            fun p(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(c.x + (x - 12f) * s, c.y + (y - 12f) * s)
            val a0 = p(6.6f, 8.5f); moveTo(a0.x, a0.y)
            val b1 = p(3.9f, 8.5f); val b2 = p(2.5f, 10.2f); val b3 = p(2.5f, 12f); cubicTo(b1.x, b1.y, b2.x, b2.y, b3.x, b3.y)
            val c1 = p(2.5f, 13.8f); val c2 = p(3.9f, 15.5f); val c3 = p(6.6f, 15.5f); cubicTo(c1.x, c1.y, c2.x, c2.y, c3.x, c3.y)
            val d1 = p(10f, 15.5f); val d2 = p(14f, 8.5f); val d3 = p(17.4f, 8.5f); cubicTo(d1.x, d1.y, d2.x, d2.y, d3.x, d3.y)
            val e1 = p(20.1f, 8.5f); val e2 = p(21.5f, 10.2f); val e3 = p(21.5f, 12f); cubicTo(e1.x, e1.y, e2.x, e2.y, e3.x, e3.y)
            val f1 = p(21.5f, 13.8f); val f2 = p(20.1f, 15.5f); val f3 = p(17.4f, 15.5f); cubicTo(f1.x, f1.y, f2.x, f2.y, f3.x, f3.y)
            val g1 = p(14f, 15.5f); val g2 = p(10f, 8.5f); cubicTo(g1.x, g1.y, g2.x, g2.y, a0.x, a0.y)
            close()
        }
        drawPath(path, soft, style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

@Composable
private fun ProjectRow(p: StudioProject, status: ProjectStatus, onOpen: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = onOpen), shape = RoundedCornerShape(EternoRadius.Medium),
        color = CardC, border = BorderStroke(1.dp, Edge)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            ProjectThumb(p, Modifier.width(64.dp).height(64.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, color = TextC, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.audioName ?: "Sem música · toque para escolher",
                    color = if (p.audioName == null) EternoColors.Caution else Dim, fontSize = 11.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
                StatusLabel(status)
            }
        }
    }
}

// ---------------------------------------------------------------- Criar

@Composable
internal fun CreateTab(onNew: () -> Unit, onImport: () -> Unit, onTemplate: (StudioPreset) -> Unit,
                       onNewLyrics: () -> Unit = {}) {
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Criar", color = TextC, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                CreateKindCard("Lyrics", "Letra animada: estilos, efeitos, sincronia e ritmo", EternoIcons.Content,
                    false, onNewLyrics, Modifier.fillMaxWidth())
                Text("SPECTRUM", color = Dim, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold)
                PrimaryButton("Spectrum em branco", onNew, Modifier.fillMaxWidth())
                Surface(Modifier.fillMaxWidth().height(52.dp).clickable(onClick = onImport),
                    shape = RoundedCornerShape(16.dp), color = CardC, border = BorderStroke(1.dp, Edge)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Começar por uma música", color = TextC, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Text("Ou escolha um template", color = Dim, fontSize = 13.sp)
            }
        }
        items(MainScreensLogic.gallery) { preset ->
            Surface(Modifier.clickable { onTemplate(preset) }, shape = RoundedCornerShape(EternoRadius.Medium),
                color = CardC, border = BorderStroke(1.dp, Edge)) {
                Column {
                    StudioTemplateThumbnail(preset, Modifier.fillMaxWidth().height(120.dp))
                    Column(Modifier.padding(10.dp)) {
                        Text(preset.label, color = TextC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(preset.subtitle, color = Dim, fontSize = 11.sp, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Biblioteca (561)

@Composable
internal fun LibraryTab(
    projects: List<StudioProject>, exportingId: String?,
    onOpen: (String) -> Unit, onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit, onDelete: (String) -> Unit, onNew: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(MainScreensLogic.Filter.ALL) }
    var sort by remember { mutableStateOf(MainScreensLogic.Sort.RECENT) }
    var renaming by remember { mutableStateOf<StudioProject?>(null) }
    var newName by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<StudioProject?>(null) }
    val shown = MainScreensLogic.filter(projects, query, filter, sort, exportingId)

    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Projetos", color = TextC, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(value = query, onValueChange = { query = it.take(48) },
                    placeholder = { Text("Buscar projeto ou música") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MainScreensLogic.Filter.values().forEach { f ->
                        Chip(f.label, f == filter) { filter = f }
                    }
                    Spacer(Modifier.width(8.dp))
                    MainScreensLogic.Sort.values().forEach { s ->
                        Chip("↕ " + s.label, s == sort) { sort = s }
                    }
                }
                Text(StudioPreviewPresentation.savedProjectCount(projects.size), color = Dim, fontSize = 11.sp)
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                Surface(shape = RoundedCornerShape(EternoRadius.Large), color = Panel, border = BorderStroke(1.dp, Edge)) {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (projects.isEmpty()) "Sua biblioteca começa aqui" else "Nada encontrado",
                            color = TextC, fontWeight = FontWeight.SemiBold)
                        Text(if (projects.isEmpty()) "Crie um projeto para ele aparecer aqui."
                            else "Tente outro nome ou filtro.", color = Dim, fontSize = 12.sp)
                        if (projects.isEmpty()) PrimaryButton("Novo edit", onNew, Modifier.fillMaxWidth())
                    }
                }
            }
        }
        items(shown, key = { it.id }) { p ->
            var menu by remember { mutableStateOf(false) }
            Surface(Modifier.clickable { onOpen(p.id) }, shape = RoundedCornerShape(EternoRadius.Medium),
                color = CardC, border = BorderStroke(1.dp, Edge)) {
                Column {
                    Box {
                        ProjectThumb(p, Modifier.fillMaxWidth().height(104.dp))
                        Box(Modifier.align(Alignment.TopEnd)) {
                            TextButton(onClick = { menu = true },
                                modifier = Modifier.semantics { contentDescription = "Mais ações" }) {
                                Icon(EternoIcons.More, contentDescription = null, tint = TextC)
                            }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Abrir") }, onClick = { menu = false; onOpen(p.id) })
                                DropdownMenuItem(text = { Text("Renomear") },
                                    onClick = { menu = false; renaming = p; newName = p.name })
                                DropdownMenuItem(text = { Text("Duplicar") }, onClick = { menu = false; onDuplicate(p.id) })
                                DropdownMenuItem(text = { Text("Excluir", color = EternoColors.Error) },
                                    onClick = { menu = false; deleting = p })
                            }
                        }
                    }
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(p.name, color = TextC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(MainScreensLogic.presetFor(p.scene).label + " · " + whenText(p.updatedAt),
                            color = Dim, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p.audioName == null) Text("Sem música", color = EternoColors.Caution, fontSize = 11.sp)
                        StatusLabel(MainScreensLogic.status(p, exportingId))
                    }
                }
            }
        }
    }
    renaming?.let { p ->
        AlertDialog(onDismissRequest = { renaming = null }, title = { Text("Renomear projeto") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it.take(48) },
                label = { Text("Nome") }, singleLine = true) },
            confirmButton = { TextButton(onClick = { onRename(p.id, newName); renaming = null }) { Text("Salvar") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancelar") } })
    }
    deleting?.let { p ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Excluir projeto?") },
            text = { Text("O projeto “" + p.name + "” será excluído deste aparelho. A música original não é apagada.") },
            confirmButton = { TextButton(onClick = { onDelete(p.id); deleting = null }) {
                Text("Excluir", color = EternoColors.Error) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancelar") } })
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onClick: () -> Unit) {
    Surface(Modifier.height(36.dp).clickable(onClick = onClick), shape = RoundedCornerShape(18.dp),
        color = if (on) Brand else Panel, border = BorderStroke(1.dp, if (on) Brand else Edge)) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (on) OnBrand else TextC, fontSize = 12.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
        }
    }
}

// ---------------------------------------------------------------- Exportações

@Composable
internal fun ExportsTab(
    status: EternoExportStatus, lastExportUri: Uri?, exportingName: String?,
    exported: List<StudioProject>, onOpenExport: (Uri) -> Unit, onOpenProject: (String) -> Unit,
    onBackup: () -> Unit, onRestore: () -> Unit, hasProjects: Boolean,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Exportações", color = TextC, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Surface(shape = RoundedCornerShape(EternoRadius.Large),
            color = if (status.completed) EternoColors.SuccessSurface else Panel, border = BorderStroke(1.dp, Edge)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    status.running -> {
                        Text("◔  Exportando" + (exportingName?.let { " · $it" } ?: ""), color = EternoColors.Warning,
                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        LinearProgressIndicator(progress = { status.percent / 100f }, modifier = Modifier.fillMaxWidth(),
                            color = Brand, trackColor = EternoColors.Track)
                        Text(status.percent.toString() + "% · " + status.message, color = Dim, fontSize = 12.sp)
                    }
                    status.completed -> {
                        Text("✓  Exportação concluída", color = EternoColors.Success, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold)
                        if (status.message.isNotBlank()) Text(status.message, color = Dim, fontSize = 12.sp)
                        lastExportUri?.let { uri ->
                            TextButton(onClick = { onOpenExport(uri) }) { Text("Abrir vídeo", color = Brand) }
                        }
                    }
                    status.message.isNotBlank() -> Text(status.message, color = EternoColors.Caution, fontSize = 13.sp)
                    else -> Text("Nenhuma exportação em andamento. Exporte pelo botão Exportar dentro do editor.",
                        color = Dim, fontSize = 13.sp)
                }
            }
        }
        if (exported.isNotEmpty()) {
            SectionTitle("Projetos exportados")
            exported.sortedByDescending { it.exportedAt }.forEach { p ->
                ProjectRow(p, ProjectStatus.EXPORTED) { onOpenProject(p.id) }
            }
        }
        Text("A fila com pausar e retomar chega com a Exportação 2.0.", color = Dim, fontSize = 11.sp)
        SectionTitle("Backup dos projetos")
        Surface(shape = RoundedCornerShape(EternoRadius.Medium), color = CardC, border = BorderStroke(1.dp, Edge)) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Text("Arquivo JSON com as configurações dos projetos. As músicas não são copiadas.",
                    color = Dim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = onBackup, enabled = hasProjects) { Text("Fazer backup") }
                    TextButton(onClick = onRestore) { Text("Restaurar") }
                }
            }
        }
    }
}
