package com.eterno.visualizer

import org.json.JSONObject

/**
 * E2 (spec do painel): o editor reabre na aba, no modo (Simples/Avançado) e na altura
 * do painel em que o criador deixou aquele projeto.
 *
 * Isto é preferência de interface, não dado do projeto: não entra no MP4, no histórico
 * de desfazer, nos arquivos `.viz` nem no snapshot salvo. Projeto sem nada guardado
 * continua usando a preferência do aparelho, exatamente como antes.
 */
internal data class EditorLayout(
    val tab: Int,
    val advanced: Boolean,
    val height: EditorPanelHeight
) {
    companion object {
        /** 0 Criar · 1 Áudio · 2/3 redirecionam para 6 · 4 Camadas · 5 Projeto · 6 Personalizar · 7 Composições */
        const val MAX_TAB = 7

        fun sanitize(tab: Int, advanced: Boolean, height: EditorPanelHeight): EditorLayout =
            EditorLayout(tab.coerceIn(0, MAX_TAB), advanced, height)
    }
}

internal object EditorLayoutMemory {
    /** Teto defensivo: a biblioteca guarda no máximo 60 projetos. */
    private const val MAX_ENTRIES = 80

    /** Ordem de gravação de cada entrada, para o descarte ser sempre o mais antigo. */
    private class Entry(val layout: EditorLayout, val seq: Long)

    private fun decode(entry: JSONObject?): Entry? {
        entry ?: return null
        val height = EditorPanelHeight.values()
            .firstOrNull { it.name == entry.optString("height") } ?: EditorPanelHeight.MEDIUM
        val layout = EditorLayout.sanitize(
            entry.optInt("tab", 0), entry.optBoolean("advanced", false), height)
        return Entry(layout, entry.optLong("seq", 0L))
    }

    /** O layout guardado para [projectId], ou null quando este projeto não tem nenhum. */
    fun read(raw: String?, projectId: String?): EditorLayout? {
        val id = projectId?.takeIf { it.isNotBlank() } ?: return null
        if (raw.isNullOrBlank()) return null
        val map = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return decode(map.optJSONObject(id))?.layout
    }

    /** Grava [layout] para [projectId] e devolve o mapa inteiro, pronto para as preferências. */
    fun write(raw: String?, projectId: String?, layout: EditorLayout): String {
        val id = projectId?.takeIf { it.isNotBlank() } ?: return raw ?: ""
        val entries = HashMap<String, Entry>()
        if (!raw.isNullOrBlank()) {
            val map = runCatching { JSONObject(raw) }.getOrNull()
            if (map != null) {
                for (key in map.keys()) decode(map.optJSONObject(key))?.let { entries[key] = it }
            }
        }
        val nextSeq = (entries.values.maxOfOrNull { it.seq } ?: 0L) + 1L
        entries[id] = Entry(EditorLayout.sanitize(layout.tab, layout.advanced, layout.height), nextSeq)
        while (entries.size > MAX_ENTRIES) {
            entries.entries.minByOrNull { it.value.seq }?.let { entries.remove(it.key) }
        }
        return JSONObject().apply {
            entries.forEach { (key, value) ->
                put(key, JSONObject().apply {
                    put("tab", value.layout.tab)
                    put("advanced", value.layout.advanced)
                    put("height", value.layout.height.name)
                    put("seq", value.seq)
                })
            }
        }.toString()
    }
}
