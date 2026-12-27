package com.amala.app.data

import com.amala.app.model.BackgroundMode
import com.amala.app.model.AdvancedEq
import com.amala.app.model.EqualizerProfile
import com.amala.app.model.GearEqType
import com.amala.app.model.Preset
import com.amala.app.model.ProfileMath
import com.amala.app.model.ReverbPreset
import com.amala.app.model.ThemeMode

/** Stores one EQ profile per output device plus global app settings. */
class AmlaPreferences(private val store: KeyValueStore) {

    /** Existing installs keep today's Always-on behaviour; fresh installs use Smart. */
    fun migrateBackgroundOnce() {
        if (store.getInt(KEY_BACKGROUND_MIGRATION_VERSION, 0) >= BACKGROUND_MIGRATION_VERSION) return
        if (KEY_BACKGROUND_MODE !in store.keys()) {
            val existingInstall = store.keys().any {
                it != KEY_BACKGROUND_MIGRATION_VERSION && it != KEY_BACKGROUND_MODE
            }
            store.putString(
                KEY_BACKGROUND_MODE,
                if (existingInstall) BackgroundMode.ALWAYS.name else BackgroundMode.SMART.name,
            )
        }
        store.putInt(KEY_BACKGROUND_MIGRATION_VERSION, BACKGROUND_MIGRATION_VERSION)
    }

    /** Device ids for which the "add to Gear Locker?" question was already shown. */
    var gearAskedDevices: Set<String>
        get() = (store.getString(KEY_GEAR_ASKED, null) ?: "")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        set(value) = store.putString(KEY_GEAR_ASKED, value.sorted().joinToString(","))

    fun markGearAsked(deviceId: String) {
        gearAskedDevices = gearAskedDevices + deviceId
    }

    var autoEqTarget: String
        get() = store.getString(KEY_AI_TARGET, "BALANCED") ?: "BALANCED"
        set(value) = store.putString(KEY_AI_TARGET, value)

    var autoEqStrength: Float
        get() = (store.getInt(KEY_AI_STRENGTH, 40) / 100f).coerceIn(0f, 1f)
        set(value) = store.putInt(KEY_AI_STRENGTH, (value.coerceIn(0f, 1f) * 100).toInt())

    var calibrationResult: String
        get() = store.getString(KEY_CALIBRATION, "Not run yet") ?: "Not run yet"
        set(value) = store.putString(KEY_CALIBRATION, value)

    fun deviceBrand(deviceId: String): String? = store.getString(KEY_DEVICE_BRAND + deviceId, null)

    fun setDeviceBrand(deviceId: String, brand: String?) {
        if (brand.isNullOrBlank()) store.remove(KEY_DEVICE_BRAND + deviceId)
        else store.putString(KEY_DEVICE_BRAND + deviceId, brand)
    }

    var gearTypeManuallySet: Boolean
        get() = store.getBoolean(KEY_GEAR_TYPE_MANUAL, false)
        set(value) = store.putBoolean(KEY_GEAR_TYPE_MANUAL, value)

    var learnHabits: Boolean
        get() = store.getBoolean(KEY_LEARN_HABITS, false)
        set(value) = store.putBoolean(KEY_LEARN_HABITS, value)

    var learnRetentionDays: Int
        get() = store.getInt(KEY_LEARN_RETENTION, 90).takeIf { it in listOf(30, 90, 365) } ?: 90
        set(value) = store.putInt(KEY_LEARN_RETENTION, value.takeIf { it in listOf(30, 90, 365) } ?: 90)

    var backgroundMode: BackgroundMode
        get() = BackgroundMode.fromKey(store.getString(KEY_BACKGROUND_MODE, null))
        set(value) = store.putString(KEY_BACKGROUND_MODE, value.name)

    var smartIdleMinutes: Int
        get() = store.getInt(KEY_SMART_IDLE_MINUTES, 2).takeIf { it in listOf(1, 2, 5, 10) } ?: 2
        set(value) = store.putInt(KEY_SMART_IDLE_MINUTES, value.takeIf { it in listOf(1, 2, 5, 10) } ?: 2)

    var themeMode: ThemeMode
        get() = ThemeMode.fromKey(store.getString(KEY_THEME_MODE, null))
        set(value) = store.putString(KEY_THEME_MODE, value.name)

    var accentColor: Int
        get() = store.getInt(KEY_ACCENT_COLOR, DEFAULT_ACCENT)
        set(value) = store.putInt(KEY_ACCENT_COLOR, value)

    /** One-time, versioned migration. Never touches a colour the user has saved. */
    fun migrateThemeOnce() {
        if (store.getInt(KEY_THEME_MIGRATION_VERSION, 0) >= THEME_MIGRATION_VERSION) return
        if (KEY_ACCENT_COLOR !in store.keys()) store.putInt(KEY_ACCENT_COLOR, AMLA_GREEN)
        if (KEY_THEME_MODE !in store.keys()) store.putString(KEY_THEME_MODE, ThemeMode.DARK.name)
        store.putInt(KEY_THEME_MIGRATION_VERSION, THEME_MIGRATION_VERSION)
    }

    fun resetTheme() {
        accentColor = AMLA_GREEN
        themeMode = ThemeMode.DARK
    }

    var signalChainEnabled: Boolean
        get() = store.getBoolean(KEY_SIGNAL_CHAIN, true)
        set(value) = store.putBoolean(KEY_SIGNAL_CHAIN, value)

    /** Short label of the curve currently applied, shown in the notification. */
    var activeEqLabel: String
        get() = store.getString(KEY_ACTIVE_EQ_LABEL, "") ?: ""
        set(value) = store.putString(KEY_ACTIVE_EQ_LABEL, value)

    var selectedBrand: String?
        get() = store.getString(KEY_SELECTED_BRAND, null)
        set(value) = if (value == null) store.remove(KEY_SELECTED_BRAND)
        else store.putString(KEY_SELECTED_BRAND, value)

    var selectedSpeaker: String?
        get() = store.getString(KEY_SELECTED_SPEAKER, null)
        set(value) = if (value == null) store.remove(KEY_SELECTED_SPEAKER)
        else store.putString(KEY_SELECTED_SPEAKER, value)

    var autoApply: Boolean
        get() = store.getBoolean(KEY_AUTO_APPLY, true)
        set(value) = store.putBoolean(KEY_AUTO_APPLY, value)

    var effectsEnabled: Boolean
        get() = store.getBoolean(KEY_EFFECTS_ENABLED, true)
        set(value) = store.putBoolean(KEY_EFFECTS_ENABLED, value)

    var softStartEnabled: Boolean
        get() = store.getBoolean(KEY_SOFT_START, true)
        set(value) = store.putBoolean(KEY_SOFT_START, value)

    var softStartSeconds: Int
        get() = store.getInt(KEY_SOFT_START_SECONDS, 2).takeIf { it in listOf(1, 2, 3, 5) } ?: 2
        set(value) = store.putInt(KEY_SOFT_START_SECONDS, value.takeIf { it in listOf(1, 2, 3, 5) } ?: 2)

    var autoGainProtection: Boolean
        get() = store.getBoolean(KEY_AUTO_GAIN, true)
        set(value) = store.putBoolean(KEY_AUTO_GAIN, value)

    /** Maximum combined EQ boost in dB, stored in tenths for back compatibility. */
    var maxTotalBoostDb: Float
        get() = (store.getInt(KEY_MAX_TOTAL_BOOST, 180).toFloat() / 10f)
            .coerceIn(0f, 24f)
        set(value) = store.putInt(
            KEY_MAX_TOTAL_BOOST,
            (value.coerceIn(0f, 24f) * 10f).toInt(),
        )

    var keepAlive: Boolean
        get() = store.getBoolean(KEY_KEEP_ALIVE, true)
        set(value) = store.putBoolean(KEY_KEEP_ALIVE, value)

    /** Circuit breaker: if an OEM's notification shaper ever rejects our custom
     * RemoteViews layout, fall back to the standard notification on next launch. */
    var notificationSafeMode: Boolean
        get() = store.getBoolean(KEY_NOTIFICATION_SAFE_MODE, false)
        set(value) = store.putBoolean(KEY_NOTIFICATION_SAFE_MODE, value)

    var dspMode: com.amala.app.model.MusicDspMode
        get() = com.amala.app.model.MusicDspMode.fromKey(store.getString(KEY_DSP_MODE, null))
        set(value) = store.putString(KEY_DSP_MODE, value.key)

    var dspStrength: Float
        get() = (store.getInt(KEY_DSP_STRENGTH, 100).toFloat() / 100f).coerceIn(0f, 1f)
        set(value) = store.putInt(KEY_DSP_STRENGTH, (value.coerceIn(0f, 1f) * 100f).toInt())

    var systemCaptureDspEnabled: Boolean
        get() = store.getBoolean(KEY_SYSTEM_CAPTURE_DSP, false)
        set(value) = store.putBoolean(KEY_SYSTEM_CAPTURE_DSP, value)

    fun categoryAutoApply(category: com.amala.app.model.AudioCategorySetting): Boolean =
        store.getBoolean(KEY_CATEGORY_AUTO_APPLY + category.key, true)

    fun setCategoryAutoApply(
        category: com.amala.app.model.AudioCategorySetting,
        enabled: Boolean,
    ) = store.putBoolean(KEY_CATEGORY_AUTO_APPLY + category.key, enabled)

    fun categoryPreset(category: com.amala.app.model.AudioCategorySetting): String? =
        store.getString(KEY_CATEGORY_PRESET + category.key, null)

    fun setCategoryPreset(
        category: com.amala.app.model.AudioCategorySetting,
        presetKey: String?,
    ) {
        if (presetKey == null) store.remove(KEY_CATEGORY_PRESET + category.key)
        else store.putString(KEY_CATEGORY_PRESET + category.key, presetKey)
    }

    var lastDeviceId: String?
        get() = store.getString(KEY_LAST_DEVICE, null)
        set(value) {
            if (value == null) store.remove(KEY_LAST_DEVICE) else store.putString(KEY_LAST_DEVICE, value)
        }

    fun loadProfile(deviceId: String): EqualizerProfile? =
        store.getString(profileKey(deviceId), null)?.let(::decodeProfile)

    fun saveProfile(deviceId: String, profile: EqualizerProfile) {
        store.putString(profileKey(deviceId), encodeProfile(profile))
    }

    fun deleteProfile(deviceId: String) {
        store.remove(profileKey(deviceId))
    }

    fun storedProfiles(): List<Pair<String, EqualizerProfile>> =
        store.keys()
            .filter { it.startsWith(PROFILE_PREFIX) }
            .sorted()
            .mapNotNull { key -> decodeProfile(store.getString(key, null) ?: "")?.let { key.removePrefix(PROFILE_PREFIX) to it } }

    private fun profileKey(deviceId: String) = "$PROFILE_PREFIX$deviceId"

    fun encodeProfile(profile: EqualizerProfile): String {
        val bands = profile.bands.joinToString(",") { it.toString() }
        return listOf(
            profile.preset.name,
            if (profile.enabled) "1" else "0",
            if (profile.custom) "1" else "0",
            profile.bassBoost.coerceIn(0, 1_000).toString(),
            profile.virtualizer.coerceIn(0, 1_000).toString(),
            bands,
            profile.loudness.coerceIn(0, 1_000).toString(),
            profile.reverb.coerceIn(0, ReverbPreset.entries.size - 1).toString(),
            profile.preamp.coerceIn(ProfileMath.MIN_PREAMP, ProfileMath.MAX_PREAMP).toString(),
            if (profile.limiterEnabled) "1" else "0",
            profile.limiterStrength.coerceIn(0, 1_000).toString(),
            GearEqType.fromKey(profile.gearType).name,
            if (profile.typeCurveEnabled) "1" else "0",
            profile.typeCurveStrength.coerceIn(0, 100).toString(),
            if (profile.typeCurveUsePreamp) "1" else "0",
            profile.moodKey,
            profile.macroVocal.coerceIn(0, 100).toString(),
            profile.macroTreble.coerceIn(0, 100).toString(),
            profile.macroWarmth.coerceIn(0, 100).toString(),
            profile.macroPunch.coerceIn(0, 100).toString(),
            profile.reverbIntensity.coerceIn(0, 100).toString(),
            profile.eqMode,
            profile.advancedBandCount.toString(),
            profile.advancedGains.joinToString(","),
            if (profile.paCeqParametric) "1" else "0",
            profile.paCeqFrequencies.joinToString(","),
            profile.paCeqGains.joinToString(","),
            profile.paCeqQ.joinToString(","),
            profile.aiOffsets.joinToString(","),
        ).joinToString("|")
    }

    fun decodeProfile(raw: String): EqualizerProfile? {
        val parts = raw.split('|')
        // Files saved by older versions have only 6 fields; loudness and reverb are optional.
        if (parts.size < 6) return null
        val bands = parts[5].split(',').mapNotNull { it.toIntOrNull() }
        if (bands.isEmpty()) return null
        return EqualizerProfile(
            preset = Preset.fromKey(parts[0]),
            enabled = parts[1] == "1",
            custom = parts[2] == "1",
            bassBoost = parts[3].toIntOrNull()?.coerceIn(0, 1_000) ?: 0,
            virtualizer = parts[4].toIntOrNull()?.coerceIn(0, 1_000) ?: 0,
            bands = bands,
            loudness = parts.getOrNull(6)?.toIntOrNull()?.coerceIn(0, 1_000) ?: 0,
            reverb = parts.getOrNull(7)?.toIntOrNull()?.coerceIn(0, ReverbPreset.entries.size - 1) ?: 0,
            preamp = parts.getOrNull(8)?.toIntOrNull()
                ?.coerceIn(ProfileMath.MIN_PREAMP, ProfileMath.MAX_PREAMP) ?: 0,
            limiterEnabled = parts.getOrNull(9) == "1",
            limiterStrength = parts.getOrNull(10)?.toIntOrNull()?.coerceIn(0, 1_000) ?: 500,
            gearType = GearEqType.fromKey(parts.getOrNull(11)).name,
            typeCurveEnabled = parts.getOrNull(12) == "1",
            typeCurveStrength = parts.getOrNull(13)?.toIntOrNull()?.coerceIn(0, 100) ?: 100,
            typeCurveUsePreamp = parts.getOrNull(14) != "0",
            moodKey = parts.getOrNull(15) ?: "",
            macroVocal = parts.getOrNull(16)?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
            macroTreble = parts.getOrNull(17)?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
            macroWarmth = parts.getOrNull(18)?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
            macroPunch = parts.getOrNull(19)?.toIntOrNull()?.coerceIn(0, 100) ?: 0,
            reverbIntensity = parts.getOrNull(20)?.toIntOrNull()?.coerceIn(0, 100) ?: 50,
            eqMode = parts.getOrNull(21) ?: AdvancedEq.SIMPLE,
            advancedBandCount = parts.getOrNull(22)?.toIntOrNull()?.let { if (it == 31) 31 else 10 } ?: 10,
            advancedGains = parts.getOrNull(23)?.split(',')
                ?.mapNotNull { it.toIntOrNull() }
                ?.map { it.coerceIn(-1_500, 1_500) }
                ?: emptyList(),
            paCeqParametric = parts.getOrNull(24) == "1",
            paCeqFrequencies = parts.getOrNull(25)?.split(',')
                ?.mapNotNull { it.toFloatOrNull() }
                ?.map { it.coerceIn(20f, 20_000f) }
                ?: emptyList(),
            paCeqGains = parts.getOrNull(26)?.split(',')
                ?.mapNotNull { it.toFloatOrNull() }
                ?.map { it.coerceIn(-15f, 15f) }
                ?: emptyList(),
            paCeqQ = parts.getOrNull(27)?.split(',')
                ?.mapNotNull { it.toFloatOrNull() }
                ?.map { it.coerceIn(0.1f, 10f) }
                ?: emptyList(),
            aiOffsets = parts.getOrNull(28)?.split(',')
                ?.mapNotNull { it.toIntOrNull() }
                ?.map { it.coerceIn(-600, 600) }
                ?: emptyList(),
        )
    }

    companion object {
        private const val PROFILE_PREFIX = "profile:"
        private const val KEY_AUTO_APPLY = "setting:auto_apply"
        private const val KEY_EFFECTS_ENABLED = "setting:effects_enabled"
        private const val KEY_KEEP_ALIVE = "setting:keep_alive"
        private const val KEY_NOTIFICATION_SAFE_MODE = "setting:notification_safe_mode"
        private const val KEY_DSP_MODE = "setting:dsp_mode"
        private const val KEY_DSP_STRENGTH = "setting:dsp_strength"
        private const val KEY_SYSTEM_CAPTURE_DSP = "setting:system_capture_dsp"
        const val KEY_CATEGORY_AUTO_APPLY = "setting:cat_auto:"
        const val KEY_CATEGORY_PRESET = "setting:cat_preset:"
        private const val KEY_AUTO_GAIN = "setting:auto_gain"
        private const val KEY_MAX_TOTAL_BOOST = "setting:max_total_boost_tenths"
        private const val KEY_SOFT_START = "setting:soft_start"
        private const val KEY_SOFT_START_SECONDS = "setting:soft_start_seconds"
        private const val KEY_LAST_DEVICE = "last_device_id"
        private const val KEY_THEME_MODE = "appearance:theme_mode"
        private const val KEY_ACCENT_COLOR = "appearance:accent_color"
        private const val KEY_SIGNAL_CHAIN = "appearance:signal_chain"
        private const val KEY_ACTIVE_EQ_LABEL = "eq:active_label"
        private const val KEY_SELECTED_BRAND = "eq:selected_brand"
        private const val KEY_SELECTED_SPEAKER = "eq:selected_speaker"
        private const val KEY_THEME_MIGRATION_VERSION = "appearance:theme_migration_version"
        private const val KEY_GEAR_TYPE_MANUAL = "gear:type_manual"
        private const val KEY_GEAR_ASKED = "gear:asked_devices"
        private const val KEY_DEVICE_BRAND = "device:brand:"
        private const val KEY_CALIBRATION = "ai:calibration_result"
        private const val KEY_AI_TARGET = "ai:target"
        private const val KEY_AI_STRENGTH = "ai:strength"
        private const val KEY_LEARN_HABITS = "learn:enabled"
        private const val KEY_LEARN_RETENTION = "learn:retention_days"
        private const val KEY_BACKGROUND_MODE = "background:mode"
        private const val KEY_SMART_IDLE_MINUTES = "background:smart_idle_minutes"
        private const val KEY_BACKGROUND_MIGRATION_VERSION = "background:migration_version"
        private const val BACKGROUND_MIGRATION_VERSION = 1
        const val DEFAULT_ACCENT = 0xFF007C70.toInt()
        const val AMLA_GREEN = 0xFF4C9A2A.toInt()
        const val AMLA_PURPLE = 0xFF6D4BC4.toInt()
        private const val THEME_MIGRATION_VERSION = 1
    }
}
