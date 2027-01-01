package com.eterno.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.eterno.visualizer.ui.theme.EternoColors
import com.eterno.visualizer.ui.theme.EternoSpacing
import androidx.activity.compose.BackHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.content.SharedPreferences
import android.net.Uri
import kotlinx.coroutines.CoroutineScope

/**
 * Block 62 (1.62.0-editor-fix): the editor tabs live in their own file/class.
 *
 * Root cause of the studio-entry crash: VisualizerEditor was one ~1,400-line
 * @Composable with 24 parameters (two of them Long) plus the Compose compiler's
 * Composer and four $changed masks. On the founder's Redmi the Android runtime
 * verifier rejected the whole VisualizerEditorKt class while loading it
 * (VerifyError: register v2 has type Long (High Half) but expected Integer),
 * so both studios - visualizer and lyrics, the same screen - closed instantly.
 * It was never the GPU or a shader.
 *
 * Each tab is now a small composable in this file and receives everything it
 * needs through [EditorTabContext], so no single method is giant and no
 * signature carries wide (Long) parameters next to dozens of others. The UI
 * and behaviour are unchanged; only the code was divided.
 */
internal class EditorTabContext(
    val settings: VisualizerSettings,
    val onSettingsChange: (VisualizerSettings) -> Unit,
    val selectedTabState: MutableIntState,
    val advancedModeState: MutableState<Boolean>,
    val beatSync: BeatSyncBridge,
    val beatSyncStatus: BeatSyncStatus,
    val onReanalyzeKicks: () -> Unit = {},
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val onSeekTo: (Long) -> Unit,
    val onPlayPause: () -> Unit,
    val context: Context,
    val editorPreferences: SharedPreferences,
    val selectedBeatRouteState: MutableState<BeatSyncOutputRoute>,
    val detectedRoute: BeatSyncOutputRoute,
    val musicUri: Uri?,
    val musicName: String,
    val pendingFlashState: MutableState<Float>,
    val selectedLayerKeyState: MutableState<String>,
    val onPickElementImage: () -> Unit,
    val sceneGraphState: MutableState<AveeCompositionGraph?>,
    val sceneGraphLoadingState: MutableState<Boolean>,
    val sceneGraphErrorState: MutableState<String>,
    val sceneGraphSavingState: MutableState<Boolean>,
    val importMessageState: MutableState<String>,
    val editorScope: CoroutineScope,
    val onImportViz: () -> Unit,
    val history: SettingsHistory<VisualizerSettings>,
    val historyTickState: MutableIntState,
    val showStylesState: MutableState<Boolean>,
    val coverLyricsModeState: MutableState<Boolean>,
    val trialSettingsState: MutableState<VisualizerSettings?>,
    val trialLoopState: MutableState<LongRange?>,
    val safeZoneState: MutableState<SafeZones.Platform>,
    val previewPortrait: Boolean,
    val onPickLogo: () -> Unit,
    val onPickNameArt: () -> Unit,
    val onPickBackground: () -> Unit,
    val savedMessageState: MutableState<String>,
    val onSave: () -> Boolean
)

@Composable
internal fun EditorCreateTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    var selectedTab by ctx.selectedTabState
    var advancedMode by ctx.advancedModeState
    StudioTitle("Geometria", "Escolha como a música toma forma")
    StudioLabel("CENAS PROCEDURAIS · GPU")
    StudioScene.values().filter {
        it == StudioScene.CLASSIC || it == StudioScene.AURA ||
            it == StudioScene.FELINE || it == StudioScene.PHONK_PULSE ||
            it == StudioScene.FELINE_REBORN || it == StudioScene.CYBER_REACTOR ||
            it == StudioScene.COVER_STAGE || it == StudioScene.PAREDAO ||
            it == StudioScene.TURBO_DASH || it == StudioScene.LASER_CAGE ||
            it == StudioScene.SPECTRUM_RING ||
            it == StudioScene.KALEIDO_PLAYER ||
            it == StudioScene.REFERENCE || it == settings.scene
    }.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { scene ->
                ChoiceTile(
                    modifier = Modifier.weight(1f),
                    label = when(scene) {
                        StudioScene.CLASSIC -> "Original"
                        StudioScene.CHROME_PULSE -> "Chrome Pulse"
                        StudioScene.FLAME_REACTOR -> "Flame Reactor"
                        StudioScene.TIDAL_FLOW -> "Tidal Flow"
                        StudioScene.AURORA_DREAM -> "Aurora Dream"
                        StudioScene.PRISM_ORB -> "Prism Orb"
                        StudioScene.AURA -> "Aura ♾"
                        StudioScene.CRIMSON -> "Crimson legado"
                        StudioScene.REFERENCE -> "Avee · Reference"
                        StudioScene.FELINE -> "Feline"
                        StudioScene.FELINE_REBORN -> "Feline Reborn"
                        StudioScene.CYBER_REACTOR -> "Cyber Reactor"
                        StudioScene.GENERATIVE_WORLD -> "Mundos Generativos (legado)"
                        StudioScene.COVER_STAGE -> "Capa · YouTube"
                        StudioScene.PAREDAO -> "Paredão de Som"
                        StudioScene.TURBO_DASH -> "Painel Turbo"
                        StudioScene.LASER_CAGE -> "Gaiola de Lasers"
                        StudioScene.SPECTRUM_RING -> "Spectrum Circular"
                        StudioScene.KALEIDO_PLAYER -> "Player Caleidoscópio"
                        StudioScene.PHONK_PULSE -> "Phonk Pulse"
                        StudioScene.LYRICS -> "Lyrics"
                    },
                    subtitle = when(scene) {
                        StudioScene.CLASSIC -> "Espectro clássico"
                        StudioScene.CHROME_PULSE -> "Metal líquido"
                        StudioScene.FLAME_REACTOR -> "Fogo orgânico"
                        StudioScene.TIDAL_FLOW -> "Água luminosa"
                        StudioScene.AURORA_DREAM -> "Luzes boreais"
                        StudioScene.PRISM_ORB -> "Esfera prismática"
                        StudioScene.AURA -> "Signature · núcleo orgânico"
                        StudioScene.CRIMSON -> "Projeto legado 5.4.8"
                        StudioScene.REFERENCE -> "Seis anéis e curvas do .viz"
                        StudioScene.FELINE -> "Orelhas, chuva e fumaça"
                        StudioScene.FELINE_REBORN -> "Espectro radial, raios e grão"
                        StudioScene.CYBER_REACTOR -> "Anel duplo, núcleo 3D e raios"
                        StudioScene.GENERATIVE_WORLD -> "SDF 3D, lente e plasma 4 bandas"
                        StudioScene.COVER_STAGE -> "Capa nítida sobre ela mesma desfocada"
                        StudioScene.PAREDAO -> "Parede de caixas e SS coroado"
                        StudioScene.TURBO_DASH -> "Cluster RPM redline e display OLED"
                        StudioScene.LASER_CAGE -> "Palco truss, telão LED P3 e lasers"
                        StudioScene.SPECTRUM_RING -> "Barras espelhadas em volta do disco"
                        StudioScene.KALEIDO_PLAYER -> "Cartão de vidro sobre a capa espelhada"
                        StudioScene.PHONK_PULSE -> "Espectro líquido e impacto"
                        StudioScene.LYRICS -> "Letra animada"
                    },
                    selected = settings.scene == scene,
                    onClick = {
                        if (scene == StudioScene.CLASSIC) {
                            onSettingsChange(StudioPreset.NIGHTDRIVE.curatedFor(settings))
                        } else {
                            val preset = StudioPreset.values().firstOrNull {
                                it.apply().scene == scene
                            }
                            if (preset != null) onSettingsChange(preset.curatedFor(settings))
                        }
                    }
                )
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    Spacer(Modifier.height(10.dp))
    StudioSwitch("Auto-preset por música",
        "Ao carregar uma faixa num projeto, escolhe o template pela análise " +
            "(energia, graves, kicks e drops)",
        settings.autoPresetOnImport) {
        onSettingsChange(settings.copy(autoPresetOnImport = it))
    }
    if (settings.scene == StudioScene.CRIMSON || settings.scene == StudioScene.AURA ||
        settings.scene == StudioScene.REFERENCE || settings.scene == StudioScene.FELINE ||
        settings.scene == StudioScene.PHONK_PULSE ||
        settings.scene == StudioScene.FELINE_REBORN ||
        settings.scene == StudioScene.CYBER_REACTOR) {
        StudioLabel("TAMANHO DO NÚCLEO")
        StudioSlider("Tamanho do visual", settings.radius, .22f..0.70f,
            "${(settings.radius / .39f * 100).roundToInt()}%") {
            onSettingsChange(settings.copy(radius = it))
        }
        Hint("O espectro orgânico usa as 64 bandas do Aura. " +
            "Os ajustes de tamanho, camadas e cor atuam sobre a cena GPU.")
        if (settings.scene == StudioScene.FELINE_REBORN) {
            StudioLabel("ESPECTRO REBORN")
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RebornShape.values().forEach { shape ->
                    com.eterno.visualizer.ui.components.EternoChip(
                        shape.label, settings.rebornShape == shape,
                        { onSettingsChange(settings.copy(rebornShape = shape)) })
                }
            }
            StudioSwitch("Linha de pico",
                "Segura o topo das bandas por um instante antes de descer",
                settings.rebornPeakHold) {
                onSettingsChange(settings.copy(rebornPeakHold = it))
            }
            StudioSwitch("Colapso no drop",
                "O espectro recolhe no drop e volta com o impacto",
                settings.rebornDropCollapse) {
                onSettingsChange(settings.copy(rebornDropCollapse = it))
            }
            StudioLabel("FUNDO REBORN")
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RebornBackground.values().forEach { bg ->
                    com.eterno.visualizer.ui.components.EternoChip(
                        bg.label, settings.rebornBackground == bg,
                        { onSettingsChange(settings.copy(rebornBackground = bg)) })
                }
            }
            StudioSwitch("Reflexo no chão",
                "Espelha o visual abaixo do núcleo, como piso molhado",
                settings.rebornFloorReflection) {
                onSettingsChange(settings.copy(rebornFloorReflection = it))
            }
            StudioSlider("Câmera dolly", settings.rebornDolly, 0f..1f,
                if (settings.rebornDolly <= 0f) "Desligada"
                else percent(settings.rebornDolly)) {
                onSettingsChange(settings.copy(rebornDolly = it))
            }
            StudioLabel("PALETA REBORN")
            Hint("Contraste põe um quarto stop de cor nos picos; a deriva gira a " +
                "matiz devagar. Com os dois em zero, a paleta aprovada fica igual.")
            RebornAccent.values().toList().chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { accent ->
                        com.eterno.visualizer.ui.components.EternoChip(
                            accent.label, settings.rebornAccent == accent,
                            { onSettingsChange(settings.copy(rebornAccent = accent)) })
                    }
                }
            }
            StudioSlider("Contraste da paleta", settings.rebornAccentMix, 0f..1f,
                if (settings.rebornAccentMix <= 0f) "Desligado"
                else percent(settings.rebornAccentMix)) {
                onSettingsChange(settings.copy(rebornAccentMix = it))
            }
            StudioSlider("Deriva de matiz", settings.rebornHueDrift, 0f..1f,
                if (settings.rebornHueDrift <= 0f) "Desligada"
                else percent(settings.rebornHueDrift)) {
                onSettingsChange(settings.copy(rebornHueDrift = it))
            }
            StudioLabel("SEQUÊNCIA REBORN")
            Hint("A cada N segundos a cena troca forma, fundo e cor de " +
                "contraste, como um corte de edição. A primeira cena é a sua.")
            StudioSwitch("Sequência de cenas",
                "Cortes determinísticos no tempo da música, iguais na prévia e no MP4",
                settings.rebornSequence) {
                onSettingsChange(settings.copy(rebornSequence = it))
            }
            StudioSlider("Duração de cada cena", settings.rebornSequenceSeconds,
                3f..24f, "${settings.rebornSequenceSeconds.roundToInt()} s") {
                onSettingsChange(settings.copy(rebornSequenceSeconds = it))
            }
        }
        if (settings.scene == StudioScene.CRIMSON || settings.scene == StudioScene.FELINE ||
            settings.scene == StudioScene.PHONK_PULSE ||
            settings.scene == StudioScene.FELINE_REBORN ||
            settings.scene == StudioScene.REFERENCE) {
            TextButton(onClick = { selectedTab = 6 }) {
                Text("Editar componentes na aba Personalizar")
            }
        }
    } else {
    StudioLabel("ESPECTRO")
    SpectrumStyle.values().toList().chunked(2).forEach { pair ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pair.forEach { style ->
                ChoiceTile(
                    modifier = Modifier.weight(1f),
                    label = style.label,
                    subtitle = style.subtitle,
                    selected = settings.style == style,
                    onClick = { onSettingsChange(settings.copy(style = style)) }
                )
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
    StudioSlider("Elementos", settings.barCount.toFloat(), 16f..192f,
        "${settings.barCount}") {
        onSettingsChange(settings.copy(barCount = ((it / 8f).roundToInt() * 8).coerceIn(16, 192)))
    }
    if (advancedMode) {
        StudioSlider("Espessura", settings.thickness, .15f..1f,
            percent(settings.thickness)) {
            onSettingsChange(settings.copy(thickness = it))
        }
    }
    if (advancedMode && settings.style != SpectrumStyle.LINEAR && settings.style != SpectrumStyle.MIRROR) {
        StudioSlider("Raio", settings.radius, .22f..0.70f,
            percent(settings.radius)) {
            onSettingsChange(settings.copy(radius = it))
        }
    }
    }
}

@Composable
internal fun EditorAudioTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    val beatSync = ctx.beatSync
    val beatSyncStatus = ctx.beatSyncStatus
    val positionMs = ctx.positionMs
    val durationMs = ctx.durationMs
    val isPlaying = ctx.isPlaying
    val onSeekTo = ctx.onSeekTo
    val onPlayPause = ctx.onPlayPause
    val context = ctx.context
    val detectedRoute = ctx.detectedRoute
    val musicUri = ctx.musicUri
    var advancedMode by ctx.advancedModeState
    var selectedBeatRoute by ctx.selectedBeatRouteState
    StudioTitle("Resposta sonora", if (AveeSyncTest.enabled)
        "Laboratório de sincronização: compara os modos no mesmo trecho"
        else "Ajuste o comportamento da energia")
    if (AveeSyncTest.enabled) {
        // Block 88: the sync choice lives here in the Áudio tab, separate
        // from Personalizar, as the founder asked. Native live brings
        // back the app's own Tempo real sync with its options below.
        val cover = settings.cover
        val labMode = cover.player3d.custom.syncLabMode
        StudioLabel("SINCRONIZAÇÃO (LABORATÓRIO)")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SyncLabMode.values().forEach { mode ->
                com.eterno.visualizer.ui.components.EternoChip(
                    label = mode.label, selected = labMode == mode, onClick = {
                        onSettingsChange(settings.copy(cover = cover.copy(
                            player3d = cover.player3d.copy(
                                custom = cover.player3d.custom.copy(syncLabMode = mode)))))
                    })
            }
        }
        Text(labMode.subtitle, color = Secondary, fontSize = 11.sp)
        if (labMode == SyncLabMode.NATIVE_LIVE) {
            StudioLabel("BANDA DO NATIVO AO VIVO")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PunchBand.values().forEach { band ->
                    com.eterno.visualizer.ui.components.EternoChip(
                        label = band.label, selected = cover.reactBand == band, onClick = {
                            onSettingsChange(settings.copy(cover = cover.copy(reactBand = band)))
                        })
                }
            }
            Text(cover.reactBand.subtitle, color = Secondary, fontSize = 11.sp)
            StudioSlider("Golpe × nível", cover.reactHit, 0f..1f,
                percent(cover.reactHit)) {
                onSettingsChange(settings.copy(cover = cover.copy(reactHit = it)))
            }
            StudioSlider("Soltura", cover.reactRelease, 0f..1f,
                percent(cover.reactRelease)) {
                onSettingsChange(settings.copy(cover = cover.copy(reactRelease = it)))
            }
            StudioSlider("Ganho", cover.reactGain, 0f..1f,
                percent(cover.reactGain)) {
                onSettingsChange(settings.copy(cover = cover.copy(reactGain = it)))
            }
            Text("Analisador nativo aperfeiçoado: evidência de várias bandas juntas, " +
                "limiar que se adapta ao trecho (intro calma abaixa, drop saturado sobe), " +
                "ataque lento de slowed conta, ondulação de 808 segurado e chapéu sozinho " +
                "não disparam. Soco no ataque real, sem adivinhar beat.",
                color = Secondary, fontSize = 11.sp)
        } else {
            Text("Modos Avee: coloca o áudio e tá pronto. Barras, linhas, shake, pulso e " +
                "brilho seguem o mesmo sinal contínuo do espectro, no tempo da música, na " +
                "prévia e no MP4, sem lista de kicks nem grade.",
                color = Secondary, fontSize = 12.sp)
        }
        Text(when (beatSyncStatus.phase) {
            BeatSyncPhase.IDLE -> "Escolha uma música"
            BeatSyncPhase.ANALYZING -> "Preparando sincronização... ${beatSyncStatus.progress}%"
            BeatSyncPhase.READY -> "✓ Sincronização pronta"
            BeatSyncPhase.FALLBACK -> "⚠ ${beatSyncStatus.detail}"
        }, color = if (beatSyncStatus.phase == BeatSyncPhase.READY)
            EternoColors.Success else Secondary, fontSize = 11.sp,
            modifier = Modifier.padding(vertical = 8.dp))
        StudioSlider("Sensibilidade", settings.sensitivity, .25f..2.5f,
            "${(settings.sensitivity * 100f).roundToInt()}%") {
            onSettingsChange(settings.copy(sensitivity = it))
        }
        StudioSlider("Força dos graves", settings.bassStrength, 0f..1f,
            percent(settings.bassStrength)) {
            onSettingsChange(settings.copy(bassStrength = it))
        }
        StudioSlider("Ataque", settings.attack, 0f..1f, percent(settings.attack)) {
            onSettingsChange(settings.copy(attack = it))
        }
        StudioSlider("Decaimento", settings.release, 0f..1f,
            percent(settings.release)) {
            onSettingsChange(settings.copy(release = it))
        }
        StudioSlider("Movimento mínimo", settings.floorLevel, 0f..1f,
            percent(settings.floorLevel)) {
            onSettingsChange(settings.copy(floorLevel = it))
        }
        StudioSlider("Punch do espectro", settings.spectrumPunch, 0f..2.5f,
            "${(settings.spectrumPunch * 100).roundToInt()}%") {
            onSettingsChange(settings.copy(spectrumPunch = it))
        }
        return
    }
    KickEditorCard(bridge = beatSync, ready = beatSyncStatus.phase == BeatSyncPhase.READY,
        analyzing = beatSyncStatus.phase == BeatSyncPhase.ANALYZING,
        positionMs = positionMs, durationMs = durationMs, editsRaw = settings.kickEdits,
        onEdits = { onSettingsChange(settings.copy(kickEdits = it)) }, onSeekTo = onSeekTo,
        onReanalyze = ctx.onReanalyzeKicks)
    StudioSlider("Sensibilidade", settings.sensitivity, .25f..2.5f,
        "${(settings.sensitivity * 100f).roundToInt()}%") {
        onSettingsChange(settings.copy(sensitivity = it))
    }
    StudioSlider("Força dos graves", settings.bassStrength, 0f..1f,
        percent(settings.bassStrength)) {
        onSettingsChange(settings.copy(bassStrength = it))
    }
    if (advancedMode) {
        StudioSlider("Ataque", settings.attack, 0f..1f, percent(settings.attack)) {
            onSettingsChange(settings.copy(attack = it))
        }
        StudioSlider("Decaimento", settings.release, 0f..1f,
            percent(settings.release)) {
            onSettingsChange(settings.copy(release = it))
        }
        StudioSlider("Movimento mínimo", settings.floorLevel, 0f..1f,
            percent(settings.floorLevel)) {
            onSettingsChange(settings.copy(floorLevel = it))
        }
    }
    Spacer(Modifier.height(13.dp))
    StudioLabel("RITMO E SINCRONIZAÇÃO")
    // 1.16.0: no switch: the analysis is always used when ready (prévia = MP4).
    Text("Os impactos vêm da análise da música, na prévia e no MP4. Enquanto ela " +
        "não fica pronta, a prévia usa o analisador ao vivo.",
        color = Secondary, fontSize = 11.sp)
    Text(
        when (beatSyncStatus.phase) {
            BeatSyncPhase.IDLE -> "BeatSync: selecione uma música"
            BeatSyncPhase.ANALYZING -> "Analisando música... ${beatSyncStatus.progress}%"
            BeatSyncPhase.READY -> "✓ ${beatSyncStatus.detail}"
            BeatSyncPhase.FALLBACK -> "⚠ ${beatSyncStatus.detail}"
        },
        color = if (beatSyncStatus.phase == BeatSyncPhase.READY) EternoColors.Success else Secondary,
        fontSize = 11.sp,
        modifier = Modifier.padding(vertical = 8.dp)
    )
    StudioSlider("Detecção de kick", settings.beatSyncSensitivity, .5f..2f,
        "${(settings.beatSyncSensitivity * 100).roundToInt()}%") {
        onSettingsChange(settings.copy(beatSyncSensitivity = it))
    }
    StudioSlider("Impacto do kick", settings.beatSyncImpact, 0f..1.6f,
        "${(settings.beatSyncImpact * 100).roundToInt()}%") {
        onSettingsChange(settings.copy(beatSyncImpact = it))
    }
    StudioSlider("Punch do espectro", settings.spectrumPunch, 0f..2.5f,
        "${(settings.spectrumPunch * 100).roundToInt()}%") {
        onSettingsChange(settings.copy(spectrumPunch = it))
    }
    StudioLabel(stringResource(R.string.studio_output_route))
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        BeatSyncOutputRoute.values().forEach { route ->
            StudioTab(stringResource(route.labelRes),
                selectedBeatRoute == route) {
                selectedBeatRoute = route
                val stored = BeatSyncCalibrationStore.offset(context,route)
                onSettingsChange(settings.copy(beatSyncOffsetMs=stored))
            }
        }
    }
    Hint("Detectado agora: " + stringResource(detectedRoute.labelRes) +
        ". A saída muda sozinha quando você conecta ou desconecta um fone.")
    Hint(stringResource(R.string.studio_output_route_hint))
    StudioSlider("Ajuste de sincronia", settings.beatSyncOffsetMs.toFloat(), -250f..350f,
        "${if (settings.beatSyncOffsetMs > 0) "+" else ""}${settings.beatSyncOffsetMs} ms") {
        val adjusted=BeatSyncCalibrationStore.normalized(it.roundToInt())
        BeatSyncCalibrationStore.save(context,selectedBeatRoute,adjusted)
        onSettingsChange(settings.copy(beatSyncOffsetMs=adjusted))
    }
    TapCalibrationCard(bridge = beatSync,
        ready = beatSyncStatus.phase == BeatSyncPhase.READY,
        isPlaying = isPlaying, route = selectedBeatRoute,
        routeLabel = stringResource(selectedBeatRoute.labelRes), trackKey = musicUri,
        currentMs = settings.beatSyncOffsetMs, onPlay = onPlayPause) { measured ->
        val adjusted = BeatSyncCalibrationStore.normalized(measured)
        BeatSyncCalibrationStore.save(context, selectedBeatRoute, adjusted)
        onSettingsChange(settings.copy(beatSyncOffsetMs = adjusted))
    }
    StudioSwitch("Travar na grade",
        "Kicks quase no tempo encaixam na batida, como uma máquina. Viradas e golpes fora do tempo ficam onde estão. Vale na prévia e no vídeo.",
        settings.beatGridLock) { onSettingsChange(settings.copy(beatGridLock = it)) }
    if (advancedMode) {
        StudioSlider("Filtro de falsos kicks", settings.beatSyncStrictness, 0f..1f,
            percent(settings.beatSyncStrictness)) {
            onSettingsChange(settings.copy(beatSyncStrictness = it))
        }
        Hint("Maior rigor = menos falsos disparos. Offset positivo atrasa a imagem; negativo antecipa. No GPU, as barras e a câmera usam o tempo musical do BeatSync quando o PCM está pronto.")
    } else Hint("Se o shake disparar sem kick, aumente o rigor no modo Avançado.")
}

@Composable
internal fun EditorEffectsTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    val editorPreferences = ctx.editorPreferences
    var advancedMode by ctx.advancedModeState
    var pendingFlash by ctx.pendingFlashState
    StudioTitle("Efeitos", "Movimento e profundidade, sob seu controle")
    if (settings.scene == StudioScene.FELINE_REBORN) {
                StudioLabel("EFEITOS REBORN")
                StudioSlider("Distorção vítrea", settings.rebornDistortion, 0f..1f,
                    if (settings.rebornDistortion <= 0f) "Desligada"
                    else percent(settings.rebornDistortion)) {
                    onSettingsChange(settings.copy(rebornDistortion = it))
                }
                StudioSlider("Glitch", settings.rebornGlitch, 0f..1f,
                    if (settings.rebornGlitch <= 0f) "Desligado"
                    else percent(settings.rebornGlitch)) {
                    onSettingsChange(settings.copy(rebornGlitch = it))
                }
                StudioSlider("Brasas", settings.rebornEmbers, 0f..1f,
                    if (settings.rebornEmbers <= 0f) "Desligadas"
                    else percent(settings.rebornEmbers)) {
                    onSettingsChange(settings.copy(rebornEmbers = it))
                }
                Hint("Cada efeito numa camada só: o espelho e o VHS mexem só no fundo " +
                    "(o spectrum fica limpo) e a luz passa só sobre a logo e o nome.")
                StudioSlider("Espelho no fundo (caleidoscópio)", settings.rebornMirror, 0f..1f,
                    if (settings.rebornMirror <= 0f) "Desligado"
                    else percent(settings.rebornMirror)) {
                    onSettingsChange(settings.copy(rebornMirror = it))
                }
                StudioSlider("Luz varrendo na logo e no nome", settings.rebornSweep, 0f..1f,
                    if (settings.rebornSweep <= 0f) "Desligada"
                    else percent(settings.rebornSweep)) {
                    onSettingsChange(settings.copy(rebornSweep = it))
                }
                StudioSlider("VHS no fundo", settings.rebornScan, 0f..1f,
                    if (settings.rebornScan <= 0f) "Desligadas"
                    else percent(settings.rebornScan)) {
                    onSettingsChange(settings.copy(rebornScan = it))
                }
    }
    StudioLabel("CÂMERA · FELINE E PHONK PULSE")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CameraShakePreset.values().forEach { preset ->
            StudioTab(preset.label, settings.cameraPreset == preset) {
                onSettingsChange(settings.copy(cameraPreset = preset))
            }
        }
    }
    Hint(settings.cameraPreset.subtitle)
    StudioSlider("Flash no beat", settings.beatFlash, 0f..1f,
        if (settings.beatFlash <= 0f) "desligado" else percent(settings.beatFlash)) { v ->
        if (v > 0f && settings.beatFlash <= 0f &&
            !editorPreferences.getBoolean("flashWarningAccepted", false)) {
            pendingFlash = v
        } else onSettingsChange(settings.copy(beatFlash = v))
    }
    Hint("Só kicks médios/fortes piscam, no máximo 3 vezes por segundo e nunca em branco total.")
    if (pendingFlash > 0f) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingFlash = 0f },
            title = { Text("Aviso de fotossensibilidade") },
            text = { Text("O flash no beat produz luz piscando. Pode causar desconforto e, " +
                "em pessoas com epilepsia fotossensível, crises. O app limita a 3 flashes " +
                "por segundo e a intensidade máxima, mas use com cuidado e avise quem for assistir.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    editorPreferences.edit().putBoolean("flashWarningAccepted", true).apply()
                    onSettingsChange(settings.copy(beatFlash = pendingFlash))
                    pendingFlash = 0f
                }) { Text("Entendi, ativar") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingFlash = 0f }) { Text("Cancelar") }
            })
    }
    StudioLabel("SHAKE PRO · GPU")
    StudioSlider("Intensidade do shake", settings.shakeStrength, 0f..5f,
        "${(settings.shakeStrength * 100).roundToInt()}%") {
        onSettingsChange(settings.copy(shakeStrength = it))
    }
    ShakeMode.values().forEach { mode ->
        StudioSwitch(mode.label, mode.subtitle, settings.shakeMode == mode) { checked ->
            if (checked) onSettingsChange(settings.copy(shakeMode = mode))
        }
    }
    if (advancedMode) {
        StudioSlider("Frequência do shake", settings.shakeFrequency, 2f..20f,
            "${settings.shakeFrequency.roundToInt()} Hz") {
            onSettingsChange(settings.copy(shakeFrequency = it))
        }
        StudioSlider("Duração do impacto", settings.shakeDecayMs, 40f..400f,
            "${settings.shakeDecayMs.roundToInt()} ms") {
            onSettingsChange(settings.copy(shakeDecayMs = it))
        }
        StudioSlider("Giro de câmera", settings.shakeRotation, 0f..1f,
            percent(settings.shakeRotation)) {
            onSettingsChange(settings.copy(shakeRotation = it))
        }
    }
    Hint("O novo shake reinicia sua fase em cada kick detectado. Impacto e Terremoto movem a composição inteira; o Clássico só movimenta o espectro.")
    StudioSlider("Zoom no grave", settings.zoomStrength, 0f..1f,
        percent(settings.zoomStrength)) {
        onSettingsChange(settings.copy(zoomStrength = it))
    }
    StudioSlider("Glow", settings.glowStrength, 0f..1f,
        percent(settings.glowStrength)) {
        onSettingsChange(settings.copy(glowStrength = it))
    }
    if (advancedMode) {
        StudioSlider("Rastro", settings.trailStrength, 0f..1f,
            percent(settings.trailStrength)) {
            onSettingsChange(settings.copy(trailStrength = it))
        }
        StudioSlider("Separação RGB", settings.chromaticStrength, 0f..1f,
            percent(settings.chromaticStrength)) {
            onSettingsChange(settings.copy(chromaticStrength = it))
        }
        StudioLabel("MATERIAIS E SIMULAÇÃO")
        StudioSlider("Movimento do material", settings.sceneSpeed, .2f..2.5f,
            "${(settings.sceneSpeed * 100).roundToInt()}%") {
            onSettingsChange(settings.copy(sceneSpeed = it))
        }
        StudioSlider("Fluidez / deformação", settings.fluidStrength, 0f..1.5f,
            "${(settings.fluidStrength * 100).roundToInt()}%") {
            onSettingsChange(settings.copy(fluidStrength = it))
        }
    }
    StudioSlider("Flash no beat", settings.flashStrength, 0f..1f,
        percent(settings.flashStrength)) {
        onSettingsChange(settings.copy(flashStrength = it))
    }
    if (advancedMode) {
        StudioSlider("Vinheta", settings.vignetteStrength, 0f..1f,
            percent(settings.vignetteStrength)) {
            onSettingsChange(settings.copy(vignetteStrength = it))
        }
    }
    StudioSwitch("Partículas", "Pontos em movimento no fundo",
        settings.particlesEnabled) {
        onSettingsChange(settings.copy(particlesEnabled = it))
    }
    if (settings.particlesEnabled) {
        StudioSlider("Quantidade", settings.particleCount.toFloat(), 0f..96f,
            "${settings.particleCount}") {
            onSettingsChange(settings.copy(particleCount = it.roundToInt()))
        }
    }
    Hint("Glow e rastro são aproximações leves, sem desfoque gaussiano. O flash vem desligado por padrão.")
}

@Composable
internal fun EditorStyleTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    StudioTitle("Estética", "Sua identidade visual, sem comprometer a fluidez")
    StudioLabel("TIPO DE COLORIZAÇÃO")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioTab("Paletas", settings.colorMode == StudioColorMode.PRESET) {
            onSettingsChange(settings.copy(colorMode = StudioColorMode.PRESET))
        }
        StudioTab("Cor sólida", settings.colorMode == StudioColorMode.SOLID) {
            onSettingsChange(settings.copy(
                colorMode = StudioColorMode.SOLID,
                customColorMiddle = StudioHex.encode(settings.artPalette().middle)
            ))
        }
        StudioTab("Gradiente", settings.colorMode == StudioColorMode.GRADIENT) {
            val current = settings.artPalette()
            onSettingsChange(settings.copy(
                colorMode = StudioColorMode.GRADIENT,
                customColorTop = StudioHex.encode(current.top),
                customColorMiddle = StudioHex.encode(current.middle),
                customColorBottom = StudioHex.encode(current.bottom)
            ))
        }
    }
    Spacer(Modifier.height(14.dp))
    val art = settings.artPalette()
    Box(
        Modifier.fillMaxWidth().height(48.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Brush.horizontalGradient(
                listOf(art.top, art.middle, art.bottom)))
    )
    Text("PRÉVIA DA PALETA ATIVA",
        color = Secondary, fontSize = 10.sp,
        modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
    if (settings.colorMode == StudioColorMode.PRESET) {
        StudioLabel("PALETAS CURADAS")
        SpectrumPalette.values().toList().chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { palette ->
                    Surface(
                        modifier = Modifier.weight(1f).clickable {
                            onSettingsChange(settings.copy(
                                palette = palette,
                                colorMode = StudioColorMode.PRESET
                            ))
                        },
                        shape = RoundedCornerShape(13.dp),
                        color = if (settings.palette == palette)
                            EternoColors.Selected else EternoColors.Card,
                        border = BorderStroke(1.dp,
                            if (settings.palette == palette) Accent else Line)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Box(
                                Modifier.fillMaxWidth().height(27.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(Brush.horizontalGradient(
                                        listOf(palette.top, palette.middle, palette.bottom)))
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(palette.label, color = TextColor, fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    } else {
        StudioLabel(if (settings.colorMode == StudioColorMode.SOLID)
            "COR ÚNICA · HEX" else "TRÊS PONTOS DE COR · HEX")
        if (settings.colorMode == StudioColorMode.GRADIENT) {
            StudioHexField("Início", settings.customColorTop) {
                onSettingsChange(settings.copy(customColorTop = it))
            }
        }
        StudioHexField(if (settings.colorMode == StudioColorMode.SOLID)
            "Cor" else "Centro", settings.customColorMiddle) {
            onSettingsChange(settings.copy(customColorMiddle = it))
        }
        if (settings.colorMode == StudioColorMode.GRADIENT) {
            StudioHexField("Final", settings.customColorBottom) {
                onSettingsChange(settings.copy(customColorBottom = it))
            }
        }
        Hint("Use códigos #RRGGBB (exemplo: #B5A1FF). " +
            "A cor muda na prévia e na exportação. " +
            "As alterações válidas são salvas com o projeto.")
    }
}

@Composable
internal fun EditorLayersTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    val positionMs = ctx.positionMs
    val durationMs = ctx.durationMs
    val isPlaying = ctx.isPlaying
    val onSeekTo = ctx.onSeekTo
    val onPlayPause = ctx.onPlayPause
    var advancedMode by ctx.advancedModeState
    var selectedLayerKey by ctx.selectedLayerKeyState
    StudioTitle("Camadas", "Selecione acima; edite somente a camada escolhida")
    if (!settings.gpuPreviewEnabled) {
        Hint("Ative o motor GPU em Projeto para visualizar camadas e efeitos adicionais.")
    }
    if (advancedMode) {
        StudioLabel("LINHA DO TEMPO · KEYFRAMES")
        StudioTab(if (isPlaying) "⏸ Pausar música" else "▶ Reproduzir música", false) {
            onPlayPause()
        }
        Spacer(Modifier.height(8.dp))
        val safeDuration = durationMs.coerceAtLeast(1000L)
        StudioSlider("Posição", positionMs.toFloat().coerceIn(0f,safeDuration.toFloat()),
            0f..safeDuration.toFloat(), "${positionMs/1000}s / ${safeDuration/1000}s") {
            onSeekTo(it.toLong())
        }
        Hint("Mova a música para o instante desejado, ajuste a camada e toque em 'Marcar quadro'. "+
            "Os quadros intermediários são interpolados automaticamente.")
    }
    StudioLabel("COMPOSIÇÃO · DE BAIXO PARA CIMA")
    val project = settings.composition
    val keys = listOf("BACKGROUND") + project.orderedVisualKeys() + "CAMERA"
    keys.forEachIndexed { orderIndex, key ->
        val effect = project.effects.firstOrNull { it.key == key }
        val element = project.elements.firstOrNull { it.key == key }
        val core = if (effect == null && element == null)
            runCatching { LayerId.valueOf(key) }.getOrNull() else null
        if (core != null || effect != null || element != null) {
            val layer = element?.config ?: effect?.config ?: project.layer(core!!)
            fun commitLayer(updated: LayerConfig) {
                val changed = when {
                    element != null -> project.withElement(element.copy(config = updated))
                    effect != null -> project.withEffect(effect.copy(config = updated))
                    else -> project.withLayer(updated)
                }
                onSettingsChange(settings.copy(composition = changed))
            }
            CompactLayerRow(
                order = orderIndex + 1,
                title = element?.name ?: effect?.name ?: core!!.label,
                layer = layer,
                selected = selectedLayerKey == key,
                onSelect = { selectedLayerKey = key },
                onToggle = { visible -> commitLayer(layer.copy(visible = visible)) },
                onLock = { commitLayer(layer.copy(locked = !layer.locked)) }
            )
        }
    }
    if (advancedMode) {
        StudioLabel("INSPETOR · CAMADA SELECIONADA")
        val key = if (keys.contains(selectedLayerKey)) selectedLayerKey else "SPECTRUM"
        val effect = project.effects.firstOrNull { it.key == key }
        val element = project.elements.firstOrNull { it.key == key }
        val core = if (effect == null && element == null)
            runCatching { LayerId.valueOf(key) }.getOrNull() else null
        if (core != null || effect != null || element != null) {
            val layer = element?.config ?: effect?.config ?: project.layer(core!!)
            val order = project.orderedVisualKeys()
            val movable = key != "BACKGROUND" && key != "CAMERA" && !layer.locked
            StudioLayerCard(
                title = element?.name ?: effect?.name ?: core!!.label,
                subtitle = element?.kind?.description ?:
                    effect?.kind?.description ?: core!!.description,
                layer = layer, selected = true, advanced = true,
                movable = movable,
                canMoveDown = movable && order.indexOf(key) > 0,
                canMoveUp = movable && order.indexOf(key) in 0 until order.lastIndex,
                removable = (effect != null || element != null) && !layer.locked,
                positionMs = positionMs,
                onSelect = {},
                onChange = { updated ->
                    val changed = when {
                        element != null -> project.withElement(
                            element.copy(config = updated))
                        effect != null -> project.withEffect(
                            effect.copy(config = updated))
                        else -> project.withLayer(updated)
                    }
                    onSettingsChange(settings.copy(composition = changed))
                },
                onMove = { delta -> onSettingsChange(
                    settings.copy(composition = project.shift(key, delta))) },
                onRemove = {
                    val updated = if (element != null) project.removeElement(key)
                        else project.removeEffect(key)
                    onSettingsChange(settings.copy(composition = updated))
                    selectedLayerKey = "SPECTRUM"
                },
                onJump = onSeekTo
            )
            if (element?.kind == NativeElementKind.TEXT) {
                OutlinedTextField(
                    value = element.content,
                    onValueChange = { value ->
                        onSettingsChange(settings.copy(composition =
                            project.withElement(element.copy(content = value.take(100)))))
                    },
                    label = { Text(stringResource(R.string.studio_element_text)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            if (element?.kind == NativeElementKind.IMAGE) {
                OutlinedButton(
                    onClick = { ctx.onPickElementImage() }
                ) {
                    Text(stringResource(R.string.studio_element_pick_image))
                }
                if (element.imageUri.isNotBlank())
                    TextButton(onClick = {
                        onSettingsChange(settings.copy(composition =
                            project.withElement(element.copy(imageUri = ""))))
                    }) { Text(stringResource(R.string.studio_element_clear_image)) }
            }
            if (element?.kind == NativeElementKind.FOV)
                Hint(stringResource(R.string.studio_element_fov_note))
            if (element?.kind == NativeElementKind.AUDIOPROVIDER ||
                element?.kind == NativeElementKind.COMPOSITION ||
                element?.kind == NativeElementKind.DUMMYELEMENT)
                Hint(stringResource(R.string.studio_element_structure_note))
        }
    }
    if (advancedMode) {
        StudioLabel(stringResource(R.string.studio_add_native_elements))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NativeElementKind.values().forEach { kind ->
                StudioTab("+ ${kind.displayName}", false) {
                    val updated = project.addElement(kind)
                    onSettingsChange(settings.copy(composition = updated))
                    selectedLayerKey = updated.elements.lastOrNull()?.key ?: selectedLayerKey
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        StudioLabel(stringResource(R.string.studio_add_gpu_effects))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EffectKind.values().forEach { kind ->
                StudioTab("+ ${kind.label}", false) {
                    val updated = project.addEffect(kind)
                    onSettingsChange(settings.copy(composition = updated))
                    selectedLayerKey = updated.effects.lastOrNull()?.key ?: selectedLayerKey
                }
            }
        }
        Hint("Cenário e câmera ficam nas extremidades por serem passes especiais. " +
            "As camadas visuais podem ser reordenadas; no Chrome Pulse, o anel interno ainda é parte do material do fundo.")
    } else {
        Hint("Toque em uma camada para selecioná-la. Ative Avançado para ajustar transformações, " +
            "adicionar efeitos e animar por keyframes.")
    }
}

@Composable
internal fun EditorCompositionsTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    val context = ctx.context
    val editorScope = ctx.editorScope
    var sceneGraph by ctx.sceneGraphState
    var sceneGraphLoading by ctx.sceneGraphLoadingState
    var sceneGraphError by ctx.sceneGraphErrorState
    var sceneGraphSaving by ctx.sceneGraphSavingState
    var importMessage by ctx.importMessageState
    StudioSwitch("Correção de transparência (.viz)",
        "Camadas 'Alpha' não escurecem a cada composição. Desligue para comparar com o Avee.",
        settings.vizAlphaFix) { checked ->
        onSettingsChange(settings.copy(vizAlphaFix = checked))
    }
    StudioSwitch("Ocultar cortina preta inicial (.viz)",
        "Evita que overlays pretos de introdução cubram o início do vídeo. Desligue para manter original.",
        settings.vizSkipIntroCurtain) { checked ->
        onSettingsChange(settings.copy(vizSkipIntroCurtain = checked))
    }
    AveeCompositionsPanel(
        graph = sceneGraph,
        isLoading = sceneGraphLoading,
        error = sceneGraphError,
        isSaving = sceneGraphSaving,
        nativePreviewEnabled = settings.nativeVizPreviewEnabled,
        selectedPreviewComposition = settings.nativeVizPreviewComposition,
        debugMode = settings.nativeVizDebugMode,
        scenePath = settings.referenceScenePath,
        onDebugModeChange = { mode ->
            onSettingsChange(settings.copy(nativeVizDebugMode = mode))
        },
        onPreviewCompositionChange = { index ->
            onSettingsChange(settings.copy(nativeVizPreviewComposition = index))
        },
        onNativePreviewChange = { enabled ->
            onSettingsChange(settings.copy(nativeVizPreviewEnabled = enabled))
        },
        onImport = { ctx.onImportViz() },
        onEdit = { compIndex, elementIndex, propertyPath, replacement ->
            if (!sceneGraphSaving) {
                sceneGraphSaving = true
                editorScope.launch {
                    val result = runCatching {
                        withContext(Dispatchers.IO) {
                            AveeSceneEditStore.edit(context.applicationContext,
                                settings.referenceScenePath,
                                settings.referenceSceneEditsPath,
                                compIndex, elementIndex,
                                propertyPath, replacement)
                        }
                    }
                    result.onSuccess { newPath ->
                        sceneGraphError = ""
                        onSettingsChange(settings.copy(
                            referenceSceneEditsPath = newPath))
                    }.onFailure { error ->
                        sceneGraphError = error.message
                            ?: "Não foi possível editar a propriedade."
                    }
                    sceneGraphSaving = false
                }
            }
        }
    )
    if (importMessage.isNotBlank()) {
        Text(importMessage,color=Accent,fontSize=11.sp)
    }
}

@Composable
internal fun EditorCustomizeTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    val beatSync = ctx.beatSync
    val positionMs = ctx.positionMs
    val durationMs = ctx.durationMs
    val onSeekTo = ctx.onSeekTo
    val editorPreferences = ctx.editorPreferences
    val musicName = ctx.musicName
    val history = ctx.history
    var advancedMode by ctx.advancedModeState
    var importMessage by ctx.importMessageState
    var historyTick by ctx.historyTickState
    var showStyles by ctx.showStylesState
    var coverLyricsMode by ctx.coverLyricsModeState
    var trialSettings by ctx.trialSettingsState
    var trialLoop by ctx.trialLoopState
    var safeZone by ctx.safeZoneState
    historyTick.let { }
    if (showStyles) {
        StudioStylesDialog(settings, onApply = { styled ->
            history.checkpoint(settings); historyTick++
            onSettingsChange(styled)
        }, onDismiss = { showStyles = false })
    }
    // Block 9 + 1.69.0: Cover Stage, Paredão and signature stages edit their lyrics with the same Lyrics Studio panel.
    if (settings.supportsLyricsOverlay) CoverEditorSwitch(
        coverLyricsMode,
        settings.lyrics.enabled,
        if (settings.isCoverStage || settings.isKaleidoPlayer)
            "Capa e efeitos" else "Palco e efeitos"
    ) { coverLyricsMode = it }
    if (settings.scene == StudioScene.LYRICS || (settings.supportsLyricsOverlay && coverLyricsMode)) LyricsStudioPanel(LyricsStudioPanelArgs(
        settings = trialSettings ?: settings, timeMs = positionMs, songMs = durationMs,
        beatGridUs = { beatSync.beatGridUs() }, onSeekTo = onSeekTo,
        advanced = advancedMode,
        onAdvancedChange = { adv ->
            advancedMode = adv
            editorPreferences.edit().putBoolean("advanced", adv).apply()
        },
        canUndo = history.canUndo && trialSettings == null,
        canRedo = history.canRedo && trialSettings == null,
        onUndo = { history.undo(settings)?.let { historyTick++; onSettingsChange(it) } },
        onRedo = { history.redo(settings)?.let { historyTick++; onSettingsChange(it) } },
        onSettingsChange = { changed ->
            // L2.2: while trying, edits go to the temporary copy only.
            if (trialSettings != null) trialSettings = changed
            else {
                history.record(settings, System.currentTimeMillis()); historyTick++
                onSettingsChange(changed)
            }
        },
        trying = trialSettings != null,
        canTry = LyricsTrial.loopFor(settings.lyrics, positionMs) != null,
        onTryStart = {
            trialLoop = LyricsTrial.loopFor(settings.lyrics, positionMs)
            if (trialLoop != null) trialSettings = settings
        },
        onTryApply = {
            trialSettings?.let { trial ->
                // Over a stage, a trial only ever changes the lyrics.
                val tried = if (settings.supportsLyricsOverlay) settings.copy(lyrics = trial.lyrics) else trial
                if (tried != settings) { history.checkpoint(settings); historyTick++; onSettingsChange(tried) }
            }
            trialSettings = null; trialLoop = null
        },
        onTryDiscard = { trialSettings = null; trialLoop = null },
        songName = musicName,
        safeZone = safeZone,
        onSafeZone = { z -> safeZone = z; editorPreferences.edit().putString("safeZone", z.name).apply() },
        overlay = settings.supportsLyricsOverlay
    )) else EternoPersonalizationPanel(PersonalizationPanelArgs(
        safeZone = safeZone,
        onSafeZone = { z -> safeZone = z; editorPreferences.edit().putString("safeZone", z.name).apply() },
        previewPortrait = ctx.previewPortrait,
        timeMs = positionMs,
        songMs = durationMs,
        beatGridUs = { beatSync.beatGridUs() },
        onSeekTo = onSeekTo,
        musicName = musicName,
        settings = settings,
        advanced = advancedMode,
        onSettingsChange = { changed ->
            history.record(settings, System.currentTimeMillis()); historyTick++
            onSettingsChange(changed)
        },
        canUndo = history.canUndo,
        canRedo = history.canRedo,
        onUndo = { history.undo(settings)?.let { historyTick++; onSettingsChange(it) } },
        onRedo = { history.redo(settings)?.let { historyTick++; onSettingsChange(it) } },
        onStyles = { showStyles = true },
        onAdvancedChange = { adv ->
            advancedMode = adv
            editorPreferences.edit().putBoolean("advanced", adv).apply()
        },
        onPickLogo = ctx.onPickLogo,
        onImportViz = ctx.onImportViz,
        onPickNameArt = ctx.onPickNameArt,
        onPickBackground = ctx.onPickBackground
    ))
    if (importMessage.isNotEmpty()) {
        Text(importMessage, fontSize = 12.sp,
            color = if (importMessage.startsWith("Importação não"))
                EternoColors.Error else Accent)
    }
}

@Composable
internal fun EditorProjectTab(ctx: EditorTabContext) {
    val settings = ctx.settings
    val onSettingsChange = ctx.onSettingsChange
    val onSave = ctx.onSave
    var selectedTab by ctx.selectedTabState
    var advancedMode by ctx.advancedModeState
    var savedMessage by ctx.savedMessageState
    StudioTitle("Projeto", "Salvar, desempenho e ajustes de renderização.")
    StudioLabel("ÁREA DE TRABALHO")
    Hint("Cores, identidade, imagens e efeitos ficam em Personalizar. " +
        "Os templates estão em Criar. Aqui permanecem somente as " +
        "preferências técnicas e as opções do projeto.")
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        OutlinedButton(onClick = { selectedTab = 6 }) {
            Text("Personalizar", fontSize = 12.sp)
        }
        OutlinedButton(onClick = { selectedTab = 0 }) {
            Text("Explorar bases", fontSize = 12.sp)
        }
    }
    Spacer(Modifier.height(14.dp))
    if (advancedMode) {
    StudioLabel("GPU LAB — EXPERIMENTAL")
    StudioSwitch(
        "Motor gráfico GPU",
        "Prévia com OpenGL ES 3.0, shaders e bloom em duas passagens. Desative para voltar ao Canvas 4.1.",
        settings.gpuPreviewEnabled
    ) { onSettingsChange(settings.copy(gpuPreviewEnabled = it)) }
    StudioSwitch(
        "Mostrar diagnóstico",
        "FPS, intervalo real entre quadros (p50/p95), travadas, memória e tempo de CPU.",
        settings.showPerformanceHud
    ) { onSettingsChange(settings.copy(showPerformanceHud = it)) }
    OutlinedButton(onClick = {
        if (!settings.showPerformanceHud)
            onSettingsChange(settings.copy(showPerformanceHud = true))
        EffectCostMeter.requested = true
    }) { Text("Medir custo de cada efeito (3 s)") }
    Hint("Feline e Phonk Pulse: mede bars, brilho, fundo, composição, FX do Reborn e câmera, e mostra no diagnóstico. É uma estimativa; durante a medição a prévia fica um pouco mais lenta. O FX em 0,0 ms significa que ele não está rodando (distorção, glitch e brasas desligados).")
    Hint("BeatSync sincroniza barras, graves, kicks e câmera offline no GPU. No modo Canvas, algumas respostas ainda são aproximadas. Para exportar MP4, toque no ícone ↥ no topo do Studio.")
    Spacer(Modifier.height(14.dp))
    StudioLabel("RENDERIZAÇÃO")
    RenderQuality.values().forEach { option ->
        StudioSwitch(option.label,
            when (option) {
                RenderQuality.ECO -> "30 FPS · até 64 elementos · efeitos simplificados"
                RenderQuality.BALANCED -> "30 FPS · até 112 elementos · FX completos"
                RenderQuality.HIGH -> "Até 60 FPS · até 192 elementos · FX completos"
            },
            settings.quality == option
        ) { checked ->
            if (checked) onSettingsChange(settings.copy(quality = option))
        }
    }
    Hint("Se o app engasgar, use Equilibrado ou Econômico. A quantidade de elementos escolhida fica salva; o limite afeta apenas a prévia no perfil selecionado.")
    }
    Spacer(Modifier.height(14.dp))
    Button(
        onClick = {
            savedMessage = if (onSave()) "Visual salvo neste aparelho."
                else "Não foi possível salvar."
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent)
    ) {
        Text("Salvar meu visual", color = Ink, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = {
            onSettingsChange(VisualizerSettings())
            savedMessage = "Configurações restauradas. Salve para manter."
        },
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, Line)
    ) {
        Text("Restaurar padrão", color = Secondary)
    }
    if (savedMessage.isNotEmpty()) {
        Text(savedMessage, modifier = Modifier.padding(top = 8.dp),
            color = Accent, fontSize = 11.sp)
    }
    Spacer(Modifier.height(6.dp))
    Hint("Os projetos são organizados no Creative Workspace. Salvar também atualiza a biblioteca. Para exportar em MP4, toque em ↥ no canto superior direito.")
}

/** Block 62: header state/actions in one holder (see EditorTabContext). */
internal class EditorHeaderContext(
    val projectName: String,
    val settings: VisualizerSettings,
    val durationMs: Long,
    val onBack: () -> Unit,
    val savedMessageState: MutableState<String>,
    val onSave: () -> Boolean,
    val editorHaptics: com.eterno.visualizer.ui.theme.EternoHapticsHandle,
    val onExportClick: () -> Unit,
    val showDisplayMenuState: MutableState<Boolean>,
    val advancedModeState: MutableState<Boolean>,
    val editorPreferences: SharedPreferences,
    val editingFocus: Boolean,
    val onPanelHeight: (EditorPanelHeight) -> Unit,
    val onFullscreen: () -> Unit,
    val selectedTabState: MutableIntState,
    val previewLayoutState: MutableState<ExportLayout>
)

@Composable
internal fun EditorHeader(ctx: EditorHeaderContext) {
    val projectName = ctx.projectName
    val settings = ctx.settings
    val durationMs = ctx.durationMs
    val onBack = ctx.onBack
    var savedMessage by ctx.savedMessageState
    val onSave = ctx.onSave
    val editorHaptics = ctx.editorHaptics
    var showDisplayMenu by ctx.showDisplayMenuState
    var advancedMode by ctx.advancedModeState
    val editorPreferences = ctx.editorPreferences
    val editingFocus = ctx.editingFocus
    var selectedTab by ctx.selectedTabState
    var previewLayout by ctx.previewLayoutState
Row(
    modifier = Modifier.fillMaxWidth().height(58.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(7.dp)
) {
    TextButton(
        onClick = onBack,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
    ) {
        androidx.compose.material3.Icon(com.eterno.visualizer.ui.theme.EternoIcons.Back,
            contentDescription = "Voltar", tint = TextColor, modifier = Modifier.size(24.dp))
    }
    // Redesign: the project is the title; the brand stays on Início.
    Column(Modifier.weight(1f)) {
        Text(projectName, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextColor,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        val kind = if (settings.scene == StudioScene.LYRICS) "Lyrics" else "Spectrum"
        Text(if (durationMs > 0L) kind + " · " + StudioTransportLogic.clock(durationMs) else kind,
            fontSize = 11.sp, color = Secondary)
    }
    StudioHeaderAction(
        if (savedMessage == "Visual salvo neste aparelho.") "Salvo" else "Salvar",
        highlighted = false,
        icon = if (savedMessage == "Visual salvo neste aparelho.") com.eterno.visualizer.ui.theme.EternoIcons.Check
            else com.eterno.visualizer.ui.theme.EternoIcons.Save
    ) {
        val ok = onSave()
        if (ok) editorHaptics.confirm() else editorHaptics.reject()
        savedMessage = if (ok) "Visual salvo neste aparelho."
            else "Não foi possível salvar."
    }
    StudioHeaderAction("Exportar", highlighted = true,
        icon = com.eterno.visualizer.ui.theme.EternoIcons.Share) { ctx.onExportClick() }
    Box {
        TextButton(onClick = { showDisplayMenu = true }) {
            androidx.compose.material3.Icon(com.eterno.visualizer.ui.theme.EternoIcons.More,
                contentDescription = "Mais opções", tint = TextColor)
        }
        DropdownMenu(expanded = showDisplayMenu,
            onDismissRequest = { showDisplayMenu = false }) {
            DropdownMenuItem(
                text = { Text(if (advancedMode) "Modo Simples" else "Modo Avançado") },
                onClick = {
                    advancedMode = !advancedMode
                    editorPreferences.edit().putBoolean("advanced",advancedMode).apply()
                    showDisplayMenu = false
                })
            DropdownMenuItem(
                text = { Text(if (editingFocus) "Dar espaço à prévia"
                              else "Dar espaço às ferramentas") },
                onClick = {
                    ctx.onPanelHeight(if (ctx.editingFocus) EditorPanelHeight.MEDIUM else EditorPanelHeight.FULL)
                    showDisplayMenu = false
                })
            DropdownMenuItem(text = { Text("Prévia em tela cheia") },
                onClick = { ctx.onFullscreen(); showDisplayMenu = false })
            DropdownMenuItem(text = { Text("Camadas clássicas") },
                onClick = { selectedTab = 4; showDisplayMenu = false })
            HorizontalDivider()
            listOf("Vertical · 9:16" to ExportLayout.PORTRAIT,
                "Quadrado · 1:1" to ExportLayout.SQUARE,
                "Horizontal · 16:9" to ExportLayout.LANDSCAPE).forEach { (name,layout) ->
                DropdownMenuItem(
                    text = { Text(if (previewLayout == layout) "✓ $name" else name) },
                    onClick = {
                        previewLayout = layout
                        editorPreferences.edit().putString("previewLayout",layout.name).apply()
                        showDisplayMenu = false
                    })
            }
        }
    }
}
if (savedMessage == "Não foi possível salvar.") {
    Text(savedMessage, color = EternoColors.Error, fontSize = 11.sp)
}
}

/** Block 62: preview box state in one holder (see EditorTabContext). */
internal class EditorPreviewContext(
    val modifier: Modifier,
    val previewLayout: ExportLayout,
    val editingFocus: Boolean,
    val levelsFlow: StateFlow<List<Float>>,
    val settings: VisualizerSettings,
    val beatSync: BeatSyncBridge,
    val suspendPreview: Boolean,
    val loopMs: LongRange?,
    val safeZone: SafeZones.Platform,
    val advancedMode: Boolean,
    val onFullscreen: () -> Unit
)

@Composable
internal fun EditorPreviewBox(ctx: EditorPreviewContext) {
BoxWithConstraints(
    modifier = ctx.modifier,
    contentAlignment = Alignment.Center
) {
    // Match the actual vertical export canvas rather than squeezing it into 1:1.
    val ratio = when (ctx.previewLayout) {
        ExportLayout.PORTRAIT -> 9f / 16f
        ExportLayout.SQUARE -> 1f
        ExportLayout.LANDSCAPE -> 16f / 9f
    }
    val previewWidth = maxWidth.coerceAtMost(maxHeight * ratio)
    val previewHeight = previewWidth / ratio
    val showStatus = StudioPreviewPresentation.showStatus(
        ctx.editingFocus, previewWidth.value, previewHeight.value
    )
    val showFullscreen = StudioPreviewPresentation.showFullscreenShortcut(
        ctx.editingFocus, previewWidth.value, previewHeight.value
    )
    Box(
        modifier = Modifier.width(previewWidth).height(previewHeight)
            .clip(RoundedCornerShape(20.dp))
            .background(EditorPanel)
            .border(
                BorderStroke(1.dp, Line.copy(alpha = .65f)),
                RoundedCornerShape(20.dp)
            )
    ) {
        StudioPreview(
            modifier = Modifier.fillMaxSize(), levelsFlow = ctx.levelsFlow,
            settings = ctx.settings, beatSync = ctx.beatSync,
            suspendPreview = ctx.suspendPreview, loopMs = ctx.loopMs, safeZone = ctx.safeZone
        )
        // In Tools focus, no metadata or buttons cover the tiny 9:16 preview.
        // Fullscreen stays available in the editor's permanent toolbar.
        if (showStatus || showFullscreen) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Engine badge is developer info: only in advanced mode.
                if (showStatus && ctx.advancedMode) {
                    Surface(
                        color = EternoColors.Overlay,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text("Ao vivo", color = EternoColors.Live,
                                fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(if (ctx.settings.gpuPreviewEnabled || ctx.settings.scene == StudioScene.LYRICS) "GPU 3.0" else "CANVAS",
                                color = Secondary, fontSize = 8.sp)
                        }
                    }
                } else Spacer(Modifier.width(1.dp))
                if (showFullscreen) {
                    Surface(
                        modifier = Modifier.clickable { ctx.onFullscreen() },
                        color = EternoColors.Overlay,
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, Line)
                    ) {
                        Text("⛶", modifier = Modifier.padding(
                            horizontal = 10.dp, vertical = 6.dp
                        ), color = TextColor, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
}

@Composable
internal fun EditorFullscreenPreview(ctx: EditorPreviewContext, onClose: () -> Unit) {
Box(Modifier.fillMaxSize().background(Ink)) {
    StudioPreview(modifier = Modifier.fillMaxSize(), levelsFlow = ctx.levelsFlow, settings = ctx.settings,
        beatSync = ctx.beatSync, suspendPreview = ctx.suspendPreview, loopMs = ctx.loopMs, safeZone = ctx.safeZone)
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("Tela cheia", color = TextColor, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                fontFamily = com.eterno.visualizer.ui.theme.EternoFonts.Display)
            Text("Prévia sem controles", color = Secondary, fontSize = 11.sp)
        }
        OutlinedButton(onClick = onClose,
            border = BorderStroke(1.dp, Line)) {
            Text("Fechar prévia", color = TextColor, fontSize = 12.sp)
        }
    }
}
}

/** Block 62: the export route, split out of the giant editor method. */
@Composable
internal fun EditorExportRoute(
    args: VisualizerEditorArgs,
    context: Context,
    onClose: () -> Unit
) {
    val durationMs = args.durationMs
    val settings = args.settings
    val beatSyncStatus = args.beatSyncStatus
    val exportStatus = args.exportStatus
    val onCancelExport = args.onCancelExport
    val onExport = args.onExport
    val musicName = args.musicName
    val exportedUri = args.exportedUri
    val onBatchExport = args.onBatchExport
    val onMomentsExport = args.onMomentsExport
    val beatSync = args.beatSync
    val musicUri = args.musicUri
    val positionMs = args.positionMs
EternoExportScreen(durationMs=durationMs,settings=settings,
    beatSyncReady=beatSyncStatus.phase==BeatSyncPhase.READY,
    status=exportStatus,
    onDismiss=onClose,
    onCancel=onCancelExport,onExport=onExport,
    musicName=musicName,
    exportedUri=exportedUri,
    onBatchExport=onBatchExport,
    onMomentsExport=onMomentsExport,
    dropWindow={ clip -> beatSync.dropWindowMs(durationMs, clip) },
    quickPreview=musicUri?.takeIf { beatSync.hasTimeline() }?.let { music ->
        { opts, progress -> QuickPreview.render(context, music, settings, beatSync, opts, progress) } },
    thumbnail=if (settings.isCoverStage) { uri, opts ->
        CoverThumbnail.render(context, uri, settings, beatSync, opts, positionMs, musicName) } else null,
    thumbnailName=CoverThumbnail.fileName(settings, musicName))
}
