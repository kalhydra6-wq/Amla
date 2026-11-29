package com.amala.app

import com.amala.app.model.EqualizerProfile
import com.amala.app.model.GearEqType
import com.amala.app.model.Preset
import com.amala.app.model.ProfileMath
import org.junit.Assert.assertEquals
import org.junit.Test

class EqStackTest {

    @Test
    fun `all layers combine into one effective curve`() {
        val profile = EqualizerProfile(
            preset = Preset.FLAT,
            bands = listOf(0, 0, 0, 0, 0),
            gearType = GearEqType.EARBUDS.name,
            typeCurveEnabled = true,
            typeCurveStrength = 100,
            typeCurveUsePreamp = true,
            macroPunch = 100,
            preamp = 0,
        )
        val effective = ProfileMath.effectiveBands(profile, 5, -15_000, 15_000)
        // Earbuds +4 plus punch +3 = +7 dB, but the combined layer is capped at +6 dB for safety.
        assertEquals(600, effective[0])
        assertEquals(100, effective[1])
        assertEquals(-300, ProfileMath.effectivePreamp(profile))
    }

    @Test
    fun `editing an effective band updates the base without changing layers`() {
        val profile = EqualizerProfile(
            preset = Preset.FLAT,
            bands = listOf(0, 0, 0, 0, 0),
            gearType = GearEqType.EARBUDS.name,
            typeCurveEnabled = true,
            macroPunch = 0,
        )
        val base = ProfileMath.baseBandForEffective(profile, 0, 600, 5, -15_000, 15_000)
        assertEquals(200, base)
        val updated = profile.copy(bands = listOf(base, 0, 0, 0, 0))
        assertEquals(600, ProfileMath.effectiveBands(updated, 5, -15_000, 15_000)[0])
    }
}
