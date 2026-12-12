package com.eterno.visualizer

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/**
 * 1.45.0: "Calibrar com toques". The user taps the big pad on every kick heard; the
 * measured delay is offered for the selected output route. Preview only.
 */
@Composable
internal fun TapCalibrationCard(
    bridge: BeatSyncBridge,
    ready: Boolean,
    isPlaying: Boolean,
    route: BeatSyncOutputRoute,
    routeLabel: String,
    currentMs: Int,
    onPlay: () -> Unit,
    onApply: (Int) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val taps = remember { mutableStateListOf<Long>() }
    var result by remember { mutableStateOf<TapCalibration.Result?>(null) }
    var pulse by remember { mutableStateOf(0) }
    // A new route or song invalidates taps in progress.
    LaunchedEffect(route, ready) { taps.clear(); result = null }

    fun finish() {
        val timeline = bridge.editedTimeline()
        val refs = if (timeline == null) LongArray(0) else TapCalibration.references(
            timeline.kickTimesUs, timeline.kickStrengths, timeline.rhythm.beatGridUs)
        result = TapCalibration.estimate(taps.toLongArray(), refs, TapCalibration.priorMs(route))
    }

    Surface(color = EternoColors.Card, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EternoColors.Divider), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Calibrar com toques", color = EternoColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("Mede o atraso do som em: $routeLabel", color = EternoColors.Muted, fontSize = 11.sp)
                }
                TextButton(onClick = { open = !open; taps.clear(); result = null }) {
                    Text(if (open) "Fechar" else "Começar", color = EternoColors.AccentSoft)
                }
            }
            if (!open) return@Column
            when {
                !ready -> Text("Espere a análise da música terminar.", color = EternoColors.Muted, fontSize = 12.sp)
                !isPlaying -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Dê play numa parte com kick forte e constante.", color = EternoColors.Muted,
                        fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = onPlay) { Text("▶ Reproduzir", color = EternoColors.AccentSoft) }
                }
                else -> {
                    Text("Toque no quadrado a cada kick que você OUVIR (não olhe a tela). " +
                        "${TapCalibration.TARGET_TAPS + TapCalibration.WARMUP_TAPS} toques.",
                        color = EternoColors.Muted, fontSize = 12.sp)
                    val done = taps.size >= TapCalibration.TARGET_TAPS + TapCalibration.WARMUP_TAPS
                    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (pulse % 2 == 1) EternoColors.Selected else EternoColors.Elevated)
                        .semantics { contentDescription = "Área de toque da calibração" }
                        .pointerInput(route) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                // The touch's own time, moved onto the nanoTime base the player clock uses.
                                val lagNs = (SystemClock.uptimeMillis() - down.uptimeMillis).coerceAtLeast(0L) * 1_000_000L
                                val heard = bridge.heardUsAt(System.nanoTime() - lagNs)
                                if (heard != PlaybackClock.NO_TIME &&
                                    taps.size < TapCalibration.TARGET_TAPS + TapCalibration.WARMUP_TAPS) {
                                    taps.add(heard)
                                    pulse++
                                    if (taps.size == TapCalibration.TARGET_TAPS + TapCalibration.WARMUP_TAPS) finish()
                                }
                            }
                        },
                        contentAlignment = Alignment.Center) {
                        Text(if (done) "Pronto" else "${taps.size} / ${TapCalibration.TARGET_TAPS + TapCalibration.WARMUP_TAPS}",
                            color = EternoColors.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    }
                }
            }
            when (val r = result) {
                is TapCalibration.Result.Offset -> {
                    Text("Atraso medido: ${if (r.ms > 0) "+" else ""}${r.ms} ms (variação ±${r.spreadMs} ms). " +
                        "Agora: ${if (currentMs > 0) "+" else ""}$currentMs ms.", color = EternoColors.Text, fontSize = 13.sp)
                    Row {
                        TextButton(onClick = { onApply(r.ms); open = false; taps.clear(); result = null }) {
                            Text("Usar ${if (r.ms > 0) "+" else ""}${r.ms} ms", color = EternoColors.Accent, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = { taps.clear(); result = null }) { Text("Refazer", color = EternoColors.AccentSoft) }
                    }
                }
                is TapCalibration.Result.Unsteady, is TapCalibration.Result.NeedMore -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Os toques não seguiram o kick com firmeza. Tente de novo numa parte com kick constante.",
                        color = EternoColors.Caution, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { taps.clear(); result = null }) { Text("Refazer", color = EternoColors.AccentSoft) }
                }
                TapCalibration.Result.NoBeats -> Text("Esta música não tem kicks firmes para calibrar. Use o ajuste manual.",
                    color = EternoColors.Caution, fontSize = 12.sp)
                null -> {}
            }
        }
    }
}
