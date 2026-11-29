package com.amala.app.audio

import android.media.audiofx.Visualizer
import com.amala.app.model.SpectrumMath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Real FFT analysis of the global output mix. Never records or stores audio. */
object SpectrumAnalyzer {

    data class Snapshot(
        val bandsDb: FloatArray = FloatArray(7) { SpectrumMath.MIN_DB },
        val relativeDb: FloatArray = FloatArray(7) { 0f },
        val levelDbFs: Float? = null,
        val centroidHz: Float = 0f,
        val dynamicRangeDb: Float = 0f,
        val status: String = STATUS_IDLE,
        val sampleRateHz: Int? = null,
    )

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    private var visualizer: Visualizer? = null
    private val ema = FloatArray(7) { SpectrumMath.MIN_DB }
    private var startedAtMs = 0L
    private var lastFrameMs = 0L
    private var initialized = false

    fun start(): Boolean {
        stop()
        val effect = runCatching { Visualizer(0) }.getOrNull() ?: run {
            _state.value = Snapshot(status = STATUS_UNAVAILABLE)
            return false
        }
        visualizer = effect
        val range = runCatching { Visualizer.getCaptureSizeRange() }.getOrDefault(intArrayOf(128, 1024))
        val size = range.lastOrNull()?.coerceAtMost(4096) ?: 1024
        runCatching { effect.captureSize = size }
        runCatching { effect.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS) }
        val rate = runCatching { Visualizer.getMaxCaptureRate() }.getOrDefault(15_000_000)
        val safeRate = rate.coerceIn(10_000_000, 20_000_000)
        val listener = object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
            override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                if (fft == null) return
                onFft(fft, samplingRate)
            }
        }
        val registered = runCatching {
            effect.setDataCaptureListener(listener, safeRate, false, true)
        }.isSuccess
        if (!registered) {
            stop()
            _state.value = Snapshot(status = STATUS_UNAVAILABLE)
            return false
        }
        runCatching { effect.setEnabled(true) }
        startedAtMs = System.currentTimeMillis()
        lastFrameMs = 0L
        initialized = false
        return true
    }

    private fun onFft(fft: ByteArray, samplingRateMhz: Int) {
        val sampleRate = samplingRateMhz / 1_000_000
        if (sampleRate <= 0) {
            _state.value = Snapshot(status = STATUS_UNAVAILABLE)
            return
        }
        val magnitudes = SpectrumMath.fftMagnitudes(fft)
        val measurement = Visualizer.MeasurementPeakRms()
        val status = runCatching { visualizer?.getMeasurementPeakRms(measurement) }.getOrDefault(-1)
        val peak = if (status == Visualizer.SUCCESS && measurement.mPeak >= -9_600) measurement.mPeak else null
        val levelDbFs = peak?.div(100f)

        if (levelDbFs == null || levelDbFs < -50f || SpectrumMath.isClippingFlat(magnitudes)) {
            _state.value = _state.value.copy(status = STATUS_PAUSED, levelDbFs = levelDbFs)
            return
        }

        val rawBands = SpectrumMath.bandLevelsDb(magnitudes, sampleRate)
        val now = System.currentTimeMillis()
        val seconds = if (lastFrameMs == 0L) 0.1f else (now - lastFrameMs) / 1_000f
        lastFrameMs = now
        val fastWindow = now - startedAtMs < 15_000L
        val tau = if (!initialized || fastWindow) 2f else 8f
        for (i in ema.indices) {
            ema[i] = if (!initialized) rawBands[i]
            else SpectrumMath.ema(ema[i], rawBands[i], seconds, tau)
        }
        initialized = true
        _state.value = Snapshot(
            bandsDb = ema.copyOf(),
            relativeDb = SpectrumMath.relativeBands(ema),
            levelDbFs = levelDbFs,
            centroidHz = SpectrumMath.spectralCentroid(magnitudes, sampleRate),
            dynamicRangeDb = SpectrumMath.dynamicRangeDb(magnitudes),
            status = STATUS_ANALYSING,
            sampleRateHz = sampleRate,
        )
    }

    fun resetSmoothing() {
        for (i in ema.indices) ema[i] = SpectrumMath.MIN_DB
        initialized = false
        lastFrameMs = 0L
    }

    fun stop() {
        runCatching { visualizer?.setEnabled(false) }
        runCatching { visualizer?.release() }
        visualizer = null
        initialized = false
        lastFrameMs = 0L
        _state.value = Snapshot()
    }

    const val STATUS_IDLE = "Idle"
    const val STATUS_ANALYSING = "Analysing..."
    const val STATUS_PAUSED = "Paused"
    const val STATUS_UNAVAILABLE = "Not available for this audio"
}
