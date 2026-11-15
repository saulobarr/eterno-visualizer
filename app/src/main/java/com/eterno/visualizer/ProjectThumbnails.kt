package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Phase 3 (ChatGPT review): real project thumbnails captured from the GPU
 * preview, instead of generic art. The GL thread only blits the frame into a
 * small framebuffer and reads ~270x480 pixels; compression runs elsewhere.
 */
internal object ProjectThumbnails {
    const val WIDTH = 270
    private val pending = AtomicReference<Pair<String, File>?>(null)
    private val io = Executors.newSingleThreadExecutor()
    /** Bumped after every saved thumbnail so lists reload it. */
    val version = MutableStateFlow(0L)

    fun file(context: Context, projectId: String): File =
        File(File(context.filesDir, "thumbs"), "$projectId.jpg")

    /** Asks the live preview to capture its next frame for this project. */
    fun request(context: Context, projectId: String) {
        pending.set(projectId to file(context, projectId))
    }

    fun delete(context: Context, projectId: String) {
        runCatching { file(context, projectId).delete() }
        version.value = version.value + 1
    }

    fun load(context: Context, projectId: String): Bitmap? {
        val f = file(context, projectId)
        if (!f.isFile) return null
        return runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull()
    }

    /** Thumbnail size for a frame, keeping its aspect ratio. */
    fun sizeFor(frameW: Int, frameH: Int): Pair<Int, Int> {
        val w = minOf(WIDTH, frameW.coerceAtLeast(1))
        val h = (w.toLong() * frameH / frameW.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        return w to h
    }

    private var fbo = 0
    private var tex = 0
    private var texW = 0
    private var texH = 0

    /** GL thread, after the frame is drawn into the default framebuffer. */
    fun captureIfRequested(frameW: Int, frameH: Int) {
        val job = pending.getAndSet(null) ?: return
        runCatching {
            val (w, h) = sizeFor(frameW, frameH)
            if (fbo == 0 || texW != w || texH != h || !GLES30.glIsFramebuffer(fbo)) {
                if (tex != 0) GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
                if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
                val t = IntArray(1); GLES30.glGenTextures(1, t, 0); tex = t[0]
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, w, h, 0,
                    GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
                val f = IntArray(1); GLES30.glGenFramebuffers(1, f, 0); fbo = f[0]
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                    GLES30.GL_TEXTURE_2D, tex, 0)
                texW = w; texH = h
            }
            val previous = IntArray(1)
            GLES30.glGetIntegerv(GLES30.GL_FRAMEBUFFER_BINDING, previous, 0)
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, 0)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fbo)
            GLES30.glBlitFramebuffer(0, 0, frameW, frameH, 0, 0, w, h,
                GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR)
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fbo)
            val buffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buffer)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, previous[0])
            io.execute { save(buffer, w, h, job.second) }
        }
    }

    private fun save(buffer: ByteBuffer, w: Int, h: Int, target: File) {
        runCatching {
            buffer.rewind()
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp.copyPixelsFromBuffer(buffer)
            // GL rows start at the bottom.
            val flipped = Bitmap.createBitmap(bmp, 0, 0, w, h,
                android.graphics.Matrix().apply { preScale(1f, -1f) }, false)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.outputStream().use { flipped.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
            bmp.recycle(); flipped.recycle()
            version.value = version.value + 1
        }
    }

    /** GL context lost: the objects are gone with it. */
    fun resetContext() { fbo = 0; tex = 0; texW = 0; texH = 0 }
}
