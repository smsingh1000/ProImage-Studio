package com.example.ui.screens.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ToolId
import com.example.engine.DevFormatEngine
import com.example.engine.GifEngine
import com.example.engine.ImageIo
import com.example.engine.SourceImage
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val SAMPLE_SVG_MARKUP = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 240 240">
  <rect width="240" height="240" rx="36" fill="#2563EB"/>
  <circle cx="120" cy="108" r="56" fill="#F8FAFC"/>
  <path d="M88 108l22 22 44-44" stroke="#2563EB" stroke-width="14" stroke-linecap="round" stroke-linejoin="round" fill="none"/>
  <text x="120" y="198" text-anchor="middle" font-family="sans-serif" font-size="22" font-weight="bold" fill="#FFFFFF">PRO</text>
</svg>"""

@Composable
fun DevFormatsToolScreen(
    vm: MainViewModel,
    toolId: ToolId,
    primaryImage: SourceImage?,
    bulkImages: List<SourceImage>,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit,
    onPickMultipleImages: () -> Unit
) {
    when (toolId) {
        ToolId.HEIC_CONVERTER -> HeicConverterSection(vm, isProcessing)
        ToolId.SVG_CONVERTER -> SvgConverterSection(vm, isProcessing)
        ToolId.BASE64_STUDIO -> Base64StudioSection(vm, primaryImage, isProcessing, onPickSingleImage)
        ToolId.GIF_STUDIO -> GifStudioSection(vm, bulkImages, tilePreviews, isProcessing, onPickMultipleImages)
        else -> Unit
    }
}

@Composable
private fun HeicConverterSection(vm: MainViewModel, isProcessing: Boolean) {
    val context = LocalContext.current
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var pickedName by remember { mutableStateOf<String?>(null) }
    var formatIdx by remember { mutableIntStateOf(0) }
    var quality by remember { mutableFloatStateOf(92f) }
    val formats = listOf("JPG", "PNG")

    val heicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            pickedName = ImageIo.queryFileName(context, uri) ?: "photo.heic"
            vm.clearOutput()
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("heic_picker_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = { heicLauncher.launch(arrayOf("image/heic", "image/heif", "image/*")) }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                Icons.Rounded.PhotoCamera,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = pickedName ?: "Select HEIC / HEIF photo",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Uses Android native ImageDecoder — 100% offline",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = { heicLauncher.launch(arrayOf("image/heic", "image/heif", "image/*")) },
                modifier = Modifier.testTag("heic_pick_button")
            ) {
                Text(if (pickedUri == null) "Pick" else "Change")
            }
        }
    }

    SectionCard("Output Format") {
        PresetChipRow(formats, formatIdx, onSelect = { formatIdx = it })
        if (formatIdx == 0) {
            SliderControlRow(
                label = "JPEG Quality",
                valueLabel = "${quality.roundToInt()}%",
                value = quality,
                valueRange = 50f..100f,
                onValueChange = { quality = it }
            )
        }
        PrimaryActionButton(
            text = "Convert to ${formats[formatIdx]}",
            isLoading = isProcessing,
            enabled = pickedUri != null,
            icon = Icons.Rounded.Transform,
            testTag = "heic_convert_button"
        ) {
            val uri = pickedUri ?: return@PrimaryActionButton
            vm.runTask {
                DevFormatEngine.convertHeic(context, uri, formats[formatIdx], quality.roundToInt())
            }
        }
    }
}

@Composable
private fun SvgConverterSection(vm: MainViewModel, isProcessing: Boolean) {
    val context = LocalContext.current
    var svgMarkup by remember { mutableStateOf(SAMPLE_SVG_MARKUP) }
    var fileLabel by remember { mutableStateOf<String?>(null) }
    val widthPresets = listOf(512, 1024, 1536, 2048)
    var widthIdx by remember { mutableIntStateOf(1) }
    val formats = listOf("PNG", "JPG")
    var formatIdx by remember { mutableIntStateOf(0) }
    var transparentBg by remember { mutableStateOf(true) }

    val svgLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) {
                    svgMarkup = text
                    fileLabel = ImageIo.queryFileName(context, uri) ?: "vector.svg"
                    vm.clearOutput()
                }
            }.onFailure {
                vm.showMessage("Could not read SVG file.")
            }
        }
    }

    SectionCard("SVG Input") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = { svgLauncher.launch(arrayOf("image/svg+xml", "text/xml", "*/*")) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("svg_pick_button")
            ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(fileLabel ?: "Pick .SVG", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            OutlinedButton(
                onClick = {
                    svgMarkup = SAMPLE_SVG_MARKUP
                    fileLabel = null
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("svg_sample_button")
            ) {
                Text("Sample")
            }
        }

        OutlinedTextField(
            value = svgMarkup,
            onValueChange = { svgMarkup = it },
            label = { Text("SVG Markup (<svg>...</svg>)") },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp, max = 180.dp)
                .testTag("svg_markup_input"),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
        )
    }

    SectionCard("Render Settings") {
        Text("Output Width (px)", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(
            items = widthPresets.map { "${it}px" },
            selectedIndex = widthIdx,
            onSelect = { widthIdx = it }
        )
        Text("Format", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(formats, formatIdx, onSelect = { formatIdx = it })
        if (formatIdx == 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Transparent Background", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = transparentBg, onCheckedChange = { transparentBg = it })
            }
        }
        PrimaryActionButton(
            text = "Render SVG to ${formats[formatIdx]}",
            isLoading = isProcessing,
            enabled = svgMarkup.contains("<svg", ignoreCase = true),
            icon = Icons.Rounded.Polyline,
            testTag = "svg_render_button"
        ) {
            vm.runTask {
                DevFormatEngine.renderSvg(
                    svgMarkup = svgMarkup,
                    outputWidth = widthPresets[widthIdx],
                    outputFormat = formats[formatIdx],
                    transparentBg = transparentBg
                )
            }
        }
    }
}

@Composable
private fun Base64StudioSection(
    vm: MainViewModel,
    primaryImage: SourceImage?,
    isProcessing: Boolean,
    onPickSingleImage: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = encode, 1 = decode
    var formatIdx by remember { mutableIntStateOf(0) }
    var quality by remember { mutableFloatStateOf(85f) }
    var rawBase64 by remember { mutableStateOf("") }
    var dataUri by remember { mutableStateOf("") }
    var inputBase64 by remember { mutableStateOf("") }
    val formats = listOf("JPG", "PNG")

    PresetChipRow(
        items = listOf("Image → Base64", "Base64 → Image"),
        selectedIndex = modeIdx,
        onSelect = {
            modeIdx = it
            vm.clearOutput()
        }
    )

    if (modeIdx == 0) {
        ImagePickerBanner(source = primaryImage, onPickSingle = onPickSingleImage)
        SectionCard("Encode Options") {
            PresetChipRow(formats, formatIdx, onSelect = { formatIdx = it })
            if (formatIdx == 0) {
                SliderControlRow(
                    label = "JPEG Quality",
                    valueLabel = "${quality.roundToInt()}%",
                    value = quality,
                    valueRange = 20f..100f,
                    onValueChange = { quality = it }
                )
            }
            PrimaryActionButton(
                text = "Encode to Base64",
                isLoading = isProcessing,
                enabled = primaryImage != null,
                icon = Icons.Rounded.Code,
                testTag = "base64_encode_button"
            ) {
                val bmp = primaryImage?.bitmap ?: return@PrimaryActionButton
                scope.launch {
                    val (raw, uri) = DevFormatEngine.imageToBase64(bmp, formats[formatIdx], quality.roundToInt())
                    rawBase64 = raw
                    dataUri = uri
                    vm.showMessage("Encoded ${raw.length} characters.")
                }
            }
        }

        if (rawBase64.isNotEmpty()) {
            SectionCard("Base64 Output (${rawBase64.length} chars)") {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 150.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = dataUri.take(1200) + if (dataUri.length > 1200) "\n…(truncated preview)" else "",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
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
                            clipboard.setText(AnnotatedString(dataUri))
                            vm.showMessage("Copied Data URI.")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_data_uri_button")
                    ) {
                        Text("Copy URI")
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(rawBase64))
                            vm.showMessage("Copied Raw Base64.")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("copy_raw_base64_button")
                    ) {
                        Text("Copy Raw")
                    }
                }
                OutlinedButton(
                    onClick = { vm.saveTextAsFile(dataUri, "image_base64.txt") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("save_base64_txt_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save as .TXT")
                }
            }
        }
    } else {
        SectionCard("Paste Base64 String") {
            OutlinedTextField(
                value = inputBase64,
                onValueChange = { inputBase64 = it },
                label = { Text("Raw Base64 or data:image/...;base64,...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 200.dp)
                    .testTag("base64_decode_input"),
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) inputBase64 = pasted
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("paste_base64_button")
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste")
                }
                OutlinedButton(
                    onClick = { inputBase64 = "" },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Clear")
                }
            }
            PrimaryActionButton(
                text = "Decode to Image",
                isLoading = isProcessing,
                enabled = inputBase64.isNotBlank(),
                icon = Icons.Rounded.Image,
                testTag = "base64_decode_button"
            ) {
                vm.runTask { DevFormatEngine.base64ToImage(inputBase64) }
            }
        }
    }
}

@Composable
private fun GifStudioSection(
    vm: MainViewModel,
    bulkImages: List<SourceImage>,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickMultipleImages: () -> Unit
) {
    val context = LocalContext.current
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = maker, 1 = splitter
    var delayMs by remember { mutableFloatStateOf(350f) }
    var loopForever by remember { mutableStateOf(true) }
    val sizePresets = listOf(320, 480, 640)
    var sizeIdx by remember { mutableIntStateOf(1) }

    var pickedGifUri by remember { mutableStateOf<Uri?>(null) }
    var pickedGifName by remember { mutableStateOf<String?>(null) }
    val gifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedGifUri = uri
            pickedGifName = ImageIo.queryFileName(context, uri) ?: "animation.gif"
            vm.clearOutput()
        }
    }

    PresetChipRow(
        items = listOf("GIF Maker", "GIF Splitter"),
        selectedIndex = modeIdx,
        onSelect = {
            modeIdx = it
            vm.clearOutput()
        }
    )

    if (modeIdx == 0) {
        ImagePickerBanner(
            source = bulkImages.firstOrNull(),
            bulkCount = bulkImages.size,
            allowMultiple = true,
            onPickSingle = onPickMultipleImages,
            onPickMultiple = onPickMultipleImages
        )
        SectionCard("Animation Settings") {
            SliderControlRow(
                label = "Frame Delay",
                valueLabel = "${delayMs.roundToInt()} ms",
                value = delayMs,
                valueRange = 100f..1500f,
                onValueChange = { delayMs = it }
            )
            Text("Max Dimension", style = MaterialTheme.typography.titleSmall)
            PresetChipRow(
                items = sizePresets.map { "${it}px" },
                selectedIndex = sizeIdx,
                onSelect = { sizeIdx = it }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Loop Forever (Netscape 2.0)", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = loopForever, onCheckedChange = { loopForever = it })
            }
            PrimaryActionButton(
                text = "Create Animated GIF (${bulkImages.size} frames)",
                isLoading = isProcessing,
                enabled = bulkImages.isNotEmpty(),
                icon = Icons.Rounded.GifBox,
                testTag = "gif_create_button"
            ) {
                vm.runTask {
                    GifEngine.createAnimatedGif(
                        frames = bulkImages.map { it.bitmap },
                        delayMs = delayMs.roundToInt(),
                        loopForever = loopForever,
                        maxDimension = sizePresets[sizeIdx]
                    )
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gif_picker_card"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            onClick = { gifLauncher.launch(arrayOf("image/gif", "image/*")) }
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    Icons.Rounded.BurstMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pickedGifName ?: "Select an animated GIF",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Extract frames as PNGs inside a ZIP archive",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalButton(
                    onClick = { gifLauncher.launch(arrayOf("image/gif", "image/*")) },
                    modifier = Modifier.testTag("gif_pick_button")
                ) {
                    Text(if (pickedGifUri == null) "Pick" else "Change")
                }
            }
        }

        PrimaryActionButton(
            text = "Extract GIF Frames (ZIP)",
            isLoading = isProcessing,
            enabled = pickedGifUri != null,
            icon = Icons.Rounded.BurstMode,
            testTag = "gif_split_button"
        ) {
            val uri = pickedGifUri ?: return@PrimaryActionButton
            vm.runTileTask { GifEngine.splitGifFramesZip(context, uri) }
        }

        if (tilePreviews.isNotEmpty()) {
            SectionCard("Extracted Frames (${tilePreviews.size} previews)") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tilePreviews) { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "GIF frame preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(78.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        )
                    }
                }
            }
        }
    }
}
