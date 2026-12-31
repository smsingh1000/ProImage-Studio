package com.example.ui.screens.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.PointF
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EcommerceDocsToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    bulkImages: List<SourceImage>,
    selectedPdfs: List<Pair<Uri, String>>,
    pdfPageCount: Int,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit,
    onPickMultipleImages: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    when (toolId) {
        ToolId.FLIPKART_LABEL_CROPPER -> FlipkartLabelSection(vm, selectedPdfs, pdfPageCount, isProcessing, onPickSinglePdf)
        ToolId.PDF_INCREASE_SIZE -> IncreasePdfSizeSection(vm, selectedPdfs, isProcessing, onPickSinglePdf)
        ToolId.PDF_NUP -> NupPdfSection(vm, selectedPdfs, pdfPageCount, isProcessing, onPickSinglePdf)
        ToolId.VISUAL_PDF_EDITOR -> VisualPdfEditorSection(vm, selectedPdfs, pdfPageCount, isProcessing, onPickSinglePdf, onCanvasTouchChange)
        ToolId.DOCX_CONVERTER -> DocxConverterSection(vm, bulkImages, selectedPdfs, tilePreviews, isProcessing, onPickSinglePdf, onPickMultipleImages)
        else -> Unit
    }
}

@Composable
private fun FlipkartLabelSection(
    vm: MainViewModel,
    selectedPdfs: List<Pair<Uri, String>>,
    pdfPageCount: Int,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit
) {
    val context = LocalContext.current
    val pdf = selectedPdfs.firstOrNull()
    var previewBmp by remember(pdf?.first) { mutableStateOf<Bitmap?>(null) }
    var leftF by remember { mutableFloatStateOf(0.30f) }
    var topF by remember { mutableFloatStateOf(0.03f) }
    var rightF by remember { mutableFloatStateOf(0.70f) }
    var bottomF by remember { mutableFloatStateOf(0.49f) }
    var skuFooter by remember { mutableStateOf(true) }
    var skuNote by remember { mutableStateOf("") }

    LaunchedEffect(pdf?.first) {
        previewBmp = pdf?.first?.let { EcommercePdfEngine.renderPageBitmap(context, it, 0, 720) }
    }

    PdfQuickPickerCard(pdf?.second, pdfPageCount, onPickSinglePdf)

    SectionCard("4×6 Thermal Label Crop Guides") {
        previewBmp?.let { bmp ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio((bmp.width.toFloat() / bmp.height.coerceAtLeast(1)).coerceIn(0.6f, 1.4f))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "Label preview", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val l = leftF * size.width
                    val t = topF * size.height
                    val r = rightF * size.width
                    val b = bottomF * size.height
                    drawRect(Color(0x442563EB), Offset(l, t), Size((r - l).coerceAtLeast(4f), (b - t).coerceAtLeast(4f)))
                    drawRect(Color(0xFF2563EB), Offset(l, t), Size((r - l).coerceAtLeast(4f), (b - t).coerceAtLeast(4f)), style = Stroke(4f))
                }
            }
        }
        PresetChipRow(
            items = listOf("Flipkart Std", "Full Width Top", "Left Half"),
            selectedIndex = -1,
            onSelect = { idx ->
                when (idx) {
                    0 -> { leftF = 0.30f; topF = 0.03f; rightF = 0.70f; bottomF = 0.49f }
                    1 -> { leftF = 0.05f; topF = 0.02f; rightF = 0.95f; bottomF = 0.50f }
                    else -> { leftF = 0.02f; topF = 0.03f; rightF = 0.50f; bottomF = 0.50f }
                }
            }
        )
        SliderControlRow("Left Edge", "${(leftF * 100).roundToInt()}%", leftF, 0f..0.7f, { leftF = it.coerceAtMost(rightF - 0.1f) })
        SliderControlRow("Right Edge", "${(rightF * 100).roundToInt()}%", rightF, 0.3f..1f, { rightF = it.coerceAtLeast(leftF + 0.1f) })
        SliderControlRow("Top Edge", "${(topF * 100).roundToInt()}%", topF, 0f..0.6f, { topF = it.coerceAtMost(bottomF - 0.1f) })
        SliderControlRow("Bottom Edge", "${(bottomF * 100).roundToInt()}%", bottomF, 0.25f..1f, { bottomF = it.coerceAtLeast(topF + 0.1f) })

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Add SKU Summary Footer", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = skuFooter, onCheckedChange = { skuFooter = it })
        }
        if (skuFooter) {
            OutlinedTextField(value = skuNote, onValueChange = { skuNote = it }, label = { Text("Custom SKU / Qty note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        PrimaryActionButton(
            text = "Crop All Pages to 4×6 Thermal PDF",
            isLoading = isProcessing,
            enabled = pdf != null,
            icon = Icons.Rounded.LocalShipping,
            testTag = "flipkart_crop_button"
        ) {
            val uri = pdf?.first ?: return@PrimaryActionButton
            vm.runTask {
                EcommercePdfEngine.cropFlipkartLabels(context, uri, leftF, topF, rightF, bottomF, skuFooter, skuNote)
            }
        }
    }
}

@Composable
private fun IncreasePdfSizeSection(
    vm: MainViewModel,
    selectedPdfs: List<Pair<Uri, String>>,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit
) {
    val context = LocalContext.current
    val pdf = selectedPdfs.firstOrNull()
    val presetsKb = listOf(100, 200, 300, 500, 1024, 2048)
    var selIdx by remember { mutableIntStateOf(3) }
    var customText by remember { mutableStateOf("500") }
    var useMb by remember { mutableStateOf(false) }

    PdfQuickPickerCard(pdf?.second, 0, onPickSinglePdf)

    SectionCard("Target PDF File Size") {
        PresetChipRow(
            presetsKb.map { if (it >= 1024) "${it / 1024}MB" else "${it}KB" },
            selIdx,
            onSelect = { idx ->
                selIdx = idx
                val kb = presetsKb[idx]
                if (kb >= 1024) { customText = (kb / 1024).toString(); useMb = true }
                else { customText = kb.toString(); useMb = false }
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = customText,
                onValueChange = { customText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Custom Target") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            FilterChip(selected = !useMb, onClick = { useMb = false }, label = { Text("KB") }, modifier = Modifier.heightIn(min = 52.dp))
            FilterChip(selected = useMb, onClick = { useMb = true }, label = { Text("MB") }, modifier = Modifier.heightIn(min = 52.dp))
        }
        Text(
            text = "Appends valid PDF comment lines after %%EOF so original xref offsets remain 100% intact.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PrimaryActionButton(
            text = "Increase PDF Size to $customText ${if (useMb) "MB" else "KB"}",
            isLoading = isProcessing,
            enabled = pdf != null,
            icon = Icons.Rounded.FileUpload,
            testTag = "increase_pdf_button"
        ) {
            val uri = pdf?.first ?: return@PrimaryActionButton
            val num = customText.toDoubleOrNull() ?: 500.0
            val targetBytes = (num * if (useMb) 1024 * 1024 else 1024).toInt().coerceAtLeast(10240)
            vm.runTask { EcommercePdfEngine.increasePdfSizeFromUri(context, uri, targetBytes) }
        }
    }
}

@Composable
private fun NupPdfSection(
    vm: MainViewModel,
    selectedPdfs: List<Pair<Uri, String>>,
    pdfPageCount: Int,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit
) {
    val context = LocalContext.current
    val pdf = selectedPdfs.firstOrNull()
    val counts = listOf(2, 4, 6)
    var countIdx by remember { mutableIntStateOf(1) }
    var landscape by remember { mutableStateOf(true) }
    var borders by remember { mutableStateOf(true) }

    PdfQuickPickerCard(pdf?.second, pdfPageCount, onPickSinglePdf)

    SectionCard("Pages per A4 Sheet") {
        PresetChipRow(counts.map { "$it Pages / Sheet" }, countIdx, onSelect = { countIdx = it })
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Landscape A4 Orientation", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = landscape, onCheckedChange = { landscape = it })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Draw Thin Page Borders", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = borders, onCheckedChange = { borders = it })
        }
        PrimaryActionButton(
            text = "Build ${counts[countIdx]}-Up A4 PDF",
            isLoading = isProcessing,
            enabled = pdf != null,
            icon = Icons.Rounded.ViewModule,
            testTag = "build_nup_pdf_button"
        ) {
            val uri = pdf?.first ?: return@PrimaryActionButton
            vm.runTask { EcommercePdfEngine.buildNupPdf(context, uri, counts[countIdx], landscape, borders) }
        }
    }
}

@Composable
private fun VisualPdfEditorSection(
    vm: MainViewModel,
    selectedPdfs: List<Pair<Uri, String>>,
    pdfPageCount: Int,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val pdf = selectedPdfs.firstOrNull()
    var pageIdx by remember(pdf?.first) { mutableIntStateOf(0) }
    var pageBmp by remember(pdf?.first, pageIdx) { mutableStateOf<Bitmap?>(null) }
    var modeIdx by remember { mutableIntStateOf(0) } // 0=Draw, 1=Text, 2=Rect, 3=Circle, 4=Whiteout
    var noteText by remember { mutableStateOf("APPROVED") }
    val annotations = remember(pdf?.first) { mutableStateListOf<PdfAnnotation>() }
    val livePoints = remember { mutableStateListOf<PointF>() }
    var liveVersion by remember { mutableIntStateOf(0) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragCurr by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(pdf?.first, pageIdx) {
        pageBmp = pdf?.first?.let { EcommercePdfEngine.renderPageBitmap(context, it, pageIdx, 820) }
    }

    PdfQuickPickerCard(pdf?.second, pdfPageCount, onPickSinglePdf)

    if (pdf != null && pageBmp != null) {
        SectionCard("Visual PDF Editor (Page ${pageIdx + 1} / ${pdfPageCount.coerceAtLeast(1)})") {
            if (pdfPageCount > 1) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(enabled = pageIdx > 0, onClick = { pageIdx-- }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Prev Page")
                    }
                    OutlinedButton(enabled = pageIdx < pdfPageCount - 1, onClick = { pageIdx++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Next Page")
                    }
                }
            }
            PresetChipRow(listOf("Draw / Sign", "Add Text", "Rectangle", "Circle", "Whiteout"), modeIdx, onSelect = { modeIdx = it })
            if (modeIdx == 1) {
                OutlinedTextField(value = noteText, onValueChange = { noteText = it }, label = { Text("Tap PDF page to place this text") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio((pageBmp!!.width.toFloat() / pageBmp!!.height.coerceAtLeast(1)).coerceIn(0.6f, 1.3f))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .pointerInput(modeIdx, pageIdx, noteText) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onCanvasTouchChange(true)
                            down.consume()
                            try {
                                val nx = (down.position.x / size.width).coerceIn(0f, 1f)
                                val ny = (down.position.y / size.height).coerceIn(0f, 1f)
                                when (modeIdx) {
                                    0 -> {
                                        livePoints.clear()
                                        livePoints.add(PointF(nx, ny))
                                        liveVersion++
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull() ?: break
                                            if (!ch.pressed) break
                                            livePoints.add(PointF((ch.position.x / size.width).coerceIn(0f, 1f), (ch.position.y / size.height).coerceIn(0f, 1f)))
                                            liveVersion++
                                            ch.consume()
                                        }
                                        if (livePoints.size >= 2) {
                                            annotations.add(PdfAnnotation.FreehandStroke(pageIdx, livePoints.toList(), AndroidColor.rgb(20, 45, 160)))
                                        }
                                        livePoints.clear()
                                        liveVersion++
                                    }
                                    1 -> {
                                        if (noteText.isNotBlank()) {
                                            annotations.add(PdfAnnotation.TextNote(pageIdx, nx, ny, noteText.trim(), AndroidColor.rgb(20, 35, 95)))
                                        }
                                    }
                                    else -> {
                                        dragStart = Offset(nx, ny)
                                        dragCurr = Offset(nx, ny)
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val ch = ev.changes.firstOrNull() ?: break
                                            if (!ch.pressed) break
                                            dragCurr = Offset((ch.position.x / size.width).coerceIn(0f, 1f), (ch.position.y / size.height).coerceIn(0f, 1f))
                                            ch.consume()
                                        }
                                        val s = dragStart
                                        val e = dragCurr
                                        if (s != null && e != null) {
                                            val kind = when (modeIdx) {
                                                2 -> PdfShapeKind.RECT
                                                3 -> PdfShapeKind.CIRCLE
                                                else -> PdfShapeKind.WHITEOUT
                                            }
                                            val col = if (kind == PdfShapeKind.WHITEOUT) AndroidColor.WHITE else AndroidColor.rgb(220, 38, 38)
                                            annotations.add(PdfAnnotation.ShapeBox(pageIdx, s.x, s.y, e.x, e.y, col, kind))
                                        }
                                        dragStart = null
                                        dragCurr = null
                                    }
                                }
                            } finally {
                                onCanvasTouchChange(false)
                            }
                        }
                    }
                    .testTag("visual_pdf_editor_canvas")
            ) {
                Image(bitmap = pageBmp!!.asImageBitmap(), contentDescription = "Editable PDF page", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION") liveVersion
                    annotations.filter { it.pageIndex == pageIdx }.forEach { ann ->
                        when (ann) {
                            is PdfAnnotation.FreehandStroke -> {
                                if (ann.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(ann.points.first().x * size.width, ann.points.first().y * size.height)
                                        ann.points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                                    }
                                    drawPath(path, Color(ann.colorInt), style = Stroke(5f))
                                }
                            }
                            is PdfAnnotation.ShapeBox -> {
                                val l = min(ann.leftFrac, ann.rightFrac) * size.width
                                val t = min(ann.topFrac, ann.bottomFrac) * size.height
                                val cw = abs(ann.rightFrac - ann.leftFrac) * size.width
                                val ch = abs(ann.bottomFrac - ann.topFrac) * size.height
                                when (ann.kind) {
                                    PdfShapeKind.WHITEOUT -> drawRect(Color.White, Offset(l, t), Size(cw, ch))
                                    PdfShapeKind.RECT -> drawRect(Color(ann.colorInt), Offset(l, t), Size(cw, ch), style = Stroke(4f))
                                    PdfShapeKind.CIRCLE -> drawOval(Color(ann.colorInt), Offset(l, t), Size(cw, ch), style = Stroke(4f))
                                }
                            }
                            is PdfAnnotation.TextNote -> {
                                drawCircle(Color(0xFF2563EB), 8f, Offset(ann.xFrac * size.width, ann.yFrac * size.height))
                            }
                        }
                    }
                    if (livePoints.size >= 2) {
                        val path = Path().apply {
                            moveTo(livePoints.first().x * size.width, livePoints.first().y * size.height)
                            livePoints.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                        }
                        drawPath(path, Color(0xFF2563EB), style = Stroke(5f))
                    }
                    val s = dragStart
                    val e = dragCurr
                    if (s != null && e != null) {
                        drawRect(
                            color = Color(0x552563EB),
                            topLeft = Offset(min(s.x, e.x) * size.width, min(s.y, e.y) * size.height),
                            size = Size(abs(e.x - s.x) * size.width, abs(e.y - s.y) * size.height)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${annotations.size} edits added", style = MaterialTheme.typography.labelMedium)
                Row {
                    TextButton(enabled = annotations.isNotEmpty(), onClick = { annotations.removeAt(annotations.lastIndex) }) { Text("Undo") }
                    TextButton(enabled = annotations.isNotEmpty(), onClick = { annotations.clear() }) { Text("Clear") }
                }
            }

            PrimaryActionButton(
                text = "Burn Edits & Export PDF",
                isLoading = isProcessing,
                icon = Icons.Rounded.Save,
                testTag = "burn_pdf_edits_button"
            ) {
                vm.runTask { EcommercePdfEngine.burnVisualAnnotations(context, pdf.first, annotations.toList()) }
            }
        }
    }
}

@Composable
private fun DocxConverterSection(
    vm: MainViewModel,
    bulkImages: List<SourceImage>,
    selectedPdfs: List<Pair<Uri, String>>,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickSinglePdf: () -> Unit,
    onPickMultipleImages: () -> Unit
) {
    val context = LocalContext.current
    var modeIdx by remember { mutableIntStateOf(0) } // 0=DOCX->PDF/JPG, 1=Image->DOCX, 2=PDF->DOCX
    var exportPdf by remember { mutableStateOf(true) }
    var docTitle by remember { mutableStateOf("") }
    var docxUri by remember { mutableStateOf<Uri?>(null) }
    var docxName by remember { mutableStateOf<String?>(null) }

    val docxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            docxUri = uri
            docxName = ImageIo.queryFileName(context, uri) ?: "document.docx"
            vm.clearOutput()
        }
    }

    PresetChipRow(
        items = listOf("Word → PDF/JPG", "Image → Word", "PDF → Word"),
        selectedIndex = modeIdx,
        onSelect = { modeIdx = it; vm.clearOutput() }
    )

    when (modeIdx) {
        0 -> {
            Surface(
                modifier = Modifier.fillMaxWidth().testTag("docx_picker_card"),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                onClick = { docxLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "*/*")) }
            ) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(docxName ?: "Select a .DOCX Word file", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Pure offline OOXML parser — no upload", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = { docxLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "*/*")) }) {
                        Text(if (docxUri == null) "Pick" else "Change")
                    }
                }
            }
            SectionCard("Output Format") {
                PresetChipRow(listOf("Export as PDF", "Export as JPG/ZIP"), if (exportPdf) 0 else 1, onSelect = { exportPdf = it == 0 })
                PrimaryActionButton(
                    text = if (exportPdf) "Convert Word to PDF" else "Convert Word to JPG",
                    isLoading = isProcessing,
                    enabled = docxUri != null,
                    icon = Icons.Rounded.Description,
                    testTag = "convert_docx_button"
                ) {
                    val uri = docxUri ?: return@PrimaryActionButton
                    vm.runTileTask { DocxEngine.docxToDocument(context, uri, exportPdf) }
                }
                if (tilePreviews.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tilePreviews) { bmp ->
                            Image(bitmap = bmp.asImageBitmap(), contentDescription = "Word page preview", contentScale = ContentScale.Fit, modifier = Modifier.size(width = 68.dp, height = 92.dp).clip(RoundedCornerShape(6.dp)))
                        }
                    }
                }
            }
        }
        1 -> {
            ImagePickerBanner(
                source = bulkImages.firstOrNull(),
                bulkCount = bulkImages.size,
                allowMultiple = true,
                onPickSingle = onPickMultipleImages,
                onPickMultiple = onPickMultipleImages
            )
            SectionCard("Build Word (.docx) Document") {
                OutlinedTextField(value = docTitle, onValueChange = { docTitle = it }, label = { Text("Optional Document Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                PrimaryActionButton(
                    text = "Create .DOCX (${bulkImages.size} images)",
                    isLoading = isProcessing,
                    enabled = bulkImages.isNotEmpty(),
                    icon = Icons.Rounded.Description,
                    testTag = "images_to_docx_button"
                ) {
                    vm.runTask { DocxEngine.imagesToDocx(bulkImages.map { it.bitmap }, docTitle) }
                }
            }
        }
        else -> {
            PdfQuickPickerCard(selectedPdfs.firstOrNull()?.second, 0, onPickSinglePdf)
            PrimaryActionButton(
                text = "Convert PDF to Word (.docx)",
                isLoading = isProcessing,
                enabled = selectedPdfs.isNotEmpty(),
                icon = Icons.Rounded.Description,
                testTag = "pdf_to_docx_button"
            ) {
                val uri = selectedPdfs.firstOrNull()?.first ?: return@PrimaryActionButton
                vm.runTask { DocxEngine.pdfToDocx(context, uri) }
            }
        }
    }
}

@Composable
private fun PdfQuickPickerCard(name: String?, pages: Int, onPick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("ecom_pdf_picker_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onPick
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(name ?: "Select a PDF document", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (pages > 0) "$pages pages • Offline" else "100% local processing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = onPick) { Text(if (name == null) "Pick PDF" else "Change") }
        }
    }
}
