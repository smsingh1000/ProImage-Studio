package com.example.ui.screens.tools

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.*
import com.example.ui.AiUiState
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun AiImageStudioScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isOnline: Boolean,
    isProcessing: Boolean,
    aiState: AiUiState,
    onPickSingleImage: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    if (!isOnline) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("ai_offline_banner"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    text = if (toolId == ToolId.AI_FACE_GENERATOR) {
                        "Connect to internet for AI Face Generator — all offline tools keep working."
                    } else {
                        "Offline mode: Gemini AI is paused. Use the instant Offline Fallback button below!"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }

    when (toolId) {
        ToolId.AI_OBJECT_REMOVER -> ObjectRemoverSection(vm, primaryImage, isOnline, isProcessing, aiState, onPickSingleImage, onCanvasTouchChange)
        ToolId.AI_UPSCALER -> UpscalerSection(vm, primaryImage, isOnline, isProcessing, aiState, onPickSingleImage)
        ToolId.AI_FACE_GENERATOR -> FaceGeneratorSection(vm, isOnline, aiState)
        else -> Unit
    }

    if (aiState is AiUiState.Error) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("ai_error_banner"),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.errorContainer
        ) {
            Text(
                text = aiState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun ObjectRemoverSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isOnline: Boolean,
    isProcessing: Boolean,
    aiState: AiUiState,
    onPickSingleImage: () -> Unit,
    onCanvasTouchChange: (Boolean) -> Unit
) {
    var brushRadius by remember { mutableFloatStateOf(0.06f) }
    var instruction by remember { mutableStateOf("Remove unwanted text, logo, or object") }
    val marks = remember(primaryImage) { mutableStateListOf<HealSpot>() }
    var markVersion by remember { mutableIntStateOf(0) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Paint Over Object / Text / Logo") {
        SliderControlRow("Mask Brush Size", "${(brushRadius * 100).roundToInt()}%", brushRadius, 0.02f..0.14f, { brushRadius = it })
        if (primaryImage != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio((primaryImage.width.toFloat() / primaryImage.height.coerceAtLeast(1)).coerceIn(0.6f, 1.8f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .pointerInput(brushRadius, primaryImage) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onCanvasTouchChange(true)
                            down.consume()
                            try {
                                marks.add(HealSpot((down.position.x / size.width).coerceIn(0f, 1f), (down.position.y / size.height).coerceIn(0f, 1f), brushRadius))
                                markVersion++
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull() ?: break
                                    if (!ch.pressed) break
                                    marks.add(HealSpot((ch.position.x / size.width).coerceIn(0f, 1f), (ch.position.y / size.height).coerceIn(0f, 1f), brushRadius))
                                    markVersion++
                                    ch.consume()
                                }
                            } finally {
                                onCanvasTouchChange(false)
                            }
                        }
                    }
                    .testTag("ai_mask_brush_canvas")
            ) {
                Image(bitmap = primaryImage.bitmap.asImageBitmap(), contentDescription = "Mask canvas", contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_EXPRESSION") markVersion
                    val base = min(size.width, size.height)
                    marks.forEach { m ->
                        drawCircle(Color(0x77EF4444), radius = m.radiusFrac * base, center = Offset(m.xFrac * size.width, m.yFrac * size.height))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${marks.size} mask points", style = MaterialTheme.typography.labelMedium)
                TextButton(enabled = marks.isNotEmpty(), onClick = { marks.clear(); markVersion++ }) { Text("Clear Mask") }
            }
        }
        OutlinedTextField(value = instruction, onValueChange = { instruction = it }, label = { Text("What to remove (AI prompt)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        PrimaryActionButton(
            text = "Remove with Gemini AI (Online)",
            isLoading = aiState is AiUiState.Loading,
            enabled = isOnline && primaryImage != null,
            icon = Icons.Rounded.AutoAwesome,
            testTag = "ai_remove_gemini_button"
        ) {
            val src = primaryImage ?: return@PrimaryActionButton
            val overlay = if (marks.isNotEmpty()) buildMaskOverlayBitmap(src.bitmap, marks.toList()) else null
            vm.runAiObjectRemove(overlay, instruction)
        }

        OutlinedButton(
            onClick = {
                val src = primaryImage ?: return@OutlinedButton
                vm.runTask { RetouchEffectsEngine.offlineSmartInpaint(src.bitmap, marks.toList()) }
            },
            enabled = !isProcessing && primaryImage != null && marks.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("offline_inpaint_fallback_button")
        ) {
            Icon(Icons.Rounded.OfflineBolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Offline Smart Patch Fallback")
        }
    }
}

@Composable
private fun UpscalerSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isOnline: Boolean,
    isProcessing: Boolean,
    aiState: AiUiState,
    onPickSingleImage: () -> Unit
) {
    var scaleFactor by remember { mutableIntStateOf(2) }
    var sharpen by remember { mutableFloatStateOf(0.75f) }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)

    SectionCard("Super Resolution & Face Unblur") {
        PresetChipRow(listOf("2× Upscale", "4× Upscale"), if (scaleFactor == 2) 0 else 1, onSelect = { scaleFactor = if (it == 0) 2 else 4 })
        SliderControlRow("Offline Sharpen Strength", String.format("%.2f", sharpen), sharpen, 0.25f..1.4f, { sharpen = it })

        PrimaryActionButton(
            text = "Upscale & Unblur with Gemini AI",
            isLoading = aiState is AiUiState.Loading,
            enabled = isOnline && primaryImage != null,
            icon = Icons.Rounded.AutoAwesome,
            testTag = "ai_upscale_gemini_button"
        ) {
            vm.runAiUpscale(scaleFactor)
        }

        OutlinedButton(
            onClick = {
                val bmp = primaryImage?.bitmap ?: return@OutlinedButton
                vm.runTask { RetouchEffectsEngine.offlineUpscaleAndUnblur(bmp, scaleFactor, sharpen) }
            },
            enabled = !isProcessing && primaryImage != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("offline_upscale_fallback_button")
        ) {
            Icon(Icons.Rounded.OfflineBolt, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Offline ${scaleFactor}× Bicubic + Sharpen Fallback")
        }
    }
}

@Composable
private fun FaceGeneratorSection(
    vm: MainViewModel,
    isOnline: Boolean,
    aiState: AiUiState
) {
    val styles = listOf("Studio Headshot", "Passport Neutral", "Casual Outdoor", "Corporate Blazer")
    var styleIdx by remember { mutableIntStateOf(0) }
    var subjectPrompt by remember { mutableStateOf("South Asian young adult smiling warmly, soft natural daylight, crisp focus") }

    SectionCard("Gemini Portrait Generator (Online AI)") {
        PresetChipRow(styles, styleIdx, onSelect = { styleIdx = it })
        OutlinedTextField(
            value = subjectPrompt,
            onValueChange = { subjectPrompt = it },
            label = { Text("Portrait Description") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp).testTag("ai_face_prompt_input")
        )
        Text(
            text = "Generates a realistic synthetic portrait via Gemini Nano Banana 2.1 (may take 30–60s; requires Firebase Blaze plan).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PrimaryActionButton(
            text = "Generate Synthetic Portrait",
            isLoading = aiState is AiUiState.Loading,
            enabled = isOnline && subjectPrompt.isNotBlank(),
            icon = Icons.Rounded.Face,
            testTag = "ai_generate_face_button"
        ) {
            val fullPrompt = "Photorealistic ${styles[styleIdx]} portrait photograph of: ${subjectPrompt.trim()}. High-resolution DSLR photography, natural skin texture, balanced lighting, no text or watermarks."
            vm.runAiFaceGenerator(fullPrompt)
        }
    }
}

private fun buildMaskOverlayBitmap(src: Bitmap, marks: List<HealSpot>): Bitmap {
    val copy = src.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = AndroidCanvas(copy)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.argb(145, 255, 0, 0) }
    val base = min(copy.width, copy.height).toFloat()
    marks.forEach { m ->
        canvas.drawCircle(m.xFrac * copy.width, m.yFrac * copy.height, m.radiusFrac * base, paint)
    }
    return copy
}
