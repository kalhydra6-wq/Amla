package com.amala.app.model

import android.media.AudioDeviceInfo
import android.os.Build

/** Fine-grained kind used by Device-wise EQ Profiles and device-specific settings. */
enum class DeviceKind {
    EARBUDS,
    HEADPHONES,
    BLUETOOTH_SPEAKER,
    USB_AUDIO,
    PHONE_SPEAKER,
    OTHER;

    val label: String
        get() = when (this) {
            EARBUDS -> "Earbuds"
            HEADPHONES -> "Headphones"
            BLUETOOTH_SPEAKER -> "Bluetooth speaker"
            USB_AUDIO -> "USB audio"
            PHONE_SPEAKER -> "Phone speaker"
            OTHER -> "Audio output"
        }
}

/** A physical output device discovered by Android's audio framework. */
data class AudioDevice(
    val id: String,
    val name: String,
    val category: DeviceCategory,
    val typeLabel: String,
    val address: String? = null,
    val sampleRates: List<Int> = emptyList(),
    val encodings: List<Int> = emptyList(),
    val channelCounts: List<Int> = emptyList(),
) {
    val displayName: String
        get() = name.ifBlank { category.displayName }
}

/**
 * Pure helpers for classifying, identifying and prioritizing output devices.
 * These functions contain no Android framework calls so they can be unit tested.
 */
object AudioDevices {

    /** Converts a framework device into an app model. Returns null for input devices. */
    fun fromInfo(info: AudioDeviceInfo): AudioDevice? {
        if (!info.isSink) return null

        val category = categoryFor(info.type)
        val name = info.productName?.toString()?.takeIf { it.isNotBlank() }
            ?: fallbackName(info.type, category)
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.address
        } else {
            null
        }

        return AudioDevice(
            id = makeId(category, address ?: name),
            name = name,
            category = category,
            typeLabel = typeLabel(info.type),
            address = address,
            sampleRates = runCatching { info.sampleRates.toList() }.getOrDefault(emptyList()),
            encodings = runCatching { info.encodings.toList() }.getOrDefault(emptyList()),
            channelCounts = runCatching { info.channelCounts.toList() }.getOrDefault(emptyList()),
        )
    }

    fun categoryFor(type: Int): DeviceCategory = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_BLE_BROADCAST -> DeviceCategory.BLUETOOTH

        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> DeviceCategory.USB_DAC

        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> DeviceCategory.WIRED

        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> DeviceCategory.SPEAKER

        else -> DeviceCategory.OTHER
    }

    fun typeLabel(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "LE Audio headset"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "LE Audio speaker"
        AudioDeviceInfo.TYPE_BLE_BROADCAST -> "LE Audio broadcast"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio device"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB accessory"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired headphones"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Built-in speaker"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> "Built-in speaker (safe)"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI output"
        AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI ARC"
        AudioDeviceInfo.TYPE_HDMI_EARC -> "HDMI eARC"
        AudioDeviceInfo.TYPE_DOCK -> "Dock output"
        AudioDeviceInfo.TYPE_DOCK_ANALOG -> "Analog dock output"
        AudioDeviceInfo.TYPE_LINE_ANALOG -> "Analog line out"
        AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Digital line out"
        AudioDeviceInfo.TYPE_AUX_LINE -> "Auxiliary line"
        AudioDeviceInfo.TYPE_TELEPHONY -> "Telephony"
        AudioDeviceInfo.TYPE_IP -> "Network audio"
        AudioDeviceInfo.TYPE_BUS -> "Bus output"
        AudioDeviceInfo.TYPE_HEARING_AID -> "Hearing aid"
        else -> "Audio output"
    }

    /** Removes duplicates and orders devices from most to least likely to be active. */
    fun normalize(devices: List<AudioDevice>): List<AudioDevice> =
        devices.distinctBy { it.id }.sortedBy { priority(it.category) }

    /**
     * Chooses the device Android is most likely routing audio to right now.
     * Built-in speakers are always present, so they are ranked last.
     */
    fun activeDevice(devices: List<AudioDevice>): AudioDevice? =
        normalize(devices).minByOrNull { priority(it.category) }

    fun priority(category: DeviceCategory): Int = when (category) {
        DeviceCategory.BLUETOOTH -> 0
        DeviceCategory.USB_DAC -> 1
        DeviceCategory.WIRED -> 2
        DeviceCategory.OTHER -> 3
        DeviceCategory.SPEAKER -> 4
    }

    /** Connected personal audio output (wireless earbuds, wired earphones, USB DAC).
     * Built-in speaker alone means no earphones/earbuds are connected. */
    fun personalAudioDevice(devices: List<AudioDevice>): AudioDevice? =
        activeDevice(devices)?.takeIf { it.category != DeviceCategory.SPEAKER }

    /** User-facing device kind, distinguishing Bluetooth earbuds from Bluetooth speakers. */
    fun deviceKind(device: AudioDevice): DeviceKind = when (device.category) {
        DeviceCategory.SPEAKER -> DeviceKind.PHONE_SPEAKER
        DeviceCategory.USB_DAC -> DeviceKind.USB_AUDIO
        DeviceCategory.WIRED -> DeviceKind.HEADPHONES
        DeviceCategory.BLUETOOTH -> if (isBluetoothSpeaker(device)) {
            DeviceKind.BLUETOOTH_SPEAKER
        } else {
            DeviceKind.EARBUDS
        }
        DeviceCategory.OTHER -> DeviceKind.OTHER
    }

    fun categorySettingFor(device: AudioDevice): AudioCategorySetting = when (deviceKind(device)) {
        DeviceKind.EARBUDS -> AudioCategorySetting.EARBUDS
        DeviceKind.HEADPHONES -> AudioCategorySetting.HEADPHONES
        DeviceKind.BLUETOOTH_SPEAKER -> AudioCategorySetting.BLUETOOTH_SPEAKER
        DeviceKind.USB_AUDIO -> AudioCategorySetting.USB_AUDIO
        DeviceKind.PHONE_SPEAKER -> AudioCategorySetting.PHONE_SPEAKER
        DeviceKind.OTHER -> AudioCategorySetting.OTHER
    }

    /** Name-based heuristic; Android exposes both earbuds and speakers as BLUETOOTH. */
    fun isBluetoothSpeaker(device: AudioDevice): Boolean {
        val text = "${device.name} ${device.typeLabel}".lowercase()
        return listOf(
            "speaker", "sound", "boom", "jbl", "soundcore", "marshall", "sonos",
            "bose", "harman", "party", "echo", "homepod", "free", "you ",
        ).any { it in text }
    }

    /** Compact label for the notification's Earbuds section, where every kind of
     * personal audio gear (wired earphones, USB headset, Bluetooth buds) is shown. */
    fun notificationGearLabel(device: AudioDevice): String = when (device.category) {
        DeviceCategory.WIRED -> when (device.typeLabel) {
            "Wired headset" -> "Wired headset"
            "Wired headphones" -> "Wired earphone"
            else -> "Wired audio"
        }
        DeviceCategory.USB_DAC -> if (device.typeLabel == "USB headset") {
            "USB headset"
        } else {
            "USB audio"
        }
        DeviceCategory.BLUETOOTH -> device.name.takeIf {
            it.isNotBlank() && !it.startsWith("Bluetooth ")
        } ?: "Bluetooth"
        DeviceCategory.OTHER -> device.typeLabel
        DeviceCategory.SPEAKER -> "Speaker"
    }

    fun makeId(category: DeviceCategory, key: String): String {
        val slug = key.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(64)
            .ifEmpty { "default" }
        return "${category.name}:$slug"
    }

    private fun fallbackName(type: Int, category: DeviceCategory): String =
        typeLabel(type).takeIf { it != "Audio output" } ?: category.displayName
}
