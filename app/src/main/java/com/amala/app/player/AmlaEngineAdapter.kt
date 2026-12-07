package com.amala.app.player

import com.amala.app.model.AdvancedEq
import com.amala.app.model.EqChainMath
import com.amala.app.model.EqualizerProfile

/**
 * Bridge from the app's existing profile/preset/Auto-EQ math to the native
 * engine. All values pass through [EqChainMath] before reaching JNI, so the
 * engine never receives an out-of-range or uncapped band.
 */
object AmlaEngineAdapter {

    fun apply(
        processor: AmlaEngineProcessor,
        profile: EqualizerProfile,
        maxTotalBoostDb: Float = EqChainMath.DEFAULT_MAX_TOTAL_BOOST_DB,
    ) {
        val advanced = profile.eqMode == AdvancedEq.ADVANCED && profile.enabled
        val count = if (advanced) normalizeCount(profile.advancedBandCount) else 10
        val finalEq = EqChainMath.effective(
            profile,
            count,
            advanced,
            -EqChainMath.APP_MAX_BAND_DB,
            EqChainMath.APP_MAX_BAND_DB,
            maxTotalBoostDb,
        )
        val frequencies = if (advanced) {
            AdvancedEq.frequencies(profile, count)
        } else {
            AdvancedEq.frequencies(count).toFloatArray()
        }
        val q = if (advanced) AdvancedEq.qValues(profile, count).average().toFloat() else 1.4f
        processor.setEq(frequencies, finalEq.bandsDb, q)
        processor.setBypass(!profile.enabled)
    }

    /** Keep playback bit-identical until a profile is applied. */
    fun pause(processor: AmlaEngineProcessor) {
        processor.setBypass(true)
    }

    fun flat(
        processor: AmlaEngineProcessor,
        requestedCount: Int = 10,
    ) {
        val count = normalizeCount(requestedCount)
        processor.setEq(AdvancedEq.frequencies(count).toFloatArray(), FloatArray(count), qFor(count))
        processor.setBypass(false)
    }

    private fun normalizeCount(count: Int): Int = if (count >= 31) 31 else 10

    private fun qFor(count: Int): Float = if (count >= 31) 4.32f else 1.4f
}
