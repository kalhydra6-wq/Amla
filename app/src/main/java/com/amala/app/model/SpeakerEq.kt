package com.amala.app.model

/**
 * Generic speaker-family starting curves, computed on the device from
 * [GearEqType]. Not measurements; every band stays editable in the UI.
 */
object SpeakerEq {

    data class Preset(val name: String, val gear: GearEqType)

    val all: List<Preset> = listOf(
        Preset("Phone speaker", GearEqType.PHONE_SPEAKER),
        Preset("Small Bluetooth speaker", GearEqType.SMALL_BT_SPEAKER),
        Preset("Large speaker", GearEqType.LARGE_SPEAKER),
        Preset("Open-ear / earbuds", GearEqType.EARBUDS),
        Preset("In-ear monitor", GearEqType.IEM),
        Preset("Neutral", GearEqType.OVER_EAR),
    )

    fun gainsDb(preset: Preset): FloatArray {
        val resampled = ProfileMath.resample(preset.gear.bandsDb.map { it.toFloat() }, 10)
        return FloatArray(10) { i -> resampled[i].coerceIn(-12f, 12f) }
    }

    fun apply(preset: Preset, base: EqualizerProfile): EqualizerProfile {
        val gains = gainsDb(preset)
        val frequencies = AdvancedEq.frequencies(10)
        return base.copy(
            eqMode = AdvancedEq.ADVANCED,
            advancedBandCount = 10,
            advancedGains = gains.map { (it * 100f).toInt() },
            preamp = preset.gear.preampDb,
            enabled = true,
            typeCurveEnabled = false,
            macroVocal = 0,
            macroTreble = 0,
            macroWarmth = 0,
            macroPunch = 0,
            aiOffsets = emptyList(),
            custom = true,
            paCeqParametric = true,
            paCeqFrequencies = frequencies.toList(),
            paCeqGains = gains.toList(),
            paCeqQ = List(10) { 1.4f },
        )
    }
}
