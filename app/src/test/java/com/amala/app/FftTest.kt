package com.amala.app

import com.amala.app.audio.Fft
import com.amala.app.model.SpectrumMath
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class FftTest {

    @Test
    fun `sine wave peaks at expected bin`() {
        val size = 4096
        val sampleRate = 48_000
        val frequency = 1_000f
        val real = FloatArray(size)
        val imag = FloatArray(size)
        for (i in 0 until size) {
            val window = 0.5 - 0.5 * kotlin.math.cos(2.0 * Math.PI * i / (size - 1))
            real[i] = (kotlin.math.sin(2.0 * Math.PI * frequency * i / sampleRate) * window).toFloat()
        }
        Fft.transform(real, imag)
        val magnitudes = Fft.magnitudes(real, imag)
        var peak = 0
        for (i in magnitudes.indices) if (magnitudes[i] > magnitudes[peak]) peak = i
        val expected = (frequency * size / sampleRate).roundToInt()
        assertTrue("peak=$peak expected=$expected", kotlin.math.abs(peak - expected) <= 2)
    }

    @Test
    fun `silence magnitudes are zero and bands freeze`() {
        val real = FloatArray(1024)
        val imag = FloatArray(1024)
        Fft.transform(real, imag)
        val magnitudes = Fft.magnitudes(real, imag)
        assertTrue(magnitudes.all { it == 0f })
        val levels = SpectrumMath.bandLevelsDb(magnitudes, 48_000)
        assertTrue(levels.all { it <= SpectrumMath.MIN_DB })
    }
}
