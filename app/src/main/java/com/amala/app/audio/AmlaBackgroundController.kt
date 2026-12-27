package com.amala.app.audio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Observable service state and bounded start/stop event log (no app/song names). */
object AmlaBackgroundController {

    data class Event(val atMs: Long, val text: String)

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _startedAtMs = MutableStateFlow(0L)
    val startedAtMs: StateFlow<Long> = _startedAtMs.asStateFlow()

    private val _reason = MutableStateFlow("")
    val reason: StateFlow<String> = _reason.asStateFlow()

    private val _events = MutableStateFlow<List<Event>>(emptyList())
    val events: StateFlow<List<Event>> = _events.asStateFlow()

    /** True only while Amla's Activity is in the foreground (legal FGS start context). */
    private val _appVisible = MutableStateFlow(false)
    val appVisible: StateFlow<Boolean> = _appVisible.asStateFlow()

    fun setAppVisible(visible: Boolean) {
        _appVisible.value = visible
        if (visible) AmlaAudioService.noteAppVisible() else AmlaAudioService.noteAppHidden()
    }

    fun isAppVisible(): Boolean = _appVisible.value

    @Synchronized
    fun markStarted(reason: String) {
        _running.value = true
        _startedAtMs.value = System.currentTimeMillis()
        _reason.value = reason
        add("started: $reason")
    }

    @Synchronized
    fun markStopped(reason: String) {
        _running.value = false
        _startedAtMs.value = 0L
        _reason.value = ""
        add("stopped: $reason")
        com.amala.app.CrashLogger.log("service_stopped: $reason")
    }

    @Synchronized
    fun setReason(reason: String) {
        _reason.value = reason
    }

    @Synchronized
    private fun add(text: String) {
        _events.value = (_events.value + Event(System.currentTimeMillis(), text)).takeLast(20)
    }

    @Synchronized
    fun eventsText(): String = _events.value.joinToString("\n") { "${it.atMs}: ${it.text}" }
}
