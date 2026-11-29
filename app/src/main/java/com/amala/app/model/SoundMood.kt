package com.amala.app.model

/** A ready-made, friendly sound mood built from existing EQ presets + effects. */
data class SoundMood(
    val key: String,
    val preset: Preset,
    val bassBoost: Int,
    val virtualizer: Int,
    val loudness: Int,
    val reverb: Int,
    val colorHex: Long,
)

object SoundMoods {
    val all = listOf(
        SoundMood("chai_time", Preset.ACOUSTIC, 250, 150, 150, 2, 0xFFB4703A),
        SoundMood("raat_drive", Preset.BASS_BOOST, 650, 300, 250, 0, 0xFF2F4A8A),
        SoundMood("gym_beast", Preset.ROCK, 800, 100, 350, 0, 0xFFD23B2A),
        SoundMood("baarish", Preset.JAZZ, 300, 350, 100, 4, 0xFF4A7FA5),
        SoundMood("padhai_focus", Preset.PODCAST, 100, 50, 120, 0, 0xFF4C9A2A),
        SoundMood("mehfil", Preset.POP, 550, 450, 300, 3, 0xFFC2185B),
        SoundMood("bhajan_shanti", Preset.CLASSICAL, 150, 250, 80, 5, 0xFF8A6BB0),
        SoundMood("desi_dance", Preset.ELECTRONIC, 700, 400, 320, 2, 0xFFE64A19),
        SoundMood("gazal_e_sham", Preset.VOCAL, 120, 300, 100, 5, 0xFF6D4C41),
        SoundMood("lofi_chill", Preset.JAZZ, 350, 400, 120, 4, 0xFF546E7A),
        SoundMood("cricket_match", Preset.ROCK, 500, 200, 280, 0, 0xFF1B5E20),
        SoundMood("shadi_biyah", Preset.POP, 600, 500, 350, 4, 0xFFAD1457),
        SoundMood("gym_warmup", Preset.ACOUSTIC, 300, 150, 180, 1, 0xFF00838F),
        SoundMood("podcast_desi", Preset.PODCAST, 80, 40, 160, 0, 0xFF4527A0),
        SoundMood("sleep_easy", Preset.CLASSICAL, 60, 200, 60, 5, 0xFF283593),
    )
}
