package com.amala.app

import android.app.Application
import com.amala.app.audio.AudioController
import com.amala.app.data.AmlaPreferences
import com.amala.app.data.SharedPreferencesStore

class AmlaApplication : Application() {
    companion object {
        @Volatile
        var appContext: android.content.Context? = null
            private set
    }

    override fun onCreate() {
        super.onCreate()
        appContext = this
        CrashLogger.install(this)
        val preferences = AmlaPreferences(SharedPreferencesStore(this))
        preferences.migrateBackgroundOnce()
        preferences.migrateThemeOnce()
        com.amala.app.data.SoundEventRepository.initialize(this)
        com.amala.app.data.GearRepository.initialize(this)
        AudioController.initialize(this)
        // Do NOT start the foreground audio service from Application.onCreate():
        // on Android 12+ the process may be recreated in the background, where
        // startForeground() throws ForegroundServiceStartNotAllowedException.
        // MainActivity/AmlaApp starts it only when the app is visibly open,
        // or the user taps the "Amla is paused" notification.
    }
}
