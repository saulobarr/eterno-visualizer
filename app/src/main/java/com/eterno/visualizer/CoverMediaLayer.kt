package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.opengl.GLES30
import android.opengl.GLUtils
import android.util.Log

/**
 * GL side of the background media (1.32.0): one mipmapped RGB texture whose rows
 * run top-down like a bitmap, so the stage's blur pass reads it like the cover.
 * An image is uploaded once; a video frame is converted from YUV on the GPU each
 * time the decoder hands out a new one. GL thread only.
 */
internal class CoverMediaLayer(private val context: Context?) {
    /** The picture, or 0 when nothing is ready. */
    var texture = 0; private set
    var width = 1; private set
    var height = 1; private set
    var lods = 0f; private set
    /**
     * Set when an export (strict) could not get the clip's frame: the export stops
     * with a message instead of writing a video without its background.
     */
    @Volatile var strictFailure: String? = null; private set

    private var key = ""
    private var failedKey = ""
    /** Guarded by [lock]: also released from the UI thread when the editor closes. */
    private var decoder: VideoLoopDecoder? = null
    private val lock = Any()
    private var reopenTries = 0
    private var framed = false
    /** A decoded frame waits in the planes for the GPU (the media was hidden). */
    private var pending = false
    private var mipsReady = false
    private var fbo = 0
    private val planes = IntArray(3)
    private val planeSize = IntArray(3)
    private var program = 0
    private var vao = 0
    private val size = IntArray(2)
    private val yuv = FloatArray(11)
    private val prevFbo = IntArray(1)
    private val prevView = IntArray(4)

    fun resetContext() {
        // Old names died with the context; the decoder is closed too and reopened on demand.
        texture = 0; fbo = 0; program = 0; vao = 0
        planes.fill(0); planeSize.fill(0)
        releaseDecoder()
        key = ""; framed = false; pending = false
    }

    /** Forgets everything, including a failed file, so picking it again retries. GL thread. */
    fun release() {
        deleteGl()
        releaseDecoder()
        key = ""; failedKey = ""; framed = false; pending = false; reopenTries = 0
    }

    /**
     * Gives the hardware decoder back; safe from any thread (the editor closing).
     * The GL objects stay until the next [update] or [release] on the GL thread.
     */
    fun releaseDecoder() {
        synchronized(lock) {
            decoder?.release()
            decoder = null
        }
    }

    private fun deleteGl() {
        if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
        if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        if (planes[0] != 0) GLES30.glDeleteTextures(3, planes, 0)
        texture = 0; fbo = 0; planes.fill(0); planeSize.fill(0)
    }

    /**
     * Opens [uri] (an image, or a video when [video]) and brings it to [mediaUs].
     * A video loops at [speed]; [strict] (export, thumbnail) waits for the exact frame.
     * While not [visible] the clip keeps decoding but skips the GPU work; [mips]
     * asks for the blur levels. Returns true when [texture] holds this frame.
     */
    fun update(uri: String, video: Boolean, mediaUs: Long, speed: Float, strict: Boolean,
               visible: Boolean, mips: Boolean): Boolean {
        val ctx = context ?: return false
        val wanted = (if (video) "v:" else "i:") + uri
        val closed = video && synchronized(lock) { decoder == null }
        if (wanted != key || (closed && key.isNotEmpty())) {
            // A file that failed once is not retried every frame (picking it again retries).
            val failed = failedKey
            val tries = if (wanted == key) reopenTries else 0
            release()
            failedKey = failed
            reopenTries = tries
            if (wanted == failed || !uri.startsWith("content://") && !uri.startsWith("file://")) {
                if (strict) strictFailure = "O vídeo ou a imagem do fundo não pôde ser aberto."
                return false
            }
            key = wanted
            val ok = if (video) openVideo(ctx, uri) else loadImage(ctx, uri)
            if (!ok) {
                release(); failedKey = wanted
                if (strict) strictFailure = "O vídeo ou a imagem do fundo não pôde ser aberto."
                return false
            }
        }
        if (!video) return texture != 0
        val changed: Boolean
        synchronized(lock) {
            val d = decoder ?: return false
            changed = d.seekFrame(CoverBgMedia.loopUs(mediaUs, d.durationUs, speed), strict)
            if (d.failed) {
                if (strict) strictFailure = "O vídeo do fundo parou de ser lido durante a exportação."
                // The system may take a codec back (app in the background): reopen a few times.
                d.release(); decoder = null
                if (++reopenTries > MAX_REOPEN) failedKey = wanted
                return framed && texture != 0
            }
            if (changed) pending = true
            if (pending && visible) {
                if (convert(d, mips)) { framed = true; pending = false } else framed = false
            } else if (visible && mips && !mipsReady && texture != 0) {
                // Blur turned on while the clip held still: build the levels now.
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
                GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
                mipsReady = true
            }
        }
        return framed && texture != 0
    }

    private fun openVideo(ctx: Context, uri: String): Boolean {
        val d = VideoLoopDecoder.open(ctx, uri) ?: return false
        synchronized(lock) { decoder = d }
        framed = false
        pending = false
        return true
    }

    /**
     * YUV planes to the RGB target. Leaves unit 1..3 bound to the planes (or the
     * target) and the convert program in use; the caller rebinds what it draws with.
     */
    private fun convert(d: VideoLoopDecoder, mips: Boolean): Boolean {
        val w = d.width; val h = d.height
        if (planes[0] == 0) GLES30.glGenTextures(3, planes, 0)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        val nv12 = d.interleaved
        val resize = planeSize[0] != w || planeSize[1] != h || planeSize[2] != (if (nv12) 1 else 0)
        for (i in 0 until 3) {
            if (nv12 && i == 2) continue
            val pw = if (i == 0) w else w / 2
            val ph = if (i == 0) h else h / 2
            val two = nv12 && i == 1
            val internal = if (two) GLES30.GL_RG8 else GLES30.GL_R8
            val format = if (two) GLES30.GL_RG else GLES30.GL_RED
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, planes[i])
            val buf = when (i) { 0 -> d.y; 1 -> d.u; else -> d.v }
            if (resize) {
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internal, pw, ph, 0,
                    format, GLES30.GL_UNSIGNED_BYTE, buf)
            } else {
                GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, pw, ph,
                    format, GLES30.GL_UNSIGNED_BYTE, buf)
            }
        }
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        planeSize[0] = w; planeSize[1] = h; planeSize[2] = if (nv12) 1 else 0
        CoverBgMedia.frameSize(w, h, d.rotation, size)
        if (texture == 0 || width != size[0] || height != size[1]) allocateTarget(size[0], size[1])
        if (texture == 0 || fbo == 0) return false
        if (program == 0) program = runCatching { link(VS, CONVERT) }
            .onFailure { Log.e(TAG, "Media convert shader unavailable", it) }.getOrDefault(-1)
        if (program <= 0) return false
        if (vao == 0) { val ids = IntArray(1); GLES30.glGenVertexArrays(1, ids, 0); vao = ids[0] }
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, prevFbo, 0)
        GLES30.glGetIntegerv(GLES30.GL_VIEWPORT, prevView, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(program)
        for (i in 0 until 3) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1 + i)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, planes[if (nv12 && i == 2) 1 else i])
        }
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uY"), 1)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uU"), 2)
        GLES30.glUniform1i(GLES30.glGetUniformLocation(program, "uV"), 3)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uNv12"), if (nv12) 1f else 0f)
        CoverBgMedia.yuvMatrix(d.bt709, d.fullRange, yuv)
        GLES30.glUniformMatrix3fv(GLES30.glGetUniformLocation(program, "uYuv"), 1, false, yuv, 0)
        GLES30.glUniform2f(GLES30.glGetUniformLocation(program, "uLuma"), yuv[9], yuv[10])
        GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uRot"), (d.rotation / 90).toFloat())
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        // The target leaves the framebuffer before its levels are built (no feedback on Mali).
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, prevFbo[0])
        GLES30.glViewport(prevView[0], prevView[1], prevView[2], prevView[3])
        mipsReady = false
        if (mips) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texture)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            mipsReady = true
        }
        return true
    }

    private fun allocateTarget(w: Int, h: Int) {
        if (texture != 0) GLES30.glDeleteTextures(1, intArrayOf(texture), 0)
        if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
        texture = 0; fbo = 0
        val levels = CoverArtSource.mipLevels(w, h).toInt() + 1
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, levels, GLES30.GL_RGBA8, w, h)
        params()
        val fb = IntArray(1)
        GLES30.glGenFramebuffers(1, fb, 0)
        val prev = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, prev, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fb[0])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
            GLES30.GL_TEXTURE_2D, ids[0], 0)
        val complete = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, prev[0])
        if (!complete) {
            GLES30.glDeleteFramebuffers(1, fb, 0)
            GLES30.glDeleteTextures(1, ids, 0)
            Log.w(TAG, "Media target ${w}x$h incomplete")
            return
        }
        texture = ids[0]; fbo = fb[0]
        width = w; height = h
        lods = CoverArtSource.mipLevels(w, h)
    }

    private fun params() {
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun loadImage(ctx: Context, uriString: String): Boolean {
        val bitmap = runCatching { decode(ctx, Uri.parse(uriString)) }
            .onFailure { Log.w(TAG, "Background image unavailable", it) }.getOrNull() ?: return false
        // Old errors from other passes are not this upload's.
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR) { }
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        params()
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        width = bitmap.width; height = bitmap.height
        lods = CoverArtSource.mipLevels(width, height)
        bitmap.recycle()
        if (GLES30.glGetError() != GLES30.GL_NO_ERROR) {
            GLES30.glDeleteTextures(1, ids, 0)
            return false
        }
        texture = ids[0]
        return true
    }

    private fun decode(ctx: Context, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > CoverBgMedia.MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val source = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        val orientation = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val angle = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val turned = if (angle != 0f) Bitmap.createBitmap(source, 0, 0, source.width, source.height,
            Matrix().apply { postRotate(angle) }, true).also { if (it !== source) source.recycle() }
            else source
        // 16-bit PNG / 10-bit HEIF decode to F16 or 1010102; ES 3.0 may not mipmap those.
        return if (turned.config == Bitmap.Config.ARGB_8888) turned
            else turned.copy(Bitmap.Config.ARGB_8888, false).also { turned.recycle() }
    }

    private fun link(vs: String, fs: String): Int {
        fun compile(type: Int, src: String): Int {
            val id = GLES30.glCreateShader(type)
            GLES30.glShaderSource(id, src)
            GLES30.glCompileShader(id)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(id, GLES30.GL_COMPILE_STATUS, ok, 0)
            if (ok[0] == 0) {
                val log = GLES30.glGetShaderInfoLog(id)
                GLES30.glDeleteShader(id)
                error(log)
            }
            return id
        }
        val v = compile(GLES30.GL_VERTEX_SHADER, vs)
        val f = compile(GLES30.GL_FRAGMENT_SHADER, fs)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, v)
        GLES30.glAttachShader(p, f)
        GLES30.glLinkProgram(p)
        GLES30.glDeleteShader(v)
        GLES30.glDeleteShader(f)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(p)
            GLES30.glDeleteProgram(p)
            error(log)
        }
        return p
    }

    companion object {
        private const val TAG = "EternoBgMedia"
        private const val MAX_REOPEN = 3

        const val VS = """#version 300 es
precision highp float;
out vec2 vUv;
void main() {
    vec2 p = vec2((gl_VertexID & 1) == 0 ? -1.0 : 1.0, gl_VertexID < 2 ? -1.0 : 1.0);
    vUv = p * 0.5 + 0.5;
    gl_Position = vec4(p, 0.0, 1.0);
}
"""

        /** YUV planes to RGB, turned upright; the target's rows run top-down. */
        const val CONVERT = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 frag;
uniform sampler2D uY;
uniform sampler2D uU;
uniform sampler2D uV;
uniform mat3 uYuv;
uniform vec2 uLuma;     // luma offset, luma scale
uniform float uRot;     // clockwise quarter turns that show the clip upright
uniform float uNv12;    // 1: uU holds U,V pairs (red, green) and uV is unused

void main() {
    // vUv.y = 0 is the first row of the target, which holds the top of the picture.
    vec2 d = vUv;
    vec2 s = d;
    if (uRot > 2.5) s = vec2(1.0 - d.y, d.x);
    else if (uRot > 1.5) s = vec2(1.0 - d.x, 1.0 - d.y);
    else if (uRot > 0.5) s = vec2(d.y, 1.0 - d.x);
    float luma = (textureLod(uY, s, 0.0).r - uLuma.x) * uLuma.y;
    vec2 uv2 = textureLod(uU, s, 0.0).rg;
    float cb = uv2.r - 0.5;
    float cr = (uNv12 > 0.5 ? uv2.g : textureLod(uV, s, 0.0).r) - 0.5;
    frag = vec4(clamp(uYuv * vec3(luma, cb, cr), 0.0, 1.0), 1.0);
}
"""
    }
}
