package com.amala.app.data

import android.content.Context
import android.content.Intent
import com.amala.app.model.HearingTest
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupSummary(
    val settings: Int,
    val customPresets: Int,
    val deviceProfiles: Int,
    val hearingResults: Int,
)

/**
 * Local export/import for all Amla settings, custom EQ presets, device-wise
 * profiles and hearing-test history. Import is merge-only: it never deletes
 * existing user data. No internet or cloud backup is used.
 */
class BackupRepository(context: Context) {
    private val mainStore = SharedPreferencesStore(context)
    private val customPresets = CustomPresetStore(context)
    private val deviceProfiles = DeviceProfileStore(context)
    private val hearingTests = HearingTestStore(context)
    private val prefs = AmlaPreferences(mainStore)
    private val externalDir = context.getExternalFilesDir(null)

    fun exportText(): String {
        val lines = mutableListOf(HEADER)
        mainStore.typedEntries().toSortedMap().forEach { (key, value) ->
            when (value) {
                is Boolean -> lines.add(AmlaLocalCodec.encodeFields("B", key, value.toString()))
                is Int -> lines.add(AmlaLocalCodec.encodeFields("I", key, value.toString()))
                else -> lines.add(AmlaLocalCodec.encodeFields("S", key, value.toString()))
            }
        }
        customPresets.all().forEach { preset ->
            lines.add(
                AmlaLocalCodec.encodeFields(
                    "P", preset.id, preset.name, prefs.encodeProfile(preset.profile),
                ),
            )
        }
        deviceProfiles.all().forEach { entry ->
            lines.add(
                AmlaLocalCodec.encodeFields(
                    "D", entry.deviceId, entry.displayName, entry.profileName,
                    entry.lastUsedMs.toString(), prefs.encodeProfile(entry.profile),
                ),
            )
        }
        hearingTests.all().forEach { result ->
            lines.add(
                AmlaLocalCodec.encodeFields(
                    "H", result.atMs.toString(),
                    bits(result.leftHeard), bits(result.rightHeard),
                ),
            )
        }
        return AmlaLocalCodec.encodeLines(lines)
    }

    /** Merge-only restore. Returns how many records were imported. */
    fun importText(raw: String): BackupSummary? {
        val lines = AmlaLocalCodec.decodeLines(raw)
        if (lines.firstOrNull() != HEADER) return null

        var settings = 0
        var presets = 0
        var devices = 0
        var hearing = 0
        val mergedCustom = customPresets.all().associateBy { it.id }.toMutableMap()
        val mergedDevices = deviceProfiles.all().associateBy { it.deviceId }.toMutableMap()
        val mergedHearing = hearingTests.all().associateBy { it.atMs }.toMutableMap()

        lines.drop(1).forEach { line ->
            val f = AmlaLocalCodec.decodeFields(line, 2) ?: return@forEach
            when (f[0]) {
                "B", "I", "S" -> {
                    val fields = AmlaLocalCodec.decodeFields(line, 3) ?: return@forEach
                    val key = fields[1]
                    if (key.isBlank()) return@forEach
                    when (f[0]) {
                        "B" -> mainStore.putBoolean(key, fields[2].toBooleanStrictOrFalse())
                        "I" -> fields[2].toIntOrNull()?.let { mainStore.putInt(key, it) }
                        else -> mainStore.putString(key, fields[2])
                    }
                    settings++
                }
                "P" -> {
                    val fields = AmlaLocalCodec.decodeFields(line, 4) ?: return@forEach
                    val profile = prefs.decodeProfile(fields[3]) ?: return@forEach
                    mergedCustom[fields[1]] = CustomPreset(fields[1], fields[2], profile)
                    presets++
                }
                "D" -> {
                    val fields = AmlaLocalCodec.decodeFields(line, 6) ?: return@forEach
                    val profile = prefs.decodeProfile(fields[5]) ?: return@forEach
                    mergedDevices[fields[1]] = DeviceProfileEntry(
                        deviceId = fields[1],
                        displayName = fields[2],
                        profileName = fields[3],
                        lastUsedMs = fields[4].toLongOrNull() ?: 0L,
                        profile = profile,
                    )
                    devices++
                }
                "H" -> {
                    val fields = AmlaLocalCodec.decodeFields(line, 4) ?: return@forEach
                    val at = fields[1].toLongOrNull() ?: return@forEach
                    val left = parseBits(fields[2]) ?: return@forEach
                    val right = parseBits(fields[3]) ?: return@forEach
                    mergedHearing[at] = HearingTest.Result(at, left, right)
                    hearing++
                }
            }
        }
        customPresets.replaceAll(mergedCustom.values.toList())
        deviceProfiles.replaceAll(mergedDevices.values.toList())
        hearingTests.replaceAll(mergedHearing.values.toList())
        return BackupSummary(settings, presets, devices, hearing)
    }

    fun saveLocalCopy(): File? {
        val dir = externalDir ?: return null
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val file = File(dir, "amla-backup-$stamp.txt")
        return runCatching {
            file.writeText(exportText())
            file
        }.getOrNull()
    }

    fun shareIntent(text: String): Intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Amla local backup")
        putExtra(Intent.EXTRA_TEXT, text)
    }

    private fun bits(values: List<Boolean>): String =
        values.joinToString("") { if (it) "1" else "0" }

    private fun parseBits(raw: String): List<Boolean>? {
        if (raw.length != HearingTest.FREQUENCIES_HZ.size || raw.any { it != '0' && it != '1' }) return null
        return raw.map { it == '1' }
    }

    private fun String.toBooleanStrictOrFalse(): Boolean = equals("true", ignoreCase = true)

    companion object {
        const val HEADER = "AMLA_BACKUP_V1"
    }
}
