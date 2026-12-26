package com.amala.app.audio

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.amala.app.data.AmlaPreferences
import com.amala.app.data.SharedPreferencesStore
import com.amala.app.ui.AmlaTileService
import com.amala.app.ui.AmlaWidget
import com.amala.app.model.EqualizerProfile
import com.amala.app.model.Preset
import com.amala.app.model.ProfileMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import com.amala.app.model.EqChainMath
import com.amala.app.model.CombinedEq
import com.amala.app.model.AdvancedEq
import com.amala.app.model.AudioBrands
import com.amala.app.CrashLogger

/**
 * Single owner of the audio effects so the UI, notification, widget, tile and
 * broadcast receiver all use the same engine and stay in sync.
 */
object AudioController {

    private lateinit var preferences: AmlaPreferences
    private lateinit var appContext: Context
    private val engine = AudioEngine()
    private val handler = Handler(Looper.getMainLooper())
    private var playbackRegistered = false
    private val audioManager: AudioManager?
        get() = if (::appContext.isInitialized) {
            runCatching { appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager }.getOrNull()
        } else {
            null
        }
    private val _activePlaybackSessions = MutableStateFlow(0)
    val activePlaybackSessions: StateFlow<Int> = _activePlaybackSessions.asStateFlow()

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<android.media.AudioPlaybackConfiguration>?) {
            _activePlaybackSessions.value = configs?.size ?: 0
        }
    }

    /** Incremented whenever audio state changes so observers can refresh. */
    private val _stateVersion = MutableStateFlow(0)
    val stateVersion: StateFlow<Int> = _stateVersion.asStateFlow()

    /** Increments only when the user/config changes, not on periodic refresh. */
    private val _configVersion = MutableStateFlow(0)
    val configVersion: StateFlow<Int> = _configVersion.asStateFlow()

    private val _appliedConfigVersion = MutableStateFlow(0)
    val appliedConfigVersion: StateFlow<Int> = _appliedConfigVersion.asStateFlow()

    private val effectScope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    private val debouncer = CoalescingDebouncer(250L)
    @Volatile
    private var pendingApply = false

    val needsReinit: Boolean get() = engine.needsReinit
    val finalEq: EqChainMath.FinalEq? get() = engine.lastFinalEq

    var maxTotalBoostDb: Float
        get() = engine.maxTotalBoostDb
        set(value) {
            engine.maxTotalBoostDb = value.coerceIn(0f, 24f)
            if (::appContext.isInitialized && !playerActive) {
                applyCurrent()
            }
        }

    @Volatile
    private var profileState: EqualizerProfile = EqualizerProfile(Preset.FLAT, List(DEFAULT_BANDS) { 0 })

    @Volatile
    private var enabledState: Boolean = true

    @Volatile
    private var playerActive: Boolean = false

    val profile: EqualizerProfile get() = profileState
    val enabled: Boolean get() = enabledState
    val ready: Boolean get() = engine.ready
    val bandCount: Int get() = engine.bandCount
    val minLevel: Int get() = engine.minLevel
    val maxLevel: Int get() = engine.maxLevel
    val bassBoostSupported: Boolean get() = engine.bassBoostSupported
    val virtualizerSupported: Boolean get() = engine.virtualizerSupported
    val loudnessSupported: Boolean get() = engine.loudnessSupported
    val reverbSupported: Boolean get() = engine.reverbSupported
    val customReverbSupported: Boolean get() = engine.customReverbSupported
    val limiterSupported: Boolean get() = engine.limiterSupported

    fun initialize(context: Context) {
        appContext = context.applicationContext
        preferences = AmlaPreferences(SharedPreferencesStore(appContext))
        enabledState = preferences.effectsEnabled
        engine.maxTotalBoostDb = preferences.maxTotalBoostDb
        engine.initialize()
        val stored = preferences.lastDeviceId?.let { preferences.loadProfile(it) }
        profileState = fit(
            stored ?: EqualizerProfile(
                preset = Preset.FLAT,
                bands = ProfileMath.levels(Preset.FLAT, bandCount, minLevel, maxLevel),
            ),
        )
        applyCurrent()
        registerPlaybackCallback()
        _activePlaybackSessions.value =
            runCatching { audioManager?.activePlaybackConfigurations?.size ?: 0 }.getOrDefault(0)
        notifyChanged()
    }

    private fun registerPlaybackCallback() {
        val manager = audioManager ?: return
        if (playbackRegistered) return
        runCatching {
            manager.registerAudioPlaybackCallback(playbackCallback, handler)
            playbackRegistered = true
        }
    }

    fun frequencies(): List<Int> = engine.frequencies()

    fun status(): AudioEngine.Status = engine.status()

    /** Applies a profile and optionally persists it for the given device. */
    fun setProfile(profile: EqualizerProfile, deviceId: String? = null) {
        _configVersion.value++
        profileState = fit(profile)
        if (deviceId != null) preferences.saveProfile(deviceId, profileState)
        applyCurrent()
        notifyChanged()
    }

    /**
     * UI-facing profile updates (sliders) are coalesced: only the last value
     * within [delayMs] is sent to the audio effects, on a background thread.
     * Never creates/releases effects on the caller's (UI) thread.
     */
    fun setProfileDebounced(
        profile: EqualizerProfile,
        deviceId: String? = null,
    ) {
        _configVersion.value++
        profileState = fit(profile)
        pendingApply = true
        debouncer.schedule(effectScope) {
            if (!playerActive) {
                applyCurrent()
                if (deviceId != null) preferences.saveProfile(deviceId, profileState)
                withContext(kotlinx.coroutines.Dispatchers.Main) { notifyChanged() }
            }
            pendingApply = false
        }
    }

    /** Explicit recovery from a failed effect; safe to call from the UI. */
    fun reinitializeEffects() {
        if (playerActive) return
        debouncer.cancel()
        pendingApply = false
        engine.initialize()
        applyCurrent()
        notifyChanged()
    }

    /** Applies a loaded profile without overwriting what is saved for the device. */
    fun applyLoaded(profile: EqualizerProfile) {
        _configVersion.value++
        profileState = fit(profile)
        applyCurrent()
        notifyChanged()
    }

    fun setEnabled(enabled: Boolean) {
        _configVersion.value++
        enabledState = enabled
        if (::preferences.isInitialized) preferences.effectsEnabled = enabled
        applyCurrent()
        notifyChanged()
    }

    fun toggleEnabled() = setEnabled(!enabledState)

    /** Cycles through the built-in presets; used by notification/widget controls. */
    fun cyclePreset(direction: Int) {
        val current = profileState.preset
        val all = Preset.entries
        val next = all[(current.ordinal + direction + all.size) % all.size]
        val bands = ProfileMath.levels(next, bandCount, minLevel, maxLevel)
        setProfile(
            profileState.copy(preset = next, bands = bands, custom = false),
            preferences.lastDeviceId,
        )
    }

    /** Used by the notification bass up/down actions. */
    fun adjustBass(delta: Int) {
        setProfile(
            profileState.copy(
                bassBoost = (profileState.bassBoost + delta).coerceIn(0, 1_000),
                custom = true,
            ),
            preferences.lastDeviceId,
        )
    }

    /**
     * Called by Amla Player while it is playing. Global effects are disabled
     * only for that window, then restored exactly as they were. Profiles,
     * presets and the saved enabled state are never modified.
     */
    fun setPlayerActive(active: Boolean) {
        if (playerActive == active) return
        playerActive = active
        PlayerAudioGate.active = active
        com.amala.app.CrashLogger.log("player_gate=${if (active) "on" else "off"}")
        if (!::appContext.isInitialized) return
        if (active) {
            runCatching { engine.apply(profileState.copy(enabled = false)) }
        } else {
            applyCurrent()
        }
    }

    fun isPlayerActive(): Boolean = playerActive

    fun hasPendingProfileApply(): Boolean = pendingApply

    fun onSessionOpened(sessionId: Int) {
        if (playerActive) return
        engine.attachSession(sessionId, profileState.copy(enabled = enabledState))
    }

    fun onSessionClosed(sessionId: Int) {
        engine.detachSession(sessionId)
    }

    fun reinitialize() {
        if (playerActive) return
        engine.initialize()
        applyCurrent()
        notifyChanged()
    }

    /** Reapplies the current profile without changing what is saved. */
    fun refresh() {
        applyCurrent()
    }

    /** Brand shown in the notification and used by the EQ curve. */
    fun notificationBrand(): String? = if (::preferences.isInitialized) preferences.selectedBrand else null

    /** Cycles through every brand already supported by Amla and applies its real EQ. */
    fun cycleBrandFromNotification(): String {
        val all = AudioBrands.all
        val current = preferences.selectedBrand
        val next = if (current == null) all.first()
        else all[(all.indexOf(current) + 1) % all.size]
        preferences.selectedBrand = next
        preferences.activeEqLabel = CombinedEq.Selection(
            brand = next,
            speaker = preferences.selectedSpeaker,
        ).label
        val updated = CombinedEq.build(
            profileState,
            CombinedEq.Selection(brand = next, speaker = preferences.selectedSpeaker),
            preferences.maxTotalBoostDb,
        )
        setProfile(updated)
        com.amala.app.player.AmlaEngineBridge.apply(updated, preferences.maxTotalBoostDb)
        CrashLogger.log("notification_brand=$next")
        return next
    }

    /** Switches Simple/Advanced EQ from the notification and applies it. */
    fun cycleEqModeFromNotification(): String {
        val next = if (profileState.eqMode == AdvancedEq.ADVANCED) AdvancedEq.SIMPLE else AdvancedEq.ADVANCED
        val updated = profileState.copy(eqMode = next)
        setProfile(updated)
        com.amala.app.player.AmlaEngineBridge.apply(updated, preferences.maxTotalBoostDb)
        CrashLogger.log("notification_mode=$next")
        return next
    }

    /** Turns all audio processing on/off from the notification. */
    fun setAmlaPowerFromNotification(on: Boolean) {
        enabledState = on
        if (::preferences.isInitialized) preferences.effectsEnabled = on
        if (on) {
            reinitializeEffects()
        } else {
            release()
        }
        _stateVersion.value++
        if (::appContext.isInitialized) {
            runCatching { AmlaWidget.update(appContext) }
            AmlaTileService.requestUpdate(appContext)
        }
        CrashLogger.log("notification_power=${if (on) "on" else "off"}")
    }

    fun release() {
        if (playbackRegistered) {
            runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
            playbackRegistered = false
        }
        engine.release()
    }

    private fun fit(profile: EqualizerProfile): EqualizerProfile =
        ProfileMath.fit(profile, bandCount, minLevel, maxLevel)

    private fun applyCurrent() {
        if (playerActive) return
        val withLayers = profileState.copy(
            bands = ProfileMath.effectiveBands(profileState, bandCount, minLevel, maxLevel),
            preamp = ProfileMath.effectivePreamp(profileState),
        )
        val effective = ProfileMath.withAiOffsets(withLayers, bandCount, minLevel, maxLevel)
        engine.apply(effective.copy(enabled = enabledState))
        _appliedConfigVersion.value = _configVersion.value
    }

    private fun notifyChanged() {
        _stateVersion.value++
        if (!::appContext.isInitialized) return
        runCatching { AmlaWidget.update(appContext) }
        runCatching { AmlaTileService.requestUpdate(appContext) }
        runCatching { AmlaAudioService.refreshNotification(appContext) }
    }

    private const val DEFAULT_BANDS = 5
}
