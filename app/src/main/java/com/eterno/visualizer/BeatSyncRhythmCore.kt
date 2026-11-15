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
                kickTimesUs:LongArray, bass:FloatArray,
                kickNovelty:FloatArray?=null):BeatSyncRhythm {
        require(snareNovelty.size==timesUs.size)
        require(hatNovelty.size==timesUs.size)
        require(bass.size==timesUs.size)
        if(timesUs.isEmpty()) return BeatSyncRhythm()
        val snare=peaks(timesUs,snareNovelty,85_000L)
        val hat=peaks(timesUs,hatNovelty,52_000L)
        // 592: beat tracking by dynamic programming over an onset curve, so the
        // grid follows the music instead of drifting from the first kick.
        val tracked=if(kickNovelty!=null && kickNovelty.size==timesUs.size)
            BeatTracker.track(timesUs,kickNovelty,snareNovelty,hatNovelty) else null
        val bpm=tracked?.second ?: bpmFromKicks(kickTimesUs)
        val beats=tracked?.first?.let { BeatTracker.alignToKicks(it,kickTimesUs) }
            ?: grid(kickTimesUs,bpm,timesUs.last())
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
        if(timeUs<grid.first())return 0f
        // Tracked grids are not perfectly even: interpolate between the beats
        // around timeUs; past the last beat, continue at the tempo.
        var lo=0;var hi=grid.size-1
        while(lo<hi){val mid=(lo+hi+1)/2;if(grid[mid]<=timeUs)lo=mid else hi=mid-1}
        val start=grid[lo]
        val next=if(lo+1<grid.size)grid[lo+1] else start+period
        if(timeUs>=next)return ((timeUs-start)%period).toFloat()/period
        return ((timeUs-start).toFloat()/(next-start).coerceAtLeast(1L)).coerceIn(0f,.9999f)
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

/**
 * Item 592: Ellis-style beat tracker. Tempo from the autocorrelation of the onset
 * curve (weighted towards ~120 BPM), then dynamic programming picks the beat
 * sequence that best sits on onsets while keeping intervals close to that tempo.
 * Robust to a missing or extra kick, and follows small tempo changes.
 */
internal object BeatTracker {
    /**
     * Grid phase check: when the snare/hat/cowbell onsets pull the tracked grid a
     * sixteenth or more off the kicks (seen on slowed phonk), shift the grid by
     * the quarter-beat where the kicks clearly sit. Kicks usually land on the
     * beat; only a clear majority elsewhere (1.5x, at least 8 kicks) moves it.
     */
    fun alignToKicks(beats:LongArray, kicks:LongArray):LongArray {
        if(beats.size<8 || kicks.size<8) return beats
        val score=IntArray(4)
        var i=0
        for(t in kicks) {
            while(i+1<beats.size && beats[i+1]<=t) i++
            if(t<beats[0] || i>=beats.size-1) continue
            val q=(t-beats[i]).toDouble()/(beats[i+1]-beats[i])*4.0
            val r=Math.round(q)
            if(kotlin.math.abs(q-r)<0.25) score[(r%4).toInt()]++
        }
        var best=1
        for(q in 2..3) if(score[q]>score[best]) best=q
        if(score[best]<8 || score[best]<=1.5*score[0]) return beats
        val f=best/4.0
        return LongArray(beats.size) { k ->
            val period=if(k+1<beats.size) beats[k+1]-beats[k] else beats[k]-beats[k-1]
            beats[k]+(period*f).toLong()
        }
    }

    /** Returns (beat times, bpm) or null when there is no steady pulse. */
    fun track(times:LongArray, kick:FloatArray, snare:FloatArray, hat:FloatArray):Pair<LongArray,Float>? {
        val n=times.size
        if(n<64)return null
        val fps=(n-1)*1_000_000.0/(times[n-1]-times[0]).coerceAtLeast(1L)
        val onset=FloatArray(n){ kick[it]+.6f*snare[it]+.3f*hat[it] }
        // Normalise: zero-mean-ish, unit spread, so the DP weight is scale-free.
        var mean=0.0;for(v in onset)mean+=v;mean/=n
        var sd=0.0;for(v in onset)sd+=(v-mean)*(v-mean);sd=kotlin.math.sqrt(sd/n)
        if(sd<1e-6)return null
        for(i in 0 until n)onset[i]=((onset[i]-mean)/sd).toFloat()
        // Tempo: autocorrelation over 60-200 BPM with a log-Gaussian prior at 120.
        val minLag=(fps*60.0/200.0).toInt().coerceAtLeast(1)
        val maxLag=(fps*60.0/60.0).toInt().coerceAtMost(n/2)
        if(maxLag<=minLag)return null
        var bestLag=0;var best=Double.NEGATIVE_INFINITY;var zero=0.0
        for(i in 0 until n)zero+=onset[i]*onset[i]
        for(lag in minLag..maxLag){
            var acc=0.0
            for(i in lag until n)acc+=onset[i]*onset[i-lag]
            val bpm=60.0*fps/lag
            val w=kotlin.math.exp(-.5*(kotlin.math.ln(bpm/120.0)/kotlin.math.ln(2.0)/.9).let{it*it})
            val score=acc/zero*w
            if(score>best){best=score;bestLag=lag}
        }
        if(best<.02)return null
        val period=bestLag.toDouble()
        // DP: score[i] = onset[i] + max_p (score[p] - alpha * log((i-p)/period)^2)
        val alpha=100.0
        val score=DoubleArray(n)
        val back=IntArray(n){-1}
        val lo=(period/2).toInt().coerceAtLeast(1)
        val hi=(period*2).toInt()
        for(i in 0 until n){
            var bestPrev=-1;var bestVal=0.0
            val from=i-hi;val to=i-lo
            if(to>=0){
                bestVal=Double.NEGATIVE_INFINITY
                for(p in from.coerceAtLeast(0)..to){
                    val d=kotlin.math.ln((i-p)/period)
                    val v=score[p]-alpha*d*d
                    if(v>bestVal){bestVal=v;bestPrev=p}
                }
            }
            score[i]=onset[i]+(if(bestPrev>=0)bestVal else 0.0)
            back[i]=bestPrev
        }
        // Start from the best score in the last period, then walk back.
        var end=n-1;var endVal=Double.NEGATIVE_INFINITY
        for(i in (n-1-period.toInt()).coerceAtLeast(0) until n) if(score[i]>endVal){endVal=score[i];end=i}
        val picked=ArrayList<Long>()
        var i=end
        while(i>=0){picked.add(times[i]);i=back[i]}
        picked.reverse()
        if(picked.size<4)return null
        val intervals=LongArray(picked.size-1){picked[it+1]-picked[it]}.sorted()
        val bpm=(60_000_000.0/intervals[intervals.size/2]).toFloat()
        return LongArray(picked.size){picked[it].coerceAtLeast(0L)} to bpm
    }
}
