package com.eterno.visualizer

import android.content.Context
import android.media.Image
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Background video (1.32.0): decodes the creator's clip into YUV planes for the
 * frame whose time is the latest at or before the loop position asked for.
 *
 * The frame chosen depends only on the requested time, so the preview and the
 * export (which asks in strict mode and waits for the exact frame) agree. The
 * preview has a small time budget per frame and may show the previous frame for
 * a moment when the phone can't keep up; it never shows a frame from the future.
 *
 * Used on the GL thread only.
 */
internal class VideoLoopDecoder private constructor(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    val durationUs: Long,
    /** Clockwise rotation (0, 90, 180, 270) to show the clip upright. */
    val rotation: Int
) {
    /** Planes of the last frame handed out (tight rows, no padding). */
    var width = 0; private set
    var height = 0; private set
    var bt709 = true; private set
    var fullRange = false; private set
    val y: ByteBuffer get() = yBuf
    val u: ByteBuffer get() = uBuf
    val v: ByteBuffer get() = vBuf
    /**
     * True when [u] holds the chroma as interleaved U,V pairs (NV12, the usual
     * hardware output): uploaded as one two-channel plane, no byte-by-byte copy.
     */
    var interleaved = false; private set

    private var yBuf: ByteBuffer = ByteBuffer.allocateDirect(1)
    private var uBuf: ByteBuffer = ByteBuffer.allocateDirect(1)
    private var vBuf: ByteBuffer = ByteBuffer.allocateDirect(1)
    private var row = ByteArray(0)
    private var tight = ByteArray(0)
    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var outputDone = false
    /** An output frame later than the last request, kept for the next one. */
    private var aheadIndex = -1
    private var aheadPts = 0L
    /** Time of the frame now in the planes; NONE right after open or a seek. */
    private var shownPts = NONE
    private var broken = false
    /** True until the first request: the extractor still sits at the start of the clip. */
    private var fresh = true

    /**
     * Brings the planes to the frame for [targetUs] (inside 0..durationUs).
     * Returns true when the planes changed and must be uploaded again.
     */
    fun seekFrame(targetUs: Long, strict: Boolean): Boolean {
        if (broken) return false
        return runCatching { step(targetUs.coerceIn(0L, durationUs), strict) }
            .onFailure { broken = true; Log.w(TAG, "Video decode failed", it) }
            .getOrDefault(false)
    }

    val failed: Boolean get() = broken

    private fun step(target: Long, strict: Boolean): Boolean {
        // Backwards (the loop wrapped, or the user scrubbed) or a long jump ahead; the
        // first request also seeks (a thumbnail or a preview opened mid-song).
        if (fresh) { fresh = false; if (target > 0L) seek(target) }
        else if (shownPts != NONE && (target < shownPts || target - shownPts > JUMP_US)) seek(target)
        var candidate = -1
        var candidatePts = 0L
        if (aheadIndex >= 0) {
            if (aheadPts <= target) { candidate = aheadIndex; candidatePts = aheadPts; aheadIndex = -1 }
            else if (shownPts != NONE) return false
        }
        val begin = SystemClock.elapsedRealtime()
        // Strict (export): the clock restarts at every frame out of the codec, so only a
        // codec that stops producing frames ends the wait.
        var progress = begin
        val budget = if (strict) STRICT_BUDGET_MS else PREVIEW_BUDGET_MS
        while (aheadIndex < 0 && !outputDone) {
            feed()
            val out = codec.dequeueOutputBuffer(info, if (strict) 10_000L else 500L)
            when {
                out >= 0 -> {
                    progress = SystemClock.elapsedRealtime()
                    val eos = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (eos) outputDone = true
                    if (info.size <= 0 && eos) { codec.releaseOutputBuffer(out, false); break }
                    val pts = info.presentationTimeUs
                    if (pts <= target || (candidate < 0 && shownPts == NONE)) {
                        if (candidate >= 0) codec.releaseOutputBuffer(candidate, false)
                        candidate = out; candidatePts = pts
                        if (pts > target) break
                    } else {
                        aheadIndex = out; aheadPts = pts
                    }
                }
                out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> readColor(codec.outputFormat)
                else -> if (strict && SystemClock.elapsedRealtime() - progress > budget) {
                    // An export never writes a wrong frame in silence.
                    error("Video frame at $target us did not arrive")
                }
            }
            if (!strict && SystemClock.elapsedRealtime() - begin > budget) break
        }
        // A clip whose first frame starts a little after zero: show that frame.
        if (candidate < 0 && shownPts == NONE && aheadIndex >= 0) {
            candidate = aheadIndex; candidatePts = aheadPts; aheadIndex = -1
        }
        if (candidate < 0) return false
        val image = codec.getOutputImage(candidate)
        val ok = image != null && copy(image)
        image?.close()
        codec.releaseOutputBuffer(candidate, false)
        if (ok) shownPts = candidatePts
        return ok
    }

    private fun feed() {
        while (!inputDone) {
            val index = codec.dequeueInputBuffer(0L)
            if (index < 0) return
            val buffer = codec.getInputBuffer(index) ?: return
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) {
                codec.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
        }
    }

    private fun seek(target: Long) {
        extractor.seekTo(target, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        // flush() returns every held buffer to the codec.
        codec.flush()
        aheadIndex = -1
        inputDone = false
        outputDone = false
        shownPts = NONE
    }

    private fun readColor(format: MediaFormat) {
        if (format.containsKey(MediaFormat.KEY_COLOR_STANDARD))
            bt709 = format.getInteger(MediaFormat.KEY_COLOR_STANDARD) == MediaFormat.COLOR_STANDARD_BT709
        if (format.containsKey(MediaFormat.KEY_COLOR_RANGE))
            fullRange = format.getInteger(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL
    }

    /** Copies the cropped planes into tight buffers (any row and pixel stride). */
    private fun copy(image: Image): Boolean {
        val planes = image.planes
        if (planes.size < 3) return false
        val crop = image.cropRect
        val w = crop.width() and 1.inv()
        val h = crop.height() and 1.inv()
        if (w < 2 || h < 2) return false
        if (w != width || h != height) {
            width = w; height = h
            yBuf = ByteBuffer.allocateDirect(w * h).order(ByteOrder.nativeOrder())
            uBuf = ByteBuffer.allocateDirect(1)
            vBuf = ByteBuffer.allocateDirect(w / 2 * h / 2).order(ByteOrder.nativeOrder())
        }
        plane(planes[0], crop.left, crop.top, w, h, yBuf)
        interleaved = nv12(planes[1], planes[2])
        if (interleaved) {
            if (uBuf.capacity() < w * (h / 2)) uBuf = ByteBuffer.allocateDirect(w * (h / 2)).order(ByteOrder.nativeOrder())
            pairs(planes[1], planes[2], crop.left / 2, crop.top / 2, w / 2, h / 2, uBuf)
        } else {
            if (uBuf.capacity() < w / 2 * h / 2) uBuf = ByteBuffer.allocateDirect(w / 2 * h / 2).order(ByteOrder.nativeOrder())
            plane(planes[1], crop.left / 2, crop.top / 2, w / 2, h / 2, uBuf)
            plane(planes[2], crop.left / 2, crop.top / 2, w / 2, h / 2, vBuf)
        }
        return true
    }

    /** U and V share one buffer as U,V,U,V... (V starts one byte after U). */
    private fun nv12(u: Image.Plane, v: Image.Plane): Boolean {
        if (u.pixelStride != 2 || v.pixelStride != 2 || u.rowStride != v.rowStride) return false
        val ub = u.buffer; val vb = v.buffer
        val n = minOf(ub.limit() - 1, vb.limit())
        if (n < 16) return false
        for (k in 0 until 16) {
            val i = (k.toLong() * (n - 1) / 15).toInt() and 1.inv()
            if (i + 1 >= ub.limit() || i >= vb.limit()) return false
            if (vb.get(i) != ub.get(i + 1)) return false
        }
        return true
    }

    /** Rows of U,V pairs, tight; a short last row borrows its final V from the V plane. */
    private fun pairs(u: Image.Plane, v: Image.Plane, x0: Int, y0: Int, w: Int, h: Int, dst: ByteBuffer) {
        val src = u.buffer
        val rs = u.rowStride
        val bytes = w * 2
        if (row.size < bytes) row = ByteArray(bytes)
        dst.clear()
        for (r in 0 until h) {
            val at = (y0 + r) * rs + x0 * 2
            val n = minOf(bytes, src.limit() - at)
            if (n <= 0) break
            src.position(at)
            src.get(row, 0, n)
            if (n < bytes) row[bytes - 1] = v.buffer.get((at + bytes - 2).coerceAtMost(v.buffer.limit() - 1))
            dst.put(row, 0, bytes)
        }
        dst.position(0)
        dst.limit(bytes * h)
    }

    private fun plane(p: Image.Plane, x0: Int, y0: Int, w: Int, h: Int, dst: ByteBuffer) {
        val src = p.buffer
        val rs = p.rowStride
        val ps = p.pixelStride
        dst.clear()
        val need = (w - 1) * ps + 1
        if (row.size < need) row = ByteArray(need)
        if (tight.size < w) tight = ByteArray(w)
        for (r in 0 until h) {
            val at = (y0 + r) * rs + x0 * ps
            if (at + need > src.limit()) break
            src.position(at)
            if (ps == 1) {
                src.get(row, 0, w)
                dst.put(row, 0, w)
            } else {
                src.get(row, 0, need)
                var i = 0
                while (i < w) { tight[i] = row[i * ps]; i++ }
                dst.put(tight, 0, w)
            }
        }
        // Rows the plane didn't have (a short last row) stay as they were.
        dst.position(0)
        dst.limit(w * h)
    }

    fun release() {
        runCatching { codec.stop() }
        runCatching { codec.release() }
        runCatching { extractor.release() }
    }

    companion object {
        private const val TAG = "EternoBgVideo"
        private const val NONE = Long.MIN_VALUE
        /** A jump forward longer than this seeks instead of decoding through. */
        private const val JUMP_US = 2_000_000L
        private const val PREVIEW_BUDGET_MS = 4L
        private const val STRICT_BUDGET_MS = 3_000L

        fun open(context: Context, uriString: String): VideoLoopDecoder? {
            val uri = Uri.parse(uriString)
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            return runCatching {
                extractor.setDataSource(context, uri, null)
                val track = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
                } ?: error("no video track")
                extractor.selectTrack(track)
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: error("no mime")
                var duration = if (format.containsKey(MediaFormat.KEY_DURATION))
                    format.getLong(MediaFormat.KEY_DURATION) else 0L
                var rotation = 0
                runCatching {
                    MediaMetadataRetriever().apply {
                        setDataSource(context, uri)
                        rotation = extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                            ?.toIntOrNull() ?: 0
                        if (duration <= 0L) duration = (extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) * 1000L
                        release()
                    }
                }
                if (duration < CoverBgMedia.MIN_VIDEO_US) error("clip too short")
                format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    android.media.MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                val created = MediaCodec.createDecoderByType(mime)
                codec = created
                created.configure(format, null, null, 0)
                created.start()
                VideoLoopDecoder(extractor, created, duration, ((rotation % 360) + 360) % 360).also {
                    it.readColor(format)
                    if (!format.containsKey(MediaFormat.KEY_COLOR_STANDARD) &&
                        format.containsKey(MediaFormat.KEY_HEIGHT))
                        it.bt709 = format.getInteger(MediaFormat.KEY_HEIGHT) >= 720
                }
            }.onFailure {
                Log.w(TAG, "Video unavailable", it)
                runCatching { codec?.release() }
                runCatching { extractor.release() }
            }.getOrNull()
        }
    }
}
