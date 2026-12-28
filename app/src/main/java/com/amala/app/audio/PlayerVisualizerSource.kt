package com.amala.app.audio

import com.amala.app.model.SpectrumMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Real-time visualizer data tapped directly from Amla Player's own PCM stream.
 * Works on devices where Android's Visualizer(0) engine is blocked by the OEM,
 * with zero recording, zero storage and no extra permissions.
 */
object PlayerVisualizerSource {

    data class Frame(
        val waveform: ByteArray = ByteArray(0),
        val bins: FloatArray = FloatArray(48),
        val levelDbFs: Float? = null,
        val atMs: Long = 0L,
    )

    private const val FFT_SIZE = 1024
    private const val WAVE_POINTS = 256
    private const val MIN_INTERVAL_MS = 50L // 20 fps to save battery

    private val _state = MutableStateFlow(Frame())
    val state: StateFlow<Frame> = _state.asStateFlow()

    private val real = FloatArray(FFT_SIZE)
    private val imag = FloatArray(FFT_SIZE)
    private val window = FloatArray(FFT_SIZE)
    private var lastPublishMs = 0L

    /** Called from the Media3 audio thread with the exact bytes about to play. */
    fun publishPcm16(bytes: ByteArray, channels: Int, sampleRate: Int) {
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < MIN_INTERVAL_MS || channels <= 0 || sampleRate <= 0) return
        val frames = bytes.size / (channels * 2)
        if (frames < 64) return
        lastPublishMs = now

        val step = frames / FFT_SIZE.coerceAtMost(frames)
        for (i in 0 until FFT_SIZE) {
            val frame = (i * step).coerceIn(0, frames - 1)
            val sample = ((bytes[frame * channels * 2].toInt() and 0xFF) or
                (bytes[frame * channels * 2 + 1].toInt() shl 8)) / 32768.0
            val hann = 0.5 - 0.5 * cos(2.0 * Math.PI * i / (FFT_SIZE - 1))
            window[i] = (sample * hann).toFloat()
        }
        System.arraycopy(window, 0, real, 0, FFT_SIZE)
        imag.fill(0f)
        Fft.transform(real, imag)
        val magnitudes = Fft.magnitudes(real, imag)
        var sumSq = 0.0
        for (m in magnitudes) sumSq += m.toDouble() * m
        val rms = sqrt(sumSq / magnitudes.size).toFloat()
        val dbFs = if (rms > 1e-6f) (20.0 * log10(rms.toDouble())).toFloat().coerceIn(-120f, 0f) else -120f
        val bins = SpectrumMath.normalizedBins(magnitudes, sampleRate, 48, floor = 0.02f)

        val waveStep = frames / WAVE_POINTS.coerceAtMost(frames)
        val waveform = ByteArray(WAVE_POINTS)
        for (i in 0 until WAVE_POINTS) {
            val frame = (i * waveStep).coerceIn(0, frames - 1)
            waveform[i] = bytes[frame * channels * 2 + 1] // signed 8-bit waveform for Canvas
        }
        _state.value = Frame(waveform, bins, dbFs, now)
    }

    fun publishPcmFloat(bytes: ByteArray, channels: Int, sampleRate: Int) {
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < MIN_INTERVAL_MS || channels <= 0 || sampleRate <= 0) return
        val frames = bytes.size / (channels * 4)
        if (frames < 64) return
        lastPublishMs = now
        val pcm16 = ByteArray(frames * channels * 2)
        for (i in 0 until frames * channels) {
            val f = java.nio.ByteBuffer.wrap(bytes, i * 4, 4).order(java.nio.ByteOrder.nativeOrder()).float
            val s = (f.coerceIn(-1f, 1f) * 32767f).toInt()
            pcm16[i * 2] = (s and 0xFF).toByte()
            pcm16[i * 2 + 1] = (s shr 8).toByte()
        }
        publishPcm16(pcm16, channels, sampleRate)
    }
}
