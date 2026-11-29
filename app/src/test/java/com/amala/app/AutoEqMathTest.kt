package com.amala.app

import com.amala.app.model.AutoEqMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqMathTest {

    @Test
    fun `unknown calibration disables correction`() {
        val result = AutoEqMath.desiredOffsets(
            FloatArray(7) { 4f }, AutoEqMath.target("WARM"), 1f, "UNKNOWN", null, 4f,
        )
        assertTrue(result.all { it == 0f })
    }

    @Test
    fun `post calibration subtracts applied gain`() {
        val relative = FloatArray(7) { 0f }
        val applied = FloatArray(7) { 3f }
        val pre = AutoEqMath.desiredOffsets(relative, AutoEqMath.target("BALANCED"), 1f, "PRE", applied, 4f)
        val post = AutoEqMath.desiredOffsets(relative, AutoEqMath.target("BALANCED"), 1f, "POST", applied, 4f)
        assertTrue(pre.all { it == 0f })
        assertTrue(post.all { it > 0f })
    }

    @Test
    fun `hysteresis ignores tiny changes and rate limit applies`() {
        val current = FloatArray(7)
        val desired = FloatArray(7) { 0.4f }
        assertTrue(AutoEqMath.stepOffsets(current, desired, 0.5f).all { it == 0f })
        val big = FloatArray(7) { 3f }
        val stepped = AutoEqMath.stepOffsets(current, big, 0.5f)
        assertTrue(stepped.all { it == 0.5f })
    }

    @Test
    fun `total offset is capped to six dB`() {
        val offsets = FloatArray(7) { 4f }
        assertEquals(6f, AutoEqMath.totalOffsetDb(offsets), 0.001f)
    }
}
