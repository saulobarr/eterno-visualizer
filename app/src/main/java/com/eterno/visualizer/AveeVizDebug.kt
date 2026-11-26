package com.eterno.visualizer

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Native .viz diagnostics; intentionally *never* modifies imported scene JSON.
 * Request IDs let the GL thread sample one real frame without a permanent
 * glReadPixels stall. Preview/MP4 normally do not collect frame stats.
 */
internal enum class AveeVizDebugMode(val label: String) {
    NORMAL("Original (sem alterações)"),
    NO_DARK_OVERLAYS("Ignorar discos pretos grandes"),
    NO_MASKS("Ocultar imagens com máscara"),
    BYPASS_FX("Ignorar Blur / RGB / Motion FX"),
    NO_VIGNETTES("Ignorar vinhetas"),
    NEUTRAL_TINT("Remover tonalização de imagens"),
    FORCE_BEAT_COLOR_TO("Forçar ColorTo nas imagens com Beat"),
    SOURCE_RECONSTRUCTION("Recriar visual com camadas originais");

    companion object {
        fun of(index: Int): AveeVizDebugMode =
            entries.getOrElse(index) { NORMAL }
    }
}

/** Reversible per-renderer overrides; never touch scene.json or edit snapshots. */
internal object AveeVizDebugRules {
    /** Skips TrackPosition-animated full-screen dark intro curtains while preserving original .viz JSON. */
    @Volatile var skipIntroCurtain: Boolean = true

    fun isLargeDarkOverlay(node: AveeGraphNode): Boolean {
        val source = node.propertyValue("customImage").orEmpty()
        if (source != "internalres:particle_circle_blur4") return false
        val lightness = AveeVizAnimation.pair(node.propertyValue("Color"), 0f, 0f)
        val values = node.propertyValue("Color").orEmpty()
            .trim().split(Regex("\\s+"))
        val l = values.getOrNull(2)?.toFloatOrNull() ?: 1f
        val s = AveeVizAnimation.pair(node.propertyValue("scale"), 1f, 1f)
        return l <= .04f && maxOf(s[0], s[1]) >= 1.8f &&
            lightness.all { it.isFinite() }
    }

    fun isIntroDarkCurtain(node: AveeGraphNode): Boolean {
        if (!isLargeDarkOverlay(node)) return false
        val measureWhat = node.rawProperty("MeasurePos")
            ?.optJSONObject("measureWhat")?.optString("v")
        return measureWhat == "TrackPosition"
    }

    fun skipImage(
        node: AveeGraphNode,
        mode: AveeVizDebugMode,
        suppressIntroCurtain: Boolean = skipIntroCurtain
    ): Boolean {
        val source = node.propertyValue("customImage").orEmpty()
        // Do NOT simply unmask the Image: a masked black fullscreen overlay
        // would become opaque, faking an even darker scene. Suppress only
        // mask-dependent Image layers in this reversible diagnostic mode.
        if (mode == AveeVizDebugMode.NO_MASKS &&
            !node.propertyValue("MaskImage").isNullOrBlank()) return true
        if (mode == AveeVizDebugMode.NO_VIGNETTES &&
            source == "internalres:vignette80") return true
        if (suppressIntroCurtain && isIntroDarkCurtain(node)) return true
        if (mode != AveeVizDebugMode.NO_DARK_OVERLAYS) return false
        return isLargeDarkOverlay(node)
    }

    fun ignoreMask(mode: AveeVizDebugMode): Boolean =
        mode==AveeVizDebugMode.NO_MASKS
    fun bypassFx(mode: AveeVizDebugMode): Boolean =
        mode==AveeVizDebugMode.BYPASS_FX
    fun neutralTint(mode: AveeVizDebugMode): Boolean =
        mode==AveeVizDebugMode.NEUTRAL_TINT
    fun forceBeatColorTo(mode: AveeVizDebugMode): Boolean =
        mode==AveeVizDebugMode.FORCE_BEAT_COLOR_TO
}

internal data class AveeVizPassStats(
    val composition: Int,
    val meanLuminance: Float,
    val peakLuminance: Float,
    val meanAlpha: Float,
    val peakAlpha: Float,
    val brightCoverage: Float,
    val visibleAlphaCoverage: Float
) {
    val likelyBlack: Boolean get() =
        peakLuminance < .015f || brightCoverage < .005f
    fun description(): String {
        fun pct(x: Float): String = "${(x * 100f).toInt()}%"
        return "C${composition + 1}: brilho médio " +
            pct(meanLuminance) + " · pico " + pct(peakLuminance) +
            " · alfa " + pct(meanAlpha) +
            " · visível " + pct(brightCoverage) +
            if (likelyBlack) " · ESCURA" else ""
    }
}

internal data class AveeVizFrameSnapshot(
    val scenePath: String,
    val selectedComposition: Int,
    val mode: AveeVizDebugMode,
    val timeSeconds: Float,
    val stats: List<AveeVizPassStats>,
    val problems: List<String>
) {
    fun asText(): String = buildString {
        appendLine("ETERNO STUDIO — GPU FRAME INSPECTOR")
        appendLine("Composição selecionada: ${selectedComposition+1}")
        appendLine("Modo: ${mode.label}")
        appendLine("Tempo da música: ${timeSeconds.toInt()}s")
        appendLine("Ordem de renderização: ${stats.joinToString(" → ") { "C${it.composition+1}" }}")
        appendLine("Brilho e transparência medidos após os passes:")
        if(stats.isEmpty())appendLine("Nenhum FBO foi analisado")
        stats.forEach { appendLine(it.description()) }
        if(problems.isNotEmpty()) {
            appendLine("AVISOS:")
            problems.forEach { appendLine(it) }
        }
        appendLine("Valores são amostras de 16x16 pixels GPU (não uma confirmação de fidelidade).")
    }
    val emptyCount: Int get() = stats.count { it.likelyBlack }
    val biggestDrop: Pair<Int,Int>? get() {
        if(stats.size < 2) return null
        val first=stats.firstOrNull { it.peakLuminance >= .025f } ?: return null
        val last=stats.lastOrNull() ?: return null
        if(last.peakLuminance < .015f && first.composition != last.composition)
            return first.composition to last.composition
        return null
    }
}

internal object AveeVizDebugStore {
    private val nextId=AtomicInteger(0)
    val snapshot=MutableStateFlow<AveeVizFrameSnapshot?>(null)
    fun request(): Int {
        snapshot.value=null
        return nextId.incrementAndGet()
    }
    fun currentRequest(): Int = nextId.get()
    fun publish(value: AveeVizFrameSnapshot) { snapshot.value=value }
}
