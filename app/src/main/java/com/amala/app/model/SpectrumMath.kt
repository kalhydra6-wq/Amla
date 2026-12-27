package com.amala.app.model

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** Pure spectrum helpers for the Amla AI tab. No Android dependencies. */
object SpectrumMath {

    /** Log-spaced 0..1 bins for the live visualizer (bars, circular, particles). */
    fun normalizedBins(
        magnitudes: FloatArray,
        sampleRateHz: Int,
        count: Int = 48,
        floor: Float = 24f,
    ): FloatArray {
        if (magnitudes.isEmpty() || sampleRateHz <= 0) return FloatArray(count)
        val nyquist = sampleRateHz / 2f
        val binHz = sampleRateHz / (magnitudes.size * 2f)
        val reference = max(floor, magnitudes.maxOrNull() ?: floor)
        return FloatArray(count) { i ->
            val loHz = 40f * (nyquist / 40f).pow(i.toFloat() / count)
            val hiHz = 40f * (nyquist / 40f).pow((i + 1).toFloat() / count)
            val lo = (loHz / binHz).toInt().coerceIn(0, magnitudes.lastIndex)
            val hi = (hiHz / binHz).toInt().coerceIn(lo, magnitudes.lastIndex)
            var peak = 0f
            for (j in lo..hi) peak = max(peak, magnitudes[j])
            (peak / reference).coerceIn(0f, 1f)
        }
    }

    val bandNames = listOf("Sub", "Bass", "Low-mid", "Mid", "Presence", "Treble", "Air")
    val bandEdges = listOf(
        20f to 60f,
        60f to 250f,
        250f to 500f,
        500f to 2_000f,
        2_000f to 5_000f,
        5_000f to 10_000f,
        10_000f to 16_000f,
    )

    /** Converts Visualizer's packed FFT bytes into magnitudes (n/2 + 1 points). */
    fun fftMagnitudes(fft: ByteArray): FloatArray {
        val n = fft.size
        if (n < 4) return FloatArray(1) { 0f }
        val magnitudes = FloatArray(n / 2 + 1)
        magnitudes[0] = abs(fft[0].toInt()).toFloat()
        magnitudes[n / 2] = abs(fft[1].toInt()).toFloat()
        for (k in 1 until n / 2) {
            val i = k * 2
            magnitudes[k] = hypot(fft[i].toInt().toFloat(), fft[i + 1].toInt().toFloat())
        }
        return magnitudes
    }

    /** Power-averaged band levels in dB. */
    fun bandLevelsDb(magnitudes: FloatArray, sampleRateHz: Int): FloatArray {
        if (sampleRateHz <= 0 || magnitudes.size < 2) return FloatArray(bandEdges.size) { MIN_DB }
        val binHz = sampleRateHz.toFloat() / (magnitudes.size * 2 - 2).coerceAtLeast(1)
        return FloatArray(bandEdges.size) { band ->
            val (lo, hi) = bandEdges[band]
            var sum = 0.0
            var count = 0
            for (k in magnitudes.indices) {
                val freq = k * binHz
                if (freq in lo..<hi) {
                    val power = magnitudes[k].toDouble() * magnitudes[k]
                    sum += power
                    count++
                }
            }
            if (count == 0 || sum <= 0.0) {
                MIN_DB
            } else {
                (10.0 * log10(sum / count)).toFloat().coerceAtLeast(MIN_DB)
            }
        }
    }

    /** Removes overall loudness: bands relative to average of Bass..Treble. */
    fun relativeBands(bandsDb: FloatArray): FloatArray {
        if (bandsDb.size < 6) return bandsDb.copyOf()
        var sum = 0.0
        for (i in 1..5) sum += bandsDb[i]
        val average = (sum / 5.0).toFloat()
        return FloatArray(bandsDb.size) { i -> bandsDb[i] - average }
    }

    fun spectralCentroid(magnitudes: FloatArray, sampleRateHz: Int): Float {
        if (sampleRateHz <= 0 || magnitudes.size < 2) return 0f
        val binHz = sampleRateHz.toFloat() / (magnitudes.size * 2 - 2).coerceAtLeast(1)
        var weighted = 0.0
        var total = 0.0
        for (k in magnitudes.indices) {
            val power = magnitudes[k].toDouble() * magnitudes[k]
            weighted += k * binHz * power
            total += power
        }
        return if (total <= 0.0) 0f else (weighted / total).toFloat()
    }

    fun dynamicRangeDb(magnitudes: FloatArray): Float {
        if (magnitudes.isEmpty()) return 0f
        var peak = 0f
        var sum = 0.0
        for (value in magnitudes) {
            peak = max(peak, value)
            sum += value.toDouble() * value
        }
        val rms = sqrt(sum / magnitudes.size).toFloat()
        if (rms <= 0f) return 0f
        return 20f * log10(peak / rms)
    }

    fun ema(previous: Float, current: Float, seconds: Float, timeConstant: Float): Float {
        if (timeConstant <= 0f) return current
        val alpha = 1f - kotlin.math.exp(-seconds.coerceAtLeast(0f) / timeConstant)
        return previous + alpha * (current - previous)
    }

    fun isClippingFlat(magnitudes: FloatArray): Boolean {
        if (magnitudes.size < 8) return false
        val max = magnitudes.maxOrNull() ?: return false
        if (max <= 0f) return false
        var nearMax = 0
        for (value in magnitudes) if (value > max * 0.92f) nearMax++
        return nearMax.toFloat() / magnitudes.size > 0.25f
    }

    const val MIN_DB = -120f
}
