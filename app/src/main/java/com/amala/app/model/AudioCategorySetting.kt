package com.amala.app.model

/** Independent audio settings buckets shown in Settings > Device audio. */
enum class AudioCategorySetting(val key: String, val label: String) {
    EARBUDS("earbuds", "Earbuds"),
    HEADPHONES("headphones", "Headphones"),
    BLUETOOTH_SPEAKER("bt_speaker", "Bluetooth speaker"),
    PHONE_SPEAKER("phone_speaker", "Phone speaker"),
    USB_AUDIO("usb_audio", "USB audio"),
    OTHER("other", "Other output");

    companion object {
        fun fromKey(key: String?): AudioCategorySetting =
            entries.firstOrNull { it.key == key } ?: OTHER
    }
}
