package com.amala.app.model

import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Small, local-only loudness helpers.
 * These are rough RMS-based estimates, NOT calibrated BS.1770 LUFS measurements.
 */
object LoudnessMath {

    fun rms(samples: ShortArray): Float {
        if (samples.isEmpty()) return 0f
        var sum = 0.0
        for (sample in samples) {
            val normalized = sample.toDouble() / Short.MAX_VALUE
            sum += normalized * normalized
        }
        return sqrt(sum / samples.size).toFloat()
    }

    fun estimatedLufs(rms: Float): Float? {
        if (!rms.isFinite() || rms <= 0f || rms > 1f) return null
        return (20f * log10(rms) + 3f).coerceIn(-90f, 0f)
    }

    fun gainForTarget(measuredLufs: Float, targetLufs: Float): Float =
        (targetLufs - measuredLufs).coerceIn(-15f, 15f)

    fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()
}
