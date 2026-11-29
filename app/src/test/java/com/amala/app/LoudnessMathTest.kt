package com.amala.app

import com.amala.app.model.LoudnessMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class LoudnessMathTest {

    @Test
    fun `full scale sine estimates around zero LU`() {
        val samples = ShortArray(1000) { Short.MAX_VALUE }
        val lufs = LoudnessMath.estimatedLufs(LoudnessMath.rms(samples))
        assertTrue(lufs != null)
        assertEquals(0f, lufs!!, 0.5f)
    }

    @Test
    fun `silence and invalid values return null`() {
        assertEquals(null, LoudnessMath.estimatedLufs(0f))
        assertEquals(null, LoudnessMath.estimatedLufs(Float.NaN))
    }

    @Test
    fun `gain is clamped to safe range`() {
        assertEquals(15f, LoudnessMath.gainForTarget(-14f, -40f))
        assertEquals(-15f, LoudnessMath.gainForTarget(-14f, 20f))
        assertEquals(0f, LoudnessMath.gainForTarget(-14f, -14f))
    }

    @Test
    fun `db conversion is symmetric`() {
        assertEquals(1f, LoudnessMath.dbToLinear(0f), 0.001f)
        assertEquals(2f, LoudnessMath.dbToLinear(6.0206f), 0.01f)
    }
}
