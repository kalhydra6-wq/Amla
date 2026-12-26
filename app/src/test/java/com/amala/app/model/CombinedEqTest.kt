package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CombinedEqTest {

    @Test
    fun combinesBrandAndSpeakerWithSafetyCap() {
        val base = EqualizerProfile(Preset.FLAT, List(5) { 0 })
        val result = CombinedEq.build(
            base,
            CombinedEq.Selection(brand = "JBL", speaker = "Phone speaker"),
            maxTotalBoostDb = 18f,
        )
        assertEquals(AdvancedEq.ADVANCED, result.eqMode)
        assertEquals(10, result.advancedGains.size)
        val total = result.advancedGains.filter { it > 0 }.sum() / 100f
        assertTrue("total=$total", total <= 18.1f)
        assertTrue(result.advancedGains.all { it in -1_500..1_500 })
        assertTrue(result.paCeqParametric)
    }

    @Test
    fun labelIncludesAllActiveLayers() {
        val label = CombinedEq.Selection(
            brand = "Sony",
            speaker = "Open-ear / earbuds",
            autoEq = CombinedEq.Points(listOf(PaCeq.Point(1000.0, 2.0)), -4f),
        ).label
        assertEquals("Brand: Sony + Speaker: Open-ear / earbuds + AutoEQ", label)
    }

    @Test
    fun emptySelectionLeavesProfileUntouched() {
        val base = EqualizerProfile(Preset.VOCAL, List(5) { 300 })
        assertEquals(base, CombinedEq.build(base, CombinedEq.Selection()))
    }
}
