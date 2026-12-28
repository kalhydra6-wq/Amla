package com.amala.app.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.amala.app.R

/** Foreground service required for MediaProjection-based music analysis. */
class AmlaCaptureService : Service() {

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.capture_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            runCatching { manager.createNotificationChannel(channel) }
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_amla)
            .setContentTitle(getString(R.string.capture_notification_title))
            .setContentText(getString(R.string.capture_notification_text))
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            }
        } else {
            runCatching { startForeground(NOTIFICATION_ID, notification) }
        }
        ProjectionHolder.projection?.let { runCatching { CaptureEngine.start(it) } }
    }

    private var dspStarted = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val projection = ProjectionHolder.projection
        if (projection != null && !CaptureEngine.isRunning) {
            runCatching { CaptureEngine.start(projection) }
        }
        val enableDsp = intent?.getBooleanExtra(EXTRA_ENABLE_DSP, false) == true
        if (enableDsp && !dspStarted) {
            val error = AmlaSystemDsp.start(48_000)
            if (error != null) {
                com.amala.app.CrashLogger.log("system_dsp_start_failed: $error")
                stopSelf()
                return START_NOT_STICKY
            }
            dspStarted = true
            CaptureEngine.onPcmCaptured = { pcm, read ->
                val bytes = ByteArray(read * 2)
                for (i in 0 until read) {
                    val v = pcm[i].toInt()
                    bytes[i * 2] = (v and 0xFF).toByte()
                    bytes[i * 2 + 1] = (v shr 8).toByte()
                }
                AmlaSystemDsp.push(bytes, read)
            }
            com.amala.app.CrashLogger.log("system_dsp_started: oboe")
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        CaptureEngine.onPcmCaptured = null
        if (dspStarted) AmlaSystemDsp.stop()
        dspStarted = false
        CaptureEngine.stop()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "amla_capture"
        private const val NOTIFICATION_ID = 1003
        const val EXTRA_ENABLE_DSP = "com.amala.app.EXTRA_ENABLE_SYSTEM_DSP"

        fun start(context: Context, enableDsp: Boolean = false) {
            val intent = Intent(context, AmlaCaptureService::class.java)
                .putExtra(EXTRA_ENABLE_DSP, enableDsp)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
