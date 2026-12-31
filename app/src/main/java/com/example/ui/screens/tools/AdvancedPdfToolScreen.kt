package com.example.ui.screens.tools

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.AdvancedPdfEngine
import com.example.engine.PdfPageItem
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.roundToInt

@Composable
fun AdvancedPdfToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    selectedPdfs: List<Pair<Uri, String>>,
    pdfPageCount: Int,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit
) {
    val activePdf = selectedPdfs.firstOrNull()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("adv_pdf_picker_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onPickSinglePdf
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Rounded.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activePdf?.second ?: "Select a PDF file",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (activePdf != null && pdfPageCount > 0) {
                        "$pdfPageCount page${if (pdfPageCount > 1) "s" else ""} • Offline processing"
                    } else {
                        "Processed locally with Android PdfRenderer"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onPickSinglePdf,
                modifier = Modifier.testTag("adv_pdf_pick_button")
            ) {
                Text(if (activePdf == null) "Pick PDF" else "Change")
            }
        }
    }

    when (toolId) {
        ToolId.PDF_COMPRESSOR -> PdfCompressorSection(vm, activePdf?.first, isProcessing)
        ToolId.PDF_ORGANIZER -> PdfOrganizerSection(vm, activePdf?.first, isProcessing)
        ToolId.PDF_WATERMARK_PAGES -> PdfWatermarkSection(vm, activePdf?.first, isProcessing)
        else -> Unit
    }
}

@Composable
private fun PdfCompressorSection(
    vm: MainViewModel,
    pdfUri: Uri?,
    isProcessing: Boolean
) {
    val context = LocalContext.current
    val targets = listOf(100, 200, 500, 1024)
    val labels = listOf("≤100 KB", "≤200 KB", "≤500 KB", "≤1 MB")
    var selectedIdx by remember { mutableIntStateOf(1) }

    SectionCard("Target PDF Size") {
        PresetChipRow(labels, selectedIdx, onSelect = { selectedIdx = it })
        Text(
            text = "Renders and re-encodes PDF pages with adaptive resolution and JPEG compression to hit the selected target.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PrimaryActionButton(
            text = "Compress PDF (${labels[selectedIdx]})",
            isLoading = isProcessing,
            enabled = pdfUri != null,
            icon = Icons.Rounded.FolderZip,
            testTag = "pdf_compress_button"
        ) {
            val uri = pdfUri ?: return@PrimaryActionButton
            vm.runTask {
                AdvancedPdfEngine.compressExistingPdf(context, uri, targets[selectedIdx])
            }
        }
    }
}

@Composable
private fun PdfOrganizerSection(
    vm: MainViewModel,
    pdfUri: Uri?,
    isProcessing: Boolean
) {
    val context = LocalContext.current
    var originalPages by remember(pdfUri) { mutableStateOf<List<PdfPageItem>>(emptyList()) }
    var pages by remember(pdfUri) { mutableStateOf<List<PdfPageItem>>(emptyList()) }
    var loadingThumbs by remember(pdfUri) { mutableStateOf(false) }

    LaunchedEffect(pdfUri) {
        if (pdfUri != null) {
            loadingThumbs = true
            runCatching {
                AdvancedPdfEngine.loadPdfThumbnails(context, pdfUri)
            }.onSuccess { loaded ->
                originalPages = loaded
                pages = loaded
            }.onFailure {
                vm.showMessage("Could not preview PDF pages.")
            }
            loadingThumbs = false
        }
    }

    if (loadingThumbs) {
        SectionCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Loading page previews…", style = MaterialTheme.typography.bodyMedium)
            }
        }
    } else if (pages.isNotEmpty()) {
        SectionCard("Organize Pages (${pages.size} kept)") {
            pages.forEachIndexed { idx, item ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                bitmap = item.thumbnail.asImageBitmap(),
                                contentDescription = "PDF page ${item.originalIndex + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .rotate(item.rotationDegrees.toFloat())
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Original Page ${item.originalIndex + 1}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Position ${idx + 1} of ${pages.size} • Rotated ${item.rotationDegrees}°",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    pages = pages.toMutableList().apply {
                                        this[idx] = item.copy(rotationDegrees = (item.rotationDegrees + 90) % 360)
                                    }
                                },
                                modifier = Modifier.testTag("pdf_rotate_page_$idx")
                            ) {
                                Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 90°")
                            }
                            IconButton(
                                enabled = idx > 0,
                                onClick = {
                                    pages = pages.toMutableList().apply {
                                        val moved = removeAt(idx)
                                        add(idx - 1, moved)
                                    }
                                },
                                modifier = Modifier.testTag("pdf_move_up_$idx")
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up")
                            }
                            IconButton(
                                enabled = idx < pages.lastIndex,
                                onClick = {
                                    pages = pages.toMutableList().apply {
                                        val moved = removeAt(idx)
                                        add(idx + 1, moved)
                                    }
                                },
                                modifier = Modifier.testTag("pdf_move_down_$idx")
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down")
                            }
                            IconButton(
                                enabled = pages.size > 1,
                                onClick = {
                                    pages = pages.toMutableList().apply { removeAt(idx) }
                                },
                                modifier = Modifier.testTag("pdf_delete_page_$idx")
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete Page",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { pages = originalPages },
                    modifier = Modifier
                        .heightIn(min = 50.dp)
                        .testTag("pdf_reset_order_button")
                ) {
                    Text("Reset")
                }
                Box(modifier = Modifier.weight(1f)) {
                    PrimaryActionButton(
                        text = "Save Organized PDF",
                        isLoading = isProcessing,
                        enabled = pdfUri != null && pages.isNotEmpty(),
                        icon = Icons.Rounded.Save,
                        testTag = "pdf_save_organized_button"
                    ) {
                        val uri = pdfUri ?: return@PrimaryActionButton
                        vm.runTask {
                            AdvancedPdfEngine.saveOrganizedPdf(context, uri, pages)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfWatermarkSection(
    vm: MainViewModel,
    pdfUri: Uri?,
    isProcessing: Boolean
) {
    val context = LocalContext.current
    var watermarkText by remember { mutableStateOf("CONFIDENTIAL") }
    var opacity by remember { mutableFloatStateOf(0.22f) }
    var addPageNumbers by remember { mutableStateOf(true) }
    var pagePrefix by remember { mutableStateOf("Page") }

    SectionCard("Watermark & Page Numbering") {
        OutlinedTextField(
            value = watermarkText,
            onValueChange = { watermarkText = it },
            label = { Text("Diagonal Watermark Text (leave blank to skip)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pdf_watermark_input")
        )
        SliderControlRow(
            label = "Watermark Opacity",
            valueLabel = "${(opacity * 100).roundToInt()}%",
            value = opacity,
            valueRange = 0.08f..0.75f,
            onValueChange = { opacity = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Add Bottom Page Numbers", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = addPageNumbers, onCheckedChange = { addPageNumbers = it })
        }
        if (addPageNumbers) {
            OutlinedTextField(
                value = pagePrefix,
                onValueChange = { pagePrefix = it },
                label = { Text("Prefix (e.g. Page → \"Page 1 of N\")") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pdf_page_prefix_input")
            )
        }
        PrimaryActionButton(
            text = "Apply & Save PDF",
            isLoading = isProcessing,
            enabled = pdfUri != null && (watermarkText.isNotBlank() || addPageNumbers),
            icon = Icons.Rounded.FormatListNumbered,
            testTag = "pdf_apply_watermark_button"
        ) {
            val uri = pdfUri ?: return@PrimaryActionButton
            vm.runTask {
                AdvancedPdfEngine.addWatermarkAndPageNumbers(
                    context = context,
                    pdfUri = uri,
                    watermarkText = watermarkText,
                    watermarkOpacity = opacity,
                    addPageNumbers = addPageNumbers,
                    pagePrefix = pagePrefix
                )
            }
        }
    }
}
