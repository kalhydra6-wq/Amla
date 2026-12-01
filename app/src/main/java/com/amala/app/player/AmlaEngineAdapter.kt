package com.amala.app.player

import com.amala.app.model.AdvancedEq
import com.amala.app.model.EqualizerProfile

/**
 * Bridge from the app's existing profile/preset/Auto-EQ math to the native
 * engine. No profile math is duplicated here — [AdvancedEq] remains the single
 * source of truth for frequencies and combined gains.
 */
object AmlaEngineAdapter {

    fun apply(processor: AmlaEngineProcessor, profile: EqualizerProfile, requestedCount: Int = 10) {
        val count = normalizeCount(requestedCount)
        processor.setEq(
            frequencies = AdvancedEq.frequencies(profile, count),
            gains = AdvancedEq.effectiveGainsDb(profile, count),
            q = AdvancedEq.qValues(profile, count).average().toFloat(),
        )
        processor.setBypass(!profile.enabled)
    }

    /** Until the EQ UI is connected, keep playback bit-identical (limiter included in the engine, just paused). */
    fun pause(processor: AmlaEngineProcessor) {
        processor.setBypass(true)
    }

    fun flat(processor: AmlaEngineProcessor, requestedCount: Int = 10) {
        val count = normalizeCount(requestedCount)
        processor.setEq(AdvancedEq.frequencies(count).toFloatArray(), FloatArray(count), qFor(count))
        processor.setBypass(false)
    }

    private fun normalizeCount(count: Int): Int = if (count >= 31) 31 else 10

    private fun qFor(count: Int): Float = if (count >= 31) 4.32f else 1.4f
}
