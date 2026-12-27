package com.amala.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build

/** API 29+ fallback: captures app audio in memory only and feeds the analyser. */
object CaptureEngine {

    private var record: AudioRecord? = null
    private var thread: Thread? = null
    private var projection: MediaProjection? = null
    @Volatile
    private var running = false

    val isRunning: Boolean get() = running

    /** Optional sink for real-time PCM DSP (system-capture mode). */
    @Volatile
    var onPcmCaptured: ((ShortArray, Int) -> Unit)? = null

    fun start(mediaProjection: MediaProjection): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        stop()
        projection = mediaProjection
        val config = runCatching {
            AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
        }.getOrNull() ?: return false

        val sampleRate = 48_000
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
            .build()
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(sampleRate / 10)
        val recorder = runCatching {
            AudioRecord.Builder()
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .setAudioPlaybackCaptureConfig(config)
                .build()
        }.getOrNull() ?: return false

        record = recorder
        running = true
        mediaProjection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stop()
                SpectrumAnalyzer.markCaptureStopped()
            }
        }, null)
        SpectrumAnalyzer.startCapture(sampleRate)
        thread = Thread {
            val chunk = ShortArray(bufferSize / 2)
            runCatching { recorder.startRecording() }
            while (running) {
                val read = runCatching { recorder.read(chunk, 0, chunk.size) }.getOrDefault(-1)
                if (read > 0) {
                    val pcm = chunk.copyOf(read)
                    SpectrumAnalyzer.onPcm(pcm, sampleRate)
                    onPcmCaptured?.invoke(pcm, read)
                }
            }
        }.also { it.start() }
        return true
    }

    fun stop() {
        running = false
        thread?.interrupt()
        thread = null
        runCatching { record?.stop() }
        runCatching { record?.release() }
        record = null
        projection = null
    }
}
