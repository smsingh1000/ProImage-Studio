package com.example.ui.screens.tools

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.example.engine.*
import com.example.ui.MainViewModel
import com.example.ui.components.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun VideoGifStudioScreen(
    vm: MainViewModel,
    toolId: ToolId,
    bulkImages: List<SourceImage>,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean,
    onPickMultipleImages: () -> Unit
) {
    when (toolId) {
        ToolId.PHOTOS_TO_VIDEO -> PhotosToVideoSection(vm, bulkImages, isProcessing, onPickMultipleImages)
        ToolId.VIDEO_TO_JPG -> VideoToJpgSection(vm, tilePreviews, isProcessing)
        ToolId.VIDEO_TO_GIF -> VideoToGifSection(vm, isProcessing)
        ToolId.GIF_COMPRESS_TEXT -> GifCompressTextSection(vm, isProcessing)
        else -> Unit
    }
}

@Composable
private fun PhotosToVideoSection(
    vm: MainViewModel,
    bulkImages: List<SourceImage>,
    isProcessing: Boolean,
    onPickMultipleImages: () -> Unit
) {
    val context = LocalContext.current
    val aspects = VideoAspect.entries
    var aspectIdx by remember { mutableIntStateOf(0) }
    var slideSec by remember { mutableFloatStateOf(2.0f) }
    var fadeTransition by remember { mutableStateOf(true) }

    ImagePickerBanner(
        source = bulkImages.firstOrNull(),
        bulkCount = bulkImages.size,
        allowMultiple = true,
        onPickSingle = onPickMultipleImages,
        onPickMultiple = onPickMultipleImages
    )

    SectionCard("MP4 Slideshow Settings") {
        Text("Aspect Ratio", style = MaterialTheme.typography.titleSmall)
        PresetChipRow(aspects.map { it.label }, aspectIdx, onSelect = { aspectIdx = it })
        SliderControlRow(
            label = "Duration per Slide",
            valueLabel = String.format("%.1f sec", slideSec),
            value = slideSec,
            valueRange = 1.0f..5.0f,
            onValueChange = { slideSec = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Cross-Fade Transitions", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = fadeTransition, onCheckedChange = { fadeTransition = it })
        }
        Text(
            text = "Encodes genuine H.264/AVC MP4 video offline using Android MediaCodec + MediaMuxer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        PrimaryActionButton(
            text = "Export MP4 Slideshow (${bulkImages.size} photos)",
            isLoading = isProcessing,
            enabled = bulkImages.isNotEmpty(),
            icon = Icons.Rounded.Slideshow,
            testTag = "export_mp4_button"
        ) {
            vm.runTask {
                VideoGifEngine.photosToMp4(
                    context = context,
                    images = bulkImages.map { it.bitmap },
                    aspect = aspects[aspectIdx],
                    slideDurationSec = slideSec,
                    fadeTransition = fadeTransition
                )
            }
        }
    }
}

@Composable
private fun VideoToJpgSection(
    vm: MainViewModel,
    tilePreviews: List<Bitmap>,
    isProcessing: Boolean
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf<String?>(null) }
    var meta by remember { mutableStateOf<VideoMeta?>(null) }
    var scrubMs by remember { mutableFloatStateOf(0f) }
    var previewFrame by remember { mutableStateOf<Bitmap?>(null) }
    val intervalOptions = listOf(500L, 1000L, 2000L, 5000L)
    var intervalIdx by remember { mutableIntStateOf(1) }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            videoUri = uri
            videoName = ImageIo.queryFileName(context, uri) ?: "video.mp4"
            scrubMs = 0f
            vm.clearOutput()
            scope.launch {
                val m = VideoGifEngine.getVideoMeta(context, uri)
                meta = m
                previewFrame = VideoGifEngine.extractFrameAt(context, uri, 0L, 720)
            }
        }
    }

    VideoPickerCard(videoName, meta) { videoPicker.launch(arrayOf("video/*")) }

    val activeUri = videoUri
    val activeMeta = meta
    if (activeUri != null && activeMeta != null && activeMeta.durationMs > 0) {
        SectionCard("Scrub Timeline & Extract Single Frame") {
            previewFrame?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Video frame preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                )
            }
            SliderControlRow(
                label = "Position",
                valueLabel = String.format("%.1f / %.1f s", scrubMs / 1000f, activeMeta.durationMs / 1000f),
                value = scrubMs,
                valueRange = 0f..activeMeta.durationMs.toFloat().coerceAtLeast(1000f),
                onValueChange = { scrubMs = it }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            previewFrame = VideoGifEngine.extractFrameAt(context, activeUri, scrubMs.toLong(), 720)
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("video_preview_frame_button")
                ) {
                    Text("Preview Frame")
                }
                Button(
                    onClick = {
                        vm.runTask {
                            val frame = VideoGifEngine.extractFrameAt(context, activeUri, scrubMs.toLong(), 1920)
                                ?: throw IllegalStateException("Could not decode frame at this position.")
                            ProcessedOutput(
                                bytes = CompressionEngine.encode(frame, Bitmap.CompressFormat.JPEG, 94),
                                fileName = "video_frame_${(scrubMs / 1000f).roundToInt()}s.jpg",
                                mimeType = "image/jpeg",
                                formatLabel = "JPG",
                                width = frame.width,
                                height = frame.height,
                                previewBitmap = frame
                            )
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("video_save_single_frame_button")
                ) {
                    Text("Save Frame JPG")
                }
            }
        }

        SectionCard("Auto-Extract Multiple Frames (ZIP)") {
            PresetChipRow(
                items = listOf("Every 0.5s", "Every 1s", "Every 2s", "Every 5s"),
                selectedIndex = intervalIdx,
                onSelect = { intervalIdx = it }
            )
            PrimaryActionButton(
                text = "Extract Frames to ZIP",
                isLoading = isProcessing,
                icon = Icons.Rounded.BurstMode,
                testTag = "video_extract_zip_button"
            ) {
                vm.runTileTask { VideoGifEngine.extractVideoFramesZip(context, activeUri, intervalOptions[intervalIdx]) }
            }
            if (tilePreviews.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tilePreviews) { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Extracted video frame",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoToGifSection(vm: MainViewModel, isProcessing: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var videoUri by remember { mutableStateOf<Uri?>(null) }
    var videoName by remember { mutableStateOf<String?>(null) }
    var meta by remember { mutableStateOf<VideoMeta?>(null) }
    var startSec by remember { mutableFloatStateOf(0f) }
    var endSec by remember { mutableFloatStateOf(3f) }
    var fps by remember { mutableFloatStateOf(4f) }
    val widths = listOf(280, 360, 480)
    var wIdx by remember { mutableIntStateOf(1) }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            videoUri = uri
            videoName = ImageIo.queryFileName(context, uri) ?: "video.mp4"
            scope.launch {
                val m = VideoGifEngine.getVideoMeta(context, uri)
                meta = m
                startSec = 0f
                endSec = (m.durationMs / 1000f).coerceIn(1f, 4f)
            }
        }
    }

    VideoPickerCard(videoName, meta) { videoPicker.launch(arrayOf("video/*")) }

    val durSec = ((meta?.durationMs ?: 10_000L) / 1000f).coerceAtLeast(1f)
    SectionCard("Clip Range & GIF Quality") {
        SliderControlRow("Start Time", String.format("%.1f s", startSec), startSec, 0f..(durSec - 0.5f).coerceAtLeast(0.5f), {
            startSec = it
            if (endSec <= it + 0.5f) endSec = (it + 0.5f).coerceAtMost(durSec)
        })
        SliderControlRow("End Time", String.format("%.1f s", endSec), endSec, 0.5f..durSec, {
            endSec = it.coerceAtLeast(startSec + 0.5f)
        })
        SliderControlRow("Frame Rate (FPS)", "${fps.roundToInt()} fps", fps, 2f..8f, { fps = it }, steps = 5)
        PresetChipRow(widths.map { "${it}px" }, wIdx, onSelect = { wIdx = it })
        PrimaryActionButton(
            text = "Convert Video Clip to GIF",
            isLoading = isProcessing,
            enabled = videoUri != null,
            icon = Icons.Rounded.Animation,
            testTag = "video_to_gif_button"
        ) {
            val uri = videoUri ?: return@PrimaryActionButton
            vm.runTask {
                VideoGifEngine.videoToGif(
                    context = context,
                    uri = uri,
                    startMs = (startSec * 1000).toLong(),
                    endMs = (endSec * 1000).toLong(),
                    fps = fps.roundToInt(),
                    maxDimension = widths[wIdx]
                )
            }
        }
    }
}

@Composable
private fun GifCompressTextSection(vm: MainViewModel, isProcessing: Boolean) {
    val context = LocalContext.current
    var gifUri by remember { mutableStateOf<Uri?>(null) }
    var gifName by remember { mutableStateOf<String?>(null) }
    var modeIdx by remember { mutableIntStateOf(0) } // 0 = Compress, 1 = Add Text
    var skipEvery by remember { mutableIntStateOf(1) }
    var maxDim by remember { mutableFloatStateOf(280f) }
    var topText by remember { mutableStateOf("") }
    var bottomText by remember { mutableStateOf("") }
    val textColors = listOf("White" to AndroidColor.WHITE, "Yellow" to AndroidColor.YELLOW, "Cyan" to AndroidColor.CYAN)
    var colorIdx by remember { mutableIntStateOf(0) }

    val gifPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            gifUri = uri
            gifName = ImageIo.queryFileName(context, uri) ?: "animation.gif"
            vm.clearOutput()
        }
    }

    PresetChipRow(listOf("Compress GIF", "Add Text to GIF"), modeIdx, onSelect = { modeIdx = it; vm.clearOutput() })

    Surface(
        modifier = Modifier.fillMaxWidth().testTag("gif_tool_picker_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = { gifPicker.launch(arrayOf("image/gif", "image/*")) }
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.Gif, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(gifName ?: "Select an animated GIF", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("100% offline GIF frame processor", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FilledTonalButton(onClick = { gifPicker.launch(arrayOf("image/gif", "image/*")) }) {
                Text(if (gifUri == null) "Pick GIF" else "Change")
            }
        }
    }

    if (modeIdx == 0) {
        SectionCard("Compression Settings") {
            Text("Frame Reduction", style = MaterialTheme.typography.titleSmall)
            PresetChipRow(listOf("Keep All Frames", "Drop 50% (2×)", "Drop 66% (3×)"), skipEvery - 1, onSelect = { skipEvery = it + 1 })
            SliderControlRow("Max Resolution", "${maxDim.roundToInt()} px", maxDim, 160f..480f, { maxDim = it })
            PrimaryActionButton(
                text = "Compress GIF Offline",
                isLoading = isProcessing,
                enabled = gifUri != null,
                icon = Icons.Rounded.Compress,
                testTag = "compress_gif_button"
            ) {
                val uri = gifUri ?: return@PrimaryActionButton
                vm.runTask { VideoGifEngine.compressGif(context, uri, skipEvery, maxDim.roundToInt()) }
            }
        }
    } else {
        SectionCard("Overlay Styled Text on GIF") {
            OutlinedTextField(value = topText, onValueChange = { topText = it }, label = { Text("Top Caption") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = bottomText, onValueChange = { bottomText = it }, label = { Text("Bottom Caption") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            PresetChipRow(textColors.map { it.first }, colorIdx, onSelect = { colorIdx = it })
            PrimaryActionButton(
                text = "Render Text onto GIF",
                isLoading = isProcessing,
                enabled = gifUri != null && (topText.isNotBlank() || bottomText.isNotBlank()),
                icon = Icons.Rounded.TextFields,
                testTag = "add_text_gif_button"
            ) {
                val uri = gifUri ?: return@PrimaryActionButton
                vm.runTask { VideoGifEngine.addTextToGif(context, uri, topText, bottomText, textColors[colorIdx].second) }
            }
        }
    }
}

@Composable
private fun VideoPickerCard(videoName: String?, meta: VideoMeta?, onPick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("video_picker_card"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        onClick = onPick
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(videoName ?: "Select a local video (MP4 / WEBM)", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (meta != null) String.format("%.1f sec • %d×%d px", meta.durationMs / 1000f, meta.width, meta.height)
                    else "Processed privately on device — no upload",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(onClick = onPick, modifier = Modifier.testTag("pick_video_button")) {
                Text(if (videoName == null) "Pick" else "Change")
            }
        }
    }
}
