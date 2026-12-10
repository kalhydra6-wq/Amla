package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandEqTest {

    @Test
    fun everyBrandHasACurve() {
        AudioBrands.all.forEach { brand ->
            val gains = BrandEq.gainsDb(brand)
            assertEquals(10, gains.size)
            assertTrue("$brand gain out of range", gains.all { it in -12f..12f })
        }
    }

    @Test
    fun jblPioneerSonyAreDistinct() {
        val jbl = BrandEq.gainsDb("JBL").joinToString()
        val pioneer = BrandEq.gainsDb("Pioneer").joinToString()
        val sony = BrandEq.gainsDb("Sony").joinToString()
        assertTrue(jbl != pioneer && pioneer != sony && jbl != sony)
    }

    @Test
    fun applyingBrandSetsBothEnginePaths() {
        val profile = BrandEq.apply("JBL", EqualizerProfile(Preset.FLAT, List(5) { 0 }))
        assertEquals(AdvancedEq.ADVANCED, profile.eqMode)
        assertTrue(profile.paCeqParametric)
        assertEquals(10, profile.paCeqFrequencies.size)
        assertEquals(10, profile.paCeqGains.size)
        assertTrue(profile.aiOffsets.isEmpty())
        assertEquals(0, profile.macroPunch)
    }
}
