package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaCeqTest {

    @Test
    fun graphicCurveMatchesExportedPoints() {
        assertEquals(-0.553472, PaCeq.interpolate(PaCeq.graphic, 62f), 0.001)
        assertEquals(4.281430, PaCeq.interpolate(PaCeq.graphic, 124f), 0.001)
        assertEquals(-1.834904, PaCeq.interpolate(PaCeq.graphic, 3993f), 0.001)
        assertEquals(0.0, PaCeq.interpolate(PaCeq.graphic, 16000f), 0.001)
    }

    @Test
    fun interpolationStaysWithinCurveRange() {
        val gains = PaCeq.gainsDb(PaCeq.graphic, AdvancedEq.frequencies(10))
        assertTrue(gains.all { it >= -2f && it <= 5f })
        assertEquals(10, gains.size)
    }

    @Test
    fun parametricCurveHasSixBandsWithQ15() {
        assertEquals(6, PaCeq.parametric.size)
        assertTrue(PaCeq.parametric.all { it.q == 1.5 })
        val applied = PaCeq.applyParametric(EqualizerProfile(Preset.FLAT, List(5) { 0 }))
        assertTrue(applied.paCeqParametric)
        assertEquals(6, applied.paCeqFrequencies.size)
        assertEquals(6, applied.paCeqGains.size)
        assertEquals(6, applied.paCeqQ.size)
    }

    @Test
    fun graphicLoadClearsParametric() {
        val parametric = PaCeq.applyParametric(EqualizerProfile(Preset.FLAT, List(5) { 0 }))
        val graphic = PaCeq.applyGraphic(parametric, 10)
        assertFalse(graphic.paCeqParametric)
        assertTrue(graphic.paCeqFrequencies.isEmpty())
    }

    @Test
    fun applyingGraphicClearsOffsetLayers() {
        val base = EqualizerProfile(
            preset = Preset.BASS_BOOST,
            bands = ProfileMath.levels(Preset.BASS_BOOST, 5, -15_000, 15_000),
            macroPunch = 100,
            typeCurveEnabled = true,
            aiOffsets = listOf(300, 300),
        )
        val applied = PaCeq.applyGraphic(base, 10)
        assertEquals(AdvancedEq.ADVANCED, applied.eqMode)
        assertEquals(10, applied.advancedGains.size)
        assertEquals(0, applied.macroPunch)
        assertFalse(applied.typeCurveEnabled)
        assertTrue(applied.aiOffsets.isEmpty())
        assertTrue(applied.advancedGains.all { it in -1_500..1_500 })
    }
}
