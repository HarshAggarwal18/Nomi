package io.github.harshaggarwal18.nomi.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PanelFitTest {
    @Test
    fun theUsualPanelIsNotShrunk() {
        assertEquals(1f, PanelFit.scale(height = 0.7f, width = 1f), 0f)
        assertEquals(1f, PanelFit.scale(height = 0.9f, width = 1f), 0f)
    }

    @Test
    fun aNarrowerPanelGetsSmallerInsides() {
        val narrow = PanelFit.scale(height = 0.7f, width = 0.72f)
        assertEquals(0.79f, narrow, 0.001f)
        assertTrue(PanelFit.scale(height = 0.7f, width = 0.6f) < narrow)
    }

    @Test
    fun aShorterPanelGetsSmallerInsides() {
        assertTrue(PanelFit.scale(height = 0.5f, width = 1f) < PanelFit.scale(height = 0.6f, width = 1f))
    }

    @Test
    fun theTighterSideDecides() {
        assertEquals(PanelFit.scale(height = 0.7f, width = 0.6f), PanelFit.scale(height = 0.9f, width = 0.6f), 0f)
    }

    @Test
    fun neverSmallerThanReadable() {
        assertEquals(PanelFit.SMALLEST, PanelFit.scale(height = 0.35f, width = 0.55f), 0f)
        assertEquals(PanelFit.SMALLEST, PanelFit.scale(height = 0f, width = 0f), 0f)
    }
}
