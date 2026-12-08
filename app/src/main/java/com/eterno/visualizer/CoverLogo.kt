package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log
import java.io.File
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Cover Stage channel logo (1.8.0): the creator's logo image in a corner, with a
 * light animation driven by media time and the analysed kick (preview = MP4).
 */
enum class CoverLogoAnim(val label: String, val subtitle: String, val shaderValue: Float) {
    STATIC("Parado", "O logo fica fixo no canto", 0f),
    PULSE("Pulsar", "Cresce um pouco a cada kick e volta", 1f),
    FLOAT("Flutuar", "Sobe e desce devagar, sem parar", 2f),
    SWING("Balançar", "Inclina de um lado para o outro no ritmo lento", 3f),
    GLOW("Brilho", "Um brilho branco acende no kick", 4f),
    GLITCH("Glitch", "Separa as cores e treme por um instante no kick", 5f)
}

internal object CoverLogo {
    fun haloLod(w: Int, h: Int): Float =
        (kotlin.math.ln(max(1f, max(w, h) * .06f)) / kotlin.math.ln(2f)).coerceIn(0f, 8f)

    /** scale, rotation (rad), y offset (frame-height), glow, glitch. */
    const val SIZE = 5

    fun height(c: CoverStageControls) = .05f + .17f * c.logoSize

    fun motion(c: CoverStageControls, mediaSec: Float, kickEnv: Float, out: FloatArray) {
        out.fill(0f); out[0] = 1f
        val a = c.logoAnimAmount
        val k = kickEnv.coerceIn(0f, 1.5f)
        when (c.logoAnim) {
            CoverLogoAnim.STATIC -> Unit
            CoverLogoAnim.PULSE -> out[0] = 1f + .16f * a * k
            CoverLogoAnim.FLOAT -> out[2] = .012f * a * sin(2f * PI.toFloat() * mediaSec / 3.2f)
            CoverLogoAnim.SWING -> out[1] = .14f * a * sin(2f * PI.toFloat() * mediaSec / 2.6f)
            CoverLogoAnim.GLOW -> { out[0] = 1f + .04f * a * k; out[3] = a * k }
            CoverLogoAnim.GLITCH -> out[4] = if (a * k > .02f) a * k else 0f
        }
    }
}

/**
 * The logo texture (unit 2 in the stage pass), mipmapped, original aspect.
 * GL thread only; after a context loss call [resetContext].
 */
internal class CoverLogoTexture(private val context: Context?) {
    var id = 0
        private set
    var aspect = 1f
        private set
    /** Mip level whose texel is ~6% of the logo: the same halo at any image size. */
    var haloLod = 3.5f
        private set
    private var key: String? = null

    val ready: Boolean get() = id != 0

    fun resetContext() { id = 0; key = null }

    fun release() {
        if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
        resetContext()
    }

    /** Loads [uri] once per change; a failed image is not retried every frame. */
    fun ensure(uri: String): Boolean {
        if (uri == key) return id != 0
        key = uri
        val bitmap = decode(uri)
        if (bitmap == null) {
            if (id != 0) GLES30.glDeleteTextures(1, intArrayOf(id), 0)
            id = 0
            return false
        }
        if (id == 0) {
            val ids = IntArray(1)
            GLES30.glGenTextures(1, ids, 0)
            id = ids[0]
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        // Android bitmaps are premultiplied; the stage shader composites premultiplied.
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        aspect = bitmap.width / max(1f, bitmap.height.toFloat())
        haloLod = CoverLogo.haloLod(bitmap.width, bitmap.height)
        bitmap.recycle()
        return true
    }

    private fun decode(uriString: String): Bitmap? {
        val ctx = context ?: return null
        fun open() = when {
            uriString.startsWith("content://") -> ctx.contentResolver.openInputStream(Uri.parse(uriString))
            uriString.startsWith("file://") -> {
                // Same rule as the other logos: only PNGs our importer wrote privately.
                val dir = File(ctx.filesDir, "eterno_reference_assets").canonicalFile
                val file = File(Uri.parse(uriString).path ?: return null).canonicalFile
                if (file.parentFile == dir && file.extension == "png") file.inputStream() else null
            }
            else -> null
        }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
            val options = BitmapFactory.Options().apply {
                inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / 1024)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching null
            if (raw.config == Bitmap.Config.ARGB_8888) raw
            else raw.copy(Bitmap.Config.ARGB_8888, false).also { raw.recycle() }
        }.onFailure { Log.w("EternoCover", "Logo inacessível", it) }.getOrNull()
    }
}
