package com.eterno.visualizer

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.abs
import kotlin.math.max

/** Inspect muxed output before announcing success to the creator. */
internal object EternoOutputValidator {
    data class Result(val width:Int,val height:Int,val mime:String,
                      val durationUs:Long,val hasAudio:Boolean,
                      val integrity:ExportIntegrity.Report?=null)

    fun verify(context:Context,uri:Uri,plan:ExportPlan,
               codec:ExportCodec,wantAudio:Boolean):Result {
        val extractor=MediaExtractor()
        try {
            extractor.setDataSource(context,uri,null)
            val videoIndex=(0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("video/")==true
            } ?: error("Arquivo exportado sem faixa de vídeo")
            val video=extractor.getTrackFormat(videoIndex)
            val mime=video.getString(MediaFormat.KEY_MIME).orEmpty()
            check(mime.equals(codec.mime,ignoreCase=true)) {
                "Codec gravado diferente do solicitado: " + mime
            }
            val w=video.getInteger(MediaFormat.KEY_WIDTH)
            val h=video.getInteger(MediaFormat.KEY_HEIGHT)
            check(w==plan.outputWidth && h==plan.outputHeight) {
                "Resolução gravada não corresponde ao tamanho solicitado"
            }
            val audioIndex=(0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/")==true
            }
            val audio=audioIndex!=null
            check(!wantAudio || audio) { "Áudio ausente do arquivo exportado" }
            extractor.selectTrack(videoIndex)
            val first=extractor.sampleTime
            check(first>=0L) { "Arquivo exportado sem quadros de vídeo" }
            var last=first
            var count=0
            while(true) {
                val pts=extractor.sampleTime
                if(pts<0)break
                last=pts
                count++
                check(count<=100_000) { "Quantidade de quadros inválida" }
                if(!extractor.advance())break
            }
            check(count>=1) { "Arquivo sem amostras de vídeo" }
            val sampledDuration=last-first+(1_000_000L/plan.fps)
            val tolerance=max(350_000L,plan.durationUs/10L)
            check(abs(sampledDuration-plan.durationUs)<=tolerance) {
                "Duração gravada inconsistente: " + (sampledDuration/1000L) + " ms"
            }
            // PTS from MediaExtractor is mandatory. MetadataRetriever is
            // optional because some OEM implementations cannot open WebM.
            runCatching {
                val retriever=MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context,uri)
                    val reportedDuration=retriever.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    if(reportedDuration!=null && reportedDuration>0L) {
                        check(abs(reportedDuration*1000L-plan.durationUs)<=
                            max(1_000_000L,plan.durationUs/10L)) {
                            "Duração reportada pelo arquivo é incompatível"
                        }
                    }
                } finally { retriever.release() }
            }.onFailure { error ->
                android.util.Log.w("EternoOutput", "Metadados opcionais indisponíveis",error)
            }
            // Post-export audit (ideas 397/581): frame count, first timestamps
            // and audio/video end. A truncated file fails; drift is logged.
            var audioFirst=-1L
            var audioLast=-1L
            if(audioIndex!=null) {
                extractor.unselectTrack(videoIndex)
                extractor.selectTrack(audioIndex)
                extractor.seekTo(0L,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                audioFirst=extractor.sampleTime
                var n=0
                while(true) {
                    val pts=extractor.sampleTime
                    if(pts<0)break
                    audioLast=pts
                    if(++n>2_000_000 || !extractor.advance())break
                }
            }
            val report=ExportIntegrity.audit(plan.frameCount,count.toLong(),first,last,
                plan.fps,audioFirst,audioLast)
            android.util.Log.i("EternoOutput",report.summary())
            check(!report.truncated) { report.summary() }
            return Result(w,h,mime,sampledDuration,audio,report)
        } finally { extractor.release() }
    }
}

/** Pure checks of an exported file's timeline; testable on the JVM. */
internal object ExportIntegrity {
    data class Report(
        val expectedFrames:Long, val frames:Long, val firstVideoUs:Long,
        val videoEndUs:Long, val firstAudioUs:Long, val audioEndUs:Long,
        val frameUs:Long
    ) {
        /** Missing more than 2 frames means the file was cut short. */
        val truncated:Boolean get() = frames < expectedFrames - 2
        val audioStartDriftUs:Long get() = if(firstAudioUs<0) 0L else firstAudioUs-firstVideoUs
        val endDriftUs:Long get() = if(audioEndUs<0) 0L else audioEndUs-videoEndUs
        /** Audio starts and ends within one frame (+ one AAC frame at the end). */
        val inSync:Boolean get() = kotlin.math.abs(audioStartDriftUs) <= frameUs &&
            kotlin.math.abs(endDriftUs) <= frameUs + 25_000L
        fun summary():String = "Integridade: quadros " + frames + "/" + expectedFrames +
            ", início do vídeo " + firstVideoUs/1000 + " ms" +
            (if(firstAudioUs>=0) ", início do áudio " + firstAudioUs/1000 + " ms, fim áudio-vídeo " +
                endDriftUs/1000 + " ms" else ", sem áudio") +
            (if(truncated) " — ARQUIVO INCOMPLETO" else if(inSync) " — em sincronia" else " — desvio acima de 1 quadro")
    }

    /** [lastVideoPts]/[lastAudioPts] are the last sample starts; -1 = no audio. */
    fun audit(expectedFrames:Long, frames:Long, firstVideoPts:Long, lastVideoPts:Long,
              fps:Int, firstAudioPts:Long, lastAudioPts:Long,
              audioFrameUs:Long = 23_220L):Report {
        val frameUs = 1_000_000L / fps.coerceAtLeast(1)
        return Report(expectedFrames, frames, firstVideoPts, lastVideoPts + frameUs,
            firstAudioPts, if(lastAudioPts<0) -1L else lastAudioPts + audioFrameUs, frameUs)
    }
}
