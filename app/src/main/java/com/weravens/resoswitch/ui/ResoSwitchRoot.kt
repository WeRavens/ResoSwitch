package com.weravens.resoswitch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weravens.resoswitch.ui.screens.AppsScreen
import com.weravens.resoswitch.ui.screens.DashboardScreen
import com.weravens.resoswitch.ui.screens.LogsScreen
import com.weravens.resoswitch.ui.screens.SettingsScreen

enum class NavTab(val label: String, val icon: ImageVector) {
    HOME("Beranda", Icons.Rounded.Home),
    APPS("Aplikasi", Icons.Rounded.Apps),
    SETTINGS("Pengaturan", Icons.Rounded.Settings),
    LOGS("Log", Icons.Rounded.Terminal)
}

@Composable
fun ResoSwitchRoot(viewModel: MainViewModel) {
    var selectedTab by rememberSaveable { mutableStateOf(NavTab.HOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val testCountdown by viewModel.testCountdown.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAccessibilityState()
                viewModel.syncWatcherService()
                viewModel.refreshGraphicsStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessage.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            NavTab.HOME -> DashboardScreen(
                viewModel = viewModel,
                contentPadding = innerPadding,
                onNavigateToApps = { selectedTab = NavTab.APPS },
                onNavigateToSettings = { selectedTab = NavTab.SETTINGS },
                onNavigateToLogs = { selectedTab = NavTab.LOGS }
            )
            NavTab.APPS -> AppsScreen(
                viewModel = viewModel,
                contentPadding = innerPadding
            )
            NavTab.SETTINGS -> SettingsScreen(
                viewModel = viewModel,
                contentPadding = innerPadding
            )
            NavTab.LOGS -> LogsScreen(
                viewModel = viewModel,
                contentPadding = innerPadding
            )
        }
    }

    testCountdown?.let { countdown ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelTestAndReset() },
            title = { Text("Konfirmasi Resolusi Baru") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Target: ${countdown.targetSummary}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Jika tampilan terlihat tidak normal atau sulit disentuh, tunggu ${countdown.remainingSeconds} detik agar otomatis kembali ke resolusi asli.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    LinearProgressIndicator(
                        progress = { countdown.remainingSeconds.toFloat() / countdown.totalSeconds.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.confirmKeepTest() }) {
                    Text("Pertahankan")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelTestAndReset() }) {
                    Text("Reset (${countdown.remainingSeconds}d)")
                }
            }
        )
    }
}
