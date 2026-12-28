package com.amala.app.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Media3 audio processor backed by the native Amla Engine.
 *
 * While the EQ UI is not connected (Phase 3), the processor stays bypassed and
 * copies audio with zero allocations — no GC stutter, no DSP artefacts. When
 * active, reusable scratch buffers keep the audio callback allocation-free.
 */
@UnstableApi
class AmlaEngineProcessor : BaseAudioProcessor() {

    private var handle: Long = if (engineAvailable()) {
        runCatching { nativeCreate() }.getOrNull() ?: 0L
    } else {
        0L
    }

    @Volatile
    private var bypassed = true

    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var channels: Int = 1
    private var sampleRate: Int = 48_000

    private var scratchBytes = ByteArray(0)
    private var scratchFloats = FloatArray(0)
    private var floatView: ByteBuffer? = null

    private val configLock = Any()
    private var configuredRate = -1
    private var configuredChannels = -1
    private var configuredEncoding = -1
    private var lastFrequencies = FloatArray(0)
    private var lastGains = FloatArray(0)
    private var lastQ = FloatArray(0)

    private fun sameValues(a: FloatArray, b: FloatArray): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) if (kotlin.math.abs(a[i] - b[i]) > 0.001f) return false
        return true
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount.coerceAtLeast(1).coerceAtMost(8)
        sampleRate = inputAudioFormat.sampleRate
        synchronized(configLock) {
            if (handle != 0L && (configuredRate != sampleRate || configuredChannels != channels || configuredEncoding != encoding)) {
                configuredRate = sampleRate
                configuredChannels = channels
                configuredEncoding = encoding
                runCatching { nativeConfigure(handle, sampleRate, channels) }
                com.amala.app.CrashLogger.log("audio_configure rate=$sampleRate ch=$channels enc=$encoding")
            }
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val byteCount = inputBuffer.remaining()
        if (byteCount <= 0) return
        val output = replaceOutputBuffer(byteCount)
        if (scratchBytes.size < byteCount) {
            scratchBytes = ByteArray(byteCount)
        }
        val bytes = scratchBytes
        inputBuffer.get(bytes, 0, byteCount)

        // Fast path: pure copy, no allocation, no JNI, no DSP.
        if (bypassed || handle == 0L) {
            output.put(bytes, 0, byteCount)
            output.flip()
            if (encoding == C.ENCODING_PCM_16BIT) {
                com.amala.app.audio.PlayerVisualizerSource.publishPcm16(bytes, channels, sampleRate)
            } else if (encoding == C.ENCODING_PCM_FLOAT) {
                com.amala.app.audio.PlayerVisualizerSource.publishPcmFloat(bytes, channels, sampleRate)
            }
            return
        }

        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val bytesPerFrame = channels * 2
                nativeProcess16(handle, bytes, byteCount / bytesPerFrame)
                com.amala.app.audio.PlayerVisualizerSource.publishPcm16(bytes, channels, sampleRate)
            }

            C.ENCODING_PCM_FLOAT -> {
                val samples = byteCount / 4
                if (scratchFloats.size < samples) {
                    scratchFloats = FloatArray(samples)
                }
                val floats = scratchFloats
                var view = floatView
                if (view == null || view.capacity() < byteCount) {
                    view = ByteBuffer.allocate(byteCount).order(ByteOrder.nativeOrder())
                    floatView = view
                }
                view.clear()
                view.put(bytes, 0, byteCount)
                view.rewind()
                view.asFloatBuffer().get(floats, 0, samples)
                nativeProcessFloat(handle, floats, byteCount / (channels * 4))
                com.amala.app.audio.PlayerVisualizerSource.publishPcmFloat(bytes, channels, sampleRate)
                val out = view.asFloatBuffer()
                out.clear()
                out.put(floats, 0, samples)
                view.position(0)
                view.get(bytes, 0, byteCount)
            }
        }

        output.put(bytes, 0, byteCount)
        output.flip()
    }

    fun setEq(frequencies: FloatArray, gains: FloatArray, q: Float) {
        if (handle == 0L) return
        val count = minOf(frequencies.size, gains.size)
        if (count == 0) return
        val qArray = FloatArray(count) { q }
        synchronized(configLock) {
            if (lastFrequencies.size == count && lastGains.size == count &&
                sameValues(lastFrequencies, frequencies.copyOf(count)) &&
                sameValues(lastGains, gains.copyOf(count)) &&
                sameValues(lastQ, qArray)
            ) {
                return
            }
            lastFrequencies = frequencies.copyOf(count)
            lastGains = gains.copyOf(count)
            lastQ = qArray
            com.amala.app.CrashLogger.log("dsp_setEq count=$count")
            runCatching { nativeSetEq(handle, count, lastFrequencies, lastGains, q) }
        }
    }

    fun setEq(frequencies: FloatArray, gains: FloatArray, qValues: FloatArray) {
        if (handle == 0L) return
        val count = minOf(frequencies.size, gains.size, qValues.size)
        if (count == 0) return
        synchronized(configLock) {
            if (lastFrequencies.size == count && lastGains.size == count &&
                sameValues(lastFrequencies, frequencies.copyOf(count)) &&
                sameValues(lastGains, gains.copyOf(count)) &&
                sameValues(lastQ, qValues.copyOf(count))
            ) {
                return
            }
            lastFrequencies = frequencies.copyOf(count)
            lastGains = gains.copyOf(count)
            lastQ = qValues.copyOf(count)
            com.amala.app.CrashLogger.log("dsp_setEqQ count=$count")
            runCatching {
                nativeSetEqWithQ(handle, count, lastFrequencies, lastGains, lastQ)
            }
        }
    }

    fun setBypass(bypass: Boolean) {
        bypassed = bypass
        if (handle == 0L) return
        runCatching { nativeSetBypass(handle, bypass) }
    }

    fun setRampMs(ms: Float) {
        if (handle == 0L) return
        runCatching { nativeSetRampMs(handle, ms) }
    }

    fun setDspMode(mode: Int) {
        if (handle == 0L) return
        runCatching { nativeSetDspMode(handle, mode) }
    }

    fun setEnhancementStrength(strength: Float) {
        if (handle == 0L) return
        runCatching { nativeSetEnhancementStrength(handle, strength) }
    }

    fun setDspBypass(bypass: Boolean) {
        if (handle == 0L) return
        runCatching { nativeSetDspBypass(handle, bypass) }
    }

    fun dspLatencyFrames(): Int =
        if (handle == 0L) 0 else runCatching { nativeDspLatencyFrames(handle) }.getOrDefault(0)

    fun currentSampleRate(): Int = sampleRate

    fun setConvolverImpulse(ir: FloatArray): Boolean =
        handle != 0L && runCatching { nativeSetConvolverImpulse(handle, ir) }.getOrDefault(false)

    fun clearConvolver() {
        if (handle != 0L) runCatching { nativeClearConvolver(handle) }
    }

    fun gainReductionDb(): Float =
        if (handle == 0L || bypassed) 0f else runCatching { nativeGainReductionDb(handle) }.getOrDefault(0f)

    fun isBypassed(): Boolean = bypassed

    fun isNativeActive(): Boolean = handle != 0L

    fun release() {
        if (handle != 0L) {
            runCatching { nativeRelease(handle) }
            handle = 0L
        }
        synchronized(configLock) {
            configuredRate = -1
            configuredChannels = -1
            configuredEncoding = -1
            lastFrequencies = FloatArray(0)
            lastGains = FloatArray(0)
            lastQ = FloatArray(0)
        }
    }
}
