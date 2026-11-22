package com.eterno.visualizer

/**
 * "Seguir a música": escreve keyframes de verdade nos quatro impactos, um por seção do
 * mapa da música. Build sobe, drop fica no talo, quebra e final baixam.
 *
 * São chaves comuns do `Automation` — a mesma curva que o criador edita à mão — então o
 * resultado aparece na prévia e no MP4 (o renderer resolve por tempo de mídia), pode ser
 * ajustado losango por losango e desfeito com o desfazer do editor.
 */
internal object SongChoreography {
    /** Os quatro parâmetros que o macro dos impactos também move. */
    val PARAMS: List<AnimatableParam> = listOf(
        AnimatableParam.STACK_SHAKE,
        AnimatableParam.STACK_ZOOM,
        AnimatableParam.STACK_SPLIT,
        AnimatableParam.STACK_BLUR
    )

    const val INTRO = .55f
    const val GROOVE = 1f
    const val BUILD_FROM = 1.05f
    const val BUILD_TO = 1.65f
    const val DROP = 1.92f
    const val BREAK = .6f
    const val OUTRO = .45f

    fun startLevel(kind: SongSection): Float = when (kind) {
        SongSection.INTRO -> INTRO
        SongSection.GROOVE -> GROOVE
        SongSection.BUILD -> BUILD_FROM
        SongSection.DROP -> DROP
        SongSection.BREAK -> BREAK
        SongSection.OUTRO -> OUTRO
    }

    /**
     * Each section holds its level from start to end, so a drop stays at the top for the
     * whole drop instead of sliding down to the next section. Only the build ramps, from
     * its start to one millisecond before the drop.
     *
     * Times are song milliseconds, exactly like the editor timeline.
     */
    fun keys(sections: List<SongSectionSpan>): List<ParamKey> {
        if (sections.isEmpty()) return emptyList()
        val out = ArrayList<ParamKey>(sections.size * 2 + 2)
        if (sections.first().startUs > 0L) {
            out.add(ParamKey(0L, startLevel(sections.first().kind)))
        }
        sections.forEach { span ->
            val startMs = (span.startUs / 1000L).coerceAtLeast(0L)
            val endMs = (span.endUs / 1000L).coerceAtLeast(0L)
            val start = startLevel(span.kind)
            out.add(ParamKey(startMs, start))
            val ramp = span.kind == SongSection.BUILD && endMs - startMs > 250L
            // Hold the section's level until its last millisecond; the next section then
            // steps to its own level exactly on the boundary.
            val holdMs = endMs - 1L
            if (holdMs > startMs) out.add(ParamKey(holdMs, if (ramp) BUILD_TO else start))
        }
        // 0..2 is the sliders' own range; a map from a weird analysis must not escape it.
        return out
            .map { it.copy(value = it.value.coerceIn(0f, EffectStack.MAX_LEVEL)) }
            .sortedBy { it.timeMs }
            .fold(ArrayList<ParamKey>(out.size)) { acc, key ->
                val last = acc.lastOrNull()
                if (last != null && last.timeMs == key.timeMs) acc[acc.lastIndex] = key else acc.add(key)
                acc
            }
    }

    /** Settings with the choreography written into the four impact tracks (other tracks kept). */
    fun apply(settings: VisualizerSettings, sections: List<SongSectionSpan>): VisualizerSettings {
        val keys = keys(sections)
        if (keys.isEmpty()) return settings
        var automation = settings.automation
        PARAMS.forEach { p -> automation = automation + (p.id to keys) }
        return settings.copy(automation = automation)
    }
}
