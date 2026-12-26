package com.weravens.resoswitch.ui.screens

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.weravens.resoswitch.core.ValidationAndMath
import com.weravens.resoswitch.data.model.AppProfile
import com.weravens.resoswitch.data.model.DisplayInfo
import com.weravens.resoswitch.data.model.InstalledAppInfo
import com.weravens.resoswitch.data.model.ResolutionMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppProfileSheet(
    app: InstalledAppInfo,
    existingProfile: AppProfile?,
    displayInfo: DisplayInfo?,
    defaultForceStop: Boolean,
    onDismiss: () -> Unit,
    onSave: (AppProfile, Boolean) -> Unit,
    onDelete: () -> Unit,
    onTestDynamic: (Int, Int, Int?) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val physW = displayInfo?.physicalWidth ?: 1080
    val physH = displayInfo?.physicalHeight ?: 2400
    val physDpi = displayInfo?.physicalDensity ?: 420

    var mode by remember { mutableStateOf(existingProfile?.mode ?: ResolutionMode.DISABLED) }
    var downscalePercent by remember {
        mutableIntStateOf(
            ValidationAndMath.normalizeDownscalePercent(existingProfile?.downscalePercent ?: 75)
        )
    }
    var nativeUpscale by remember { mutableStateOf(existingProfile?.nativeUpscale ?: false) }
    var applyGameOverlay by remember {
        mutableStateOf(existingProfile?.applyGameOverlay ?: app.isGame)
    }
    var targetFps by remember { mutableIntStateOf(existingProfile?.targetFps ?: 0) }
    var forceStop by remember { mutableStateOf(defaultForceStop) }
    var useAngle by remember { mutableStateOf(existingProfile?.useAngle ?: false) }

    var widthText by remember {
        mutableStateOf((existingProfile?.customWidth ?: (physW * 2 / 3)).toString())
    }
    var heightText by remember {
        mutableStateOf((existingProfile?.customHeight ?: (physH * 2 / 3)).toString())
    }
    var keepAspect by remember { mutableStateOf(existingProfile?.keepAspectRatio ?: true) }
    var autoDpi by remember { mutableStateOf(existingProfile?.autoDpi ?: true) }
    var dpiText by remember {
        mutableStateOf(
            (existingProfile?.customDpi ?: ValidationAndMath.calculateAutoDpi(
                physW,
                physH,
                physDpi,
                existingProfile?.customWidth ?: (physW * 2 / 3),
                existingProfile?.customHeight ?: (physH * 2 / 3)
            )).toString()
        )
    }

    val parsedW = ValidationAndMath.clampWidth(widthText.toIntOrNull() ?: physW)
    val parsedH = ValidationAndMath.clampHeight(heightText.toIntOrNull() ?: physH)
    val computedAutoDpi = ValidationAndMath.calculateAutoDpi(physW, physH, physDpi, parsedW, parsedH)
    val finalDpi = if (autoDpi) computedAutoDpi else ValidationAndMath.clampDpi(dpiText.toIntOrNull() ?: physDpi)

    val presets = remember(physW, physH, physDpi) {
        ValidationAndMath.buildDynamicPresets(physW, physH, physDpi)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = app.label,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val modes = listOf(
                ResolutionMode.DISABLED to "Nonaktif",
                ResolutionMode.NATIVE_DOWNSCALE to "Native",
                ResolutionMode.DYNAMIC_DISPLAY to "Dynamic"
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                modes.forEachIndexed { index, (itemMode, label) ->
                    SegmentedButton(
                        selected = mode == itemMode,
                        onClick = { mode = itemMode },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                    ) {
                        Text(label)
                    }
                }
            }

            when (mode) {
                ResolutionMode.DISABLED -> {
                    Text(
                        text = "Aplikasi berjalan di resolusi bawaan tanpa perubahan compat maupun override layar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                ResolutionMode.NATIVE_DOWNSCALE -> {
                    val scaleMultiplier = ValidationAndMath.effectiveNativeScaleMultiplier(downscalePercent, nativeUpscale)
                    val effectivePct = ValidationAndMath.effectiveNativeScalePercent(downscalePercent, nativeUpscale)
                    val effectiveW = (physW * scaleMultiplier).roundToInt()
                    val effectiveH = (physH * scaleMultiplier).roundToInt()

                    Text(
                        text = "Per-app murni via am compat (SystemUI, keyboard & status bar tetap tajam tanpa kedip).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    val directionModes = listOf(
                        false to "Downscale (30–90%)",
                        true to "Upscale (111–333%)"
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        directionModes.forEachIndexed { index, (isUp, label) ->
                            SegmentedButton(
                                selected = nativeUpscale == isUp,
                                onClick = {
                                    nativeUpscale = isUp
                                    if (isUp && downscalePercent < 70) {
                                        downscalePercent = 80
                                    }
                                },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = directionModes.size)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (nativeUpscale) "Skala Upscale: $effectivePct%" else "Skala Render: $effectivePct%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "≈ ${effectiveW}×${effectiveH}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (!nativeUpscale) {
                        Slider(
                            value = downscalePercent.toFloat(),
                            onValueChange = {
                                downscalePercent = ValidationAndMath.normalizeDownscalePercent(it.roundToInt())
                            },
                            valueRange = 30f..90f,
                            steps = 11
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(50, 60, 70, 75, 80, 85, 90).forEach { pct ->
                                FilterChip(
                                    selected = downscalePercent == pct,
                                    onClick = { downscalePercent = pct },
                                    label = { Text("$pct%") }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Terapkan juga Game Overlay", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    "Tambahan cmd game / game_overlay untuk game (opsional)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = applyGameOverlay,
                                onCheckedChange = { applyGameOverlay = it }
                            )
                        }

                        if (applyGameOverlay) {
                            Text(
                                text = "Target FPS Game Overlay",
                                style = MaterialTheme.typography.labelLarge
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ValidationAndMath.SUPPORTED_FPS_OPTIONS.forEach { fps ->
                                    FilterChip(
                                        selected = targetFps == fps,
                                        onClick = { targetFps = fps },
                                        label = { Text(if (fps == 0) "Default" else "$fps FPS") }
                                    )
                                }
                            }
                        }
                    } else {
                        val upList = ValidationAndMath.NATIVE_UPSCALE_BASE_PERCENTS
                        val currentIndex = upList.indexOf(
                            ValidationAndMath.normalizeDownscalePercent(downscalePercent)
                        ).coerceAtLeast(0)

                        Slider(
                            value = currentIndex.toFloat(),
                            onValueChange = { rawIdx ->
                                val idx = rawIdx.roundToInt().coerceIn(0, upList.lastIndex)
                                downscalePercent = upList[idx]
                            },
                            valueRange = 0f..upList.lastIndex.toFloat(),
                            steps = upList.size - 2
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(90, 85, 80, 75, 70, 65, 60, 50).forEach { basePct ->
                                val labelPct = ValidationAndMath.effectiveNativeScalePercent(basePct, true)
                                FilterChip(
                                    selected = downscalePercent == basePct,
                                    onClick = { downscalePercent = basePct },
                                    label = { Text("$labelPct%") }
                                )
                            }
                        }

                        if (ValidationAndMath.isHighGpuLoadUpscale(downscalePercent, true)) {
                            Text(
                                text = "Peringatan: Skala ≥ 167% meningkatkan beban GPU & VRAM secara drastis dan dapat menyebabkan lag atau crash pada sebagian game.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            Text(
                                text = "Catatan: Native Upscale (DOWNSCALED_INVERSE) membutuhkan Android 14 (API 34) atau lebih baru.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Text(
                            text = "Catatan: Game Overlay (cmd game) hanya berlaku untuk Downscale; Upscale dijalankan murni via am compat (DOWNSCALED_INVERSE).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Force-stop setelah terapkan", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Agar resolusi baru langsung aktif saat app dibuka ulang",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = forceStop,
                            onCheckedChange = { forceStop = it }
                        )
                    }
                }

                ResolutionMode.DYNAMIC_DISPLAY -> {
                    Text(
                        text = "Mengubah wm size & wm density otomatis saat aplikasi dibuka, lalu otomatis reset saat keluar atau layar mati.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Text("Preset Cepat (Rasio Asli)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        presets.forEach { preset ->
                            AssistChip(
                                onClick = {
                                    widthText = preset.width.toString()
                                    heightText = preset.height.toString()
                                    dpiText = preset.dpi.toString()
                                },
                                label = { Text("${preset.label} · ${preset.width}×${preset.height}") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = widthText,
                            onValueChange = { raw ->
                                val filtered = raw.filter { it.isDigit() }
                                widthText = filtered
                                val wVal = filtered.toIntOrNull()
                                if (keepAspect && wVal != null && wVal >= ValidationAndMath.MIN_WIDTH) {
                                    heightText = ValidationAndMath.calculateProportionalHeight(physW, physH, wVal).toString()
                                }
                            },
                            label = { Text("Lebar (W)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { raw ->
                                heightText = raw.filter { it.isDigit() }
                            },
                            label = { Text("Tinggi (H)") },
                            enabled = !keepAspect,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kunci Rasio Asli (${physW}×${physH})", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = keepAspect,
                            onCheckedChange = { locked ->
                                keepAspect = locked
                                if (locked) {
                                    heightText = ValidationAndMath.calculateProportionalHeight(physW, physH, parsedW).toString()
                                }
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DPI Otomatis", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Rekomendasi proporsional: $computedAutoDpi DPI",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoDpi, onCheckedChange = { autoDpi = it })
                    }

                    if (!autoDpi) {
                        OutlinedTextField(
                            value = dpiText,
                            onValueChange = { raw -> dpiText = raw.filter { it.isDigit() } },
                            label = { Text("DPI Kustom (120–960)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Text(
                        text = "Catatan: Orientasi otomatis diselaraskan dengan orientasi fisik layar saat wm size diterapkan agar gambar tidak tertarik.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedButton(
                        onClick = { onTestDynamic(parsedW, parsedH, finalDpi) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Uji 10 Detik (${parsedW}×${parsedH} @ $finalDpi DPI)")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Paksa ANGLE (GL → Vulkan)",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Jalankan OpenGL ES aplikasi ini di atas Vulkan (aktif saat app dibuka ulang).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = useAngle,
                    onCheckedChange = { useAngle = it }
                )
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    val profile = AppProfile(
                        packageName = app.packageName,
                        mode = mode,
                        downscalePercent = ValidationAndMath.normalizeDownscalePercent(downscalePercent),
                        nativeUpscale = nativeUpscale,
                        applyGameOverlay = if (nativeUpscale) false else applyGameOverlay,
                        targetFps = targetFps,
                        customWidth = parsedW,
                        customHeight = parsedH,
                        autoDpi = autoDpi,
                        customDpi = finalDpi,
                        keepAspectRatio = keepAspect,
                        useAngle = useAngle
                    )
                    onSave(profile, forceStop)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    when (mode) {
                        ResolutionMode.NATIVE_DOWNSCALE -> "Simpan & Terapkan"
                        ResolutionMode.DYNAMIC_DISPLAY -> "Simpan Profil Dynamic"
                        ResolutionMode.DISABLED -> if (useAngle) "Simpan (ANGLE)" else "Simpan (Nonaktif)"
                    }
                )
            }

            if (existingProfile != null) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus & Reset Profil")
                }
            }
        }
    }
}
