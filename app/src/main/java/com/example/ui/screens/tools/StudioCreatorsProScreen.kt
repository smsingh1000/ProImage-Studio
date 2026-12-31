package com.example.ui.screens.tools

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StudioCreatorsProScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    when (toolId) {
        ToolId.DESIGN_MAKER -> DesignMakerSection(vm, primaryImage, isProcessing, onPickSingleImage)
        ToolId.INVOICE_GENERATOR -> InvoiceGeneratorSection(vm, isProcessing)
        ToolId.EXIF_EDITOR -> ExifEditorSection(vm, primaryImage, isProcessing, onPickSingleImage)
        else -> Unit
    }
}

@Composable
private fun DesignMakerSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val presets = DesignCanvasPreset.entries
    var presetIdx by remember { mutableIntStateOf(0) }
    var useGradient by remember { mutableStateOf(true) }
    val palettes = listOf(
        "Royal Indigo" to (AndroidColor.rgb(30, 27, 75) to AndroidColor.rgb(37, 99, 235)),
        "Sunset Glow" to (AndroidColor.rgb(190, 24, 93) to AndroidColor.rgb(245, 158, 11)),
        "Emerald Mint" to (AndroidColor.rgb(6, 78, 59) to AndroidColor.rgb(16, 185, 129)),
        "Clean Paper" to (AndroidColor.rgb(248, 250, 252) to AndroidColor.rgb(226, 232, 240))
    )
    var palIdx by remember { mutableIntStateOf(0) }
    val shapes = DesignShapeKind.entries
    var shapeIdx by remember { mutableIntStateOf(1) }
    var headline by remember { mutableStateOf("BIG SALE") }
    var subline by remember { mutableStateOf("Flat 50% Off Today") }
    var headlineColorIdx by remember { mutableIntStateOf(0) }
    val textColors = listOf("White" to AndroidColor.WHITE, "Navy" to AndroidColor.rgb(15, 23, 42), "Gold" to AndroidColor.rgb(253, 224, 71))
    var stickerSize by remember { mutableFloatStateOf(0.28f) }
    var exportPng by remember { mutableStateOf(true) }

    SectionCard("Canvas & Background") {
        PresetChipRow(presets.map { it.label }, presetIdx, onSelect = { presetIdx = it })
        PresetChipRow(palettes.map { it.first }, palIdx, onSelect = { palIdx = it })
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Use Diagonal Gradient", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = useGradient, onCheckedChange = { useGradient = it })
        }
        Text("Decorative Shape Layer", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(shapes.map { it.label }, shapeIdx, onSelect = { shapeIdx = it })
    }

    SectionCard("Text & Logo Layers") {
        OutlinedTextField(value = headline, onValueChange = { headline = it }, label = { Text("Headline Layer") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("design_headline_input"))
        OutlinedTextField(value = subline, onValueChange = { subline = it }, label = { Text("Subtitle Layer") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("design_subline_input"))
        Text("Text Color", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            textColors.forEachIndexed { i, (label, col) ->
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color(col))
                        .border(if (i == headlineColorIdx) 3.dp else 1.dp, if (i == headlineColorIdx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .clickable { headlineColorIdx = i }
                        .testTag("design_color_${label.lowercase()}")
                )
            }
        }
        ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)
        if (primaryImage != null) {
            SliderControlRow("Logo / Sticker Size", "${(stickerSize * 100).roundToInt()}%", stickerSize, 0.14f..0.60f, { stickerSize = it })
        }
        PresetChipRow(listOf("Export PNG", "Export JPG"), if (exportPng) 0 else 1, onSelect = { exportPng = it == 0 })

        PrimaryActionButton(
            text = "Render Design Canvas",
            isLoading = isProcessing,
            icon = Icons.Rounded.DesignServices,
            testTag = "render_design_button"
        ) {
            val (bgStart, bgEnd) = palettes[palIdx].second
            val tCol = textColors[headlineColorIdx].second
            val layers = listOf(
                DesignTextLayer(1, headline, tCol, 34f, if (primaryImage != null) 0.62f else 0.44f, bold = true),
                DesignTextLayer(2, subline, tCol, 19f, if (primaryImage != null) 0.76f else 0.59f, bold = false)
            )
            vm.runTask {
                StudioCreatorProEngine.renderDesign(
                    preset = presets[presetIdx],
                    bgColorStart = bgStart,
                    bgColorEnd = bgEnd,
                    useGradient = useGradient,
                    shapeKind = shapes[shapeIdx],
                    shapeColor = AndroidColor.argb(42, 255, 255, 255),
                    textLayers = layers,
                    sticker = primaryImage?.bitmap,
                    stickerSizeFrac = stickerSize,
                    outputFormat = if (exportPng) "PNG" else "JPG"
                )
            }
        }
    }
}

@Composable
private fun InvoiceGeneratorSection(vm: MainViewModel, isProcessing: Boolean) {
    val today = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date()) }
    var bizName by remember { mutableStateOf("") }
    var bizAddress by remember { mutableStateOf("") }
    var bizGstin by remember { mutableStateOf("") }
    var invNo by remember { mutableStateOf("INV-101") }
    var clientName by remember { mutableStateOf("") }
    var clientAddress by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("Thank you for your business!") }
    var exportPdf by remember { mutableStateOf(true) }

    val items = remember {
        mutableStateListOf(
            InvoiceLineItem("Design & Service Charge", 1.0, 1000.0, 18.0)
        )
    }

    val subtotal = items.sumOf { it.quantity * it.rate }
    val taxTotal = items.sumOf { it.quantity * it.rate * (it.gstPercent / 100.0) }
    val grandTotal = subtotal + taxTotal

    SectionCard("Business & Client Details") {
        OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("invoice_biz_name"))
        OutlinedTextField(value = bizAddress, onValueChange = { bizAddress = it }, label = { Text("Business Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = bizGstin, onValueChange = { bizGstin = it }, label = { Text("GSTIN (opt)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = invNo, onValueChange = { invNo = it }, label = { Text("Invoice #") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = clientName, onValueChange = { clientName = it }, label = { Text("Client Name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("invoice_client_name"))
        OutlinedTextField(value = clientAddress, onValueChange = { clientAddress = it }, label = { Text("Client Address (opt)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }

    SectionCard("Itemized Rows") {
        items.forEachIndexed { idx, row ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = row.description,
                        onValueChange = { items[idx] = row.copy(description = it) },
                        label = { Text("Item ${idx + 1}") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(enabled = items.size > 1, onClick = { items.removeAt(idx) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Item", tint = MaterialTheme.colorScheme.error)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = if (row.quantity == 0.0) "" else row.quantity.toInt().toString(),
                        onValueChange = { items[idx] = row.copy(quantity = it.toDoubleOrNull() ?: 1.0) },
                        label = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                    OutlinedTextField(
                        value = row.rate.toString(),
                        onValueChange = { items[idx] = row.copy(rate = it.toDoubleOrNull() ?: 0.0) },
                        label = { Text("Rate ₹") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = row.gstPercent.toInt().toString(),
                        onValueChange = { items[idx] = row.copy(gstPercent = it.toDoubleOrNull() ?: 0.0) },
                        label = { Text("GST %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }
        OutlinedButton(
            onClick = { items.add(InvoiceLineItem("Item ${items.size + 1}", 1.0, 500.0, 18.0)) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("invoice_add_row_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Add Line Item")
        }
        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / Footer") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Subtotal: ₹${String.format(Locale.US, "%.2f", subtotal)}", style = MaterialTheme.typography.bodySmall)
                Text("GST / Tax: ₹${String.format(Locale.US, "%.2f", taxTotal)}", style = MaterialTheme.typography.bodySmall)
                Text("Grand Total: ₹${String.format(Locale.US, "%.2f", grandTotal)}", style = MaterialTheme.typography.titleMedium)
            }
        }

        PresetChipRow(listOf("Download PDF", "Download PNG"), if (exportPdf) 0 else 1, onSelect = { exportPdf = it == 0 })
        PrimaryActionButton(
            text = if (exportPdf) "Generate GST Invoice PDF" else "Generate Invoice PNG",
            isLoading = isProcessing,
            icon = Icons.Rounded.ReceiptLong,
            testTag = "generate_invoice_button"
        ) {
            vm.runTask {
                StudioCreatorProEngine.generateInvoice(
                    InvoiceFormData(bizName, bizAddress, bizGstin, invNo, today, clientName, clientAddress, items.toList(), "₹", notes),
                    exportAsPdf = exportPdf
                )
            }
        }
    }
}

@Composable
private fun ExifEditorSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val context = LocalContext.current
    var title by remember(primaryImage) { mutableStateOf("") }
    var artist by remember(primaryImage) { mutableStateOf("") }
    var copyright by remember(primaryImage) { mutableStateOf("") }
    var dateTaken by remember(primaryImage) { mutableStateOf("") }
    var make by remember(primaryImage) { mutableStateOf("") }
    var model by remember(primaryImage) { mutableStateOf("") }

    LaunchedEffect(primaryImage) {
        if (primaryImage != null) {
            val loaded = StudioCreatorProEngine.readEditableExif(primaryImage)
            title = loaded.titleDescription
            artist = loaded.artistAuthor
            copyright = loaded.copyright
            dateTaken = loaded.dateTaken
            make = loaded.cameraMake
            model = loaded.cameraModel
        }
    }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Edit JPEG EXIF Fields") {
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title / Image Description") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("exif_title_input"))
        OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("Author / Artist") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("exif_artist_input"))
        OutlinedTextField(value = copyright, onValueChange = { copyright = it }, label = { Text("Copyright") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = dateTaken, onValueChange = { dateTaken = it }, label = { Text("Date Taken (YYYY:MM:DD HH:MM:SS)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = make, onValueChange = { make = it }, label = { Text("Camera Make") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Camera Model") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        PrimaryActionButton(
            text = "Save Edited EXIF & Export JPG",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.EditAttributes,
            testTag = "save_exif_button"
        ) {
            val src = primaryImage ?: return@PrimaryActionButton
            vm.runTask {
                StudioCreatorProEngine.writeEditedJpegExif(
                    context,
                    src,
                    EditableExifData(title, artist, copyright, dateTaken, make, model)
                )
            }
        }
    }
}
