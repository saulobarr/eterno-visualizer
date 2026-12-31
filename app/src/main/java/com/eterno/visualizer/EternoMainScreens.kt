package com.eterno.visualizer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.components.EmptyArt
import com.eterno.visualizer.ui.components.EternoAliveLogic
import com.eterno.visualizer.ui.components.EternoBrush
import com.eterno.visualizer.ui.components.EternoChip
import com.eterno.visualizer.ui.components.EternoEmptyState
import com.eterno.visualizer.ui.components.GhostButton
import com.eterno.visualizer.ui.components.GlowCard
import com.eterno.visualizer.ui.components.LiveBars
import com.eterno.visualizer.ui.components.SignatureBadge
import com.eterno.visualizer.ui.components.SignatureButton
import com.eterno.visualizer.ui.components.SignatureProgress
import com.eterno.visualizer.ui.components.SignatureText
import com.eterno.visualizer.ui.components.enterStagger
import com.eterno.visualizer.ui.components.pressable
import com.eterno.visualizer.ui.components.rememberBreath
import com.eterno.visualizer.ui.components.rememberLoop
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoIcons
import com.eterno.visualizer.ui.theme.EternoMotion
import com.eterno.visualizer.ui.theme.EternoRadius
import com.eterno.visualizer.ui.theme.rememberEternoHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
        StudioScene.FELINE_REBORN -> StudioPreset.FELINE_REBORN
        StudioScene.CYBER_REACTOR -> StudioPreset.CYBER_REACTOR
        // Legacy generative worlds (templates removed in 1.1.0) keep a neutral thumbnail.
        StudioScene.GENERATIVE_WORLD -> StudioPreset.CYBER_REACTOR
        StudioScene.COVER_STAGE -> StudioPreset.COVER_SPOTLIGHT
        StudioScene.PAREDAO -> StudioPreset.PAREDAO
        StudioScene.TURBO_DASH -> StudioPreset.TURBO_REDLINE
        StudioScene.LASER_CAGE -> StudioPreset.LASER_CAGE
        StudioScene.SPECTRUM_RING -> StudioPreset.SPECTRUM_RING
        StudioScene.KALEIDO_PLAYER -> StudioPreset.KALEIDO_PLAYER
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
    val featured: List<StudioPreset> get() = if (AveeSyncTest.enabled)
        listOf(StudioPreset.SHORT_BARRAS_BAILE) else listOf(StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO,
        StudioPreset.TURBO_REDLINE, StudioPreset.SHORT_TURBO_REDLINE,
        StudioPreset.LASER_CAGE, StudioPreset.SHORT_LASER_CAGE,
        StudioPreset.SHORT_BLACK_PLAYER, StudioPreset.COVER_BLACK_PLAYER,
        StudioPreset.SHORT_BRUTAL_OLED, StudioPreset.COVER_BRUTAL_OLED,
        StudioPreset.SHORT_COROA_NEON, StudioPreset.SHORT_CAPA_ORBITA,
        StudioPreset.SHORT_BARRAS_BAILE,
        StudioPreset.KALEIDO_PLAYER, StudioPreset.SHORT_KALEIDO_PLAYER,
        StudioPreset.SAULO_SONGS,
        StudioPreset.COVER_SPOTLIGHT, StudioPreset.COVER_NEON_SIDE, StudioPreset.COVER_HORIZON,
        StudioPreset.COVER_VITRINE, StudioPreset.SHORT_POSTER, StudioPreset.SHORT_HORIZON,
        StudioPreset.SHORT_PREVIEW, StudioPreset.SHORT_GLASS, StudioPreset.SHORT_CAPSULE,
        StudioPreset.CYBER_REACTOR, StudioPreset.FELINE_REBORN, StudioPreset.PHONK_PULSE)
    /** Name shown on a project card: Lyrics projects are not a spectrum template. */
    fun sceneLabel(scene: StudioScene): String =
        when (scene) {
            StudioScene.LYRICS -> "Lyrics"
            StudioScene.GENERATIVE_WORLD -> "Mundos Generativos (legado)"
            StudioScene.COVER_STAGE -> "Capa · YouTube"
            StudioScene.PAREDAO -> "Paredão de Som"
            StudioScene.KALEIDO_PLAYER -> "Player Caleidoscópio"
            StudioScene.TURBO_DASH -> "Painel Turbo"
            StudioScene.LASER_CAGE -> "Gaiola de Lasers"
            else -> presetFor(scene).label
        }

    /** Início: a short greeting by the hour of the day (0–23). */
    fun greeting(hour: Int): String = when (hour) {
        in 5..11 -> "Bom dia"
        in 12..17 -> "Boa tarde"
        else -> "Boa noite"
    }

    val gallery: List<StudioPreset> get() = if (AveeSyncTest.enabled)
        listOf(StudioPreset.SHORT_BARRAS_BAILE) else listOf(StudioPreset.COVER_SPOTLIGHT, StudioPreset.COVER_VITRINE,
        StudioPreset.COVER_NEON_SIDE, StudioPreset.COVER_HORIZON, StudioPreset.COVER_LIQUID,
        StudioPreset.COVER_MIX, StudioPreset.COVER_HYPER, StudioPreset.COVER_BLACK_PLAYER,
        StudioPreset.COVER_BRUTAL_OLED,
        StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO,
        StudioPreset.TURBO_REDLINE, StudioPreset.SHORT_TURBO_REDLINE,
        StudioPreset.LASER_CAGE, StudioPreset.SHORT_LASER_CAGE,
        StudioPreset.SHORT_BLACK_PLAYER, StudioPreset.SHORT_BRUTAL_OLED,
        StudioPreset.SHORT_COROA_NEON, StudioPreset.SHORT_CAPA_ORBITA,
        StudioPreset.SHORT_BARRAS_BAILE,
        StudioPreset.KALEIDO_PLAYER, StudioPreset.SHORT_KALEIDO_PLAYER,
        StudioPreset.SHORT_PREVIEW, StudioPreset.SHORT_GLASS, StudioPreset.SHORT_CAPSULE,
        StudioPreset.SHORT_POSTER, StudioPreset.SHORT_AURORA, StudioPreset.SHORT_HORIZON,
        StudioPreset.SHORT_LASERS, StudioPreset.SHORT_TUNNEL,
        StudioPreset.SAULO_SONGS, StudioPreset.SPECTRUM_RING,
        StudioPreset.SHORT_SPECTRUM_RING, StudioPreset.CYBER_REACTOR,
        StudioPreset.FELINE_REBORN, StudioPreset.PHONK_PULSE, StudioPreset.FELINE,
        StudioPreset.AURA, StudioPreset.AVEE_REFERENCE)

    /**
     * Criar gallery (1.17.0 categories; block 68 adds Destaques, Assinatura,
     * Lyrics and search). LONG/SHORTS/SPECTRUM partition the gallery;
     * FEATURED and SIGNATURE are curated views over the same templates and
     * LYRICS opens the lyrics studio (it has no spectrum preset).
     */
    enum class CreateCategory(val label: String, val title: String, val subtitle: String) {
        FEATURED("Destaques", "Destaques", "Os templates mais usados, para começar rápido"),
        LONG("YouTube", "Vídeos longos · YouTube", "16:9 com a capa, o nome da música e a tela final"),
        SHORTS("Shorts", "Shorts · Reels · TikTok", "9:16 com o player, a capa e a música correndo"),
        SIGNATURE("Assinatura", "Assinatura do canal", "Paredão, Painel Turbo, Gaiola de Lasers, Player Preto e Saulo Songs"),
        SPECTRUM("Spectrum", "Spectrum", "Visualizadores que reagem ao som, do zero ou por template"),
        LYRICS("Lyrics", "Lyrics", "Letra animada: estilos, efeitos, sincronia e ritmo")
    }

    /** The channel's signature templates, YouTube, Shorts and Spectrum. */
    val signature: List<StudioPreset> get() = if (AveeSyncTest.enabled)
        listOf(StudioPreset.SHORT_BARRAS_BAILE) else listOf(StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO,
        StudioPreset.TURBO_REDLINE, StudioPreset.SHORT_TURBO_REDLINE,
        StudioPreset.LASER_CAGE, StudioPreset.SHORT_LASER_CAGE,
        StudioPreset.COVER_BLACK_PLAYER, StudioPreset.SHORT_BLACK_PLAYER,
        StudioPreset.COVER_BRUTAL_OLED, StudioPreset.SHORT_BRUTAL_OLED,
        StudioPreset.SHORT_COROA_NEON, StudioPreset.SHORT_CAPA_ORBITA,
        StudioPreset.SHORT_BARRAS_BAILE,
        StudioPreset.KALEIDO_PLAYER, StudioPreset.SHORT_KALEIDO_PLAYER,
        StudioPreset.SAULO_SONGS)

    /** Primary category: every gallery template is in exactly one of these. */
    fun categoryOf(preset: StudioPreset): CreateCategory = when {
        preset.isShort -> CreateCategory.SHORTS
        preset.isCoverLong -> CreateCategory.LONG
        else -> CreateCategory.SPECTRUM
    }

    /** The gallery's templates of one category, in gallery order. */
    fun templates(category: CreateCategory): List<StudioPreset> = when (category) {
        CreateCategory.FEATURED -> featured.filter { it in gallery }
        CreateCategory.SIGNATURE -> signature.filter { it in gallery }
        CreateCategory.LYRICS -> emptyList()
        else -> gallery.filter { categoryOf(it) == category }
    }

    /** Lowercase, no accents, punctuation as spaces: "Paredão" -> "paredao". */
    fun normalizeSearch(text: String): String =
        java.text.Normalizer.normalize(text.lowercase(Locale.ROOT),
            java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9:]+"), " ")
            .trim()

    /** Words a template answers to, beyond its name and subtitle. */
    fun searchTerms(preset: StudioPreset): String {
        val extra = when (preset) {
            StudioPreset.PAREDAO, StudioPreset.SHORT_PAREDAO ->
                "assinatura baile caixa de som ss coroa grave"
            StudioPreset.TURBO_REDLINE, StudioPreset.SHORT_TURBO_REDLINE ->
                "assinatura carro turbo redline rpm conta giros drift phonk hardtekk"
            StudioPreset.LASER_CAGE, StudioPreset.SHORT_LASER_CAGE ->
                "assinatura baile mandelao rave palco telao led p3 laser cold sparks"
            StudioPreset.COVER_BLACK_PLAYER, StudioPreset.SHORT_BLACK_PLAYER ->
                "assinatura preto vermelho player"
            StudioPreset.COVER_BRUTAL_OLED, StudioPreset.SHORT_BRUTAL_OLED ->
                "assinatura oled brutalista ambar hardware osciloscopio"
            // No "player"/"preto" here: "player preto" must stay the black pair only.
            StudioPreset.SHORT_COROA_NEON ->
                "assinatura coroa neon rosa roxo moldura ss"
            StudioPreset.SHORT_CAPA_ORBITA ->
                "assinatura capa orbita espectro circular anel"
            StudioPreset.SHORT_BARRAS_BAILE ->
                "assinatura barras baile neon bordas funk hardtekk"
            StudioPreset.SAULO_SONGS ->
                "assinatura saulo songs barras brancas vermelha phonk aveeplayer circular anel solido preenchimento duas logos transicao tremida"
            StudioPreset.SPECTRUM_RING, StudioPreset.SHORT_SPECTRUM_RING ->
                "spectrum circular aveeplayer barras espelhadas capa redonda anel solido preenchimento personalizar duas logos transicao tremida shake"
            // No "preto" here: "player preto" must stay the black pair only.
            StudioPreset.KALEIDO_PLAYER, StudioPreset.SHORT_KALEIDO_PLAYER ->
                "assinatura caleidoscopio vidro glass now playing player espelhado capa tremida rgb split onda botoes volume personalizar"
            StudioPreset.FELINE, StudioPreset.FELINE_REBORN ->
                "gato orelhas avee"
            StudioPreset.PHONK_PULSE -> "phonk grave"
            StudioPreset.AURA -> "assinatura nucleo"
            else -> ""
        }
        val format = when {
            // No generic "player" here: it made "player preto" also match
            // the black-background Prévia instead of only Player Preto.
            preset.isShort -> "shorts tiktok reels vertical 9:16"
            preset.isCoverLong -> "youtube horizontal 16:9 capa video longo"
            else -> "spectrum espectro visualizador"
        }
        val views = (if (preset in featured) "destaque " else "") +
            (if (preset in signature) "assinatura " else "")
        return normalizeSearch(preset.label + " " + preset.subtitle + " " +
            extra + " " + format + " " + views)
    }

    /**
     * Search across the whole gallery (every category), accent-insensitive.
     * Every word typed must match, so "player preto" narrows instead of
     * widening. Blank query returns nothing: the category view owns that.
     */
    fun searchTemplates(query: String): List<StudioPreset> {
        val words = normalizeSearch(query).split(" ").filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return gallery.filter { preset ->
            val terms = searchTerms(preset)
            words.all { it in terms }
        }
    }
}

private val Bg = EternoColors.Background
private val Panel = EternoColors.Surface
private val CardC = EternoColors.Card
private val Edge = EternoColors.Border
private val Brand = EternoColors.Accent
private val TextC = EternoColors.Text
private val Dim = EternoColors.Muted

@Composable
internal fun EternoMainShell(tab: MainTab, onTab: (MainTab) -> Unit, exporting: Boolean,
                             content: @Composable () -> Unit) {
    // Back from another area returns to Início before leaving the app.
    BackHandler(enabled = tab != MainTab.HOME) { onTab(MainTab.HOME) }
    val haptics = rememberEternoHaptics()
    Column(Modifier.fillMaxSize().background(Bg)) {
        // Each area fades in when chosen (item 548), instead of a hard cut.
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Crossfade(targetState = tab, animationSpec = tween(EternoMotion.MediumMs, easing = EternoMotion.Standard),
                label = "area") { shown -> if (shown == tab) content() else Box(Modifier.fillMaxSize()) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(EternoBrush.Hairline))
        Row(Modifier.fillMaxWidth().background(Panel).navigationBarsPadding().height(72.dp)) {
            MainTab.values().forEach { t ->
                NavItem(t, on = t == tab, badge = t == MainTab.EXPORTS && exporting, modifier = Modifier.weight(1f)) {
                    if (t != tab) haptics.tick()
                    onTab(t)
                }
            }
        }
    }
}

/** Bottom bar item: the pill grows under the chosen icon, the icon pops with a spring. */
@Composable
private fun NavItem(t: MainTab, on: Boolean, badge: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val pillWidth by animateDpAsState(if (on) 58.dp else 30.dp,
        spring(dampingRatio = .6f, stiffness = 500f), label = "pill")
    val pillAlpha by animateFloatAsState(if (on) 1f else 0f, tween(EternoMotion.MediumMs), label = "pillA")
    val iconScale by animateFloatAsState(if (on) 1.1f else 1f, spring(dampingRatio = .45f, stiffness = 600f), label = "icon")
    val tint by animateColorAsState(if (on) EternoColors.AccentSoft else Dim, tween(EternoMotion.MediumMs), label = "tint")
    val breath by rememberBreath(1600)
    Column(modifier.height(72.dp).clickable(onClick = onClick)
        .semantics { contentDescription = t.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Box(Modifier.width(58.dp).height(30.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.width(pillWidth).height(30.dp).graphicsLayer { alpha = pillAlpha }
                .clip(RoundedCornerShape(15.dp)).background(EternoColors.Selected)
                .border(1.dp, EternoBrush.Edge, RoundedCornerShape(15.dp)))
            Icon(t.icon, contentDescription = null, tint = tint,
                modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
            if (badge)
                Box(Modifier.align(Alignment.TopEnd).padding(top = 3.dp, end = 13.dp)
                    .size(7.dp).graphicsLayer { val k = .8f + .4f * breath; scaleX = k; scaleY = k }
                    .clip(CircleShape).background(EternoColors.Live))
        }
        Spacer(Modifier.height(4.dp))
        Text(t.label, color = tint, fontSize = 11.sp,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun SectionTitle(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // Design 1: sentence case, no tracked-out caps label.
        Text(text, color = TextC, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (action != null && onAction != null)
            TextButton(onClick = onAction) { Text(action, color = Brand, fontSize = 13.sp) }
    }
}

/** Screen title with an optional one-line subtitle, shared by Criar/Projetos/Exportações. */
@Composable
private fun ScreenHeader(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = TextC, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em,
            fontFamily = com.eterno.visualizer.ui.theme.EternoFonts.Display)
        if (subtitle != null) Text(subtitle, color = Dim, fontSize = 13.sp)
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
            SignatureText("Aa", 22.sp)
        }
    } else {
        StudioTemplateThumbnail(MainScreensLogic.presetFor(p.scene), modifier)
    }
}

/** Início/Criar: one card per studio (Spectrum or Lyrics). The primary one wears the gradient. */
@Composable
private fun CreateKindCard(title: String, subtitle: String, icon: ImageVector,
                           primary: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(EternoRadius.Large)
    Box(modifier.pressable(onClick, shape = shape, role = Role.Button)
        .then(if (primary) Modifier.background(EternoBrush.Signature, shape)
            else Modifier.background(CardC, shape).border(1.dp, EternoBrush.Edge, shape))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (primary) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(EternoColors.OnAccent.copy(alpha = .14f)),
                    contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = EternoColors.OnAccent, modifier = Modifier.size(22.dp))
                }
            } else SignatureBadge(icon, 40.dp)
            Text(title, color = if (primary) EternoColors.OnAccent else TextC, fontSize = 17.sp,
                fontWeight = FontWeight.Bold)
            Text(subtitle, color = if (primary) EternoColors.OnAccent.copy(alpha = .78f) else Dim,
                fontSize = 12.sp, maxLines = 2, lineHeight = 16.sp)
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
    val hour = remember { java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(horizontal = 24.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier, verticalAlignment = Alignment.CenterVertically) {
            Icon(EternoIcons.Infinity, contentDescription = null, tint = Brand, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("ETERNO", color = TextC, fontSize = 17.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp,
                    fontFamily = com.eterno.visualizer.ui.theme.EternoFonts.Display)
                Text("STUDIO", color = Dim, fontSize = 10.sp, letterSpacing = 4.sp)
            }
            Text(MainScreensLogic.greeting(hour), color = Dim, fontSize = 12.sp)
        }
        Column(Modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Design 1: the headline is set in the display face itself, no accented word.
            Text("O som ganha forma.", color = TextC, fontSize = 40.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-0.03).em, fontFamily = com.eterno.visualizer.ui.theme.EternoFonts.Display)
            Text("Crie visuais que se movem com a sua música.", color = Dim, fontSize = 15.sp)
        }
        HomeHero(Modifier.fillMaxWidth().height(250.dp))
        // Two separate studios: the spectrum visualizer and the animated lyrics.
        Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CreateKindCard("Spectrum", "Visual que reage à música", EternoIcons.Waveform, true, onNew,
                Modifier.weight(1f).fillMaxHeight())
            CreateKindCard("Lyrics", "Letra animada no tempo", EternoIcons.Content, false, onNewLyrics,
                Modifier.weight(1f).fillMaxHeight())
        }
        GhostButton("Minhas músicas", { onGo(MainTab.MUSIC) }, Modifier.fillMaxWidth(),
            icon = EternoIcons.Music)
        if (last != null) {
            Column(Modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle("Continuar criando",
                    action = if (projects.size > 1) "Ver todos (" + projects.size + ")" else null,
                    onAction = { onGo(MainTab.LIBRARY) })
                val shape = RoundedCornerShape(EternoRadius.Large)
                GlowCard(Modifier.fillMaxWidth().pressable({ onOpen(last.id) }, shape = shape, role = Role.Button),
                    glowing = true, shape = shape, color = Panel) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProjectThumb(last, Modifier.width(64.dp).height(64.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(last.name, color = TextC, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((last.audioName ?: "Sem música") + " · " + whenText(last.updatedAt),
                                color = if (last.audioName == null) EternoColors.Caution else Dim, fontSize = 12.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            StatusLabel(MainScreensLogic.status(last, exportingId))
                        }
                        Box(Modifier.size(44.dp).clip(CircleShape).background(EternoBrush.Signature)
                            .semantics { contentDescription = "Abrir projeto" }, contentAlignment = Alignment.Center) {
                            Icon(EternoIcons.Play, contentDescription = null, tint = EternoColors.OnAccent,
                                modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (hasSession) {
            TextButton(onClick = onResumeSession) {
                LiveBars(active = true)
                Spacer(Modifier.width(8.dp))
                Text("Retomar sessão de áudio", color = TextC, fontSize = 13.sp)
            }
        }
        // Block 68: new-version notice (silent when offline or up to date).
        UpdateNoticeCard()
        // Block 66: footer identity — which Eterno Studio is open.
        AppIdentityFooter(rememberAppIdentity())
    }
}

/**
 * Brand hero: a ring of bars around a dark disc with the ∞, now with a heartbeat —
 * a kick-like pulse at 96 BPM swells the bars and the halo, and a few sparks orbit.
 * Static when the system turns animations off.
 */
@Composable
private fun HomeHero(modifier: Modifier) {
    val t by rememberLoop(9000, "heroPhase")
    val beat by rememberLoop(625, "heroBeat")
    val brand = Brand; val soft = EternoColors.AccentSoft; val cyan = EternoColors.Live; val disc = Bg
    androidx.compose.foundation.Canvas(modifier.semantics { contentDescription = "Arte do Eterno Studio" }) {
        val phase = t * (2 * Math.PI).toFloat()
        val kick = EternoAliveLogic.beatPulse(beat)
        val c = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * .30f * (1f + .025f * kick)
        // Halo that breathes with the kick.
        drawCircle(Brush.radialGradient(listOf(brand.copy(alpha = .10f + .12f * kick), Color.Transparent), c, r * 2.0f), r * 2.0f, c)
        val bars = 120
        val gap = 4.dp.toPx()
        for (i in 0 until bars) {
            val a = (2 * Math.PI * i / bars).toFloat()
            val wave = .5f + .5f * kotlin.math.sin(a * 3f + phase) * kotlin.math.cos(a * 5f - phase * .7f)
            val len = r * (.08f + .42f * wave * wave) * (1f + .45f * kick)
            val dx = kotlin.math.sin(a); val dy = -kotlin.math.cos(a)
            val mix = (.5f + .5f * kotlin.math.sin(a + phase * .5f))
            // Design 1: bars in warm neutrals (the colour lives in the video, not the chrome).
            val color = androidx.compose.ui.graphics.lerp(EternoColors.Border, soft, mix * mix * .55f).copy(alpha = .45f + .55f * wave)
            drawLine(color, androidx.compose.ui.geometry.Offset(c.x + dx * (r + gap), c.y + dy * (r + gap)),
                androidx.compose.ui.geometry.Offset(c.x + dx * (r + gap + len), c.y + dy * (r + gap + len)),
                strokeWidth = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
        // Sparks on slow orbits, brighter on the kick.
        for (i in 0 until 14) {
            val speed = .6f + (i % 5) * .22f
            val a = phase * speed * (if (i % 2 == 0) 1f else -1f) + i * 2.4f
            val rr = r * (1.72f + .16f * kotlin.math.sin(i * 1.3f + phase))
            val sc = if (i % 3 == 0) cyan else soft
            drawCircle(sc.copy(alpha = .35f + .5f * kick * ((i % 4) / 3f)), (1.4f + (i % 3) * .7f).dp.toPx(),
                androidx.compose.ui.geometry.Offset(c.x + kotlin.math.cos(a) * rr, c.y + kotlin.math.sin(a) * rr))
        }
        drawCircle(brand.copy(alpha = .08f + .14f * kick), r * 1.02f, c)
        drawCircle(disc, r, c)
        drawCircle(EternoColors.Border.copy(alpha = .9f), r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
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
        drawPath(path, EternoBrush.Signature, style = androidx.compose.ui.graphics.drawscope.Stroke(2.4.dp.toPx(),
            cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

@Composable
private fun ProjectRow(p: StudioProject, status: ProjectStatus, index: Int, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(EternoRadius.Medium)
    GlowCard(Modifier.fillMaxWidth().enterStagger(index).pressable(onOpen, shape = shape, role = Role.Button),
        shape = shape) {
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
            Icon(EternoIcons.Chevron, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
        }
    }
}

/** Template card for the Criar gallery: thumbnail, name, springy press. */
@Composable
private fun TemplateCard(preset: StudioPreset, index: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(EternoRadius.Medium)
    GlowCard(Modifier.enterStagger(index).pressable(onClick, shape = shape, role = Role.Button), shape = shape) {
        Column {
            Box {
                StudioTemplateThumbnail(preset, Modifier.fillMaxWidth().height(120.dp))
                Box(Modifier.fillMaxWidth().height(120.dp).background(Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Transparent, CardC.copy(alpha = .85f)))))
            }
            Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp, top = 2.dp)) {
                Text(preset.label, color = TextC, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(preset.subtitle, color = Dim, fontSize = 11.sp, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, lineHeight = 15.sp)
            }
        }
    }
}

// ---------------------------------------------------------------- Criar

/** Block 68: gallery state in one holder (VerifyError lesson). */
internal class CreateGalleryHolder(
    val query: String,
    val category: MainScreensLogic.CreateCategory,
    val onQuery: (String) -> Unit,
    val onCategory: (MainScreensLogic.CreateCategory) -> Unit,
    val onNew: () -> Unit,
    val onImport: () -> Unit,
    val onNewLyrics: () -> Unit
) {
    val searching: Boolean get() = query.isNotBlank()
    val shown: List<StudioPreset> get() =
        if (searching) MainScreensLogic.searchTemplates(query)
        else MainScreensLogic.templates(category)
}

/** Gallery header: search, category chips and the section intro. */
@Composable
private fun CreateGalleryHeader(holder: CreateGalleryHolder) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Criar", "Escolha por onde começar")
        OutlinedTextField(value = holder.query, onValueChange = { holder.onQuery(it.take(40)) },
            leadingIcon = { Icon(EternoIcons.Search, contentDescription = null, tint = Dim) },
            placeholder = { Text("Buscar template: paredão, player preto, capa…") },
            singleLine = true, shape = RoundedCornerShape(EternoRadius.Medium),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand,
                unfocusedBorderColor = Edge, focusedContainerColor = Panel,
                unfocusedContainerColor = Panel),
            modifier = Modifier.fillMaxWidth())
        if (holder.searching) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle("Resultados da busca")
                Text(if (holder.shown.isEmpty())
                    "Nenhum template com esse nome. Tente \"paredão\", \"preto\" ou \"capa\"."
                    else holder.shown.size.toString() +
                        if (holder.shown.size == 1) " template encontrado"
                        else " templates encontrados",
                    color = Dim, fontSize = 13.sp)
            }
        } else {
            Row(Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                MainScreensLogic.CreateCategory.values().forEach { c ->
                    val count = MainScreensLogic.templates(c).size
                    EternoChip(if (count > 0) c.label + " · " + count else c.label,
                        c == holder.category, { holder.onCategory(c) })
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle(holder.category.title)
                Text(holder.category.subtitle, color = Dim, fontSize = 13.sp)
            }
            when (holder.category) {
                MainScreensLogic.CreateCategory.LYRICS ->
                    CreateKindCard("Lyrics",
                        "Letra animada: estilos, efeitos, sincronia e ritmo",
                        EternoIcons.Content, false, holder.onNewLyrics, Modifier.fillMaxWidth())
                MainScreensLogic.CreateCategory.SPECTRUM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SignatureButton("Spectrum em branco", holder.onNew,
                            Modifier.fillMaxWidth(), icon = EternoIcons.Waveform)
                        GhostButton("Começar por uma música", holder.onImport,
                            Modifier.fillMaxWidth(), icon = EternoIcons.Music)
                    }
                    Text("Ou escolha um template", color = Dim, fontSize = 13.sp)
                }
                else -> {}
            }
        }
    }
}

@Composable
internal fun CreateTab(onNew: () -> Unit, onImport: () -> Unit, onTemplate: (StudioPreset) -> Unit,
                       onNewLyrics: () -> Unit = {}) {
    // Categories + search (block 68); both choices survive rotation.
    var categoryName by rememberSaveable {
        mutableStateOf(MainScreensLogic.CreateCategory.FEATURED.name) }
    var query by rememberSaveable { mutableStateOf("") }
    val category = MainScreensLogic.CreateCategory.values()
        .firstOrNull { it.name == categoryName }
        ?: MainScreensLogic.CreateCategory.FEATURED
    val holder = CreateGalleryHolder(query, category,
        onQuery = { query = it }, onCategory = { categoryName = it.name },
        onNew = onNew, onImport = onImport, onNewLyrics = onNewLyrics)
    LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(2) }) { CreateGalleryHeader(holder) }
        itemsIndexed(holder.shown, key = { _, p -> p.name }) { i, preset ->
            TemplateCard(preset, 4 + i) { onTemplate(preset) }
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
                ScreenHeader("Projetos", StudioPreviewPresentation.savedProjectCount(projects.size))
                if (projects.isNotEmpty()) {
                    OutlinedTextField(value = query, onValueChange = { query = it.take(48) },
                        leadingIcon = { Icon(EternoIcons.Search, contentDescription = null, tint = Dim) },
                        placeholder = { Text("Buscar projeto ou música") }, singleLine = true,
                        shape = RoundedCornerShape(EternoRadius.Medium),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand, unfocusedBorderColor = Edge,
                            focusedContainerColor = Panel, unfocusedContainerColor = Panel),
                        modifier = Modifier.fillMaxWidth())
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        MainScreensLogic.Filter.values().forEach { f ->
                            EternoChip(f.label, f == filter, { filter = f })
                        }
                        Box(Modifier.width(1.dp).height(20.dp).background(Edge))
                        MainScreensLogic.Sort.values().forEach { s ->
                            EternoChip("↕ " + s.label, s == sort, { sort = s })
                        }
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(2) }) {
                if (projects.isEmpty())
                    EternoEmptyState(EmptyArt.PROJECTS, "Sua biblioteca começa aqui",
                        "Cada visualizer ou letra que você criar fica salvo aqui, com a prévia do último quadro.",
                        action = "Criar o primeiro", onAction = onNew)
                else
                    EternoEmptyState(EmptyArt.SEARCH, "Nada encontrado",
                        "Nenhum projeto combina com “" + query.trim() + "” neste filtro. Tente outro nome ou filtro.")
            }
        }
        itemsIndexed(shown, key = { _, p -> p.id }) { i, p ->
            var menu by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(EternoRadius.Medium)
            GlowCard(Modifier.enterStagger(i).pressable({ onOpen(p.id) }, shape = shape, role = Role.Button),
                glowing = p.id == exportingId, shape = shape) {
                Column {
                    Box {
                        ProjectThumb(p, Modifier.fillMaxWidth().height(104.dp))
                        Box(Modifier.align(Alignment.TopEnd)) {
                            Box(Modifier.padding(6.dp).size(36.dp).clip(CircleShape).background(EternoColors.Scrim)
                                .clickable { menu = true }.semantics { contentDescription = "Mais ações" },
                                contentAlignment = Alignment.Center) {
                                Icon(EternoIcons.More, contentDescription = null, tint = TextC, modifier = Modifier.size(18.dp))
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
                        Text(MainScreensLogic.sceneLabel(p.scene) + " · " + whenText(p.updatedAt),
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

// ---------------------------------------------------------------- Exportações

/** Backup actions for the Exports tab, grouped to keep the signature small. */
internal class BackupActions(
    val onCompleteBackup: () -> Unit,
    val onSettingsBackup: () -> Unit,
    val onRestore: () -> Unit,
    val hasProjects: Boolean,
    /** Block 66: check of the last restore, shown in the migration guide. */
    val lastRestore: BackupReport? = null
)

@Composable
internal fun ExportsTab(
    status: EternoExportStatus, lastExportUri: Uri?, exportingName: String?,
    exported: List<StudioProject>, onOpenExport: (Uri) -> Unit, onOpenProject: (String) -> Unit,
    backup: BackupActions,
) {
    val idle = !status.running && !status.completed && status.message.isBlank()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        ScreenHeader("Exportações", "Vídeos MP4 prontos para postar")
        // Block 66: which app is open (name, variant, version), always visible.
        AppIdentityFooter(rememberAppIdentity())
        // Block 68: new-version notice with the direct download link.
        UpdateNoticeCard()
        if (idle && exported.isEmpty()) {
            EternoEmptyState(EmptyArt.EXPORTS, "Seus vídeos aparecem aqui",
                "Abra um projeto e toque em Exportar. O progresso, o vídeo pronto e o histórico ficam nesta tela.")
        } else {
            GlowCard(glowing = status.running || status.completed,
                color = if (status.completed) EternoColors.SuccessSurface else Panel) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        status.running -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                LiveBars(active = true, color = EternoColors.Warning)
                                Spacer(Modifier.width(10.dp))
                                Text("◔  Exportando" + (exportingName?.let { " · $it" } ?: ""), color = EternoColors.Warning,
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                SignatureText(status.percent.toString() + "%", 18.sp)
                            }
                            SignatureProgress(status.percent / 100f)
                            if (status.message.isNotBlank()) Text(status.message, color = Dim, fontSize = 12.sp)
                        }
                        status.completed -> {
                            Text("✓  Exportação concluída", color = EternoColors.Success, fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold)
                            if (status.message.isNotBlank()) Text(status.message, color = Dim, fontSize = 12.sp)
                            lastExportUri?.let { uri ->
                                SignatureButton("Abrir vídeo", { onOpenExport(uri) }, Modifier.fillMaxWidth(),
                                    icon = EternoIcons.Play, height = 50.dp)
                            }
                        }
                        status.message.isNotBlank() -> Text(status.message, color = EternoColors.Caution, fontSize = 13.sp)
                        else -> Text("Nenhuma exportação em andamento. Exporte pelo botão Exportar dentro do editor.",
                            color = Dim, fontSize = 13.sp)
                    }
                }
            }
        }
        if (exported.isNotEmpty()) {
            SectionTitle("Projetos exportados")
            exported.sortedByDescending { it.exportedAt }.forEachIndexed { i, p ->
                ProjectRow(p, ProjectStatus.EXPORTED, i) { onOpenProject(p.id) }
            }
        }
        Text("A fila com pausar e retomar chega com a Exportação 2.0.", color = Dim, fontSize = 11.sp)
        SectionTitle("Backup dos projetos")
        GlowCard(shape = RoundedCornerShape(EternoRadius.Medium)) {
            Column(Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Backup completo: um arquivo só com os projetos, as músicas " +
                    "e as imagens (capa, logo, fundo). Use para levar os projetos " +
                    "para outro Eterno Studio ou outro celular sem perder nada.",
                    color = Dim, fontSize = 12.sp)
                Text("Só configurações: arquivo JSON leve, sem músicas nem imagens.",
                    color = Dim, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = backup.onCompleteBackup,
                        enabled = backup.hasProjects) { Text("Backup completo") }
                    TextButton(onClick = backup.onSettingsBackup,
                        enabled = backup.hasProjects) { Text("Só configurações") }
                    TextButton(onClick = backup.onRestore) { Text("Restaurar") }
                }
            }
        }
        // Block 66: guided migration from the retired stable/Alpha apps,
        // with the visible check of what arrived after restoring.
        SectionTitle(MigrationLogic.TITLE)
        MigrationGuideCard(MigrationHolder(backup.lastRestore, backup.onRestore))
    }
}
