package com.eterno.visualizer

import android.content.Context
import android.graphics.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/** Loads element images: bundled sprites ("builtin:name") or user PNGs (content URIs). */
internal fun interface AmbientSpriteSource {
    /** Returns a bitmap whose height is at most [maxHeightPx], or null when unavailable. */
    fun load(asset: String, maxHeightPx: Int): Bitmap?
}

/**
 * Loads and caches sprites for one screen or one export. Bitmaps belong to this
 * cache (painters never recycle them); call [clear] when the owner goes away.
 */
internal class AndroidAmbientSprites(private val context: Context) : AmbientSpriteSource {
    val assets: android.content.res.AssetManager get() = context.assets
    private val cache = HashMap<String, Bitmap>()
    @Synchronized override fun load(asset: String, maxHeightPx: Int): Bitmap? {
        // Bucket sizes so small slider changes reuse the same decoded bitmap.
        val bucket = (((maxHeightPx + 63) / 64) * 64).coerceIn(64, 2048)
        val key = "$asset@$bucket"
        cache[key]?.takeIf { !it.isRecycled }?.let { return it }
        return decode(asset, bucket)?.also { cache[key] = it }
    }
    @Synchronized fun clear() { cache.values.forEach { it.recycle() }; cache.clear() }
    private fun decode(asset: String, maxHeightPx: Int): Bitmap? = runCatching {
        val decoded = when {
            asset.startsWith("builtin:") -> context.assets.open("ambient/elements/" +
                asset.removePrefix("builtin:").filter { it.isLetterOrDigit() || it == '_' } + ".png").use {
                BitmapFactory.decodeStream(it)
            }
            asset.startsWith("content:") || asset.startsWith("file:") -> ambientReadImage(context, asset)
            else -> null
        } ?: return@runCatching null
        if (decoded.height <= maxHeightPx) decoded else {
            val w = max(1, (decoded.width.toLong() * maxHeightPx / decoded.height).toInt())
            Bitmap.createScaledBitmap(decoded, w, maxHeightPx, true).also { if (it !== decoded) decoded.recycle() }
        }
    }.getOrNull()
}

/**
 * Draws the layered Christmas compositions (format v2): background, back
 * particles, elements (with motion, glints, shadows), light sets, procedural
 * fire, mid particles, film overlay. Text and front particles are drawn by
 * [AmbientPainter] around this. Everything is a function of the loop phase.
 */
internal class AmbientCompositor(
    private val cfg: AmbientConfig,
    sprites: AmbientSpriteSource?,
    private val outW: Int,
    private val outH: Int
) : AutoCloseable {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dstOut = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    private val m = Matrix()
    private val state = FloatArray(5)
    private val bitmaps = HashMap<String, Bitmap>()
    private val soft: Bitmap = softDot(64)
    private val filters = HashMap<Int, ColorFilter>()
    private val shadowFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
    private val screen = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
    private val add = PorterDuffXfermode(PorterDuff.Mode.ADD)
    private val dst = RectF()
    private val pts = FloatArray(2)
    private val pose = FloatArray(6)
    private val work = FloatArray(6)
    private val puff = FloatArray(4)
    /** Depth-sorted group (toy train, tree, gifts): drawn where its first member is listed. */
    private val ysortIdx = cfg.elements.indices.filter { cfg.elements[it].ysort && cfg.elements[it].visible }.toIntArray()
    private val ysortOrder = IntArray(ysortIdx.size)
    private val ysortY = FloatArray(ysortIdx.size)
    /** Circular clips of the globe-snow layers (built once). */
    private val globeClips = HashMap<String, Path>()
    /** Elements baked into the background (static, before the first moving one, no back particles). */
    private val baked: Int
    val overlay: Bitmap

    init {
        for (e in cfg.elements) if (e.visible && !e.asset.startsWith("proc:") && e.asset !in bitmaps) {
            val maxPx = (e.scale * outH * 1.08f).roundToInt().coerceIn(8, 2048)
            sprites?.load(e.asset, maxPx)?.let { bitmaps[e.asset] = it }
        }
        val hasBack = cfg.particleLayers.any { it.visible && it.depth == AmbientDepth.BACK && it.density > 0 }
        baked = if (hasBack) 0 else cfg.elements.indexOfFirst { it.visible &&
                (it.anim != AmbientAnim.NONE || it.asset.startsWith("proc:") || it.ysort || it.front) }
            .let { if (it < 0) cfg.elements.size else it }
        for (layer in cfg.particleLayers) if (layer.kind == AmbientParticleKind.GLOBE_SNOW) {
            val a = layer.area; val w = AmbientDesign.W; val h = AmbientDesign.H
            val r = minOf((a[2] - a[0]) * w, (a[3] - a[1]) * h) / 2
            globeClips[layer.id] = Path().apply { addCircle((a[0] + a[2]) / 2 * w, (a[1] + a[3]) / 2 * h, r, Path.Direction.CW) }
        }
        overlay = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { bakeOverlay(Canvas(it)) }
    }

    private fun filter(color: Int): ColorFilter = filters.getOrPut(color) {
        PorterDuffColorFilter(color or 0xFF000000.toInt(), PorterDuff.Mode.MULTIPLY)
    }

    /** Called by the painter while building its cached background (design space). */
    fun bakeStatic(c: Canvas) { for (i in 0 until baked) drawElement(c, cfg.elements[i], 0.0) }

    private fun bakeOverlay(c: Canvas) {
        c.scale(outW / AmbientDesign.W, outH / AmbientDesign.H)
        val w = AmbientDesign.W; val h = AmbientDesign.H
        if (cfg.dim > 0f) { p.reset(); p.color = Color.BLACK; p.alpha = (cfg.dim * 255).toInt(); c.drawRect(0f, 0f, w, h, p) }
        p.reset(); p.isAntiAlias = true
        p.shader = RadialGradient(w * .5f, h * .48f, w * .7f, intArrayOf(Color.TRANSPARENT, Color.argb(150, 0, 0, 0)),
            floatArrayOf(.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
        if (cfg.grain > 0f) {
            val r = kotlin.random.Random(51)
            for (i in 0..5200) {
                p.color = if (i % 2 == 0) Color.WHITE else Color.BLACK
                p.alpha = (cfg.grain * 60).toInt().coerceIn(0, 255)
                c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, .4f + r.nextFloat(), p)
            }
        }
    }

    /** Back particles, live elements, lights and mid particles. Canvas is in design space. */
    fun drawScene(c: Canvas, t: Double) {
        val u = AmbientMotion.phase(t, cfg.loopSeconds)
        drawParticles(c, AmbientDepth.BACK, u)
        val firstSorted = if (ysortIdx.isEmpty()) -1 else ysortIdx[0]
        for (i in baked until cfg.elements.size) {
            val e = cfg.elements[i]
            if (e.front) continue
            if (e.ysort) { if (i == firstSorted) drawSorted(c, u); continue }
            drawElement(c, e, u)
        }
        for (l in cfg.lights) if (l.visible) drawLights(c, l, u)
        drawParticles(c, AmbientDepth.MID, u)
        for (i in baked until cfg.elements.size) if (cfg.elements[i].front && !cfg.elements[i].ysort) drawElement(c, cfg.elements[i], u)
    }

    /** Painter's algorithm for the depth-sorted group: farther base line first (no allocation). */
    private fun drawSorted(c: Canvas, u: Double) {
        val n = ysortIdx.size
        for (k in 0 until n) {
            val e = cfg.elements[ysortIdx[k]]
            ysortY[k] = if (e.anim == AmbientAnim.ORBIT) { AmbientMotion.orbitPose(e, u, cfg.loopSeconds, work); work[1] }
                else e.y * AmbientDesign.H
            ysortOrder[k] = k
        }
        for (a in 1 until n) { // insertion sort, stable for equal base lines (keeps list order)
            val v = ysortOrder[a]; var b = a - 1
            while (b >= 0 && ysortY[ysortOrder[b]] > ysortY[v]) { ysortOrder[b + 1] = ysortOrder[b]; b-- }
            ysortOrder[b + 1] = v
        }
        for (k in 0 until n) drawElement(c, cfg.elements[ysortIdx[ysortOrder[k]]], u)
    }

    fun drawFront(c: Canvas, t: Double) = drawParticles(c, AmbientDepth.FRONT, AmbientMotion.phase(t, cfg.loopSeconds))

    private fun drawElement(c: Canvas, e: AmbientElement, u: Double) {
        if (!e.visible || e.opacity <= 0f) return
        if (e.asset == "proc:fire") { drawFire(c, e, u); return }
        val b = bitmaps[e.asset] ?: return
        if (e.anim == AmbientAnim.ORBIT) { drawOrbiting(c, e, b, u); return }
        AmbientMotion.elementPose(e, u, cfg.loopSeconds, pose)
        val angle = pose[0]; val lift = pose[1]; val scaleMul = pose[2]; val alphaMul = pose[3]
        val heightDesign = e.scale * AmbientDesign.H * scaleMul
        val s = heightDesign / b.height
        val px = e.pivotX * b.width; val py = e.pivotY * b.height
        fun place(dx: Float, dy: Float) {
            m.reset()
            m.postTranslate(-px, -py)
            m.postScale(if (e.flip) -s else s, s)
            m.postRotate(angle)
            m.postTranslate(e.x * AmbientDesign.W + dx, (e.y + lift) * AmbientDesign.H + dy)
        }
        if (e.shadow > 0f) {
            place(heightDesign * .018f, heightDesign * .024f)
            p.reset(); p.isFilterBitmap = true; p.colorFilter = shadowFilter
            p.alpha = (e.opacity * e.shadow * 110).toInt().coerceIn(0, 255)
            c.drawBitmap(b, m, p)
        }
        place(0f, 0f)
        val faded = e.fade > 0f
        if (faded) { // isolate the sprite so the edge fade erases only its own pixels
            dst.set(0f, 0f, b.width.toFloat(), b.height.toFloat()); m.mapRect(dst)
            c.saveLayer(dst, null)
        }
        p.reset(); p.isFilterBitmap = true; p.isAntiAlias = true
        if (e.tint != 0) p.colorFilter = filter(e.tint)
        p.alpha = (e.opacity * alphaMul * 255).toInt().coerceIn(0, 255)
        c.drawBitmap(b, m, p)
        if (faded) { fadeEdges(c, b.width.toFloat(), b.height.toFloat(), e.fade); c.restore() }
        if (e.glint > 0f && e.anim != AmbientAnim.NONE) {
            // A highlight that slides across the metal as the bell turns.
            val swing = (angle - e.rotation) / 16f
            val gx = b.width * (.38f + .22f * swing.coerceIn(-1f, 1f))
            val gy = b.height * .42f
            pts[0] = gx; pts[1] = gy; m.mapPoints(pts)
            val r = heightDesign * .085f
            p.reset(); p.isFilterBitmap = true; p.xfermode = screen; p.colorFilter = filter(0xFFFFF4D6.toInt())
            p.alpha = (e.glint * (55 + 120 * abs(swing).coerceAtMost(1f)) * e.opacity).toInt().coerceIn(0, 255)
            dst.set(pts[0] - r, pts[1] - r * 1.4f, pts[0] + r, pts[1] + r * 1.4f)
            c.drawBitmap(soft, null, dst, p)
        }
    }

    /** A car going round the track: foreshortened at the ends, mirrored on the far side, with smoke. */
    private fun drawOrbiting(c: Canvas, e: AmbientElement, b: Bitmap, u: Double) {
        if (e.smoke > 0f) drawSmoke(c, e, u)
        AmbientMotion.orbitPose(e, u, cfg.loopSeconds, pose)
        val hd = e.scale * AmbientDesign.H * pose[2]
        val s = hd / b.height
        m.reset()
        m.postTranslate(-e.pivotX * b.width, -e.pivotY * b.height)
        m.postScale(s * pose[3], s)
        m.postRotate(pose[4])
        m.postTranslate(pose[0], pose[1])
        if (e.shadow > 0f) { // contact shadow on the floor, squashed under the car
            p.reset(); p.isFilterBitmap = true; p.colorFilter = shadowFilter
            p.alpha = (e.opacity * e.shadow * 120).toInt().coerceIn(0, 255)
            val w = b.width * s * abs(pose[3])
            dst.set(pose[0] - w * .52f, pose[1] - hd * .05f, pose[0] + w * .52f, pose[1] + hd * .07f)
            c.drawBitmap(soft, null, dst, p)
        }
        p.reset(); p.isFilterBitmap = true; p.isAntiAlias = true
        if (e.tint != 0) p.colorFilter = filter(e.tint)
        // The far side sits in the tree's shade.
        p.alpha = (e.opacity * (.82f + .18f * (pose[5] + 1) / 2) * 255).toInt().coerceIn(0, 255)
        c.drawBitmap(b, m, p)
    }

    private fun drawSmoke(c: Canvas, e: AmbientElement, u: Double) {
        for (j in AmbientMotion.SMOKE_ALIVE - 1 downTo 0) {
            AmbientMotion.smokePuff(e, j, u, cfg.loopSeconds, work, puff)
            if (puff[3] <= .01f) continue
            val r = puff[2]
            p.reset(); p.isFilterBitmap = true; p.colorFilter = filter(0xFFF1EEE8.toInt())
            p.alpha = (puff[3] * 255).toInt().coerceIn(0, 255)
            dst.set(puff[0] - r, puff[1] - r * .85f, puff[0] + r, puff[1] + r * .85f)
            c.drawBitmap(soft, null, dst, p)
        }
    }

    /** Erases the sprite's edges with soft gradients (bottom strongest, then sides, a little top). */
    private fun fadeEdges(c: Canvas, bw: Float, bh: Float, fade: Float) {
        c.save(); c.concat(m)
        val f = fade.coerceIn(0f, 1f)
        fun band(x0: Float, y0: Float, x1: Float, y1: Float, gx0: Float, gy0: Float, gx1: Float, gy1: Float) {
            p.reset(); p.isAntiAlias = true; p.xfermode = dstOut
            p.shader = LinearGradient(gx0, gy0, gx1, gy1, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
            c.drawRect(x0, y0, x1, y1, p)
        }
        val bottom = bh * .42f * f; val side = bw * .3f * f; val top = bh * .12f * f
        band(0f, bh - bottom, bw, bh, 0f, bh - bottom, 0f, bh)
        band(0f, 0f, side, bh, side, 0f, 0f, 0f)
        band(bw - side, 0f, bw, bh, bw - side, 0f, bw, 0f)
        band(0f, 0f, bw, top, 0f, top, 0f, 0f)
        p.reset(); c.restore()
    }

    private fun drawLights(c: Canvas, l: AmbientLights, u: Double) {
        val n = l.count
        val colors = l.palette.colors
        for (i in 0 until n) {
            val level = AmbientMotion.lightLevel(l.mode, i, n, u, cfg.loopSeconds, l.speed, l.seed) * l.intensity
            if (level <= .01f) continue
            val x = l.points[i * 2] * AmbientDesign.W; val y = l.points[i * 2 + 1] * AmbientDesign.H
            val col = colors[(i + l.seed) % colors.size]
            val halo = l.radius * (2.6f + 1.4f * level)
            p.reset(); p.isFilterBitmap = true; p.xfermode = screen; p.colorFilter = filter(col)
            p.alpha = (level * 150).toInt().coerceIn(0, 255)
            dst.set(x - halo, y - halo, x + halo, y + halo); c.drawBitmap(soft, null, dst, p)
            // Broad ambient lights are pure glow; only bulbs get a visible core.
            if (l.radius > 30f) continue
            p.reset(); p.isAntiAlias = true; p.color = blend(col, Color.WHITE, .55f * level)
            p.alpha = (90 + 165 * level.coerceAtMost(1f)).toInt().coerceIn(0, 255)
            c.drawCircle(x, y, l.radius * .42f, p)
        }
    }

    /** Fireplace flames: soft additive blobs rising in tongues, periodic in the loop. */
    private fun drawFire(c: Canvas, e: AmbientElement, u: Double) {
        val cx = e.x * AmbientDesign.W; val base = e.y * AmbientDesign.H
        val hgt = e.scale * AmbientDesign.H
        val wid = hgt * 1.25f
        val loop = cfg.loopSeconds
        val glow = AmbientMotion.flicker(u, loop, e.animSpeed, e.animPhase)
        // Warm light spilling on the hearth and the room.
        p.reset(); p.isFilterBitmap = true; p.xfermode = screen; p.colorFilter = filter(0xFFFF8A3C.toInt())
        p.alpha = (e.opacity * 70 * glow).toInt().coerceIn(0, 255)
        dst.set(cx - wid * 1.6f, base - hgt * 1.7f, cx + wid * 1.6f, base + hgt * .5f); c.drawBitmap(soft, null, dst, p)
        val tongues = 7
        val blobs = 9
        for (j in 0 until tongues) {
            val tx = cx + (j - (tongues - 1) / 2f) / tongues * wid * .9f
            val tall = hgt * (.55f + .45f * (1f - abs(j - (tongues - 1) / 2f) / tongues * 2f))
            val k = 2 + (j % 3)
            for (b in 0 until blobs) {
                val life = (((u * k * 3 + j * .137 + b.toDouble() / blobs) % 1.0)).toFloat()
                val y = base - life * tall
                val wobble = (sin(2 * Math.PI * (k * 2 * u + j * .31 + life * 1.7)) * wid * .05f * (.3f + life)).toFloat()
                val r = wid * .11f * (1f - life * .75f)
                val col = when {
                    life < .25f -> 0xFFFFE7B0.toInt()
                    life < .55f -> 0xFFFFA545.toInt()
                    else -> 0xFFE2451F.toInt()
                }
                p.reset(); p.isFilterBitmap = true; p.xfermode = add; p.colorFilter = filter(col)
                p.alpha = (e.opacity * 140 * (1f - life) * glow).toInt().coerceIn(0, 255)
                dst.set(tx + wobble - r, y - r * 1.5f, tx + wobble + r, y + r * 1.2f)
                c.drawBitmap(soft, null, dst, p)
            }
        }
    }

    private fun drawParticles(c: Canvas, depth: AmbientDepth, u: Double) {
        for (layer in cfg.particleLayers) {
            if (!layer.visible || layer.depth != depth || layer.density <= 0) continue
            val softDraw = layer.blur > .05f || layer.kind == AmbientParticleKind.BOKEH
            val colorFilter = filter(layer.color)
            val clip = globeClips[layer.id]
            if (clip != null) { c.save(); c.clipPath(clip) }
            for (i in 0 until layer.density.coerceAtMost(AmbientCompositionJson.MAX_PARTICLES)) {
                AmbientMotion.particle(layer, i, u, cfg.loopSeconds, state)
                val a = state[3]
                if (a <= .01f) continue
                val x = state[0]; val y = state[1]; val r = state[2]
                if (x < -80 || x > AmbientDesign.W + 80 || y < -80 || y > AmbientDesign.H + 80) continue
                when {
                    layer.kind == AmbientParticleKind.BLIZZARD -> {
                        p.reset(); p.isAntiAlias = true; p.color = layer.color; p.alpha = (a * 200).toInt()
                        p.strokeWidth = max(1f, r * .5f); p.strokeCap = Paint.Cap.ROUND
                        c.drawLine(x, y, x - r * 4f * (1f + layer.wind), y - r * 6f, p)
                    }
                    layer.kind == AmbientParticleKind.SPARKLES || (layer.kind == AmbientParticleKind.STARS && r > 2.4f) -> {
                        p.reset(); p.isAntiAlias = true; p.color = layer.color; p.alpha = (a * 255).toInt()
                        p.strokeWidth = max(.8f, r * .25f); p.strokeCap = Paint.Cap.ROUND
                        c.drawLine(x - r * 2.2f, y, x + r * 2.2f, y, p); c.drawLine(x, y - r * 2.2f, x, y + r * 2.2f, p)
                        c.drawCircle(x, y, r * .45f, p)
                    }
                    softDraw || layer.kind == AmbientParticleKind.EMBERS -> {
                        val rr = r * (1f + layer.blur * 2.2f)
                        p.reset(); p.isFilterBitmap = true; p.colorFilter = colorFilter
                        if (layer.kind == AmbientParticleKind.EMBERS || layer.kind == AmbientParticleKind.GOLD_DUST) p.xfermode = add
                        p.alpha = (a * 255 * (if (softDraw) 1f - layer.blur * .45f else 1f)).toInt().coerceIn(0, 255)
                        dst.set(x - rr, y - rr, x + rr, y + rr); c.drawBitmap(soft, null, dst, p)
                    }
                    else -> {
                        p.reset(); p.isAntiAlias = true; p.color = layer.color; p.alpha = (a * 255).toInt()
                        c.drawCircle(x, y, r, p)
                    }
                }
            }
            if (clip != null) c.restore()
        }
    }

    override fun close() {
        // Sprite bitmaps belong to the sprite source (shared cache), not to this compositor.
        bitmaps.clear(); soft.recycle(); overlay.recycle()
    }

    private companion object {
        fun softDot(size: Int): Bitmap {
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.shader = RadialGradient(size / 2f, size / 2f, size / 2f,
                intArrayOf(Color.WHITE, Color.argb(150, 255, 255, 255), Color.argb(40, 255, 255, 255), Color.TRANSPARENT),
                floatArrayOf(0f, .3f, .65f, 1f), Shader.TileMode.CLAMP)
            Canvas(b).drawCircle(size / 2f, size / 2f, size / 2f, paint)
            return b
        }
        fun blend(a: Int, b: Int, t: Float): Int {
            val k = t.coerceIn(0f, 1f)
            fun ch(s: Int) = (((a shr s) and 255) * (1 - k) + ((b shr s) and 255) * k).roundToInt()
            return Color.rgb(ch(16), ch(8), ch(0))
        }
    }
}
