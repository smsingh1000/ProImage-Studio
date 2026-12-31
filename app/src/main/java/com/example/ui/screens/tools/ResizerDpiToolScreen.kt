package com.example.ui.screens.tools

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import java.util.Locale

@Composable
fun ResizerDpiToolScreen(
    vm: MainViewModel,
    dpiOnlyMode: Boolean,
    primaryImage: SourceImage?,
    bulkImages: List<SourceImage>,
    isProcessing: Boolean,
    onPickMultiple: () -> Unit
) {
    var selectedUnit by remember { mutableStateOf(ResizeUnit.PX) }
    var dpiText by remember { mutableStateOf("300") }
    var widthText by remember(primaryImage?.uri) { mutableStateOf(primaryImage?.width?.toString() ?: "800") }
    var heightText by remember(primaryImage?.uri) { mutableStateOf(primaryImage?.height?.toString() ?: "600") }
    var lockAspect by remember { mutableStateOf(true) }
    var outputFormat by remember { mutableStateOf("JPG") }

    val dpiPresets = listOf(100, 200, 300, 600)
    var dpiPresetIdx by remember { mutableIntStateOf(2) }

    ImagePickerBanner(
        source = primaryImage,
        bulkCount = bulkImages.size,
        allowMultiple = !dpiOnlyMode,
        onPickSingle = onPickMultiple,
        onPickMultiple = onPickMultiple
    )

    if (dpiOnlyMode) {
        SectionCard(title = "Current DPI Metadata") {
            Text(
                text = if (primaryImage != null) {
                    "Detected header DPI: ${primaryImage.dpi?.let { "$it DPI" } ?: "Not set (defaults to 72/96 DPI)"} • Format: ${primaryImage.formatLabel}"
                } else {
                    "Load any JPG or PNG image to inspect its real binary DPI header."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    SectionCard(title = if (dpiOnlyMode) "Convert DPI Header (Real JFIF / pHYs)" else "Dimensions & Print Unit") {
        if (!dpiOnlyMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ResizeUnit.entries.forEach { unit ->
                    FilterChip(
                        selected = selectedUnit == unit,
                        onClick = {
                            val currentDpi = dpiText.toIntOrNull() ?: 300
                            val wPx = DpiEngine.convertToPx(widthText.toFloatOrNull() ?: 800f, selectedUnit, currentDpi)
                            val hPx = DpiEngine.convertToPx(heightText.toFloatOrNull() ?: 600f, selectedUnit, currentDpi)
                            selectedUnit = unit
                            val fmtStr = if (unit == ResizeUnit.PX) "%.0f" else "%.2f"
                            widthText = String.format(Locale.US, fmtStr, DpiEngine.convertFromPx(wPx, unit, currentDpi))
                            heightText = String.format(Locale.US, fmtStr, DpiEngine.convertFromPx(hPx, unit, currentDpi))
                        },
                        label = { Text(unit.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = widthText,
                    onValueChange = { raw ->
                        val clean = raw.filter { it.isDigit() || it == '.' }
                        widthText = clean
                        if (lockAspect && primaryImage != null) {
                            val wVal = clean.toFloatOrNull()
                            if (wVal != null && wVal > 0f) {
                                val ratio = primaryImage.height.toFloat() / primaryImage.width.toFloat()
                                val fmtStr = if (selectedUnit == ResizeUnit.PX) "%.0f" else "%.2f"
                                heightText = String.format(Locale.US, fmtStr, wVal * ratio)
                            }
                        }
                    },
                    label = { Text("Width (${selectedUnit.label})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("resize_width_input")
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { raw ->
                        val clean = raw.filter { it.isDigit() || it == '.' }
                        heightText = clean
                        if (lockAspect && primaryImage != null) {
                            val hVal = clean.toFloatOrNull()
                            if (hVal != null && hVal > 0f) {
                                val ratio = primaryImage.width.toFloat() / primaryImage.height.toFloat()
                                val fmtStr = if (selectedUnit == ResizeUnit.PX) "%.0f" else "%.2f"
                                widthText = String.format(Locale.US, fmtStr, hVal * ratio)
                            }
                        }
                    },
                    label = { Text("Height (${selectedUnit.label})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("resize_height_input")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lock Aspect Ratio", style = MaterialTheme.typography.titleSmall)
                Switch(checked = lockAspect, onCheckedChange = { lockAspect = it })
            }
        }

        PresetChipRow(
            items = dpiPresets.map { "$it DPI" },
            selectedIndex = dpiPresetIdx,
            onSelect = { idx ->
                dpiPresetIdx = idx
                dpiText = dpiPresets[idx].toString()
            }
        )

        OutlinedTextField(
            value = dpiText,
            onValueChange = { dpiText = it.filter { ch -> ch.isDigit() } },
            label = { Text("Custom DPI") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("dpi_input")
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("JPG", "PNG").forEach { fmt ->
                FilterChip(
                    selected = outputFormat == fmt,
                    onClick = { outputFormat = fmt },
                    label = { Text(fmt) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        PrimaryActionButton(
            text = if (dpiOnlyMode) "Apply ${dpiText} DPI Metadata" else "Resize & Save (${outputFormat})",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = if (dpiOnlyMode) Icons.Rounded.HighQuality else Icons.Rounded.AspectRatio,
            testTag = "run_resize_dpi_button"
        ) {
            val targetDpi = (dpiText.toIntOrNull() ?: 300).coerceIn(36, 2400)
            val isPng = outputFormat == "PNG"

            if (dpiOnlyMode) {
                val src = primaryImage ?: return@PrimaryActionButton
                vm.runTask {
                    val encoded = if (isPng) {
                        CompressionEngine.encode(src.bitmap, Bitmap.CompressFormat.PNG, 100)
                    } else {
                        CompressionEngine.encode(src.bitmap, Bitmap.CompressFormat.JPEG, 95)
                    }
                    val patched = DpiEngine.applyDpi(encoded, targetDpi)
                    ProcessedOutput(
                        bytes = patched,
                        fileName = "${ImageIo.stripExtension(src.name)}_${targetDpi}dpi.${if (isPng) "png" else "jpg"}",
                        mimeType = if (isPng) "image/png" else "image/jpeg",
                        formatLabel = outputFormat,
                        width = src.width,
                        height = src.height,
                        dpi = DpiEngine.readDpi(patched) ?: targetDpi,
                        previewBitmap = src.bitmap
                    )
                }
            } else {
                val tw = DpiEngine.convertToPx(widthText.toFloatOrNull() ?: 800f, selectedUnit, targetDpi).coerceIn(16, 6000)
                val th = DpiEngine.convertToPx(heightText.toFloatOrNull() ?: 600f, selectedUnit, targetDpi).coerceIn(16, 6000)
                if (bulkImages.size > 1) {
                    vm.runTask {
                        val entries = bulkImages.mapIndexed { idx, img ->
                            val scaled = Bitmap.createScaledBitmap(img.bitmap, tw, th, true)
                            val enc = if (isPng) {
                                CompressionEngine.encode(scaled, Bitmap.CompressFormat.PNG, 100)
                            } else {
                                CompressionEngine.encode(scaled, Bitmap.CompressFormat.JPEG, 94)
                            }
                            val patched = DpiEngine.applyDpi(enc, targetDpi)
                            "${ImageIo.stripExtension(img.name)}_${tw}x${th}_${idx + 1}.${if (isPng) "png" else "jpg"}" to patched
                        }
                        ProcessedOutput(
                            bytes = ImageIo.createZip(entries),
                            fileName = "resized_${bulkImages.size}_images.zip",
                            mimeType = "application/zip",
                            formatLabel = "ZIP",
                            width = tw,
                            height = th,
                            dpi = targetDpi,
                            previewBitmap = primaryImage?.bitmap,
                            extraCount = bulkImages.size
                        )
                    }
                } else {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        val scaled = Bitmap.createScaledBitmap(src.bitmap, tw, th, true)
                        val enc = if (isPng) {
                            CompressionEngine.encode(scaled, Bitmap.CompressFormat.PNG, 100)
                        } else {
                            CompressionEngine.encode(scaled, Bitmap.CompressFormat.JPEG, 94)
                        }
                        val patched = DpiEngine.applyDpi(enc, targetDpi)
                        ProcessedOutput(
                            bytes = patched,
                            fileName = "resized_${tw}x${th}_${targetDpi}dpi.${if (isPng) "png" else "jpg"}",
                            mimeType = if (isPng) "image/png" else "image/jpeg",
                            formatLabel = outputFormat,
                            width = tw,
                            height = th,
                            dpi = DpiEngine.readDpi(patched) ?: targetDpi,
                            previewBitmap = scaled
                        )
                    }
                }
            }
        }
    }
}
