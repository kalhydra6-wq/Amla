package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerEqTest {

    @Test
    fun allSpeakerPresetsHaveTenBoundedBands() {
        SpeakerEq.all.forEach { preset ->
            val gains = SpeakerEq.gainsDb(preset)
            assertEquals(10, gains.size)
            assertTrue(preset.name, gains.all { it in -12f..12f })
        }
    }

    @Test
    fun applyingSpeakerSetsBothEnginePaths() {
        val preset = SpeakerEq.all.first { it.name == "Phone speaker" }
        val profile = SpeakerEq.apply(preset, EqualizerProfile(Preset.FLAT, List(5) { 0 }))
        assertEquals(AdvancedEq.ADVANCED, profile.eqMode)
        assertTrue(profile.paCeqParametric)
        assertEquals(10, profile.advancedGains.size)
        assertTrue(profile.aiOffsets.isEmpty())
    }
}
