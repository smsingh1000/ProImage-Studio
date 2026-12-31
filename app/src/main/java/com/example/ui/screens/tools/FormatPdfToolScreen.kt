package com.example.ui.screens.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.roundToInt

@Composable
fun FormatPdfToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    bulkImages: List<SourceImage>,
    selectedPdfs: List<Pair<Uri, String>>,
    pdfPageCount: Int,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickImages: () -> Unit,
    onPickPdfs: () -> Unit
) {
    val context = LocalContext.current

    when (toolId) {
        ToolId.FORMAT_CONVERTER -> {
            var formatIdx by remember { mutableIntStateOf(0) }
            var quality by remember { mutableFloatStateOf(92f) }
            val icoSizes = listOf(16, 32, 64)
            var icoIdx by remember { mutableIntStateOf(2) }

            ImagePickerBanner(source = primaryImage, onPickSingle = onPickImages)

            SectionCard(title = "Convert Image Format") {
                PresetChipRow(
                    items = ImageFormatTarget.entries.map { it.label },
                    selectedIndex = formatIdx,
                    onSelect = { formatIdx = it }
                )
                val target = ImageFormatTarget.entries[formatIdx]
                if (target == ImageFormatTarget.JPG ||
                    target == ImageFormatTarget.WEBP ||
                    target == ImageFormatTarget.JFIF_TO_JPG ||
                    target == ImageFormatTarget.AVIF_TO_JPG
                ) {
                    SliderControlRow("Quality", "${quality.roundToInt()}%", quality, 20f..100f, { quality = it })
                }
                if (target == ImageFormatTarget.ICO) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        icoSizes.forEachIndexed { i, sz ->
                            FilterChip(
                                selected = i == icoIdx,
                                onClick = { icoIdx = i },
                                label = { Text("${sz}×${sz}") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                PrimaryActionButton(
                    text = "Convert to ${target.label}",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.Transform,
                    testTag = "convert_format_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        PdfAndFormatEngine.convertFormat(src.bitmap, target, quality.roundToInt(), icoSizes[icoIdx])
                    }
                }
            }
        }

        ToolId.IMAGE_TO_PDF -> {
            var useA4 by remember { mutableStateOf(true) }
            var margin by remember { mutableFloatStateOf(24f) }
            val kbLimits = listOf(null, 50, 100, 150, 200, 250, 300, 400, 500, 1024, 2048)
            var limitIdx by remember { mutableIntStateOf(0) }

            ImagePickerBanner(
                source = primaryImage,
                bulkCount = bulkImages.size,
                allowMultiple = true,
                onPickSingle = onPickImages,
                onPickMultiple = onPickImages
            )

            SectionCard(title = "Image to PDF Settings") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Use A4 Page Layout", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = useA4, onCheckedChange = { useA4 = it })
                }
                SliderControlRow("Page Margin", "${margin.roundToInt()} pt", margin, 0f..64f, { margin = it })

                Text("Exact Target PDF Size Limit", style = MaterialTheme.typography.titleSmall)
                PresetChipRow(
                    items = listOf("Auto", "≤50KB", "≤100KB", "≤150KB", "≤200KB", "≤250KB", "≤300KB", "≤400KB", "≤500KB", "≤1MB", "≤2MB"),
                    selectedIndex = limitIdx,
                    onSelect = { limitIdx = it }
                )

                PrimaryActionButton(
                    text = "Create PDF (${bulkImages.size.coerceAtLeast(1)} image${if (bulkImages.size > 1) "s" else ""})",
                    isLoading = isProcessing,
                    enabled = bulkImages.isNotEmpty(),
                    icon = Icons.Rounded.PictureAsPdf,
                    testTag = "create_pdf_button"
                ) {
                    val imgs = bulkImages.map { it.bitmap }
                    val limit = kbLimits[limitIdx]
                    vm.runTask { PdfAndFormatEngine.imagesToPdf(imgs, useA4, margin.roundToInt(), limit) }
                }
            }
        }

        ToolId.PDF_TO_IMAGES -> {
            var format by remember { mutableStateOf("JPG") }

            SectionCard(title = "Select PDF Document") {
                OutlinedButton(
                    onClick = onPickPdfs,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("pick_pdf_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        selectedPdfs.firstOrNull()?.second?.let { "$it ($pdfPageCount pages)" }
                            ?: "Select PDF File"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("JPG", "PNG").forEach { fmt ->
                        FilterChip(
                            selected = format == fmt,
                            onClick = { format = fmt },
                            label = { Text(fmt) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                PrimaryActionButton(
                    text = "Render All Pages to $format (ZIP)",
                    isLoading = isProcessing,
                    enabled = selectedPdfs.isNotEmpty(),
                    icon = Icons.Rounded.Collections,
                    testTag = "render_pdf_button"
                ) {
                    val pdfUri = selectedPdfs.firstOrNull()?.first ?: return@PrimaryActionButton
                    vm.runTileTask { PdfAndFormatEngine.pdfToImagesZip(context, pdfUri, format) }
                }
                if (tilePreviews.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tilePreviews) { pageBmp ->
                            Image(
                                bitmap = pageBmp.asImageBitmap(),
                                contentDescription = "Rendered PDF page",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(92.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
            }
        }

        else -> {
            var mergeMode by remember { mutableStateOf(true) }
            var pageRange by remember { mutableStateOf("1-2") }

            SectionCard(title = "Merge & Split PDF Suite") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mergeMode,
                        onClick = { mergeMode = true },
                        label = { Text("Merge PDFs") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = !mergeMode,
                        onClick = { mergeMode = false },
                        label = { Text("Split Pages") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                OutlinedButton(
                    onClick = onPickPdfs,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("pick_pdfs_merge_button")
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            selectedPdfs.isEmpty() -> if (mergeMode) "Select 2+ PDF Files" else "Select PDF to Split"
                            selectedPdfs.size == 1 -> "${selectedPdfs.first().second} ($pdfPageCount pgs)"
                            else -> "${selectedPdfs.size} PDFs selected"
                        }
                    )
                }

                if (!mergeMode) {
                    OutlinedTextField(
                        value = pageRange,
                        onValueChange = { pageRange = it },
                        label = { Text("Page Ranges (e.g. 1-3, 5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("pdf_range_input")
                    )
                }

                PrimaryActionButton(
                    text = if (mergeMode) "Merge Selected PDFs" else "Extract Selected Pages",
                    isLoading = isProcessing,
                    enabled = if (mergeMode) selectedPdfs.size >= 2 else selectedPdfs.isNotEmpty(),
                    icon = if (mergeMode) Icons.Rounded.MergeType else Icons.Rounded.ContentCut,
                    testTag = "run_merge_split_pdf_button"
                ) {
                    if (mergeMode) {
                        vm.runTask { PdfAndFormatEngine.mergePdfs(context, selectedPdfs.map { it.first }) }
                    } else {
                        val firstUri = selectedPdfs.first().first
                        vm.runTask { PdfAndFormatEngine.splitPdf(context, firstUri, pageRange) }
                    }
                }
            }
        }
    }
}
