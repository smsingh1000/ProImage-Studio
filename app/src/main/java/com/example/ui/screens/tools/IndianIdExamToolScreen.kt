package com.example.ui.screens.tools

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.ImageIo
import com.example.engine.IndianIdEngine
import com.example.engine.PassportEngine
import com.example.engine.SourceImage
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun IndianIdExamToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    when (toolId) {
        ToolId.SIG_BG_CLEANER -> SignatureBgCleanerSection(vm, primaryImage, isProcessing, onPickSingleImage)
        ToolId.ID_CARD_MERGER -> IdCardMergerSection(vm, primaryImage, isProcessing)
        ToolId.EXAM_SPECIALS_EXPANDED -> ExpandedExamsSection(vm, primaryImage, isProcessing, onPickSingleImage)
        else -> Unit
    }
}

@Composable
private fun SignatureBgCleanerSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    var sensitivity by remember { mutableFloatStateOf(18f) }
    var inkIdx by remember { mutableIntStateOf(0) }
    var modeIdx by remember { mutableIntStateOf(0) }

    val inkOptions = listOf(
        "Dark Ink" to AndroidColor.rgb(18, 24, 38),
        "Jet Black" to AndroidColor.BLACK,
        "Royal Blue" to AndroidColor.rgb(18, 56, 168)
    )
    val outputModes = listOf("White JPG", "Transparent PNG", "Exam 10–20KB")

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Shadow Removal & Ink") {
        Text(
            text = "Removes gray/yellow paper shadows using adaptive local thresholding so your signature looks freshly scanned.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        SliderControlRow(
            label = "Shadow Removal Sensitivity",
            valueLabel = sensitivity.roundToInt().toString(),
            value = sensitivity,
            valueRange = 5f..45f,
            onValueChange = { sensitivity = it }
        )
        Text("Ink Color", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(
            items = inkOptions.map { it.first },
            selectedIndex = inkIdx,
            onSelect = { inkIdx = it }
        )
        Text("Output Mode", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(outputModes, modeIdx, onSelect = { modeIdx = it })

        PrimaryActionButton(
            text = "Clean Signature Background",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.CleaningServices,
            testTag = "clean_signature_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            vm.runTask {
                IndianIdEngine.cleanSignaturePaper(
                    source = bmp,
                    sensitivity = sensitivity.roundToInt(),
                    transparentBg = modeIdx == 1,
                    darkInkColor = inkOptions[inkIdx].second,
                    targetJpgKb = if (modeIdx == 2) 18 else null
                )
            }
        }
    }
}

@Composable
private fun IdCardMergerSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var frontImage by remember { mutableStateOf(primaryImage) }
    var backImage by remember { mutableStateOf<SourceImage?>(null) }
    var layoutIdx by remember { mutableIntStateOf(0) } // 0 = Side-by-Side, 1 = Stacked
    var canvasIdx by remember { mutableIntStateOf(0) } // 0 = A4, 1 = Card
    var addBorder by remember { mutableStateOf(true) }
    var exportIdx by remember { mutableIntStateOf(1) } // 0 = JPG, 1 = PDF

    LaunchedEffect(primaryImage) {
        if (frontImage == null && primaryImage != null) {
            frontImage = primaryImage
        }
    }

    val frontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = ImageIo.loadSourceImage(context, uri)
                if (loaded != null) frontImage = loaded
                else vm.showMessage("Could not load front ID image.")
            }
        }
    }
    val backPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = ImageIo.loadSourceImage(context, uri)
                if (loaded != null) backImage = loaded
                else vm.showMessage("Could not load back ID image.")
            }
        }
    }

    SectionCard("Upload ID Card Sides") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IdSlotCard(
                label = "Front Side",
                image = frontImage,
                testTag = "id_front_picker",
                modifier = Modifier.weight(1f),
                onClick = { frontPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            )
            IdSlotCard(
                label = "Back Side (opt)",
                image = backImage,
                testTag = "id_back_picker",
                modifier = Modifier.weight(1f),
                onClick = { backPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            )
        }
    }

    SectionCard("Print Layout & Export") {
        Text("Arrangement", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(listOf("Side by Side", "Stacked Top/Bottom"), layoutIdx, onSelect = { layoutIdx = it })
        Text("Page Canvas", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(listOf("A4 Printable Sheet", "Compact Card Canvas"), canvasIdx, onSelect = { canvasIdx = it })
        Text("Export Format", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(listOf("JPG (200 DPI)", "Printable PDF"), exportIdx, onSelect = { exportIdx = it })

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Add Light Card Border", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = addBorder, onCheckedChange = { addBorder = it })
        }

        PrimaryActionButton(
            text = if (exportIdx == 1) "Merge ID Card to PDF" else "Merge ID Card to JPG",
            isLoading = isProcessing,
            enabled = frontImage != null,
            icon = Icons.Rounded.CreditCard,
            testTag = "merge_id_button"
        ) {
            val front = frontImage?.bitmap ?: return@PrimaryActionButton
            vm.runTask {
                IndianIdEngine.mergeIdFrontBack(
                    front = front,
                    back = backImage?.bitmap,
                    sideBySide = layoutIdx == 0,
                    useA4Canvas = canvasIdx == 0,
                    addBorder = addBorder,
                    exportAsPdf = exportIdx == 1
                )
            }
        }
    }
}

@Composable
private fun IdSlotCard(
    label: String,
    image: SourceImage?,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 112.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (image != null) {
                Image(
                    bitmap = image.bitmap.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                )
            } else {
                Icon(
                    Icons.Rounded.AddCard,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = image?.name ?: label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ExpandedExamsSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val presets = IndianIdEngine.expandedExamPresets
    var selectedIdx by remember { mutableIntStateOf(0) }
    val selected = presets[selectedIdx]

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Select Indian Exam Preset") {
        PresetChipRow(
            items = presets.map { it.label },
            selectedIndex = selectedIdx,
            onSelect = { selectedIdx = it }
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(selected.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${selected.subtitle} • ${selected.dpi} DPI" +
                        (selected.targetKbMax?.let { " • Max ${it} KB" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        PrimaryActionButton(
            text = "Generate ${selected.label}",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.School,
            testTag = "expanded_exam_generate_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            vm.runTask { PassportEngine.renderGovtPreset(bmp, selected) }
        }
    }
}
