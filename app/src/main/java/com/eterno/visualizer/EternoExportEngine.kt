package com.eterno.visualizer

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLExt
import android.view.Surface
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import java.nio.ByteBuffer
import kotlin.math.max

internal data class EternoExportOptions(
    val size: ExportSize = ExportSize.PORTRAIT_1080,
    val fps: Int = 30,
    val bitrateMbps: Int = 12,
    val exportAudio: Boolean = true,
    val audioBitrateKbps: Int = 192,
    val startMs: Long = 0L,
    val endMs: Long,
    val fileName: String = "Eterno_Studio.mp4",
    val codec: ExportCodec = ExportCodec.AVC,
    val customWidth: Int? = null,
    val customHeight: Int? = null,
    val rateMode: ExportRateMode? = null,
    val gopSeconds: Int = 1,
    /** Exact MediaCodec name chosen by the creator, or null for automatic. */
    val encoderName: String? = null,
    /** One-tap TikTok clips hide the clock: it would restart from the clip start. */
    val hideTimecode: Boolean = false
) {
    init {
        require(fps in listOf(24,25,30,48,50,60))
        require(bitrateMbps in 2..90)
        require(gopSeconds in 1..10)
        require(!exportAudio || codec.supportsAac) {
            "Este contêiner não aceita a faixa AAC"
        }
        require((customWidth == null) == (customHeight == null))
        if (customWidth != null) require(
            EternoCustomDimensions.problem(customWidth,customHeight) == null) {
            EternoCustomDimensions.problem(customWidth,customHeight) ?: ""
        }
        require(audioBitrateKbps in 96..384)
        require(startMs >= 0 && endMs > startMs)
        require(endMs - startMs <= MAX_DURATION_MS) { "Limite experimental: 120 minutos por vídeo" }
    }
    companion object {
        const val MAX_DURATION_MS = 120L * 60_000L
        const val MAX_FRAMES = 432_000
    }
    fun plan() = ExportPlan(size, fps, (endMs - startMs) * 1000L,
        startMs * 1000L, customWidth ?: size.width, customHeight ?: size.height)
}

/** Reuses the exact GLES renderer from the preview, but uses an independent EGL context
 * and a video encoder input surface. Every frame is rendered at a fixed MEDIA timestamp.
 * No screen recording, no ExoPlayer polling, no frame-step delta clock.
 */
internal object EternoExportEngine {
    suspend fun export(
        context: Context,
        sourceAudio: Uri,
        destination: Uri,
        settings: VisualizerSettings,
        beatSync: BeatSyncBridge,
        options: EternoExportOptions,
        onProgress: (Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        require(options.codec.allowedOnAndroid(android.os.Build.VERSION.SDK_INT,
            options.exportAudio)) { "Codec ou contêiner não disponível neste Android" }
        require(beatSync.hasTimeline()) { "Aguarde o BeatSync concluir a análise PCM antes de exportar" }
        val plan = options.plan()
        require(plan.frameCount in 1..EternoExportOptions.MAX_FRAMES) { "Intervalo de exportação inválido" }
        onProgress(1)
        val audio = if (options.exportAudio) {
            // 1.55.0: optional YouTube loudness, one gain for the exported stretch.
            val gain = if (ExportLoudness.enabled(context)) runCatching {
                val (lufs, peak) = ExportLoudness.measure(context, sourceAudio,
                    options.startMs * 1000L, options.endMs * 1000L)
                ExportLoudness.linear(ExportLoudness.gainDb(lufs, peak))
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it
                android.util.Log.w("EternoExport", "Loudness measure failed; exporting as is", it) }
                .getOrDefault(1f) else 1f
            // 1.58.0: a Lyrics video's fade in / out also fades the sound, on the same curve.
            val fade = settings.lyrics.background.fade
            val fadeAudio = settings.scene == StudioScene.LYRICS && fade.active && fade.audio
            ExportAudioTrackBuilder.prepare(context, sourceAudio,
                options.startMs * 1000L, options.endMs * 1000L,
                options.audioBitrateKbps * 1000, gain,
                if (fadeAudio) (fade.inSec * 1e6f).toLong() else 0L,
                if (fadeAudio) (fade.outSec * 1e6f).toLong() else 0L,
                // The picture fades over first → last frame (hookWindowUs): the same length here.
                plan.timeUs(plan.frameCount - 1L) - plan.timeUs(0L))
        } else null
        try {
        currentCoroutineContext().ensureActive()
        onProgress(8)

        // Never silently downscale or change FPS/codec. Bitrate is limited to
        // what the encoder declares, and if one encoder refuses the profile the
        // next encoder of the SAME codec is tried (e.g. c2.mtk → OMX.MTK →
        // c2.android → OMX.google).
        val candidates = EternoEncoderSupport.candidates(
            options.codec, plan.outputWidth, plan.outputHeight,
            options.fps, options.encoderName)
        fun discardDestination() =
            runCatching { context.contentResolver.delete(destination, null, null) }
        if (candidates.isEmpty()) throw IllegalArgumentException(
            "Nenhum codificador ${options.codec.label} deste aparelho aceita " +
            "${plan.outputWidth}×${plan.outputHeight} / ${options.fps} FPS. " +
            "Escolha outro tamanho ou codec.").also { discardDestination() }
        fun formatFor(info: MediaCodecInfo): MediaFormat =
            MediaFormat.createVideoFormat(options.codec.mime,
                plan.outputWidth, plan.outputHeight).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, EternoEncoderSupport.clampBitrate(
                info, options.codec, options.bitrateMbps * 1_000_000))
            setInteger(MediaFormat.KEY_FRAME_RATE, options.fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, options.gopSeconds)
            val encoderCaps = runCatching {
                info.getCapabilitiesForType(options.codec.mime).encoderCapabilities
            }.getOrNull()
            val mode = options.rateMode
            if (mode != null && encoderCaps?.isBitrateModeSupported(mode.androidCode) == true) {
                setInteger(MediaFormat.KEY_BITRATE_MODE, mode.androidCode)
            } else if (encoderCaps?.isBitrateModeSupported(
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR) == true) {
                setInteger(MediaFormat.KEY_BITRATE_MODE,
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
            }
        }
        val refusals = mutableListOf<String>()
        var opened: Triple<MediaCodec, Surface, MediaCodecInfo>? = null
        for (info in candidates) {
            currentCoroutineContext().ensureActive()
            var trial: MediaCodec? = null
            var trialSurface: Surface? = null
            try {
                trial = MediaCodec.createByCodecName(info.name)
                trial.configure(formatFor(info), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                trialSurface = trial.createInputSurface()
                trial.start()
                opened = Triple(trial, trialSurface, info)
                break
            } catch (error: Exception) {
                android.util.Log.w("EternoExport", "Encoder ${info.name} recusou", error)
                refusals += info.name
                runCatching { trialSurface?.release() }
                runCatching { trial?.release() }
            }
        }
        if (opened == null) discardDestination()
        val (encoder, encoderSurface, usedEncoder) = opened ?: throw IllegalArgumentException(
            "Os codificadores ${refusals.joinToString()} recusaram " +
            "${options.codec.label} em ${plan.outputWidth}×${plan.outputHeight} / " +
            "${options.fps} FPS. Escolha outro tamanho, FPS ou codec.")
        android.util.Log.i("EternoExport", "Exportando com ${usedEncoder.name}")
        val codecStarted = true
        var surface: Surface? = encoderSurface
        var egl: EternoEncoderEgl? = null
        var muxer: MediaMuxer? = null
        var startedMuxer = false
        var success = false
        var validationFailure: Exception? = null
        val parcel = runCatching {
            context.contentResolver.openFileDescriptor(destination, "rw")
                ?: error("Não foi possível abrir o arquivo de destino")
        }.getOrElse { error ->
            runCatching { encoder.stop() }
            runCatching { encoderSurface.release() }
            runCatching { encoder.release() }
            throw error
        }
        var exportRenderer: EternoGpuRenderer? = null
        try {
            egl = EternoEncoderEgl(requireNotNull(surface))
            egl.makeCurrent()
            muxer = MediaMuxer(parcel.fileDescriptor,
                if (options.codec.container == "webm")
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
                else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val writer = requireNotNull(muxer)
            val audioTrack = audio?.let { writer.addTrack(it.format) } ?: -1
            var audioCursor = 0
            var videoTrack = -1
            val info = MediaCodec.BufferInfo()
            var videoDone = false
            var framesEmitted = 0L
            val emptyFlow = MutableStateFlow(List(64) { 0f })
            val renderer = EternoGpuRenderer(emptyFlow, beatSync, context.applicationContext)
            exportRenderer = renderer
            renderer.strictMedia = true
            renderer.albumArtPin = AlbumArtStore.current
            renderer.settings = settings.copy(
                gpuPreviewEnabled = true, beatSyncEnabled = true,
                // Keep preview geometry, particle counts and smoothing choices.
                // Export still rasterizes at native requested resolution.
                showPerformanceHud = false
            )
            renderer.onSurfaceCreated(null, null)
            renderer.onSurfaceChanged(null, plan.outputWidth, plan.outputHeight)

            // The video encoder output format is only known when it reports FORMAT_CHANGED.
            // Muxer tracks must be registered BEFORE muxer.start().
            fun writeAudioUntil(timeUs: Long) {
                if (!startedMuxer || audio == null) return
                while (audioCursor < audio.samples.size && audio.samples[audioCursor].ptsUs <= timeUs) {
                    val item = audio.samples[audioCursor++]
                    val payload=audio.data(item)
                    val meta = MediaCodec.BufferInfo().apply {
                        set(0,item.size,item.ptsUs,item.flags)
                    }
                    writer.writeSampleData(audioTrack,payload,meta)
                }
            }
            fun drainVideo(waitUs: Long): Boolean {
                var drewOutput = false
                while (true) {
                    val index = encoder.dequeueOutputBuffer(info, waitUs)
                    when {
                        index == MediaCodec.INFO_TRY_AGAIN_LATER -> return drewOutput
                        index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!startedMuxer) { "Formato de vídeo alterado após iniciar MP4" }
                            videoTrack = writer.addTrack(encoder.outputFormat)
                            writer.start()
                            startedMuxer = true
                            drewOutput = true
                        }
                        index >= 0 -> {
                            if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                            if (info.size > 0) {
                                check(startedMuxer && videoTrack >= 0) { "Muxer não iniciado" }
                                writeAudioUntil(info.presentationTimeUs)
                                val encoded = encoder.getOutputBuffer(index)
                                    ?: error("Buffer de vídeo ausente")
                                encoded.position(info.offset)
                                encoded.limit(info.offset + info.size)
                                writer.writeSampleData(videoTrack, encoded, info)
                            }
                            videoDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            encoder.releaseOutputBuffer(index, false)
                            drewOutput = true
                            if (videoDone) return drewOutput
                        }
                        else -> return drewOutput
                    }
                }
            }

            // Render/drain interleave: the output queue is drained before and after swap.
            // 1.43.0: the hook and the loop follow the exported window, not the whole track.
            if (plan.frameCount > 0L) renderer.hookWindowUs = longArrayOf(plan.timeUs(0L), plan.timeUs(plan.frameCount - 1L))
            for (frame in 0L until plan.frameCount) {
                currentCoroutineContext().ensureActive()
                drainVideo(0L)
                renderer.fixedMediaTimeUs = plan.timeUs(frame)
                renderer.onDrawFrame(null)
                // 1.32.0: never a video that silently lost its background clip.
                renderer.mediaFailure?.let { error(it) }
                if (frame == 0L) {
                    check(renderer.hasNativeRasterTarget()) {
                        "A GPU não consegue renderizar no tamanho nativo " +
                        "${plan.outputWidth}×${plan.outputHeight}. " +
                        "A exportação foi interrompida para não gerar vídeo " +
                        "com resolução artificial. Selecione um tamanho menor."
                    }
                }
                EGLExt.eglPresentationTimeANDROID(egl.display,
                    egl.window, frame * 1_000_000_000L / options.fps)
                check(egl.swapBuffers()) { "Falha ao enviar quadro para o codificador" }
                framesEmitted++
                drainVideo(0L)
                val percent = (8 + framesEmitted * 90 / max(1L, plan.frameCount)).toInt()
                if (frame % options.fps == 0L || frame + 1 == plan.frameCount) onProgress(percent)
            }
            encoder.signalEndOfInputStream()
            var emptyLoops = 0
            while (!videoDone) {
                currentCoroutineContext().ensureActive()
                if (drainVideo(10_000L)) emptyLoops = 0 else emptyLoops++
                check(emptyLoops < 800) { "O codificador de vídeo não finalizou" }
            }
            check(startedMuxer) { "MP4 não foi iniciado" }
            writeAudioUntil(Long.MAX_VALUE)
            onProgress(99)
            writer.stop()
            startedMuxer = false
            success = true
        } finally {
            // 1.32.0: the background video holds a hardware decoder; give it back first.
            runCatching { exportRenderer?.releaseMedia() }
            runCatching { egl?.release() }
            runCatching { surface?.release() }
            if (codecStarted) runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (startedMuxer) runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { parcel.close() }
            if(success) {
                validationFailure=runCatching {
                    EternoOutputValidator.verify(context,destination,plan,options.codec,
                        options.exportAudio)
                }.exceptionOrNull() as? Exception
                if(validationFailure != null) success=false
            }
            if (!success) runCatching { context.contentResolver.delete(destination, null, null) }
        }
        validationFailure?.let { throw it }
        onProgress(100)
        } finally {
            audio?.close()
        }
    }
}

/** OpenGL ES 3 recordable EGL window surface bound to MediaCodec input Surface. */
private class EternoEncoderEgl(surface: Surface) {
    private val displayHandle = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: android.opengl.EGLConfig
    private val contextHandle: android.opengl.EGLContext
    private val windowHandle: android.opengl.EGLSurface
    val display get() = displayHandle
    val window get() = windowHandle

    init {
        check(displayHandle != EGL14.EGL_NO_DISPLAY) { "EGL indisponível" }
        check(EGL14.eglInitialize(displayHandle, IntArray(2), 0, IntArray(2), 0)) { "EGL não inicializou" }
        val attributes = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, 0x0040, // EGL_OPENGL_ES3_BIT_KHR
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<android.opengl.EGLConfig>(1)
        val count = IntArray(1)
        check(EGL14.eglChooseConfig(displayHandle, attributes, 0, configs, 0, 1, count, 0) && count[0] > 0) {
            "EGL recordable ES3 não suportado"
        }
        config = requireNotNull(configs[0])
        contextHandle = EGL14.eglCreateContext(displayHandle, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE), 0)
        check(contextHandle != EGL14.EGL_NO_CONTEXT) { "Não foi possível criar OpenGL ES 3" }
        windowHandle = EGL14.eglCreateWindowSurface(displayHandle, config, surface,
            intArrayOf(EGL14.EGL_NONE), 0)
        check(windowHandle != EGL14.EGL_NO_SURFACE) { "Não foi possível criar superfície do vídeo" }
    }

    fun makeCurrent() {
        check(EGL14.eglMakeCurrent(displayHandle, windowHandle, windowHandle, contextHandle)) {
            "Falha ao ativar EGL de exportação"
        }
    }

    fun swapBuffers(): Boolean = EGL14.eglSwapBuffers(displayHandle, windowHandle)

    fun release() {
        EGL14.eglMakeCurrent(displayHandle, EGL14.EGL_NO_SURFACE,
            EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(displayHandle, windowHandle)
        EGL14.eglDestroyContext(displayHandle, contextHandle)
        EGL14.eglReleaseThread()
        EGL14.eglTerminate(displayHandle)
    }
}
