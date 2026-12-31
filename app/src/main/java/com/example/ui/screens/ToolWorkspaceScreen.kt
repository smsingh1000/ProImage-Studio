package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ToolId
import com.example.ui.MainViewModel
import com.example.ui.components.BeforeAfterResultCard
import com.example.ui.components.ToolModeBadge
import com.example.ui.screens.tools.*
import com.example.ui.theme.StudioVisuals

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolWorkspaceScreen(
    vm: MainViewModel,
    toolId: ToolId,
    onPickSingleImage: () -> Unit,
    onPickMultipleImages: () -> Unit,
    onPickSinglePdf: () -> Unit,
    onPickMultiplePdfs: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val primaryImage = vm.primaryImage.collectAsStateWithLifecycle().value
    val bulkImages = vm.bulkImages.collectAsStateWithLifecycle().value
    val selectedPdfs = vm.selectedPdfUris.collectAsStateWithLifecycle().value
    val pdfPageCount = vm.pdfPageCount.collectAsStateWithLifecycle().value
    val output = vm.output.collectAsStateWithLifecycle().value
    val tilePreviews = vm.tilePreviews.collectAsStateWithLifecycle().value
    val palette = vm.palette.collectAsStateWithLifecycle().value
    val isProcessing = vm.isProcessing.collectAsStateWithLifecycle().value
    val isOnline = vm.isOnline.collectAsStateWithLifecycle().value
    val aiState = vm.aiState.collectAsStateWithLifecycle().value
    val trayItems = vm.trayItems.collectAsStateWithLifecycle().value

    var isCanvasTouching by remember(toolId) { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        val visual = StudioVisuals.forCategory(toolId.category)
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .shadow(5.dp, RoundedCornerShape(11.dp), spotColor = visual.start.copy(alpha = 0.45f))
                            .clip(RoundedCornerShape(11.dp))
                            .background(visual.gradient),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = toolId.icon,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = toolId.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            ToolModeBadge(isOnlineAi = toolId.isOnlineAi)
                        }
                        Text(
                            text = toolId.category.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = visual.start,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("workspace_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Studio")
                }
            },
            actions = {
                IconButton(
                    onClick = vm::openTraySheet,
                    modifier = Modifier.testTag("workspace_tray_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (trayItems.isNotEmpty()) {
                                Badge { Text("${trayItems.size}") }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = "Open Quick Tray (${trayItems.size} items)"
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = !isCanvasTouching)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Centered max width for comfortable tablet/landscape editing
            Box(
                modifier = Modifier
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (toolId) {
                        ToolId.EXACT_COMPRESSOR -> CompressorToolScreen(
                            vm, isIncreaserMode = false, primaryImage, bulkImages, isProcessing, onPickMultipleImages
                        )
                        ToolId.SIZE_INCREASER -> CompressorToolScreen(
                            vm, isIncreaserMode = true, primaryImage, bulkImages, isProcessing, onPickSingleImage
                        )
                        ToolId.RESIZER_UNITS -> ResizerDpiToolScreen(
                            vm, dpiOnlyMode = false, primaryImage, bulkImages, isProcessing, onPickMultipleImages
                        )
                        ToolId.DPI_STUDIO -> ResizerDpiToolScreen(
                            vm, dpiOnlyMode = true, primaryImage, bulkImages, isProcessing, onPickSingleImage
                        )
                        ToolId.PASSPORT_SHEET,
                        ToolId.EXAM_PRESETS,
                        ToolId.NAME_DATE_STRIP -> PassportExamToolScreen(
                            vm, toolId, primaryImage, isProcessing, onPickSingleImage
                        )
                        ToolId.CROP_ROTATE,
                        ToolId.GRID_SPLITTER,
                        ToolId.SOCIAL_PRESETS -> TransformSocialToolScreen(
                            vm, toolId, primaryImage, tilePreviews, isProcessing, onPickSingleImage,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                        ToolId.FORMAT_CONVERTER -> FormatPdfToolScreen(
                            vm, toolId, primaryImage, bulkImages, selectedPdfs, pdfPageCount, tilePreviews,
                            isProcessing, onPickSingleImage, onPickSinglePdf
                        )
                        ToolId.IMAGE_TO_PDF -> FormatPdfToolScreen(
                            vm, toolId, primaryImage, bulkImages, selectedPdfs, pdfPageCount, tilePreviews,
                            isProcessing, onPickMultipleImages, onPickSinglePdf
                        )
                        ToolId.PDF_TO_IMAGES -> FormatPdfToolScreen(
                            vm, toolId, primaryImage, bulkImages, selectedPdfs, pdfPageCount, tilePreviews,
                            isProcessing, onPickSingleImage, onPickSinglePdf
                        )
                        ToolId.PDF_MERGE_SPLIT -> FormatPdfToolScreen(
                            vm, toolId, primaryImage, bulkImages, selectedPdfs, pdfPageCount, tilePreviews,
                            isProcessing, onPickSingleImage, onPickMultiplePdfs
                        )
                        ToolId.MERGE_COLLAGE,
                        ToolId.WATERMARK_TEXT_BORDER,
                        ToolId.SIGNATURE_MAKER,
                        ToolId.TEXT_TO_HANDWRITING,
                        ToolId.MATH_TO_IMAGE,
                        ToolId.COLOR_PALETTE -> CreatorToolsScreen(
                            vm, toolId, primaryImage, bulkImages, palette, isProcessing,
                            onPickImages = if (toolId == ToolId.MERGE_COLLAGE) onPickMultipleImages else onPickSingleImage,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                        ToolId.EFFECTS_FILTERS,
                        ToolId.PRIVACY_CENSOR,
                        ToolId.BG_CHANGER -> EffectsBgToolScreen(
                            vm, toolId, primaryImage, isProcessing, onPickSingleImage,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                        ToolId.AI_OCR,
                        ToolId.AI_ENHANCER -> AiSmartToolScreen(
                            vm, toolId, primaryImage, isOnline, aiState, onPickSingleImage
                        )
                        ToolId.HEIC_CONVERTER,
                        ToolId.SVG_CONVERTER,
                        ToolId.BASE64_STUDIO,
                        ToolId.GIF_STUDIO -> DevFormatsToolScreen(
                            vm, toolId, primaryImage, bulkImages, tilePreviews,
                            isProcessing, onPickSingleImage, onPickMultipleImages
                        )
                        ToolId.SIG_BG_CLEANER,
                        ToolId.ID_CARD_MERGER,
                        ToolId.EXAM_SPECIALS_EXPANDED -> IndianIdExamToolScreen(
                            vm, toolId, primaryImage, isProcessing, onPickSingleImage
                        )
                        ToolId.EXIF_VIEWER,
                        ToolId.EXIF_REMOVER -> MetadataToolScreen(
                            vm, toolId, primaryImage, isProcessing, onPickSingleImage
                        )
                        ToolId.PDF_COMPRESSOR,
                        ToolId.PDF_ORGANIZER,
                        ToolId.PDF_WATERMARK_PAGES -> AdvancedPdfToolScreen(
                            vm, toolId, selectedPdfs, pdfPageCount, isProcessing, onPickSinglePdf
                        )
                        ToolId.EYEDROPPER_PICKER,
                        ToolId.REPLACE_COLOR,
                        ToolId.ARTISTIC_FILTERS,
                        ToolId.MEME_GENERATOR,
                        ToolId.QR_CODE_STUDIO -> CreativeLabToolScreen(
                            vm, toolId, primaryImage, isProcessing, onPickSingleImage,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                        ToolId.PHOTOS_TO_VIDEO,
                        ToolId.VIDEO_TO_JPG,
                        ToolId.VIDEO_TO_GIF,
                        ToolId.GIF_COMPRESS_TEXT -> VideoGifStudioScreen(
                            vm = vm,
                            toolId = toolId,
                            bulkImages = bulkImages,
                            tilePreviews = tilePreviews,
                            isProcessing = isProcessing,
                            onPickMultipleImages = onPickMultipleImages
                        )
                        ToolId.FLIPKART_LABEL_CROPPER,
                        ToolId.PDF_INCREASE_SIZE,
                        ToolId.PDF_NUP,
                        ToolId.VISUAL_PDF_EDITOR,
                        ToolId.DOCX_CONVERTER -> EcommerceDocsToolScreen(
                            vm = vm,
                            toolId = toolId,
                            primaryImage = primaryImage,
                            bulkImages = bulkImages,
                            selectedPdfs = selectedPdfs,
                            pdfPageCount = pdfPageCount,
                            tilePreviews = tilePreviews,
                            isProcessing = isProcessing,
                            onPickSinglePdf = onPickSinglePdf,
                            onPickMultipleImages = onPickMultipleImages,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                        ToolId.DESIGN_MAKER,
                        ToolId.INVOICE_GENERATOR,
                        ToolId.EXIF_EDITOR -> StudioCreatorsProScreen(
                            vm = vm,
                            toolId = toolId,
                            primaryImage = primaryImage,
                            isProcessing = isProcessing,
                            onPickSingleImage = onPickSingleImage
                        )
                        ToolId.ASPECT_RATIO_TOOL,
                        ToolId.MOTION_DEEP_FRY,
                        ToolId.RETOUCH_HEAL -> RetouchEffectsToolScreen(
                            vm = vm,
                            toolId = toolId,
                            primaryImage = primaryImage,
                            isProcessing = isProcessing,
                            onPickSingleImage = onPickSingleImage,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                        ToolId.AI_OBJECT_REMOVER,
                        ToolId.AI_UPSCALER,
                        ToolId.AI_FACE_GENERATOR -> AiImageStudioScreen(
                            vm = vm,
                            toolId = toolId,
                            primaryImage = primaryImage,
                            isOnline = isOnline,
                            isProcessing = isProcessing,
                            aiState = aiState,
                            onPickSingleImage = onPickSingleImage,
                            onCanvasTouchChange = { isCanvasTouching = it }
                        )
                    }

                    // Show Before/After Result Card whenever an output file is ready
                    if (output != null) {
                        BeforeAfterResultCard(
                            original = if (toolId in listOf(
                                    ToolId.SIGNATURE_MAKER,
                                    ToolId.TEXT_TO_HANDWRITING,
                                    ToolId.MATH_TO_IMAGE,
                                    ToolId.PDF_TO_IMAGES,
                                    ToolId.PDF_MERGE_SPLIT,
                                    ToolId.BASE64_STUDIO,
                                    ToolId.SVG_CONVERTER,
                                    ToolId.QR_CODE_STUDIO,
                                    ToolId.PDF_COMPRESSOR,
                                    ToolId.PDF_ORGANIZER,
                                    ToolId.PDF_WATERMARK_PAGES,
                                    ToolId.GIF_STUDIO,
                                    ToolId.HEIC_CONVERTER,
                                    ToolId.ID_CARD_MERGER,
                                    ToolId.PHOTOS_TO_VIDEO,
                                    ToolId.VIDEO_TO_JPG,
                                    ToolId.VIDEO_TO_GIF,
                                    ToolId.GIF_COMPRESS_TEXT,
                                    ToolId.FLIPKART_LABEL_CROPPER,
                                    ToolId.PDF_INCREASE_SIZE,
                                    ToolId.PDF_NUP,
                                    ToolId.VISUAL_PDF_EDITOR,
                                    ToolId.DOCX_CONVERTER,
                                    ToolId.DESIGN_MAKER,
                                    ToolId.INVOICE_GENERATOR,
                                    ToolId.AI_FACE_GENERATOR
                                )
                            ) null else primaryImage,
                            output = output,
                            onSave = { vm.saveOutputToDevice(output) },
                            onShare = { vm.shareOutput(output) },
                            onSaveToTray = { vm.saveOutputToTray(output) }
                        )
                    }

                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
