package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiEnhancementPlan
import com.example.ai.AiStudioRepository
import com.example.data.NetworkMonitor
import com.example.data.ThemePreferences
import com.example.data.ToolCategory
import com.example.data.ToolId
import com.example.data.TrayItem
import com.example.data.WorkspaceTrayStore
import com.example.engine.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class StreamingOcr(val text: String) : AiUiState
    data class OcrSuccess(val text: String) : AiUiState
    data class EnhancerSuccess(val plan: AiEnhancementPlan) : AiUiState
    data class Error(val message: String) : AiUiState
}

enum class MainTab(val label: String) {
    HOME("Studio"),
    CATEGORIES("Categories"),
    AI_HUB("AI Tools")
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val themePrefs = ThemePreferences(appContext)
    private val networkMonitor = NetworkMonitor(appContext)
    private val aiRepository = AiStudioRepository()
    private val trayStore = WorkspaceTrayStore(appContext)

    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val darkThemePreference: StateFlow<Boolean?> = themePrefs.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _showDeveloperDialog = MutableStateFlow(false)
    val showDeveloperDialog: StateFlow<Boolean> = _showDeveloperDialog.asStateFlow()

    private val _currentTab = MutableStateFlow(MainTab.HOME)
    val currentTab: StateFlow<MainTab> = _currentTab.asStateFlow()

    private val _activeTool = MutableStateFlow<ToolId?>(null)
    val activeTool: StateFlow<ToolId?> = _activeTool.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ToolCategory?>(null)
    val selectedCategory: StateFlow<ToolCategory?> = _selectedCategory.asStateFlow()

    // Active loaded images & PDFs
    private val _primaryImage = MutableStateFlow<SourceImage?>(null)
    val primaryImage: StateFlow<SourceImage?> = _primaryImage.asStateFlow()

    private val _bulkImages = MutableStateFlow<List<SourceImage>>(emptyList())
    val bulkImages: StateFlow<List<SourceImage>> = _bulkImages.asStateFlow()

    private val _selectedPdfUris = MutableStateFlow<List<Pair<Uri, String>>>(emptyList())
    val selectedPdfUris: StateFlow<List<Pair<Uri, String>>> = _selectedPdfUris.asStateFlow()

    private val _pdfPageCount = MutableStateFlow(0)
    val pdfPageCount: StateFlow<Int> = _pdfPageCount.asStateFlow()

    // Processing result & multi-output previews
    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _output = MutableStateFlow<ProcessedOutput?>(null)
    val output: StateFlow<ProcessedOutput?> = _output.asStateFlow()

    private val _tilePreviews = MutableStateFlow<List<Bitmap>>(emptyList())
    val tilePreviews: StateFlow<List<Bitmap>> = _tilePreviews.asStateFlow()

    private val _palette = MutableStateFlow<List<PaletteSwatch>>(emptyList())
    val palette: StateFlow<List<PaletteSwatch>> = _palette.asStateFlow()

    // AI state
    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    // Transient feedback message
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Persistent Local Workspace Tray ("My Drive / Quick Tray")
    private val _trayItems = MutableStateFlow<List<TrayItem>>(emptyList())
    val trayItems: StateFlow<List<TrayItem>> = _trayItems.asStateFlow()

    private val _showTraySheet = MutableStateFlow(false)
    val showTraySheet: StateFlow<Boolean> = _showTraySheet.asStateFlow()

    init {
        viewModelScope.launch {
            _trayItems.value = trayStore.loadItems()
        }
    }

    fun openTraySheet() { _showTraySheet.value = true }
    fun closeTraySheet() { _showTraySheet.value = false }

    fun loadTrayThumbnail(item: TrayItem): Bitmap? = trayStore.loadThumbnail(item)

    fun savePrimaryToTray() {
        val src = _primaryImage.value ?: return
        viewModelScope.launch {
            trayStore.saveSourceImage(src)
            _trayItems.value = trayStore.loadItems()
            showMessage("Saved \"${src.name}\" to Quick Tray.")
        }
    }

    fun saveOutputToTray(out: ProcessedOutput) {
        viewModelScope.launch {
            trayStore.saveProcessedOutput(out)
            _trayItems.value = trayStore.loadItems()
            showMessage("Saved \"${out.fileName}\" to Quick Tray.")
        }
    }

    fun deleteTrayItem(id: String) {
        viewModelScope.launch {
            _trayItems.value = trayStore.deleteItem(id)
        }
    }

    fun clearTray() {
        viewModelScope.launch {
            trayStore.clearAll()
            _trayItems.value = emptyList()
            showMessage("Workspace Tray cleared.")
        }
    }

    fun downloadTrayItem(item: TrayItem) {
        viewModelScope.launch {
            val out = trayStore.toProcessedOutput(item) ?: return@launch
            saveOutputToDevice(out)
        }
    }

    fun shareTrayItem(item: TrayItem) {
        viewModelScope.launch {
            val out = trayStore.toProcessedOutput(item) ?: return@launch
            shareOutput(out)
        }
    }

    fun sendTrayItemToTool(item: TrayItem, tool: ToolId) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                if (item.isPdf) {
                    val uri = trayStore.getSharableUri(item)
                    _selectedPdfUris.value = listOf(uri to item.name)
                    _pdfPageCount.value = PdfAndFormatEngine.getPdfPageCount(appContext, uri)
                } else if (item.isImage || item.isGif) {
                    val loaded = trayStore.loadAsSourceImage(item)
                    if (loaded != null) {
                        _primaryImage.value = loaded
                        _bulkImages.value = listOf(loaded)
                    } else {
                        showMessage("Could not load tray item into tool.")
                    }
                }
                _showTraySheet.value = false
                openTool(tool)
                showMessage("Loaded \"${item.name}\" into ${tool.title}.")
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun setTab(tab: MainTab) {
        _currentTab.value = tab
        _activeTool.value = null
    }

    fun openTool(tool: ToolId) {
        _activeTool.value = tool
        _output.value = null
        _tilePreviews.value = emptyList()
        _aiState.value = AiUiState.Idle
        if (tool == ToolId.COLOR_PALETTE && _primaryImage.value != null) {
            extractPaletteFromPrimary()
        }
    }

    fun closeTool() {
        _activeTool.value = null
        _output.value = null
        _tilePreviews.value = emptyList()
        _aiState.value = AiUiState.Idle
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: ToolCategory?) {
        _selectedCategory.value = category
    }

    fun toggleDarkMode(currentlyDark: Boolean) {
        viewModelScope.launch {
            themePrefs.setDarkMode(!currentlyDark)
        }
    }

    fun clearMessage() {
        _toastMessage.value = null
    }

    fun showMessage(msg: String) {
        _toastMessage.value = msg
    }

    fun clearOutput() {
        _output.value = null
        _tilePreviews.value = emptyList()
    }

    fun loadSingleImage(uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            val loaded = ImageIo.loadSourceImage(appContext, uri)
            if (loaded != null) {
                _primaryImage.value = loaded
                _bulkImages.value = listOf(loaded)
                _output.value = null
                _tilePreviews.value = emptyList()
                _aiState.value = AiUiState.Idle
                if (_activeTool.value == ToolId.COLOR_PALETTE) {
                    _palette.value = CreatorEngine.extractPalette(loaded.bitmap, 8)
                }
            } else {
                showMessage("Could not decode the selected image.")
            }
            _isProcessing.value = false
        }
    }

    fun loadMultipleImages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isProcessing.value = true
            val loaded = uris.mapNotNull { ImageIo.loadSourceImage(appContext, it, maxDimension = 1800) }
            if (loaded.isNotEmpty()) {
                _bulkImages.value = loaded
                _primaryImage.value = loaded.first()
                _output.value = null
                _tilePreviews.value = emptyList()
                showMessage("Loaded ${loaded.size} image${if (loaded.size > 1) "s" else ""}")
            } else {
                showMessage("No readable images found.")
            }
            _isProcessing.value = false
        }
    }

    fun removeBulkImage(index: Int) {
        val updated = _bulkImages.value.toMutableList()
        if (index in updated.indices) {
            updated.removeAt(index)
            _bulkImages.value = updated
            if (updated.isNotEmpty()) _primaryImage.value = updated.first()
        }
    }

    fun loadPdfs(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val items = uris.map { it to (ImageIo.queryFileName(appContext, it) ?: "document.pdf") }
            _selectedPdfUris.value = items
            _pdfPageCount.value = PdfAndFormatEngine.getPdfPageCount(appContext, uris.first())
            _output.value = null
            _tilePreviews.value = emptyList()
        }
    }

    fun runTask(block: suspend () -> ProcessedOutput) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                _output.value = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Processing error", e)
                showMessage(e.localizedMessage ?: "Processing failed.")
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun runTileTask(block: suspend () -> Pair<ProcessedOutput, List<Bitmap>>) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val (out, tiles) = block()
                _output.value = out
                _tilePreviews.value = tiles
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Tile processing error", e)
                showMessage(e.localizedMessage ?: "Failed to split/render pages.")
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun extractPaletteFromPrimary() {
        val bmp = _primaryImage.value?.bitmap ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _palette.value = CreatorEngine.extractPalette(bmp, 8)
            _isProcessing.value = false
        }
    }

    fun saveOutputToDevice(out: ProcessedOutput) {
        viewModelScope.launch {
            val result = ImageIo.saveToDevice(appContext, out)
            result.onSuccess { showMessage(it) }
                .onFailure { showMessage(it.localizedMessage ?: "Save failed.") }
        }
    }

    fun shareOutput(out: ProcessedOutput) {
        viewModelScope.launch {
            val result = ImageIo.shareOutput(appContext, out)
            result.onFailure { showMessage(it.localizedMessage ?: "Share failed.") }
        }
    }

    fun saveTextAsFile(text: String, fileName: String) {
        val out = ProcessedOutput(
            bytes = text.toByteArray(Charsets.UTF_8),
            fileName = fileName,
            mimeType = "text/plain",
            formatLabel = "TXT"
        )
        saveOutputToDevice(out)
    }

    fun shareTextFile(text: String, fileName: String) {
        val out = ProcessedOutput(
            bytes = text.toByteArray(Charsets.UTF_8),
            fileName = fileName,
            mimeType = "text/plain",
            formatLabel = "TXT"
        )
        shareOutput(out)
    }

    // --- Category 8: Firebase AI Logic (Gemini API) ---

    fun runAiOcr(languageHint: String) {
        if (!isOnline.value) {
            _aiState.value = AiUiState.Error("Connect to internet for AI tools — all other tools work offline.")
            return
        }
        val bmp = _primaryImage.value?.bitmap ?: run {
            showMessage("Please select an image first.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val result = aiRepository.streamOcr(bmp, languageHint) { partial ->
                    _aiState.value = AiUiState.StreamingOcr(partial)
                }
                if (result.isNotBlank()) {
                    _aiState.value = AiUiState.OcrSuccess(result)
                } else {
                    _aiState.value = AiUiState.Error("No text was returned by the model.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("MainViewModel", "OCR timed out", e)
                _aiState.value = AiUiState.Error("OCR timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "OCR failed", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "OCR failed. Check your connection.")
            }
        }
    }

    fun runAiEnhancer(goal: String) {
        if (!isOnline.value) {
            _aiState.value = AiUiState.Error("Connect to internet for AI tools — all other tools work offline.")
            return
        }
        val bmp = _primaryImage.value?.bitmap ?: run {
            showMessage("Please select an image first.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val plan = aiRepository.analyzePhotoForEnhancement(bmp, goal)
                _aiState.value = AiUiState.EnhancerSuccess(plan)
            } catch (e: TimeoutCancellationException) {
                Log.e("MainViewModel", "Enhancer timed out", e)
                _aiState.value = AiUiState.Error("AI analysis timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "Enhancer failed", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "AI analysis failed.")
            }
        }
    }

    fun applyAiEnhancementPlan(plan: AiEnhancementPlan) {
        val bmp = _primaryImage.value?.bitmap ?: return
        runTask {
            EffectsEngine.applyEffects(
                bmp,
                EffectParams(
                    brightness = plan.brightness,
                    contrast = plan.contrast,
                    saturation = plan.saturation,
                    sharpenAmount = plan.sharpen
                )
            ).copy(fileName = "ai_enhanced.jpg")
        }
    }

    // --- Module 19: Gemini Nano Banana 2.1 Image Editing & Generation ---

    fun runAiObjectRemove(maskOverlay: Bitmap?, instructionHint: String) {
        if (!isOnline.value) {
            _aiState.value = AiUiState.Error("Offline: use the Offline Smart Patch Fallback button below, or connect to internet for Gemini AI.")
            return
        }
        val bmp = _primaryImage.value?.bitmap ?: return
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val prompt = if (maskOverlay != null) {
                    "Remove the highlighted/marked objects, text, or logos cleanly from the first image (the second image marks the regions in translucent red). Seamlessly reconstruct the natural background without changing anything else. $instructionHint"
                } else {
                    "Remove unwanted text, logos, or watermarks cleanly from this photo while keeping the rest of the image identical. $instructionHint"
                }
                val result = aiRepository.editImageWithGemini(bmp, prompt, maskOverlay)
                _output.value = ProcessedOutput(
                    bytes = CompressionEngine.encode(result, Bitmap.CompressFormat.JPEG, 94),
                    fileName = "ai_object_removed.jpg",
                    mimeType = "image/jpeg",
                    formatLabel = "JPG",
                    width = result.width,
                    height = result.height,
                    previewBitmap = result
                )
                _aiState.value = AiUiState.Idle
                showMessage("Gemini AI object removal complete.")
            } catch (e: TimeoutCancellationException) {
                Log.e("MainViewModel", "AI remove timed out", e)
                _aiState.value = AiUiState.Error("Gemini image editing timed out after 60s. You can use the Offline Smart Patch fallback.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "AI remove failed", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "Gemini image edit failed.")
            }
        }
    }

    fun runAiUpscale(scaleFactor: Int) {
        if (!isOnline.value) {
            _aiState.value = AiUiState.Error("Offline: use the Offline Bicubic + Sharpen fallback button below.")
            return
        }
        val bmp = _primaryImage.value?.bitmap ?: return
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val result = aiRepository.editImageWithGemini(
                    bmp,
                    "Upscale and restore this photo with natural super-resolution sharpness, clean faces, removed motion blur, and crisp textures. Preserve exact identity, colors, and composition."
                )
                _output.value = ProcessedOutput(
                    bytes = CompressionEngine.encode(result, Bitmap.CompressFormat.JPEG, 95),
                    fileName = "ai_upscaled_${scaleFactor}x.jpg",
                    mimeType = "image/jpeg",
                    formatLabel = "JPG",
                    width = result.width,
                    height = result.height,
                    previewBitmap = result
                )
                _aiState.value = AiUiState.Idle
                showMessage("Gemini AI super-resolution complete.")
            } catch (e: TimeoutCancellationException) {
                _aiState.value = AiUiState.Error("AI upscale timed out after 60s. Try the Offline fallback button.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "AI upscale failed", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "Gemini AI upscale failed.")
            }
        }
    }

    fun runAiFaceGenerator(promptText: String) {
        if (!isOnline.value) {
            _aiState.value = AiUiState.Error("Connect to internet to generate portraits with Gemini AI.")
            return
        }
        viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            try {
                val result = aiRepository.generatePortraitWithGemini(promptText)
                _output.value = ProcessedOutput(
                    bytes = CompressionEngine.encode(result, Bitmap.CompressFormat.JPEG, 94),
                    fileName = "ai_portrait.jpg",
                    mimeType = "image/jpeg",
                    formatLabel = "JPG",
                    width = result.width,
                    height = result.height,
                    previewBitmap = result
                )
                _aiState.value = AiUiState.Idle
                showMessage("Portrait generated with Gemini AI.")
            } catch (e: TimeoutCancellationException) {
                _aiState.value = AiUiState.Error("Portrait generation timed out after 60s.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "AI face generation failed", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "Gemini portrait generation failed.")
            }
        }
    }

    fun openDeveloperDialog() {
        _showDeveloperDialog.value = true
    }

    fun closeDeveloperDialog() {
        _showDeveloperDialog.value = false
    }

    override fun onCleared() {
        networkMonitor.unregister()
        super.onCleared()
    }
}
