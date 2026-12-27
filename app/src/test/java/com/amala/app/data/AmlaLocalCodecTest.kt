package com.amala.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmlaLocalCodecTest {

    @Test
    fun fieldsRoundTripWithSpecialCharacters() {
        val encoded = AmlaLocalCodec.encodeFields("id|1", "OnePlus Buds Pro | left", "a\nb")
        val decoded = AmlaLocalCodec.decodeFields(encoded, 3)
        assertEquals(listOf("id|1", "OnePlus Buds Pro | left", "a\nb"), decoded)
        assertNull(AmlaLocalCodec.decodeFields(encoded, 4))
    }

    @Test
    fun linesRoundTrip() {
        val lines = listOf("first", "second", "third")
        assertEquals(lines, AmlaLocalCodec.decodeLines(AmlaLocalCodec.encodeLines(lines)))
    }
}
