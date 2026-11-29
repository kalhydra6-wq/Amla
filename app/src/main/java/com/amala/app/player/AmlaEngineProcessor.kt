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
 * The engine owns the limiter, which stays on even when EQ is bypassed. Any
 * native failure is swallowed so playback continues (in practice the audio is
 * then unchanged apart from the processor copy).
 */
@UnstableApi
class AmlaEngineProcessor : BaseAudioProcessor() {

    private var handle: Long = if (engineAvailable()) {
        runCatching { nativeCreate() }.getOrNull() ?: 0L
    } else {
        0L
    }

    private var encoding: Int = C.ENCODING_PCM_16BIT
    private var channels: Int = 1
    private var sampleRate: Int = 48_000

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        encoding = inputAudioFormat.encoding
        channels = inputAudioFormat.channelCount.coerceAtLeast(1).coerceAtMost(8)
        sampleRate = inputAudioFormat.sampleRate
        if (handle != 0L) {
            runCatching { nativeConfigure(handle, sampleRate, channels) }
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val byteCount = inputBuffer.remaining()
        if (byteCount <= 0) return
        val output = replaceOutputBuffer(byteCount)
        val bytes = ByteArray(byteCount)
        inputBuffer.get(bytes)

        if (handle != 0L) {
            runCatching {
                when (encoding) {
                    C.ENCODING_PCM_16BIT -> {
                        val bytesPerFrame = channels * 2
                        nativeProcess16(handle, bytes, byteCount / bytesPerFrame)
                    }

                    C.ENCODING_PCM_FLOAT -> {
                        val bytesPerFrame = channels * 4
                        val floats = FloatArray(byteCount / 4)
                        ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asFloatBuffer().get(floats)
                        nativeProcessFloat(handle, floats, byteCount / bytesPerFrame)
                        ByteBuffer.wrap(bytes).order(ByteOrder.nativeOrder()).asFloatBuffer().put(floats)
                    }
                }
            }
        }

        output.put(bytes)
        output.flip()
    }

    fun setEq(frequencies: FloatArray, gains: FloatArray, q: Float) {
        if (handle == 0L) return
        val count = minOf(frequencies.size, gains.size)
        if (count == 0) return
        runCatching {
            nativeSetEq(handle, count, frequencies.copyOf(count), gains.copyOf(count), q)
        }
    }

    fun setBypass(bypass: Boolean) {
        if (handle == 0L) return
        runCatching { nativeSetBypass(handle, bypass) }
    }

    fun setRampMs(ms: Float) {
        if (handle == 0L) return
        runCatching { nativeSetRampMs(handle, ms) }
    }

    fun gainReductionDb(): Float =
        if (handle == 0L) 0f else runCatching { nativeGainReductionDb(handle) }.getOrDefault(0f)

    fun isNativeActive(): Boolean = handle != 0L

    fun release() {
        if (handle != 0L) {
            runCatching { nativeRelease(handle) }
            handle = 0L
        }
    }
}
