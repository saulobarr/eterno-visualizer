package com.eterno.visualizer

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Companion event timeline; legacy v1 64-bin spectrogram stays unchanged.
 * All events use media timestamps; sampling works in any order.
 */
internal data class BeatSyncRhythm(
    val snareTimesUs: LongArray=LongArray(0),
    val hatTimesUs: LongArray=LongArray(0),
    val beatGridUs: LongArray=LongArray(0),
    val dropTimesUs: LongArray=LongArray(0),
    val bpm: Float=0f
)

/** Primitive vector: does not box or allocate a new object for each PCM frame. */
internal class RhythmFloatBuffer(initialCapacity:Int=512) {
    private var values=FloatArray(initialCapacity.coerceAtLeast(8))
    var size=0
        private set
    fun add(v:Float) {
        if(size>=values.size)values=values.copyOf(values.size*2)
        values[size++]=if(v.isFinite())v.coerceIn(0f,4f) else 0f
    }
    fun toArray():FloatArray=values.copyOf(size)
}

internal object BeatSyncRhythmDetector {
    fun analyze(timesUs:LongArray, snareNovelty:FloatArray, hatNovelty:FloatArray,
                kickTimesUs:LongArray, bass:FloatArray):BeatSyncRhythm {
        require(snareNovelty.size==timesUs.size)
        require(hatNovelty.size==timesUs.size)
        require(bass.size==timesUs.size)
        if(timesUs.isEmpty()) return BeatSyncRhythm()
        val snare=peaks(timesUs,snareNovelty,85_000L)
        val hat=peaks(timesUs,hatNovelty,52_000L)
        val bpm=bpmFromKicks(kickTimesUs)
        val beats=grid(kickTimesUs,bpm,timesUs.last())
        val drops=drops(timesUs,bass)
        return BeatSyncRhythm(snare,hat,beats,drops,bpm)
    }

    /** Adaptive local flux gate with a minimum refractory time per percussion voice. */
    internal fun peaks(t:LongArray,score:FloatArray,refractoryUs:Long):LongArray {
        if(t.size<5)return LongArray(0)
        val found=LongArray(t.size)
        var count=0
        var last=Long.MIN_VALUE/4
        for(i in 2 until t.size-2) {
            val v=score[i]
            if(v<.30f || v<score[i-1] || v<=score[i+1] ||
                v<score[i-2] || v<score[i+2])continue
            var sum=0f
            var size=0
            for(j in max(0,i-15)..min(t.size-1,i+15)) {
                if(j==i)continue
                sum+=score[j];size++
            }
            val threshold=max(.30f,(sum/size)*1.65f+.12f)
            if(v<threshold || t[i]-last<refractoryUs)continue
            found[count++]=t[i]
            last=t[i]
        }
        return found.copyOf(count)
    }

    internal fun bpmFromKicks(kickTimes:LongArray):Float {
        if(kickTimes.size<3)return 0f
        val intervals=LongArray(kickTimes.size-1)
        var count=0
        for(i in 1 until kickTimes.size){
            val delta=kickTimes[i]-kickTimes[i-1]
            if(delta in 180_000L..1_600_000L)intervals[count++]=delta
        }
        if(count<2)return 0f
        intervals.sort(0,count)
        val median=intervals[count/2]
        var bpm=60_000_000f/median.coerceAtLeast(1L)
        while(bpm<70f)bpm*=2f
        while(bpm>185f)bpm/=2f
        return bpm.takeIf { it.isFinite() && it in 60f..220f } ?: 0f
    }

    internal fun grid(kicks:LongArray,bpm:Float,durationUs:Long):LongArray {
        if(kicks.isEmpty() || bpm<=0f)return LongArray(0)
        val period=(60_000_000.0/bpm).toLong().coerceAtLeast(1L)
        val start=kicks.first().coerceAtLeast(0L)
        val count=(((durationUs-start).coerceAtLeast(0L)/period)+1L)
            .coerceIn(1L,16384L).toInt()
        return LongArray(count){start+it*period}
    }

    /** Detect a sudden and sustained increase in low-band energy on 0.5s windows. */
    internal fun drops(times:LongArray,bass:FloatArray):LongArray {
        if(times.size<32)return LongArray(0)
        val out=LongArray(times.size)
        var total=0
        var last=Long.MIN_VALUE/4
        val frameUs=max(1000L,times[1]-times[0])
        val window=(500_000L/frameUs).toInt().coerceIn(4,128)
        for(i in 2*window until times.size-window step window) {
            var prev=0f
            var next=0f
            for(j in 1..window) {
                prev+=bass[i-j]
                next+=bass[i+j-1]
            }
            prev/=window
            next/=window
            if(next>.43f && next>prev*1.6f+.16f &&
                times[i]-last>3_000_000L) {
                out[total++]=times[i];last=times[i]
            }
        }
        return out.copyOf(total)
    }

    fun envelope(times:LongArray,timeUs:Long,decayMs:Float):Float {
        if(times.isEmpty())return 0f
        var lo=0;var hi=times.lastIndex;var index=-1
        while(lo<=hi){
            val mid=(lo+hi) ushr 1
            if(times[mid]<=timeUs){index=mid;lo=mid+1}else hi=mid-1
        }
        if(index<0)return 0f
        val age=timeUs-times[index]
        if(age<0L||age>1_000_000L)return 0f
        return exp(-age/(1000f*decayMs.coerceAtLeast(1f))).coerceIn(0f,1f)
    }

    fun beatPhase(grid:LongArray,timeUs:Long,bpm:Float):Float {
        if(grid.isEmpty() || bpm<=0f)return 0f
        val period=(60_000_000.0/bpm).toLong().coerceAtLeast(1L)
        val begin=grid.first()
        if(timeUs<begin)return 0f
        return ((timeUs-begin)%period).toFloat()/period
    }
}

internal data class RhythmAccuracy(
    val precision:Float,
    val recall:Float,
    val maxErrorMs:Float,
    val matches:Int
)

/** Same metric for old and new detectors, no result can be declared improved by feel. */
internal object BeatSyncRhythmMetrics {
    fun measure(expected:LongArray,actual:LongArray,toleranceUs:Long):RhythmAccuracy {
        require(toleranceUs>=0L)
        if(expected.isEmpty() && actual.isEmpty())return RhythmAccuracy(1f,1f,0f,0)
        val used=BooleanArray(actual.size)
        var match=0
        var maxErr=0f
        for(e in expected) {
            var nearest=-1
            var err=toleranceUs+1L
            for(i in actual.indices) {
                val distance=kotlin.math.abs(actual[i]-e)
                if(!used[i] && distance<=toleranceUs && distance<err){
                    nearest=i;err=distance
                }
            }
            if(nearest>=0) {
                used[nearest]=true;match++
                maxErr=max(maxErr,err/1000f)
            }
        }
        return RhythmAccuracy(
            precision=if(actual.isEmpty())0f else match.toFloat()/actual.size,
            recall=if(expected.isEmpty())1f else match.toFloat()/expected.size,
            maxErrorMs=maxErr,
            matches=match
        )
    }
}
