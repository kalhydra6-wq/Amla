package com.amala.app.data

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.min

data class ImpulseData(val sampleRate: Int, val stereoFloats: FloatArray) {
    val frames: Int get() = stereoFloats.size / 2
}

/** Local-only WAV impulse reader and persistent store for headphone correction. */
object ImpulseStore {
    private const val FILE_NAME = "amla_correction_ir.bin"
    const val MAX_IR_FRAMES = 32_768 // 128 partitions x 256 samples

    fun parseWav(bytes: ByteArray): ImpulseData {
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.remaining() < 44 || ascii(buffer, 0, 4) != "RIFF" || ascii(buffer, 8, 4) != "WAVE") {
            throw IllegalArgumentException("Not a RIFF/WAVE file")
        }
        var offset = 12
        var channels = 0
        var sampleRate = 0
        var bits = 0
        var format = 0
        var dataOffset = -1
        var dataSize = 0
        while (offset + 8 <= buffer.limit()) {
            val id = ascii(buffer, offset, 4)
            val size = buffer.getInt(offset + 4)
            val body = offset + 8
            when (id) {
                "fmt " -> {
                    if (body + 16 > buffer.limit()) throw IllegalArgumentException("Invalid fmt chunk")
                    format = buffer.getShort(body).toInt() and 0xFFFF
                    channels = buffer.getShort(body + 2).toInt() and 0xFFFF
                    sampleRate = buffer.getInt(body + 4)
                    bits = buffer.getShort(body + 14).toInt() and 0xFFFF
                }
                "data" -> {
                    dataOffset = body
                    dataSize = size
                }
            }
            offset = body + size + (size and 1)
        }
        if (dataOffset < 0 || sampleRate <= 0 || (channels != 1 && channels != 2)) {
            throw IllegalArgumentException("Unsupported WAV impulse (need mono/stereo PCM or float)")
        }
        val bytesPerSample = bits / 8
        if (format != 1 && format != 3 || (bytesPerSample != 2 && bytesPerSample != 4)) {
            throw IllegalArgumentException("Unsupported WAV encoding (need 16-bit PCM or 32-bit float)")
        }
        val frameBytes = bytesPerSample * channels
        val frames = min(dataSize / frameBytes, MAX_IR_FRAMES)
        if (frames <= 0) throw IllegalArgumentException("Empty impulse response")

        val out = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val base = dataOffset + i * frameBytes
            val left = readSample(buffer, base, format, bits)
            val right = if (channels == 2) {
                readSample(buffer, base + bytesPerSample, format, bits)
            } else left
            out[i * 2] = left.coerceIn(-2f, 2f)
            out[i * 2 + 1] = right.coerceIn(-2f, 2f)
        }
        return ImpulseData(sampleRate, out)
    }

    private fun readSample(b: ByteBuffer, offset: Int, format: Int, bits: Int): Float {
        if (format == 3 && bits == 32) return b.getFloat(offset)
        if (format == 1 && bits == 16) return (b.getShort(offset).toInt() / 32768.0f)
        if (format == 1 && bits == 32) return (b.getInt(offset) / 2147483648.0f)
        throw IllegalArgumentException("Unsupported sample width")
    }

    private fun ascii(b: ByteBuffer, offset: Int, length: Int): String {
        val arr = ByteArray(length)
        for (i in 0 until length) arr[i] = b.get(offset + i)
        return String(arr, StandardCharsets.US_ASCII)
    }

    fun save(context: Context, data: ImpulseData) {
        val out = ByteBuffer.allocate(8 + data.stereoFloats.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(data.sampleRate)
        out.putInt(data.frames)
        for (value in data.stereoFloats) out.putFloat(value)
        File(context.filesDir, FILE_NAME).writeBytes(out.array())
    }

    fun load(context: Context): ImpulseData? {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return null
        return runCatching {
            val b = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            val rate = b.int
            val frames = b.int
            if (rate <= 0 || frames <= 0 || frames > MAX_IR_FRAMES) return@runCatching null
            val floats = FloatArray(frames * 2) { b.float }
            ImpulseData(rate, floats)
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
