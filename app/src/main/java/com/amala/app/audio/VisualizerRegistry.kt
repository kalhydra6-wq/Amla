package com.amala.app.audio

import java.util.concurrent.atomic.AtomicInteger

/** Tracks how many Visualizer(0) instances this app currently owns. */
object VisualizerRegistry {
    private val alive = AtomicInteger(0)

    val aliveCount: Int get() = alive.get()

    fun acquired() {
        alive.incrementAndGet()
    }

    fun released() {
        if (alive.get() > 0) alive.decrementAndGet()
    }

    fun reset() {
        alive.set(0)
    }
}
