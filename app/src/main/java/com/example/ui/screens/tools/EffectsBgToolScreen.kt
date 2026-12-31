package com.example.ui.screens.tools

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.min
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun EffectsBgToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingle: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit = {}
) {
    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingle)

    when (toolId) {
        ToolId.EFFECTS_FILTERS -> {
            var brightness by remember { mutableFloatStateOf(0f) }
            var contrast by remember { mutableFloatStateOf(1f) }
            var saturation by remember { mutableFloatStateOf(1f) }
            var blur by remember { mutableFloatStateOf(0f) }
            var sharpen by remember { mutableFloatStateOf(0f) }
            var grayscale by remember { mutableStateOf(false) }
            var bwEnabled by remember { mutableStateOf(false) }
            var bwThreshold by remember { mutableFloatStateOf(128f) }
            var invert by remember { mutableStateOf(false) }
            var pixelArt by remember { mutableFloatStateOf(1f) }

            SectionCard(title = "Filters, Adjustments & Pixel Art") {
                SliderControlRow("Brightness", "${brightness.roundToInt()}", brightness, -80f..80f, { brightness = it })
                SliderControlRow("Contrast", String.format("%.2f×", contrast), contrast, 0.3f..2.0f, { contrast = it })
                SliderControlRow("Saturation", String.format("%.2f×", saturation), saturation, 0f..2.4f, { saturation = it })
                SliderControlRow("Blur Radius", "${blur.roundToInt()} px", blur, 0f..16f, { blur = it })
                SliderControlRow("Sharpen (3×3)", String.format("%.1f", sharpen), sharpen, 0f..2.0f, { sharpen = it })
                SliderControlRow("Pixel Art Block", if (pixelArt.roundToInt() <= 1) "Off" else "${pixelArt.roundToInt()} px", pixelArt, 1f..32f, { pixelArt = it })

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = grayscale, onClick = { grayscale = !grayscale }, label = { Text("Grayscale") }, modifier = Modifier.heightIn(min = 48.dp))
                    FilterChip(selected = bwEnabled, onClick = { bwEnabled = !bwEnabled }, label = { Text("B&W") }, modifier = Modifier.heightIn(min = 48.dp))
                    FilterChip(selected = invert, onClick = { invert = !invert }, label = { Text("Invert") }, modifier = Modifier.heightIn(min = 48.dp))
                }
                if (bwEnabled) {
                    SliderControlRow("B&W Threshold", "${bwThreshold.roundToInt()}", bwThreshold, 10f..245f, { bwThreshold = it })
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            brightness = 0f; contrast = 1f; saturation = 1f
                            blur = 0f; sharpen = 0f; grayscale = false
                            bwEnabled = false; invert = false; pixelArt = 1f
                        },
                        modifier = Modifier.heightIn(min = 50.dp)
                    ) {
                        Text("Reset")
                    }
                    PrimaryActionButton(
                        text = "Apply Effects",
                        isLoading = isProcessing,
                        enabled = primaryImage != null,
                        icon = Icons.Rounded.Tune,
                        testTag = "apply_effects_button"
                    ) {
                        val src = primaryImage ?: return@PrimaryActionButton
                        vm.runTask {
                            EffectsEngine.applyEffects(
                                src.bitmap,
                                EffectParams(
                                    brightness = brightness,
                                    contrast = contrast,
                                    saturation = saturation,
                                    blurRadius = blur.roundToInt(),
                                    sharpenAmount = sharpen,
                                    grayscale = grayscale,
                                    bwThreshold = if (bwEnabled) bwThreshold.roundToInt() else -1,
                                    invert = invert,
                                    pixelArtSize = pixelArt.roundToInt()
                                )
                            )
                        }
                    }
                }
            }
        }

        ToolId.PRIVACY_CENSOR -> {
            var pixelateMode by remember { mutableStateOf(true) }
            var strength by remember { mutableFloatStateOf(18f) }
            val boxes = remember { mutableStateListOf<CensorRect>() }
            var dragStart by remember { mutableStateOf<Offset?>(null) }
            var dragCurrent by remember { mutableStateOf<Offset?>(null) }

            SectionCard(title = "Privacy Censor (Drag Boxes to Hide)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = pixelateMode,
                        onClick = { pixelateMode = true },
                        label = { Text("Pixelate") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = !pixelateMode,
                        onClick = { pixelateMode = false },
                        label = { Text("Blur") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                SliderControlRow("Strength", "${strength.roundToInt()}", strength, 8f..32f, { strength = it })

                if (primaryImage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pointerInput(pixelateMode) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    onCanvasTouchChange(true)
                                    down.consume()
                                    try {
                                        val normStart = Offset(
                                            (down.position.x / size.width).coerceIn(0f, 1f),
                                            (down.position.y / size.height).coerceIn(0f, 1f)
                                        )
                                        dragStart = normStart
                                        dragCurrent = normStart
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) break
                                            dragCurrent = Offset(
                                                (change.position.x / size.width).coerceIn(0f, 1f),
                                                (change.position.y / size.height).coerceIn(0f, 1f)
                                            )
                                            change.consume()
                                        }
                                        val s = dragStart
                                        val e = dragCurrent
                                        if (s != null && e != null) {
                                            boxes.add(CensorRect(s.x, s.y, e.x, e.y, pixelateMode))
                                        }
                                        dragStart = null
                                        dragCurrent = null
                                    } finally {
                                        onCanvasTouchChange(false)
                                    }
                                }
                            }
                            .testTag("censor_canvas")
                    ) {
                        Image(
                            bitmap = primaryImage.bitmap.asImageBitmap(),
                            contentDescription = "Censor canvas",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            boxes.forEach { b ->
                                val l = min(b.leftFrac, b.rightFrac) * size.width
                                val t = min(b.topFrac, b.bottomFrac) * size.height
                                val cw = (max(b.leftFrac, b.rightFrac) - min(b.leftFrac, b.rightFrac)) * size.width
                                val ch = (max(b.topFrac, b.bottomFrac) - min(b.topFrac, b.bottomFrac)) * size.height
                                drawRect(
                                    color = if (b.pixelate) Color(0x884F46E5) else Color(0x880EA5E9),
                                    topLeft = Offset(l, t),
                                    size = Size(cw, ch)
                                )
                                drawRect(Color.White, Offset(l, t), Size(cw, ch), style = Stroke(2.5f))
                            }
                            val s = dragStart
                            val e = dragCurrent
                            if (s != null && e != null) {
                                val l = min(s.x, e.x) * size.width
                                val t = min(s.y, e.y) * size.height
                                drawRect(
                                    Color(0x66F59E0B),
                                    Offset(l, t),
                                    Size(kotlin.math.abs(e.x - s.x) * size.width, kotlin.math.abs(e.y - s.y) * size.height)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${boxes.size} censor box${if (boxes.size != 1) "es" else ""}", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { boxes.clear() }) { Text("Clear Boxes") }
                    }
                }

                PrimaryActionButton(
                    text = "Apply Privacy Censor",
                    isLoading = isProcessing,
                    enabled = primaryImage != null && boxes.isNotEmpty(),
                    icon = Icons.Rounded.BlurOn,
                    testTag = "apply_censor_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask { EffectsEngine.applyCensorRegions(src.bitmap, boxes.toList(), strength.roundToInt()) }
                }
            }
        }

        else -> {
            var tolerance by remember { mutableFloatStateOf(42f) }
            val bgChoices = listOf(
                "Transparent" to null,
                "White" to AndroidColor.WHITE,
                "Passport Blue" to AndroidColor.rgb(30, 102, 200),
                "Red" to AndroidColor.rgb(200, 38, 48)
            )
            var bgIdx by remember { mutableIntStateOf(1) }
            var brushMode by remember { mutableIntStateOf(0) } // 0 = off, 1 = erase, 2 = restore
            val marks = remember { mutableStateListOf<BrushMark>() }
            var markCount by remember { mutableIntStateOf(0) }

            SectionCard(title = "Quick Offline Background Changer") {
                SliderControlRow("Chroma Tolerance", "${tolerance.roundToInt()}", tolerance, 10f..110f, { tolerance = it })
                PresetChipRow(bgChoices.map { it.first }, bgIdx, { bgIdx = it })
                Text("Optional Manual Touch-Up Brush", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = brushMode == 0, onClick = { brushMode = 0 }, label = { Text("Auto Only") }, modifier = Modifier.heightIn(min = 48.dp))
                    FilterChip(selected = brushMode == 1, onClick = { brushMode = 1 }, label = { Text("Erase") }, modifier = Modifier.heightIn(min = 48.dp))
                    FilterChip(selected = brushMode == 2, onClick = { brushMode = 2 }, label = { Text("Restore") }, modifier = Modifier.heightIn(min = 48.dp))
                }

                if (primaryImage != null && brushMode != 0) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .pointerInput(brushMode) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    onCanvasTouchChange(true)
                                    down.consume()
                                    try {
                                        marks.add(
                                            BrushMark(
                                                xFrac = (down.position.x / size.width).coerceIn(0f, 1f),
                                                yFrac = (down.position.y / size.height).coerceIn(0f, 1f),
                                                radiusFrac = 0.055f,
                                                isRestore = brushMode == 2
                                            )
                                        )
                                        markCount++
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) break
                                            marks.add(
                                                BrushMark(
                                                    xFrac = (change.position.x / size.width).coerceIn(0f, 1f),
                                                    yFrac = (change.position.y / size.height).coerceIn(0f, 1f),
                                                    radiusFrac = 0.055f,
                                                    isRestore = brushMode == 2
                                                )
                                            )
                                            markCount++
                                            change.consume()
                                        }
                                    } finally {
                                        onCanvasTouchChange(false)
                                    }
                                }
                            }
                            .testTag("bg_brush_canvas")
                    ) {
                        Image(
                            bitmap = primaryImage.bitmap.asImageBitmap(),
                            contentDescription = "Brush touch-up preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            @Suppress("UNUSED_EXPRESSION") markCount
                            marks.forEach { m ->
                                drawCircle(
                                    color = if (m.isRestore) Color(0x6610B981) else Color(0x66E11D48),
                                    radius = m.radiusFrac * min(size.width, size.height),
                                    center = Offset(m.xFrac * size.width, m.yFrac * size.height)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${marks.size} brush strokes", style = MaterialTheme.typography.labelMedium)
                        TextButton(onClick = { marks.clear(); markCount++ }) { Text("Clear Brush") }
                    }
                }

                PrimaryActionButton(
                    text = "Remove & Replace Background",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.AutoFixHigh,
                    testTag = "run_bg_changer_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        EffectsEngine.removeAndReplaceBackground(
                            source = src.bitmap,
                            tolerance = tolerance.roundToInt(),
                            replacementColor = bgChoices[bgIdx].second,
                            brushMarks = marks.toList()
                        )
                    }
                }
            }
        }
    }
}
