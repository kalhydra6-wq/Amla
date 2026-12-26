package com.amala.app.model

/**
 * Generic brand-family starting curves. These are NOT measurements and are
 * deliberately gentle; they are offline, require no account and never contact
 * the internet. Every brand from [AudioBrands] has an entry.
 */
object BrandEq {

    data class Curve(val shape: List<Float>, val preampDb: Int)

    private val curves: Map<String, Curve> = mapOf(
        "Samsung" to Curve(listOf(0.15f, 0.35f, 0.55f, 0.3f, 0.05f), -2),
        "boAt" to Curve(listOf(0.9f, 0.5f, 0f, -0.1f, 0.1f), -3),
        "OnePlus" to Curve(listOf(0.55f, 0.3f, 0.1f, 0.15f, 0.35f), -2),
        "JBL" to Curve(listOf(0.8f, 0.45f, 0f, -0.1f, 0.1f), -3),
        "Pioneer" to Curve(listOf(0.5f, 0.2f, 0f, 0.2f, 0.5f), -2),
        "Ahuja" to Curve(listOf(0.4f, 0.2f, 0.3f, 0.2f, 0f), -2),
        "Sony" to Curve(listOf(0.2f, 0.4f, 0.6f, 0.3f, 0f), -2),
        "Sennheiser" to Curve(listOf(0.1f, 0f, 0.1f, 0.3f, 0.5f), -1),
        "Bose" to Curve(listOf(0.6f, 0.3f, 0f, -0.2f, -0.1f), -3),
        "AKG" to Curve(listOf(-0.1f, 0f, 0.3f, 0.4f, 0.2f), -1),
        "Beyerdynamic" to Curve(listOf(-0.2f, -0.1f, 0.1f, 0.5f, 0.7f), -2),
        "Shure" to Curve(listOf(-0.3f, 0f, 0.5f, 0.4f, 0f), -2),
        "Audio-Technica" to Curve(listOf(0.3f, 0.1f, 0f, 0.2f, 0.4f), -1),
        "Fostex" to Curve(listOf(0.6f, 0.3f, -0.1f, 0.2f, 0.5f), -3),
        "Hifiman" to Curve(listOf(0.2f, 0f, 0.1f, 0.4f, 0.6f), -1),
        "Audeze" to Curve(listOf(0.7f, 0.4f, 0f, -0.1f, 0.2f), -3),
        "Moondrop" to Curve(listOf(0.1f, 0.2f, 0.4f, 0.3f, 0.1f), -1),
        "1MORE" to Curve(listOf(0.2f, 0.4f, 0.5f, 0.2f, 0f), -2),
        "Etymotic" to Curve(listOf(-0.2f, 0f, 0.4f, 0.3f, 0f), -2),
        "Westone" to Curve(listOf(0.3f, 0.1f, 0f, 0.2f, 0.3f), -1),
        "Final" to Curve(listOf(0.1f, 0.2f, 0.4f, 0.2f, 0.1f), -1),
        "Skullcandy" to Curve(listOf(0.9f, 0.5f, 0f, -0.2f, 0f), -4),
        "Beats" to Curve(listOf(1f, 0.6f, -0.1f, -0.2f, 0.1f), -4),
        "Other" to Curve(listOf(0f, 0f, 0f, 0f, 0f), 0),
    )

    fun curve(brand: String?): Curve = curves[brand] ?: curves.getValue("Other")

    /** Resampled to Amla's 10-band table, in dB. */
    fun gainsDb(brand: String?): FloatArray {
        val resampled = ProfileMath.resample(curve(brand).shape, 10)
        return FloatArray(10) { i -> resampled[i].coerceIn(-1f, 1f) * 12f }
    }

    /** Brand curve on both EQ paths, still passing through the app's safety cap. */
    fun apply(brand: String?, base: EqualizerProfile): EqualizerProfile {
        val gains = gainsDb(brand)
        val frequencies = AdvancedEq.frequencies(10)
        return base.copy(
            eqMode = AdvancedEq.ADVANCED,
            advancedBandCount = 10,
            advancedGains = gains.map { (it * 100f).toInt() },
            preamp = curve(brand).preampDb,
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
