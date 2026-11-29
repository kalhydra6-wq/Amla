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

    /** Combines the user's advanced gains with all EQ offset layers (millibels -> dB). */
    fun effectiveGainsDb(profile: EqualizerProfile, count: Int): FloatArray {
        val size = frequencies(count).size
        val base = if (profile.advancedGains.size == size) {
            profile.advancedGains.map { it / 100f }
        } else {
            List(size) { 0f }
        }
        val fiveOffsets = ProfileMath.layerOffsets(profile, 5).map { it / 100f }
        val mapped = ProfileMath.resample(fiveOffsets, size)
        val ai = ProfileMath.resample(profile.aiOffsets.map { it / 100f }, size)
        val preampEach = ProfileMath.effectivePreamp(profile) / 100f / size
        return FloatArray(size) { i ->
            (base[i] + mapped[i] + ai[i] + preampEach).coerceIn(-15f, 15f)
        }
    }
}
