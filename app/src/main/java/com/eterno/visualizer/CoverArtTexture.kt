package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * The Cover Stage's single texture: the art that is both the sharp square and the
 * blurred background. Source priority (see [CoverArtSource.pick]):
 * 1. the image the user picked for the template;
 * 2. the cover embedded in the song ([AlbumArtStore]);
 * 3. a generated placeholder, so the template never shows a black hole.
 *
 * The texture is mipmapped: the shader blurs by reading the smaller levels.
 * GL thread only. After a context loss call [resetContext]; the old id is gone.
 */
internal class CoverArtTexture(private val context: Context?) {
    var id = 0
        private set
    var width = 1
        private set
    var height = 1
        private set
    /** Index of the 1x1 mip level. */
    var lods = 0f
        private set
    private var key = ""

    fun resetContext() {
        id = 0
        key = ""
    }

    fun release() {
        if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
        resetContext()
    }

    /** Makes sure the texture matches the current source; cheap when nothing changed. */
    fun ensure(customUri: String, placeholderTitle: String, album: AlbumArtStore.Snapshot) {
        val source = CoverArtSource.pick(customUri, album.picture != null)
        // The key names the request, not the result: a failed custom image is not retried
        // every frame, and a new album snapshot or title triggers a fresh load.
        val wanted = "${source.name}|$customUri|${album.version}|$placeholderTitle"
        if (wanted == key && id != 0) return
        // A custom image that cannot be read falls back to the song's own cover.
        val bitmap = (if (source == CoverArtSource.CUSTOM) decodeUri(customUri) else null)
            ?: (if (source != CoverArtSource.PLACEHOLDER) album.picture?.let { decodeBytes(it) } else null)
            ?: placeholder(placeholderTitle)
        upload(bitmap)
        key = wanted
    }

    private fun upload(source: Bitmap) {
        // 16-bit PNG / 10-bit HEIF decode to F16 or 1010102; ES 3.0 may not mipmap those.
        val bitmap = if (source.config == Bitmap.Config.ARGB_8888) source
            else source.copy(Bitmap.Config.ARGB_8888, false).also { source.recycle() }
        if (id == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            id = ids[0]
        }
        // Unit 4 is the cover's unit in the renderer: never clobber another binding.
        GLES30.glActiveTexture(GLES30.GL_TEXTURE4)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
            GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        width = bitmap.width
        height = bitmap.height
        lods = CoverArtSource.mipLevels(width, height)
        bitmap.recycle()
    }

    private fun decodeUri(uriString: String): Bitmap? {
        val ctx = context ?: return null
        // SAF image picked by the user, or cover restored from a complete
        // backup into the private backup_media folder.
        if (!uriString.startsWith("content://") && !uriString.startsWith("file://")) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            StudioMediaFiles.open(ctx, uriString)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val options = BitmapFactory.Options().apply {
                inSampleSize = CoverArtSource.sampleSize(bounds.outWidth, bounds.outHeight)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            StudioMediaFiles.open(ctx, uriString)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.onFailure { Log.w("EternoCover", "Imagem da capa inacessível", it) }.getOrNull()
    }

    private fun decodeBytes(bytes: ByteArray): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = CoverArtSource.sampleSize(bounds.outWidth, bounds.outHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }.onFailure { Log.w("EternoCover", "Capa embutida ilegível", it) }.getOrNull()

    /** A dignified stand-in: deep gradient, soft light and the song's name. */
    private fun placeholder(title: String): Bitmap {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(),
            intArrayOf(0xFF1B1036.toInt(), 0xFF3A1446.toInt(), 0xFF0B2236.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        paint.shader = RadialGradient(size * .32f, size * .30f, size * .62f,
            0x66FF8A5C, 0x00FF8A5C, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        paint.shader = RadialGradient(size * .75f, size * .78f, size * .55f,
            0x5536C8FF, 0x0036C8FF, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        paint.shader = null
        paint.color = 0xF2FFFFFF.toInt()
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        paint.textAlign = Paint.Align.CENTER
        val text = title.trim().ifEmpty { "ETERNO" }.take(28)
        paint.textSize = size * .11f
        val fit = (size * .82f) / max(1f, paint.measureText(text))
        if (fit < 1f) paint.textSize *= fit
        // No UI hint here: this bitmap ends up in the exported video.
        canvas.drawText(text, size / 2f, size * .54f, paint)
        return bitmap
    }
}

/** Pure source/size rules of [CoverArtTexture], tested on the JVM. */
internal enum class CoverArtSource {
    CUSTOM, ALBUM, PLACEHOLDER;

    companion object {
        /** Longest side uploaded to the GPU. */
        const val MAX_SIDE = 1024

        fun pick(customUri: String, hasAlbumArt: Boolean): CoverArtSource = when {
            customUri.startsWith("content://") || customUri.startsWith("file://") -> CUSTOM
            hasAlbumArt -> ALBUM
            else -> PLACEHOLDER
        }

        /** Power-of-two decode factor that keeps the longest side at or under [MAX_SIDE]. */
        fun sampleSize(w: Int, h: Int): Int {
            var sample = 1
            val longest = max(w, h)
            while (longest / sample > MAX_SIDE) sample *= 2
            return sample
        }

        /** Index of the smallest (1x1) mip level of a w x h texture. */
        fun mipLevels(w: Int, h: Int): Float {
            val longest = max(1, max(w, h))
            return floor(ln(longest.toDouble()) / ln(2.0) + 1e-9).toFloat()
        }

        /** UV scale that crops non-square art to its centre square. */
        fun crop(w: Int, h: Int, out: FloatArray) {
            val side = min(w, h).coerceAtLeast(1).toFloat()
            out[0] = side / w.coerceAtLeast(1)
            out[1] = side / h.coerceAtLeast(1)
        }
    }
}
