package com.amala.app.player

import com.amala.app.audio.AudioController
import com.amala.app.model.EqualizerProfile

/**
 * Same-process bridge between the EQ UI and the native processor owned by
 * [AmlaPlayerService]. Global mode is completely independent of this path.
 */
object AmlaEngineBridge {

    @Volatile
    private var processor: AmlaEngineProcessor? = null

    @Volatile
    private var enabled = false

    @Volatile
    private var gainReductionDb = 0f

    @Volatile
    private var peakBandDb = 0f

    @Volatile
    private var bypassed = true

    fun attach(processor: AmlaEngineProcessor) {
        com.amala.app.CrashLogger.log("player_dsp_attach")
        this.processor = processor
        val context = com.amala.app.AmlaApplication.appContext
        if (context != null) {
            val prefs = com.amala.app.data.AmlaPreferences(
                com.amala.app.data.SharedPreferencesStore(context),
            )
            applyDspSettings(prefs.dspMode, prefs.dspStrength)
            com.amala.app.data.ImpulseStore.load(context)?.let { ir ->
                runCatching { applyConvolver(ir.stereoFloats, ir.sampleRate) }
            }
        }
        apply(AudioController.profile, AudioController.maxTotalBoostDb)
    }

    fun detach(processor: AmlaEngineProcessor) {
        if (this.processor === processor) {
            this.processor = null
            enabled = false
            gainReductionDb = 0f
            peakBandDb = 0f
            bypassed = true
        }
    }

    fun apply(profile: EqualizerProfile, maxTotalBoostDb: Float) {
        val current = processor ?: return
        runCatching {
            val result = AmlaEngineAdapter.apply(current, profile, maxTotalBoostDb)
            enabled = profile.enabled
            bypassed = !profile.enabled
            peakBandDb = result?.bandsDb?.maxOrNull() ?: 0f
            gainReductionDb = current.gainReductionDb()
            com.amala.app.CrashLogger.log(
                "Player EQ: bands=${result?.bandsDb?.size} peak=${String.format(java.util.Locale.US, "%.1f", peakBandDb)}dB bypass=$bypassed",
            )
        }
    }

    fun isActive(): Boolean = processor != null && enabled

    fun isAttached(): Boolean = processor != null

    fun gainReductionDb(): Float = if (enabled) gainReductionDb else 0f

    fun peakBandDb(): Float = if (enabled) peakBandDb else 0f

    fun isBypassed(): Boolean = bypassed

    fun applyDspSettings(mode: com.amala.app.model.MusicDspMode, strength: Float) {
        val current = processor ?: return
        runCatching {
            current.setDspMode(mode.ordinal)
            current.setEnhancementStrength(strength)
            current.setDspBypass(false)
            com.amala.app.CrashLogger.log("music_dsp_mode=${mode.key} strength=${(strength * 100).toInt()}%")
        }
    }

    fun latencyFrames(): Int = processor?.dspLatencyFrames() ?: 0

    fun playerSampleRate(): Int = processor?.currentSampleRate() ?: 0

    fun applyConvolver(ir: FloatArray, expectedSampleRate: Int): String? {
        val current = processor ?: return "Amla Player is not running — start a song first"
        val rate = current.currentSampleRate()
        if (rate != expectedSampleRate) {
            return "Impulse rate ${expectedSampleRate / 1000} kHz does not match playback " +
                "${rate / 1000} kHz — export the impulse at the player sample rate"
        }
        return if (current.setConvolverImpulse(ir)) {
            com.amala.app.CrashLogger.log("music_dsp_convolver_loaded frames=${ir.size / 2} rate=$rate")
            null
        } else {
            "Impulse too long or unsupported by the convolver"
        }
    }

    fun clearConvolver() {
        processor?.clearConvolver()
        com.amala.app.CrashLogger.log("music_dsp_convolver_cleared")
    }
}
