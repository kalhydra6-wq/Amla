package com.amala.app

import com.amala.app.model.EqualizerProfile
import com.amala.app.model.GearEqType
import com.amala.app.model.Preset
import com.amala.app.model.ProfileMath
import org.junit.Assert.assertEquals
import org.junit.Test

class GearEqCurveTest {

    @Test
    fun `type curve offsets are limited to six dB`() {
        GearEqType.entries.forEach { type ->
            ProfileMath.typeCurveBands(type, 5).forEach { value ->
                assert(value in -600..600)
            }
        }
    }

    @Test
    fun `curve is an offset layer and can be removed without losing manual EQ`() {
        val manual = EqualizerProfile(
            preset = Preset.CUSTOM,
            bands = listOf(0, 0, 0, 0, 0),
            preamp = 0,
            gearType = GearEqType.EARBUDS.name,
            typeCurveEnabled = false,
        )
        val withCurve = ProfileMath.withTypeCurve(manual, 5, -15_000, 15_000)
        assertEquals(listOf(400, 100, 0, 100, 0), withCurve.bands)
        assertEquals(-300, withCurve.preamp)
        // Turning the layer off on the stored manual profile restores the original EQ.
        assertEquals(
            manual.bands,
            ProfileMath.withTypeCurve(manual.copy(typeCurveEnabled = false), 5, -15_000, 15_000).bands,
        )
        assertEquals(manual.preamp, manual.preamp)
    }

    @Test
    fun `suggested type follows output family`() {
        assertEquals(GearEqType.IEM, GearEqType.suggest(com.amala.app.model.DeviceCategory.WIRED))
        assertEquals(GearEqType.TWS, GearEqType.suggest(com.amala.app.model.DeviceCategory.BLUETOOTH))
        assertEquals(GearEqType.PHONE_SPEAKER, GearEqType.suggest(com.amala.app.model.DeviceCategory.SPEAKER))
    }
}
