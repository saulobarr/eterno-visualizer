package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Test

class ProjectThumbnailsTest {
    @Test fun keepsAspectAndCapsWidth() {
        assertEquals(270 to 600, ProjectThumbnails.sizeFor(1080, 2400))
        assertEquals(270 to 151, ProjectThumbnails.sizeFor(1920, 1080))
        assertEquals(100 to 200, ProjectThumbnails.sizeFor(100, 200))
    }
}
