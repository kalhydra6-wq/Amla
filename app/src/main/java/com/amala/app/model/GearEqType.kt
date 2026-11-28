package com.amala.app.model

/**
 * Starting-point EQ curves for common gear types. These are gentle generic
 * starting points, not measurements of any specific product.
 */
enum class GearEqType(
    val bandsDb: List<Int>,
    val preampDb: Int,
) {
    IEM(listOf(1, 0, 0, 1, -1), -2),
    EARBUDS(listOf(4, 1, 0, 1, 0), -3),
    TWS(listOf(3, 1, 0, 1, -1), -3),
    PHONE_SPEAKER(listOf(-6, -1, 1, 2, 0), -2),
    SMALL_BT_SPEAKER(listOf(-2, 0, 0, 1, 1), -2),
    LARGE_SPEAKER(listOf(1, 0, 0, 0, 1), -1),
    OVER_EAR(listOf(0, 0, 0, 0, 0), 0),
    OTHER(listOf(0, 0, 0, 0, 0), 0);

    companion object {
        fun fromKey(key: String?): GearEqType = entries.firstOrNull { it.name == key } ?: OTHER

        /** Suggested from the Android output family; the user can always change it. */
        fun suggest(category: DeviceCategory?): GearEqType = when (category) {
            DeviceCategory.WIRED -> IEM
            DeviceCategory.BLUETOOTH -> TWS
            DeviceCategory.USB_DAC -> OVER_EAR
            DeviceCategory.SPEAKER -> PHONE_SPEAKER
            DeviceCategory.OTHER, null -> OTHER
        }
    }
}
