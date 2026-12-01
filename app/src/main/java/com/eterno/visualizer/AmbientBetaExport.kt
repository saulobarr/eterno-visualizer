package com.eterno.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGLExt
import android.opengl.GLES30 as GL
import android.opengl.GLUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

internal object AmbientBetaExport {
    const val FPS=30
    /** Output widths offered (16:9). 1440p only when the device's AVC encoder declares the size. */
    val WIDTHS=listOf(1280,1920,2560)
    /** Lengths offered when no audio is attached (the loop is repeated, not re-rendered). */
    val SILENT_SECONDS=listOf(15,30,600,1800,3600)
    fun bitrateFor(width:Int)=when { width>=2560 -> 9_000_000; width>=1920 -> 4_500_000; else -> 2_500_000 }
    fun supports(width:Int):Boolean = width<=1920 || EternoEncoderSupport.encodersFor(ExportCodec.AVC)
        .any { EternoEncoderSupport.fit(it,ExportCodec.AVC,width,width*9/16,FPS)!=EncoderFit.NONE }
    fun framePts(frame:Long)=frame*1_000_000L/FPS
    fun framesFor(durationUs:Long)=(durationUs*FPS+999_999L)/1_000_000L
    fun audioDuration(context:Context,uri:Uri):Long {
        val retriever=MediaMetadataRetriever()
        try {
            retriever.setDataSource(context,uri)
            return (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?: error("Não foi possível ler a duração do áudio"))*1000L
        } finally { retriever.release() }
    }
    /** A single encoded closed-GOP loop is reused. No 1h bitmap sequence or raw video cache. */
    suspend fun export(context:Context,cfg:AmbientConfig,output:Uri,width:Int,
                       includeAudio:Boolean,silentSeconds:Int=cfg.loopSeconds,
                       progress:(Int,String)->Unit) = withContext(Dispatchers.IO) {
        require(width in WIDTHS) { "Resolução não suportada" }
        require(supports(width)) { "O encoder deste aparelho não declara suporte a ${width}×${width*9/16}." }
        val height=width*9/16
        val audioUri=cfg.audioUri.takeIf { includeAudio && it.isNotBlank() }?.let(Uri::parse)
        val durationUs=audioUri?.let { audioDuration(context,it) }
            ?: silentSeconds.coerceIn(cfg.loopSeconds,3600)*1_000_000L
        require(durationUs in 1..3_600_000_000L) { "A Beta aceita até 60 minutos por exportação" }
        val bitrate=bitrateFor(width)
        // SAF may point to a different disk: this is only a conservative internal spool check.
        require(context.cacheDir.usableSpace>64L*1024*1024 + durationUs/1_000_000L*25_000L + cfg.loopSeconds*bitrate/8L) {
            "Armazenamento interno insuficiente para preparar o áudio e o loop."
        }
        val loop=File.createTempFile("ambient-loop-",".mp4",context.cacheDir)
        var photo:Bitmap?=null
        var track:ExportAudioTrack?=null
        try {
            progress(0,"Preparando composição")
            photo=ambientReadImage(context,cfg.imageUri)
            require(cfg.imageUri.isBlank() || photo!=null) { "Imagem indisponível" }
            val count=cfg.loopSeconds*FPS
            val sprites=AndroidAmbientSprites(context)
            try {
                AmbientPainter(cfg,photo,width,height,sprites).use { painter ->
                    encodeLoop(loop,painter,count,bitrate) { percent -> progress(percent*45/100,"Renderizando apenas o loop") }
                }
            } finally { sprites.clear() }
            photo?.recycle();photo=null
            if(audioUri!=null) {
                progress(46,"Preparando áudio AAC")
                track=ExportAudioTrackBuilder.prepare(context,audioUri,0L,durationUs,192_000,300_000)
            }
            progress(62,"Montando vídeo final sem recodificar o loop")
            muxLoop(context,output,loop,track,durationUs,count) { percent ->
                progress(62+percent*37/100,"Montando vídeo final")
            }
            progress(100,"MP4 salvo")
        } finally { track?.close();photo?.recycle();loop.delete() }
    }

    private suspend fun encodeLoop(file:File,painter:AmbientPainter,count:Int,bitrate:Int,progress:(Int)->Unit) {
        val format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,painter.width,painter.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE,bitrate);setInteger(MediaFormat.KEY_FRAME_RATE,FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
            setInteger(MediaFormat.KEY_PROFILE,MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
            if(android.os.Build.VERSION.SDK_INT>=29) setInteger(MediaFormat.KEY_MAX_B_FRAMES,0)
        }
        val codec=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        val mux=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var surface:android.view.Surface?=null
        var egl:EternoEncoderEgl?=null
        var blit:AmbientBlit?=null
        var bitmap:Bitmap?=null
        var started=false
        var track=-1
        var emitted=0
        var lastPts=-1L
        val info=MediaCodec.BufferInfo()
        fun drain(wait:Boolean):Boolean {
            while(true) {
                val index=codec.dequeueOutputBuffer(info,if(wait)10_000 else 0)
                when {
                    index==MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                    index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!started);track=mux.addTrack(codec.outputFormat);mux.start();started=true
                    }
                    index>=0 -> {
                        val eos=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                        try {
                            if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
                                val data=codec.getOutputBuffer(index) ?: error("Buffer de vídeo ausente")
                                check(started && info.presentationTimeUs>lastPts) { "Encoder produziu timestamps não monotônicos" }
                                if(emitted==0) check(info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME!=0) { "Loop sem quadro-chave inicial" }
                                data.position(info.offset);data.limit(info.offset+info.size)
                                mux.writeSampleData(track,data,info);lastPts=info.presentationTimeUs;emitted++
                            }
                        } finally { codec.releaseOutputBuffer(index,false) }
                        if(eos)return true
                    }
                }
            }
        }
        try {
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            val input=codec.createInputSurface();surface=input
            val e=EternoEncoderEgl(input);egl=e;e.makeCurrent()
            codec.start()
            val draw=AmbientBlit();blit=draw
            val frame=Bitmap.createBitmap(painter.width,painter.height,Bitmap.Config.ARGB_8888);bitmap=frame
            val canvas=Canvas(frame)
            for(i in 0 until count) {
                currentCoroutineContext().ensureActive()
                drain(false)
                painter.draw(canvas,i.toDouble()/FPS)
                draw.render(frame)
                EGLExt.eglPresentationTimeANDROID(e.display,e.window,i*1_000_000_000L/FPS)
                check(e.swapBuffers()) { "Falha no envio do quadro" }
                if(i%15==0) progress(i*100/count)
            }
            codec.signalEndOfInputStream()
            var idle=0
            while(!drain(true)) {
                currentCoroutineContext().ensureActive()
                check(++idle<1500) { "Encoder não finalizou o loop" }
            }
            check(emitted==count) { "Loop incompleto: " + emitted + "/" + count }
            progress(100)
        } finally {
            runCatching { blit?.close() };bitmap?.recycle()
            runCatching { egl?.release() };runCatching { surface?.release() }
            runCatching { codec.stop() };codec.release()
            if(started) mux.stop()
            mux.release()
        }
    }

    private suspend fun muxLoop(context:Context,destination:Uri,loop:File,audio:ExportAudioTrack?,
                                durationUs:Long,loopFrames:Int,progress:(Int)->Unit) {
        val extractor=MediaExtractor()
        var completed=false
        try {
            extractor.setDataSource(loop.absolutePath)
            val source=(0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true }
            val vf=extractor.getTrackFormat(source);extractor.selectTrack(source)
            val buffer=ByteBuffer.allocateDirect(8*1024*1024)
            val info=MediaCodec.BufferInfo()
            val total=framesFor(durationUs)
            var frame=0L
            var cursor=0
            val fd=context.contentResolver.openFileDescriptor(destination,"rw") ?: error("Destino indisponível")
            fd.use {
                val mux=MediaMuxer(fd.fileDescriptor,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                var started=false
                try {
                    val vt=mux.addTrack(vf)
                    val at=if(audio!=null)mux.addTrack(audio.format) else -1
                    mux.start();started=true
                    fun writeAudioUntil(pts:Long) {
                        if(audio==null)return
                        while(cursor<audio.samples.size && audio.samples[cursor].ptsUs<=pts) {
                            val s=audio.samples[cursor++]
                            if(s.ptsUs>=durationUs)break
                            info.set(0,s.size,s.ptsUs,s.flags)
                            mux.writeSampleData(at,audio.data(s),info)
                        }
                    }
                    while(frame<total) {
                        currentCoroutineContext().ensureActive()
                        if(frame%loopFrames==0L) extractor.seekTo(0,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        buffer.clear()
                        val size=extractor.readSampleData(buffer,0)
                        check(size>0) { "Loop codificado incompleto" }
                        val pts=framePts(frame)
                        if(frame%loopFrames==0L) check(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0)
                        info.set(0,size,pts,if(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        buffer.position(0);buffer.limit(size)
                        mux.writeSampleData(vt,buffer,info)
                        writeAudioUntil(pts)
                        frame++;extractor.advance()
                        if(frame%300==0L) progress((frame*100/total).toInt())
                    }
                    writeAudioUntil(durationUs)
                    // Explicit final duration prevents the muxer guessing an anomalous last sample.
                    info.set(0,0,durationUs,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    mux.writeSampleData(vt,ByteBuffer.allocateDirect(0),info)
                } finally { try { if(started)mux.stop() } finally { mux.release() } }
            }
            completed=true;progress(100)
        } finally {
            extractor.release()
            if(!completed) runCatching { context.contentResolver.openFileDescriptor(destination,"rwt")?.close() }
        }
    }
}

/** Full-screen bitmap blitter in the existing recordable EGL context. */
private class AmbientBlit : AutoCloseable {
    private val texture=IntArray(1)
    private val vao=IntArray(1)
    private val program:Int
    private var initialized=false
    init {
        fun shader(type:Int,source:String):Int {
            val id=GL.glCreateShader(type);GL.glShaderSource(id,source);GL.glCompileShader(id)
            val status=IntArray(1);GL.glGetShaderiv(id,GL.GL_COMPILE_STATUS,status,0)
            check(status[0]!=0) { GL.glGetShaderInfoLog(id) };return id
        }
        val vs=shader(GL.GL_VERTEX_SHADER,"#version 300 es\nout vec2 uv;void main(){vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2));uv=vec2(p.x,1.0-p.y);gl_Position=vec4(p*2.0-1.0,0.0,1.0);}")
        val fs=shader(GL.GL_FRAGMENT_SHADER,"#version 300 es\nprecision mediump float;in vec2 uv;uniform sampler2D image;out vec4 frag;void main(){frag=texture(image,uv);}")
        program=GL.glCreateProgram();GL.glAttachShader(program,vs);GL.glAttachShader(program,fs);GL.glLinkProgram(program)
        val status=IntArray(1);GL.glGetProgramiv(program,GL.GL_LINK_STATUS,status,0)
        GL.glDeleteShader(vs);GL.glDeleteShader(fs);check(status[0]!=0) { GL.glGetProgramInfoLog(program) }
        GL.glGenTextures(1,texture,0);GL.glBindTexture(GL.GL_TEXTURE_2D,texture[0])
        GL.glTexParameteri(GL.GL_TEXTURE_2D,GL.GL_TEXTURE_MIN_FILTER,GL.GL_LINEAR)
        GL.glTexParameteri(GL.GL_TEXTURE_2D,GL.GL_TEXTURE_MAG_FILTER,GL.GL_LINEAR)
        GL.glTexParameteri(GL.GL_TEXTURE_2D,GL.GL_TEXTURE_WRAP_S,GL.GL_CLAMP_TO_EDGE)
        GL.glTexParameteri(GL.GL_TEXTURE_2D,GL.GL_TEXTURE_WRAP_T,GL.GL_CLAMP_TO_EDGE)
        GL.glGenVertexArrays(1,vao,0)
    }
    fun render(bitmap:Bitmap) {
        GL.glViewport(0,0,bitmap.width,bitmap.height);GL.glUseProgram(program)
        GL.glActiveTexture(GL.GL_TEXTURE0);GL.glBindTexture(GL.GL_TEXTURE_2D,texture[0])
        if(!initialized){GLUtils.texImage2D(GL.GL_TEXTURE_2D,0,bitmap,0);initialized=true}
        else GLUtils.texSubImage2D(GL.GL_TEXTURE_2D,0,0,0,bitmap)
        GL.glUniform1i(GL.glGetUniformLocation(program,"image"),0)
        GL.glBindVertexArray(vao[0]);GL.glDrawArrays(GL.GL_TRIANGLES,0,3)
        check(GL.glGetError()==GL.GL_NO_ERROR) { "Falha OpenGL ao renderizar ambiente" }
    }
    override fun close(){GL.glDeleteTextures(1,texture,0);GL.glDeleteVertexArrays(1,vao,0);GL.glDeleteProgram(program)}
}
