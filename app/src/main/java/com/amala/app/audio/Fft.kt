package com.amala.app.audio

import kotlin.math.cos
import kotlin.math.sin

/** Small in-place radix-2 FFT. No dependencies, no audio storage. */
object Fft {

    fun transform(real: FloatArray, imag: FloatArray) {
        require(real.size == imag.size) { "real and imag must match" }
        val n = real.size
        require(n > 0 && n and (n - 1) == 0) { "FFT size must be a power of two" }

        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                real[i] = real[j].also { real[j] = real[i] }
                imag[i] = imag[j].also { imag[j] = imag[i] }
            }
        }

        var len = 2
        while (len <= n) {
            val angle = -2.0 * Math.PI / len
            val wLenReal = cos(angle).toFloat()
            val wLenImag = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var wReal = 1f
                var wImag = 0f
                for (k in 0 until len / 2) {
                    val uReal = real[i + k]
                    val uImag = imag[i + k]
                    val vReal = real[i + k + len / 2] * wReal - imag[i + k + len / 2] * wImag
                    val vImag = real[i + k + len / 2] * wImag + imag[i + k + len / 2] * wReal
                    real[i + k] = uReal + vReal
                    imag[i + k] = uImag + vImag
                    real[i + k + len / 2] = uReal - vReal
                    imag[i + k + len / 2] = uImag - vImag
                    val nextReal = wReal * wLenReal - wImag * wLenImag
                    wImag = wReal * wLenImag + wImag * wLenReal
                    wReal = nextReal
                }
                i += len
            }
            len *= 2
        }
    }

    fun magnitudes(real: FloatArray, imag: FloatArray): FloatArray =
        FloatArray(real.size / 2 + 1) { k -> kotlin.math.hypot(real[k], imag[k]) }
}
