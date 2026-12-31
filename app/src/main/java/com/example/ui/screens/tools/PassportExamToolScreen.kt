package com.example.ui.screens.tools

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AssignmentInd
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.PassportEngine
import com.example.engine.SourceImage
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlin.math.roundToInt

@Composable
fun PassportExamToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingle: () -> Unit
) {
    ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingle)

    when (toolId) {
        ToolId.PASSPORT_SHEET -> {
            val sizes = PassportEngine.passportSizes
            var sizeIdx by remember { mutableIntStateOf(0) }
            var generateA4 by remember { mutableStateOf(true) }
            var copies by remember { mutableFloatStateOf(8f) }
            var addCutLines by remember { mutableStateOf(true) }

            SectionCard(title = "Passport Size & A4 Print Sheet") {
                PresetChipRow(
                    items = sizes.map { it.label },
                    selectedIndex = sizeIdx,
                    onSelect = { sizeIdx = it }
                )
                Text(
                    text = sizes[sizeIdx].subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Generate Printable A4 Sheet", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = generateA4, onCheckedChange = { generateA4 = it })
                }

                if (generateA4) {
                    SliderControlRow(
                        label = "Copies on A4 Sheet",
                        valueLabel = "${copies.roundToInt()} photos",
                        value = copies,
                        valueRange = 2f..24f,
                        steps = 21,
                        onValueChange = { copies = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dashed Cut Lines", style = MaterialTheme.typography.titleSmall)
                        Switch(checked = addCutLines, onCheckedChange = { addCutLines = it })
                    }
                }

                PrimaryActionButton(
                    text = if (generateA4) "Generate A4 Print Sheet" else "Export Passport Photo",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.Badge,
                    testTag = "generate_passport_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    val preset = sizes[sizeIdx]
                    vm.runTask {
                        if (generateA4) {
                            PassportEngine.generateA4Sheet(src.bitmap, preset, copies.roundToInt(), addCutLines)
                        } else {
                            PassportEngine.renderGovtPreset(src.bitmap, preset)
                        }
                    }
                }
            }
        }

        ToolId.EXAM_PRESETS -> {
            val presets = PassportEngine.examPresets
            var selectedIdx by remember { mutableIntStateOf(0) }

            SectionCard(title = "Govt Exam & PAN Card Presets") {
                PresetChipRow(
                    items = presets.map { it.label },
                    selectedIndex = selectedIdx,
                    onSelect = { selectedIdx = it }
                )
                val chosen = presets[selectedIdx]
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(chosen.label, style = MaterialTheme.typography.titleSmall)
                        Text(
                            chosen.subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Output auto-crops to exact mm/cm ratio, embeds ${chosen.dpi} DPI metadata, and compresses strictly under ${chosen.targetKbMax ?: 200} KB.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                PrimaryActionButton(
                    text = "Generate ${chosen.label}",
                    isLoading = isProcessing,
                    enabled = primaryImage != null,
                    icon = Icons.Rounded.AssignmentInd,
                    testTag = "generate_exam_preset_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask { PassportEngine.renderGovtPreset(src.bitmap, chosen) }
                }
            }
        }

        else -> {
            var nameText by remember { mutableStateOf("") }
            var dateText by remember { mutableStateOf("DOP: 30/12/2026") }
            var fontScale by remember { mutableFloatStateOf(1.0f) }
            var isBold by remember { mutableStateOf(true) }

            SectionCard(title = "Add Name & Date / DOB Strip") {
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("Full Name (e.g. RAHUL KUMAR)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("strip_name_input")
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date / DOB / DOP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("strip_date_input")
                )
                SliderControlRow(
                    label = "Font Size",
                    valueLabel = "${(fontScale * 100).roundToInt()}%",
                    value = fontScale,
                    valueRange = 0.7f..1.4f,
                    onValueChange = { fontScale = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Bold Text", style = MaterialTheme.typography.titleSmall)
                    Switch(checked = isBold, onCheckedChange = { isBold = it })
                }

                PrimaryActionButton(
                    text = "Add White Strip & Generate",
                    isLoading = isProcessing,
                    enabled = primaryImage != null && (nameText.isNotBlank() || dateText.isNotBlank()),
                    icon = Icons.Rounded.Subtitles,
                    testTag = "add_name_date_button"
                ) {
                    val src = primaryImage ?: return@PrimaryActionButton
                    vm.runTask {
                        PassportEngine.addNameAndDateStrip(src.bitmap, nameText, dateText, fontScale, isBold)
                    }
                }
            }
        }
    }
}
