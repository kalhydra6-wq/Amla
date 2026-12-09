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
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import android.content.ClipData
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.amala.app.CrashLogger
import com.amala.app.R
import com.amala.app.ui.theme.AmlaTheme
import com.amala.app.viewmodel.MainViewModel
import com.amala.app.viewmodel.PlayerViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmlaApp(viewModel: MainViewModel = viewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val playerViewModel = viewModel<PlayerViewModel>()
    val miniPlayerState by playerViewModel.miniState.collectAsStateWithLifecycle()
    var screen by remember { mutableStateOf(Screen.EQUALIZER) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var crashDialogReport by remember { mutableStateOf(ui.crashReport) }

    LaunchedEffect(screen) { CrashLogger.setScreen(screen.name) }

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
                            IconButton(onClick = { screen = Screen.SETTINGS }) {
                                Icon(Icons.Filled.Settings, contentDescription = "Settings")
                            }
                        },
                    )
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { padding ->
                Column(modifier = Modifier.padding(padding)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Screen.entries.forEach { entry ->
                            val selected = entry == screen
                            Card(
                                modifier = Modifier
                                    .width(108.dp)
                                    .height(44.dp)
                                    .clickable { screen = entry },
                                shape = MaterialTheme.shapes.medium,
                                colors = androidx.compose.material3.CardDefaults.cardColors(
                                    containerColor = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    },
                                ),
                            ) {
                                Box(
                                    Modifier.fillMaxSize().padding(horizontal = 6.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        entry.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(140))
                        },
                        label = "Amla screen",
                    ) { target ->
                        when (target) {
                            Screen.EQUALIZER -> EqualizerScreen(ui, viewModel)
                            Screen.AMLA_PLAYER -> PlayerScreen(playerViewModel)
                            Screen.PA_CEQ -> PaCeqScreen(viewModel)
                            Screen.PROFILES -> ProfilesScreen(ui, viewModel)
                            Screen.GEAR_LOCKER -> GearLockerScreen(ui, viewModel)
                            Screen.MERI_AWAZ -> MeriAwaazScreen(ui, viewModel)
                            Screen.SETTINGS -> SettingsScreen(ui, viewModel)
                            Screen.ABOUT -> AboutScreen(ui, viewModel)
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
                    TextButton(onClick = { crashDialogReport = null }) {
                        Text(stringResource(R.string.close))
                    }
                }
            },
        )
    }
}
