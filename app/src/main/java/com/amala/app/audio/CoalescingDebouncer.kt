package com.amala.app.audio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Coalesces rapid updates: only the last action within [delayMs] runs. */
class CoalescingDebouncer(private val delayMs: Long = 40L) {

    private var job: Job? = null

    fun schedule(scope: CoroutineScope, action: suspend () -> Unit) {
        job?.cancel()
        job = scope.launch {
            delay(delayMs)
            action()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
