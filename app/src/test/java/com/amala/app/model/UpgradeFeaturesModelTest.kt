package com.amala.app.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpgradeFeaturesModelTest {

    @Test
    fun requestedSignaturePresetsExistWithoutShiftingExistingOrdinals() {
        assertEquals("Rock", Preset.ROCK.label)
        assertEquals("Pop", Preset.POP.label)
        assertEquals("Classical", Preset.CLASSICAL.label)
        assertEquals("Jazz", Preset.JAZZ.label)
        assertEquals("Vocal", Preset.VOCAL.label)
        assertEquals("Deep Bass", Preset.DEEP_BASS.label)
        assertEquals("EDM", Preset.EDM.label)
        assertEquals("Gaming", Preset.GAMING.label)
        assertEquals("Movie", Preset.MOVIE.label)
        assertEquals(Preset.AIRY_TREBLE.ordinal + 1, Preset.DEEP_BASS.ordinal)
    }

    @Test
    fun bluetoothSpeakerIsDistinguishedFromEarbuds() {
        val speaker = AudioDevice(
            id = "BLUETOOTH:jbl_flip",
            name = "JBL Flip 6",
            category = DeviceCategory.BLUETOOTH,
            typeLabel = "Bluetooth A2DP",
        )
        val earbuds = AudioDevice(
            id = "BLUETOOTH:oneplus_buds",
            name = "OnePlus Buds",
            category = DeviceCategory.BLUETOOTH,
            typeLabel = "Bluetooth A2DP",
        )
        assertEquals(DeviceKind.BLUETOOTH_SPEAKER, AudioDevices.deviceKind(speaker))
        assertEquals(AudioCategorySetting.BLUETOOTH_SPEAKER, AudioDevices.categorySettingFor(speaker))
        assertEquals(DeviceKind.EARBUDS, AudioDevices.deviceKind(earbuds))
        assertEquals(AudioCategorySetting.EARBUDS, AudioDevices.categorySettingFor(earbuds))
    }

    @Test
    fun hearingTestHasSixSafeFrequencies() {
        assertEquals(listOf(250, 500, 1_000, 2_000, 4_000, 8_000), HearingTest.FREQUENCIES_HZ)
        assertTrue(HearingTest.TONE_AMPLITUDE <= 0.25f)
        val result = HearingTest.Result(
            atMs = 1L,
            leftHeard = listOf(true, true, false, true, false, true),
            rightHeard = listOf(true, false, false, false, false, false),
        )
        assertEquals(4, result.leftScore)
        assertEquals(1, result.rightScore)
        assertEquals(42, result.scorePercent)
        assertEquals("1 kHz", HearingTest.formatHz(1_000))
        assertEquals("250 Hz", HearingTest.formatHz(250))
    }
}
