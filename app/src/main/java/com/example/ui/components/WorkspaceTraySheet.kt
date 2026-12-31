package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.data.TrayItem
import com.example.engine.ImageIo
import com.example.ui.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceTraySheet(
    vm: MainViewModel,
    items: List<TrayItem>,
    hasPrimaryImage: Boolean,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("workspace_tray_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Inventory2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Quick Tray (Local Drive)", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "100% offline • Stored on device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (items.isNotEmpty()) {
                    TextButton(
                        onClick = { vm.clearTray() },
                        modifier = Modifier.testTag("tray_clear_all_button")
                    ) {
                        Text("Clear All")
                    }
                }
            }

            if (hasPrimaryImage) {
                FilledTonalButton(
                    onClick = { vm.savePrimaryToTray() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("tray_save_current_image_button")
                ) {
                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Current Uploaded Image to Tray")
                }
            }

            if (items.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp)
                        )
                        Text("Your Quick Tray is empty", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Save any uploaded photo or processed output here to chain it directly into Crop, Resize, Compress, or PDF tools.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        TrayItemCard(vm = vm, item = item)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrayItemCard(vm: MainViewModel, item: TrayItem) {
    val thumb = remember(item.id) { vm.loadTrayThumbnail(item) }
    val imageTargets = listOf(
        ToolId.CROP_ROTATE,
        ToolId.RESIZER_UNITS,
        ToolId.EXACT_COMPRESSOR,
        ToolId.IMAGE_TO_PDF,
        ToolId.PASSPORT_SHEET,
        ToolId.BG_CHANGER,
        ToolId.RETOUCH_HEAL,
        ToolId.EXIF_EDITOR
    )
    val pdfTargets = listOf(
        ToolId.PDF_COMPRESSOR,
        ToolId.PDF_ORGANIZER,
        ToolId.VISUAL_PDF_EDITOR,
        ToolId.FLIPKART_LABEL_CROPPER,
        ToolId.PDF_NUP,
        ToolId.PDF_INCREASE_SIZE,
        ToolId.DOCX_CONVERTER
    )
    val targets = if (item.isPdf) pdfTargets else if (item.isImage || item.isGif) imageTargets else emptyList()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb.asImageBitmap(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                item.isPdf -> Icons.Rounded.PictureAsPdf
                                item.isVideo -> Icons.Rounded.VideoFile
                                item.isDocx -> Icons.Rounded.Description
                                else -> Icons.Rounded.InsertDriveFile
                            },
                            contentDescription = item.formatLabel,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = buildString {
                            append("${item.formatLabel} • ${ImageIo.formatBytes(item.sizeBytes)}")
                            if (item.width != null && item.height != null) append(" • ${item.width}×${item.height}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { vm.downloadTrayItem(item) }) {
                    Icon(Icons.Rounded.Download, contentDescription = "Download")
                }
                IconButton(onClick = { vm.deleteTrayItem(item.id) }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                }
            }

            if (targets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    targets.forEach { targetTool ->
                        AssistChip(
                            onClick = { vm.sendTrayItemToTool(item, targetTool) },
                            label = { Text(targetTool.title.substringBefore(" (")) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("tray_send_${targetTool.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}
