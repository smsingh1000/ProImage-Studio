package com.example.ui.screens.tools

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*

@Composable
fun CompressorToolScreen(
    vm: MainViewModel,
    isIncreaserMode: Boolean,
    primaryImage: SourceImage?,
    bulkImages: List<SourceImage>,
    isProcessing: Boolean,
    onPickMultiple: () -> Unit
) {
    val presets = listOf(5, 10, 15, 20, 25, 30, 35, 40, 50, 60, 70, 80, 90, 100, 150, 200, 300, 500, 1024, 2048)
    var selectedPresetIdx by remember { mutableIntStateOf(if (isIncreaserMode) 13 else 8) } // 100KB or 50KB
    var customSizeText by remember { mutableStateOf(if (isIncreaserMode) "100" else "50") }
    var useMb by remember { mutableStateOf(false) }
    var outputFormat by remember { mutableStateOf("JPG") }

    ImagePickerBanner(
        source = primaryImage,
        bulkCount = bulkImages.size,
        allowMultiple = !isIncreaserMode,
        onPickSingle = onPickMultiple,
        onPickMultiple = onPickMultiple
    )

    SectionCard(title = if (isIncreaserMode) "Target Size to Increase" else "Exact Target Size (KB / MB)") {
        PresetChipRow(
            items = presets.map {
                when (it) {
                    35 -> "20–50KB"
                    1024 -> "1MB"
                    2048 -> "2MB"
                    else -> "${it}KB"
                }
            },
            selectedIndex = selectedPresetIdx,
            onSelect = { idx ->
                selectedPresetIdx = idx
                val kb = presets[idx]
                if (kb >= 1024 && kb % 1024 == 0) {
                    customSizeText = (kb / 1024).toString()
                    useMb = true
                } else {
                    customSizeText = kb.toString()
                    useMb = false
                }
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = customSizeText,
                onValueChange = { customSizeText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Custom Target") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("target_size_input")
            )
            FilterChip(
                selected = !useMb,
                onClick = { useMb = false },
                label = { Text("KB") },
                modifier = Modifier.heightIn(min = 52.dp)
            )
            FilterChip(
                selected = useMb,
                onClick = { useMb = true },
                label = { Text("MB") },
                modifier = Modifier.heightIn(min = 52.dp)
            )
        }

        if (!isIncreaserMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("JPG", "WEBP").forEach { fmt ->
                    FilterChip(
                        selected = outputFormat == fmt,
                        onClick = { outputFormat = fmt },
                        label = { Text(fmt) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Text(
                text = "Binary search guarantees output ≤ target size (scales dimensions smoothly only if quality 10 still exceeds limit). Select multiple images to export a single ZIP.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = "Boosts JPG size cleanly to your target KB/MB using max quality + valid JPEG COM metadata segments without corrupting pixels.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        PrimaryActionButton(
            text = when {
                isIncreaserMode -> "Increase Size to ${customSizeText}${if (useMb) " MB" else " KB"}"
                bulkImages.size > 1 -> "Compress ${bulkImages.size} Images (ZIP)"
                else -> "Compress to ≤ ${customSizeText}${if (useMb) " MB" else " KB"}"
            },
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = if (isIncreaserMode) Icons.Rounded.TrendingUp else Icons.Rounded.Compress,
            testTag = "run_compression_button"
        ) {
            val numeric = customSizeText.toDoubleOrNull() ?: 50.0
            val targetBytes = (numeric * if (useMb) 1024 * 1024 else 1024).toInt().coerceAtLeast(2048)

            if (isIncreaserMode) {
                val src = primaryImage ?: return@PrimaryActionButton
                vm.runTask { CompressionEngine.increaseJpegSize(src.bitmap, targetBytes, src.dpi) }
            } else if (bulkImages.size > 1) {
                vm.runTask {
                    val entries = bulkImages.mapIndexed { idx, img ->
                        val res = CompressionEngine.compressToTargetBytes(
                            img.bitmap,
                            targetBytes,
                            outputFormat,
                            img.dpi
                        )
                        "${ImageIo.stripExtension(img.name)}_${idx + 1}.${outputFormat.lowercase()}" to res.bytes
                    }
                    val zip = ImageIo.createZip(entries)
                    ProcessedOutput(
                        bytes = zip,
                        fileName = "compressed_${bulkImages.size}_images.zip",
                        mimeType = "application/zip",
                        formatLabel = "ZIP",
                        previewBitmap = primaryImage?.bitmap,
                        extraCount = bulkImages.size
                    )
                }
            } else {
                val src = primaryImage ?: return@PrimaryActionButton
                vm.runTask { CompressionEngine.compressToTargetBytes(src.bitmap, targetBytes, outputFormat, src.dpi) }
            }
        }
    }
}
