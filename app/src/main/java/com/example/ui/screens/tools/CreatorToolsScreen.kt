package com.example.ui.screens.tools

import android.graphics.Color as AndroidColor
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.roundToInt

@Composable
fun CreatorToolsScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    bulkImages: List<SourceImage>,
    palette: List<PaletteSwatch>,
    isProcessing: Boolean,
    onPickImages: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    when (toolId) {
        ToolId.MERGE_COLLAGE -> {
            var collageMode by remember { mutableStateOf(false) }
            var horizontal by remember { mutableStateOf(false) }
            var collageCount by remember { mutableIntStateOf(4) }
            var padding by remember { mutableFloatStateOf(16f) }

            ImagePickerBanner(
                source = primaryImage,
                bulkCount = bulkImages.size,
                allowMultiple = true,
                onPickSingle = onPickImages,
                onPickMultiple = onPickImages
            )

            SectionCard(title = "Merge Photo/Sig, Join & Collage") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !collageMode,
                        onClick = { collageMode = false },
                        label = { Text("Join / Merge") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = collageMode,
                        onClick = { collageMode = true },
                        label = { Text("Grid Collage") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                if (!collageMode) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !horizontal,
                            onClick = { horizontal = false },
                            label = { Text("Vertical (Photo + Sig)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = horizontal,
                            onClick = { horizontal = true },
                            label = { Text("Horizontal") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(2, 3, 4, 6).forEach { cnt ->
                            FilterChip(
                                selected = collageCount == cnt,
                                onClick = { collageCount = cnt },
                                label = { Text("$cnt Grid") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                SliderControlRow("Gap / Padding", "${padding.roundToInt()} px", padding, 0f..48f, { padding = it })

                PrimaryActionButton(
                    text = if (collageMode) "Build $collageCount-Photo Collage" else "Merge ${bulkImages.size.coerceAtLeast(1)} Images",
                    isLoading = isProcessing,
                    enabled = bulkImages.isNotEmpty(),
                    icon = Icons.Rounded.Dashboard,
                    testTag = "run_merge_collage_button"
                ) {
                    val imgs = bulkImages.map { it.bitmap }
                    vm.runTask {
                        if (collageMode) {
                            CreatorEngine.makeCollage(imgs, collageCount, padding.roundToInt(), AndroidColor.WHITE)
                        } else {
                            CreatorEngine.joinImages(imgs, horizontal, padding.roundToInt(), AndroidColor.WHITE)
                        }
                    }
                }
            }
        }

        ToolId.WATERMARK_TEXT_BORDER -> {
            var watermarkText by remember { mutableStateOf("© ProImage") }
            var opacity by remember { mutableFloatStateOf(0.35f) }
            var angle by remember { mutableFloatStateOf(-25f) }
            var tiled by remember { mutableStateOf(true) }
            var textSize by remember { mutableFloatStateOf(28f) }
            var borderPx by remember { mutableFloatStateOf(0f) }
            val colors = listOf("White" to AndroidColor.WHITE, "Black" to AndroidColor.BLACK, "Indigo" to AndroidColor.rgb(79, 70, 229))
            var colorIdx by remember { mutableIntStateOf(0) }

            ImagePickerBanner(source = primaryImage, onPickSingle = onPickImages)

            SectionCard(title = "Watermark, Text & Frame Border") {
                OutlinedTextField(
                    value = watermarkText,
                    onValueChange = { watermarkText = it },
                    label = { Text("Watermark / Overlay Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("watermark_input")
                )
                PresetChipRow(colors.map { it.first }, colorIdx, { colorIdx = it })
                SliderControlRow("Opacity", "${(opacity * 100).roundToInt()}%", opacity, 0.1f..1f, { opacity = it })
                SliderControlRow("Angle", "${angle.roundToInt()}°", angle, -60f..60f, { angle = it })
                SliderControlRow("Text Size", "${textSize.roundToInt()}", textSize, 14f..72f, { textSize = it })
                SliderControlRow("Outer White Border", "${borderPx.roundToInt()} px", borderPx, 0f..90f, { borderPx = it })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Tile Diagonal Watermark", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = tiled, onCheckedChange = { tiled = it })
                }

                PrimaryActionButton(
                    text = "Apply Watermark & Border",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.BrandingWatermark,
                    testTag = "apply_watermark_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        CreatorEngine.applyWatermarkTextBorder(
                            src.bitmap, watermarkText, opacity, angle, tiled,
                            textSize, colors[colorIdx].second, borderPx.roundToInt(), AndroidColor.WHITE
                        )
                    }
                }
            }
        }

        ToolId.SIGNATURE_MAKER -> {
            var drawMode by remember { mutableStateOf(true) }
            var typedName by remember { mutableStateOf("") }
            var usePacifico by remember { mutableStateOf(false) }
            var transparentPng by remember { mutableStateOf(true) }
            var strokeWidth by remember { mutableFloatStateOf(8f) }
            val inkOptions = listOf("Black" to AndroidColor.BLACK, "Blue Ink" to AndroidColor.rgb(29, 78, 216))
            var inkIdx by remember { mutableIntStateOf(0) }
            val strokes = remember { mutableStateListOf<MutableList<PointF>>() }
            var strokeVersion by remember { mutableIntStateOf(0) }

            SectionCard(title = "Signature Maker (Draw or Type)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = drawMode,
                        onClick = { drawMode = true },
                        label = { Text("Draw Pad") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = !drawMode,
                        onClick = { drawMode = false },
                        label = { Text("Type Cursive") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                PresetChipRow(inkOptions.map { it.first }, inkIdx, { inkIdx = it })

                if (drawMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    onCanvasTouchChange(true)
                                    down.consume()
                                    try {
                                        val list = mutableListOf(
                                            PointF(
                                                (down.position.x / size.width).coerceIn(0f, 1f),
                                                (down.position.y / size.height).coerceIn(0f, 1f)
                                            )
                                        )
                                        strokes.add(list)
                                        strokeVersion++
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) break
                                            list.add(
                                                PointF(
                                                    (change.position.x / size.width).coerceIn(0f, 1f),
                                                    (change.position.y / size.height).coerceIn(0f, 1f)
                                                )
                                            )
                                            strokeVersion++
                                            change.consume()
                                        }
                                    } finally {
                                        onCanvasTouchChange(false)
                                    }
                                }
                            }
                            .testTag("signature_canvas")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Subscribe to strokeVersion for immediate smooth redraws
                            @Suppress("UNUSED_EXPRESSION") strokeVersion
                            val color = Color(inkOptions[inkIdx].second)
                            strokes.forEach { pts ->
                                if (pts.size < 2) return@forEach
                                val path = Path()
                                path.moveTo(pts[0].x * size.width, pts[0].y * size.height)
                                for (i in 1 until pts.size) {
                                    path.lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = color,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                        if (strokes.isEmpty()) {
                            Text(
                                "Sign smoothly here with your finger",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { strokes.clear(); strokeVersion++ }) {
                            Icon(Icons.Rounded.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Clear")
                        }
                        Text("Stroke: ${strokeWidth.roundToInt()}px", style = MaterialTheme.typography.labelMedium)
                    }
                    Slider(value = strokeWidth, onValueChange = { strokeWidth = it }, valueRange = 4f..18f)
                } else {
                    OutlinedTextField(
                        value = typedName,
                        onValueChange = { typedName = it },
                        label = { Text("Type Your Signature Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("typed_signature_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !usePacifico,
                            onClick = { usePacifico = false },
                            label = { Text("Caveat Flow") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        FilterChip(
                            selected = usePacifico,
                            onClick = { usePacifico = true },
                            label = { Text("Pacifico Bold") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = transparentPng,
                        onClick = { transparentPng = true },
                        label = { Text("Transparent PNG") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = !transparentPng,
                        onClick = { transparentPng = false },
                        label = { Text("Exam JPG (≤18KB)") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                PrimaryActionButton(
                    text = if (transparentPng) "Export Transparent PNG" else "Export 10–20KB JPG",
                    isLoading = isProcessing,
                    enabled = if (drawMode) strokes.isNotEmpty() else typedName.isNotBlank(),
                    icon = Icons.Rounded.Draw,
                    testTag = "export_signature_button"
                ) {
                    vm.runTask {
                        CreatorEngine.renderSignature(
                            context = context,
                            strokes = if (drawMode) strokes.map { it.toList() } else emptyList(),
                            typedText = if (!drawMode) typedName else "",
                            usePacifico = usePacifico,
                            inkColor = inkOptions[inkIdx].second,
                            strokeWidth = strokeWidth * 1.4f,
                            transparentPng = transparentPng,
                            targetJpgKb = 18
                        )
                    }
                }
            }
        }

        ToolId.TEXT_TO_HANDWRITING -> {
            var notes by remember { mutableStateOf("ProImage Studio creates realistic handwritten A4 pages 100% offline.\n\nWrite assignments, notes, or letters cleanly!") }
            var lined by remember { mutableStateOf(true) }
            var asPdf by remember { mutableStateOf(false) }
            val inks = listOf("Blue Pen" to AndroidColor.rgb(24, 62, 168), "Black Pen" to AndroidColor.rgb(25, 25, 30), "Crimson" to AndroidColor.rgb(153, 27, 27))
            var inkIdx by remember { mutableIntStateOf(0) }

            SectionCard(title = "Text to Handwriting (A4 Paper)") {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Enter text to handwrite") },
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth().testTag("handwriting_input")
                )
                PresetChipRow(inks.map { it.first }, inkIdx, { inkIdx = it })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Lined Notebook Paper", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = lined, onCheckedChange = { lined = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !asPdf, onClick = { asPdf = false }, label = { Text("Export JPG") }, modifier = Modifier.heightIn(min = 48.dp))
                    FilterChip(selected = asPdf, onClick = { asPdf = true }, label = { Text("Export PDF") }, modifier = Modifier.heightIn(min = 48.dp))
                }
                PrimaryActionButton(
                    text = if (asPdf) "Generate Handwritten PDF" else "Generate Handwritten Image",
                    isLoading = isProcessing,
                    enabled = notes.isNotBlank(),
                    icon = Icons.Rounded.EditNote,
                    testTag = "generate_handwriting_button"
                ) {
                    vm.runTask {
                        CreatorEngine.renderHandwriting(context, notes, inks[inkIdx].second, lined, asPdf)
                    }
                }
            }
        }

        ToolId.MATH_TO_IMAGE -> {
            var latex by remember { mutableStateOf("x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}") }
            var darkCard by remember { mutableStateOf(false) }

            SectionCard(title = "Offline Math / LaTeX to Image") {
                OutlinedTextField(
                    value = latex,
                    onValueChange = { latex = it },
                    label = { Text("Formula / LaTeX") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("latex_input")
                )
                PresetChipRow(
                    items = listOf("Quadratic", "Einstein", "Sum", "Integral"),
                    selectedIndex = -1,
                    onSelect = { i ->
                        latex = when (i) {
                            0 -> "x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}"
                            1 -> "E = mc^2"
                            2 -> "\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}"
                            else -> "\\int_0^\\infty e^{-x^2} dx = \\frac{\\sqrt{\\pi}}{2}"
                        }
                    }
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (darkCard) Color(0xFF0F172A) else Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    Text(
                        text = CreatorEngine.prettifyLatex(latex),
                        style = MaterialTheme.typography.headlineSmall,
                        color = if (darkCard) Color(0xFFF1F5F9) else Color(0xFF0F172A),
                        modifier = Modifier.padding(20.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Dark Formula Card", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = darkCard, onCheckedChange = { darkCard = it })
                }
                PrimaryActionButton(
                    text = "Export Crisp PNG",
                    isLoading = isProcessing,
                    enabled = latex.isNotBlank(),
                    icon = Icons.Rounded.Functions,
                    testTag = "export_formula_button"
                ) {
                    vm.runTask { CreatorEngine.renderMathFormula(latex, darkCard) }
                }
            }
        }

        else -> {
            ImagePickerBanner(source = primaryImage, onPickSingle = onPickImages)

            SectionCard(title = "Top 8 Dominant Color Palette") {
                PrimaryActionButton(
                    text = "Extract Dominant Colors",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.Palette,
                    testTag = "extract_palette_button"
                ) {
                    vm.extractPaletteFromPrimary()
                }
                if (palette.isNotEmpty()) {
                    Text(
                        "Tap any swatch to copy its HEX code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    palette.forEach { swatch ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    clipboard.setText(AnnotatedString(swatch.hex))
                                    vm.showMessage("Copied ${swatch.hex}")
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(swatch.colorInt))
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(swatch.hex, style = MaterialTheme.typography.titleSmall)
                                    Text(swatch.rgb, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${swatch.percentage}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy HEX", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
