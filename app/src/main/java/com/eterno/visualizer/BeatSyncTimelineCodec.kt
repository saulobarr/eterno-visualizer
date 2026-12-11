package com.eterno.visualizer

import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * Versioned compact cache, distinct from the user-project schema.
 * Not a generic file format. All input lengths are strictly bounded.
 */
internal object BeatSyncTimelineCodec {
    private const val MAGIC=0x45545232 // ETR2
    private const val VERSION=6 // v6: + musical key (1.27.0)
    private const val MAX_FRAMES=300_000
    private const val MAX_EVENTS=150_000

    fun write(out:DataOutputStream,t:BeatSyncTimeline) {
        require(t.timesUs.size<=MAX_FRAMES)
        out.writeInt(MAGIC)
        out.writeInt(VERSION)
        out.writeInt(t.sampleRate)
        out.writeLong(t.durationUs)
        writeLongs(out,t.timesUs)
        writeFloats(out,t.bass)
        writeLongs(out,t.kickTimesUs)
        writeFloats(out,t.kickStrengths)
        out.writeInt(t.spectrum.size)
        out.write(t.spectrum)
        writeLongs(out,t.rhythm.snareTimesUs)
        writeLongs(out,t.rhythm.hatTimesUs)
        writeLongs(out,t.rhythm.beatGridUs)
        writeLongs(out,t.rhythm.dropTimesUs)
        out.writeFloat(t.rhythm.bpm)
        writeFloats(out,t.intensity)
        out.writeInt(t.lowSpectrum.size); out.write(t.lowSpectrum)
        writeFloats(out,t.beat)
        out.writeInt(t.punch.size); out.write(t.punch)
        out.writeInt(t.key)
    }

    fun read(input:DataInputStream):BeatSyncTimeline {
        require(input.readInt()==MAGIC){"Formato de cache desconhecido"}
        require(input.readInt()==VERSION){"Versão de cache desconhecida"}
        val rate=input.readInt()
        require(rate in 8_000..192_000)
        val duration=input.readLong()
        require(duration in 0L..86_400_000_000L)
        val times=readLongs(input,MAX_FRAMES)
        val bass=readFloats(input,MAX_FRAMES)
        val kick=readLongs(input,MAX_EVENTS)
        val strengths=readFloats(input,MAX_EVENTS)
        val spectrumSize=input.readInt()
        require(spectrumSize==0 || spectrumSize==times.size*64)
        val spectrum=ByteArray(spectrumSize)
        input.readFully(spectrum)
        val snares=readLongs(input,MAX_EVENTS)
        val hats=readLongs(input,MAX_EVENTS)
        val grid=readLongs(input,MAX_EVENTS)
        val drops=readLongs(input,MAX_EVENTS)
        val bpm=input.readFloat()
        require(bpm.isFinite() && bpm>=0f && bpm<=250f)
        val intensity=readFloats(input,MAX_FRAMES)
        require(intensity.isEmpty() || intensity.size==times.size)
        val lowSize=input.readInt()
        require(lowSize==0 || lowSize==times.size*LOW_FRAME)
        val low=ByteArray(lowSize).also { input.readFully(it) }
        val beat=readFloats(input,MAX_FRAMES)
        require(beat.isEmpty() || beat.size==times.size)
        val punchSize=input.readInt()
        require(punchSize==0 || punchSize==times.size*PunchTracker.BANDS)
        val punch=ByteArray(punchSize).also { input.readFully(it) }
        val key=input.readInt()
        require(key in -1..23)
        require(bass.size==times.size)
        require(strengths.size==kick.size)
        require(input.read()==-1){"Cache contém dados adicionais"}
        return BeatSyncTimeline(times,bass,kick,strengths,rate,duration,spectrum,
            BeatSyncRhythm(snares,hats,grid,drops,bpm),intensity,low,beat,punch,key)
    }

    private fun writeLongs(out:DataOutputStream,a:LongArray) {
        out.writeInt(a.size)
        for(v in a)out.writeLong(v)
    }
    private fun writeFloats(out:DataOutputStream,a:FloatArray) {
        out.writeInt(a.size)
        for(v in a)out.writeFloat(v)
    }
    private fun readLongs(input:DataInputStream,max:Int):LongArray {
        val n=input.readInt()
        require(n in 0..max)
        return LongArray(n){input.readLong()}
    }
    private fun readFloats(input:DataInputStream,max:Int):FloatArray {
        val n=input.readInt()
        require(n in 0..max)
        return FloatArray(n){
            input.readFloat().also{require(it.isFinite())}
        }
    }
}
