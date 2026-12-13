package com.amala.app

import android.app.Application
import com.amala.app.audio.AmlaAudioService
import com.amala.app.audio.AudioController
import com.amala.app.data.AmlaPreferences
import com.amala.app.data.SharedPreferencesStore

class AmlaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
        val preferences = AmlaPreferences(SharedPreferencesStore(this))
        preferences.migrateBackgroundOnce()
        preferences.migrateThemeOnce()
        com.amala.app.data.SoundEventRepository.initialize(this)
        com.amala.app.data.GearRepository.initialize(this)
        AudioController.initialize(this)
        when (preferences.backgroundMode) {
            com.amala.app.model.BackgroundMode.ALWAYS -> AmlaAudioService.start(this, "always on")
            com.amala.app.model.BackgroundMode.SMART -> AmlaAudioService.start(this, "music mode")
            com.amala.app.model.BackgroundMode.MANUAL -> Unit // started by the UI when visible
        }
    }
}
