package com.amala.app.model

/** Pure, testable decision logic for Background mode. No Android dependencies. */
object BackgroundPolicy {

    fun timeoutMs(idleMinutes: Int): Long =
        idleMinutes.coerceIn(1, 10) * 60_000L

    fun shouldStopOnSilence(
        mode: BackgroundMode,
        playing: Boolean,
        lastPlaybackMs: Long,
        idleMinutes: Int,
        nowMs: Long,
        appVisible: Boolean = false,
    ): Boolean = mode == BackgroundMode.SMART &&
        !appVisible &&
        !playing &&
        (nowMs - lastPlaybackMs) >= timeoutMs(idleMinutes)

    fun shouldRunWhileAppOpen(mode: BackgroundMode, appVisible: Boolean): Boolean =
        mode == BackgroundMode.MANUAL && appVisible

    fun reasonLabel(mode: BackgroundMode): String = when (mode) {
        BackgroundMode.ALWAYS -> "always on"
        BackgroundMode.SMART -> "playing music"
        BackgroundMode.MANUAL -> "app open"
    }
}
