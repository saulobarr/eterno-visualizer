package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 1.53.0: Templates 3.0 built on the 1.47-1.52 features. */
@org.junit.Ignore("diagnostic") class CoverTemplates3Test {
    private val long = listOf(StudioPreset.COVER_MIX, StudioPreset.COVER_HYPER)
    private val shorts = listOf(StudioPreset.SHORT_LASERS, StudioPreset.SHORT_TUNNEL)

    @Test fun templatesAreInTheirCategoriesAndTheGallery() {
        long.forEach {
            assertEquals(MainScreensLogic.CreateCategory.LONG, MainScreensLogic.categoryOf(it))
            assertTrue(it in MainScreensLogic.gallery)
        }
        shorts.forEach {
            assertEquals(MainScreensLogic.CreateCategory.SHORTS, MainScreensLogic.categoryOf(it))
            assertTrue(it in MainScreensLogic.gallery)
            assertTrue(it.apply().cover.playerOn)
        }
        (long + shorts).forEach { assertEquals(StudioScene.COVER_STAGE, it.apply().scene) }
    }

    @Test fun eachTemplateShowsItsFeatures() {
        val mix = StudioPreset.COVER_MIX.apply().cover
        assertTrue(mix.stageFx.lasers > 0f && mix.stageFx.nowPlaying && mix.trackEnabled && mix.subEnabled)
        val hyper = StudioPreset.COVER_HYPER.apply().cover
        assertTrue(hyper.stageFx.hyperspace > 0f && hyper.dropFx.style != CoverDropStyle.OFF)
        val lasers = StudioPreset.SHORT_LASERS.apply().cover
        assertTrue(lasers.stageFx.lasers > 0f && lasers.stageFx.soundBadge && lasers.hookFx.on)
        // On the black card backdrop the lasers and the ring still show.
        assertTrue(CoverExtras.stageOnBlack(lasers))
        val tunnel = StudioPreset.SHORT_TUNNEL.apply().cover
        assertTrue(tunnel.stageFx.tunnel > 0f && tunnel.stageFx.askEnabled && tunnel.hookFx.loop)
        assertTrue(CoverExtras.screenFxOn(tunnel))
    }

    @Test fun templatesSurviveSaveAndOpen() {
        (long + shorts).forEach {
            val c = it.apply().cover
            assertEquals(c.sanitized(), CoverStageJson.read(CoverStageJson.write(c)))
            assertEquals(c.stageFx, c.stageFx.sanitized())
        }
    }
}
