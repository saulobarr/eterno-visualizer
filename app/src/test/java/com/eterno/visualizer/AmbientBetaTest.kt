package com.eterno.visualizer

import org.junit.Assert.*
import org.junit.Test

class AmbientBetaTest {
    @Test fun collectionsHaveDistinctArtworkAndEditableDefaults() {
        // Five approved classic collections plus the three Christmas collections (06-08).
        val presets=AmbientArt.values().map { AmbientConfig.preset(it) }
        assertEquals(8,presets.size)
        assertEquals(8,presets.map { it.title }.distinct().size)
        assertEquals(8,presets.map { it.art }.distinct().size)
        assertTrue(presets.all { it.tracks.isNotBlank() && it.density in 0..240 })
        assertEquals(5,presets.count { !it.layered })
    }
    @Test fun configurationRoundTrips() {
        val c=AmbientConfig.preset(AmbientArt.DECO).copy(
            effect=AmbientEffect.PETALS,title="An original playlist",tracks="One\nTwo",
            imageUri="content://image/1",audioUri="content://audio/1",density=111,
            textX=.13f,particleSize=1.2f,showText=false,loopSeconds=23
        )
        assertEquals(c,AmbientConfig.fromJson(c.json()))
    }
    @Test fun invalidDraftIsSafeAndNumericValuesAreBounded() {
        assertEquals(AmbientConfig(),AmbientConfig.fromJson("not json"))
        val c=AmbientConfig.fromJson("""{"density":9999,"speed":-3,"loop":0,"zoom":100,"art":"unknown"}""")
        assertEquals(240,c.density)
        assertEquals(.15f,c.speed,0f)
        assertEquals(5,c.loopSeconds)
        assertEquals(2.5f,c.zoom,0f)
    }
    @Test fun oneHourFramePlanIsMonotonicAndEndsAtDuration() {
        val hour=3_600_000_000L
        val count=AmbientBetaExport.framesFor(hour)
        assertEquals(108_000L,count)
        assertEquals(0L,AmbientBetaExport.framePts(0L))
        assertEquals(hour,AmbientBetaExport.framePts(count))
        assertEquals(450L,AmbientBetaExport.framesFor(15_000_000L))
        assertEquals(15_000_000L,AmbientBetaExport.framePts(450L))
        assertTrue(AmbientBetaExport.framePts(count-1)<hour)
        assertEquals(31L,AmbientBetaExport.framesFor(1_000_001L))
    }
}
