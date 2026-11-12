package com.eterno.visualizer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioWorkspaceFoundationTest {
    @Test fun projectNameCollapsesWhitespace() {
        assertEquals("Meu Visual Eterno",
            StudioProjectLibrary.normalizeName("  Meu   Visual \n Eterno  "))
    }

    @Test fun blankProjectNameFallsBackToUntitled() {
        assertEquals("Sem título", StudioProjectLibrary.normalizeName("\t   "))
    }

    @Test fun projectNameHasASafeMaximumLength() {
        val longName = "Eterno ".repeat(25)
        val clean = StudioProjectLibrary.normalizeName(longName)
        assertTrue(clean.length <= 48)
        assertEquals(clean, StudioProjectLibrary.normalizeName(clean))
    }
}
