package com.eterno.visualizer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.ui.theme.EternoColors

/** One colour per part, so the same map reads the same everywhere. */
internal fun SongSection.color(): Color = when (this) {
    SongSection.INTRO -> EternoColors.Muted
    SongSection.GROOVE -> EternoColors.Accent
    SongSection.BUILD -> EternoColors.Warning
    SongSection.DROP -> EternoColors.Live
    SongSection.BREAK -> EternoColors.Caution
    SongSection.OUTRO -> EternoColors.Success
}

internal fun clockLabel(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}

/**
 * The song map: intro, base, build, drop, quebra and final as coloured spans over the
 * energy curve of the whole track. Tap anywhere to jump there — a drop is one thumb away
 * instead of a scrub hunt.
 *
 * Read-only by design: it never changes the analysis, so preview and MP4 keep matching.
 */
@Composable
internal fun SongMapCard(
    bridge: BeatSyncBridge,
    ready: Boolean,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    settings: VisualizerSettings,
    onSettingsChange: (VisualizerSettings) -> Unit,
) {
    val timeline = remember(ready) { bridge.detectedTimeline() }
    val sections = remember(timeline) { timeline?.let { SongStructure.from(it) } ?: emptyList() }
    val energy = remember(timeline) {
        val t = timeline
        if (t == null) FloatArray(0)
        else if (t.intensity.size == t.timesUs.size) t.intensity else t.bass
    }
    val grid = remember(timeline) { timeline?.rhythm?.beatGridUs ?: LongArray(0) }

    Surface(
        color = EternoColors.Card,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, EternoColors.Divider),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("Mapa da música", color = EternoColors.Text, fontSize = 22.sp,
                fontWeight = FontWeight.Bold, lineHeight = 28.sp)
            val firstDrop = sections.firstOrNull { it.kind == SongSection.DROP }
            Text(
                when {
                    !ready || timeline == null -> "Escolha uma música e espere a análise"
                    sections.isEmpty() -> "Esta música ainda não tem partes reconhecíveis"
                    else -> buildString {
                        append("${sections.size} partes")
                        firstDrop?.let { append(" · primeiro drop em ${clockLabel(it.startUs / 1000L)}") }
                        append(" · toque para pular")
                    }
                },
                color = EternoColors.Muted, fontSize = 11.sp
            )
            if (!ready || timeline == null || sections.isEmpty() || durationMs <= 0L) return@Column

            val durationUs = durationMs * 1000L
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().height(76.dp)
                .semantics {
                    contentDescription = "Mapa da música. Toque numa parte para pular até o começo dela."
                }
                .pointerInput(durationUs, sections.size) {
                    detectTapGestures { p ->
                        val us = (p.x / size.width * durationUs).toLong().coerceIn(0L, durationUs)
                        val snap = KickEditorLogic.snap(us, grid, fine = false)
                        onSeekTo((snap / 1000L).coerceIn(0L, durationMs))
                    }
                }) {
                val w = size.width
                val h = size.height

                // Part bands fill the whole strip: the colour is the label.
                sections.forEach { span ->
                    val x0 = (span.startUs.toDouble() / durationUs * w).toFloat()
                    val x1 = (span.endUs.toDouble() / durationUs * w).toFloat()
                    drawRect(
                        color = span.kind.color().copy(alpha = .22f),
                        topLeft = Offset(x0, 0f),
                        size = Size((x1 - x0).coerceAtLeast(1f), h)
                    )
                    drawRect(
                        color = span.kind.color().copy(alpha = .75f),
                        topLeft = Offset(x0, h - 3f),
                        size = Size((x1 - x0).coerceAtLeast(1f), 3f)
                    )
                }

                // Energy curve over the bands.
                if (energy.isNotEmpty()) {
                    val path = Path()
                    val n = energy.size
                    for (i in 0 until n) {
                        val x = i.toFloat() / (n - 1).coerceAtLeast(1) * w
                        val y = h - 6f - energy[i].coerceIn(0f, 1f) * (h - 14f)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, EternoColors.Text.copy(alpha = .55f))
                }

                // Playhead.
                val playX = (positionMs.toDouble() / durationMs * w).toFloat()
                drawRect(color = EternoColors.Text, topLeft = Offset(playX - 1f, 0f), size = Size(2f, h))
            }

            // The map is also a script: one tap writes real keyframes on the four impacts.
            val following = SongChoreography.PARAMS.all { p ->
                settings.automation[p.id]?.size == SongChoreography.keys(sections).size
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { onSettingsChange(SongChoreography.apply(settings, sections)) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) { Text("Seguir a música", fontSize = 12.sp) }
                Text(if (following) "já está seguindo o mapa" else "escreve keyframes nos 4 impactos",
                    color = EternoColors.Muted, fontSize = 10.sp)
            }
            Text("Build sobe, drop no talo, quebra baixa. Substitui os keyframes dos quatro " +
                "impactos — dá para ajustar losango por losango ou desfazer.",
                color = EternoColors.Muted, fontSize = 10.sp)

            val present = sections.map { it.kind }.distinct()
            Row(Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                present.take(4).forEach { kind ->
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(7.dp).background(kind.color(), RoundedCornerShape(2.dp)))
                        Text(kind.label, color = EternoColors.Muted, fontSize = 10.sp)
                    }
                }
                if (present.size > 4) {
                    Text("+${present.size - 4}", color = EternoColors.Muted, fontSize = 10.sp)
                }
            }
        }
    }
}
