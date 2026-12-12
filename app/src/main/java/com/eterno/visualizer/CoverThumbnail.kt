package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.opengl.EGL14
import android.opengl.GLES30
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** Where the frame of the thumbnail comes from. */
enum class ThumbMoment(val label: String, val subtitle: String) {
    DROP("No drop", "O golpe mais forte logo depois do drop, achado pela análise"),
    PLAYHEAD("Onde parei", "O ponto da música em que o player está agora"),
    /** 1.56.0: the strongest hit of another good stretch (for A/B variants). */
    SECOND("Outro momento", "O golpe mais forte de outro bom trecho da música, longe do drop")
}

enum class ThumbTitlePlace(val label: String) { LEFT("Esquerda"), BOTTOM("Embaixo"), CENTER("Centro") }

enum class ThumbFont(val label: String, val res: Int) {
    ANTON("Anton", R.font.anton_regular),
    MONTSERRAT("Montserrat", R.font.montserrat_black),
    BEBAS("Bebas", R.font.bebas_neue)
}

/** Choices on the export screen; not saved with the project. */
data class ThumbOptions(
    val moment: ThumbMoment = ThumbMoment.DROP,
    val title: Boolean = true,
    val place: ThumbTitlePlace = ThumbTitlePlace.LEFT,
    val font: ThumbFont = ThumbFont.ANTON
)

/** Pure parts of the thumbnail, testable on the JVM. */
internal object CoverThumbnailMath {
    /**
     * 1.56.0: three clearly different thumbnails for YouTube's "Test & compare" (up to 3):
     * file suffix and options. Different frame, title place and font in each.
     */
    val AB_VARIANTS: List<Pair<String, ThumbOptions>> = listOf(
        "A" to ThumbOptions(ThumbMoment.DROP, true, ThumbTitlePlace.LEFT, ThumbFont.ANTON),
        "B" to ThumbOptions(ThumbMoment.SECOND, true, ThumbTitlePlace.CENTER, ThumbFont.BEBAS),
        "C" to ThumbOptions(ThumbMoment.DROP, true, ThumbTitlePlace.BOTTOM, ThumbFont.MONTSERRAT),
    )

    /** "Song_thumb.jpg" → "Song_thumb_B.jpg". */
    fun variantName(name: String, suffix: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot > 0) name.substring(0, dot) + "_" + suffix + name.substring(dot) else "${name}_$suffix.jpg"
    }

    /** The other stretch for [ThumbMoment.SECOND]: the first moment that is not the drop's clip. */
    fun otherMoment(moments: List<LongRange>, dropStartMs: Long?): Long? =
        moments.firstOrNull { dropStartMs == null || kotlin.math.abs(it.first - dropStartMs) >= EternoTikTokExport.DEFAULT_CLIP_MS }?.first

    const val WIDTH = 1280
    const val HEIGHT = 720
    /** YouTube's limit for a custom thumbnail. */
    const val MAX_BYTES = 2 * 1024 * 1024
    /** After the kick, so the pulse, glow and particles are near their peak. */
    const val AFTER_KICK_US = 45_000L

    /**
     * The media time of the frame. [DROP]: the strongest kick in the 4 s after the
     * drop (or the strongest kick of the middle of the song without a drop), a few ms
     * after it. Always outside the intro and the outro.
     */
    fun momentUs(
        timesUs: LongArray, energy: FloatArray, kickTimesUs: LongArray, kickStrengths: FloatArray,
        durationUs: Long, dropStartMs: Long?, introSec: Float, outroSec: Float
    ): Long {
        if (durationUs <= 0L) return 0L
        val low = (introSec.coerceAtLeast(0f) * 1_000_000f).toLong() + 500_000L
        val high = durationUs - (outroSec.coerceAtLeast(0f) * 1_000_000f).toLong() - 500_000L
        fun clampIn(t: Long) = if (high > low) t.coerceIn(low, high) else durationUs / 2
        val dropUs = dropStartMs?.let { (it + EternoTikTokExport.LEAD_IN_MS) * 1000L }
        val (from, to) = if (dropUs != null) dropUs - 100_000L to dropUs + 4_000_000L
            else durationUs / 5 to durationUs * 4 / 5
        var best = -1
        for (k in kickTimesUs.indices) {
            val t = kickTimesUs[k]
            if (t < from || t > to || t < low || t > high) continue
            if (best < 0 || kickStrengths[k] > kickStrengths[best] + 1e-6f) best = k
        }
        if (best >= 0) return clampIn(kickTimesUs[best] + AFTER_KICK_US)
        if (dropUs != null) return clampIn(dropUs + AFTER_KICK_US)
        // No kicks: the loudest frame of the middle.
        var loud = -1
        for (i in timesUs.indices) {
            val t = timesUs[i]
            if (t < from || t > to || i >= energy.size) continue
            if (loud < 0 || energy[i] > energy[loud]) loud = i
        }
        return clampIn(if (loud >= 0) timesUs[loud] else durationUs * 2 / 5)
    }

    /** One or two lines, split at the word that balances them best. */
    fun splitTitle(text: String): List<String> {
        val clean = text.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return emptyList()
        val words = clean.split(' ')
        if (words.size == 1 || clean.length <= 12) return listOf(clean)
        var bestAt = 1
        var bestLongest = Int.MAX_VALUE
        for (at in 1 until words.size) {
            val a = words.subList(0, at).joinToString(" ").length
            val b = words.subList(at, words.size).joinToString(" ").length
            val longest = max(a, b)
            if (longest < bestLongest) { bestLongest = longest; bestAt = at }
        }
        return listOf(words.subList(0, bestAt).joinToString(" "), words.subList(bestAt, words.size).joinToString(" "))
    }

    /**
     * Accent colour (ARGB) of a frame: the average of its vivid pixels, pushed to a
     * strong saturation. Falls back to a warm pink when the frame is grey.
     */
    fun accent(pixels: IntArray, step: Int = 7): Int {
        var r = 0.0; var g = 0.0; var b = 0.0; var weight = 0.0
        var i = 0
        while (i < pixels.size) {
            val p = pixels[i]
            val pr = (p shr 16 and 0xff) / 255.0; val pg = (p shr 8 and 0xff) / 255.0; val pb = (p and 0xff) / 255.0
            val mx = max(pr, max(pg, pb)); val mn = min(pr, min(pg, pb))
            val sat = if (mx > 0) (mx - mn) / mx else 0.0
            val w = sat * sat * mx
            r += pr * w; g += pg * w; b += pb * w; weight += w
            i += step
        }
        if (weight < 1e-3) return 0xFFFF2D6F.toInt()
        r /= weight; g /= weight; b /= weight
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        if (mx - mn < .04) return 0xFFFF2D6F.toInt()
        // Stretch to full saturation and brightness, keeping the hue.
        fun ch(v: Double) = (((v - mn) / (mx - mn)) * 255.0 * .92 + 20).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r) shl 16) or (ch(g) shl 8) or ch(b)
    }

    /** JPEG qualities tried in order until the file fits [MAX_BYTES]. */
    val QUALITIES = intArrayOf(93, 86, 78, 70)
}

/**
 * Block 8 — a 1280x720 YouTube thumbnail of the Cover Stage: the real renderer draws
 * one frame offscreen at a fixed media time (the same path as the MP4), then the big
 * title is laid over it on a Canvas.
 */
internal object CoverThumbnail {
    suspend fun render(
        context: Context, destination: Uri, settings: VisualizerSettings, beatSync: BeatSyncBridge,
        options: ThumbOptions, playheadMs: Long, fallbackTitle: String = ""
    ) = withContext(Dispatchers.IO) {
        require(settings.isCoverStage) { "A thumbnail é da cena Capa · YouTube" }
        require(beatSync.hasTimeline()) { "Aguarde a análise da música terminar" }
        val timeline = requireNotNull(beatSync.editedTimeline())
        val durationUs = timeline.durationUs
        val c = settings.cover
        val timeUs = when (options.moment) {
            ThumbMoment.PLAYHEAD -> (playheadMs * 1000L).coerceIn(0L, max(0L, durationUs - 1L))
            ThumbMoment.DROP, ThumbMoment.SECOND -> {
                val energy = if (timeline.intensity.size == timeline.timesUs.size) timeline.intensity else timeline.bass
                val drop = beatSync.dropWindowMs(durationUs / 1000L, EternoTikTokExport.DEFAULT_CLIP_MS)
                val start = if (options.moment == ThumbMoment.SECOND) CoverThumbnailMath.otherMoment(
                    EternoTikTokExport.findMoments(timeline, durationUs / 1000L, 3, EternoTikTokExport.DEFAULT_CLIP_MS),
                    drop?.first) ?: drop?.first else drop?.first
                CoverThumbnailMath.momentUs(timeline.timesUs, energy, timeline.kickTimesUs, timeline.kickStrengths,
                    durationUs, start, if (c.introOutro) c.introSeconds else 0f,
                    if (c.introOutro) c.outroSeconds else 0f)
            }
        }
        val title = settings.songTitle.ifBlank { fallbackTitle.substringBeforeLast('.') }.trim()
        val drawTitle = options.title && title.isNotEmpty()
        // A still picture: no camera shake blur, no transition flash, no fade, no end screen.
        // No lyrics on the still: the big title is the text of a thumbnail.
        val look = settings.copy(showTimecode = false, lyrics = settings.lyrics.copy(enabled = false), cover = c.copy(
            shakeTrigger = CoverShakeTrigger.OFF,
            transitionStyle = CoverTransitionStyle.OFF,
            introOutro = false,
            endEnabled = false,
            songTextEnabled = c.songTextEnabled && !drawTitle))
        val frame = drawFrame(context, look, beatSync, timeUs)
        try {
            if (drawTitle) drawTitle(context, frame, title, settings.songArtist, options)
            write(context, destination, frame)
        } finally {
            frame.recycle()
        }
        timeUs
    }

    private fun drawFrame(context: Context, settings: VisualizerSettings, beatSync: BeatSyncBridge, timeUs: Long): Bitmap {
        val w = CoverThumbnailMath.WIDTH
        val h = CoverThumbnailMath.HEIGHT
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        check(display != EGL14.EGL_NO_DISPLAY) { "EGL indisponível" }
        check(EGL14.eglInitialize(display, IntArray(2), 0, IntArray(2), 0)) { "EGL não inicializou" }
        var context3 = EGL14.EGL_NO_CONTEXT
        var surface = EGL14.EGL_NO_SURFACE
        try {
            val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
            val count = IntArray(1)
            check(EGL14.eglChooseConfig(display, intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT_KHR
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT, EGL14.EGL_NONE), 0, configs, 0, 1, count, 0) && count[0] > 0) {
                "OpenGL ES 3 fora da tela não suportado"
            }
            val config = requireNotNull(configs[0])
            context3 = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
            check(context3 != EGL14.EGL_NO_CONTEXT) { "Não foi possível criar OpenGL ES 3" }
            surface = EGL14.eglCreatePbufferSurface(display, config,
                intArrayOf(EGL14.EGL_WIDTH, w, EGL14.EGL_HEIGHT, h, EGL14.EGL_NONE), 0)
            check(surface != EGL14.EGL_NO_SURFACE) { "Não foi possível criar a imagem fora da tela" }
            check(EGL14.eglMakeCurrent(display, surface, surface, context3)) { "Falha ao ativar o EGL" }

            val renderer = EternoGpuRenderer(MutableStateFlow(List(64) { 0f }), beatSync, context.applicationContext)
            renderer.albumArtPin = AlbumArtStore.current
            // A still is cheap: always full quality, never the ECO half-size pass.
            renderer.settings = settings.copy(gpuPreviewEnabled = true, beatSyncEnabled = true, showPerformanceHud = false,
                quality = RenderQuality.HIGH)
            renderer.onSurfaceCreated(null, null)
            renderer.onSurfaceChanged(null, w, h)
            renderer.fixedMediaTimeUs = timeUs
            renderer.strictMedia = true
            // The first frame creates the passes; the second is the picture (same time, same result).
            try {
                renderer.onDrawFrame(null)
                renderer.onDrawFrame(null)
            } finally {
                renderer.releaseMedia()
            }
            check(renderer.hasNativeRasterTarget()) { "A GPU não renderizou em 1280×720" }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            // An opaque picture: alpha forced to 1 (the fallback path blends into this buffer).
            GLES30.glColorMask(false, false, false, true)
            GLES30.glClearColor(0f, 0f, 0f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            GLES30.glColorMask(true, true, true, true)
            GLES30.glFinish()
            // Old errors from the passes are not this read's: drain them first.
            while (GLES30.glGetError() != GLES30.GL_NO_ERROR) { }
            val buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
            check(GLES30.glGetError() == GLES30.GL_NO_ERROR) { "Falha ao ler a imagem da GPU" }
            buffer.rewind()
            val raw = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            raw.copyPixelsFromBuffer(buffer)
            // GL rows start at the bottom.
            val flipped = Bitmap.createBitmap(raw, 0, 0, w, h, Matrix().apply { preScale(1f, -1f) }, false)
            raw.recycle()
            return if (flipped.isMutable) flipped else flipped.copy(Bitmap.Config.ARGB_8888, true).also { flipped.recycle() }
        } finally {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (surface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, surface)
            if (context3 != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context3)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }
    }

    private fun drawTitle(context: Context, frame: Bitmap, title: String, artistName: String, options: ThumbOptions) {
        val lines = CoverThumbnailMath.splitTitle(title.uppercase())
        if (lines.isEmpty()) return
        val artist = artistName.trim().uppercase()
        val w = frame.width.toFloat(); val h = frame.height.toFloat()
        val pixels = IntArray(frame.width * frame.height).also { frame.getPixels(it, 0, frame.width, 0, 0, frame.width, frame.height) }
        val accent = CoverThumbnailMath.accent(pixels)
        val face = runCatching { context.resources.getFont(options.font.res) }.getOrNull()
            ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        val canvas = Canvas(frame)
        // Left: a column beside the centred cover; bottom and centre: across the frame.
        val boxW = when (options.place) { ThumbTitlePlace.LEFT -> w * .40f; else -> w * .90f }
        val maxSize = when (options.place) { ThumbTitlePlace.LEFT -> h * .20f; else -> h * .17f }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; color = Color.WHITE }
        var size = maxSize
        fill.textSize = size
        val widest = lines.maxOf { fill.measureText(it) }
        if (widest > boxW) size *= boxW / widest
        size = size.coerceAtLeast(h * .06f)
        fill.textSize = size
        val lineH = size * 1.02f
        val artistSize = size * .36f
        val blockH = lineH * lines.size + if (artist.isNotEmpty()) artistSize * 1.5f else 0f
        val left = when (options.place) { ThumbTitlePlace.LEFT -> w * .045f; else -> (w - boxW) / 2f }
        val top = when (options.place) {
            ThumbTitlePlace.LEFT -> (h - blockH) / 2f
            ThumbTitlePlace.BOTTOM -> h - blockH - h * .07f
            ThumbTitlePlace.CENTER -> (h - blockH) / 2f
        }
        val align = if (options.place == ThumbTitlePlace.LEFT) Paint.Align.LEFT else Paint.Align.CENTER
        val x = if (align == Paint.Align.LEFT) left else w / 2f
        // Darken behind the text so it reads on any cover.
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 0, 0, 0)
            maskFilter = BlurMaskFilter(size * .9f, BlurMaskFilter.Blur.NORMAL)
        }
        val shadeL = if (align == Paint.Align.LEFT) left - size * .3f else (w - boxW) / 2f
        canvas.drawRect(shadeL, top - size * .25f, shadeL + boxW + size * .6f, top + blockH + size * .2f, shade)
        val glow = Paint(fill).apply {
            color = accent; maskFilter = BlurMaskFilter(size * .22f, BlurMaskFilter.Blur.NORMAL); textAlign = align
        }
        val stroke = Paint(fill).apply {
            style = Paint.Style.STROKE; strokeWidth = size * .09f; strokeJoin = Paint.Join.ROUND
            color = Color.BLACK; textAlign = align
        }
        fill.textAlign = align
        var y = top
        for (line in lines) {
            y += lineH
            val base = y - size * .14f
            canvas.drawText(line, x, base, glow)
            canvas.drawText(line, x, base, stroke)
            canvas.drawText(line, x, base, fill)
        }
        if (artist.isNotEmpty()) {
            val ap = Paint(fill).apply {
                textSize = artistSize; color = accent; textAlign = align
                setShadowLayer(artistSize * .25f, 0f, artistSize * .08f, Color.BLACK)
            }
            canvas.drawText(artist, x, y + artistSize * 1.35f, ap)
        }
    }

    private fun write(context: Context, destination: Uri, frame: Bitmap) {
        var bytes = ByteArray(0)
        for (q in CoverThumbnailMath.QUALITIES) {
            val out = ByteArrayOutputStream()
            check(frame.compress(Bitmap.CompressFormat.JPEG, q, out)) { "Falha ao gerar o JPEG" }
            bytes = out.toByteArray()
            if (bytes.size <= CoverThumbnailMath.MAX_BYTES) break
        }
        val stream = context.contentResolver.openOutputStream(destination, "wt")
            ?: error("Não foi possível abrir o arquivo de destino")
        stream.use { it.write(bytes) }
    }

    /** "Minha_Musica_thumb.jpg" from the song title or the file name. */
    fun fileName(settings: VisualizerSettings, musicName: String): String {
        val base = settings.songTitle.ifBlank { musicName.substringBeforeLast('.') }
        val ascii = java.text.Normalizer.normalize(base, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        val words = ascii.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.joinToString("_").take(48)
        return (words.ifEmpty { "Eterno" }) + "_thumb.jpg"
    }

}
