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
                      val durationUs:Long,val hasAudio:Boolean)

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
            val audio=(0 until extractor.trackCount).any {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/")==true
            }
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
            return Result(w,h,mime,sampledDuration,audio)
        } finally { extractor.release() }
    }
}
