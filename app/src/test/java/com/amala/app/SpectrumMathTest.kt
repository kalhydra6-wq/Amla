package com.amala.app

import com.amala.app.model.SpectrumMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpectrumMathTest {

    private fun syntheticFft(peakBin: Int, size: Int = 1024): ByteArray {
        val byteArray = ByteArray(size)
        // Packed format: real/imag pairs from index 2 onwards.
        if (peakBin in 1 until size / 2) {
            val i = peakBin * 2
            if (i + 1 < size) {
                byteArray[i] = 100
                byteArray[i + 1] = 0
            }
        }
        return byteArray
    }

    @Test
    fun `sine lands in the expected band`() {
        val sampleRate = 44_100
        val binHz = sampleRate.toFloat() / 1024f // magnitude count handling in code uses n*2-2; use approximate.
        val bins = SpectrumMath.fftMagnitudes(syntheticFft(200))
        val levels = SpectrumMath.bandLevelsDb(bins, sampleRate)
        // 200th bin ~ 8.6 kHz -> Treble band (index 5).
        var best = 0
        for (i in levels.indices) if (levels[i] > levels[best]) best = i
        assertTrue("best=$best rate=$binHz", best == 5 || best == 4)
    }

    @Test
    fun `flat noise gives near flat relative bands`() {
        val bins = FloatArray(513) { 10f }
        val levels = SpectrumMath.bandLevelsDb(bins, 44_100)
        val relative = SpectrumMath.relativeBands(levels)
        relative.forEach { assertTrue(kotlin.math.abs(it) < 0.01f) }
    }

    @Test
    fun `ema converges toward target`() {
        var value = 0f
        repeat(200) { value = SpectrumMath.ema(value, 10f, 0.1f, 2f) }
        assertEquals(10f, value, 0.2f)
    }

    @Test
    fun `silence and clipping detection`() {
        val silence = ByteArray(256)
        val levels = SpectrumMath.bandLevelsDb(SpectrumMath.fftMagnitudes(silence), 44_100)
        assertTrue(levels.all { it <= SpectrumMath.MIN_DB + 1f })
        val flat = ByteArray(256) { 100 }
        assertTrue(SpectrumMath.isClippingFlat(SpectrumMath.fftMagnitudes(flat)))
    }
}
