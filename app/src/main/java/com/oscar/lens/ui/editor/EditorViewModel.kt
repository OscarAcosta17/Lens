package com.oscar.lens.ui.editor

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oscar.lens.core.sync.DriveSyncScheduler
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.core.vision.DocumentDetector
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.core.vision.QuadGeometry
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.data.repository.DocumentRepository
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.FilterType
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.ui.ScanBatchStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class EditorTab {
    CROP,
    FILTERS,
}

data class EditablePageItem(
    val id: String,
    val originalPath: String,
    val recipe: EditRecipe,
)

data class EditorUiState(
    val isExistingPageEdit: Boolean = false,
    val targetDocumentId: String? = null,
    val captureMode: CaptureMode = CaptureMode.DOCUMENT,
    val documentTitle: String = "",
    val selectedFolderId: String? = null,
    val pages: List<EditablePageItem> = emptyList(),
    val currentIndex: Int = 0,
    val activeTab: EditorTab = EditorTab.CROP,
    val originalBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val isRenderingPreview: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null,
) {
    val currentPage: EditablePageItem? get() = pages.getOrNull(currentIndex)
}

class EditorViewModel(
    private val repository: DocumentRepository,
    private val detector: DocumentDetector,
    private val filterEngine: ImageFilterEngine,
    private val batchStore: ScanBatchStore,
    private val existingPageId: String?,
    private val preferences: LensPreferences? = null,
    private val syncScheduler: DriveSyncScheduler? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val folders: StateFlow<List<Folder>> = repository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private data class PreviewRenderKey(
        val pageId: String,
        val recipe: EditRecipe,
    )

    private var previewJob: Job? = null
    private var loadJob: Job? = null
    private var lastRenderedKey: PreviewRenderKey? = null

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            if (existingPageId != null) {
                val page = repository.getPage(existingPageId)
                if (page == null) {
                    _uiState.update { it.copy(errorMessage = "No se encontró la página a editar") }
                    return@launch
                }
                _uiState.update {
                    it.copy(
                        isExistingPageEdit = true,
                        targetDocumentId = page.documentId,
                        pages = listOf(EditablePageItem(page.id, page.originalPath, page.recipe)),
                        currentIndex = 0,
                        activeTab = EditorTab.FILTERS,
                    )
                }
            } else {
                val batch = batchStore.batch.value
                val defaultTitle = buildDefaultTitle(batch.captureMode)
                _uiState.update {
                    it.copy(
                        isExistingPageEdit = false,
                        targetDocumentId = batch.targetDocumentId,
                        captureMode = batch.captureMode,
                        documentTitle = defaultTitle,
                        pages = batch.captures.map { cap ->
                            EditablePageItem(cap.id, cap.originalPath, cap.recipe)
                        },
                        currentIndex = 0,
                        activeTab = EditorTab.CROP,
                    )
                }
            }
            loadCurrentPageImages()
        }
    }

    fun selectTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == EditorTab.FILTERS) {
            schedulePreviewRender(debounceMs = 0L)
        }
    }

    fun selectPage(index: Int) {
        val size = _uiState.value.pages.size
        if (index !in 0 until size || index == _uiState.value.currentIndex) return
        lastRenderedKey = null
        _uiState.update { it.copy(currentIndex = index, previewBitmap = null) }
        loadCurrentPageImages()
    }

    fun updateQuad(newQuad: QuadPoints) {
        updateCurrentRecipe { it.copy(quad = QuadGeometry.clampQuad(newQuad)) }
    }

    fun autoDetectCurrentQuad() {
        val orig = _uiState.value.originalBitmap ?: return
        viewModelScope.launch {
            val detected = withContext(defaultDispatcher) {
                runCatching { detector.detect(orig) }.getOrNull()
            }
            if (detected != null) {
                updateQuad(detected)
            } else {
                _uiState.update { it.copy(errorMessage = "No se detectó un borde claro; ajusta manualmente.") }
            }
        }
    }

    fun setFullQuad() {
        updateQuad(QuadPoints.FULL)
    }

    fun rotate90() {
        updateCurrentRecipe { recipe ->
            recipe.copy(rotationDegrees = (recipe.normalizedRotation() + 90) % 360)
        }
        if (_uiState.value.activeTab == EditorTab.FILTERS) {
            schedulePreviewRender(debounceMs = 0L)
        }
    }

    fun selectFilter(filterType: FilterType) {
        updateCurrentRecipe { it.copy(filterType = filterType) }
        schedulePreviewRender(debounceMs = 0L)
    }

    fun setBrightness(brightness: Float) {
        updateCurrentRecipe { it.copy(brightness = brightness.coerceIn(-1f, 1f)) }
        schedulePreviewRender(debounceMs = 90L)
    }

    fun setContrast(contrast: Float) {
        updateCurrentRecipe { it.copy(contrast = contrast.coerceIn(0.5f, 2.0f)) }
        schedulePreviewRender(debounceMs = 90L)
    }

    fun resetAdjustments() {
        val defaultFilter = _uiState.value.captureMode.defaultFilter
        updateCurrentRecipe {
            it.copy(
                filterType = defaultFilter,
                brightness = 0f,
                contrast = 1f,
            )
        }
        schedulePreviewRender(debounceMs = 0L)
    }

    fun applyCurrentFilterToAllPages() {
        val state = _uiState.value
        val current = state.currentPage ?: return
        if (state.pages.size <= 1) return

        val sourceRecipe = current.recipe
        val updatedPages = state.pages.map { item ->
            val updatedRecipe = item.recipe.copy(
                filterType = sourceRecipe.filterType,
                brightness = sourceRecipe.brightness,
                contrast = sourceRecipe.contrast,
            )
            if (!state.isExistingPageEdit) {
                batchStore.updateCapture(item.id) { it.copy(recipe = updatedRecipe) }
            }
            item.copy(recipe = updatedRecipe)
        }

        _uiState.update {
            it.copy(
                pages = updatedPages,
                statusMessage = "Filtro '${sourceRecipe.filterType.displayName}' aplicado a las ${updatedPages.size} páginas",
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun setDocumentTitle(title: String) {
        _uiState.update { it.copy(documentTitle = title) }
    }

    fun setSelectedFolderId(folderId: String?) {
        _uiState.update { it.copy(selectedFolderId = folderId) }
    }

    fun saveAll(onSaved: (documentId: String) -> Unit) {
        val state = _uiState.value
        if (state.isSaving || state.pages.isEmpty()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            try {
                val docId = withContext(ioDispatcher) {
                    if (state.isExistingPageEdit) {
                        val page = state.pages.first()
                        repository.updatePageRecipe(page.id, page.recipe)
                        state.targetDocumentId ?: ""
                    } else if (state.targetDocumentId != null) {
                        val captures = state.pages.map {
                            StagedCapture(it.id, it.originalPath, it.recipe)
                        }
                        repository.addPagesToDocument(state.targetDocumentId, captures)
                        batchStore.clear()
                        state.targetDocumentId
                    } else {
                        val captures = state.pages.map {
                            StagedCapture(it.id, it.originalPath, it.recipe)
                        }
                        val createdId = repository.createDocumentFromCaptures(
                            title = state.documentTitle,
                            folderId = state.selectedFolderId,
                            captureMode = state.captureMode,
                            captures = captures,
                        )
                        batchStore.clear()
                        createdId
                    }
                }
                if (docId.isNotBlank() && preferences != null && syncScheduler != null) {
                    val userSettings = preferences.settings.first()
                    if (userSettings.driveConnected && userSettings.driveAutoSyncEnabled) {
                        repository.updateDriveSyncStatus(docId, DriveSyncStatus.PENDING)
                        syncScheduler.enqueueDocumentUpload(docId, userSettings.driveWifiOnly)
                    }
                }
                onSaved(docId)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Error al guardar el documento")
                }
            } finally {
                _uiState.update { it.copy(isSaving = false) }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    private fun updateCurrentRecipe(transform: (EditRecipe) -> EditRecipe) {
        _uiState.update { state ->
            val current = state.currentPage ?: return@update state
            val newRecipe = transform(current.recipe)
            val updatedPages = state.pages.mapIndexed { idx, item ->
                if (idx == state.currentIndex) item.copy(recipe = newRecipe) else item
            }
            if (!state.isExistingPageEdit) {
                batchStore.updateCapture(current.id) { it.copy(recipe = newRecipe) }
            }
            state.copy(pages = updatedPages)
        }
    }

    private fun loadCurrentPageImages() {
        val page = _uiState.value.currentPage ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val orig = withContext(ioDispatcher) {
                runCatching {
                    BitmapDecoder.decodeSampledWithExif(
                        page.originalPath,
                        ImageFilterEngine.PREVIEW_MAX_EDGE,
                    )
                }.getOrNull()
            }
            _uiState.update { state ->
                state.copy(originalBitmap = orig)
            }
            if (_uiState.value.activeTab == EditorTab.FILTERS) {
                schedulePreviewRender(debounceMs = 0L)
            }
        }
    }

    private fun schedulePreviewRender(debounceMs: Long) {
        val page = _uiState.value.currentPage ?: return
        val renderKey = PreviewRenderKey(page.id, page.recipe)
        if (lastRenderedKey == renderKey && _uiState.value.previewBitmap != null) {
            return
        }
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isRenderingPreview = true) }
            val rendered = withContext(defaultDispatcher) {
                runCatching {
                    filterEngine.renderPage(
                        originalPath = page.originalPath,
                        recipe = page.recipe,
                        maxLongEdge = ImageFilterEngine.PREVIEW_MAX_EDGE,
                    )
                }.getOrNull()
            }
            if (rendered != null) {
                lastRenderedKey = renderKey
            }
            _uiState.update { state ->
                state.copy(
                    previewBitmap = rendered ?: state.previewBitmap,
                    isRenderingPreview = false,
                )
            }
        }
    }

    override fun onCleared() {
        loadJob?.cancel()
        previewJob?.cancel()
        _uiState.update { it.copy(originalBitmap = null, previewBitmap = null) }
        super.onCleared()
    }

    private fun buildDefaultTitle(mode: CaptureMode): String {
        val stamp = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.getDefault()).format(Date())
        return "${mode.displayName} $stamp"
    }
}
