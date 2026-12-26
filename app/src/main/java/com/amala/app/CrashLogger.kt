package com.amala.app

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Last-resort crash diagnostics. Writes a readable report to private storage
 * and then lets the default handler kill the app normally (no swallowing).
 */
object CrashLogger {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_EVENTS = 120

    private val events = ArrayDeque<String>()
    @Volatile
    private var currentScreen: String = "Unknown"

    @Synchronized
    fun log(event: String) {
        events.addLast("${System.currentTimeMillis()}: $event")
        while (events.size > MAX_EVENTS) events.removeFirst()
    }

    @Synchronized
    fun setScreen(screen: String) {
        currentScreen = screen
    }

    /** Readable snapshot for the in-app log viewer. No titles, names or addresses. */
    @Synchronized
    fun eventsText(): String = events.joinToString("\n").ifBlank { "(no events yet)" }

    @Synchronized
    fun clearEvents() {
        events.clear()
    }

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val snapshotEvents = synchronized(this) { events.toList() }
                val report = buildString {
                        appendLine("Amla crash report")
                        appendLine("time: $stamp")
                        appendLine("thread: ${thread.name}")
                        appendLine("android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                        appendLine("device: ${Build.MANUFACTURER} ${Build.MODEL}")
                        appendLine("screen: $currentScreen")
                        appendLine()
                        appendLine("Error: ${throwable.javaClass.name}: ${throwable.message}")
                        var cause = throwable.cause
                        while (cause != null) {
                            appendLine("Caused by: ${cause.javaClass.name}: ${cause.message}")
                            cause = cause.cause
                        }
                        appendLine()
                        appendLine("Stack trace:")
                        throwable.stackTrace.take(40).forEach { appendLine(it.toString()) }
                        appendLine()
                        appendLine("Last $MAX_EVENTS events:")
                        if (snapshotEvents.isEmpty()) appendLine("(none)")
                        else snapshotEvents.forEach { appendLine(it) }
                    }
                File(context.filesDir, FILE_NAME).writeText(report)
                // App-specific external copy so the user can read it with the
                // phone's Files app without a PC/adb.
                context.getExternalFilesDir(null)?.let { dir ->
                    File(dir, FILE_NAME).writeText(report)
                }
                // If the system killed us because a custom RemoteViews notification
                // could not be inflated by this device's notification shaper,
                // remember to use the standard notification from the next start.
                var cause: Throwable? = throwable
                var badNotification = false
                while (cause != null) {
                    val text = "${cause.javaClass.name} ${cause.message}"
                    if (text.contains("BadForegroundServiceNotificationException") ||
                        text.contains("Class not allowed to be inflated") ||
                        text.contains("notification_amla_")
                    ) {
                        badNotification = true
                        break
                    }
                    cause = cause.cause
                }
                if (badNotification) {
                    runCatching {
                        com.amala.app.data.AmlaPreferences(
                            com.amala.app.data.SharedPreferencesStore(context),
                        ).notificationSafeMode = true
                    }
                }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun read(context: Context): String? = listOfNotNull(
        File(context.filesDir, FILE_NAME),
        context.getExternalFilesDir(null)?.let { File(it, FILE_NAME) },
    ).firstNotNullOfOrNull { file ->
        runCatching { file.takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
        context.getExternalFilesDir(null)?.let { runCatching { File(it, FILE_NAME).delete() } }
    }
}
