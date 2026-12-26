package com.amala.app.model

/** Brand tags for audio gear. Names only — no measurements, logos or bundled tuning data. */
object AudioBrands {
    val all = listOf(
        "Samsung", "boAt", "OnePlus",
        "JBL", "Pioneer", "Ahuja", "Sony", "Sennheiser", "Bose", "AKG",
        "Beyerdynamic", "Shure", "Audio-Technica", "Fostex", "Hifiman",
        "Audeze", "Moondrop", "1MORE", "Etymotic", "Westone", "Final",
        "Skullcandy", "Beats", "Other",
    )

    const val NONE = "Not set"

    /**
     * Generic, rough family mapping only. NOT a measurement of any product.
     * Used as a starting point the user can preview and change freely.
     */
    fun suggestedPreset(brand: String?): Preset = when (brand) {
        "JBL", "Skullcandy", "Beats", "Audeze", "boAt", "OnePlus" -> Preset.BASS_BOOST
        "Samsung" -> Preset.POP
        "Pioneer", "Fostex" -> Preset.ROCK
        "Ahuja", "AKG", "Shure", "Etymotic" -> Preset.VOCAL
        "Sony", "1MORE" -> Preset.POP
        "Sennheiser", "Hifiman" -> Preset.CLASSICAL
        "Bose", "Moondrop", "Final" -> Preset.ACOUSTIC
        "Beyerdynamic" -> Preset.TREBLE
        "Audio-Technica", "Westone" -> Preset.JAZZ
        else -> Preset.FLAT
    }
}
