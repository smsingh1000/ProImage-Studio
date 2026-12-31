package com.example.ui.screens.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.SourceImage
import com.example.ui.AiUiState
import com.example.ui.MainViewModel
import com.example.ui.components.*

@Composable
fun AiSmartToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isOnline: Boolean,
    aiState: AiUiState,
    onPickSingle: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    if (!isOnline) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text(
                    "Connect to internet for AI tools — all other tools work offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }

    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingle)

    if (toolId == ToolId.AI_OCR) {
        val languages = listOf("Hindi + English", "English Only", "Hindi (Devanagari)")
        var langIdx by remember { mutableIntStateOf(0) }

        SectionCard(title = "Gemini AI Image to Text (OCR)") {
            PresetChipRow(languages, langIdx, { langIdx = it })
            PrimaryActionButton(
                text = "Extract Text with AI",
                isLoading = aiState is AiUiState.Loading || aiState is AiUiState.StreamingOcr,
                enabled = isOnline && primaryImage != null,
                icon = Icons.Rounded.DocumentScanner,
                testTag = "run_ai_ocr_button"
            ) {
                vm.runAiOcr(languages[langIdx])
            }
        }

        when (aiState) {
            is AiUiState.StreamingOcr -> {
                SectionCard(title = "Extracting text...") {
                    Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
            is AiUiState.OcrSuccess -> {
                SectionCard(title = "Extracted Text") {
                    OutlinedTextField(
                        value = aiState.text,
                        onValueChange = {},
                        readOnly = true,
                        minLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("ocr_result_text")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(aiState.text))
                                vm.showMessage("Copied extracted text")
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("copy_ocr_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = { vm.saveTextAsFile(aiState.text, "ocr_extracted.txt") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("download_ocr_txt_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save TXT")
                        }
                        IconButton(
                            onClick = { vm.shareTextFile(aiState.text, "ocr_extracted.txt") },
                            modifier = Modifier.testTag("share_ocr_txt_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share TXT")
                        }
                    }
                }
            }
            is AiUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aiState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            else -> Unit
        }
    } else {
        val goals = listOf("Auto Clarity & Unblur", "Document Scan Cleanup", "Passport Portrait Lighting")
        var goalIdx by remember { mutableIntStateOf(0) }

        SectionCard(title = "AI Smart Photo Enhancer") {
            PresetChipRow(goals, goalIdx, { goalIdx = it })
            Text(
                "Gemini analyzes exposure, sharpness, color balance & background cleanliness, then proposes 1-tap tuning adjustments applied locally.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            PrimaryActionButton(
                text = "Analyze & Enhance with AI",
                isLoading = aiState is AiUiState.Loading,
                enabled = isOnline && primaryImage != null,
                icon = Icons.Rounded.AutoAwesome,
                testTag = "run_ai_enhancer_button"
            ) {
                vm.runAiEnhancer(goals[goalIdx])
            }
        }

        when (aiState) {
            is AiUiState.EnhancerSuccess -> {
                val plan = aiState.plan
                SectionCard(title = "AI Analysis • Score ${plan.qualityScore}/100") {
                    Text(plan.summary, style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Background Guidance", style = MaterialTheme.typography.titleSmall)
                            Text(plan.backgroundAdvice, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text(
                        text = "Suggested: Brightness ${String.format("%+.0f", plan.brightness)} • Contrast ${String.format("%.2f×", plan.contrast)} • Saturation ${String.format("%.2f×", plan.saturation)} • Sharpen ${String.format("%.2f", plan.sharpen)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = { vm.applyAiEnhancementPlan(plan) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("apply_ai_tuning_button")
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Apply AI Enhancements Now")
                    }
                }
            }
            is AiUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = aiState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
            else -> Unit
        }
    }
}
