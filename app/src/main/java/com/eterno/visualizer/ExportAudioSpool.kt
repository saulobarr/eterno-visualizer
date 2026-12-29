package com.eterno.visualizer

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer

/** Immutable position and timestamp; no encoded ByteArray retained in sample lists. */
internal data class ExportAudioSample(
    val offset:Long,val size:Int,val ptsUs:Long,val flags:Int=0
)

/** Strictly bounded on-disk AAC spool. Not the user source file. */
internal class ExportAudioSpool(private val file:File) {
    companion object {
        const val MAX_BYTES = 256L * 1024L * 1024L
    }
    private val out=BufferedOutputStream(file.outputStream(),128*1024)
    private var position=0L
    private var finished=false
    fun append(data:ByteArray,ptsUs:Long,flags:Int=0):ExportAudioSample {
        check(!finished){"Áudio temporário já finalizado"}
        require(data.size in 1..2_097_152)
        require(position+data.size<=MAX_BYTES){"Áudio excedeu cache temporário de 256 MiB"}
        val metadata=ExportAudioSample(position,data.size,ptsUs,flags)
        out.write(data)
        position+=data.size
        return metadata
    }
    fun finish():File {
        check(!finished)
        out.flush();out.close()
        finished=true
        return file
    }
    fun discard() {
        runCatching { out.close() }
        finished=true
        file.delete()
    }
}

/** One reusable buffer per export replaces all AAC data retained in memory. */
internal class ExportAudioSpoolReader(file:File):Closeable {
    private val reader=RandomAccessFile(file,"r")
    private var scratch=ByteArray(16*1024)
    fun data(sample:ExportAudioSample):ByteBuffer {
        require(sample.size in 1..2_097_152)
        if(sample.size>scratch.size) {
            var capacity=scratch.size
            while(capacity<sample.size)capacity*=2
            scratch=ByteArray(capacity)
        }
        require(sample.offset>=0L && sample.offset+sample.size<=reader.length())
        reader.seek(sample.offset)
        reader.readFully(scratch,0,sample.size)
        return ByteBuffer.wrap(scratch,0,sample.size)
    }
    override fun close() { reader.close() }
}
