package com.amala.app.audio

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Reads real peak level from the global output mix using one shared Visualizer. */
object LiveInputProbe {

    data class Info(
        val sampleRateHz: Int? = null,
        val peakMdB: Int? = null,
        val available: Boolean = false,
    )

    private val _state = MutableStateFlow(Info())
    val state: StateFlow<Info> = _state.asStateFlow()

    private var visualizer: Visualizer? = null
    var lastError: String? = null
        private set

    fun start(): Boolean {
        // SignalChainCard can ask to start from several lifecycle callbacks.
        // Re-creating Visualizer(0) on every tab switch caused jank and conflicts.
        if (visualizer != null) return true
        stop()
        if (VisualizerRegistry.aliveCount > 0) {
            lastError = "Visualizer session 0 already owned by Amla AI"
            return false
        }
        val effect = runCatching { Visualizer(0) }
            .onFailure { lastError = "${it.javaClass.name}: ${it.message}" }
            .getOrNull() ?: return false
        visualizer = effect
        VisualizerRegistry.acquired()
        lastError = null
        runCatching { effect.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS) }
        runCatching { effect.setEnabled(true) }
        refresh()
        return true
    }

    fun refresh() {
        val effect = visualizer ?: return
        val rateHz = runCatching { effect.samplingRate }
            .getOrNull()
            ?.takeIf { it >= 1_000_000 }
            ?.let { it / 1_000_000 }
        val measurement = Visualizer.MeasurementPeakRms()
        val status = runCatching { effect.getMeasurementPeakRms(measurement) }.getOrDefault(-1)
        val peak = if (status == Visualizer.SUCCESS && measurement.mPeak >= -9_600) measurement.mPeak else null
        _state.value = Info(sampleRateHz = rateHz, peakMdB = peak, available = true)
    }

    fun stop() {
        val effect = visualizer ?: return
        runCatching { effect.setEnabled(false) }
        runCatching { effect.release() }
        VisualizerRegistry.released()
        visualizer = null
        lastError = null
        _state.value = Info()
    }
}
