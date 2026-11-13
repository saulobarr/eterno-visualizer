package com.eterno.visualizer

import kotlin.math.min

/**
 * Explicit media-time animation phase: no previous frame and no wall clock.
 * Reused output object keeps Android render loops allocation-free.
 */
internal object StudioTransitionClock {
    class Frame {
        var progress: Float=0f
        var fromLogo: Boolean=true
        var envelope: Float=1f
    }

    fun sampleInto(mediaTimeMs: Long, periodMs: Int, transitionMs: Int,
                   trackDurationMs: Long, output: Frame,
                   easing: StudioTransitionEasing = StudioTransitionEasing.SMOOTH) {
        val safeTime=mediaTimeMs.coerceAtLeast(0L)
        val half=(periodMs.coerceIn(2000,20000)/2).toLong()
        val transition=transitionMs.coerceIn(200,2500).toLong().coerceAtMost(half-100L)
        val cycle=safeTime/half
        val within=safeTime%half
        output.fromLogo=cycle%2L==0L
        val raw=((within-(half-transition)).toFloat()/transition).coerceIn(0f,1f)
        output.progress=easing.sample(raw)
        val intro=smooth((safeTime.toFloat()/900f).coerceIn(0f,1f))
        val outro=if(trackDurationMs>4000L)
            smooth(((trackDurationMs-safeTime).toFloat()/1150f).coerceIn(0f,1f))
        else 1f
        output.envelope=min(intro,outro)
    }

    private fun smooth(value:Float):Float=value*value*(3f-2f*value)
}
