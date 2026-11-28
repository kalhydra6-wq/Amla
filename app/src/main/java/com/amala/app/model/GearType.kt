package com.amala.app.model

/** Type of audio gear in the Gear Locker. */
enum class GearType(val key: String) {
    IEM("IEM"),
    EARBUDS("Earbuds"),
    OVER_EAR("Over-ear"),
    SPEAKER("Speaker"),
    DAC("DAC"),
    OTHER("Other");

    companion object {
        fun fromKey(key: String?): GearType = entries.firstOrNull { it.key == key } ?: OTHER

        /** A sensible first guess from the Android output device family. Never applied silently. */
        fun suggest(category: DeviceCategory?): GearType = when (category) {
            DeviceCategory.BLUETOOTH -> EARBUDS
            DeviceCategory.USB_DAC -> DAC
            DeviceCategory.WIRED -> IEM
            DeviceCategory.SPEAKER -> SPEAKER
            DeviceCategory.OTHER, null -> OTHER
        }
    }
}
