package com.eterno.visualizer

/**
 * Block 24 (1.24.0): the Shorts / Reels / TikTok safe-zone guide for the Cover Stage.
 * The guide itself is [SafeZoneOverlay] over the preview (never in the MP4); this
 * object says which Cover Stage items sit under the platform's top and bottom bands
 * and moves them out. Item boxes come from the same [CoverStageMath] layout as the
 * renderer; only the text width is estimated (the real one needs the text texture),
 * so the warnings err on the generous side, like [SafeZones].
 */
internal object CoverSafeZones {
    /** Estimated width / height of the rendered texts, used only for the warnings. */
    const val SONG_ASPECT = 3.2f
    const val AUTHOR_ASPECT = 6f
    const val LOGO_ASPECT = 1f

    /** Gap kept from a band edge when moving an item (frame-height units). */
    const val PAD = .015f

    enum class Item(val label: String) {
        COVER("Capa"), SONG("Nome da música"), AUTHOR("Assinatura"), LOGO("Logo"), WAVE("Linha de onda"),
        SUBSCRIBE("Botão Inscreva-se"), TAG("Etiqueta BPM/tom"), TRACKS("Lista de faixas")
    }

    data class Hit(val item: Item, val zones: List<SafeZones.Zone>)

    /**
     * Frame rect (x0, y0, x1, y1 in frame-height units, y up, centre origin) as frame
     * fractions (left, top, right, bottom, y down) for a frame of [aspect] (w/h).
     */
    fun toFrac(r: FloatArray, aspect: Float): FloatArray = floatArrayOf(
        r[0] / aspect + .5f, .5f - r[3], r[2] / aspect + .5f, .5f - r[1])

    /** Boxes (frame units) of the visible items, in [Item] order; null = not shown. */
    fun boxes(c: CoverStageControls, aspect: Float): Map<Item, FloatArray> {
        val out = LinkedHashMap<Item, FloatArray>()
        val player = c.playerOn
        if (c.coverVisible && !player) {
            val s = CoverStageMath.coverSide(c, aspect) * .5f
            val cx = CoverStageMath.coverCenterX(c, aspect)
            val cy = CoverStageMath.coverCenterY(c, aspect)
            val sy = s * c.coverShape.heightFrac
            out[Item.COVER] = floatArrayOf(cx - s, cy - sy, cx + s, cy + sy)
        }
        if (c.songTextEnabled && !player) {
            val r = FloatArray(4)
            CoverStageMath.songRect(c, CoverStageMath.songHeight(c), SONG_ASPECT, aspect, r)
            out[Item.SONG] = r
        }
        if (c.authorEnabled && !player) {
            val r = FloatArray(4)
            CoverStageMath.textRect(c.authorCorner, CoverStageMath.authorHeight(c), c.authorMargin,
                AUTHOR_ASPECT, aspect, r, 0, c.authorOffsetX, c.authorOffsetY)
            out[Item.AUTHOR] = r
        }
        if (c.logoEnabled) {
            val r = FloatArray(4)
            CoverStageMath.textRect(c.logoCorner, CoverLogo.height(c), c.logoMargin, LOGO_ASPECT, aspect, r,
                0, c.logoOffsetX, c.logoOffsetY, CoverLogo.height(c) * .12f + .012f)
            out[Item.LOGO] = r
        }
        if (c.waveLine > 0f) {
            val y = CoverStageMath.waveLineY(c)
            val hw = CoverStageMath.waveLineHalfWidth(c, aspect)
            // The shader's tallest crest: (.010 + .15 * level * ~1.1) * (.35 + .65 * height).
            val hh = .17f * (.35f + .65f * c.waveLineHeight.coerceIn(0f, 1f)) + .01f
            out[Item.WAVE] = floatArrayOf(-hw, y - hh, hw, y + hh)
        }
        if (c.subEnabled) out[Item.SUBSCRIBE] = CoverSubscribe.box(c, aspect)
        if (c.tagEnabled && (c.tagBpm || c.tagKey)) out[Item.TAG] = CoverTags.box(c, aspect)
        if (c.trackEnabled) CoverTrackList.frameBox(c, aspect)?.let { out[Item.TRACKS] = it }
        return out
    }

    /** Full-width bands of [platform] (top tabs, bottom caption); side columns excluded. */
    fun bands(platform: SafeZones.Platform) = platform.zones.filter { it.right - it.left >= .99f }

    /**
     * The items under a top or bottom band of [platform], with the bands over each. The
     * side button column is not counted: a centred stage passes beside it, and the wide
     * items (wave line, name) would always touch it.
     */
    fun check(c: CoverStageControls, platform: SafeZones.Platform, aspect: Float): List<Hit> {
        if (platform == SafeZones.Platform.NONE) return emptyList()
        val bands = bands(platform)
        return boxes(c, aspect).mapNotNull { (item, r) ->
            val f = toFrac(r, aspect)
            val z = bands.filter { it.overlaps(f[0], f[1], f[2], f[3]) }
            if (z.isEmpty()) null else Hit(item, z)
        }
    }

    /**
     * Free vertical span between the full-width top and bottom bands, in frame units
     * (low, high; y up). Side button columns are left alone, as for the lyrics.
     */
    fun freeSpan(platform: SafeZones.Platform): Pair<Float, Float> {
        val top = platform.zones.filter { it.top <= 0f && it.right - it.left >= .99f }.maxOfOrNull { it.bottom } ?: 0f
        val bottom = platform.zones.filter { it.bottom >= 1f && it.right - it.left >= .99f }.minOfOrNull { it.top } ?: 1f
        return (.5f - bottom + PAD) to (.5f - top - PAD)
    }

    /** Bottom y (frame units) that keeps a block of height [h] inside [span], closest to [y0]. */
    private fun clampBlock(y0: Float, h: Float, span: Pair<Float, Float>): Float {
        val (lo, hi) = span
        return if (hi - lo < h) (lo + hi) * .5f - h * .5f else y0.coerceIn(lo, hi - h)
    }

    /**
     * Controls with every item moved, as little as it takes, out of the top and bottom
     * bands of [platform]. Items that follow the cover (beside / below) move with it.
     */
    fun fix(c: CoverStageControls, platform: SafeZones.Platform, aspect: Float): CoverStageControls {
        if (platform == SafeZones.Platform.NONE) return c
        val span = freeSpan(platform)
        var n = c
        val b = boxes(n, aspect)
        b[Item.COVER]?.let { r ->
            val side = r[3] - r[1]
            val y0 = clampBlock(r[1], side, span)
            if (moved(y0, r[1])) n = moveCover(n, aspect, y0 - r[1])
        }
        boxes(n, aspect)[Item.SONG]?.let { r ->
            val h = r[3] - r[1]
            val target = clampBlock(r[1], h, span)
            val follows = n.coverVisible && (n.songPlace == CoverTextPlace.BELOW || n.songPlace == CoverTextPlace.BESIDE)
            if (moved(target, r[1])) n = if (follows) moveCover(n, aspect, target - r[1]) else when (n.songPlace) {
                CoverTextPlace.CORNER -> n.copy(songOffsetY = cornerMove(n.songCorner, n.songOffsetY, target - r[1]))
                CoverTextPlace.CENTER, CoverTextPlace.BELOW, CoverTextPlace.BESIDE -> {
                    val m = .02f + .08f * n.songMargin
                    val room = (.5f - m - h * .5f).coerceAtLeast(1e-4f)
                    if (n.songPlace == CoverTextPlace.CENTER || !n.coverVisible)
                        n.copy(songOffsetY = ((target + h * .5f) / room).coerceIn(-1f, 1f))
                    else n
                }
            }
        }
        boxes(n, aspect)[Item.AUTHOR]?.let { r ->
            val target = clampBlock(r[1], r[3] - r[1], span)
            if (moved(target, r[1])) n = n.copy(authorOffsetY = cornerMove(n.authorCorner, n.authorOffsetY, target - r[1]))
        }
        boxes(n, aspect)[Item.LOGO]?.let { r ->
            val target = clampBlock(r[1], r[3] - r[1], span)
            if (moved(target, r[1])) n = n.copy(logoOffsetY = cornerMove(n.logoCorner, n.logoOffsetY, target - r[1]))
        }
        boxes(n, aspect)[Item.WAVE]?.let { r ->
            val h = r[3] - r[1]
            val y0 = clampBlock(r[1], h, span)
            if (moved(y0, r[1])) n = n.copy(waveLineY = ((y0 + h * .5f) / .42f).coerceIn(-1f, 1f))
        }
        boxes(n, aspect)[Item.SUBSCRIBE]?.let { r ->
            val h = r[3] - r[1]
            val y0 = clampBlock(r[1], h, span)
            if (moved(y0, r[1])) n = n.copy(subY = (.5f - (y0 + h * .5f)).coerceIn(0f, 1f))
        }
        boxes(n, aspect)[Item.TAG]?.let { r ->
            val y0 = clampBlock(r[1], r[3] - r[1], span)
            if (moved(y0, r[1])) {
                // Distance from the tag's own (top or bottom) frame edge to its outer side.
                val edge = if (n.tagCorner.top) .5f - (y0 + (r[3] - r[1])) else y0 + .5f
                n = n.copy(tagOffsetY = CoverTags.pushFor(n, edge))
            }
        }
        boxes(n, aspect)[Item.TRACKS]?.let { r ->
            val y0 = clampBlock(r[1], r[3] - r[1], span)
            if (moved(y0, r[1])) {
                val edge = if (n.trackCorner.top) .5f - (y0 + (r[3] - r[1])) else y0 + .5f
                n = n.copy(trackOffsetY = CoverTrackList.pushFor(edge))
            }
        }
        return n
    }

    /**
     * When moving alone is not enough (the cover with its name is taller than the free
     * strip), shrink the cover and the name by 8% steps, moving after each, until every
     * item clears the bands. Stops at the smallest sizes the sliders allow.
     */
    fun fitByShrinking(c: CoverStageControls, platform: SafeZones.Platform, aspect: Float): CoverStageControls {
        var n = fix(c, platform, aspect)
        var steps = 0
        while (check(n, platform, aspect).isNotEmpty() && steps < 30) {
            val size = (n.coverSize * .92f).coerceAtLeast(CoverStageControls.MIN_COVER)
            val song = (n.songSize * .92f).coerceAtLeast(0f)
            if (size == n.coverSize && song == n.songSize) break
            n = fix(n.copy(coverSize = size, songSize = song), platform, aspect)
            steps++
        }
        return n
    }

    /** Only real moves count, so a second "move" leaves the controls alone. */
    private fun moved(target: Float, now: Float) = kotlin.math.abs(target - now) > 1e-4f

    /** The cover (and whatever follows it) raised or lowered by [dy] frame units. */
    private fun moveCover(c: CoverStageControls, aspect: Float, dy: Float): CoverStageControls {
        val base = CoverStageMath.coverCenterY(c.copy(coverY = 0f), aspect)
        val room = CoverStageMath.coverCenterY(c.copy(coverY = 1f), aspect) - base
        if (room <= 1e-4f) return c
        val cy = CoverStageMath.coverCenterY(c, aspect) + dy
        return c.copy(coverY = ((cy - base) / room).coerceIn(-1f, 1f))
    }

    /** New corner offset after moving the item by [dy] (frame units), kept in the slider's range. */
    private fun cornerMove(corner: CoverCorner, current: Float, dy: Float): Float {
        val range = CoverStageMath.offsetRangeY(corner)
        return (current + dy).coerceIn(range.start, range.endInclusive)
    }

    /** Short warning line for the panel, e.g. "Capa sob Título e canal". */
    fun describe(hit: Hit): String = hit.item.label + " sob " + hit.zones.joinToString(" e ") { it.label }

    /** Frame aspect of the preview layout (w/h). */
    fun aspectOf(portrait: Boolean): Float = if (portrait) 9f / 16f else 16f / 9f
}
