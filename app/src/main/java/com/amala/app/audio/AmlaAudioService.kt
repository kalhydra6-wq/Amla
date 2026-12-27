package com.amala.app.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.amala.app.MainActivity
import com.amala.app.R
import com.amala.app.data.AmlaPreferences
import com.amala.app.data.SharedPreferencesStore
import com.amala.app.ui.AmlaTileService
import com.amala.app.ui.AmlaWidget
import com.amala.app.model.BackgroundMode
import com.amala.app.model.BackgroundPolicy
import com.amala.app.model.AudioDevice
import com.amala.app.model.AudioDevices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Keeps the equalizer applied and exposes media-style controls in the foreground notification. */
class AmlaAudioService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val audioManager by lazy { getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    private val deviceHandler = Handler(Looper.getMainLooper())
    private var ignoreFirstDeviceEvent = true
    private val idleHandler = Handler(Looper.getMainLooper())
    private val stopRunnable = Runnable {
        if (AmlaBackgroundController.isAppVisible()) {
            scheduleIdleStopIfNeeded()
        } else {
            stopWithReason("silence timeout")
        }
    }
    private var stopReason = ""
    private var lastPlaybackMs = System.currentTimeMillis()
    private var screenReceiverRegistered = false
    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_SCREEN_OFF) return
            val mode = AmlaPreferences(SharedPreferencesStore(applicationContext)).backgroundMode
            if (mode == BackgroundMode.MANUAL) stopWithReason("screen off")
        }
    }
    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            // getState() is hidden in the SDK; a non-empty list means active players.
            val playing = configs?.isNotEmpty() == true
            if (playing) {
                lastPlaybackMs = System.currentTimeMillis()
                idleHandler.removeCallbacks(stopRunnable)
                AmlaBackgroundController.setReason("playing music")
            } else {
                AmlaBackgroundController.setReason("idle")
                scheduleIdleStopIfNeeded()
            }
        }
    }

    private fun scheduleIdleStopIfNeeded() {
        val prefs = AmlaPreferences(SharedPreferencesStore(applicationContext))
        if (prefs.backgroundMode != BackgroundMode.SMART) return
        idleHandler.removeCallbacks(stopRunnable)
        // SMART silence timeout is for background only: never turn Amla off
        // while the user is visibly using the app, even if no music is playing.
        if (AmlaBackgroundController.isAppVisible()) {
            idleHandler.postDelayed({ scheduleIdleStopIfNeeded() }, 30_000L)
            return
        }
        if (BackgroundPolicy.shouldStopOnSilence(
                prefs.backgroundMode,
                false,
                lastPlaybackMs,
                prefs.smartIdleMinutes,
                System.currentTimeMillis(),
                AmlaBackgroundController.isAppVisible(),
            )
        ) {
            stopWithReason("silence timeout")
            return
        }
        idleHandler.postDelayed(stopRunnable, BackgroundPolicy.timeoutMs(prefs.smartIdleMinutes))
    }

    private fun stopWithReason(reason: String) {
        stopReason = reason
        stopSelf()
    }
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = onDeviceChange()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = onDeviceChange()
    }
    private val headsetPlugReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Wired earphones/headsets may not trigger AudioDeviceCallback on
            // some vendor ROMs; refresh the notification on headset plug too.
            if (intent.action == AudioManager.ACTION_HEADSET_PLUG) updateNotification()
        }
    }
    private var headsetReceiverRegistered = false

    private fun onDeviceChange() {
        if (ignoreFirstDeviceEvent) {
            ignoreFirstDeviceEvent = false
            return
        }
        val prefs = AmlaPreferences(SharedPreferencesStore(applicationContext))
        SoftStartController.onOutputDeviceChanged(
            applicationContext,
            prefs.softStartEnabled,
            prefs.softStartSeconds,
        )
        updateNotification()
    }

    override fun onCreate() {
        super.onCreate()
        serviceInstance = this
        createChannel()
        // Do NOT call startForeground() in onCreate(): Android 12+ can start the
        // service while the app is in the background, which would throw
        // ForegroundServiceStartNotAllowedException. onStartCommand checks legality.
        runCatching { audioManager.registerAudioDeviceCallback(deviceCallback, deviceHandler) }
        runCatching { audioManager.registerAudioPlaybackCallback(playbackCallback, deviceHandler) }
        runCatching {
            registerReceiver(screenReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
            screenReceiverRegistered = true
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                headsetPlugReceiver,
                IntentFilter(AudioManager.ACTION_HEADSET_PLUG),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            headsetReceiverRegistered = true
        }
        scheduleIdleStopIfNeeded()
        scope.launch {
            while (true) {
                delay(REAPPLY_INTERVAL_MS)
                // Amla Player is playing: don't touch global effects (they would
                // also colour the Player's audio and cause a dropout).
                if (AudioController.isPlayerActive()) {
                    withContext(Dispatchers.Main) { updateNotification() }
                    continue
                }
                // Reapply ONLY when the user/config actually changed. Doing this
                // every 5 seconds re-set all bands and caused an audible blip.
                if (AudioController.hasPendingProfileApply()) {
                    withContext(Dispatchers.Main) { updateNotification() }
                    continue
                }
                if (AudioController.enabled &&
                    AudioController.appliedConfigVersion.value != AudioController.configVersion.value
                ) {
                    withContext(Dispatchers.Default) {
                        if (AudioController.needsReinit) {
                            AudioController.reinitializeEffects()
                        } else {
                            AudioController.refresh()
                        }
                    }
                }
                withContext(Dispatchers.Main) { updateNotification() }
            }
        }
    }

    /**
     * Android 12+ only allows startForeground() from a legal context: a visible
     * app, a user-initiated notification action, or an already-foreground service.
     * Otherwise show the "paused — tap to turn on" notification and stop safely.
     */
    private fun ensureForegroundAllowed(intent: Intent?): Boolean {
        if (AmlaBackgroundController.running.value) return true
        val legal = intent?.getBooleanExtra(EXTRA_FOREGROUND_ALLOWED, false) == true ||
            intent?.action == ACTION_START ||
            AmlaBackgroundController.isAppVisible()
        if (!legal) return false
        return runCatching {
            startForegroundCompat()
            true
        }.onFailure { error ->
            com.amala.app.CrashLogger.log(
                "fgs_blocked: ${error.javaClass.simpleName}: ${error.message}",
            )
        }.getOrDefault(false)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!ensureForegroundAllowed(intent)) {
            showPausedNotification(this)
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            ACTION_STOP -> {
                stopWithReason("user pressed Stop")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                markStarted(intent?.getStringExtra(EXTRA_REASON) ?: "user")
                return START_STICKY
            }
            ACTION_REFRESH -> updateNotification()
            ACTION_POWER -> AudioController.setAmlaPowerFromNotification(
                intent?.getBooleanExtra(EXTRA_POWER_ON, !AudioController.enabled) == true,
            )
            ACTION_BRAND_NEXT -> AudioController.cycleBrandFromNotification()
            ACTION_MODE_NEXT -> AudioController.cycleEqModeFromNotification()
            ACTION_TOGGLE -> AudioController.toggleEnabled()
            ACTION_PREV -> AudioController.cyclePreset(-1)
            ACTION_NEXT -> AudioController.cyclePreset(1)
            ACTION_BASS_UP -> AudioController.adjustBass(100)
            ACTION_BASS_DOWN -> AudioController.adjustBass(-100)
            else -> {
                markStarted(intent?.getStringExtra(EXTRA_REASON) ?: "always on")
            }
        }
        if (intent?.action != null) {
            updateNotification()
            runCatching { AmlaWidget.update(this) }
            AmlaTileService.requestUpdate(this)
        }
        return START_STICKY
    }

    private fun markStarted(reason: String) {
        AmlaBackgroundController.markStarted(reason)
        AudioController.reinitializeEffects()
        val prefs = AmlaPreferences(SharedPreferencesStore(applicationContext))
        if (prefs.softStartEnabled) {
            SoftStartController.onOutputDeviceChanged(
                applicationContext,
                true,
                prefs.softStartSeconds,
            )
        }
        lastPlaybackMs = System.currentTimeMillis()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val mode = AmlaPreferences(SharedPreferencesStore(applicationContext)).backgroundMode
        if (mode == BackgroundMode.MANUAL) stopWithReason("swiped away")
        super.onTaskRemoved(rootIntent)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        if (serviceInstance === this) serviceInstance = null
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenReceiver) }
            screenReceiverRegistered = false
        }
        if (headsetReceiverRegistered) {
            runCatching { unregisterReceiver(headsetPlugReceiver) }
            headsetReceiverRegistered = false
        }
        runCatching { audioManager.unregisterAudioDeviceCallback(deviceCallback) }
        runCatching { audioManager.unregisterAudioPlaybackCallback(playbackCallback) }
        idleHandler.removeCallbacks(stopRunnable)
        SoftStartController.cancel()
        NoiseGenerator.stop()
        SpectrumAnalyzer.stop()
        LiveInputProbe.stop()
        AudioController.release()
        AmlaBackgroundController.markStopped(
            stopReason.takeIf { it.isNotBlank() } ?: "killed by system",
        )
        stopReason = ""
        scope.cancel()
        runCatching { getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID) }
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, AmlaAudioService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Any connected personal audio output: Bluetooth earbuds, wired earphones,
     * USB headset/DAC, or external audio device — not just Bluetooth. */
    private fun connectedAudioGear(): AudioDevice? = runCatching {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .mapNotNull { AudioDevices.fromInfo(it) }
        AudioDevices.personalAudioDevice(devices)
    }.getOrNull()

    private fun buildNotification(): android.app.Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val settingsIntent = PendingIntent.getActivity(
            this,
            7,
            Intent(this, MainActivity::class.java).putExtra("open_settings", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val powerIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AmlaAudioService::class.java)
                .setAction(ACTION_POWER)
                .putExtra(EXTRA_POWER_ON, !AudioController.enabled),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val brandIntent = actionIntent(ACTION_BRAND_NEXT, 2)
        val modeIntent = actionIntent(ACTION_MODE_NEXT, 3)
        val prevIntent = actionIntent(ACTION_PREV, 4)
        val bassDownIntent = actionIntent(ACTION_BASS_DOWN, 5)
        val bassUpIntent = actionIntent(ACTION_BASS_UP, 6)
        val nextIntent = actionIntent(ACTION_NEXT, 8)

        val on = AudioController.enabled
        val connected = connectedAudioGear()
        val gearLabel = connected?.let { AudioDevices.notificationGearLabel(it) }
        val brand = AudioController.notificationBrand()
        val brandLabel = brand ?: getString(R.string.notif_brand_unset)
        val modeLabel = if (AudioController.profile.eqMode == com.amala.app.model.AdvancedEq.ADVANCED) {
            getString(R.string.notif_mode_advanced)
        } else {
            getString(R.string.notif_mode_normal)
        }
        val status = getString(if (on) R.string.notif_status_on else R.string.notif_status_off)
        val prefs = AmlaPreferences(SharedPreferencesStore(this))
        val curve = prefs.activeEqLabel
            .ifBlank { AudioController.profile.preset.label }
        val curveLine = getString(R.string.notif_curve_line, curve)

        if (prefs.notificationSafeMode) {
            return buildFallbackNotification(
                on, connected, brandLabel, modeLabel, status, curveLine,
                openApp, powerIntent, brandIntent, modeIntent,
            )
        }

        try {
        val collapsed = RemoteViews(packageName, R.layout.notification_amla_collapsed)
        val expanded = RemoteViews(packageName, R.layout.notification_amla_expanded)
        listOf(collapsed, expanded).forEach { views ->
            views.setTextViewText(R.id.notif_header_label, "Amla · now")
            views.setTextViewText(R.id.notif_status, status)
            views.setTextViewText(R.id.notif_curve, curveLine)
            views.setTextViewText(R.id.notif_power_label, if (on) "ON" else "OFF")
            views.setOnClickPendingIntent(R.id.notif_root, openApp)
            views.setOnClickPendingIntent(R.id.notif_power_btn, powerIntent)
        }
        expanded.apply {
            setTextViewText(
                R.id.notif_earbud_status,
                gearLabel ?: getString(R.string.notif_disconnected_short),
            )
            setTextColor(
                R.id.notif_earbud_status,
                if (connected != null) getColor(R.color.notif_connected) else getColor(R.color.notif_disconnected),
            )
            setImageViewResource(
                R.id.notif_earbud_dot,
                if (connected != null) R.drawable.notif_dot_green else R.drawable.notif_dot_red,
            )
            setTextViewText(R.id.notif_brand_label, brandLabel)
            setTextViewText(R.id.notif_mode_label, modeLabel)
            setOnClickPendingIntent(R.id.notif_brand_btn, brandIntent)
            setOnClickPendingIntent(R.id.notif_mode_btn, modeIntent)
            setOnClickPendingIntent(R.id.notif_bottom, openApp)
            setOnClickPendingIntent(R.id.notif_settings_btn, settingsIntent)
            setOnClickPendingIntent(R.id.notif_quick_prev, prevIntent)
            setOnClickPendingIntent(R.id.notif_quick_bass_down, bassDownIntent)
            setOnClickPendingIntent(R.id.notif_quick_bass_up, bassUpIntent)
            setOnClickPendingIntent(R.id.notif_quick_next, nextIntent)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_amla)
            .setContentTitle(status)
            .setContentText(curveLine)
            .setContentIntent(openApp)
            .setWhen(System.currentTimeMillis())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setCustomContentView(collapsed)
            .setCustomBigContentView(expanded)
            .setCustomHeadsUpContentView(collapsed)
            .build()
        } catch (error: Throwable) {
            // Never crash the app because a custom RemoteViews layout failed on
            // this manufacturer's notification shaper. Log locally and fall back.
            com.amala.app.CrashLogger.log("notif_custom_failed: ${error.javaClass.simpleName}: ${error.message}")
            return buildFallbackNotification(
                on, connected, brandLabel, modeLabel, status, curveLine,
                openApp, powerIntent, brandIntent, modeIntent,
            )
        }
    }

    private fun buildFallbackNotification(
        on: Boolean,
        connected: AudioDevice?,
        brandLabel: String,
        modeLabel: String,
        status: String,
        curveLine: String,
        openApp: PendingIntent,
        powerIntent: PendingIntent,
        brandIntent: PendingIntent,
        modeIntent: PendingIntent,
    ): android.app.Notification {
        val earbudLine = if (connected != null) {
            getString(R.string.notif_earbuds_connected, connected.displayName)
        } else {
            getString(R.string.notif_earbuds_disconnected)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_amla)
            .setContentTitle(status)
            .setContentText("$curveLine · $brandLabel · $modeLabel")
            .setSubText(earbudLine)
            .setContentIntent(openApp)
            .setWhen(System.currentTimeMillis())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "$status\n$curveLine\n$brandLabel\n$modeLabel\n$earbudLine",
            ))
            .addAction(if (on) R.drawable.ic_action_eq else android.R.drawable.ic_media_play,
                if (on) getString(R.string.notif_turn_off) else getString(R.string.notif_turn_on), powerIntent)
            .addAction(R.drawable.ic_stat_amla, brandLabel, brandIntent)
            .addAction(R.drawable.ic_action_eq, modeLabel, modeIntent)
            .addAction(R.drawable.ic_action_prev, getString(R.string.notif_quick_prev), actionIntent(ACTION_PREV, 4))
            .addAction(R.drawable.ic_action_bass_down, getString(R.string.notif_quick_bass_down), actionIntent(ACTION_BASS_DOWN, 5))
            .addAction(R.drawable.ic_action_bass_up, getString(R.string.notif_quick_bass_up), actionIntent(ACTION_BASS_UP, 6))
            .addAction(R.drawable.ic_action_next, getString(R.string.notif_quick_next), actionIntent(ACTION_NEXT, 8))
            .build()
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        when {
            Build.VERSION.SDK_INT >= 34 -> startForeground(
                NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> startForeground(NOTIFICATION_ID, notification, 0)
            else -> startForeground(NOTIFICATION_ID, notification)
        }
        runCatching { getSystemService(NotificationManager::class.java).cancel(PAUSED_NOTIFICATION_ID) }
    }

    private fun updateNotification() {
        runCatching {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
        }
    }

    companion object {
        @Volatile
        private var serviceInstance: AmlaAudioService? = null

        /** Resets the SMART silence clock when Amla becomes visibly foreground,
         * so the timeout counts from when the user leaves the app, not from an
         * earlier playback session. */
        fun noteAppVisible() {
            serviceInstance?.lastPlaybackMs = System.currentTimeMillis()
        }

        fun noteAppHidden() {
            serviceInstance?.scheduleIdleStopIfNeeded()
        }

        private const val CHANNEL_ID = "amla_audio"
        private const val NOTIFICATION_ID = 1001
        private const val REAPPLY_INTERVAL_MS = 5_000L
        private const val ACTION_STOP = "com.amala.app.STOP_SERVICE"
        private const val ACTION_START = "com.amala.app.START_SERVICE"
        private const val ACTION_REFRESH = "com.amala.app.REFRESH_NOTIFICATION"
        private const val EXTRA_REASON = "com.amala.app.EXTRA_START_REASON"
        private const val EXTRA_FOREGROUND_ALLOWED = "com.amala.app.EXTRA_FOREGROUND_ALLOWED"
        private const val EXTRA_POWER_ON = "com.amala.app.EXTRA_POWER_ON"
        private const val ACTION_POWER = "com.amala.app.NOTIF_POWER"
        private const val ACTION_BRAND_NEXT = "com.amala.app.NOTIF_BRAND_NEXT"
        private const val ACTION_MODE_NEXT = "com.amala.app.NOTIF_MODE_NEXT"

        fun refreshNotification(context: Context) {
            runCatching {
                context.startService(
                    Intent(context, AmlaAudioService::class.java).setAction(ACTION_REFRESH),
                )
            }
        }
        private const val PAUSED_NOTIFICATION_ID = 1002

        fun showPausedNotification(context: Context) {
            val manager = runCatching {
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            }.getOrNull() ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                )
                runCatching { manager.createNotificationChannel(channel) }
            }
            val tapIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    context,
                    9,
                    Intent(context, AmlaAudioService::class.java)
                        .setAction(ACTION_START)
                        .putExtra(EXTRA_FOREGROUND_ALLOWED, true)
                        .putExtra(EXTRA_REASON, "user tap"),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            } else {
                PendingIntent.getService(
                    context,
                    9,
                    Intent(context, AmlaAudioService::class.java).setAction(ACTION_START),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            }
            val openApp = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_amla)
                .setContentTitle(context.getString(R.string.paused_notification_title))
                .setContentText(context.getString(R.string.paused_notification_text))
                .setContentIntent(openApp)
                .addAction(R.drawable.ic_stat_amla, context.getString(R.string.notif_turn_on), tapIntent)
                .setAutoCancel(true)
                .build()
            runCatching { manager.notify(PAUSED_NOTIFICATION_ID, notification) }
        }
        private const val ACTION_TOGGLE = "com.amala.app.NOTIF_TOGGLE"
        private const val ACTION_PREV = "com.amala.app.NOTIF_PREV"
        private const val ACTION_NEXT = "com.amala.app.NOTIF_NEXT"
        private const val ACTION_BASS_UP = "com.amala.app.NOTIF_BASS_UP"
        private const val ACTION_BASS_DOWN = "com.amala.app.NOTIF_BASS_DOWN"

        fun start(context: Context, reason: String = "always on") {
            val legal = AmlaBackgroundController.isAppVisible() ||
                context is android.app.Activity ||
                Build.VERSION.SDK_INT < 31
            if (!legal) {
                // Android 12+ forbids starting an FGS from the background.
                showPausedNotification(context)
                return
            }
            val intent = Intent(context, AmlaAudioService::class.java)
                .putExtra(EXTRA_REASON, reason)
                .putExtra(EXTRA_FOREGROUND_ALLOWED, true)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (ex: IllegalStateException) {
                showPausedNotification(context)
            }
        }

        /** Called by MainActivity.onStart when the app becomes visibly foreground. */
        fun startIfNeededWhileVisible(context: Context) {
            if (AmlaBackgroundController.running.value) return
            val mode = AmlaPreferences(SharedPreferencesStore(context)).backgroundMode
            if (mode != com.amala.app.model.BackgroundMode.MANUAL) {
                start(context, if (mode == com.amala.app.model.BackgroundMode.SMART) "music mode" else "always on")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AmlaAudioService::class.java))
        }
    }
}
