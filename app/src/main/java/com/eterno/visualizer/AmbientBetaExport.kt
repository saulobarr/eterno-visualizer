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
    val SILENT_SECONDS=listOf(15,30,600,1800,3600,7200,10800,14400,16800)
    /** silentSeconds value meaning "as long as the playlist" (video without its audio). */
    const val PLAYLIST_LENGTH=0
    fun bitrateFor(width:Int)=when { width>=2560 -> 9_000_000; width>=1920 -> 4_500_000; else -> 2_500_000 }
    /**
     * Android 10 and older write MP4 with 32-bit offsets and stop at 4 GB (AOSP MPEG4Writer,
     * android-10: kMax32BitFileSize). There, long videos get a lower bitrate so the file stays
     * under ~3.8 GB instead of being cut. Android 11+ follows the file system's limit.
     */
    fun bitrateFor(width:Int,durationUs:Long,sdk:Int=android.os.Build.VERSION.SDK_INT):Int {
        val wanted=bitrateFor(width)
        if(sdk>=30 || durationUs<=0) return wanted
        val budget=(3_800_000_000L*8L*1_000_000L/durationUs - 200_000L).coerceAtLeast(800_000L)
        return minOf(wanted.toLong(),budget).toInt()
    }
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
        // Always re-measure: durations saved in old projects may come from inaccurate metadata.
        // The playlist sets the timing when its audio goes in, or when the silent video follows its length.
        val timed=includeAudio || (silentSeconds==PLAYLIST_LENGTH && cfg.playlist.isNotEmpty())
        val tracks=if(timed) cfg.playlist.map { t ->
            AmbientPlaylistAudio.durationUs(context,t.uri).takeIf { it>0 }?.let { t.copy(sourceDurationUs=it) } ?: t
        } else emptyList()
        require(tracks.all { it.durationUs>0 }) { "Não foi possível ler a duração de uma das músicas." }
        var photo:Bitmap?=null
        var track:ExportAudioTrack?=null
        val sprites=AndroidAmbientSprites(context)
        try {
            if(includeAudio && tracks.isNotEmpty()) {
                progress(0,"Preparando áudio")
                val only=tracks.singleOrNull()
                track=if(only!=null && only.untouched && cfg.gapMs==0)
                    // Whole file: copy to its real end, never to a (possibly short) declared duration.
                    ExportAudioTrackBuilder.prepare(context,Uri.parse(only.uri),0L,AmbientPlaylistPlan.MAX_TOTAL_US,192_000,800_000)
                else AmbientPlaylistAudio.build(context,tracks,cfg.gapMs,192_000) { p -> progress(p*15/100,"Mixando a playlist") }
            }
            val planned=when {
                tracks.isEmpty() -> silentSeconds.coerceIn(cfg.loopSeconds,(AmbientPlaylistPlan.MAX_TOTAL_US/1_000_000L).toInt())*1_000_000L
                tracks.size==1 -> tracks[0].durationUs
                else -> AmbientPlaylistPlan.totalUs(tracks,cfg.gapMs)
            }
            // The video lasts as long as the audio really is (last AAC frame + one frame).
            val audioEnd=track?.samples?.lastOrNull()?.ptsUs?.plus(23_220L) ?: 0L
            val durationUs=maxOf(planned,audioEnd).coerceAtMost(AmbientPlaylistPlan.MAX_TOTAL_US)
            require(durationUs>0) { "Duração inválida." }
            val bitrate=bitrateFor(width,durationUs)
            val segments=AmbientPlaylistPlan.segments(tracks,cfg.markers,cfg.gapMs)
            val dynamic=cfg.highlight!=AmbientHighlight.OFF && segments.isNotEmpty()
            val sections=AmbientExportPlan.sections(segments,durationUs,cfg.loopSeconds,dynamic)
            // SAF may point to a different disk: this is only a conservative internal spool check.
            require(context.cacheDir.usableSpace>64L*1024*1024 + (cfg.loopSeconds+1)*bitrate/8L*2) {
                "Armazenamento interno insuficiente para preparar os loops."
            }
            // Music bars change every frame: analyse the audio once, then render every frame.
            val spectrum=if(cfg.barsEnabled && cfg.barsSource==AmbientBarsSource.AUDIO && tracks.isNotEmpty())
                AmbientPlaylistAudio.spectrum(context,tracks,cfg.gapMs) { p -> progress(15+p*5/100,"Analisando a música para as barras") }
                else null
            progress(20,"Preparando composição")
            photo=ambientReadImage(context,cfg.imageUri)
            require(cfg.imageUri.isBlank() || photo!=null) { "Imagem indisponível" }
            AmbientPainter(cfg,photo,width,height,sprites).use { painter ->
                if(spectrum!=null) writeFull(context,output,painter,sections,track,durationUs,bitrate,spectrum) { done,total,label ->
                    progress(20+(done*79/maxOf(1L,total)).toInt(),label)
                }
                else writeSections(context,output,painter,sections,track,durationUs,cfg.loopSeconds,bitrate) { done,total,label ->
                    progress(20+(done*79/maxOf(1L,total)).toInt(),label)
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

    /**
     * Renders every frame straight into the final MP4 (music bars: nothing repeats).
     * Highlight state per frame comes from the same sections as the loop path.
     */
    private suspend fun writeFull(context:Context,destination:Uri,painter:AmbientPainter,sections:List<AmbientSection>,
                                  audio:ExportAudioTrack?,durationUs:Long,bitrate:Int,spectrum:AmbientSpectrumTimeline?,
                                  progress:(Long,Long,String)->Unit) {
        val total=sections.sumOf { it.frames }
        val fd=context.contentResolver.openFileDescriptor(destination,"rw") ?: error("Destino indisponível")
        var completed=false
        fd.use {
            val mux=MediaMuxer(fd.fileDescriptor,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            var started=false; var vt=-1; var at=-1; var cursor=0
            val ainfo=MediaCodec.BufferInfo()
            fun writeAudioUntil(pts:Long) {
                if(audio==null || !started)return
                while(cursor<audio.samples.size && audio.samples[cursor].ptsUs<=pts) {
                    val smp=audio.samples[cursor++]
                    if(smp.ptsUs>=durationUs)break
                    ainfo.set(0,smp.size,smp.ptsUs,smp.flags); mux.writeSampleData(at,audio.data(smp),ainfo)
                }
            }
            var lastVideoPts=0L
            val sink=object:AmbientVideoSink {
                override fun start(format:MediaFormat) {
                    vt=mux.addTrack(format); if(audio!=null) at=mux.addTrack(audio.format); mux.start(); started=true
                }
                override fun write(data:ByteBuffer,info:MediaCodec.BufferInfo) {
                    mux.writeSampleData(vt,data,info); lastVideoPts=info.presentationTimeUs; writeAudioUntil(info.presentationTimeUs)
                }
            }
            val levels=FloatArray(spectrum?.bands ?: 48)
            var sec=0
            try {
                encodeFrames(painter,total,bitrate,0L,sink,{ f ->
                    while(sec<sections.lastIndex && f>=sections[sec].startFrame+sections[sec].frames) sec++
                    val s=sections[sec]; val local=f-s.startFrame
                    val enter=if(local<s.introFrames) (local/(FPS*ENTRANCE_SECONDS)).toFloat().coerceIn(0f,1f) else 1f
                    if(spectrum!=null) spectrum.levels(f,levels) else levels.fill(0f)
                    AmbientFrameState(s.active,enter,levels)
                }) { done -> progress(done,total,if(sections[sec].active>=0) "Música ${sections[sec].active+1} · barras quadro a quadro" else "Renderizando com barras de música") }
                writeAudioUntil(durationUs)
                ainfo.set(0,0,maxOf(durationUs,lastVideoPts+1),MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                mux.writeSampleData(vt,ByteBuffer.allocateDirect(0),ainfo)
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
        val mux=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started=false; var track=-1
        val sink=object:AmbientVideoSink {
            override fun start(format:MediaFormat) { track=mux.addTrack(format); mux.start(); started=true }
            override fun write(data:ByteBuffer,info:MediaCodec.BufferInfo) = mux.writeSampleData(track,data,info)
        }
        try {
            encodeFrames(painter,count.toLong(),bitrate,startFrame,sink,{ f ->
                val i=f-startFrame
                AmbientFrameState(active,if(entrance) (i/(FPS*ENTRANCE_SECONDS)).toFloat().coerceIn(0f,1f) else 1f,null)
            }) { done -> progress((done*100/count).toInt()) }
        } finally { if(started) mux.stop(); mux.release() }
    }

    /** One AVC encoder over [count] frames starting at scene frame [startFrame]; output goes to [sink]. */
    private suspend fun encodeFrames(painter:AmbientPainter,count:Long,bitrate:Int,startFrame:Long,sink:AmbientVideoSink,
                                     state:(Long)->AmbientFrameState,progress:(Long)->Unit) {
        val format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,painter.width,painter.height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE,bitrate);setInteger(MediaFormat.KEY_FRAME_RATE,FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
            setInteger(MediaFormat.KEY_PROFILE,MediaCodecInfo.CodecProfileLevel.AVCProfileBaseline)
            if(android.os.Build.VERSION.SDK_INT>=29) setInteger(MediaFormat.KEY_MAX_B_FRAMES,0)
        }
        val codec=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var surface:android.view.Surface?=null
        var egl:EternoEncoderEgl?=null
        var blit:AmbientFilterPass?=null
        var bitmap:Bitmap?=null
        var started=false
        var emitted=0L
        var lastPts=-1L
        val info=MediaCodec.BufferInfo()
        fun drain(wait:Boolean):Boolean {
            while(true) {
                val index=codec.dequeueOutputBuffer(info,if(wait)10_000 else 0)
                when {
                    index==MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                    index==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        check(!started);sink.start(codec.outputFormat);started=true
                    }
                    index>=0 -> {
                        val eos=info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0
                        try {
                            if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0) {
                                val data=codec.getOutputBuffer(index) ?: error("Buffer de vídeo ausente")
                                check(started && info.presentationTimeUs>lastPts) { "Encoder produziu timestamps não monotônicos" }
                                if(emitted==0L) check(info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME!=0) { "Vídeo sem quadro-chave inicial" }
                                data.position(info.offset);data.limit(info.offset+info.size)
                                sink.write(data,info);lastPts=info.presentationTimeUs;emitted++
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
            val draw=AmbientFilterPass();blit=draw
            val cfg=painter.config
            val loopFrames=cfg.loopSeconds*FPS
            val frame=Bitmap.createBitmap(painter.width,painter.height,Bitmap.Config.ARGB_8888);bitmap=frame
            val canvas=Canvas(frame)
            for(i in 0 until count) {
                currentCoroutineContext().ensureActive()
                drain(false)
                val global=startFrame+i
                val st=state(global)
                painter.draw(canvas,global.toDouble()/FPS,st.active,st.enter,st.levels)
                draw.render(frame,frame.width,frame.height,cfg.filter,cfg.filterIntensity,
                    AmbientMotion.phase(global.toDouble()/FPS,cfg.loopSeconds).toFloat(),(global%loopFrames).toInt(),cfg.filterComfort)
                // Timestamps are relative to this encoder: for the full render startFrame is 0 (global time).
                EGLExt.eglPresentationTimeANDROID(e.display,e.window,i*1_000_000_000L/FPS)
                check(e.swapBuffers()) { "Falha no envio do quadro" }
                if(i%15==0L) progress(i)
            }
            codec.signalEndOfInputStream()
            var idle=0
            while(!drain(true)) {
                currentCoroutineContext().ensureActive()
                check(++idle<1500) { "Encoder não finalizou o vídeo" }
            }
            check(emitted==count) { "Vídeo incompleto: " + emitted + "/" + count }
            progress(count)
        } finally {
            runCatching { blit?.close() };bitmap?.recycle()
            runCatching { egl?.release() };runCatching { surface?.release() }
            runCatching { codec.stop() };codec.release()
        }
    }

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

internal interface AmbientVideoSink {
    fun start(format: MediaFormat)
    fun write(data: ByteBuffer, info: MediaCodec.BufferInfo)
}

internal class AmbientFrameState(val active: Int, val enter: Float, val levels: FloatArray?)
