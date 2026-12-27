package com.amala.app.data

import android.content.Context
import com.amala.app.model.EqualizerProfile
import java.util.UUID

data class CustomPreset(
    val id: String,
    val name: String,
    val profile: EqualizerProfile,
)

/** Permanent, local-only storage for user-created EQ presets. */
class CustomPresetStore(context: Context) {
    private val store = SharedPreferencesStore(context, "amla_custom_presets")
    private val prefs = AmlaPreferences(SharedPreferencesStore(context))

    fun all(): List<CustomPreset> = AmlaLocalCodec.decodeLines(
        store.getString(KEY_PRESETS, "").orEmpty(),
    ).mapNotNull { line ->
        val f = AmlaLocalCodec.decodeFields(line, 3) ?: return@mapNotNull null
        val profile = prefs.decodeProfile(f[2]) ?: return@mapNotNull null
        CustomPreset(id = f[0], name = f[1], profile = profile)
    }.sortedBy { it.name.lowercase() }

    fun get(id: String): CustomPreset? = all().firstOrNull { it.id == id }

    /** Creates a new preset when [preset.id] is blank, otherwise updates it. */
    fun save(preset: CustomPreset): CustomPreset {
        val entry = preset.copy(
            id = preset.id.ifBlank { UUID.randomUUID().toString() },
            name = preset.name.trim().take(40).ifBlank { "My EQ" },
        )
        val others = all().filterNot { it.id == entry.id }
        write(others + entry)
        return entry
    }

    fun rename(id: String, newName: String): Boolean {
        val existing = get(id) ?: return false
        save(existing.copy(name = newName))
        return true
    }

    fun delete(id: String): Boolean {
        val current = all()
        val remaining = current.filterNot { it.id == id }
        if (remaining.size == current.size) return false
        write(remaining)
        return true
    }

    fun replaceAll(presets: List<CustomPreset>) = write(presets)

    private fun write(presets: List<CustomPreset>) {
        val lines = presets.map { preset ->
            AmlaLocalCodec.encodeFields(
                preset.id,
                preset.name,
                prefs.encodeProfile(preset.profile),
            )
        }
        store.putString(KEY_PRESETS, AmlaLocalCodec.encodeLines(lines))
    }

    companion object {
        private const val KEY_PRESETS = "custom_presets"
    }
}
