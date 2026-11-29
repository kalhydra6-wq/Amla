package com.amala.app.audio

/** Pure hysteresis logic for the shared "audio active" signal. */
object AudioActivityLogic {

    const val LEVEL_THRESHOLD_DBFS = -50f
    const val ACTIVATE_MS = 1_000L
    const val DEACTIVATE_MS = 2_000L

    data class State(
        val active: Boolean = false,
        val aboveMs: Long = 0L,
        val belowMs: Long = 0L,
        val source: String = "level",
    )

    fun step(state: State, levelDbFs: Float?, playbackCallbackActive: Boolean, deltaMs: Long): State {
        val hasLevel = levelDbFs != null && levelDbFs > LEVEL_THRESHOLD_DBFS
        val activeNow = hasLevel || playbackCallbackActive
        val source = when {
            hasLevel && playbackCallbackActive -> "level + playback callback"
            hasLevel -> "level > -50 dBFS"
            playbackCallbackActive -> "playback callback"
            else -> "silent"
        }
        return if (activeNow) {
            val above = (state.aboveMs + deltaMs).coerceAtMost(ACTIVATE_MS)
            if (!state.active && above >= ACTIVATE_MS) {
                State(true, above, 0L, source)
            } else {
                State(state.active, above, 0L, source)
            }
        } else {
            val below = (state.belowMs + deltaMs).coerceAtMost(DEACTIVATE_MS)
            if (state.active && below >= DEACTIVATE_MS) {
                State(false, 0L, below, source)
            } else {
                State(state.active, 0L, below, source)
            }
        }
    }
}
