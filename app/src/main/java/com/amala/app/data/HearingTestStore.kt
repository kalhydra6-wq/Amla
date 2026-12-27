package com.amala.app.data

import android.content.Context
import com.amala.app.model.HearingTest

/** Local history of informal hearing screening results (newest first). */
class HearingTestStore(context: Context) {
    private val store = SharedPreferencesStore(context, "amla_hearing_tests")

    fun all(): List<HearingTest.Result> = AmlaLocalCodec.decodeLines(
        store.getString(KEY_RESULTS, "").orEmpty(),
    ).mapNotNull { line ->
        val f = AmlaLocalCodec.decodeFields(line, 3) ?: return@mapNotNull null
        val at = f[0].toLongOrNull() ?: return@mapNotNull null
        val left = parseBits(f[1]) ?: return@mapNotNull null
        val right = parseBits(f[2]) ?: return@mapNotNull null
        HearingTest.Result(atMs = at, leftHeard = left, rightHeard = right)
    }.sortedByDescending { it.atMs }

    fun save(result: HearingTest.Result) {
        val lines = (listOf(result) + all()).take(MAX_RESULTS).map { item ->
            AmlaLocalCodec.encodeFields(
                item.atMs.toString(),
                bits(item.leftHeard),
                bits(item.rightHeard),
            )
        }
        store.putString(KEY_RESULTS, AmlaLocalCodec.encodeLines(lines))
    }

    fun replaceAll(results: List<HearingTest.Result>) {
        val lines = results.sortedByDescending { it.atMs }.take(MAX_RESULTS).map { item ->
            AmlaLocalCodec.encodeFields(
                item.atMs.toString(),
                bits(item.leftHeard),
                bits(item.rightHeard),
            )
        }
        store.putString(KEY_RESULTS, AmlaLocalCodec.encodeLines(lines))
    }

    fun clear() = store.remove(KEY_RESULTS)

    private fun bits(values: List<Boolean>): String =
        values.joinToString("") { if (it) "1" else "0" }

    private fun parseBits(raw: String): List<Boolean>? {
        if (raw.length != HearingTest.FREQUENCIES_HZ.size || raw.any { it != '0' && it != '1' }) return null
        return raw.map { it == '1' }
    }

    companion object {
        private const val KEY_RESULTS = "results"
        private const val MAX_RESULTS = 20
    }
}
