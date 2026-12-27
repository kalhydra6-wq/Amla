package com.amala.app.viewmodel

import android.app.Application
import com.amala.app.CrashLogger
import android.Manifest
import android.net.Uri
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.os.Build
import com.amala.app.audio.AmlaAudioService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.amala.app.audio.AudioController
import com.amala.app.audio.AudioDeviceDetector
import com.amala.app.audio.AudioEngine
import com.amala.app.audio.SoftStartController
import com.amala.app.audio.SpectrumAnalyzer
import com.amala.app.audio.AudioActivityLogic
import com.amala.app.audio.LiveInputProbe
import com.amala.app.audio.NoiseGenerator
import com.amala.app.audio.SoundEventLogger
import com.amala.app.player.AmlaEngineBridge
import com.amala.app.audio.NowPlayingRepository
import com.amala.app.data.AmlaPreferences
import com.amala.app.data.AutoEqRepository
import com.amala.app.data.SharedPreferencesStore
import com.amala.app.data.SoundEvent
import com.amala.app.data.SoundEventRepository
import com.amala.app.data.GearItem
import com.amala.app.data.GearRepository
import com.amala.app.model.AudioDevice
import com.amala.app.model.DeviceCategory
import com.amala.app.model.BackgroundMode
import com.amala.app.model.AudioBrands
import com.amala.app.model.AutoEqMath
import com.amala.app.model.AdvancedEq
import com.amala.app.model.AudioDevices
import com.amala.app.model.EqualizerProfile
import com.amala.app.model.EqChainMath
import com.amala.app.model.BrandEq
import com.amala.app.model.CombinedEq
import com.amala.app.model.SpeakerEq
import com.amala.app.model.PaCeq
import com.amala.app.model.GearType
import com.amala.app.model.GearEqType
import com.amala.app.model.Preset
import com.amala.app.model.ProfileMath
import com.amala.app.model.SoundMood
import com.amala.app.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay

class MainViewModel(application: Application) : AndroidViewModel(application) {

    data class UiState(
        val devices: List<AudioDevice> = emptyList(),
        val activeDevice: AudioDevice? = null,
        val selectedDevice: AudioDevice? = null,
        val profile: EqualizerProfile = EqualizerProfile(Preset.FLAT, List(DEFAULT_BANDS) { 0 }),
        val bandCount: Int = DEFAULT_BANDS,
        val minLevel: Int = DEFAULT_MIN,
        val maxLevel: Int = DEFAULT_MAX,
        val frequencies: List<Int> = listOf(60, 230, 910, 3_600, 14_000),
        val autoApply: Boolean = true,
        val learnHabits: Boolean = false,
        val gearItems: List<GearItem> = emptyList(),
        val gearPrompt: AudioDevice? = null,
        val learnRetentionDays: Int = 90,
        val backgroundMode: BackgroundMode = BackgroundMode.ALWAYS,
        val smartIdleMinutes: Int = 2,
        val softStartEnabled: Boolean = true,
        val softStartSeconds: Int = 2,
        val effectsEnabled: Boolean = true,
        val engineStatus: AudioEngine.Status? = null,
        val bassBoostSupported: Boolean = false,
        val virtualizerSupported: Boolean = false,
        val loudnessSupported: Boolean = false,
        val reverbSupported: Boolean = false,
        val customReverbSupported: Boolean = false,
        val activePlaybackSessions: Int = 0,
        val effectiveBands: List<Int> = emptyList(),
        val effectivePreamp: Int = 0,
        val deviceBrand: String? = null,
        val aiEnabled: Boolean = false,
        val calibrationResult: String = "Not run yet",
        val autoEqEnabled: Boolean = false,
        val autoEqTarget: String = "BALANCED",
        val autoEqStrength: Float = 0.4f,
        val autoEqLocked: Boolean = false,
        val aiReason: String = "Idle",
        val limiterSupported: Boolean = false,
        val isRealme: Boolean = false,
        val keepAlive: Boolean = true,
        val autoGainProtection: Boolean = true,
        val abCompareActive: Boolean = false,
        val totalBoostDb: Float = 0f,
        val maxTotalBoostDb: Float = com.amala.app.model.EqChainMath.DEFAULT_MAX_TOTAL_BOOST_DB,
        val boostCapped: Boolean = false,
        val needsReinit: Boolean = false,
        val themeMode: ThemeMode = ThemeMode.FOLLOW_SYSTEM,
        val accentColor: Int = 0xFF007C70.toInt(),
        val signalChainEnabled: Boolean = true,
        val crashReport: String? = null,
        val selectedBrand: String? = null,
        val selectedSpeaker: String? = null,
        val selectedAutoEq: AutoEqRepository.Detail? = null,
        val eqLabel: String = "",
        val eqCategory: String = "all",
        val selectedAutoEqPath: String? = null,
        val storedProfiles: List<Pair<String, EqualizerProfile>> = emptyList(),
        val customPresets: List<com.amala.app.data.CustomPreset> = emptyList(),
        val deviceProfiles: List<com.amala.app.data.DeviceProfileEntry> = emptyList(),
        val hearingResults: List<com.amala.app.model.HearingTest.Result> = emptyList(),
        val activeProfileName: String = "",
        val dspMode: com.amala.app.model.MusicDspMode = com.amala.app.model.MusicDspMode.NATURAL,
        val dspStrength: Float = 1f,
        val dspLatencyFrames: Int = 0,
        val message: String? = null,
    )

    private val preferences = AmlaPreferences(SharedPreferencesStore(application))
    private val customPresetStore = com.amala.app.data.CustomPresetStore(application)
    private val deviceProfileStore = com.amala.app.data.DeviceProfileStore(application)
    private val hearingTestStore = com.amala.app.data.HearingTestStore(application)
    private var detector: AudioDeviceDetector? = null
    private var manuallySelected = false
    private var lastAppliedDeviceId: String? = null
    private var lastDeviceIdForFade: String? = null
    private var firstDeviceEvent = true
    private var profileBeforeCompare: EqualizerProfile? = null
    private var gearTypeBeforeCurve: String? = null
    private var lastCapped = false
    private var appVisible = false
    private var lastCommitLogMs = 0L
    private var soundEventJob: Job? = null

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    val soundEvents: StateFlow<List<SoundEvent>> = SoundEventRepository.recent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        val crash = CrashLogger.read(getApplication())
        if (crash != null && listOf("SignalChain", "NowPlaying", "UsbDevice", "MediaSession").any { it in crash }) {
            preferences.signalChainEnabled = false
        }
        _ui.value = UiState(
            signalChainEnabled = preferences.signalChainEnabled,
            crashReport = crash,
            autoApply = preferences.autoApply,
            learnHabits = preferences.learnHabits,
            learnRetentionDays = preferences.learnRetentionDays,
            backgroundMode = preferences.backgroundMode,
            smartIdleMinutes = preferences.smartIdleMinutes,
            softStartEnabled = preferences.softStartEnabled,
            softStartSeconds = preferences.softStartSeconds,
            effectsEnabled = AudioController.enabled,
            selectedBrand = preferences.selectedBrand,
            selectedSpeaker = preferences.selectedSpeaker,
            eqLabel = preferences.activeEqLabel,
            engineStatus = AudioController.status(),
            bassBoostSupported = AudioController.bassBoostSupported,
            virtualizerSupported = AudioController.virtualizerSupported,
            loudnessSupported = AudioController.loudnessSupported,
            reverbSupported = AudioController.reverbSupported,
            customReverbSupported = AudioController.customReverbSupported,
            limiterSupported = AudioController.limiterSupported,
            isRealme = Build.MANUFACTURER.equals("realme", ignoreCase = true),
            keepAlive = preferences.keepAlive,
            autoGainProtection = preferences.autoGainProtection,
            themeMode = preferences.themeMode,
            accentColor = preferences.accentColor,
            maxTotalBoostDb = preferences.maxTotalBoostDb,
            needsReinit = AudioController.needsReinit,
            totalBoostDb = finalEqFor(AudioController.profile, preferences.maxTotalBoostDb).totalBoostDb,
            effectiveBands = finalEqFor(AudioController.profile, preferences.maxTotalBoostDb)
                .bandsDb.map { (it * 100f).toInt() },
            effectivePreamp = (finalEqFor(AudioController.profile, preferences.maxTotalBoostDb).preampDb * 100f).toInt(),
            deviceBrand = preferences.deviceBrand(preferences.lastDeviceId ?: ""),
            calibrationResult = preferences.calibrationResult,
            autoEqTarget = preferences.autoEqTarget,
            autoEqStrength = preferences.autoEqStrength,
            bandCount = AudioController.bandCount,
            minLevel = AudioController.minLevel,
            maxLevel = AudioController.maxLevel,
            frequencies = AudioController.frequencies(),
            profile = AudioController.profile,
            storedProfiles = preferences.storedProfiles(),
            customPresets = customPresetStore.all(),
            deviceProfiles = deviceProfileStore.all(),
            hearingResults = hearingTestStore.all(),
            activeProfileName = AudioController.profile.preset.label,
            dspMode = preferences.dspMode,
            dspStrength = preferences.dspStrength,
            dspLatencyFrames = AmlaEngineBridge.latencyFrames(),
        )
        AmlaEngineBridge.applyDspSettings(preferences.dspMode, preferences.dspStrength)

        viewModelScope.launch {
            AudioController.activePlaybackSessions.collect { count ->
                _ui.update { it.copy(activePlaybackSessions = count) }
            }
        }

        viewModelScope.launch {
            AudioController.stateVersion.collect {
                _ui.update { state ->
                    state.copy(
                        profile = AudioController.profile,
                        effectsEnabled = AudioController.enabled,
                        engineStatus = AudioController.status(),
                        totalBoostDb = ProfileMath.totalBoostDb(AudioController.profile),
                        storedProfiles = preferences.storedProfiles(),
                        effectiveBands = effectiveFields(AudioController.profile).first,
                        effectivePreamp = effectiveFields(AudioController.profile).second,
                        deviceBrand = currentBrand(),
                    )
                }
            }
        }

        viewModelScope.launch {
            GearRepository.all().collect { list -> _ui.update { it.copy(gearItems = list) } }
        }

        if (preferences.learnHabits) {
            viewModelScope.launch {
                SoundEventRepository.deleteOlderThan(
                    System.currentTimeMillis() - preferences.learnRetentionDays * 86_400_000L,
                )
            }
        }

        detector = AudioDeviceDetector(application) { devices -> onDevicesChanged(devices) }
        detector?.start()
    }

    private fun onDevicesChanged(devices: List<AudioDevice>) {
        val active = AudioDevices.activeDevice(devices)
        val currentDeviceId = active?.id
        active?.let {
            SpectrumAnalyzer.setDeviceInfo(it.category.displayName, it.id)
            if (_ui.value.aiEnabled) SpectrumAnalyzer.recreate()
        }
        if (!firstDeviceEvent && active != null) {
            val known = _ui.value.gearItems.any { it.deviceId == active.id }
            if (!known && active.category != DeviceCategory.SPEAKER && active.id !in preferences.gearAskedDevices) {
                preferences.markGearAsked(active.id)
                _ui.update { it.copy(gearPrompt = active) }
            }
        }
        if (!firstDeviceEvent && currentDeviceId != null && currentDeviceId != lastDeviceIdForFade) {
            SoftStartController.onOutputDeviceChanged(
                getApplication(),
                preferences.softStartEnabled,
                preferences.softStartSeconds,
            )
        }
        firstDeviceEvent = false
        lastDeviceIdForFade = currentDeviceId
        val selected = if (manuallySelected && _ui.value.selectedDevice != null) {
            _ui.value.selectedDevice
        } else {
            active
        }
        val target = selected ?: active
        val profile = target?.let { device ->
            val stored = preferences.loadProfile(device.id)
                ?: ProfileMath.defaultFor(device.category, AudioController.bandCount, AudioController.minLevel, AudioController.maxLevel)
            ProfileMath.fit(stored, AudioController.bandCount, AudioController.minLevel, AudioController.maxLevel)
        } ?: _ui.value.profile

        if (target?.id != lastAppliedDeviceId) {
            lastAppliedDeviceId = target?.id
            preferences.lastDeviceId = active?.id
            val previousId = lastDeviceIdForFade
            if (previousId != null && previousId != target?.id &&
                active?.category == DeviceCategory.SPEAKER
            ) {
                // Disconnect: restore the phone speaker's own saved/default profile.
                com.amala.app.CrashLogger.log("device_disconnect_restore: $previousId -> speaker")
            }
            val category = target?.let { AudioDevices.categorySettingFor(it) }
            val categoryAllows = category?.let { preferences.categoryAutoApply(it) } != false
            val categoryPreset = category?.let { preferences.categoryPreset(it) }
            val effective = if (categoryPreset != null && target != null) {
                val preset = Preset.fromKey(categoryPreset)
                val levels = ProfileMath.levels(
                    preset,
                    AudioController.bandCount,
                    AudioController.minLevel,
                    AudioController.maxLevel,
                )
                profile.copy(preset = preset, bands = levels, custom = false)
            } else {
                profile
            }
            if (_ui.value.autoApply && categoryAllows && target != null) {
                AudioController.applyLoaded(effective)
                deviceProfileStore.markUsed(target.id)
            }
            if (target != null && !preferences.gearTypeManuallySet) {
                val suggested = GearEqType.suggest(target.category)
                if (_ui.value.profile.gearType != suggested.name) {
                    commit(_ui.value.profile.copy(gearType = suggested.name))
                }
            }
            val gear = _ui.value.gearItems.firstOrNull { it.deviceId == target?.id }
            if (gear != null && target != null) {
                val gearProfile = preferences.loadProfile(target.id)
                    ?: ProfileMath.levels(
                        com.amala.app.model.Preset.fromKey(gear.linkedPreset),
                        AudioController.bandCount,
                        AudioController.minLevel,
                        AudioController.maxLevel,
                    ).let { bands ->
                        com.amala.app.model.EqualizerProfile(
                            preset = com.amala.app.model.Preset.fromKey(gear.linkedPreset),
                            bands = bands,
                        )
                    }
                preferences.saveProfile(target.id, gearProfile)
                AudioController.applyLoaded(gearProfile)
                setMessage("Gear: ${gear.name}")
            }
        }

        _ui.update {
            it.copy(
                devices = devices,
                activeDevice = active,
                selectedDevice = selected,
                profile = profile,
                bandCount = AudioController.bandCount,
                minLevel = AudioController.minLevel,
                maxLevel = AudioController.maxLevel,
                frequencies = AudioController.frequencies(),
                engineStatus = AudioController.status(),
                bassBoostSupported = AudioController.bassBoostSupported,
                virtualizerSupported = AudioController.virtualizerSupported,
                loudnessSupported = AudioController.loudnessSupported,
                reverbSupported = AudioController.reverbSupported,
                customReverbSupported = AudioController.customReverbSupported,
                limiterSupported = AudioController.limiterSupported,
                totalBoostDb = ProfileMath.totalBoostDb(profile),
                effectiveBands = effectiveFields(profile).first,
                effectivePreamp = effectiveFields(profile).second,
                deviceBrand = preferences.deviceBrand(target?.id ?: ""),
                activeProfileName = target?.let { deviceProfileStore.get(it.id)?.profileName }
                    ?: profile.preset.label,
                deviceProfiles = deviceProfileStore.all(),
            )
        }
    }

    fun selectDevice(device: AudioDevice) {
        manuallySelected = true
        lastAppliedDeviceId = null
        val stored = preferences.loadProfile(device.id)
            ?: ProfileMath.defaultFor(device.category, AudioController.bandCount, AudioController.minLevel, AudioController.maxLevel)
        _ui.update { it.copy(selectedDevice = device) }
        commit(stored)
        setMessage("Viewing ${device.displayName}")
    }

    fun selectActiveDevice() {
        manuallySelected = false
        lastAppliedDeviceId = null
        detector?.refresh()
    }

    fun setBand(index: Int, level: Int) {
        val state = _ui.value
        if (index !in 0 until state.bandCount) return
        val bands = state.profile.bands.toMutableList()
        while (bands.size < state.bandCount) bands.add(0)
        val base = ProfileMath.baseBandForEffective(
            state.profile,
            index,
            level.coerceIn(state.minLevel, state.maxLevel),
            state.bandCount,
            state.minLevel,
            state.maxLevel,
        )
        bands[index] = base
        commit(state.profile.copy(bands = bands, preset = Preset.CUSTOM, custom = true, moodKey = ""))
    }

    fun applyMood(mood: SoundMood, label: String) {
        val state = _ui.value
        if (state.selectedDevice == null && state.activeDevice != null) {
            _ui.update { it.copy(selectedDevice = state.activeDevice) }
        }
        val bands = ProfileMath.levels(
            mood.preset,
            state.bandCount,
            state.minLevel,
            state.maxLevel,
        )
        commit(
            state.profile.copy(
                preset = mood.preset,
                bands = bands,
                bassBoost = mood.bassBoost.coerceIn(0, 1_000),
                virtualizer = mood.virtualizer.coerceIn(0, 1_000),
                loudness = mood.loudness.coerceIn(0, 1_000),
                reverb = mood.reverb.coerceIn(0, 6),
                custom = false,
                moodKey = mood.key,
            ),
        )
        setMessage("$label applied")
    }

    fun setPreset(preset: Preset) {
        val state = _ui.value
        val levels = ProfileMath.levels(preset, state.bandCount, state.minLevel, state.maxLevel)
        _ui.update { it.copy(activeProfileName = preset.label) }
        commit(
            state.profile.copy(
                bands = levels,
                preset = preset,
                custom = false,
                moodKey = "",
                preamp = preset.preampDb * 100,
                bassBoost = preset.bass,
                virtualizer = preset.virtualizer,
                loudness = preset.loudness,
                reverb = preset.reverb,
            ),
            preservePreamp = true,
        )
        setMessage("${preset.label} preset applied")
    }

    fun setEqMode(mode: String) {
        val safe = if (mode == AdvancedEq.ADVANCED) AdvancedEq.ADVANCED else AdvancedEq.SIMPLE
        val state = _ui.value
        val gains = if (safe == AdvancedEq.ADVANCED && state.profile.advancedGains.size != state.profile.advancedBandCount) {
            List(state.profile.advancedBandCount) { 0 }
        } else {
            state.profile.advancedGains
        }
        commit(state.profile.copy(eqMode = safe, advancedGains = gains))
    }

    /** Loads the offline PA-CEQ 3.0 curve through the normal safety path. */
    fun applyPaCeq() {
        val state = _ui.value
        val count = state.profile.advancedBandCount
        commit(PaCeq.applyGraphic(state.profile, count))
        setMessage("PA-CEQ 3.0 loaded (offline preset)")
    }

    /** Selects an offline AutoEQ curve and merges it with brand/speaker curves. */
    fun applyAutoEq(detail: AutoEqRepository.Detail) {
        _ui.update { it.copy(selectedAutoEq = detail) }
        applyCombinedCurve()
        setMessage("AutoEQ profile applied offline")
    }

    fun markAutoEqSelected(path: String) {
        _ui.update { it.copy(selectedAutoEqPath = path) }
    }

    fun selectAutoEq(path: String) {
        val detail = AutoEqRepository.detail(getApplication(), path) ?: return
        _ui.update { it.copy(selectedAutoEqPath = path) }
        applyAutoEq(detail)
    }

    fun clearAutoEq() {
        _ui.update { it.copy(selectedAutoEq = null, selectedAutoEqPath = null) }
        applyCombinedCurve()
    }

    /** Loads the offline PA-CEQ 3 parametric curve into the native Player engine only. */
    fun applyPaCeqParametric() {
        commit(PaCeq.applyParametric(_ui.value.profile))
        setMessage("PA-CEQ 3 Parametric loaded (Player engine)")
    }

    fun setAdvancedBandCount(count: Int) {
        val safe = if (count == 31) 31 else 10
        commit(
            _ui.value.profile.copy(
                advancedBandCount = safe,
                advancedGains = List(safe) { 0 },
            ),
        )
    }

    fun setAdvancedGain(index: Int, value: Int) {
        val state = _ui.value
        val current = state.profile.advancedGains.toMutableList()
        while (current.size < state.profile.advancedBandCount) current.add(0)
        if (index !in current.indices) return
        current[index] = value.coerceIn(-1_500, 1_500)
        commit(state.profile.copy(advancedGains = current))
    }

    fun setMacro(kind: String, value: Int) {
        val safe = value.coerceIn(0, 100)
        val updated = when (kind) {
            "vocal" -> _ui.value.profile.copy(macroVocal = safe)
            "treble" -> _ui.value.profile.copy(macroTreble = safe)
            "warmth" -> _ui.value.profile.copy(macroWarmth = safe)
            "punch" -> _ui.value.profile.copy(macroPunch = safe)
            else -> return
        }
        commit(updated)
    }

    fun resetMacros() {
        commit(
            _ui.value.profile.copy(
                macroVocal = 0,
                macroTreble = 0,
                macroWarmth = 0,
                macroPunch = 0,
            ),
        )
    }

    fun setBassBoost(value: Int) {
        commit(_ui.value.profile.copy(bassBoost = value.coerceIn(0, 1_000), custom = true))
    }

    fun setVirtualizer(value: Int) {
        commit(_ui.value.profile.copy(virtualizer = value.coerceIn(0, 1_000), custom = true))
    }

    fun setLoudness(value: Int) {
        commit(_ui.value.profile.copy(loudness = value.coerceIn(0, 1_000), custom = true))
    }

    fun setPreamp(value: Int) {
        commit(
            _ui.value.profile.copy(
                preamp = ProfileMath.basePreampForEffective(_ui.value.profile, value.coerceIn(ProfileMath.MIN_PREAMP, ProfileMath.MAX_PREAMP)),
                custom = true,
            ),
        )
    }

    fun setLimiterEnabled(enabled: Boolean) {
        commit(_ui.value.profile.copy(limiterEnabled = enabled, custom = true))
    }

    fun setLimiterStrength(value: Int) {
        commit(_ui.value.profile.copy(limiterStrength = value.coerceIn(0, 1_000), custom = true))
    }

    fun setReverb(index: Int) {
        commit(
            _ui.value.profile.copy(
                reverb = index.coerceIn(0, com.amala.app.model.ReverbPreset.entries.size - 1),
                custom = true,
            ),
        )
    }

    fun setReverbIntensity(value: Int) {
        commit(_ui.value.profile.copy(reverbIntensity = value.coerceIn(0, 100), custom = true))
    }

    fun setEffectsEnabled(enabled: Boolean) {
        AudioController.setEnabled(enabled)
        _ui.update { it.copy(effectsEnabled = enabled, engineStatus = AudioController.status()) }
        setMessage(if (enabled) "Equalizer enabled" else "Equalizer bypassed")
    }

    fun setSoftStartEnabled(enabled: Boolean) {
        preferences.softStartEnabled = enabled
        _ui.update { it.copy(softStartEnabled = enabled) }
        if (!enabled) SoftStartController.cancel()
    }

    fun setSoftStartSeconds(seconds: Int) {
        preferences.softStartSeconds = seconds
        _ui.update { it.copy(softStartSeconds = seconds) }
    }

    fun confirmGearPrompt(type: GearType) {
        val device = _ui.value.gearPrompt ?: return
        viewModelScope.launch {
            val preset = ProfileMath.defaultPreset(device.category)
            val item = GearItem(
                name = device.displayName,
                typeKey = type.key,
                deviceId = device.id,
                deviceTypeName = device.typeLabel,
                linkedPreset = preset.name,
            )
            GearRepository.save(item)
            preferences.markGearAsked(device.id)
            _ui.update { it.copy(gearPrompt = null) }
            setMessage("Gear: ${item.name}")
        }
    }

    fun dismissGearPrompt() {
        _ui.update { it.copy(gearPrompt = null) }
    }

    fun saveGear(item: GearItem, photoUri: Uri? = null) {
        viewModelScope.launch {
            val id = GearRepository.save(item)
            if (photoUri != null) {
                val path = GearRepository.savePhoto(photoUri, id)
                if (path != null) GearRepository.save(item.copy(id = id, photoPath = path))
            }
            setMessage("Gear saved")
        }
    }

    fun duplicateGear(item: GearItem) {
        viewModelScope.launch {
            GearRepository.save(item.copy(id = 0, name = "${item.name} (copy)"))
            setMessage("Gear duplicated")
        }
    }

    fun deleteGear(item: GearItem) {
        viewModelScope.launch {
            GearRepository.delete(item)
            setMessage("Gear deleted")
        }
    }

    fun setGearEqType(type: GearEqType, label: String) {
        preferences.gearTypeManuallySet = true
        commit(_ui.value.profile.copy(gearType = type.name))
        setMessage("Preview: $label")
    }

    fun setTypeCurveStrength(value: Int) {
        commit(_ui.value.profile.copy(typeCurveStrength = value.coerceIn(0, 100)))
    }

    fun setTypeCurveUsePreamp(enabled: Boolean) {
        commit(_ui.value.profile.copy(typeCurveUsePreamp = enabled))
    }

    fun useSuggestedGearType(type: GearEqType, label: String) {
        preferences.gearTypeManuallySet = true
        commit(_ui.value.profile.copy(gearType = type.name))
        setMessage("Suggested type applied: $label")
    }

    fun setTypeCurveEnabled(enabled: Boolean) {
        commit(_ui.value.profile.copy(typeCurveEnabled = enabled))
    }

    fun applyTypeCurve(label: String) {
        gearTypeBeforeCurve = _ui.value.profile.gearType
        commit(_ui.value.profile.copy(typeCurveEnabled = true))
        setMessage("$label curve applied")
    }

    fun applyTypeCurveAsPreset(label: String) {
        val state = _ui.value
        val effective = ProfileMath.withTypeCurve(
            state.profile.copy(typeCurveEnabled = true),
            state.bandCount,
            state.minLevel,
            state.maxLevel,
        )
        preferences.saveProfile("GEAR_${state.profile.gearType}", effective)
        _ui.update { it.copy(storedProfiles = preferences.storedProfiles()) }
        setMessage("Saved as preset: $label")
    }

    fun undoTypeCurve() {
        val state = _ui.value
        commit(
            state.profile.copy(
                typeCurveEnabled = false,
                gearType = gearTypeBeforeCurve ?: state.profile.gearType,
            ),
        )
        gearTypeBeforeCurve = null
        setMessage("Type curve undone")
    }

    fun setLearnHabits(enabled: Boolean) {
        preferences.learnHabits = enabled
        _ui.update { it.copy(learnHabits = enabled) }
        if (!enabled) SoundEventLogger.cancel()
    }

    fun setLearnRetentionDays(days: Int) {
        preferences.learnRetentionDays = days
        _ui.update { it.copy(learnRetentionDays = days) }
        viewModelScope.launch {
            SoundEventRepository.deleteOlderThan(System.currentTimeMillis() - days * 86_400_000L)
        }
    }

    fun deleteAllEvents() {
        viewModelScope.launch { SoundEventRepository.deleteAll() }
    }

    fun setAutoApply(enabled: Boolean) {
        preferences.autoApply = enabled
        _ui.update { it.copy(autoApply = enabled) }
        if (enabled) {
            lastAppliedDeviceId = null
            detector?.refresh()
        }
        setMessage(if (enabled) "Auto-detect enabled" else "Auto-detect disabled")
    }

    fun saveCustom() {
        commit(_ui.value.profile.copy(custom = true))
        setMessage("Profile saved for ${_ui.value.selectedDevice?.displayName ?: "this device"}")
    }

    fun resetProfile() {
        val device = _ui.value.selectedDevice ?: return
        preferences.activeEqLabel = ""
        _ui.update { it.copy(selectedBrand = null, selectedSpeaker = null, selectedAutoEq = null, selectedAutoEqPath = null) }
        preferences.deleteProfile(device.id)
        commit(
            ProfileMath.defaultFor(
                device.category,
                AudioController.bandCount,
                AudioController.minLevel,
                AudioController.maxLevel,
            ),
        )
        setMessage("Default profile restored")
    }

    fun resetDeviceProfile(deviceId: String) {
        preferences.deleteProfile(deviceId)
        val device = _ui.value.devices.firstOrNull { it.id == deviceId }
        if (_ui.value.selectedDevice?.id == deviceId && device != null) {
            commit(
                ProfileMath.defaultFor(
                    device.category,
                    AudioController.bandCount,
                    AudioController.minLevel,
                    AudioController.maxLevel,
                ),
            )
        } else {
            _ui.update { it.copy(storedProfiles = preferences.storedProfiles()) }
        }
        setMessage("Profile reset${device?.let { ": ${it.displayName}" } ?: ""}")
    }

    fun copyProfileToDevice(fromDeviceId: String, toDeviceId: String) {
        val profile = preferences.loadProfile(fromDeviceId) ?: return
        preferences.saveProfile(toDeviceId, profile)
        _ui.update { it.copy(storedProfiles = preferences.storedProfiles()) }
        setMessage("Profile copied to device")
    }

    fun deleteProfile(deviceId: String) {
        preferences.deleteProfile(deviceId)
        if (_ui.value.selectedDevice?.id == deviceId) {
            resetProfile()
        } else {
            _ui.update { it.copy(storedProfiles = preferences.storedProfiles()) }
            setMessage("Saved profile deleted")
        }
    }

    fun applyStoredProfile(deviceId: String) {
        val profile = preferences.loadProfile(deviceId) ?: return
        val device = _ui.value.devices.firstOrNull { it.id == deviceId }
        if (device != null) {
            manuallySelected = true
            _ui.update { it.copy(selectedDevice = device) }
        }
        commit(profile)
        setMessage("Profile loaded")
    }

    // --- Custom EQ presets (feature 3) ---

    fun saveCustomPreset(name: String) {
        val saved = customPresetStore.save(
            com.amala.app.data.CustomPreset("", name, _ui.value.profile.copy(custom = true)),
        )
        preferences.activeEqLabel = saved.name
        commit(saved.profile.copy(custom = true))
        _ui.update { it.copy(customPresets = customPresetStore.all(), activeProfileName = saved.name) }
        setMessage("Preset \"${saved.name}\" saved")
    }

    fun overwriteCustomPreset(id: String) {
        val existing = customPresetStore.get(id) ?: return
        customPresetStore.save(existing.copy(profile = _ui.value.profile.copy(custom = true)))
        _ui.update { it.copy(customPresets = customPresetStore.all(), activeProfileName = existing.name) }
        setMessage("Preset \"${existing.name}\" updated")
    }

    fun renameCustomPreset(id: String, newName: String) {
        if (!customPresetStore.rename(id, newName)) return
        _ui.update { it.copy(customPresets = customPresetStore.all()) }
        setMessage("Preset renamed")
    }

    fun deleteCustomPreset(id: String) {
        if (!customPresetStore.delete(id)) return
        _ui.update { it.copy(customPresets = customPresetStore.all()) }
        setMessage("Preset deleted")
    }

    fun applyCustomPreset(id: String) {
        val preset = customPresetStore.get(id) ?: return
        preferences.activeEqLabel = preset.name
        commit(preset.profile.copy(custom = true))
        _ui.update { it.copy(activeProfileName = preset.name) }
        setMessage("Preset \"${preset.name}\" applied")
    }

    // --- Device-wise EQ profiles (feature 9) & category settings (feature 7) ---

    fun createDeviceProfile(deviceId: String, displayName: String, profileName: String) {
        val entry = deviceProfileStore.save(
            deviceId,
            displayName,
            profileName,
            _ui.value.profile.copy(custom = true),
        )
        preferences.saveProfile(deviceId, entry.profile)
        _ui.update { it.copy(deviceProfiles = deviceProfileStore.all(), activeProfileName = entry.profileName) }
        setMessage("Profile \"${entry.profileName}\" created for ${entry.displayName}")
    }

    fun renameDeviceProfile(deviceId: String, newName: String) {
        if (!deviceProfileStore.rename(deviceId, newName)) return
        _ui.update { it.copy(deviceProfiles = deviceProfileStore.all()) }
        setMessage("Device profile renamed")
    }

    fun duplicateDeviceProfile(fromDeviceId: String, toDeviceId: String, displayName: String) {
        val entry = deviceProfileStore.duplicate(fromDeviceId, toDeviceId, displayName) ?: return
        _ui.update { it.copy(deviceProfiles = deviceProfileStore.all()) }
        setMessage("Profile duplicated as \"${entry.profileName}\"")
    }

    fun deleteDeviceProfile(deviceId: String) {
        if (!deviceProfileStore.delete(deviceId)) return
        _ui.update { it.copy(deviceProfiles = deviceProfileStore.all()) }
        setMessage("Device profile deleted")
    }

    fun applyDeviceProfile(deviceId: String) {
        val entry = deviceProfileStore.get(deviceId) ?: return
        preferences.activeEqLabel = "${entry.profileName} · ${entry.displayName}"
        commit(entry.profile)
        _ui.update { it.copy(activeProfileName = entry.profileName) }
        setMessage("Applied \"${entry.profileName}\"")
    }

    fun setCategoryAutoApply(
        category: com.amala.app.model.AudioCategorySetting,
        enabled: Boolean,
    ) {
        preferences.setCategoryAutoApply(category, enabled)
        setMessage("${category.label} auto-apply ${if (enabled) "on" else "off"}")
    }

    fun setCategoryPreset(
        category: com.amala.app.model.AudioCategorySetting,
        presetKey: String?,
    ) {
        preferences.setCategoryPreset(category, presetKey)
        setMessage("${category.label} default ${presetKey?.let { Preset.fromKey(it).label } ?: "auto"}")
    }

    // --- Native multiband music DSP ---

    fun setDspMode(mode: com.amala.app.model.MusicDspMode) {
        preferences.dspMode = mode
        AmlaEngineBridge.applyDspSettings(mode, preferences.dspStrength)
        _ui.update { it.copy(dspMode = mode, dspLatencyFrames = AmlaEngineBridge.latencyFrames()) }
        setMessage("Music DSP: ${mode.label}")
    }

    fun setDspStrength(strength: Float) {
        val safe = strength.coerceIn(0f, 1f)
        preferences.dspStrength = safe
        AmlaEngineBridge.applyDspSettings(preferences.dspMode, safe)
        _ui.update { it.copy(dspStrength = safe) }
    }

    // --- Hearing screening history (feature 10) ---

    fun saveHearingResult(result: com.amala.app.model.HearingTest.Result) {
        hearingTestStore.save(result)
        _ui.update { it.copy(hearingResults = hearingTestStore.all()) }
    }

    fun refreshSavedData() {
        _ui.update {
            it.copy(
                customPresets = customPresetStore.all(),
                deviceProfiles = deviceProfileStore.all(),
                hearingResults = hearingTestStore.all(),
                storedProfiles = preferences.storedProfiles(),
            )
        }
    }

    private var lastTrackTitle: String? = null
    private var trackRampUntilMs = 0L
    private var pauseSinceMs = 0L
    private var activityState = AudioActivityLogic.State()
    private var lastAiTickMs = 0L

    fun setAutoEqEnabled(enabled: Boolean) {
        preferences.effectsEnabled = enabled
        _ui.update { it.copy(autoEqEnabled = enabled) }
        if (!enabled) clearAiOffsets()
    }

    fun setAutoEqTarget(key: String) {
        preferences.autoEqTarget = key
        _ui.update { it.copy(autoEqTarget = key) }
    }

    fun setAutoEqStrength(value: Float) {
        preferences.autoEqStrength = value
        _ui.update { it.copy(autoEqStrength = value) }
    }

    fun toggleAutoEqLock() {
        _ui.update { it.copy(autoEqLocked = !it.autoEqLocked) }
    }

    fun clearAiOffsets() {
        applyAi(_ui.value.profile.copy(aiOffsets = emptyList()), "Offset reset")
    }

    fun tickAutoEq(snapshot: com.amala.app.audio.SpectrumAnalyzer.Snapshot) {
        val state = _ui.value
        val nowTick = System.currentTimeMillis()
        val deltaMs = if (lastAiTickMs == 0L) 1_000L else (nowTick - lastAiTickMs).coerceIn(0L, 5_000L)
        lastAiTickMs = nowTick
        LiveInputProbe.refresh()
        val levelDbFs = if (SpectrumAnalyzer.activeSource() == "Capture") {
            SpectrumAnalyzer.state.value.levelDbFs
        } else {
            LiveInputProbe.state.value.peakMdB?.div(100f)
        }
        val playbackActive = AudioController.activePlaybackSessions.value > 0
        activityState = AudioActivityLogic.step(activityState, levelDbFs, playbackActive, deltaMs)
        SpectrumAnalyzer.setAudioActive(activityState.active, activityState.source)

        if (snapshot.status == com.amala.app.audio.SpectrumAnalyzer.STATUS_NO_SPECTRUM) {
            if (state.autoEqEnabled) {
                _ui.update { it.copy(autoEqEnabled = false, aiReason = "No spectrum data from this output") }
                clearAiOffsets()
            }
            return
        }
        if (!state.autoEqEnabled) {
            if (state.profile.aiOffsets.isNotEmpty()) clearAiOffsets()
            return
        }
        val now = System.currentTimeMillis()
        val title = NowPlayingRepository.state.value.title
        if (title != lastTrackTitle) {
            lastTrackTitle = title
            trackRampUntilMs = now + 3_000L
            com.amala.app.audio.SpectrumAnalyzer.resetSmoothing()
        }
        if (snapshot.status != "Analysing...") {
            if (pauseSinceMs == 0L) pauseSinceMs = now
            if (now - pauseSinceMs > 30_000L && state.profile.aiOffsets.isNotEmpty()) {
                clearAiOffsets()
            } else {
                _ui.update { it.copy(aiReason = "Paused") }
            }
            return
        }
        pauseSinceMs = 0L
        if (state.autoEqLocked) {
            _ui.update { it.copy(aiReason = "Locked") }
            return
        }

        val currentDb = FloatArray(7) { i -> (state.profile.aiOffsets.getOrNull(i) ?: 0) / 100f }
        val maxCorrection = when (GearEqType.fromKey(state.profile.gearType)) {
            GearEqType.IEM, GearEqType.TWS, GearEqType.EARBUDS,
            GearEqType.PHONE_SPEAKER, GearEqType.SMALL_BT_SPEAKER -> 3f
            else -> 4f
        }
        val appliedGain = FloatArray(7) { i ->
            (ProfileMath.resample(state.profile.bands.map { it / 100f }, 7).getOrNull(i) ?: 0f)
        }
        val desired = if (now < trackRampUntilMs) {
            FloatArray(7)
        } else {
            AutoEqMath.desiredOffsets(
                snapshot.relativeDb,
                AutoEqMath.target(state.autoEqTarget),
                state.autoEqStrength,
                state.calibrationResult,
                appliedGain,
                maxCorrection,
            )
        }
        val stepped = AutoEqMath.stepOffsets(currentDb, desired, 0.5f)
        val millibels = AutoEqMath.toMillibels(stepped).take(7)
        val withAi = ProfileMath.withAiOffsets(
            state.profile.copy(aiOffsets = millibels),
            state.bandCount,
            state.minLevel,
            state.maxLevel,
        )
        val compensated = ProfileMath.compensatedPreamp(withAi)
        applyAi(
            state.profile.copy(aiOffsets = millibels, preamp = compensated),
            AutoEqMath.reason(stepped, snapshot.status),
        )
    }

    private fun applyAi(profile: EqualizerProfile, reason: String) {
        _ui.update {
            it.copy(
                profile = profile,
                aiReason = reason,
                effectiveBands = effectiveFields(profile).first,
                effectivePreamp = effectiveFields(profile).second,
            )
        }
        AudioController.setProfile(profile)
    }

    fun setAiEnabled(enabled: Boolean) {
        val started = if (enabled) {
            val ok = SpectrumAnalyzer.start()
            LiveInputProbe.start()
            ok
        } else {
            SpectrumAnalyzer.stop()
            true
        }
        _ui.update {
            it.copy(
                aiEnabled = enabled && started,
                aiReason = if (enabled && !started) "Not available for this audio" else it.aiReason,
            )
        }
    }

    fun runCalibration() {
        viewModelScope.launch {
            val granted = ContextCompat.checkSelfPermission(
                getApplication(),
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                preferences.calibrationResult = "UNKNOWN"
                _ui.update {
                    it.copy(
                        calibrationResult = "UNKNOWN",
                        autoEqEnabled = false,
                        aiReason = "Permission needed for calibration",
                    )
                }
                setMessage("Calibration unavailable — RECORD_AUDIO permission needed")
                return@launch
            }
            SpectrumAnalyzer.start()
            if (!SpectrumAnalyzer.hasRecentFft()) {
                preferences.calibrationResult = "UNKNOWN"
                _ui.update {
                    it.copy(
                        calibrationResult = "UNKNOWN",
                        autoEqEnabled = false,
                        aiReason = "Cannot measure — no spectrum data on this output",
                    )
                }
                setMessage("Calibration UNKNOWN — no FFT data on this output")
                SpectrumAnalyzer.stop()
                return@launch
            }
            val original = _ui.value.profile
            val flat = original.copy(
                bands = List(original.bands.size) { 0 },
                preamp = 0,
                bassBoost = 0,
                virtualizer = 0,
                loudness = 0,
                typeCurveEnabled = false,
                macroVocal = 0,
                macroTreble = 0,
                macroWarmth = 0,
                macroPunch = 0,
            )
            AudioController.applyLoaded(flat)
            NoiseGenerator.start()
            delay(4_000)
            val flatBass = SpectrumAnalyzer.state.value.bandsDb.getOrNull(1)
                ?: com.amala.app.model.SpectrumMath.MIN_DB
            val boosted = flat.copy(bands = flat.bands.toMutableList().also {
                if (it.isNotEmpty()) it[0] = 600
            })
            AudioController.applyLoaded(boosted)
            delay(4_000)
            val boostedBass = SpectrumAnalyzer.state.value.bandsDb.getOrNull(1)
                ?: com.amala.app.model.SpectrumMath.MIN_DB
            AudioController.applyLoaded(original)
            NoiseGenerator.stop()
            SpectrumAnalyzer.stop()
            val delta = boostedBass - flatBass
            val result = when {
                delta > 2f -> "POST"
                delta < 0.8f -> "PRE"
                else -> "UNKNOWN"
            }
            preferences.calibrationResult = result
            _ui.update { it.copy(calibrationResult = result) }
            setMessage("Calibration: $result (Δ ${String.format(java.util.Locale.US, "%.1f", delta)} dB)")
        }
    }

    fun setEqCategory(category: String) {
        val safe = if (category in setOf("in-ear", "over-ear", "earbud")) category else "all"
        _ui.update { it.copy(eqCategory = safe) }
    }

    fun setSelectedBrand(brand: String?) {
        _ui.update { it.copy(selectedBrand = brand) }
    }

    fun setSelectedSpeaker(name: String?) {
        _ui.update { it.copy(selectedSpeaker = name) }
    }

    /** Brand + speaker/earbud + AutoEQ curves all stay selected and merge here. */
    fun applyCombinedCurve() {
        val brand = _ui.value.selectedBrand
        val speakerName = _ui.value.selectedSpeaker
        val auto = _ui.value.selectedAutoEq
        if (brand == null && speakerName == null && auto == null) return

        val selection = CombinedEq.Selection(
            brand = brand,
            speaker = speakerName,
            autoEq = auto?.let { detail ->
                CombinedEq.Points(
                    detail.bands.map { PaCeq.Point(it.frequencyHz.toDouble(), it.gainDb.toDouble(), it.q.toDouble()) },
                    detail.preampDb,
                )
            },
        )
        preferences.selectedBrand = brand
        preferences.selectedSpeaker = speakerName
        preferences.activeEqLabel = selection.label
        _ui.update { it.copy(eqLabel = selection.label) }
        val updated = CombinedEq.build(_ui.value.profile, selection, preferences.maxTotalBoostDb)
        commit(updated)
        setMessage("${selection.label} applied")
        CrashLogger.log("EQ combined: bands=10 peak=${String.format(java.util.Locale.US, "%.1f", updated.paCeqGains.maxOrNull() ?: 0f)}dB")
    }

    fun applySpeakerEq(name: String) {
        _ui.update { it.copy(selectedSpeaker = name) }
        applyCombinedCurve()
    }

    fun applyBrandEq(brand: String) {
        _ui.update { it.copy(selectedBrand = brand) }
        applyCombinedCurve()
    }

    fun setDeviceBrand(brand: String?) {
        val id = _ui.value.selectedDevice?.id ?: _ui.value.activeDevice?.id ?: return
        preferences.setDeviceBrand(id, brand)
        _ui.update { it.copy(deviceBrand = brand) }
    }

    fun setSignalChainEnabled(enabled: Boolean) {
        preferences.signalChainEnabled = enabled
        _ui.update { it.copy(signalChainEnabled = enabled) }
    }

    fun clearCrashReport() {
        CrashLogger.clear(getApplication())
        _ui.update { it.copy(crashReport = null) }
    }

    fun resetTheme() {
        preferences.resetTheme()
        _ui.update {
            it.copy(
                themeMode = preferences.themeMode,
                accentColor = preferences.accentColor,
            )
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        preferences.themeMode = mode
        _ui.update { it.copy(themeMode = mode) }
    }

    fun setAccentColor(argb: Int) {
        preferences.accentColor = argb
        _ui.update { it.copy(accentColor = argb) }
    }

    fun setAutoGainProtection(enabled: Boolean) {
        preferences.autoGainProtection = enabled
        _ui.update { it.copy(autoGainProtection = enabled) }
        commit(_ui.value.profile)
        setMessage(if (enabled) "Auto gain protection on" else "Auto gain protection off")
    }

    /** Instantly swaps the live sound between the saved curve and a flat one. */
    fun toggleAbCompare() {
        val state = _ui.value
        if (state.abCompareActive) {
            val original = profileBeforeCompare ?: return
            AudioController.applyLoaded(original)
            profileBeforeCompare = null
            _ui.update {
                it.copy(
                    abCompareActive = false,
                    totalBoostDb = ProfileMath.totalBoostDb(original),
                )
            }
            setMessage("A/B off · your curve restored")
        } else {
            profileBeforeCompare = state.profile
            val flat = EqualizerProfile(Preset.FLAT, List(state.bandCount) { 0 }, enabled = true)
            AudioController.applyLoaded(flat)
            _ui.update { it.copy(abCompareActive = true, totalBoostDb = 0f) }
            setMessage("A/B on · flat curve (tap again to restore)")
        }
    }

    fun setBackgroundMode(mode: BackgroundMode) {
        preferences.backgroundMode = mode
        _ui.update { it.copy(backgroundMode = mode) }
        when (mode) {
            BackgroundMode.MANUAL -> if (appVisible) {
                AmlaAudioService.start(getApplication(), "app open")
            } else {
                AmlaAudioService.stop(getApplication())
            }
            BackgroundMode.SMART, BackgroundMode.ALWAYS -> if (appVisible) {
                AmlaAudioService.start(getApplication(), mode.label)
            } else {
                com.amala.app.audio.AmlaAudioService.showPausedNotification(getApplication())
            }
        }
        setMessage("Background mode: ${mode.label}")
    }

    /** Called by the UI on foreground/background transitions. */
    fun setAppVisible(visible: Boolean) {
        appVisible = visible
        com.amala.app.audio.AmlaBackgroundController.setAppVisible(visible)
        if (visible && com.amala.app.audio.AmlaBackgroundController.running.value) return
        when (preferences.backgroundMode) {
            BackgroundMode.MANUAL -> if (visible) {
                AmlaAudioService.start(getApplication(), "app open")
            } else {
                AmlaAudioService.stop(getApplication())
            }
            BackgroundMode.SMART -> if (visible) {
                AmlaAudioService.start(getApplication(), "music mode")
            }
            BackgroundMode.ALWAYS -> if (visible) {
                AmlaAudioService.start(getApplication(), "always on")
            }
        }
    }

    fun setAmlaOn(on: Boolean) {
        preferences.effectsEnabled = on
        AudioController.setEnabled(on)
        _ui.update { it.copy(effectsEnabled = on) }
        if (on) {
            val reason = if (NowPlayingRepository.state.value.hasSession) "playing music" else "user"
            AmlaAudioService.start(getApplication(), reason)
        } else {
            AmlaAudioService.stop(getApplication())
        }
    }

    fun setSmartIdleMinutes(minutes: Int) {
        preferences.smartIdleMinutes = minutes
        _ui.update { it.copy(smartIdleMinutes = minutes) }
    }

    fun setKeepAlive(enabled: Boolean) {
        preferences.keepAlive = enabled
        _ui.update { it.copy(keepAlive = enabled) }
        if (enabled) {
            AmlaAudioService.start(getApplication())
            setMessage("Amla will keep EQ active across apps")
        } else {
            AmlaAudioService.stop(getApplication())
            setMessage("Background service stopped")
        }
    }

    fun refreshDevices() {
        detector?.refresh()
        setMessage("Devices refreshed")
    }

    fun reinitializeEffects() {
        // Also clears failed-effect state from AudioEngine.apply() safety handling.
        AudioController.reinitializeEffects()
        if (_ui.value.aiEnabled) SpectrumAnalyzer.recreate()
        _ui.update {
            it.copy(
                bandCount = AudioController.bandCount,
                minLevel = AudioController.minLevel,
                maxLevel = AudioController.maxLevel,
                frequencies = AudioController.frequencies(),
                engineStatus = AudioController.status(),
                bassBoostSupported = AudioController.bassBoostSupported,
                virtualizerSupported = AudioController.virtualizerSupported,
                loudnessSupported = AudioController.loudnessSupported,
                reverbSupported = AudioController.reverbSupported,
                customReverbSupported = AudioController.customReverbSupported,
                limiterSupported = AudioController.limiterSupported,
                needsReinit = AudioController.needsReinit,
            )
        }
        setMessage(AudioController.status().detail)
    }

    fun clearMessage() {
        _ui.update { it.copy(message = null) }
    }

    private fun commit(profile: EqualizerProfile, preservePreamp: Boolean = false) {
        val previous = _ui.value.profile
        val base = profile.copy(enabled = true)
        val adjusted = if (_ui.value.autoGainProtection && !preservePreamp) {
            base.copy(preamp = ProfileMath.compensatedPreamp(base))
        } else {
            base
        }
        val finalEq = finalEqFor(adjusted)
        _ui.update {
            it.copy(
                profile = adjusted,
                abCompareActive = false,
                totalBoostDb = finalEq.totalBoostDb,
                boostCapped = finalEq.capped,
                needsReinit = AudioController.needsReinit,
                effectiveBands = finalEq.bandsDb.map { value -> (value * 100f).toInt() },
                effectivePreamp = (finalEq.preampDb * 100f).toInt(),
            )
        }
        if (finalEq.capped && !lastCapped) {
            setMessage("Boost capped at ${finalEq.totalBoostDb.toInt()} dB to avoid clipping")
        }
        lastCapped = finalEq.capped
        // Slider drags commit dozens of times per second. AudioController already
        // debounces the effect writes; throttle diagnostics and habit learning to
        // the settled value so Live logs and battery stay clean.
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastCommitLogMs >= 400L) {
            lastCommitLogMs = nowMs
            CrashLogger.log("EQ commit: total=${finalEq.totalBoostDb}dB capped=${finalEq.capped}")
        }
        profileBeforeCompare = null
        val device = _ui.value.selectedDevice ?: _ui.value.activeDevice
        val context = SoundEventLogger.contextOf(
            device?.category?.displayName,
            device?.id,
            NowPlayingRepository.state.value.sourcePackage,
        )
        soundEventJob?.cancel()
        soundEventJob = viewModelScope.launch {
            delay(400L)
            SoundEventLogger.schedule(preferences.learnHabits, context, previous, adjusted)
        }
        AudioController.setProfileDebounced(adjusted, _ui.value.selectedDevice?.id)
        // Player uses the same clamped/capped curve through its native engine.
        AmlaEngineBridge.apply(adjusted, preferences.maxTotalBoostDb)
        _ui.update {
            it.copy(
                storedProfiles = preferences.storedProfiles(),
                engineStatus = AudioController.status(),
            )
        }
    }

    fun setMaxTotalBoostDb(value: Float) {
        val safe = value.coerceIn(0f, 24f)
        preferences.maxTotalBoostDb = safe
        AudioController.maxTotalBoostDb = safe
        _ui.update { it.copy(maxTotalBoostDb = safe) }
        commit(_ui.value.profile)
    }

    private fun currentBrand(): String? {
        val id = _ui.value.selectedDevice?.id ?: _ui.value.activeDevice?.id ?: return null
        return preferences.deviceBrand(id)
    }

    private fun finalEqFor(
        profile: EqualizerProfile,
        capDb: Float = _ui.value.maxTotalBoostDb,
    ): EqChainMath.FinalEq {
        val advanced = profile.eqMode == AdvancedEq.ADVANCED && profile.enabled && AudioController.limiterSupported
        return EqChainMath.effective(
            profile,
            if (advanced && profile.advancedBandCount == 31) 31 else AudioController.bandCount,
            advanced,
            AudioController.minLevel / 100f,
            AudioController.maxLevel / 100f,
            capDb,
        )
    }

    private fun effectiveFields(profile: EqualizerProfile): Pair<List<Int>, Int> {
        val finalEq = finalEqFor(profile)
        return finalEq.bandsDb.map { (it * 100f).toInt() } to (finalEq.preampDb * 100f).toInt()
    }

    fun setMessage(message: String) {
        viewModelScope.launch { _ui.update { it.copy(message = message) } }
    }

    override fun onCleared() {
        detector?.stop()
        super.onCleared()
    }

    companion object {
        private const val DEFAULT_BANDS = 5
        private const val DEFAULT_MIN = -15_000
        private const val DEFAULT_MAX = 15_000
    }
}
