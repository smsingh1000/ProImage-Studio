package com.example.ui.screens.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.roundToInt

@Composable
fun TransformSocialToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickSingle: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit = {}
) {
    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingle)

    when (toolId) {
        ToolId.CROP_ROTATE -> {
            val aspectRatios = listOf("Free", "1:1", "4:5", "3:4", "4:3", "16:9")
            var aspectIdx by remember { mutableIntStateOf(0) }
            var leftFrac by remember { mutableFloatStateOf(0f) }
            var topFrac by remember { mutableFloatStateOf(0f) }
            var rightFrac by remember { mutableFloatStateOf(1f) }
            var bottomFrac by remember { mutableFloatStateOf(1f) }
            var rotateSteps by remember { mutableIntStateOf(0) }
            var straighten by remember { mutableFloatStateOf(0f) }
            var flipH by remember { mutableStateOf(false) }
            var flipV by remember { mutableStateOf(false) }
            var mirror by remember { mutableStateOf(false) }
            var shapeIdx by remember { mutableIntStateOf(0) }
            var cornerRadius by remember { mutableFloatStateOf(0.28f) }
            val freehandPoints = remember { mutableStateListOf<PointF>() }
            var freehandVersion by remember { mutableIntStateOf(0) }
            val isFreehand = CropShape.entries[shapeIdx] == CropShape.FREEHAND

            SectionCard(title = "Interactive Crop, Rotate & Shapes") {
                PresetChipRow(
                    items = aspectRatios,
                    selectedIndex = aspectIdx,
                    onSelect = { idx ->
                        aspectIdx = idx
                        val src = primaryImage ?: return@PresetChipRow
                        val ratio = when (idx) {
                            1 -> 1f
                            2 -> 4f / 5f
                            3 -> 3f / 4f
                            4 -> 4f / 3f
                            5 -> 16f / 9f
                            else -> {
                                leftFrac = 0f; topFrac = 0f; rightFrac = 1f; bottomFrac = 1f
                                return@PresetChipRow
                            }
                        }
                        val imgRatio = src.width.toFloat() / src.height.toFloat()
                        if (imgRatio > ratio) {
                            val cropWFrac = (ratio / imgRatio).coerceIn(0.15f, 1f)
                            val pad = (1f - cropWFrac) / 2f
                            leftFrac = pad; rightFrac = 1f - pad; topFrac = 0f; bottomFrac = 1f
                        } else {
                            val cropHFrac = (imgRatio / ratio).coerceIn(0.15f, 1f)
                            val pad = (1f - cropHFrac) / 2f
                            topFrac = pad; bottomFrac = 1f - pad; leftFrac = 0f; rightFrac = 1f
                        }
                    }
                )

                if (primaryImage != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .pointerInput(isFreehand) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    onCanvasTouchChange(true)
                                    down.consume()
                                    try {
                                        var prevPos = down.position
                                        if (isFreehand) {
                                            freehandPoints.clear()
                                            freehandPoints.add(
                                                PointF(
                                                    (prevPos.x / size.width).coerceIn(0f, 1f),
                                                    (prevPos.y / size.height).coerceIn(0f, 1f)
                                                )
                                            )
                                            freehandVersion++
                                        }
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull() ?: break
                                            if (!change.pressed) break
                                            val pos = change.position
                                            if (isFreehand) {
                                                freehandPoints.add(
                                                    PointF(
                                                        (pos.x / size.width).coerceIn(0f, 1f),
                                                        (pos.y / size.height).coerceIn(0f, 1f)
                                                    )
                                                )
                                                freehandVersion++
                                            } else {
                                                val dx = (pos.x - prevPos.x) / size.width
                                                val dy = (pos.y - prevPos.y) / size.height
                                                val w = rightFrac - leftFrac
                                                val h = bottomFrac - topFrac
                                                val nl = (leftFrac + dx).coerceIn(0f, 1f - w)
                                                val nt = (topFrac + dy).coerceIn(0f, 1f - h)
                                                leftFrac = nl; rightFrac = nl + w
                                                topFrac = nt; bottomFrac = nt + h
                                            }
                                            prevPos = pos
                                            change.consume()
                                        }
                                    } finally {
                                        onCanvasTouchChange(false)
                                    }
                                }
                            }
                            .testTag("crop_canvas")
                    ) {
                        Image(
                            bitmap = primaryImage.bitmap.asImageBitmap(),
                            contentDescription = "Crop preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (isFreehand) {
                                @Suppress("UNUSED_EXPRESSION") freehandVersion
                                if (freehandPoints.size >= 2) {
                                    val path = Path()
                                    path.moveTo(freehandPoints[0].x * size.width, freehandPoints[0].y * size.height)
                                    for (i in 1 until freehandPoints.size) {
                                        path.lineTo(freehandPoints[i].x * size.width, freehandPoints[i].y * size.height)
                                    }
                                    path.close()
                                    drawPath(path, Color(0x444F46E5))
                                    drawPath(path, Color.White, style = Stroke(width = 3f))
                                }
                            } else {
                                val l = leftFrac * size.width
                                val t = topFrac * size.height
                                val cw = (rightFrac - leftFrac) * size.width
                                val ch = (bottomFrac - topFrac) * size.height
                                drawRect(Color.Black.copy(alpha = 0.45f), Offset.Zero, Size(size.width, t))
                                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, t + ch), Size(size.width, size.height - t - ch))
                                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, t), Size(l, ch))
                                drawRect(Color.Black.copy(alpha = 0.45f), Offset(l + cw, t), Size(size.width - l - cw, ch))
                                drawRect(Color.White, Offset(l, t), Size(cw, ch), style = Stroke(width = 3f))
                            }
                        }
                    }
                    Text(
                        if (isFreehand) "Draw a closed lasso directly on the image with your finger."
                        else "Drag inside preview to reposition crop window, or use sliders below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SliderControlRow("Crop Margin X", "${(leftFrac * 100).roundToInt()}%", leftFrac, 0f..0.4f, {
                        leftFrac = it; rightFrac = (1f - it).coerceAtLeast(leftFrac + 0.1f)
                    })
                    SliderControlRow("Crop Margin Y", "${(topFrac * 100).roundToInt()}%", topFrac, 0f..0.4f, {
                        topFrac = it; bottomFrac = (1f - it).coerceAtLeast(topFrac + 0.1f)
                    })
                }

                // Quick Transform Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { rotateSteps = (rotateSteps + 1) % 4 },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${rotateSteps * 90}°")
                    }
                    FilterChip(
                        selected = flipH,
                        onClick = { flipH = !flipH },
                        label = { Text("Flip H") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = flipV,
                        onClick = { flipV = !flipV },
                        label = { Text("Flip V") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = mirror,
                        onClick = { mirror = !mirror },
                        label = { Text("Mirror") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                SliderControlRow(
                    label = "Fine Straighten",
                    valueLabel = "${straighten.roundToInt()}°",
                    value = straighten,
                    valueRange = -45f..45f,
                    onValueChange = { straighten = it }
                )

                Text("Output Shape Mask", style = MaterialTheme.typography.titleSmall)
                PresetChipRow(
                    items = CropShape.entries.map { it.label },
                    selectedIndex = shapeIdx,
                    onSelect = { shapeIdx = it }
                )
                if (CropShape.entries[shapeIdx] == CropShape.ROUNDED) {
                    SliderControlRow(
                        label = "Corner Radius",
                        valueLabel = "${(cornerRadius * 100).roundToInt()}%",
                        value = cornerRadius,
                        valueRange = 0.05f..0.85f,
                        onValueChange = { cornerRadius = it }
                    )
                }

                PrimaryActionButton(
                    text = "Apply Crop & Transform",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.Crop,
                    testTag = "apply_crop_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        TransformEngine.transformAndCrop(
                            source = src.bitmap,
                            leftFrac = leftFrac,
                            topFrac = topFrac,
                            rightFrac = rightFrac,
                            bottomFrac = bottomFrac,
                            rotate90Steps = rotateSteps,
                            straightenDegrees = straighten,
                            flipH = flipH,
                            flipV = flipV,
                            mirrorMode = mirror,
                            shape = CropShape.entries[shapeIdx],
                            cornerRadiusFrac = cornerRadius,
                            freehandPolygon = freehandPoints.toList()
                        )
                    }
                }
            }
        }

        ToolId.GRID_SPLITTER -> {
            var rows by remember { mutableFloatStateOf(3f) }
            var cols by remember { mutableFloatStateOf(3f) }

            SectionCard(title = "Instagram Grid Splitter") {
                SliderControlRow("Rows", "${rows.roundToInt()}", rows, 1f..5f, { rows = it }, steps = 3)
                SliderControlRow("Columns", "${cols.roundToInt()}", cols, 1f..5f, { cols = it }, steps = 3)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2 to 2, 3 to 3, 1 to 3, 2 to 3).forEach { (r, c) ->
                        FilterChip(
                            selected = rows.roundToInt() == r && cols.roundToInt() == c,
                            onClick = { rows = r.toFloat(); cols = c.toFloat() },
                            label = { Text("${r}×${c}") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
                PrimaryActionButton(
                    text = "Split into ${rows.roundToInt() * cols.roundToInt()} Tiles (ZIP)",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.GridView,
                    testTag = "split_grid_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTileTask { TransformEngine.splitIntoGridZip(src.bitmap, rows.roundToInt(), cols.roundToInt()) }
                }

                if (tilePreviews.isNotEmpty()) {
                    Text("Generated Tiles Preview", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(tilePreviews) { bmp ->
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Grid tile",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
            }
        }

        else -> {
            val presets = SocialPreset.entries
            var presetIdx by remember { mutableIntStateOf(0) }
            var useBlur by remember { mutableStateOf(true) }
            val bgColors = listOf(
                "White" to AndroidColor.WHITE,
                "Black" to AndroidColor.BLACK,
                "Indigo" to AndroidColor.rgb(79, 70, 229),
                "Soft Blue" to AndroidColor.rgb(219, 234, 254)
            )
            var colorIdx by remember { mutableIntStateOf(0) }

            SectionCard(title = "Social Media Canvas Presets") {
                PresetChipRow(
                    items = presets.map { it.label },
                    selectedIndex = presetIdx,
                    onSelect = {
                        presetIdx = it
                        useBlur = presets[it].useBlurByDefault
                    }
                )
                val chosen = presets[presetIdx]
                Text(
                    "Target canvas: ${chosen.w}×${chosen.h} px (No-Crop fit)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Blurred Photo Background", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = useBlur, onCheckedChange = { useBlur = it })
                }
                if (!useBlur) {
                    PresetChipRow(
                        items = bgColors.map { it.first },
                        selectedIndex = colorIdx,
                        onSelect = { colorIdx = it }
                    )
                }
                PrimaryActionButton(
                    text = "Generate ${chosen.label}",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.Share,
                    testTag = "generate_social_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        TransformEngine.generateSocialPreset(src.bitmap, chosen, useBlur, bgColors[colorIdx].second)
                    }
                }
            }
        }
    }
}
