package com.weravens.resoswitch.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.weravens.resoswitch.data.model.DetectionMethod
import com.weravens.resoswitch.data.model.GraphicsBackend
import com.weravens.resoswitch.ui.MainViewModel

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val accessibilityEnabled by viewModel.accessibilityEnabled.collectAsStateWithLifecycle()
    val graphicsStatus by viewModel.graphicsStatus.collectAsStateWithLifecycle()

    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var exportedJson by remember { mutableStateOf("") }
    var importInput by remember { mutableStateOf("") }
    var pendingBackend by remember { mutableStateOf<GraphicsBackend?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Pengaturan",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Detection Method Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Metode Deteksi Aplikasi Aktif",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.updateSettings { it.copy(detectionMethod = DetectionMethod.ROOT_POLLING) }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.detectionMethod == DetectionMethod.ROOT_POLLING,
                            onClick = {
                                viewModel.updateSettings { it.copy(detectionMethod = DetectionMethod.ROOT_POLLING) }
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Root Monitor (dumpsys)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                "Default, tanpa izin Aksesibilitas. Otomatis berhenti polling saat layar mati.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (settings.detectionMethod == DetectionMethod.ROOT_POLLING) {
                        Text("Interval Polling", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(500L, 750L, 1000L, 1500L).forEach { interval ->
                                FilterChip(
                                    selected = settings.pollingIntervalMs == interval,
                                    onClick = {
                                        viewModel.updateSettings { it.copy(pollingIntervalMs = interval) }
                                    },
                                    label = { Text("${interval}ms") }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.updateSettings { it.copy(detectionMethod = DetectionMethod.ACCESSIBILITY) }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.detectionMethod == DetectionMethod.ACCESSIBILITY,
                            onClick = {
                                viewModel.updateSettings { it.copy(detectionMethod = DetectionMethod.ACCESSIBILITY) }
                            }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                "Accessibility Service (${if (accessibilityEnabled) "Aktif" else "Belum Aktif"})",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Event-driven & hemat baterai. Tidak membaca isi layar.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.enableAccessibilityViaRoot() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Aktifkan via Root")
                        }
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Buka Pengaturan")
                        }
                    }
                }
            }
        }

        // Graphics API (OpenGL ES / Vulkan) & ANGLE Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Renderer Sistem (OpenGL ES / Vulkan)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val hwuiLabel = graphicsStatus.hwuiRenderer.ifBlank { "default ROM" }
                    val reLabel = graphicsStatus.renderEngineBackend.ifBlank { "default ROM" }
                    Text(
                        text = "Aktif: ${graphicsStatus.activeBackend.label} • HWUI: $hwuiLabel • RenderEngine: $reLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val backends = listOf(
                        GraphicsBackend.DEFAULT to "Default",
                        GraphicsBackend.OPENGL to "OpenGL ES",
                        GraphicsBackend.VULKAN to "Vulkan"
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        backends.forEachIndexed { index, (backend, label) ->
                            SegmentedButton(
                                selected = graphicsStatus.activeBackend == backend,
                                onClick = { pendingBackend = backend },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = backends.size)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    Text(
                        text = "Catatan: Penggantian renderer memicu soft reboot (stop/start framework) agar SurfaceFlinger & SystemUI benar-benar memuat API baru. Properti debug.* bersifat sementara dan kembali ke default saat reboot penuh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // ANGLE (GL-on-Vulkan) Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ANGLE (OpenGL ES → Vulkan)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    SettingSwitchRow(
                        title = "Paksa ANGLE Global",
                        subtitle = "Menerjemahkan semua aplikasi/game OpenGL ES ke Vulkan. Sebaiknya uji per-aplikasi terlebih dahulu.",
                        checked = graphicsStatus.angleGlobalEnabled,
                        onCheckedChange = { enabled -> viewModel.setGlobalAngle(enabled) }
                    )
                    val perAppCount = graphicsStatus.anglePackages.size
                    Text(
                        text = if (perAppCount == 0) {
                            "Per-aplikasi: belum ada (atur dari tab Aplikasi → buka aplikasi → Paksa ANGLE)."
                        } else {
                            "Per-aplikasi aktif ($perAppCount): ${graphicsStatus.anglePackages.joinToString(", ")}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { viewModel.resetAllAngle() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Semua ANGLE")
                    }
                }
            }
        }

        // Safety & Behavior Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Pengaman & Perilaku",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    SettingSwitchRow(
                        title = "Auto-Reset saat layar mati",
                        subtitle = "Mengembalikan wm size & DPI asli saat screen off.",
                        checked = settings.resetOnScreenOff,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(resetOnScreenOff = checked) }
                        }
                    )

                    SettingSwitchRow(
                        title = "Auto-Reset saat Boot",
                        subtitle = "Pengaman agar resolusi selalu normal setelah restart HP.",
                        checked = settings.resetOnBoot,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(resetOnBoot = checked) }
                        }
                    )

                    SettingSwitchRow(
                        title = "Mulai Watcher saat Boot",
                        subtitle = "Otomatis menjalankan pemantau Dynamic Display setelah booting.",
                        checked = settings.startWatcherOnBoot,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(startWatcherOnBoot = checked) }
                        }
                    )

                    SettingSwitchRow(
                        title = "Default Force-Stop (Native)",
                        subtitle = "Tutup paksa aplikasi target saat menerapkan Native Downscale.",
                        checked = settings.autoForceStopOnNativeApply,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(autoForceStopOnNativeApply = checked) }
                        }
                    )

                    Text("Debounce Perpindahan Aplikasi", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(250L, 350L, 500L).forEach { debounce ->
                            FilterChip(
                                selected = settings.switchDebounceMs == debounce,
                                onClick = {
                                    viewModel.updateSettings { it.copy(switchDebounceMs = debounce) }
                                },
                                label = { Text("${debounce}ms") }
                            )
                        }
                    }
                }
            }
        }

        // Backup & Restore Card
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Cadangkan & Pulihkan (JSON)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Ekspor atau impor seluruh profil aplikasi dan pengaturan dalam format JSON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                exportedJson = viewModel.exportBackupJson()
                                showExportDialog = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ekspor JSON")
                        }
                        OutlinedButton(
                            onClick = {
                                importInput = ""
                                showImportDialog = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Impor JSON")
                        }
                    }
                }
            }
        }

        // Quick Settings Tile Guidance
        item {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Quick Settings Tiles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tarik panel notifikasi → Edit Tile → tambahkan \"ResoSwitch Watcher\" (toggle cepat) dan \"Reset Resolusi\" (reset darurat 1-tap).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Ekspor Profil JSON") },
            text = {
                OutlinedTextField(
                    value = exportedJson,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 12,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("ResoSwitch Backup", exportedJson))
                    showExportDialog = false
                }) {
                    Text("Salin & Tutup")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Impor Profil JSON") },
            text = {
                OutlinedTextField(
                    value = importInput,
                    onValueChange = { importInput = it },
                    placeholder = { Text("Tempel JSON backup ResoSwitch di sini...") },
                    minLines = 6,
                    maxLines = 12,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.importBackupJson(importInput)
                    showImportDialog = false
                }) {
                    Text("Impor")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Batal")
                }
            }
        )
    }

    pendingBackend?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingBackend = null },
            title = { Text("Ganti Renderer ke ${target.label}?") },
            text = {
                Text(
                    "Peringatan: Perubahan ini akan langsung melakukan soft reboot (me-restart SurfaceFlinger, SystemUI & Launcher) sekitar 10–15 detik agar ${target.label} benar-benar aktif.\n\n" +
                        "Karena memakai properti runtime (debug.hwui.renderer & debug.renderengine.backend), pengaturan ini akan kembali ke default ROM jika HP di-reboot penuh (aman jika terjadi glitch)."
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingBackend = null
                    viewModel.applyGraphicsBackend(target)
                }) {
                    Text("Terapkan & Soft Reboot")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingBackend = null }) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
