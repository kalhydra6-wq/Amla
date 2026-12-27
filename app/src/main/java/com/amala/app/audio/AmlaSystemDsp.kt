@file:JvmName("AmlaSystemDspKt")

package com.amala.app.audio

import com.amala.app.player.engineAvailable

/**
 * Opt-in system-capture DSP bridge backed by Google Oboe (Apache-2.0).
 * Consent-based MediaProjection PCM is pushed from [CaptureEngine] and rendered
 * through the same native [AmlaEngine]/[AmlaDsp] via an Oboe low-latency stream.
 */
object AmlaSystemDsp {

    fun start(sampleRate: Int = 48_000): String? {
        if (!engineAvailable()) return "Native audio library unavailable"
        val prefs = com.amala.app.data.AmlaPreferences(
            com.amala.app.data.SharedPreferencesStore(
                com.amala.app.AmlaApplication.appContext ?: return "App context unavailable",
            ),
        )
        val count = 10
        val freqs = com.amala.app.model.AdvancedEq.frequencies(count).toFloatArray()
        val gains = FloatArray(count) // base EQ curve is handled inside AmlaDsp mode
        val ok = nativeSystemStart(
            sampleRate,
            prefs.dspMode.ordinal,
            prefs.dspStrength,
            freqs,
            gains,
        )
        return if (ok) null else "Oboe could not open a low-latency output stream on this device"
    }

    fun push(data: ByteArray, frames: Int) {
        runCatching { nativeSystemPush(data, frames) }
    }

    fun stop() = runCatching { nativeSystemStop() }

    fun active(): Boolean = engineAvailable() && runCatching { nativeSystemActive() }.getOrDefault(false)

    fun diagnostics(): String =
        "underruns=${runCatching { nativeSystemUnderruns() }.getOrDefault(0)} " +
            "overruns=${runCatching { nativeSystemOverruns() }.getOrDefault(0)} " +
            "active=${active()}"

    private external fun nativeSystemStart(
        sampleRate: Int,
        dspMode: Int,
        strength: Float,
        frequencies: FloatArray,
        gains: FloatArray,
    ): Boolean

    private external fun nativeSystemStop()
    private external fun nativeSystemPush(data: ByteArray, frames: Int)
    private external fun nativeSystemUnderruns(): Int
    private external fun nativeSystemOverruns(): Int
    private external fun nativeSystemActive(): Boolean
}
