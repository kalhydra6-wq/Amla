package com.amala.app.model

/** Pure model for the informal left/right hearing screening. */
object HearingTest {
    val FREQUENCIES_HZ: List<Int> = listOf(250, 500, 1_000, 2_000, 4_000, 8_000)

    /** Never raise volume automatically; tones are played at a comfortable fixed level. */
    const val TONE_AMPLITUDE = 0.18f
    const val TONE_DURATION_MS = 900L
    const val TONE_GAP_MS = 350L

    data class Result(
        val atMs: Long,
        val leftHeard: List<Boolean>,
        val rightHeard: List<Boolean>,
    ) {
        val leftScore: Int get() = leftHeard.count { it }
        val rightScore: Int get() = rightHeard.count { it }
        val totalSteps: Int get() = FREQUENCIES_HZ.size * 2
        val scorePercent: Int get() = ((leftScore + rightScore) * 100) / totalSteps.coerceAtLeast(1)
    }

    fun formatHz(hz: Int): String = if (hz >= 1_000) "${hz / 1_000} kHz" else "$hz Hz"
}
