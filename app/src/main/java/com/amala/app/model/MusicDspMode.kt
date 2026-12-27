package com.amala.app.model

/** Genuine processing modes of the native multiband music DSP engine. */
enum class MusicDspMode(
    val key: String,
    val label: String,
    val description: String,
) {
    NATURAL(
        "NATURAL",
        "Natural",
        "Balanced, clean enhancement: gentle bass lift, vocal presence, natural stereo width.",
    ),
    POWERFUL(
        "POWERFUL",
        "Powerful",
        "Stronger dynamic bass, kick punch and wider stereo image with controlled peak limiting.",
    ),
    STUDIO(
        "STUDIO",
        "Studio",
        "Controlled low end, clearer details and accurate, restrained tonal balance.",
    );

    companion object {
        fun fromKey(key: String?): MusicDspMode = entries.firstOrNull { it.key == key } ?: NATURAL
    }
}
