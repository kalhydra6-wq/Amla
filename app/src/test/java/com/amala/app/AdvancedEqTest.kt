package com.amala.app

import com.amala.app.model.AdvancedEq
import com.amala.app.model.EqualizerProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvancedEqTest {

    @Test
    fun `band tables have expected sizes and increasing frequencies`() {
        assertEquals(10, AdvancedEq.bands10.size)
        assertEquals(31, AdvancedEq.bands31.size)
        assertTrue(AdvancedEq.bands31.zipWithNext().all { it.first < it.second })
    }

    @Test
    fun `advanced gains combine offsets and stay within limits`() {
        val profile = EqualizerProfile(
            preset = com.amala.app.model.Preset.FLAT,
            bands = List(5) { 0 },
            eqMode = AdvancedEq.ADVANCED,
            advancedBandCount = 10,
            advancedGains = List(10) { 100 },
        )
        val gains = AdvancedEq.effectiveGainsDb(profile, 10)
        assertEquals(10, gains.size)
        assertTrue(gains.all { it in -15f..15f })
    }
}
