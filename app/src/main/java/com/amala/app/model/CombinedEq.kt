package com.amala.app.model

/**
 * Pure helper that merges every offline EQ layer before anything reaches an
 * audio effect. Reused by the UI (MainViewModel) and notification actions
 * (AudioController) so both paths stay identical.
 */
object CombinedEq {

    data class Selection(
        val brand: String? = null,
        val speaker: String? = null,
        val autoEq: PaCeq.Points? = null,
    ) {
        val label: String
            get() = listOfNotNull(
                brand?.let { "Brand: $it" },
                speaker?.let { "Speaker: $it" },
                autoEq?.let { "AutoEQ" },
            ).joinToString(" + ")
    }

    data class Points(val bands: List<PaCeq.Point>, val preampDb: Float)

    fun build(
        base: EqualizerProfile,
        selection: Selection,
        maxTotalBoostDb: Float = EqChainMath.DEFAULT_MAX_TOTAL_BOOST_DB,
    ): EqualizerProfile {
        if (selection.brand == null && selection.speaker == null && selection.autoEq == null) return base

        val frequencies = AdvancedEq.frequencies(10)
        val brandGains = selection.brand?.let { BrandEq.gainsDb(it) } ?: FloatArray(10)
        val speakerPreset = selection.speaker?.let { name -> SpeakerEq.all.firstOrNull { it.name == name } }
        val speakerGains = speakerPreset?.let { SpeakerEq.gainsDb(it) } ?: FloatArray(10)
        val autoGains = selection.autoEq?.let { PaCeq.gainsDb(it.bands, frequencies) } ?: FloatArray(10)
        val combined = FloatArray(10) { i -> brandGains[i] + speakerGains[i] + autoGains[i] }
        val preampDb = (selection.brand?.let { BrandEq.curve(it).preampDb } ?: 0) +
            (speakerPreset?.gear?.preampDb ?: 0) +
            (selection.autoEq?.preampDb?.toInt() ?: 0)
        val safe = EqChainMath.finalize(
            combined,
            preampDb.toFloat(),
            -EqChainMath.APP_MAX_BAND_DB,
            EqChainMath.APP_MAX_BAND_DB,
            maxTotalBoostDb,
        )
        return base.copy(
            eqMode = AdvancedEq.ADVANCED,
            advancedBandCount = 10,
            advancedGains = safe.bandsDb.map { (it * 100f).toInt() },
            preamp = (safe.preampDb * 100f).toInt(),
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
            paCeqGains = safe.bandsDb.toList(),
            paCeqQ = List(10) { 1.4f },
        )
    }
}
