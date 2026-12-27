package com.amala.app.data

import android.content.Context
import com.amala.app.model.EqualizerProfile

data class DeviceProfileEntry(
    val deviceId: String,
    val displayName: String,
    val profileName: String,
    val lastUsedMs: Long = 0L,
    val profile: EqualizerProfile,
)

/**
 * Device-wise EQ profile registry (feature 9). Every connected output gets its
 * own independently stored profile keyed by device ID, so connecting one device
 * never overwrites another's settings. Also keeps a human-readable profile name
 * and last-used timestamp for rename / duplicate / delete actions.
 */
class DeviceProfileStore(context: Context) {
    private val store = SharedPreferencesStore(context, "amla_device_profiles")
    private val preferences = AmlaPreferences(SharedPreferencesStore(context))

    fun all(): List<DeviceProfileEntry> {
        val entries = AmlaLocalCodec.decodeLines(store.getString(KEY_ENTRIES, "").orEmpty())
            .mapNotNull { line ->
                val f = AmlaLocalCodec.decodeFields(line, 5) ?: return@mapNotNull null
                val profile = preferences.decodeProfile(f[4]) ?: return@mapNotNull null
                DeviceProfileEntry(
                    deviceId = f[0],
                    displayName = f[1],
                    profileName = f[2],
                    lastUsedMs = f[3].toLongOrNull() ?: 0L,
                    profile = profile,
                )
            }.toMutableList()

        // Preserve per-device profiles saved by earlier versions.
        val known = entries.map { it.deviceId }.toSet()
        preferences.storedProfiles().forEach { (deviceId, profile) ->
            if (deviceId !in known) {
                entries += DeviceProfileEntry(
                    deviceId = deviceId,
                    displayName = prettyDeviceName(deviceId),
                    profileName = prettyDeviceName(deviceId),
                    lastUsedMs = 0L,
                    profile = profile,
                )
            }
        }
        return entries.sortedByDescending { it.lastUsedMs }
    }

    fun get(deviceId: String): DeviceProfileEntry? = all().firstOrNull { it.deviceId == deviceId }

    /** Saves an independent profile for [deviceId] and updates the auto-apply store. */
    fun save(
        deviceId: String,
        displayName: String,
        profileName: String,
        profile: EqualizerProfile,
        touched: Boolean = true,
    ): DeviceProfileEntry {
        val previous = get(deviceId)
        val entry = DeviceProfileEntry(
            deviceId = deviceId,
            displayName = displayName.ifBlank { prettyDeviceName(deviceId) },
            profileName = profileName.trim().take(40).ifBlank { displayName.ifBlank { "Device EQ" } },
            lastUsedMs = if (touched) System.currentTimeMillis() else (previous?.lastUsedMs ?: 0L),
            profile = profile,
        )
        val others = all().filterNot { it.deviceId == deviceId }
        write(others + entry)
        preferences.saveProfile(deviceId, profile)
        return entry
    }

    fun markUsed(deviceId: String) {
        val entry = get(deviceId) ?: return
        save(
            deviceId,
            entry.displayName,
            entry.profileName,
            entry.profile,
            touched = true,
        )
    }

    fun rename(deviceId: String, newName: String): Boolean {
        val entry = get(deviceId) ?: return false
        save(deviceId, entry.displayName, newName, entry.profile, touched = false)
        return true
    }

    /** Copies a device's profile onto another device ID without touching the source. */
    fun duplicate(fromDeviceId: String, toDeviceId: String, displayName: String): DeviceProfileEntry? {
        val source = get(fromDeviceId) ?: return null
        return save(
            deviceId = toDeviceId,
            displayName = displayName,
            profileName = "${source.profileName} copy",
            profile = source.profile,
        )
    }

    fun delete(deviceId: String): Boolean {
        val current = all()
        if (current.none { it.deviceId == deviceId }) return false
        write(current.filterNot { it.deviceId == deviceId })
        preferences.deleteProfile(deviceId)
        return true
    }

    fun replaceAll(entries: List<DeviceProfileEntry>) {
        write(entries)
        entries.forEach { preferences.saveProfile(it.deviceId, it.profile) }
    }

    private fun write(entries: List<DeviceProfileEntry>) {
        val lines = entries.map { entry ->
            AmlaLocalCodec.encodeFields(
                entry.deviceId,
                entry.displayName,
                entry.profileName,
                entry.lastUsedMs.toString(),
                preferences.encodeProfile(entry.profile),
            )
        }
        store.putString(KEY_ENTRIES, AmlaLocalCodec.encodeLines(lines))
    }

    companion object {
        private const val KEY_ENTRIES = "device_profiles"

        fun prettyDeviceName(deviceId: String): String =
            deviceId.substringAfter(':', deviceId)
                .replace('_', ' ')
                .trim()
                .ifBlank { deviceId }
    }
}
