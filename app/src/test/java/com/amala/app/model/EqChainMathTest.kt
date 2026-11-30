package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqChainMathTest {

    @Test
    fun clampsEachBandToDeviceAndAppRange() {
        val profile = EqualizerProfile(
            preset = Preset.FLAT,
            bands = List(5) { 1_500 },
            gearType = GearEqType.OTHER.name,
        )
        val final = EqChainMath.finalize(
            rawBandsDb = floatArrayOf(40f, -40f, 11f, 2f, 0f),
            rawPreampDb = 1_200f,
            minDeviceDb = -15f,
            maxDeviceDb = 15f,
            maxTotalBoostDb = 100f,
        )
        assertTrue(final.bandsDb.all { it <= EqChainMath.APP_MAX_BAND_DB })
        assertTrue(final.bandsDb.all { it >= -EqChainMath.APP_MAX_BAND_DB })
        assertEquals(EqChainMath.APP_MAX_BAND_DB, final.bandsDb[0], 0.001f)
        assertEquals(-EqChainMath.APP_MAX_BAND_DB, final.bandsDb[1], 0.001f)
        assertEquals(EqChainMath.MAX_PREAMP_DB, final.preampDb, 0.001f)
    }

    @Test
    fun clampsToNarrowDeviceRange() {
        val final = EqChainMath.finalize(
            rawBandsDb = floatArrayOf(9f, -9f),
            rawPreampDb = 0f,
            minDeviceDb = -6f,
            maxDeviceDb = 6f,
            maxTotalBoostDb = 100f,
        )
        assertEquals(6f, final.bandsDb[0], 0.001f)
        assertEquals(-6f, final.bandsDb[1], 0.001f)
    }

    @Test
    fun safetyCapScalesBoostsAndLowersPreamp() {
        val final = EqChainMath.finalize(
            rawBandsDb = floatArrayOf(10f, 12f, 8f, -2f),
            rawPreampDb = 0f,
            minDeviceDb = -15f,
            maxDeviceDb = 15f,
            maxTotalBoostDb = 18f,
        )
        assertTrue(final.capped)
        val sum = final.bandsDb.sumOf { maxOf(0f, it).toDouble() }.toFloat()
        assertEquals(18f, sum, 0.01f)
        assertEquals(18f, final.totalBoostDb, 0.01f)
        assertTrue(final.preampDb < 0f)
        assertTrue(final.bandsDb[3] == -2f)
    }

    @Test
    fun withinCapIsNotChanged() {
        val final = EqChainMath.finalize(
            rawBandsDb = floatArrayOf(4f, 5f, -3f),
            rawPreampDb = -2f,
            minDeviceDb = -15f,
            maxDeviceDb = 15f,
            maxTotalBoostDb = 18f,
        )
        assertFalse(final.capped)
        assertEquals(9f, final.totalBoostDb, 0.001f)
        assertEquals(-2f, final.preampDb, 0.001f)
    }

    @Test
    fun toneControlsAtZeroAndHundredWithPresetAndGearCurves() {
        val base = EqualizerProfile(
            preset = Preset.BASS_BOOST,
            bands = ProfileMath.levels(Preset.BASS_BOOST, 5, -15_000, 15_000),
            gearType = GearEqType.IEM.name,
        )
        val zero = base.copy(macroPunch = 0, macroWarmth = 0, macroVocal = 0, macroTreble = 0)
        val full = base.copy(macroPunch = 100, macroWarmth = 100, macroVocal = 100, macroTreble = 100)

        val zeroRaw = EqChainMath.rawSimpleBandsDb(zero, 5)
        val fullRaw = EqChainMath.rawSimpleBandsDb(full, 5)
        assertTrue(fullRaw[0] > zeroRaw[0])
        assertTrue(fullRaw[4] > zeroRaw[4])

        val zeroFinal = EqChainMath.finalize(zeroRaw, 0f, -15f, 15f, 18f)
        val fullFinal = EqChainMath.finalize(fullRaw, 0f, -15f, 15f, 18f)
        assertTrue(fullFinal.totalBoostDb <= 18f)
        assertTrue(fullFinal.bandsDb.all { it <= 15f })
        assertTrue(fullFinal.capped || fullFinal.totalBoostDb == zeroFinal.totalBoostDb)
    }
}
