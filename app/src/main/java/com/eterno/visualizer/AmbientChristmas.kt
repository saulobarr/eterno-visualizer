package com.eterno.visualizer

import kotlin.math.PI
import kotlin.math.sin

/**
 * The three Christmas collections (templates 06–08). Every element is a
 * normal, editable layer: users can move, scale, hide, duplicate or delete
 * anything a template places. Sprite coordinates below come from the SVG
 * sources in tools/ambient/art (viewBox sizes in [SVG]).
 */
internal object AmbientChristmas {
    /** viewBox width × height of each bundled sprite's SVG source. */
    val SVG = mapOf(
        "santa" to (800f to 1200f), "tree" to (900f to 1300f), "garland" to (2100f to 360f),
        "fireplace" to (700f to 640f), "candle" to (120f to 300f), "lamp" to (110f to 500f),
        "village_mid" to (1600f to 560f), "room" to (1600f to 900f)
    )

    /** Maps a point of a sprite's SVG to design fractions, given how the element is placed. */
    fun mapPoint(e: AmbientElement, svgX: Float, svgY: Float): Pair<Float, Float> {
        val (sw, sh) = SVG.getValue(e.asset.removePrefix("builtin:"))
        val k = e.scale * AmbientDesign.H / sh
        val x = e.x * AmbientDesign.W + (svgX - e.pivotX * sw) * k * (if (e.flip) -1 else 1)
        val y = e.y * AmbientDesign.H + (svgY - e.pivotY * sh) * k
        return (x / AmbientDesign.W) to (y / AmbientDesign.H)
    }

    private fun sprite(id: String, name: String, x: Float, y: Float, scale: Float, px: Float = .5f, py: Float = .5f,
                       anim: AmbientAnim = AmbientAnim.NONE, amount: Float = 1f, speed: Float = 1f, phase: Float = 0f,
                       glint: Float = 0f, shadow: Float = 0f, asset: String = id) =
        AmbientElement(id, name, "builtin:$asset", x, y, scale, pivotX = px, pivotY = py, anim = anim,
            animAmount = amount, animSpeed = speed, animPhase = phase, glint = glint, shadow = shadow)

    /** Lights spaced along a polyline given in a sprite's SVG coordinates (a drooping string). */
    private fun along(e: AmbientElement, pts: List<Pair<Float, Float>>, count: Int, droop: Float = 0f): FloatArray {
        val seg = pts.zipWithNext()
        val lengths = seg.map { (a, b) -> kotlin.math.hypot(b.first - a.first, b.second - a.second) }
        val total = lengths.sum()
        val out = FloatArray(count * 2)
        for (i in 0 until count) {
            var d = total * (i + .5f) / count
            var s = 0
            while (s < seg.lastIndex && d > lengths[s]) { d -= lengths[s]; s++ }
            val (a, b) = seg[s]; val t = (d / lengths[s]).coerceIn(0f, 1f)
            val local = (i % 4 + .5f) / 4f
            val sx = a.first + (b.first - a.first) * t
            val sy = a.second + (b.second - a.second) * t + droop * sin(PI * local).toFloat()
            val (x, y) = mapPoint(e, sx, sy)
            out[i * 2] = x; out[i * 2 + 1] = y
        }
        return out
    }

    /** Lights in drooping rows over the generated tree (SVG: apex y 120, base y 1130, centre x 450). */
    private fun treeLights(tree: AmbientElement, rows: Int = 8): FloatArray {
        val list = ArrayList<Float>()
        for (r in 0 until rows) {
            val y = 120f + 1010f * (r + .75f) / (rows + .4f)
            val half = 30f + 300f * (y - 120f) / 1010f
            val n = 3 + r
            for (i in 0 until n) {
                val t = (i + .5f) / n
                val sx = 450f - half * .82f + 2 * half * .82f * t
                val sy = y + 26f * sin(PI * t).toFloat() - 10f
                val (x, yy) = mapPoint(tree, sx, sy)
                list += x; list += yy
            }
        }
        return list.toFloatArray()
    }

    private val christmasTracks = listOf(
        "Winter Lights", "Snow on the Windowsill", "Home for December", "A Letter to the North",
        "Silver Bells at Dusk", "Candles and Cocoa", "Midnight Choir", "The Long Holiday Road",
        "Under the Mistletoe", "Fireside Waltz", "Morning of the 25th", "Goodnight, December"
    ).joinToString("\n")

    fun preset(art: AmbientArt): AmbientConfig = when (art) {
        // Second round: each collection gets its own typographic identity.
        AmbientArt.SANTA -> AmbientTypePreset.EDITORIAL.applyTo(santa()).copy(highlight = AmbientHighlight.GOLDEN)
        AmbientArt.FIREPLACE -> AmbientTypePreset.SCRIPT.applyTo(fireplace()).copy(highlight = AmbientHighlight.SPOTLIGHT, titleScale = 1.05f,
            listFont = AmbientTypeface.BASKERVILLE, trackScale = 1.1f)
        AmbientArt.VILLAGE -> AmbientTypePreset.VINTAGE_SERIF.applyTo(village()).copy(highlight = AmbientHighlight.NOW_PLAYING)
        AmbientArt.VHS_MEMORIES -> vhsMemories()
        AmbientArt.CRT_TV -> crtTv()
        AmbientArt.SUPER8 -> super8()
        AmbientArt.VINTAGE_50S -> vintage50s()
        AmbientArt.GOLDEN -> golden()
        AmbientArt.ARTIST -> artist()
        else -> AmbientConfig.preset(art)
    }

    /** Fireplace night recorded on a home VCR: living tape (tracking band, chroma bleed), OSD stamp. */
    private fun vhsMemories(): AmbientConfig = AmbientTypePreset.POSTER.applyTo(fireplace()).copy(
        art = AmbientArt.VHS_MEMORIES, title = "Christmas Tapes", subtitle = "HOME VIDEO · DECEMBER 1994",
        stamp = "▶ PLAY   SP\nDEC.24 1994   9:41 PM", filter = AmbientFilter.VHS, filterIntensity = .85f,
        accent = "#F0C987", ink = "#FFF3DE", titleScale = .95f, highlight = AmbientHighlight.MINIMAL, activeColor = "#FFE08A",
        frame = false, grain = .04f)

    /** The village seen on an old tube television: curvature, slot mask, warm glass glow. */
    private fun crtTv(): AmbientConfig = AmbientTypePreset.DECO.applyTo(village()).copy(
        art = AmbientArt.CRT_TV, title = "Christmas on TV", subtitle = "THE HOLIDAY BROADCAST", filter = AmbientFilter.CRT,
        filterIntensity = .9f, frame = false, highlight = AmbientHighlight.NOW_PLAYING, activeColor = "#FFD27A",
        textLeft = .16f, textRight = .84f)

    /** Family home movie: Super 8 grain, gate weave, dust, light leaks, date stamp. */
    private fun super8(): AmbientConfig {
        val base = fireplace()
        return AmbientTypePreset.SCRIPT.applyTo(base).copy(
            art = AmbientArt.SUPER8, title = "Our Christmas", subtitle = "HOME MOVIES · 1978", stamp = "24 DEC 78",
            filter = AmbientFilter.SUPER8, filterIntensity = .85f, frame = false, accent = "#F2D19B", ink = "#FFF4E0",
            highlight = AmbientHighlight.UNDERLINE, activeColor = "#FFE2A8", listFont = AmbientTypeface.BASKERVILLE, trackScale = 1.1f,
            particleLayers = base.particleLayers + AmbientParticleLayer("dust", AmbientParticleKind.GOLD_DUST, AmbientDepth.FRONT, 22, .5f, .8f, 1.8f,
                turbulence = 1f, opacity = .4f, color = 0xFFFFE9C4.toInt(), seed = 81))
    }

    /** 1950s record-sleeve Christmas: cream paper, red & green, retro poster type, period fade. */
    private fun vintage50s(): AmbientConfig {
        val s = santa()
        return AmbientTypePreset.POSTER.applyTo(s).copy(
            art = AmbientArt.VINTAGE_50S, title = "A Merry Little Christmas", subtitle = "SONGS FOR THE HOLIDAY SEASON · VOL. 1",
            bg = "#EFE3C6", bgBottom = "#D5BE92", ink = "#7E1A14", accent = "#2E5A43", particleColor = "#FFFFFF",
            filter = AmbientFilter.RETRO_FADE, filterIntensity = .7f, grain = .16f, dim = 0f, frame = true,
            titleOutline = 0f, titleShadow = .15f, titleScale = .78f, highlight = AmbientHighlight.MINIMAL, activeColor = "#2E5A43",
            lights = s.lights.filter { it.id != "key-light" },
            particleLayers = listOf(AmbientParticleLayer("snow", AmbientParticleKind.SNOW, AmbientDepth.MID, 45, .8f, 2f, 4f,
                turbulence = .6f, opacity = .9f, color = 0xFFFFFFFF.toInt(), seed = 91)))
    }

    /** Element id of the artist photo (the Texto tab replaces its image). */
    const val ARTIST_PHOTO = "artist-photo"

    /**
     * Artist Christmas album: deep red velvet, big title top-left, tracklist under it,
     * the artist's photo on the right fading into the red, the name bottom-right,
     * holly and bells in the top corner, music bars along the bottom edge.
     */
    private fun artist(): AmbientConfig {
        val photo = AmbientElement(ARTIST_PHOTO, "Foto do artista", "builtin:artist_placeholder", .765f, 1.0f, .96f,
            pivotX = .5f, pivotY = 1f, fade = .6f)
        val holly = sprite("holly", "Azevinho", .972f, .05f, .22f, py = .5f, anim = AmbientAnim.SWAY, amount = .25f, speed = .6f, shadow = .3f)
            .copy(rotation = -14f)
        val bellA = sprite("bell", "Sino", .885f, .0f, .2f, py = .05f, anim = AmbientAnim.PENDULUM,
            amount = .45f, speed = .85f, glint = .8f, shadow = .35f, asset = "bell")
        val bellB = bellA.copy(id = "bell-2", name = "Sino 2", x = .94f, y = .02f, scale = .165f, animPhase = 1.1f, animSpeed = .9f)
        val bow = sprite("bow", "Laço", .912f, .035f, .12f, py = .37f, anim = AmbientAnim.SWAY, amount = .35f, speed = .85f, phase = -.6f, shadow = .25f)
        return AmbientConfig(
            art = AmbientArt.ARTIST, effect = AmbientEffect.SNOW, layout = AmbientLayout.EDITORIAL, font = AmbientFont.SERIF,
            title = "Christmas Favorites", subtitle = "TIMELESS SONGS FOR THE HOLIDAYS", tracks = christmasTracks, brand = "",
            bg = "#A3211B", bgBottom = "#3A0806", accent = "#F1C98E", ink = "#FFF5E8", particleColor = "#FFF7EC",
            grain = .08f, dim = 0f, loopSeconds = 16, textLeft = .05f, textRight = .54f, textY = -.035f, autoNumber = true,
            listLeft = .05f, listTop = .39f, listBottom = .83f, trackScale = 1f, frame = false,
            titleFont = AmbientTypeface.DM_SERIF, subtitleFont = AmbientTypeface.OSWALD, listFont = AmbientTypeface.BASKERVILLE,
            titleScale = 1.05f, titleTracking = -.01f, subtitleTracking = .28f, titleShadow = .55f, titleOutline = .5f,
            titleColor = "#FFFFFF", titleOutlineColor = "#5C0B08", divider = AmbientDivider.NONE,
            numberStyle = AmbientNumberStyle.values().first(), listSpacing = 1.05f,
            highlight = AmbientHighlight.MINIMAL, activeColor = "#FFE2A8", inactiveOpacity = .78f,
            artistName = "Artist Name", artistKicker = "THE CHRISTMAS ALBUM", artistFont = AmbientTypeface.DM_SERIF,
            artistColor = "#FFFFFF", artistOutline = "#5C0B08", artistX = .955f, artistY = .865f, artistScale = 1f,
            barsEnabled = true, barsStyle = AmbientBarsStyle.ROUND, barsCount = 84, barsX0 = .035f, barsX1 = .965f,
            barsY = .975f, barsHeight = .1f, barsColor = "#FFE9D2", barsOpacity = .62f, barsGlow = .25f, barsSensitivity = 1.2f,
            cameraMotion = AmbientCameraMotion.PUSH, cameraAmount = .35f,
            elements = listOf(photo, holly, bow, bellA, bellB),
            lights = listOf(
                // Warm studio key behind the artist so the photo sits in light, not on a flat red.
                AmbientLights("key-light", "Luz do artista", floatArrayOf(.76f, .42f), radius = 160f, mode = AmbientLightMode.BREATHE,
                    palette = AmbientLightPalette.CANDLE, intensity = .3f, speed = .25f, seed = 4),
                AmbientLights("title-light", "Luz do título", floatArrayOf(.2f, .18f), radius = 120f, mode = AmbientLightMode.BREATHE,
                    palette = AmbientLightPalette.WARM, intensity = .14f, speed = .2f, seed = 6)),
            particleLayers = listOf(
                AmbientParticleLayer("snow-far", AmbientParticleKind.SNOW_FAR, AmbientDepth.BACK, 90, .7f, 1f, 2f, turbulence = .4f, opacity = .4f, seed = 31),
                AmbientParticleLayer("sparkles", AmbientParticleKind.SPARKLES, AmbientDepth.MID, 8, .7f, 2f, 3f, opacity = .6f,
                    color = 0xFFFFE6B5.toInt(), seed = 32, area = floatArrayOf(.55f, .05f, 1f, .55f)),
                AmbientParticleLayer("snow", AmbientParticleKind.SNOW, AmbientDepth.MID, 34, .9f, 2f, 3.6f, turbulence = .6f, opacity = .6f, seed = 33),
                AmbientParticleLayer("bokeh", AmbientParticleKind.BOKEH, AmbientDepth.FRONT, 5, .5f, 18f, 30f, opacity = .1f,
                    blur = 1f, color = 0xFFFFD9B0.toInt(), seed = 34, area = floatArrayOf(.55f, 0f, 1f, 1f)))
        )
    }

    /** Emerald and restrained gold: luxe serif, bells, baubles, warm grade, slow gold dust. */
    private fun golden(): AmbientConfig {
        val s = santa()
        val keep = s.elements.filter { it.id != "santa" && it.id != "gifts-2" }
        val bells = keep.map { e -> when (e.id) {
            "bell" -> e.copy(x = .14f, y = .24f, scale = .26f)
            "bell-2" -> e.copy(x = .21f, y = .26f, scale = .23f)
            "bow" -> e.copy(x = .175f, y = .23f, scale = .16f)
            "gifts" -> e.copy(x = .9f, scale = .25f, flip = true)
            else -> e } }
        return AmbientTypePreset.LUXE.applyTo(s).copy(
            art = AmbientArt.GOLDEN, title = "Golden Christmas", subtitle = "AN ELEGANT HOLIDAY COLLECTION",
            bg = "#0F3B2E", bgBottom = "#04140F", accent = "#D9B86C", ink = "#F6EEDB", elements = bells,
            layout = AmbientLayout.CENTER, textLeft = .3f, textRight = .9f, listTop = .43f, listBottom = .93f,
            filter = AmbientFilter.WARM_CHRISTMAS, filterIntensity = .6f, highlight = AmbientHighlight.GOLDEN, activeColor = "#EBCB86",
            lights = s.lights.filter { it.id != "key-light" } + AmbientLights("glow", "Luz ambiente", floatArrayOf(.6f, .45f), radius = 140f,
                mode = AmbientLightMode.BREATHE, palette = AmbientLightPalette.CANDLE, intensity = .22f, speed = .25f, seed = 4),
            particleLayers = listOf(
                AmbientParticleLayer("gold", AmbientParticleKind.GOLD_DUST, AmbientDepth.MID, 40, .7f, 1f, 2.4f, turbulence = .9f,
                    opacity = .7f, color = 0xFFE9CF8E.toInt(), seed = 71),
                AmbientParticleLayer("bokeh", AmbientParticleKind.BOKEH, AmbientDepth.FRONT, 7, .6f, 16f, 30f, opacity = .14f,
                    blur = 1f, color = 0xFFE9CF8E.toInt(), seed = 72)))
    }

    private fun santa(): AmbientConfig {
        val garland = sprite("garland", "Guirlanda", .5f, -.045f, .3f, py = 0f)
        val santa = sprite("santa", "Papai Noel", .19f, .985f, .84f, py = 1f)
        val bellA = sprite("bell", "Sino", .862f, .2f, .23f, py = .05f, anim = AmbientAnim.PENDULUM,
            amount = .55f, speed = .9f, phase = 0f, glint = .8f, shadow = .35f)
        val bellB = bellA.copy(id = "bell-2", name = "Sino 2", x = .925f, y = .215f, scale = .2f, animPhase = .95f, animSpeed = .95f)
        val bow = sprite("bow", "Laço", .893f, .2f, .14f, py = .37f, anim = AmbientAnim.SWAY, amount = .45f, speed = .9f, phase = -.6f, shadow = .25f)
        val baubleA = sprite("bauble", "Bola", .11f, .17f, .085f, py = .04f, anim = AmbientAnim.PENDULUM,
            amount = .28f, speed = .75f, phase = .4f, glint = .6f, shadow = .3f)
        val baubleB = baubleA.copy(id = "bauble-2", name = "Bola 2", x = .04f, y = .14f, scale = .1f, animPhase = 1.9f, animSpeed = .7f)
        val gifts = sprite("gifts", "Presentes", .07f, .995f, .22f, py = 1f, shadow = .25f)
        val giftsRight = gifts.copy(id = "gifts-2", name = "Presentes 2", x = .935f, scale = .16f, flip = true)
        val bough = listOf(-60f to 60f, 300f to 150f, 650f to 205f, 1050f to 222f, 1450f to 205f, 1800f to 150f, 2160f to 60f)
        return AmbientConfig(
            art = AmbientArt.SANTA, effect = AmbientEffect.SNOW, layout = AmbientLayout.EDITORIAL, font = AmbientFont.SERIF,
            title = "Christmas Collection", subtitle = "SANTA'S FAVOURITE CLASSICS", tracks = christmasTracks, brand = "SKYLOOM",
            bg = "#8C1D18", bgBottom = "#360806", accent = "#E3C48F", ink = "#FBF1DE", particleColor = "#FFF7EC",
            grain = .1f, dim = .04f, loopSeconds = 15, textLeft = .37f, textRight = .79f, autoNumber = true,
            listTop = .43f, listBottom = .94f, trackScale = 1.05f, textY = .02f,
            elements = listOf(garland, baubleA, baubleB, bow, bellA, bellB, santa, gifts, giftsRight), frame = true,
            lights = listOf(AmbientLights("garland-lights", "Luzes da guirlanda", along(garland, bough, 22, droop = 18f),
                radius = 6.5f, mode = AmbientLightMode.TWINKLE, palette = AmbientLightPalette.WARM, intensity = .85f, speed = .8f, seed = 3),
                // A broad warm key light behind Santa so the red field has depth, not a flat fill.
                AmbientLights("key-light", "Luz ambiente", floatArrayOf(.2f, .5f), radius = 110f, mode = AmbientLightMode.BREATHE,
                    palette = AmbientLightPalette.CANDLE, intensity = .32f, speed = .25f, seed = 4)),
            particleLayers = listOf(
                AmbientParticleLayer("snow-far", AmbientParticleKind.SNOW_FAR, AmbientDepth.BACK, 150, .8f, 1f, 2.2f, turbulence = .4f, opacity = .55f, seed = 11),
                AmbientParticleLayer("snow", AmbientParticleKind.SNOW, AmbientDepth.MID, 60, 1f, 2f, 4.4f, turbulence = .7f, opacity = .8f, seed = 12),
                AmbientParticleLayer("sparkles", AmbientParticleKind.SPARKLES, AmbientDepth.MID, 9, .8f, 2f, 3.2f, opacity = .75f,
                    color = 0xFFFFE6B5.toInt(), seed = 13, area = floatArrayOf(.45f, .1f, 1f, .6f)),
                AmbientParticleLayer("snow-near", AmbientParticleKind.SNOW_NEAR, AmbientDepth.FRONT, 9, 1f, 6f, 10f, turbulence = .9f, opacity = .5f, blur = .85f, seed = 14)
            )
        )
    }

    private fun fireplace(): AmbientConfig {
        val view = sprite("window_view", "Vista da janela", .788f, .387f, .5f)
        val room = sprite("room", "Sala", .5f, .5f, 1f)
        val fire = sprite("fireplace", "Lareira", .23f, 1f, .62f, py = 1f, shadow = 0f)
        val (fx0, _) = mapPoint(fire, 190f, 600f); val (fx1, fBase) = mapPoint(fire, 510f, 585f)
        val (_, mantelTop) = mapPoint(fire, 0f, 196f)
        val flames = AmbientElement("fire", "Fogo", "proc:fire", (fx0 + fx1) / 2f, fBase, .22f,
            anim = AmbientAnim.FLICKER, animSpeed = 1f)
        val logs = sprite("logs", "Lenha", (fx0 + fx1) / 2f, fBase + .012f, .08f, py = .8f)
        val stockings = listOf(.13f, .23f, .33f).mapIndexed { i, x ->
            sprite("stocking", "Meia ${i + 1}", x, mantelTop + .045f, .16f, py = .03f, anim = AmbientAnim.SWAY,
                amount = .22f, speed = .5f, phase = i * 1.3f).copy(id = "stocking-${i + 1}")
        }
        val candleL = sprite("candle", "Vela", .075f, mantelTop + .003f, .12f, py = .98f).copy(id = "candle-1")
        val candleR = candleL.copy(id = "candle-2", name = "Vela 2", x = .385f)
        val mantelGarland = sprite("garland", "Guirlanda do consolo", .23f, mantelTop - .055f, .1f, py = .2f).copy(id = "garland-mantel")
        val tree = sprite("tree", "Árvore", .895f, .975f, .84f, py = .87f)
        val (_, starY) = mapPoint(tree, 450f, 120f)
        val star = sprite("star", "Estrela", .895f, starY, .085f, anim = AmbientAnim.BREATHE, amount = 1f, speed = .6f, glint = .6f)
        val gifts = sprite("gifts", "Presentes", .84f, .99f, .17f, py = 1f, shadow = .3f)
        val wick = { c: AmbientElement -> mapPoint(c.copy(asset = "builtin:candle"), 60f, 24f) }
        val (c1x, c1y) = wick(candleL); val (c2x, c2y) = wick(candleR)
        val bough = listOf(-60f to 60f, 300f to 150f, 650f to 205f, 1050f to 222f, 1450f to 205f, 1800f to 150f, 2160f to 60f)
        return AmbientConfig(
            art = AmbientArt.FIREPLACE, effect = AmbientEffect.EMBERS, layout = AmbientLayout.EDITORIAL, font = AmbientFont.SERIF,
            title = "By the Fireplace", subtitle = "WARM SONGS FOR A WINTER NIGHT", tracks = christmasTracks, brand = "SKYLOOM",
            bg = "#0B1630", bgBottom = "#26375A", accent = "#E7BE84", ink = "#FCEFD9", particleColor = "#FFB060",
            grain = .09f, dim = .06f, loopSeconds = 15, textLeft = .06f, textRight = .645f, listLeft = .43f,
            listTop = .41f, listBottom = .93f, textY = -.045f, titleScale = .86f, autoNumber = true, frame = true,
            elements = listOf(view, room, fire, flames, logs, mantelGarland, candleL, candleR) + stockings + listOf(tree, star, gifts),
            lights = listOf(
                AmbientLights("tree-lights", "Luzes da árvore", treeLights(tree), radius = 6f, mode = AmbientLightMode.TWINKLE,
                    palette = AmbientLightPalette.WARM, intensity = .9f, speed = .7f, seed = 5),
                AmbientLights("mantel-lights", "Luzes do consolo", along(mantelGarland, bough, 12, droop = 14f), radius = 5f,
                    mode = AmbientLightMode.BREATHE, palette = AmbientLightPalette.WARM, intensity = .7f, speed = .5f, seed = 6),
                AmbientLights("candle-flames", "Chamas das velas", floatArrayOf(c1x, c1y, c2x, c2y), radius = 9f,
                    mode = AmbientLightMode.TWINKLE, palette = AmbientLightPalette.CANDLE, intensity = .8f, speed = 1.6f, seed = 7)
            ),
            particleLayers = listOf(
                AmbientParticleLayer("window-snow", AmbientParticleKind.SNOW, AmbientDepth.BACK, 70, .8f, 1.2f, 3f, turbulence = .6f,
                    opacity = .85f, seed = 21, area = floatArrayOf(.68f, .12f, .9f, .62f)),
                AmbientParticleLayer("embers", AmbientParticleKind.EMBERS, AmbientDepth.MID, 26, 1f, 1.2f, 2.6f, turbulence = .8f,
                    opacity = .95f, color = 0xFFFFA24E.toInt(), seed = 22,
                    area = floatArrayOf(fx0 + .01f, fBase - .3f, fx1 - .01f, fBase)),
                AmbientParticleLayer("dust", AmbientParticleKind.GOLD_DUST, AmbientDepth.FRONT, 16, .7f, 1f, 2f, turbulence = .9f,
                    opacity = .45f, color = 0xFFFFD9A0.toInt(), seed = 23, area = floatArrayOf(0f, .25f, .55f, 1f))
            )
        )
    }

    private fun village(): AmbientConfig {
        val far = sprite("village_far", "Vila distante", .5f, 1f, 420f / 900f, py = 1f)
        val mid = sprite("village_mid", "Casas", .5f, 1f, 560f / 900f, py = 1f)
        val tree = sprite("tree", "Árvore da praça", .5f, .885f, .44f, py = .87f)
        val (_, starY) = mapPoint(tree, 450f, 120f)
        val star = sprite("star", "Estrela", .5f, starY, .055f, anim = AmbientAnim.BREATHE, speed = .6f, glint = .6f)
        val lampL = sprite("lamp", "Poste", .33f, .89f, .34f, py = 1f).copy(id = "lamp-1")
        val lampR = lampL.copy(id = "lamp-2", name = "Poste 2", x = .67f, flip = true)
        val ground = sprite("ground", "Neve da rua", .5f, 1f, 260f / 900f, py = 1f)
        val gifts = sprite("gifts", "Presentes", .543f, .892f, .062f, py = 1f, shadow = .3f)
        val lantern = { l: AmbientElement -> mapPoint(l, 50f, 60f) }
        val (l1x, l1y) = lantern(lampL); val (l2x, l2y) = lantern(lampR)
        return AmbientConfig(
            art = AmbientArt.VILLAGE, effect = AmbientEffect.SNOW, layout = AmbientLayout.CENTER, font = AmbientFont.SERIF,
            title = "Christmas Village", subtitle = "A QUIET NIGHT IN TOWN", tracks = christmasTracks, brand = "SKYLOOM",
            bg = "#081126", bgBottom = "#2A3B5E", accent = "#E9C88E", ink = "#F7F1E4", particleColor = "#FFFFFF",
            grain = .07f, dim = 0f, loopSeconds = 15, textLeft = .12f, textRight = .88f,
            listTop = .39f, listBottom = .575f, textY = -.06f, autoNumber = true, frame = true,
            elements = listOf(far, mid, ground, tree, star, gifts, lampL, lampR),
            lights = listOf(
                AmbientLights("windows", "Janelas", VILLAGE_WINDOWS, radius = 13f, mode = AmbientLightMode.BREATHE,
                    palette = AmbientLightPalette.WARM, intensity = .6f, speed = .35f, seed = 9),
                AmbientLights("tree-lights", "Luzes da árvore", treeLights(tree, 7), radius = 5f, mode = AmbientLightMode.TWINKLE,
                    palette = AmbientLightPalette.VINTAGE, intensity = .9f, speed = .7f, seed = 10),
                AmbientLights("lamps", "Postes", floatArrayOf(l1x, l1y, l2x, l2y), radius = 20f, mode = AmbientLightMode.BREATHE,
                    palette = AmbientLightPalette.CANDLE, intensity = .75f, speed = .3f, seed = 11)
            ),
            particleLayers = listOf(
                AmbientParticleLayer("stars", AmbientParticleKind.STARS, AmbientDepth.BACK, 70, 1f, .8f, 2.2f, opacity = .8f,
                    color = 0xFFF4EEDC.toInt(), seed = 31, area = floatArrayOf(0f, 0f, 1f, .5f)),
                AmbientParticleLayer("snow-far", AmbientParticleKind.SNOW_FAR, AmbientDepth.BACK, 110, .7f, .9f, 2f, turbulence = .4f, opacity = .5f, seed = 32),
                AmbientParticleLayer("snow", AmbientParticleKind.SNOW, AmbientDepth.MID, 70, 1f, 1.8f, 4f, turbulence = .7f, opacity = .85f, seed = 33),
                AmbientParticleLayer("snow-near", AmbientParticleKind.SNOW_NEAR, AmbientDepth.FRONT, 10, 1f, 6f, 11f, turbulence = .9f, opacity = .5f, blur = .85f, seed = 34)
            )
        )
    }

    /** Window centres exported by tools/ambient/art/gen_village.py (village_mid placed full width at the bottom). */
    private val VILLAGE_WINDOWS = floatArrayOf(
        .0134f, .7556f, .0653f, .7556f, .0134f, .8467f, .1172f, .8467f, .1812f, .8233f, .2512f, .8233f,
        .3144f, .8422f, .4294f, .8422f, .7873f, .7433f, .8431f, .7433f, .7873f, .8344f, .8431f, .8344f,
        .899f, .8344f, .9532f, .7889f
    )
}
