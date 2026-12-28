package com.amala.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import android.content.ClipData
import android.content.Intent
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amala.app.CrashLogger
import com.amala.app.R
import com.amala.app.ui.theme.AmlaTheme
import com.amala.app.viewmodel.MainViewModel
import com.amala.app.viewmodel.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmlaApp(
    viewModel: MainViewModel = viewModel(),
    startSettings: Boolean = false,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val playerViewModel = viewModel<PlayerViewModel>()
    val miniPlayerState by playerViewModel.miniState.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(if (startSettings) Screen.SETTINGS else Screen.HOME) }
    var homeScrollSignal by remember { mutableStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var crashDialogReport by remember { mutableStateOf(ui.crashReport) }

    LaunchedEffect(screen) {
        CrashLogger.setScreen(screen.name)
        CrashLogger.log("screen=${screen.name}")
    }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.setAppVisible(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.setAppVisible(false) }

    LaunchedEffect(ui.message) {
        ui.message?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    AmlaTheme(themeMode = ui.themeMode, accentColor = ui.accentColor) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    Modifier.padding(end = 8.dp),
                                )
                                Column {
                                    Text(text = "Amla", style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        text = stringResource(R.string.amla_tagline),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = {
                                screen = Screen.HOME
                                homeScrollSignal++
                            }) {
                                Icon(
                                    Icons.Filled.Home,
                                    contentDescription = stringResource(R.string.nav_home),
                                )
                            }
                            IconButton(onClick = { screen = Screen.EQ_FOLDER }) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = stringResource(R.string.nav_folder),
                                )
                            }
                            IconButton(onClick = { screen = Screen.VISUALIZER }) {
                                Icon(
                                    Icons.Filled.BarChart,
                                    contentDescription = "Visualizer",
                                )
                            }
                            IconButton(onClick = { screen = Screen.ABOUT }) {
                                Icon(
                                    Icons.Filled.Info,
                                    contentDescription = stringResource(R.string.nav_about),
                                )
                            }
                            IconButton(onClick = { screen = Screen.SETTINGS }) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = stringResource(R.string.nav_settings),
                                )
                            }
                        },
                    )
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { padding ->
                Column(modifier = Modifier.padding(padding)) {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(140))
                        },
                        label = "Amla screen",
                    ) { target ->
                        when (target) {
                            Screen.HOME -> EqFolderHomeScreen(
                                viewModel,
                                onOpenFolder = { screen = Screen.EQ_FOLDER },
                                scrollToTopSignal = homeScrollSignal,
                                onOpenTools = { target -> screen = target },
                            )
                            Screen.EQ_FOLDER -> Eq314Screen(viewModel) { screen = Screen.HOME }
                            Screen.AMLA_PLAYER -> PlayerScreen(playerViewModel)
                            Screen.SETTINGS -> SettingsScreen(ui, viewModel)
                            Screen.ABOUT -> AboutScreen(ui, viewModel)
                            Screen.VISUALIZER -> VisualizerScreen(
                                viewModel,
                                onOpenPlayer = { screen = Screen.AMLA_PLAYER },
                            )
                            Screen.PRESETS -> PresetsScreen(viewModel)
                            Screen.EFFECTS -> EffectsScreen(viewModel)
                            Screen.DEVICE_PROFILES -> DeviceProfilesScreen(viewModel)
                            Screen.HEARING_TEST -> HearingTestScreen(viewModel)
                            Screen.BACKUP -> BackupScreen(viewModel)
                        }
                    }
                    if (miniPlayerState.current != null) {
                        MiniPlayer(miniPlayerState) { screen = Screen.AMLA_PLAYER }
                    }
                }
            }
        }
    }

    crashDialogReport?.let { report ->
        AlertDialog(
            onDismissRequest = { crashDialogReport = null },
            title = { Text(stringResource(R.string.crash_dialog_title)) },
            text = {
                Text(
                    text = report.take(1_500),
                    style = MaterialTheme.typography.labelSmall,
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.clearCrashReport()
                        crashDialogReport = null
                    }) {
                        Text(stringResource(R.string.delete))
                    }
                    TextButton(onClick = {
                        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        manager.setPrimaryClip(ClipData.newPlainText("Amla crash report", report))
                        viewModel.setMessage(context.getString(R.string.crash_copied))
                        crashDialogReport = null
                    }) {
                        Text(stringResource(R.string.copy))
                    }
                    TextButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, report)
                                },
                            )
                        }
                    }) {
                        Text(stringResource(R.string.crash_share))
                    }
                    TextButton(onClick = { crashDialogReport = null }) {
                        Text(stringResource(R.string.close))
                    }
                }
            },
        )
    }
}
