package com.example.ui.screens.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.ExifReport
import com.example.engine.MetadataEngine
import com.example.engine.SourceImage
import com.example.ui.MainViewModel
import com.example.ui.components.*
import com.example.ui.theme.OfflineGreen
import kotlin.math.roundToInt

@Composable
fun MetadataToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    when (toolId) {
        ToolId.EXIF_VIEWER -> ExifViewerSection(vm, primaryImage, onPickSingleImage)
        ToolId.EXIF_REMOVER -> ExifRemoverSection(vm, primaryImage, isProcessing, onPickSingleImage)
        else -> Unit
    }
}

@Composable
private fun ExifViewerSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    onPickSingleImage: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var report by remember(primaryImage) { mutableStateOf<ExifReport?>(null) }

    LaunchedEffect(primaryImage) {
        if (primaryImage != null) {
            report = MetadataEngine.readExifReport(primaryImage)
        }
    }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    val current = report
    if (current != null) {
        if (current.hasGps) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.Rounded.LocationOn,
                        contentDescription = "GPS Warning",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "This image contains embedded GPS location coordinates. Use EXIF Remover before sharing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        SectionCard("Image Metadata (${current.tagCount} EXIF tags found)") {
            current.fields.forEach { field ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = field.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.42f)
                    )
                    Text(
                        text = field.value,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(0.58f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }

            OutlinedButton(
                onClick = {
                    val summary = current.fields.joinToString("\n") { "${it.label}: ${it.value}" }
                    clipboard.setText(AnnotatedString(summary))
                    vm.showMessage("Metadata report copied.")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("copy_exif_report_button")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy Metadata Report")
            }
        }
    }
}

@Composable
private fun ExifRemoverSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val formats = listOf("JPG", "PNG")
    var formatIdx by remember { mutableIntStateOf(0) }
    var quality by remember { mutableFloatStateOf(94f) }
    var lastStrippedCount by remember(primaryImage) { mutableStateOf<Int?>(null) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Strip EXIF / GPS / Camera Tags") {
        Text(
            text = "Re-encodes pixels through a clean Canvas so camera make, timestamps, software, and GPS coordinates are completely removed.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PresetChipRow(formats, formatIdx, onSelect = { formatIdx = it })
        if (formatIdx == 0) {
            SliderControlRow(
                label = "JPEG Quality",
                valueLabel = "${quality.roundToInt()}%",
                value = quality,
                valueRange = 60f..100f,
                onValueChange = { quality = it }
            )
        }
        PrimaryActionButton(
            text = "Remove All Metadata",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.PrivacyTip,
            testTag = "strip_exif_button"
        ) {
            val src = primaryImage ?: return@PrimaryActionButton
            vm.runTask {
                val (cleanOut, removedCount) = MetadataEngine.stripAllMetadata(
                    source = src,
                    outputFormat = formats[formatIdx],
                    quality = quality.roundToInt()
                )
                lastStrippedCount = removedCount
                cleanOut
            }
        }
    }

    lastStrippedCount?.let { count ->
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = OfflineGreen)
                Text(
                    text = "Stripped $count EXIF/GPS tags — output is privacy-safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
