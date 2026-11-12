package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the compact preview fix reported by real Redmi screenshot QA. */
class StudioPreviewPresentationTest {

    @Test fun toolFocusedPreviewNeverShowsStatusText() {
        assertFalse(StudioPreviewPresentation.showStatus(true, 300f, 520f))
        assertFalse(StudioPreviewPresentation.showStatus(true, 160f, 280f))
    }

    @Test fun toolFocusedPreviewNeverShowsFullscreenOverlay() {
        assertFalse(StudioPreviewPresentation.showFullscreenShortcut(true, 300f, 520f))
    }

    @Test fun tinyPortraitPreviewHidesStatusText() {
        assertFalse(StudioPreviewPresentation.showStatus(false, 80f, 180f))
        assertFalse(StudioPreviewPresentation.showStatus(false, 144f, 300f))
        assertFalse(StudioPreviewPresentation.showStatus(false, 200f, 219f))
    }

    @Test fun normalPhonePreviewCanShowStatus() {
        assertTrue(StudioPreviewPresentation.showStatus(false, 170f, 302f))
    }

    @Test fun largeTabletPreviewCanShowStatus() {
        assertTrue(StudioPreviewPresentation.showStatus(false, 400f, 700f))
    }

    @Test fun smallPreviewHasNoFullscreenOverlay() {
        assertFalse(StudioPreviewPresentation.showFullscreenShortcut(false, 88f, 200f))
        assertFalse(StudioPreviewPresentation.showFullscreenShortcut(false, 350f, 189f))
    }

    @Test fun normalPreviewHasFullscreenShortcut() {
        assertTrue(StudioPreviewPresentation.showFullscreenShortcut(false, 170f, 302f))
    }

    @Test fun invalidSizesNeverDisplayChrome() {
        assertFalse(StudioPreviewPresentation.showStatus(false, Float.NaN, 520f))
        assertFalse(StudioPreviewPresentation.showStatus(false, 400f, Float.POSITIVE_INFINITY))
        assertFalse(StudioPreviewPresentation.showFullscreenShortcut(false, Float.NEGATIVE_INFINITY, 1000f))
    }

    @Test fun projectCountsUseCorrectPortugueseSingularAndPlural() {
        assertEquals("0 salvos", StudioPreviewPresentation.savedProjectCount(0))
        assertEquals("1 salvo", StudioPreviewPresentation.savedProjectCount(1))
        assertEquals("2 salvos", StudioPreviewPresentation.savedProjectCount(2))
        assertEquals("60 salvos", StudioPreviewPresentation.savedProjectCount(60))
    }

    @Test fun invalidNegativeProjectCountIsSafe() {
        assertEquals("0 salvos", StudioPreviewPresentation.savedProjectCount(-12))
    }
}
