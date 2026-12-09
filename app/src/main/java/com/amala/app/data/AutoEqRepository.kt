package com.amala.app.data

import android.content.Context
import org.json.JSONArray

/** Offline AutoEQ database bundled in assets — no download, no account, no internet. */
object AutoEqRepository {

    data class Entry(
        val name: String,
        val source: String,
        val type: String,
        val rig: String,
        val path: String,
    )

    data class Band(val frequencyHz: Float, val gainDb: Float, val q: Float, val enabled: Boolean)

    data class Detail(val preampDb: Float, val bands: List<Band>)

    @Volatile
    private var cachedIndex: List<Entry>? = null

    fun index(context: Context): List<Entry> {
        cachedIndex?.let { return it }
        val raw = context.assets.open("autoeq/index.json").bufferedReader().use { it.readText() }
        val array = JSONArray(raw)
        val result = (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val path = o.optString("p")
            if (path.isBlank()) return@mapNotNull null
            Entry(
                name = o.optString("n"),
                source = o.optString("s"),
                type = o.optString("t"),
                rig = o.optString("r"),
                path = path,
            )
        }
        cachedIndex = result
        return result
    }

    fun detail(context: Context, path: String): Detail? {
        val raw = runCatching {
            context.assets.open("autoeq/profiles/$path").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null

        var preamp = 0f
        val bands = mutableListOf<Band>()
        val preampRegex = Regex("""Preamp:\s*(-?[0-9]+(?:\.[0-9]+)?)\s*dB""", RegexOption.IGNORE_CASE)
        val filterRegex = Regex(
            """Filter\s+\d+:\s*(ON|OFF)\s+\S+\s+Fc\s+([0-9]+(?:\.[0-9]+)?)\s+Hz\s+Gain\s+(-?[0-9]+(?:\.[0-9]+)?)\s+dB\s+Q\s+([0-9]+(?:\.[0-9]+)?)""",
            RegexOption.IGNORE_CASE,
        )
        raw.lineSequence().forEach { line ->
            preampRegex.find(line)?.let { preamp = it.groupValues[1].toFloat() }
            filterRegex.find(line)?.let { m ->
                bands.add(
                    Band(
                        frequencyHz = m.groupValues[2].toFloat(),
                        gainDb = m.groupValues[3].toFloat(),
                        q = m.groupValues[4].toFloat(),
                        enabled = m.groupValues[1].equals("ON", ignoreCase = true),
                    ),
                )
            }
        }
        if (bands.isEmpty()) return null
        return Detail(preamp.coerceIn(-12f, 6f), bands.sortedBy { it.frequencyHz })
    }
}
