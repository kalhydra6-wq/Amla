package com.amala.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amala.app.audio.AmlaAudioService
import com.amala.app.audio.AmlaBackgroundController
import com.amala.app.ui.AmlaApp
import com.amala.app.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AmlaBackgroundController.setAppVisible(true)
        if (intent?.getBooleanExtra("start_amla", false) == true) {
            AmlaAudioService.start(this, "user tap")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
        }
        val startSettings = intent?.getBooleanExtra("open_settings", false) == true
        setContent {
            AmlaApp(
                viewModel = viewModel<MainViewModel>(),
                startSettings = startSettings,
            )
        }
    }

    override fun onStart() {
        super.onStart()
        AmlaBackgroundController.setAppVisible(true)
        AmlaAudioService.startIfNeededWhileVisible(this)
    }

    override fun onStop() {
        AmlaBackgroundController.setAppVisible(false)
        super.onStop()
    }
}
