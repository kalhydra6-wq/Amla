package com.amala.app.audio

import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.random.Random

/** Very quiet pink noise for the calibration check. No EQ attached to its own session. */
object NoiseGenerator {

    private var track: AudioTrack? = null
    private var thread: Thread? = null
    @Volatile
    private var running = false

    val isRunning: Boolean get() = running

    fun start() {
        stop()
        val sampleRate = 44_100
        val buffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sampleRate / 5)
        val audioTrack = runCatching {
            AudioTrack(
                android.media.AudioManager.STREAM_MUSIC,
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                buffer,
                AudioTrack.MODE_STREAM,
            )
        }.getOrNull() ?: return
        track = audioTrack
        running = true
        thread = Thread {
            val samples = ShortArray(buffer / 2)
            var b0 = 0.0; var b1 = 0.0; var b2 = 0.0; var b3 = 0.0; var b4 = 0.0; var b5 = 0.0; var b6 = 0.0
            audioTrack.play()
            while (running) {
                for (i in samples.indices) {
                    val white = Random.nextDouble(-1.0, 1.0)
                    b0 = 0.99886 * b0 + white * 0.0555179
                    b1 = 0.99332 * b1 + white * 0.0750759
                    b2 = 0.96900 * b2 + white * 0.1538520
                    b3 = 0.86650 * b3 + white * 0.3104856
                    b4 = 0.55000 * b4 + white * 0.5329522
                    b5 = -0.7616 * b5 - white * 0.0168980
                    val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) / 7.0
                    b6 = white * 0.115926
                    samples[i] = (pink * 6_000).toInt().toShort() // hard volume limit
                }
                runCatching { audioTrack.write(samples, 0, samples.size) }
            }
        }.also { it.start() }
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
        runCatching { track?.stop() }
        runCatching { track?.release() }
        track = null
    }
}
