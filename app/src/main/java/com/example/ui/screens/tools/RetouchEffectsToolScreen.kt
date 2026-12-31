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
import kotlin.math.roundToInt

@Composable
fun RetouchEffectsToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    when (toolId) {
        ToolId.ASPECT_RATIO_TOOL -> AspectRatioSection(vm, primaryImage, isProcessing)
        ToolId.MOTION_DEEP_FRY -> MotionDeepFrySection(vm, primaryImage, isProcessing)
        ToolId.RETOUCH_HEAL -> RetouchHealSection(vm, primaryImage, isProcessing, onCanvasTouchChange)
        else -> Unit
    }
}

@Composable
private fun AspectRatioSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean
) {
    val ratios = listOf(
        "1:1" to (1f to 1f),
        "4:5" to (4f to 5f),
        "3:4" to (3f to 4f),
        "4:3" to (4f to 3f),
        "16:9" to (16f to 9f),
        "9:16" to (9f to 16f),
        "3:2" to (3f to 2f),
        "2:3" to (2f to 3f)
    )
    var ratioIdx by remember { mutableIntStateOf(0) }
    val modes = AspectResizeMode.entries
    var modeIdx by remember { mutableIntStateOf(0) }
    var useBlurPad by remember { mutableStateOf(true) }
    val padColors = listOf("White" to AndroidColor.WHITE, "Black" to AndroidColor.BLACK, "Gray" to AndroidColor.rgb(226, 232, 240))
    var padIdx by remember { mutableIntStateOf(0) }

    SectionCard("Change Aspect Ratio") {
        PresetChipRow(ratios.map { it.first }, ratioIdx, onSelect = { ratioIdx = it })
        PresetChipRow(modes.map { it.label }, modeIdx, onSelect = { modeIdx = it })
        if (modes[modeIdx] == AspectResizeMode.FIT_PAD) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Use Blurred Background Pad", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = useBlurPad, onCheckedChange = { useBlurPad = it })
            }
            if (!useBlurPad) {
                PresetChipRow(padColors.map { it.first }, padIdx, onSelect = { padIdx = it })
            }
        }
        PrimaryActionButton(
            text = "Convert to ${ratios[ratioIdx].first} (${modes[modeIdx].label})",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.CropFree,
            testTag = "apply_aspect_ratio_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            val (rw, rh) = ratios[ratioIdx].second
            vm.runTask {
                RetouchEffectsEngine.changeAspectRatio(bmp, rw, rh, modes[modeIdx], padColors[padIdx].second, useBlurPad)
            }
        }
    }
}

@Composable
private fun MotionDeepFrySection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean
) {
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Motion Blur, 1 = Deep Fry
    var angle by remember { mutableFloatStateOf(0f) }
    var distance by remember { mutableFloatStateOf(16f) }
    var fryIntensity by remember { mutableFloatStateOf(0.8f) }

    PresetChipRow(listOf("Motion Blur", "Deep Fry Photo"), modeIdx, onSelect = { modeIdx = it })

    SectionCard(if (modeIdx == 0) "Directional Motion Blur" else "Deep Fry Meme Effect") {
        if (modeIdx == 0) {
            SliderControlRow("Blur Angle", "${angle.roundToInt()}°", angle, 0f..180f, { angle = it })
            SliderControlRow("Speed Distance", "${distance.roundToInt()} px", distance, 4f..42f, { distance = it })
            PrimaryActionButton(
                text = "Apply Motion Blur",
                isLoading = isProcessing,
                enabled = primaryImage != null,
                icon = Icons.Rounded.MotionPhotosOn,
                testTag = "apply_motion_blur_button"
            ) {
                val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
                vm.runTask { RetouchEffectsEngine.applyMotionBlur(bmp, angle, distance.roundToInt()) }
            }
        } else {
            SliderControlRow("Crisp / Fry Level", "${(fryIntensity * 100).roundToInt()}%", fryIntensity, 0.3f..1.0f, { fryIntensity = it })
            Text(
                text = "Cranks saturation, contrast, grain noise, and runs a double heavy JPEG artifact pass.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PrimaryActionButton(
                text = "Deep Fry Photo",
                isLoading = isProcessing,
                enabled = primaryImage != null,
                icon = Icons.Rounded.Whatshot,
                testTag = "apply_deep_fry_button"
            ) {
                val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
                vm.runTask { RetouchEffectsEngine.applyDeepFry(bmp, fryIntensity) }
            }
        }
    }
}

@Composable
private fun RetouchHealSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    var skinSmooth by remember { mutableFloatStateOf(0.45f) }
    var brushSize by remember { mutableFloatStateOf(0.05f) }
    val spots = remember(primaryImage) { mutableStateListOf<HealSpot>() }

    SectionCard("Skin Retouch & Spot Healing Brush") {
        SliderControlRow("Skin Smoothing", "${(skinSmooth * 100).roundToInt()}%", skinSmooth, 0f..1f, { skinSmooth = it })
        SliderControlRow("Spot Brush Size", "${(brushSize * 100).roundToInt()}%", brushSize, 0.02f..0.12f, { brushSize = it })
        Text(
            text = "Tap blemishes or pimples on the photo below to mark them for offline ring-weighted spot healing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (primaryImage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio((primaryImage.width.toFloat() / primaryImage.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .pointerInput(brushSize, primaryImage) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onCanvasTouchChange(true)
                            down.consume()
                            try {
                                val nx = (down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val ny = (down.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                spots.add(HealSpot(nx, ny, brushSize))
                            } finally {
                                onCanvasTouchChange(false)
                            }
                        }
                    }
                    .testTag("retouch_heal_canvas")
            ) {
                Image(bitmap = primaryImage.bitmap.asImageBitmap(), contentDescription = "Retouch canvas", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val base = min(size.width, size.height)
                    spots.forEach { sp ->
                        drawCircle(Color(0x5510B981), radius = sp.radiusFrac * base, center = Offset(sp.xFrac * size.width, sp.yFrac * size.height))
                        drawCircle(Color.White, radius = sp.radiusFrac * base, center = Offset(sp.xFrac * size.width, sp.yFrac * size.height), style = Stroke(2.5f))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${spots.size} spot${if (spots.size != 1) "s" else ""} marked", style = MaterialTheme.typography.labelMedium)
                Row {
                    TextButton(enabled = spots.isNotEmpty(), onClick = { spots.removeAt(spots.lastIndex) }) { Text("Undo") }
                    TextButton(enabled = spots.isNotEmpty(), onClick = { spots.clear() }) { Text("Clear") }
                }
            }
        }

        PrimaryActionButton(
            text = "Apply Retouch & Spot Healing",
            isLoading = isProcessing,
            enabled = primaryImage != null,
            icon = Icons.Rounded.FaceRetouchingNatural,
            testTag = "apply_retouch_button"
        ) {
            val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
            vm.runTask { RetouchEffectsEngine.retouchAndHeal(bmp, skinSmooth, spots.toList()) }
        }
    }
}
