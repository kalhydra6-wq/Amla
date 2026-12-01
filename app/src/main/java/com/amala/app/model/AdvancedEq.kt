package com.amala.app.model

/** Fixed log-spaced band tables for the advanced parametric EQ. No measurement data. */
object AdvancedEq {
    const val SIMPLE = "SIMPLE"
    const val ADVANCED = "ADVANCED"

    val bands10 = listOf(
        60f, 170f, 310f, 600f, 1_000f, 3_000f, 6_000f, 10_000f, 12_000f, 16_000f,
    )

    val bands31 = listOf(
        20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
        200f, 250f, 315f, 400f, 500f, 630f, 800f, 1_000f, 1_250f, 1_600f,
        2_000f, 2_500f, 3_150f, 4_000f, 5_000f, 6_300f, 8_000f, 10_000f,
        12_500f, 16_000f, 20_000f,
    )

    fun frequencies(count: Int): List<Float> = when (count) {
        31 -> bands31
        else -> bands10
    }

    /** Per-band curve from the profile when present, otherwise the fixed table. */
    fun frequencies(profile: EqualizerProfile, count: Int): FloatArray {
        val stored = profile.advancedFrequencies
        return if (stored.size == count) {
            FloatArray(count) { i -> stored[i].coerceIn(20f, 20_000f) }
        } else {
            frequencies(count).toFloatArray()
        }
    }

    /** Per-band Q from the profile when present, otherwise the mode default. */
    fun qValues(profile: EqualizerProfile, count: Int): FloatArray {
        val stored = profile.advancedQ
        val fallback = if (count == 31) 4.32f else 1.4f
        return if (stored.size == count) {
            FloatArray(count) { i -> stored[i].coerceIn(0.1f, 10f) }
        } else {
            FloatArray(count) { fallback }
        }
    }

    /** Combines the user's advanced gains with all EQ offset layers (millibels -> dB). */
    fun effectiveGainsDb(profile: EqualizerProfile, count: Int): FloatArray {
        val size = frequencies(count).size
        val raw = EqChainMath.rawAdvancedBandsDb(profile, size)
        val preampEach = ProfileMath.effectivePreamp(profile) / 100f / size
        return FloatArray(size) { i ->
            (raw[i] + preampEach).coerceIn(
                -EqChainMath.APP_MAX_BAND_DB,
                EqChainMath.APP_MAX_BAND_DB,
            )
        }
    }
}
