package com.amala.app.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Pure Auto-EQ calculations. All values are dB unless noted. */
object AutoEqMath {

    data class Target(val key: String, val label: String, val bandsDb: FloatArray)

    val targets = listOf(
        Target("BALANCED", "Balanced", floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        Target("WARM", "Warm", floatArrayOf(1f, 2f, 1f, 0f, 0f, -1f, -2f)),
        Target("BRIGHT", "Bright", floatArrayOf(-1f, -2f, -1f, 0f, 1f, 2f, 2f)),
        Target("VOCAL", "Vocal", floatArrayOf(-1f, -1f, 0f, 2f, 2f, 0f, -1f)),
        Target("BASS_LOVER", "Bass-lover", floatArrayOf(3f, 4f, 2f, 0f, -1f, -1f, -1f)),
    )

    fun target(key: String): Target = targets.firstOrNull { it.key == key } ?: targets.first()

    /**
     * Desired offsets in dB for the 7 analysis bands.
     * PRE  = analyser sees signal before Amla EQ -> no compensation.
     * POST = analyser sees signal after Amla EQ  -> subtract applied gain.
     * UNKNOWN -> no adjustment at all.
     */
    fun desiredOffsets(
        relativeDb: FloatArray,
        target: Target,
        strength: Float,
        calibration: String,
        appliedGainDb: FloatArray?,
        maxCorrectionDb: Float,
    ): FloatArray {
        if (calibration == "UNKNOWN" || relativeDb.size != 7) return FloatArray(7)
        val safeStrength = strength.coerceIn(0f, 1f)
        return FloatArray(7) { i ->
            val measured = if (calibration == "POST" && appliedGainDb != null && appliedGainDb.size == 7) {
                relativeDb[i] - appliedGainDb[i]
            } else {
                relativeDb[i]
            }
            val error = target.bandsDb[i] - measured
            val raw = 0.5f * error * safeStrength
            if (abs(raw) < 1f) 0f else raw.coerceIn(-maxCorrectionDb, maxCorrectionDb)
        }
    }

    /** Applies hysteresis and a per-tick rate limit to the current offset. */
    fun stepOffsets(
        currentDb: FloatArray,
        desiredDb: FloatArray,
        maxStepDb: Float,
    ): FloatArray = FloatArray(currentDb.size) { i ->
        val delta = desiredDb[i] - currentDb[i]
        if (abs(delta) < 1f) {
            currentDb[i]
        } else {
            (currentDb[i] + delta.coerceIn(-maxStepDb, maxStepDb)).coerceIn(-4f, 4f)
        }
    }

    fun totalOffsetDb(offsetsDb: FloatArray): Float =
        offsetsDb.sum().coerceIn(-6f, 6f)

    fun reason(offsetsDb: FloatArray, status: String): String = when {
        status != "Analysing..." -> "Paused"
        offsetsDb[0] > 0.5f -> "Bass needs a lift"
        offsetsDb[0] < -0.5f -> "Bass is strong"
        offsetsDb[4] > 0.5f -> "Vocals need clarity"
        offsetsDb[5] > 0.5f -> "Treble needs air"
        else -> "Balanced"
    }

    fun toMillibels(offsetsDb: FloatArray): List<Int> = offsetsDb.map { (it * 100).roundToInt() }
}
