package com.weravens.resoswitch.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.DetectionMethod
import com.weravens.resoswitch.data.model.ResolutionMode
import com.weravens.resoswitch.ui.MainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLogs: () -> Unit
) {
    val context = LocalContext.current
    val rootStatus by viewModel.rootStatus.collectAsStateWithLifecycle()
    val displayInfo by viewModel.displayInfo.collectAsStateWithLifecycle()
    val graphicsStatus by viewModel.graphicsStatus.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val runtime by viewModel.runtimeState.collectAsStateWithLifecycle()

    var showResetAllDialog by remember { mutableStateOf(false) }

    val hasNotificationPermission = remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission.value = granted
    }

    val nativeCount = profiles.values.count { it.mode == ResolutionMode.NATIVE_DOWNSCALE }
    val dynamicCount = profiles.values.count { it.mode == ResolutionMode.DYNAMIC_DISPLAY }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ResoSwitch",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Hybrid Per-App Resolution Manager",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(onClick = { viewModel.refreshAll(forceRootRefresh = true) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Segarkan")
                }
            }
        }

        // Root & KernelSU Status Card
        item {
            val containerColor = if (rootStatus.isGranted) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.errorContainer
            }
            val onContainerColor = if (rootStatus.isGranted) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onErrorContainer
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = containerColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (rootStatus.isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = onContainerColor
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (rootStatus.isGranted) {
                                "Root Aktif • ${rootStatus.managerHint}"
                            } else {
                                "Akses Root Belum Aktif"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onContainerColor
                        )
                    }

                    Text(
                        text = if (rootStatus.isGranted) {
                            "Android ${rootStatus.androidRelease} (API ${rootStatus.sdkInt}) • ${rootStatus.suVersion}"
                        } else {
                            "Buka KernelSU Manager → tab Superuser → cari ResoSwitch → aktifkan izin Superuser. Setelah itu tekan \"Cek Ulang Root\"."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = onContainerColor
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.refreshAll(forceRootRefresh = true) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = onContainerColor)
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cek Ulang Root")
                        }
                        if (rootStatus.isGranted) {
                            TextButton(
                                onClick = onNavigateToLogs,
                                colors = ButtonDefaults.textButtonColors(contentColor = onContainerColor)
                            ) {
                                Text("Diagnostik A17")
                            }
                        }
                    }
                }
            }
        }

        // Display Info Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.DisplaySettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Status Layar Saat Ini",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    val info = displayInfo
                    if (info != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Resolusi Fisik",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${info.physicalWidth} × ${info.physicalHeight}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${info.physicalDensity} DPI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (info.hasOverride) "Override Aktif" else "Status Aktif",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (info.hasOverride) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "${info.activeWidth} × ${info.activeHeight}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${info.activeDensity} DPI",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Belum dapat membaca ukuran layar. Pastikan izin root sudah aktif lalu tekan Segarkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Button(
                        onClick = { viewModel.resetDisplayNow() },
                        modifier = Modifier.fillMaxWidth(),
                        colors = if (displayInfo?.hasOverride == true) {
                            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                        } else {
                            ButtonDefaults.buttonColors()
                        }
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset Layar ke Asli")
                    }
                }
            }
        }

        // Renderer & ANGLE Status Card
        item {
            ElevatedCard(
                onClick = onNavigateToSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Renderer & ANGLE",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = graphicsStatus.activeBackend.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    val hwuiLabel = graphicsStatus.hwuiRenderer.ifBlank { "default ROM" }
                    val reLabel = graphicsStatus.renderEngineBackend.ifBlank { "default ROM" }
                    Text(
                        text = "HWUI: $hwuiLabel • RenderEngine: $reLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (graphicsStatus.surfaceFlingerBackend.isNotBlank()) {
                        Text(
                            text = "SurfaceFlinger: ${graphicsStatus.surfaceFlingerBackend}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val angleMode = when {
                        graphicsStatus.angleGlobalEnabled -> "Global Aktif"
                        graphicsStatus.anglePackages.isNotEmpty() -> "Per-App (${graphicsStatus.anglePackages.size} aplikasi)"
                        else -> "Nonaktif"
                    }
                    val angleRuntime = if (graphicsStatus.angleLoadingCount > 0 || graphicsStatus.angleInUseCount > 0) {
                        " • Loaded: ${graphicsStatus.angleLoadingCount} • In-use: ${graphicsStatus.angleInUseCount}"
                    } else {
                        ""
                    }
                    Text(
                        text = "ANGLE: $angleMode$angleRuntime",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (graphicsStatus.angleGlobalEnabled || graphicsStatus.angleInUseCount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        // Dynamic Watcher Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dynamic Display Watcher",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (settings.detectionMethod == DetectionMethod.ACCESSIBILITY) {
                                    "Mode deteksi: Accessibility Service"
                                } else {
                                    "Mode deteksi: Root Monitor (${settings.pollingIntervalMs}ms)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.watcherEnabled,
                            onCheckedChange = { enabled -> viewModel.toggleWatcher(enabled) }
                        )
                    }

                    val fgText = runtime.currentForegroundPackage ?: "Belum ada deteksi"
                    val activeOverride = runtime.activeDynamicProfile
                    val watcherStatusText = when {
                        runtime.watcherRunning && activeOverride != null -> {
                            val dpiLabel = if (activeOverride.autoDpi) "DPI otomatis" else "${activeOverride.customDpi} DPI"
                            "Service aktif • Override aktif: ${activeOverride.customWidth}×${activeOverride.customHeight} ($dpiLabel) • Foreground: $fgText"
                        }
                        runtime.watcherRunning ->
                            "Service aktif • Foreground: $fgText"
                        settings.watcherEnabled ->
                            "Watcher diaktifkan, tetapi service belum berjalan. Ketuk toggle untuk memulai ulang."
                        else ->
                            "Watcher nonaktif • Profil Native (Downscale/Upscale) tetap bekerja otomatis tanpa service."
                    }
                    Text(
                        text = watcherStatusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.watcherEnabled && !runtime.watcherRunning) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission.value) {
                        OutlinedButton(
                            onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        ) {
                            Text("Izinkan Notifikasi Kontrol Cepat")
                        }
                    }
                }
            }
        }

        // Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ElevatedCard(
                    onClick = onNavigateToApps,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$nativeCount",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Native Scale",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                ElevatedCard(
                    onClick = onNavigateToApps,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            Icons.Rounded.DisplaySettings,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "$dynamicCount",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Dynamic Display",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Quick Safe Global Display Test Card
        displayInfo?.let { info ->
            item {
                val presets = remember(info.physicalWidth, info.physicalHeight, info.physicalDensity) {
                    ValidationAndMath.buildDynamicPresets(
                        info.physicalWidth,
                        info.physicalHeight,
                        info.physicalDensity
                    )
                }
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Uji Cepat Resolusi (Otomatis Reset 10 dtk)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Ketuk preset untuk mengetes perubahan wm size + DPI secara aman dengan countdown pengaman.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            presets.forEach { preset ->
                                AssistChip(
                                    onClick = {
                                        viewModel.startSafeDisplayTest(
                                            width = preset.width,
                                            height = preset.height,
                                            dpi = preset.dpi
                                        )
                                    },
                                    label = { Text("${preset.label} (${preset.width}×${preset.height})") }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Danger / Cleanup Action
        item {
            OutlinedButton(
                onClick = { showResetAllDialog = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Reset Semua Profil & Layar")
            }
        }
    }

    if (showResetAllDialog) {
        AlertDialog(
            onDismissRequest = { showResetAllDialog = false },
            title = { Text("Reset Semua Profil?") },
            text = {
                Text("Semua konfigurasi Native Downscale (am compat & game_overlay) akan di-reset, seluruh profil Dynamic Display dihapus, dan layar dikembalikan ke resolusi asli.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetAllDialog = false
                        viewModel.resetAllProfiles()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Reset Semua")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetAllDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }
}
