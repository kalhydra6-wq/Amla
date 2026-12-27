@file:JvmName("AmlaEngineJni")

package com.amala.app.player

/**
 * Thin JNI surface for the C++ Amla Engine.
 *
 * Loading is guarded so a missing or incompatible library never crashes the
 * app: callers check [engineAvailable] before doing any DSP work.
 */
private val libraryLoaded: Boolean = runCatching { System.loadLibrary("amla-engine") }.isSuccess

fun engineAvailable(): Boolean = libraryLoaded

external fun nativeCreate(): Long
external fun nativeRelease(handle: Long)
external fun nativeChannels(handle: Long): Int
external fun nativeGainReductionDb(handle: Long): Float
external fun nativeConfigure(handle: Long, sampleRate: Int, channels: Int)
external fun nativeSetBypass(handle: Long, bypass: Boolean)
external fun nativeSetRampMs(handle: Long, ms: Float)
external fun nativeSetEq(handle: Long, bandCount: Int, frequencies: FloatArray, gains: FloatArray, q: Float)
external fun nativeSetEqWithQ(handle: Long, bandCount: Int, frequencies: FloatArray, gains: FloatArray, qValues: FloatArray)
external fun nativeProcess16(handle: Long, data: ByteArray, frames: Int)
external fun nativeProcessFloat(handle: Long, data: FloatArray, frames: Int)
external fun nativeSetConvolverImpulse(handle: Long, ir: FloatArray): Boolean
external fun nativeClearConvolver(handle: Long)
external fun nativeSetDspMode(handle: Long, mode: Int)
external fun nativeSetEnhancementStrength(handle: Long, strength: Float)
external fun nativeSetDspBypass(handle: Long, bypass: Boolean)
external fun nativeDspLatencyFrames(handle: Long): Int
