package com.amala.app.audio

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.EnvironmentalReverb
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import android.os.Build
import com.amala.app.model.EqualizerProfile
import com.amala.app.model.AdvancedEq
import com.amala.app.model.EqChainMath
import com.amala.app.CrashLogger
import com.amala.app.model.ReverbPreset
import kotlin.math.abs
import kotlin.math.pow

/**
 * Wraps Android's audio effects. Session 0 targets the global output mix so the
 * EQ applies to all apps. A priority above 0 is used so Amla takes control of
 * the effect engine when another application currently owns it.
 */
class AudioEngine {

    data class Status(
        val ready: Boolean,
        val hasControl: Boolean,
        val enabled: Boolean,
        val attachedSessions: Int,
        val detail: String,
    )

    companion object {
        private const val GLOBAL_SESSION = 0
        private const val EFFECT_PRIORITY = 10
        private const val DEFAULT_BANDS = 5
        private const val DEFAULT_MIN = -15_000
        private const val DEFAULT_MAX = 15_000
    }

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var reverb: PresetReverb? = null
    private var environmentalReverb: EnvironmentalReverb? = null
    private var dynamics: DynamicsProcessing? = null
    private var dynamicsBands = 0
    private var advancedStageBands = 0
    private var advancedFrequencies = FloatArray(0)
    private var advancedGains = FloatArray(0)
    private var limiterSignature: String? = null
    private var lastReinitMs = 0L
    private var lastApplySignature: String? = null
    private val sessionEqualizers = mutableMapOf<Int, Equalizer>()
    private val failedEffects = mutableSetOf<String>()

    /** Combined-boost safety cap from Settings > Safety, in dB. */
    var maxTotalBoostDb: Float = EqChainMath.DEFAULT_MAX_TOTAL_BOOST_DB

    /** Final clamped/capped curve actually sent to the effects (for UI/messages). */
    var lastFinalEq: EqChainMath.FinalEq? = null
        private set

    val needsReinit: Boolean get() = failedEffects.isNotEmpty()

    private inline fun safe(name: String, block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            CrashLogger.log("Effect $name failed: ${error.javaClass.simpleName}: ${error.message}")
            failedEffects.add(name)
            dropEffect(name)
        }
    }

    private fun dropEffect(name: String) {
        when (name) {
            "equalizer" -> {
                runCatching { equalizer?.release() }
                equalizer = null
            }
            "bassBoost" -> {
                runCatching { bassBoost?.release() }
                bassBoost = null
            }
            "virtualizer" -> {
                runCatching { virtualizer?.release() }
                virtualizer = null
            }
            "loudness" -> {
                runCatching { loudness?.release() }
                loudness = null
            }
            "reverb" -> {
                runCatching { reverb?.release() }
                reverb = null
            }
            "environmentalReverb" -> {
                runCatching { environmentalReverb?.release() }
                environmentalReverb = null
            }
            "dynamics" -> {
                runCatching { dynamics?.release() }
                dynamics = null
                dynamicsBands = 0
                advancedStageBands = 0
                limiterSignature = null
            }
        }
    }

    val ready: Boolean get() = equalizer != null
    val bassBoostSupported: Boolean get() = bassBoost != null
    val virtualizerSupported: Boolean get() = virtualizer != null
    val loudnessSupported: Boolean get() = loudness != null
    val reverbSupported: Boolean get() = reverb != null
    val customReverbSupported: Boolean get() = environmentalReverb != null
    val limiterSupported: Boolean get() = dynamics != null

    val bandCount: Int
        get() = equalizer?.numberOfBands?.toInt()?.coerceAtLeast(1) ?: DEFAULT_BANDS

    val minLevel: Int
        get() = equalizer?.bandLevelRange?.getOrNull(0)?.toInt() ?: DEFAULT_MIN

    val maxLevel: Int
        get() = equalizer?.bandLevelRange?.getOrNull(1)?.toInt() ?: DEFAULT_MAX

    /** Initializes global effects. Each effect is independent so one failure is not fatal. */
    fun initialize(): Boolean {
        release()
        equalizer = runCatching { Equalizer(EFFECT_PRIORITY, GLOBAL_SESSION) }.getOrNull()
        bassBoost = runCatching { BassBoost(EFFECT_PRIORITY, GLOBAL_SESSION) }.getOrNull()
        virtualizer = runCatching { Virtualizer(EFFECT_PRIORITY, GLOBAL_SESSION) }.getOrNull()
        loudness = runCatching { LoudnessEnhancer(GLOBAL_SESSION) }.getOrNull()
        reverb = runCatching { PresetReverb(EFFECT_PRIORITY, GLOBAL_SESSION) }.getOrNull()
        environmentalReverb = runCatching { EnvironmentalReverb(EFFECT_PRIORITY, GLOBAL_SESSION) }.getOrNull()
        dynamics = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { createDynamics(0) }.getOrNull()
        } else {
            null
        }
        dynamicsBands = 0
        return ready
    }

    /** Real band frequencies reported by the device, with a sensible fallback. */
    fun frequencies(): List<Int> = (0 until bandCount).map { index ->
        val milliHz = try {
            equalizer?.getCenterFreq(index.toShort())
        } catch (ex: Exception) {
            null
        }
        // getCenterFreq reports millihertz (60 Hz == 60_000 mHz).
        if (milliHz != null && milliHz > 0) milliHz / 1_000 else fallbackFrequency(index, bandCount)
    }

    fun apply(profile: EqualizerProfile) {
        // A failed effect is released and must never be reused. Recreate the
        // chain once (throttled) so one bad binder call cannot kill EQ forever.
        if (needsReinit && System.currentTimeMillis() - lastReinitMs > 1_000L) {
            lastReinitMs = System.currentTimeMillis()
            initialize()
        }
        val advanced = profile.eqMode == AdvancedEq.ADVANCED && profile.enabled && dynamics != null
        val bandCountForEq = if (advanced && profile.advancedBandCount == 31) 31 else bandCount
        // One place sums all layers, clamps to device/app range and applies the cap.
        val finalEq = EqChainMath.effective(
            profile,
            bandCountForEq,
            advanced,
            minLevel / 100f,
            maxLevel / 100f,
            maxTotalBoostDb,
        )
        val signature = listOf(
            advanced.toString(),
            profile.enabled.toString(),
            finalEq.preampDb.toInt().toString(),
            finalEq.bandsDb.joinToString(",") { it.toInt().toString() },
        ).joinToString("|")
        if (signature == lastApplySignature) return
        lastApplySignature = signature
        com.amala.app.CrashLogger.log(
            "global_eq_apply mode=${profile.eqMode} bands=${bandCount} enabled=${profile.enabled}",
        )
        lastFinalEq = finalEq

        if (advanced) {
            safe("equalizer") {
                equalizer?.setEnabled(false)
                sessionEqualizers.values.forEach { it.setEnabled(false) }
            }
            applyAdvancedEq(finalEq)
        } else {
            val levels = simpleLevels(finalEq)
            safe("equalizer") { equalizer?.let { applyToEffect(it, profile.enabled, levels) } }
            sessionEqualizers.keys.toList().forEach { id ->
                safe("equalizer") { sessionEqualizers[id]?.let { applyToEffect(it, profile.enabled, levels) } }
            }
        }
        applyAuxiliaryEffects(profile)
        applyLimiter(profile, advanced)
    }

    private fun simpleLevels(finalEq: EqChainMath.FinalEq): List<Int> =
        finalEq.bandsDb.indices.map { index ->
            ((finalEq.bandsDb[index] + finalEq.preampDb) * 100f).toInt().coerceIn(minLevel, maxLevel)
        }

    /** Attaches the EQ to a media app's own audio session (effect-control intent). */
    fun attachSession(sessionId: Int, profile: EqualizerProfile) {
        if (sessionId == GLOBAL_SESSION) return
        val effect = sessionEqualizers[sessionId] ?: runCatching {
            Equalizer(EFFECT_PRIORITY, sessionId)
        }.getOrNull() ?: return
        sessionEqualizers[sessionId] = effect
        val finalEq = lastFinalEq
        val levels = if (finalEq != null) {
            simpleLevels(finalEq)
        } else {
            List(bandCount) { (profile.bands.getOrNull(it) ?: 0) + profile.preamp }
        }
        safe("equalizer") { applyToEffect(effect, profile.enabled, levels) }
    }

    fun detachSession(sessionId: Int) {
        sessionEqualizers.remove(sessionId)?.let { runCatching { it.release() } }
    }

    fun detachSessionsExcept(activeIds: Set<Int>) {
        sessionEqualizers.keys.toList().forEach { id ->
            if (id !in activeIds) detachSession(id)
        }
    }

    fun status(): Status {
        val eq = equalizer
        val hasControl = eq?.let { runCatching { it.hasControl() }.getOrDefault(false) } ?: false
        val isEnabled = eq?.let { runCatching { it.enabled }.getOrDefault(false) } ?: false
        val detail = when {
            needsReinit -> "Reinitialize effects — an audio effect failed and was released"
            eq == null -> "Effect engine unavailable on this device"
            !hasControl -> "Another app controls the equalizer — close it and reinitialize"
            !isEnabled -> "Equalizer is bypassed"
            sessionEqualizers.isNotEmpty() -> "Active · ${sessionEqualizers.size} app session(s) attached"
            else -> "Active · global output mix"
        }
        return Status(eq != null, hasControl, isEnabled, sessionEqualizers.size, detail)
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        runCatching { reverb?.release() }
        runCatching { environmentalReverb?.release() }
        runCatching { dynamics?.release() }
        sessionEqualizers.values.forEach { runCatching { it.release() } }
        sessionEqualizers.clear()
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
        reverb = null
        environmentalReverb = null
        dynamics = null
        dynamicsBands = 0
        advancedStageBands = 0
        advancedFrequencies = FloatArray(0)
        advancedGains = FloatArray(0)
        limiterSignature = null
        failedEffects.clear()
        lastFinalEq = null
        lastApplySignature = null
    }

    private fun applyToEffect(effect: Equalizer, enabled: Boolean, levels: List<Int>) {
        effect.setEnabled(enabled)
        if (!enabled) return
        val min = minLevel.toShort()
        val max = maxLevel.toShort()
        for (index in 0 until bandCount) {
            val level = (levels.getOrNull(index) ?: 0).toShort().coerceIn(min, max)
            effect.setBandLevel(index.toShort(), level)
        }
    }

    private fun applyAuxiliaryEffects(profile: EqualizerProfile) {
        val bass = profile.bassBoost.coerceIn(0, 1_000)
        safe("bassBoost") {
            bassBoost?.setEnabled(profile.enabled && bass > 0)
            if (profile.enabled && bass > 0) bassBoost?.setStrength(bass.toShort())
        }
        val surround = profile.virtualizer.coerceIn(0, 1_000)
        safe("virtualizer") {
            virtualizer?.setEnabled(profile.enabled && surround > 0)
            if (profile.enabled && surround > 0) virtualizer?.setStrength(surround.toShort())
        }

        // Loudness compensates for the perceived volume drop caused by EQ processing.
        val boost = profile.loudness.coerceIn(0, 1_000)
        safe("loudness") {
            loudness?.setEnabled(profile.enabled && boost > 0)
            if (profile.enabled && boost > 0) loudness?.setTargetGain(boost * 2)
        }

        val room = ReverbPreset.fromIndex(profile.reverb)
        val active = profile.enabled && room != ReverbPreset.OFF
        safe("reverb") {
            reverb?.setPreset(room.androidPreset)
            reverb?.setEnabled(active && !room.custom)
        }
        if (active && room.custom) {
            val custom = environmentalReverb
            if (custom != null) {
                val strength = profile.reverbIntensity.coerceIn(0, 100) / 100f
                val decay = if (room == ReverbPreset.STUDIO) 400 else 3_500
                val level = (if (room == ReverbPreset.STUDIO) -2_500 else -1_200)
                val roomLevel = (if (room == ReverbPreset.STUDIO) -2_000 else -1_000)
                safe("environmentalReverb") {
                    custom.setRoomLevel((roomLevel * (1f - 0.6f * strength)).toInt().coerceIn(-9_000, 0).toShort())
                    custom.setRoomHFLevel((-1_500 * (1f - 0.5f * strength)).toInt().coerceIn(-9_000, 0).toShort())
                    custom.setDecayTime(decay.coerceIn(100, 20_000))
                    custom.setDecayHFRatio((500 * (1f - 0.3f * strength)).toInt().coerceIn(0, 2_000).toShort())
                    custom.setReflectionsLevel((-2_000 * (1f - 0.5f * strength)).toInt().coerceIn(-9_000, 0).toShort())
                    custom.setReflectionsDelay(if (room == ReverbPreset.STUDIO) 20 else 40)
                    custom.setReverbLevel((level * (1f - 0.6f * strength)).toInt().coerceIn(-9_000, 0).toShort())
                    custom.setReverbDelay(if (room == ReverbPreset.STUDIO) 30 else 60)
                    custom.setDiffusion(900.toShort())
                    custom.setDensity(800.toShort())
                    custom.setEnabled(true)
                }
            }
        } else {
            safe("environmentalReverb") { environmentalReverb?.setEnabled(false) }
        }
    }

    /** Creates DynamicsProcessing with an optional PreEQ stage and a limiter. */
    private fun createDynamics(preEqBands: Int): DynamicsProcessing {
        val config = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            preEqBands > 0, preEqBands,
            false, 0,
            false, 0,
            true,
        ).build()
        return DynamicsProcessing(EFFECT_PRIORITY, GLOBAL_SESSION, config)
    }

    private fun ensureDynamics(preEqBands: Int): DynamicsProcessing? {
        val effect = dynamics ?: return null
        if (dynamicsBands == preEqBands) return effect
        runCatching { effect.release() }
        val created = runCatching { createDynamics(preEqBands) }.getOrNull()
        dynamics = created
        dynamicsBands = if (created != null) preEqBands else 0
        // Engine was recreated: its cached stage/band/limiter state is gone.
        advancedStageBands = 0
        advancedFrequencies = FloatArray(0)
        advancedGains = FloatArray(0)
        limiterSignature = null
        return created
    }

    /**
     * Sends only what actually changed. Re-sending Eq(true, true, count) on every
     * slider tick resets the whole stage and produces audible zipper/crackle.
     */
    private fun applyAdvancedEq(finalEq: EqChainMath.FinalEq) {
        val count = finalEq.bandsDb.size
        val effect = ensureDynamics(count) ?: return
        val frequencies = AdvancedEq.frequencies(count).toFloatArray()
        val gains = FloatArray(count) { i -> finalEq.bandsDb[i] + finalEq.preampDb / count }
        safe("dynamics") {
            if (advancedStageBands != count) {
                effect.setPreEqAllChannelsTo(DynamicsProcessing.Eq(true, true, count))
                advancedFrequencies = frequencies.copyOf()
                advancedGains = FloatArray(count) { Float.NaN }
                advancedStageBands = count
            }
            for (i in 0 until count) {
                val previousGain = advancedGains.getOrNull(i)
                val gainChanged = previousGain == null || previousGain.isNaN() || abs(previousGain - gains[i]) > 0.05f
                val frequencyChanged = advancedFrequencies.getOrNull(i)?.let { abs(it - frequencies[i]) > 0.5f } ?: true
                if (gainChanged || frequencyChanged) {
                    effect.setPreEqBandAllChannelsTo(
                        i,
                        DynamicsProcessing.EqBand(true, frequencies[i], gains[i]),
                    )
                    advancedGains[i] = gains[i]
                    advancedFrequencies[i] = frequencies[i]
                }
            }
        }
    }

    private fun applyLimiter(profile: EqualizerProfile, advancedActive: Boolean) {
        val effect = dynamics ?: return
        val limiterActive = profile.enabled && profile.limiterEnabled && profile.limiterStrength > 0
        val enabled = advancedActive || limiterActive
        val signature = "$enabled|$limiterActive|${profile.limiterStrength}"
        if (signature == limiterSignature) return
        limiterSignature = signature
        safe("dynamics") {
            effect.setEnabled(enabled)
            if (limiterActive) {
                val amount = profile.limiterStrength.coerceIn(0, 1_000) / 1_000f
                val threshold = -3f - 9f * amount
                val ratio = 6f + 14f * amount
                val limiter = DynamicsProcessing.Limiter(
                    true, true, 0, 1f, 100f, ratio, threshold, 0f,
                )
                effect.setLimiterAllChannelsTo(limiter)
            }
        }
    }

    private fun fallbackFrequency(index: Int, count: Int): Int {
        if (count <= 1) return 1_000
        val ratio = 20.0.pow(index / (count - 1).toDouble())
        return (20 * ratio).toInt()
    }
}
