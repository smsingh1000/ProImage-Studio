package com.example.ui.screens.tools

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun CreativeLabToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    when (toolId) {
        ToolId.EYEDROPPER_PICKER -> EyedropperSection(vm, primaryImage, onPickSingleImage, onCanvasTouchChange)
        ToolId.REPLACE_COLOR -> ReplaceColorSection(vm, primaryImage, isProcessing, onPickSingleImage, onCanvasTouchChange)
        ToolId.ARTISTIC_FILTERS -> ArtisticFiltersSection(vm, primaryImage, isProcessing, onPickSingleImage)
        ToolId.MEME_GENERATOR -> MemeGeneratorSection(vm, primaryImage, isProcessing, onPickSingleImage)
        ToolId.QR_CODE_STUDIO -> QrCodeStudioSection(vm, primaryImage, isProcessing, onPickSingleImage)
        else -> Unit
    }
}

@Composable
private fun EyedropperSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    onPickSingleImage: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var sampled by remember(primaryImage) {
        mutableStateOf(primaryImage?.let {
            CreativeLabEngine.inspectColor(it.bitmap.getPixel(it.width / 2, it.height / 2))
        })
    }
    var touchNorm by remember(primaryImage) { mutableStateOf(Offset(0.5f, 0.5f)) }
    var isDragging by remember { mutableStateOf(false) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    if (primaryImage != null) {
        val imgBmp = remember(primaryImage) { primaryImage.bitmap.asImageBitmap() }
        SectionCard("Tap or Drag to Sample Pixel") {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        (primaryImage.width.toFloat() / primaryImage.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .testTag("eyedropper_canvas")
                    .pointerInput(primaryImage) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onCanvasTouchChange(true)
                            isDragging = true
                            down.consume()

                            fun sampleAt(pos: Offset) {
                                val nx = (pos.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (pos.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                touchNorm = Offset(nx, ny)
                                val px = (nx * (primaryImage.width - 1)).roundToInt().coerceIn(0, primaryImage.width - 1)
                                val py = (ny * (primaryImage.height - 1)).roundToInt().coerceIn(0, primaryImage.height - 1)
                                sampled = CreativeLabEngine.inspectColor(primaryImage.bitmap.getPixel(px, py))
                            }

                            sampleAt(down.position)
                            try {
                                do {
                                    val event = awaitPointerEvent()
                                    val ptr = event.changes.firstOrNull { it.pressed }
                                    if (ptr != null) {
                                        ptr.consume()
                                        sampleAt(ptr.position)
                                    }
                                } while (event.changes.any { it.pressed })
                            } finally {
                                isDragging = false
                                onCanvasTouchChange(false)
                            }
                        }
                    }
            ) {
                drawImage(
                    image = imgBmp,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                )
                val cx = touchNorm.x * size.width
                val cy = touchNorm.y * size.height

                // Crosshair marker
                drawCircle(color = Color.White, radius = 14f, center = Offset(cx, cy), style = Stroke(4f))
                drawCircle(color = Color.Black, radius = 17f, center = Offset(cx, cy), style = Stroke(2f))

                // Magnifier loupe preview while dragging (or corner badge)
                val loupeR = min(size.width, size.height) * 0.14f
                val loupeCenter = if (isDragging) {
                    Offset(
                        cx.coerceIn(loupeR + 8f, size.width - loupeR - 8f),
                        if (cy > loupeR * 2.4f) cy - loupeR * 1.65f else cy + loupeR * 1.65f
                    )
                } else {
                    Offset(size.width - loupeR - 14f, loupeR + 14f)
                }
                val patchPx = 22
                val srcX = (touchNorm.x * (primaryImage.width - 1)).roundToInt() - patchPx / 2
                val srcY = (touchNorm.y * (primaryImage.height - 1)).roundToInt() - patchPx / 2
                val clampedX = srcX.coerceIn(0, (primaryImage.width - patchPx).coerceAtLeast(0))
                val clampedY = srcY.coerceIn(0, (primaryImage.height - patchPx).coerceAtLeast(0))
                val patchW = patchPx.coerceAtMost(primaryImage.width)
                val patchH = patchPx.coerceAtMost(primaryImage.height)

                val loupePath = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            loupeCenter.x - loupeR,
                            loupeCenter.y - loupeR,
                            loupeCenter.x + loupeR,
                            loupeCenter.y + loupeR
                        )
                    )
                }
                clipPath(loupePath) {
                    drawImage(
                        image = imgBmp,
                        srcOffset = IntOffset(clampedX, clampedY),
                        srcSize = IntSize(patchW, patchH),
                        dstOffset = IntOffset((loupeCenter.x - loupeR).roundToInt(), (loupeCenter.y - loupeR).roundToInt()),
                        dstSize = IntSize((loupeR * 2).roundToInt(), (loupeR * 2).roundToInt())
                    )
                    drawLine(
                        Color.White,
                        Offset(loupeCenter.x - 10f, loupeCenter.y),
                        Offset(loupeCenter.x + 10f, loupeCenter.y),
                        strokeWidth = 2.5f
                    )
                    drawLine(
                        Color.White,
                        Offset(loupeCenter.x, loupeCenter.y - 10f),
                        Offset(loupeCenter.x, loupeCenter.y + 10f),
                        strokeWidth = 2.5f
                    )
                }
                drawCircle(
                    color = sampled?.let { Color(it.colorInt) } ?: Color.White,
                    radius = loupeR,
                    center = loupeCenter,
                    style = Stroke(8f)
                )
                drawCircle(Color.White, radius = loupeR + 4f, center = loupeCenter, style = Stroke(2f))
            }
        }

        sampled?.let { color ->
            SectionCard("Sampled Color") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(color.colorInt))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(color.hex, style = MaterialTheme.typography.titleMedium)
                        Text(color.rgb, style = MaterialTheme.typography.bodySmall)
                        Text(color.hsl, style = MaterialTheme.typography.bodySmall)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("HEX" to color.hex, "RGB" to color.rgb, "HSL" to color.hsl).forEach { (label, value) ->
                        FilledTonalButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(value))
                                vm.showMessage("Copied $value")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_color_${label.lowercase()}")
                        ) {
                            Text(label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplaceColorSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    var sourceColor by remember(primaryImage) {
        mutableIntStateOf(primaryImage?.let { it.bitmap.getPixel(4, 4) } ?: AndroidColor.WHITE)
    }
    var tolerance by remember { mutableFloatStateOf(42f) }
    val targetSwatches = listOf(
        "White" to AndroidColor.WHITE,
        "Blue" to AndroidColor.rgb(37, 99, 235),
        "Red" to AndroidColor.rgb(220, 38, 38),
        "Green" to AndroidColor.rgb(22, 163, 74),
        "Black" to AndroidColor.BLACK,
        "Gold" to AndroidColor.rgb(245, 158, 11)
    )
    var targetIdx by remember { mutableIntStateOf(1) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    if (primaryImage != null) {
        val imgBmp = remember(primaryImage) { primaryImage.bitmap.asImageBitmap() }
        SectionCard("Tap Image to Pick Source Color") {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        (primaryImage.width.toFloat() / primaryImage.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f)
                    )
                    .clip(RoundedCornerShape(14.dp))
                    .testTag("replace_color_canvas")
                    .pointerInput(primaryImage) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onCanvasTouchChange(true)
                            down.consume()
                            try {
                                val nx = (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val px = (nx * (primaryImage.width - 1)).roundToInt().coerceIn(0, primaryImage.width - 1)
                                val py = (ny * (primaryImage.height - 1)).roundToInt().coerceIn(0, primaryImage.height - 1)
                                sourceColor = primaryImage.bitmap.getPixel(px, py)
                            } finally {
                                onCanvasTouchChange(false)
                            }
                        }
                    }
            ) {
                drawImage(
                    image = imgBmp,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(sourceColor))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                )
                Text(
                    text = "Source: ${CreativeLabEngine.inspectColor(sourceColor).hex}",
                    style = MaterialTheme.typography.titleSmall
                )
            }

            SliderControlRow(
                label = "Color Tolerance",
                valueLabel = tolerance.roundToInt().toString(),
                value = tolerance,
                valueRange = 8f..140f,
                onValueChange = { tolerance = it }
            )

            Text("Replacement Color", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                targetSwatches.forEachIndexed { idx, (label, col) ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(col))
                            .border(
                                width = if (idx == targetIdx) 3.dp else 1.dp,
                                color = if (idx == targetIdx) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                shape = CircleShape
                            )
                            .clickable { targetIdx = idx }
                            .testTag("replace_swatch_${label.lowercase()}")
                    )
                }
            }

            PrimaryActionButton(
                text = "Replace with ${targetSwatches[targetIdx].first}",
                isLoading = isProcessing,
                icon = Icons.Rounded.FormatColorFill,
                testTag = "replace_color_button"
            ) {
                vm.runTask {
                    CreativeLabEngine.replaceColor(
                        source = primaryImage.bitmap,
                        targetSrcColor = sourceColor,
                        replacementColor = targetSwatches[targetIdx].second,
                        tolerance = tolerance.roundToInt()
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtisticFiltersSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val styles = ArtisticStyle.entries
    var styleIdx by remember { mutableIntStateOf(0) }
    var intensity by remember { mutableFloatStateOf(0.7f) }
    var asciiText by remember(primaryImage, styleIdx) { mutableStateOf<String?>(null) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Artistic Style") {
        PresetChipRow(
            items = styles.map { it.label },
            selectedIndex = styleIdx,
            onSelect = { styleIdx = it }
        )
        val style = styles[styleIdx]
        if (style == ArtisticStyle.PENCIL_SKETCH || style == ArtisticStyle.VIGNETTE) {
            SliderControlRow(
                label = "Effect Intensity",
                valueLabel = "${(intensity * 100).roundToInt()}%",
                value = intensity,
                valueRange = 0.25f..1f,
                onValueChange = { intensity = it }
            )
        }
        PrimaryActionButton(
            text = "Apply ${style.label}",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.Brush,
            testTag = "apply_artistic_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            vm.runTask {
                val (out, ascii) = CreativeLabEngine.applyArtisticFilter(bmp, style, intensity)
                asciiText = ascii
                out
            }
        }
    }

    asciiText?.let { text ->
        SectionCard("ASCII Art Text") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(text))
                        vm.showMessage("ASCII art copied!")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("copy_ascii_button")
                ) {
                    Text("Copy TXT")
                }
                OutlinedButton(
                    onClick = { vm.saveTextAsFile(text, "ascii_art.txt") },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_ascii_button")
                ) {
                    Text("Save TXT")
                }
            }
        }
    }
}

@Composable
private fun MemeGeneratorSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    var topText by remember { mutableStateOf("") }
    var bottomText by remember { mutableStateOf("") }
    var fontScale by remember { mutableFloatStateOf(1f) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Meme Captions") {
        OutlinedTextField(
            value = topText,
            onValueChange = { topText = it },
            label = { Text("Top Text") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("meme_top_input")
        )
        OutlinedTextField(
            value = bottomText,
            onValueChange = { bottomText = it },
            label = { Text("Bottom Text") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("meme_bottom_input")
        )
        SliderControlRow(
            label = "Font Size Scale",
            valueLabel = "${(fontScale * 100).roundToInt()}%",
            value = fontScale,
            valueRange = 0.5f..1.6f,
            onValueChange = { fontScale = it }
        )
        PrimaryActionButton(
            text = "Create Meme",
            isLoading = isProcessing,
            enabled = primaryImage != null && (topText.isNotBlank() || bottomText.isNotBlank()),
            icon = Icons.Rounded.SentimentVerySatisfied,
            testTag = "create_meme_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            vm.runTask {
                CreativeLabEngine.renderMeme(bmp, topText, bottomText, fontScale)
            }
        }
    }
}

@Composable
private fun QrCodeStudioSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Generate, 1 = Scan

    PresetChipRow(
        items = listOf("Generate QR", "Scan QR from Image"),
        selectedIndex = modeIdx,
        onSelect = {
            modeIdx = it
            vm.clearOutput()
        }
    )

    if (modeIdx == 0) {
        val types = listOf("Text", "URL", "WiFi", "UPI")
        var typeIdx by remember { mutableIntStateOf(1) }
        var textField by remember { mutableStateOf("https://example.com") }
        var wifiSsid by remember { mutableStateOf("") }
        var wifiPass by remember { mutableStateOf("") }
        var upiId by remember { mutableStateOf("") }
        var upiName by remember { mutableStateOf("") }
        var upiAmount by remember { mutableStateOf("") }
        val sizeOptions = listOf(512, 720, 1024)
        var sizeIdx by remember { mutableIntStateOf(1) }
        val fgColors = listOf("Black" to AndroidColor.BLACK, "Navy" to AndroidColor.rgb(15, 23, 82), "Indigo" to AndroidColor.rgb(55, 48, 163))
        var fgIdx by remember { mutableIntStateOf(0) }

        val payload = when (typeIdx) {
            0 -> textField
            1 -> if (textField.isBlank()) "" else if (textField.startsWith("http")) textField else "https://$textField"
            2 -> if (wifiSsid.isBlank()) "" else "WIFI:T:WPA;S:$wifiSsid;P:$wifiPass;;"
            else -> if (upiId.isBlank()) "" else buildString {
                append("upi://pay?pa=${upiId.trim()}&pn=${upiName.trim().ifEmpty { "Payee" }}")
                if (upiAmount.isNotBlank()) append("&am=${upiAmount.trim()}")
                append("&cu=INR")
            }
        }

        SectionCard("QR Content") {
            PresetChipRow(types, typeIdx, onSelect = { typeIdx = it })
            when (typeIdx) {
                0, 1 -> OutlinedTextField(
                    value = textField,
                    onValueChange = { textField = it },
                    label = { Text(if (typeIdx == 0) "Text Content" else "Website URL") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("qr_payload_input")
                )
                2 -> {
                    OutlinedTextField(
                        value = wifiSsid,
                        onValueChange = { wifiSsid = it },
                        label = { Text("WiFi Network Name (SSID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = wifiPass,
                        onValueChange = { wifiPass = it },
                        label = { Text("WiFi Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    OutlinedTextField(
                        value = upiId,
                        onValueChange = { upiId = it },
                        label = { Text("UPI ID (e.g. name@upi)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = upiName,
                        onValueChange = { upiName = it },
                        label = { Text("Payee Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = upiAmount,
                        onValueChange = { upiAmount = it },
                        label = { Text("Amount in INR (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Text("Resolution", style = MaterialTheme.typography.titleSmall)
            PresetChipRow(sizeOptions.map { "${it}px" }, sizeIdx, onSelect = { sizeIdx = it })
            Text("QR Color", style = MaterialTheme.typography.titleSmall)
            PresetChipRow(fgColors.map { it.first }, fgIdx, onSelect = { fgIdx = it })

            PrimaryActionButton(
                text = "Generate QR Code PNG",
                isLoading = isProcessing,
                enabled = payload.isNotBlank(),
                icon = Icons.Rounded.QrCode2,
                testTag = "qr_generate_button"
            ) {
                vm.runTask {
                    CreativeLabEngine.generateQrCode(
                        payload = payload,
                        sizePx = sizeOptions[sizeIdx],
                        fgColor = fgColors[fgIdx].second,
                        bgColor = AndroidColor.WHITE
                    )
                }
            }
        }
    } else {
        var scanResult by remember(primaryImage) { mutableStateOf<String?>(null) }
        var scanAttempted by remember(primaryImage) { mutableStateOf(false) }

        ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

        PrimaryActionButton(
            text = "Scan QR Code Offline",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.QrCodeScanner,
            testTag = "qr_scan_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            scope.launch {
                scanResult = CreativeLabEngine.scanQrFromBitmap(bmp)
                scanAttempted = true
            }
        }

        if (scanAttempted) {
            SectionCard("Scan Result") {
                val decoded = scanResult
                if (decoded != null) {
                    Text(
                        text = decoded,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("qr_scan_result_text")
                    )
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(decoded))
                            vm.showMessage("Copied decoded QR text.")
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("copy_qr_result_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Decoded Text")
                    }
                } else {
                    Text(
                        text = "No QR code detected in this image. Try cropping closer or improving lighting.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
