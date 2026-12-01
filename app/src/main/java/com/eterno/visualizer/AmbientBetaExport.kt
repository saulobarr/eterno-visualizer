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
    /** Length of the entrance animation when the playing song changes. */
    const val ENTRANCE_SECONDS=.6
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
    /**
     * Renders only short clips and reuses the encoded video:
     *  - no dynamic highlight: one loop repeated for the whole length (as before);
     *  - dynamic highlight: per song a 1 s entrance clip + a loop with that song
     *    highlighted, repeated until the song ends. Each section starts on a keyframe
     *    and the scene time stays continuous across songs.
     */
    suspend fun export(context:Context,cfg:AmbientConfig,output:Uri,width:Int,
                       includeAudio:Boolean,silentSeconds:Int=cfg.loopSeconds,
                       progress:(Int,String)->Unit) = withContext(Dispatchers.IO) {
        require(width in WIDTHS) { "Resolução não suportada" }
        require(supports(width)) { "O encoder deste aparelho não declara suporte a ${width}×${width*9/16}." }
        val height=width*9/16
        val tracks=if(includeAudio) cfg.playlist.map {
            if(it.sourceDurationUs>0) it else it.copy(sourceDurationUs=AmbientPlaylistAudio.durationUs(context,it.uri))
        } else emptyList()
        require(tracks.all { it.durationUs>0 }) { "Não foi possível ler a duração de uma das músicas." }
        val segments=AmbientPlaylistPlan.segments(tracks,cfg.markers,cfg.gapMs)
        val durationUs=when {
            tracks.isEmpty() -> silentSeconds.coerceIn(cfg.loopSeconds,3600)*1_000_000L
            tracks.size==1 -> tracks[0].durationUs
            else -> AmbientPlaylistPlan.totalUs(tracks,cfg.gapMs)
        }
        require(durationUs in 1..AmbientPlaylistPlan.MAX_TOTAL_US) { "Duração acima do limite desta versão (3 h)." }
        val dynamic=cfg.highlight!=AmbientHighlight.OFF && segments.isNotEmpty()
        val sections=AmbientExportPlan.sections(segments,durationUs,cfg.loopSeconds,dynamic)
        val bitrate=bitrateFor(width)
        val clipBytes=sections.size.toLong()*(cfg.loopSeconds+1)*bitrate/8L
        // SAF may point to a different disk: this is only a conservative internal spool check.
        require(context.cacheDir.usableSpace>64L*1024*1024 + durationUs/1_000_000L*25_000L + clipBytes/maxOf(1,sections.size)*2) {
            "Armazenamento interno insuficiente para preparar o áudio e os loops."
        }
        var photo:Bitmap?=null
        var track:ExportAudioTrack?=null
        val sprites=AndroidAmbientSprites(context)
        try {
            if(tracks.isNotEmpty()) {
                progress(0,"Preparando áudio")
                val only=tracks.singleOrNull()
                track=if(only!=null && only.untouched && cfg.gapMs==0)
                    ExportAudioTrackBuilder.prepare(context,Uri.parse(only.uri),0L,durationUs,192_000,600_000)
                else AmbientPlaylistAudio.build(context,tracks,cfg.gapMs,192_000) { p -> progress(p*15/100,"Mixando a playlist") }
            }
            progress(15,"Preparando composição")
            photo=ambientReadImage(context,cfg.imageUri)
            require(cfg.imageUri.isBlank() || photo!=null) { "Imagem indisponível" }
            AmbientPainter(cfg,photo,width,height,sprites).use { painter ->
                writeSections(context,output,painter,sections,track,durationUs,cfg.loopSeconds,bitrate) { done,total,label ->
                    progress(15+(done*84/maxOf(1L,total)).toInt(),label)
                }
            }
            progress(100,"MP4 salvo")
        } finally { track?.close();photo?.recycle();sprites.clear() }
    }

    /** Encodes each section's clips and appends them to the final MP4 as it goes. */
    private suspend fun writeSections(context:Context,destination:Uri,painter:AmbientPainter,sections:List<AmbientSection>,
                                      audio:ExportAudioTrack?,durationUs:Long,loopSeconds:Int,bitrate:Int,
                                      progress:(Long,Long,String)->Unit) {
        val loopFrames=loopSeconds*FPS
        val renderTotal=sections.sumOf { it.introFrames.toLong()+minOf(loopFrames.toLong(),it.frames-it.introFrames) }
        var rendered=0L
        val fd=context.contentResolver.openFileDescriptor(destination,"rw") ?: error("Destino indisponível")
        var completed=false
        fd.use {
            val mux=MediaMuxer(fd.fileDescriptor,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started=false; var vt=-1; var at=-1; var cursor=0
            var reference:MediaFormat?=null
            val buffer=ByteBuffer.allocateDirect(8*1024*1024)
            val info=MediaCodec.BufferInfo()
            var frame=0L
            fun writeAudioUntil(pts:Long) {
                if(audio==null)return
                while(cursor<audio.samples.size && audio.samples[cursor].ptsUs<=pts) {
                    val s=audio.samples[cursor++]
                    if(s.ptsUs>=durationUs)break
                    info.set(0,s.size,s.ptsUs,s.flags); mux.writeSampleData(at,audio.data(s),info)
                }
            }
            /** Appends [count] frames from [file], looping it from its first (sync) sample. */
            suspend fun append(file:File,count:Long) {
                val ex=MediaExtractor()
                try {
                    ex.setDataSource(file.absolutePath)
                    val ti=(0 until ex.trackCount).first { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true }
                    val vf=ex.getTrackFormat(ti); ex.selectTrack(ti)
                    val ref=reference
                    if(ref==null) {
                        reference=vf
                        vt=mux.addTrack(vf); if(audio!=null) at=mux.addTrack(audio.format)
                        mux.start(); started=true
                    } else check(sameCodecConfig(ref,vf)) { "O encoder mudou os parâmetros entre segmentos; desative o destaque dinâmico para exportar." }
                    var inFile=0L
                    var n=0L
                    while(n<count) {
                        currentCoroutineContext().ensureActive()
                        if(inFile==0L) { ex.seekTo(0,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                            check(ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0) { "Segmento sem quadro-chave inicial" } }
                        buffer.clear()
                        val size=ex.readSampleData(buffer,0)
                        if(size<=0) { inFile=0L; continue }
                        val pts=framePts(frame)
                        info.set(0,size,pts,if(ex.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC!=0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        buffer.position(0);buffer.limit(size)
                        mux.writeSampleData(vt,buffer,info)
                        writeAudioUntil(pts)
                        frame++; n++; inFile++; ex.advance()
                    }
                } finally { ex.release() }
            }
            try {
                for((index,sec) in sections.withIndex()) {
                    val label=if(sec.active>=0) "Música ${sec.active+1} de ${sections.size}" else "Renderizando apenas o loop"
                    if(sec.introFrames>0) {
                        val f=File.createTempFile("ambient-intro-",".mp4",context.cacheDir)
                        try {
                            encodeLoop(f,painter,sec.introFrames,bitrate,sec.startFrame,sec.active,true) { }
                            rendered+=sec.introFrames; progress(rendered,renderTotal,label)
                            append(f,sec.introFrames.toLong())
                        } finally { f.delete() }
                    }
                    val rest=sec.frames-sec.introFrames
                    if(rest>0) {
                        val clip=minOf(loopFrames.toLong(),rest).toInt()
                        val f=File.createTempFile("ambient-loop-",".mp4",context.cacheDir)
                        try {
                            encodeLoop(f,painter,clip,bitrate,sec.startFrame+sec.introFrames,sec.active,false) { p ->
                                progress(rendered+clip*p/100,renderTotal,label) }
                            rendered+=clip; progress(rendered,renderTotal,"$label · montando")
                            append(f,rest)
                        } finally { f.delete() }
                    }
                    check(frame==sec.startFrame+sec.frames) { "Seção $index desalinhada" }
                }
                writeAudioUntil(durationUs)
                // Explicit final duration prevents the muxer guessing an anomalous last sample.
                info.set(0,0,durationUs,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                mux.writeSampleData(vt,ByteBuffer.allocateDirect(0),info)
                completed=true
            } finally { try { if(started)mux.stop() } finally { mux.release() } }
        }
        if(!completed) runCatching { context.contentResolver.openFileDescriptor(destination,"rwt")?.close() }
    }

    private fun sameCodecConfig(a:MediaFormat,b:MediaFormat):Boolean {
        for(key in listOf("csd-0","csd-1")) {
            val x=if(a.containsKey(key)) a.getByteBuffer(key) else null
            val y=if(b.containsKey(key)) b.getByteBuffer(key) else null
            if((x==null)!=(y==null)) return false
            if(x!=null && y!=null && x.duplicate().rewind()!=y.duplicate().rewind()) return false
        }
        return a.getInteger(MediaFormat.KEY_WIDTH)==b.getInteger(MediaFormat.KEY_WIDTH) &&
            a.getInteger(MediaFormat.KEY_HEIGHT)==b.getInteger(MediaFormat.KEY_HEIGHT)
    }

    private suspend fun encodeLoop(file:File,painter:AmbientPainter,count:Int,bitrate:Int,startFrame:Long,
                                   active:Int,entrance:Boolean,progress:(Int)->Unit) {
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
                val enter=if(entrance) (i/(FPS*ENTRANCE_SECONDS)).toFloat().coerceIn(0f,1f) else 1f
                painter.draw(canvas,(startFrame+i).toDouble()/FPS,active,enter)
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

/** One run of the video that shows the same highlighted song. */
internal data class AmbientSection(val active: Int, val startFrame: Long, val frames: Long, val introFrames: Int)

internal object AmbientExportPlan {
    /** Sections covering [0, framesFor(totalUs)) exactly, one per song when [dynamic]. */
    fun sections(segments: List<AmbientSegment>, totalUs: Long, loopSeconds: Int, dynamic: Boolean): List<AmbientSection> {
        val total = AmbientBetaExport.framesFor(totalUs)
        if (!dynamic || segments.isEmpty() || total <= 0) return listOf(AmbientSection(-1, 0L, total, 0))
        val starts = segments.map { (it.startUs * AmbientBetaExport.FPS + 500_000L) / 1_000_000L }
            .mapIndexed { i, f -> if (i == 0) 0L else f.coerceIn(0L, total) }
        val out = ArrayList<AmbientSection>()
        for (i in segments.indices) {
            val from = starts[i]; val to = if (i == segments.lastIndex) total else starts[i + 1]
            if (to <= from) continue
            out += AmbientSection(segments[i].index, from, to - from, minOf(AmbientBetaExport.FPS.toLong(), to - from).toInt())
        }
        return out
    }
}
