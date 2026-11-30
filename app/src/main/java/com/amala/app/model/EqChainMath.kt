package com.amala.app.model

import kotlin.math.max

/**
 * Single source of truth for the final EQ curve.
 *
 * Every layer (manual bands / advanced gains, gear type curve, tone controls,
 * Auto-EQ offsets) is summed here first, then clamped to the device range and
 * to the app's +/-15 dB ceiling, then limited by the global boost cap.
 * No effect API may ever be called with values that did not pass through here.
 */
object EqChainMath {

    const val APP_MAX_BAND_DB = 15f
    const val DEFAULT_MAX_TOTAL_BOOST_DB = 18f
    const val MIN_PREAMP_DB = -12f
    const val MAX_PREAMP_DB = 6f

    data class FinalEq(
        val bandsDb: FloatArray,
        val preampDb: Float,
        val totalBoostDb: Float,
        val capped: Boolean,
    )

    /** All simple-mode layers summed, in dB, before any clamping. */
    fun rawSimpleBandsDb(profile: EqualizerProfile, bandCount: Int): FloatArray {
        val count = bandCount.coerceAtLeast(1)
        val base = profile.bands.map { it / 100f }
        val layers = ProfileMath.layerOffsets(profile, count).map { it / 100f }
        val ai = ProfileMath.resample(profile.aiOffsets.map { it / 100f }, count)
        return FloatArray(count) { i ->
            (base.getOrNull(i) ?: 0f) + (layers.getOrNull(i) ?: 0f) + (ai.getOrNull(i) ?: 0f)
        }
    }

    /** All advanced-mode layers summed, in dB, before any clamping. */
    fun rawAdvancedBandsDb(profile: EqualizerProfile, requestedCount: Int): FloatArray {
        val count = if (requestedCount == 31) 31 else 10
        val base = if (profile.advancedGains.size == count) {
            profile.advancedGains.map { it / 100f }
        } else {
            List(count) { 0f }
        }
        val fiveLayer = ProfileMath.layerOffsets(profile, 5).map { it / 100f }
        val layers = ProfileMath.resample(fiveLayer, count)
        val ai = ProfileMath.resample(profile.aiOffsets.map { it / 100f }, count)
        return FloatArray(count) { i ->
            base[i] + layers[i] + ai[i]
        }
    }

    /**
     * Clamps each band, clamps the preamp, then enforces the combined boost cap.
     * Returns a copy — the caller's array is never mutated.
     */
    fun finalize(
        rawBandsDb: FloatArray,
        rawPreampDb: Float,
        minDeviceDb: Float,
        maxDeviceDb: Float,
        maxTotalBoostDb: Float = DEFAULT_MAX_TOTAL_BOOST_DB,
    ): FinalEq {
        val lower = maxOf(minDeviceDb, -APP_MAX_BAND_DB)
        val upper = minOf(maxDeviceDb, APP_MAX_BAND_DB)
        val bands = FloatArray(rawBandsDb.size) { i -> rawBandsDb[i].coerceIn(lower, upper) }
        var preamp = rawPreampDb.coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
        val cap = maxTotalBoostDb.coerceIn(0f, 24f)
        var total = bands.sumOf { max(0f, it).toDouble() }.toFloat()
        var capped = false
        if (total > cap) {
            val scale = if (total > 0f) cap / total else 1f
            for (i in bands.indices) {
                if (bands[i] > 0f) bands[i] *= scale
            }
            val excess = total - cap
            preamp = (preamp - max(0f, excess) * 0.25f).coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
            total = cap
            capped = true
        }
        return FinalEq(bands, preamp, total, capped)
    }

    fun effective(
        profile: EqualizerProfile,
        bandCount: Int,
        advanced: Boolean,
        minDeviceDb: Float,
        maxDeviceDb: Float,
        maxTotalBoostDb: Float = DEFAULT_MAX_TOTAL_BOOST_DB,
    ): FinalEq {
        val raw = if (advanced) {
            rawAdvancedBandsDb(profile, bandCount)
        } else {
            rawSimpleBandsDb(profile, bandCount)
        }
        val preamp = ProfileMath.effectivePreamp(profile) / 100f
        return finalize(raw, preamp, minDeviceDb, maxDeviceDb, maxTotalBoostDb)
    }
}
