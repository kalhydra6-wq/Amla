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
        val status: String = STATUS_WAITING,
        val sampleRateHz: Int? = null,
    )

    data class Diagnostics(
        val permission: String,
        val visualizer: String,
        val session: String,
        val captureSize: String,
        val captureRate: String,
        val scalingMode: String,
        val enabled: String,
        val fftCallbacks: String,
        val lastFft: String,
        val waveformCallbacks: String,
        val measurementReads: String,
        val lastMeasurement: String,
        val audioActive: String,
        val audioSource: String,
        val outputDevice: String,
        val recreated: String,
        val calibration: String,
        val reason: String,
    ) {
        fun formatted(): String = buildString {
            appendLine("Amla AI diagnostics")
            appendLine("permission: $permission")
            appendLine("visualizer: $visualizer")
            appendLine("session: $session")
            appendLine("captureSize: $captureSize")
            appendLine("captureRate: $captureRate")
            appendLine("scalingMode: $scalingMode")
            appendLine("enabled: $enabled")
            appendLine("fftCallbacks/5s: $fftCallbacks")
            appendLine("lastFft: $lastFft")
            appendLine("waveformCallbacks/5s: $waveformCallbacks")
            appendLine("measurementReads/5s: $measurementReads")
            appendLine("lastMeasurement: $lastMeasurement")
            appendLine("audioActive: $audioActive")
            appendLine("audioSource: $audioSource")
            appendLine("outputDevice: $outputDevice")
            appendLine("recreatedAfterDeviceChange: $recreated")
            appendLine("calibration: $calibration")
            appendLine("reason: $reason")
        }
    }

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    private var visualizer: Visualizer? = null
    private var wantedEnabled = false
    private var creationError: String? = null
    private var lastRateMhz = 0
    private val ema = FloatArray(7) { SpectrumMath.MIN_DB }
    private var startedAtMs = 0L
    private var lastFrameMs = 0L
    private var initialized = false
    private var audioActive = false
    private var audioSource = "silent"
    private var deviceInfo = "N/A"
    private var recreatedCount = 0
    private var calibration = "Not run yet"
    private var reason = "not started"

    private val fftTimes = mutableListOf<Long>()
    private val waveTimes = mutableListOf<Long>()
    private val measurementTimes = mutableListOf<Long>()

    fun start(): Boolean {
        stop()
        wantedEnabled = true
        val effect = runCatching { Visualizer(0) }.getOrNull().also {
            if (it == null) creationError = "Visualizer(0) threw or returned null"
        } ?: run {
            reason = creationError ?: "creation failed"
            return false
        }
        visualizer = effect
        creationError = null
        val range = runCatching { Visualizer.getCaptureSizeRange() }.getOrDefault(intArrayOf(128, 1024))
        val size = range.lastOrNull()?.coerceAtMost(4096) ?: 1024
        val sizeOk = runCatching { effect.captureSize = size }.isSuccess
        if (!sizeOk) creationError = "setCaptureSize($size) failed"
        runCatching { effect.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS) }
        // getMaxCaptureRate() is in milliHertz: 20 fps == 20,000 mHz (NOT 20,000,000).
        val maxRate = runCatching { Visualizer.getMaxCaptureRate() }.getOrDefault(20_000)
        lastRateMhz = maxRate.coerceIn(1_000, 20_000)
        val listener = object : Visualizer.OnDataCaptureListener {
            override fun onWaveFormDataCapture(visualizer: Visualizer?, waveform: ByteArray?, samplingRate: Int) {
                waveTimes.add(System.currentTimeMillis())
                trim(waveTimes)
            }
            override fun onFftDataCapture(visualizer: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                fftTimes.add(System.currentTimeMillis())
                trim(fftTimes)
                if (fft != null) onFft(fft, samplingRate)
            }
        }
        val registered = runCatching {
            effect.setDataCaptureListener(listener, lastRateMhz, false, true)
        }.isSuccess
        if (!registered) {
            creationError = "setDataCaptureListener(rate=$lastRateMhz) failed"
            stop()
            wantedEnabled = false
            return false
        }
        val enabledOk = runCatching { effect.setEnabled(true) }.isSuccess
        if (!enabledOk) creationError = "setEnabled(true) failed"
        startedAtMs = System.currentTimeMillis()
        lastFrameMs = 0L
        initialized = false
        reason = if (sizeOk && enabledOk) "created" else creationError ?: "started with warnings"
        _state.value = Snapshot(status = STATUS_WAITING)
        return enabledOk
    }

    private fun trim(list: MutableList<Long>) {
        val cutoff = System.currentTimeMillis() - 5_000L
        while (list.isNotEmpty() && list.first() < cutoff) list.removeAt(0)
    }

    private fun onFft(fft: ByteArray, samplingRateMhz: Int) {
        val sampleRate = samplingRateMhz / 1_000_000
        if (sampleRate <= 0) {
            reason = "invalid FFT sample rate ($samplingRateMhz mHz)"
            _state.value = Snapshot(status = STATUS_NO_SPECTRUM)
            return
        }
        if (fft.all { it == 0.toByte() }) {
            reason = "FFT callback returned all zeros"
            _state.value = _state.value.copy(status = STATUS_NO_SPECTRUM)
            return
        }
        val magnitudes = SpectrumMath.fftMagnitudes(fft)
        val measurement = Visualizer.MeasurementPeakRms()
        val status = runCatching { visualizer?.getMeasurementPeakRms(measurement) }.getOrDefault(-1)
        measurementTimes.add(System.currentTimeMillis())
        trim(measurementTimes)
        val peak = if (status == Visualizer.SUCCESS && measurement.mPeak >= -9_600) measurement.mPeak else null
        val levelDbFs = peak?.div(100f) ?: LiveInputProbe.state.value.peakMdB?.div(100f)

        if (!audioActive) {
            reason = "waiting for audio (level or playback callback)"
            _state.value = _state.value.copy(status = STATUS_WAITING, levelDbFs = levelDbFs)
            return
        }
        if (levelDbFs == null || levelDbFs < -50f || SpectrumMath.isClippingFlat(magnitudes)) {
            reason = "silent or clipping-flat frame"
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
        reason = "FFT data flowing"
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

    fun setAudioActive(active: Boolean, source: String) {
        audioActive = active
        audioSource = source
        if (!active) {
            reason = "audio not active"
            _state.value = _state.value.copy(status = STATUS_WAITING)
        }
    }

    fun setDeviceInfo(type: String, id: String) {
        deviceInfo = "$type · $id"
        recreatedCount++
    }

    fun setCalibration(result: String) {
        calibration = result
    }

    fun hasRecentFft(): Boolean {
        trim(fftTimes)
        return fftTimes.isNotEmpty()
    }

    fun markNoSpectrum() {
        reason = "no FFT callbacks on this output"
        _state.value = _state.value.copy(status = STATUS_NO_SPECTRUM)
    }

    /** Recreates the Visualizer after a device change or an effect reinitialisation. */
    fun recreate() {
        if (wantedEnabled) start()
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
        wantedEnabled = false
        initialized = false
        lastFrameMs = 0L
        fftTimes.clear()
        waveTimes.clear()
        measurementTimes.clear()
        reason = "stopped"
        _state.value = Snapshot()
    }

    fun diagnostics(permissionGranted: Boolean): Diagnostics {
        trim(fftTimes)
        trim(waveTimes)
        trim(measurementTimes)
        val effect = visualizer
        return Diagnostics(
            permission = if (permissionGranted) "OK" else "FAIL",
            visualizer = if (effect != null) "OK" else "FAIL — ${creationError ?: "not created"}",
            session = "0 (global mix)",
            captureSize = effect?.let { runCatching { it.captureSize }.getOrNull()?.toString() } ?: "N/A",
            captureRate = if (lastRateMhz > 0) "$lastRateMhz mHz (~${lastRateMhz / 1000} fps)" else "N/A",
            scalingMode = effect?.let { runCatching { it.scalingMode }.getOrNull()?.toString() } ?: "N/A",
            enabled = effect?.let { runCatching { it.enabled }.getOrDefault(false).toString() } ?: "N/A",
            fftCallbacks = fftTimes.size.toString(),
            lastFft = fftTimes.lastOrNull()?.let { "${System.currentTimeMillis() - it} ms ago" } ?: "never",
            waveformCallbacks = waveTimes.size.toString(),
            measurementReads = measurementTimes.size.toString(),
            lastMeasurement = measurementTimes.lastOrNull()?.let { "${System.currentTimeMillis() - it} ms ago" } ?: "never",
            audioActive = audioActive.toString(),
            audioSource = audioSource,
            outputDevice = deviceInfo,
            recreated = recreatedCount.toString(),
            calibration = calibration,
            reason = reason,
        )
    }

    const val STATUS_WAITING = "Waiting for audio..."
    const val STATUS_ANALYSING = "Analysing..."
    const val STATUS_PAUSED = "Paused"
    const val STATUS_NO_SPECTRUM = "No spectrum data from this output"
    const val STATUS_UNAVAILABLE = "Not available for this audio"
}
