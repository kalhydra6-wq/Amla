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

    fun attach(processor: AmlaEngineProcessor) {
        this.processor = processor
        apply(AudioController.profile, AudioController.maxTotalBoostDb)
    }

    fun detach(processor: AmlaEngineProcessor) {
        if (this.processor === processor) {
            this.processor = null
            enabled = false
            gainReductionDb = 0f
        }
    }

    fun apply(profile: EqualizerProfile, maxTotalBoostDb: Float) {
        val current = processor ?: return
        runCatching {
            AmlaEngineAdapter.apply(current, profile, maxTotalBoostDb)
            enabled = profile.enabled
            gainReductionDb = current.gainReductionDb()
        }
    }

    fun isActive(): Boolean = processor != null && enabled

    fun isAttached(): Boolean = processor != null

    fun gainReductionDb(): Float = if (enabled) gainReductionDb else 0f
}
