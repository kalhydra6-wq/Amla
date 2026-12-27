package com.amala.app.data

import java.util.Base64

/**
 * Small local-only encoding helper for saved presets, device metadata, backup
 * files and hearing-test results. Uses java.util.Base64 (API 26+, minSdk 26),
 * so no network permission, cloud service or extra dependency is needed.
 */
object AmlaLocalCodec {
    private const val SEP = '|'
    private const val LINE_SEP = '\n'

    fun encodeFields(vararg fields: String): String =
        fields.joinToString(SEP.toString()) { encode(it) }

    fun decodeFields(line: String, expected: Int): List<String>? {
        val parts = line.split(SEP)
        if (parts.size < expected) return null
        return runCatching { parts.take(expected).map(::decode) }.getOrNull()
    }

    fun encodeLines(lines: List<String>): String = lines.joinToString(LINE_SEP.toString())

    fun decodeLines(raw: String): List<String> =
        raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()

    fun encode(value: String): String =
        Base64.getEncoder().encodeToString(value.toByteArray(Charsets.UTF_8))

    fun decode(value: String): String =
        String(Base64.getDecoder().decode(value), Charsets.UTF_8)
}
