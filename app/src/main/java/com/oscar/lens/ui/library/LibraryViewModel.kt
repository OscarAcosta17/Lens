package com.oscar.lens.ui.library

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oscar.lens.core.export.DocumentExporter
import com.oscar.lens.core.export.PdfQuality
import com.oscar.lens.core.updater.GitHubUpdater
import com.oscar.lens.core.updater.UpdateCheckResult
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.core.vision.DocumentDetector
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.data.config.UiConfigRepository
import com.oscar.lens.data.local.storage.StagingStorage
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.data.preferences.UserSettings
import com.oscar.lens.data.repository.DocumentRepository
import com.oscar.lens.domain.model.AnnouncementBannerConfig
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentSummary
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.LibrarySortOrder
import com.oscar.lens.domain.model.LibraryViewMode
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.domain.model.RemoteUiConfig
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.ui.ScanBatchStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

data class LibraryUiState(
    val searchQuery: String = "",
    val selectedFolderId: String? = null,
    val documents: List<DocumentSummary> = emptyList(),
    val folders: List<Folder> = emptyList(),
    val trashedCount: Int = 0,
    val isImporting: Boolean = false,
    val availableUpdateTag: String? = null,
    val selectedDocumentIds: Set<String> = emptySet(),
    val viewMode: LibraryViewMode = LibraryViewMode.GRID_2,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.UPDATED_DESC,
    val announcement: AnnouncementBannerConfig? = null,
) {
    val isSelectionMode: Boolean get() = selectedDocumentIds.isNotEmpty()
}

class LibraryViewModel(
    private val repository: DocumentRepository,
    private val storage: StagingStorage,
    private val detector: DocumentDetector,
    private val batchStore: ScanBatchStore,
    private val preferences: LensPreferences? = null,
    private val exporter: DocumentExporter? = null,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val uiConfigRepository: UiConfigRepository? = null,
) : ViewModel() {

    companion object {
        private const val UPDATE_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }

    private val searchQuery = MutableStateFlow("")
    private val selectedFolderId = MutableStateFlow<String?>(null)
    private val isImporting = MutableStateFlow(false)
    private val availableUpdateTag = MutableStateFlow<String?>(null)
    private val selectedIds = MutableStateFlow<Set<String>>(emptySet())
    private val localViewModeOverride = MutableStateFlow<LibraryViewMode?>(null)
    private val localSortOrderOverride = MutableStateFlow<LibrarySortOrder?>(null)
    private val localDismissedAnnouncementId = MutableStateFlow<String?>(null)

    init {
        if (preferences != null) {
            viewModelScope.launch {
                val userSettings = runCatching { preferences.settings.first() }.getOrNull()
                val now = System.currentTimeMillis()
                if (userSettings?.checkUpdatesOnLaunch == true &&
                    now - userSettings.lastUpdateCheckMillis >= UPDATE_CHECK_INTERVAL_MS
                ) {
                    val result = GitHubUpdater.checkForUpdate()
                    if (result is UpdateCheckResult.UpToDate || result is UpdateCheckResult.UpdateAvailable) {
                        runCatching { preferences.setLastUpdateCheckMillis(now) }
                    }
                    if (result is UpdateCheckResult.UpdateAvailable) {
                        availableUpdateTag.value = result.release.tagName
                    }
                }
            }
        }
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        combine(
            repository.observeActiveDocuments(),
            repository.observeFolders(),
            repository.observeTrashedDocuments(),
        ) { docs, folders, trashed -> Triple(docs, folders, trashed) },
        combine(
            searchQuery,
            selectedFolderId,
            isImporting,
            availableUpdateTag,
            selectedIds,
        ) { query, folderId, importing, updateTag, selected ->
            FilterParams(query, folderId, importing, updateTag, selected)
        },
        combine(
            preferences?.settings ?: flowOf(UserSettings()),
            uiConfigRepository?.effectiveConfig ?: flowOf(RemoteUiConfig()),
            localViewModeOverride,
            localSortOrderOverride,
            localDismissedAnnouncementId,
        ) { userSettings, uiConfig, viewOverride, sortOverride, dismissedLocal ->
            DisplayPrefs(
                userSettings = userSettings,
                uiConfig = uiConfig,
                viewOverride = viewOverride,
                sortOverride = sortOverride,
                dismissedLocal = dismissedLocal,
            )
        },
    ) { (docs, folders, trashed), params, display ->
        val effectiveViewMode = display.viewOverride
            ?: LibraryViewMode.fromKey(display.userSettings.userLibraryViewMode)
            ?: display.uiConfig.library.defaultViewMode
        val effectiveSortOrder = display.sortOverride
            ?: LibrarySortOrder.fromKey(display.userSettings.userLibrarySortOrder)
            ?: display.uiConfig.library.defaultSortOrder

        val dismissedId = display.dismissedLocal ?: display.userSettings.dismissedAnnouncementId
        val activeAnnouncement = display.uiConfig.announcement?.takeIf { ann ->
            ann.enabled && ann.message.isNotBlank() && ann.id != dismissedId
        }

        val q = params.query.trim().lowercase(Locale.getDefault())
        val filtered = docs.filter { doc ->
            val matchesFolder = params.folderId == null || doc.folderId == params.folderId
            val matchesQuery = q.isEmpty() ||
                doc.title.lowercase(Locale.getDefault()).contains(q) ||
                doc.tags.any { it.name.lowercase(Locale.getDefault()).contains(q) } ||
                doc.ocrSearchableText.lowercase(Locale.getDefault()).contains(q)
            matchesFolder && matchesQuery
        }

        val sorted = when (effectiveSortOrder) {
            LibrarySortOrder.UPDATED_DESC -> filtered.sortedByDescending { it.updatedAt }
            LibrarySortOrder.UPDATED_ASC -> filtered.sortedBy { it.updatedAt }
            LibrarySortOrder.TITLE_ASC -> filtered.sortedWith(
                compareBy<DocumentSummary> { it.title.lowercase(Locale.getDefault()) }
                    .thenByDescending { it.updatedAt },
            )
            LibrarySortOrder.TITLE_DESC -> filtered.sortedWith(
                compareByDescending<DocumentSummary> { it.title.lowercase(Locale.getDefault()) }
                    .thenByDescending { it.updatedAt },
            )
            LibrarySortOrder.PAGES_DESC -> filtered.sortedWith(
                compareByDescending<DocumentSummary> { it.pageCount }
                    .thenByDescending { it.updatedAt },
            )
            LibrarySortOrder.CREATED_DESC -> filtered.sortedByDescending { it.createdAt }
        }
        val visibleIds = sorted.mapTo(HashSet()) { it.id }

        LibraryUiState(
            searchQuery = params.query,
            selectedFolderId = params.folderId,
            documents = sorted,
            folders = folders,
            trashedCount = trashed.size,
            isImporting = params.importing,
            availableUpdateTag = params.updateTag,
            selectedDocumentIds = params.selected.intersect(visibleIds),
            viewMode = effectiveViewMode,
            sortOrder = effectiveSortOrder,
            announcement = activeAnnouncement,
        )
    }.flowOn(defaultDispatcher)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LibraryUiState(),
        )

    val trashedDocuments: StateFlow<List<DocumentSummary>> = repository.observeTrashedDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun selectFolder(folderId: String?) {
        selectedFolderId.value = folderId
    }

    fun setViewMode(mode: LibraryViewMode) {
        localViewModeOverride.value = mode
        if (preferences != null) {
            viewModelScope.launch {
                preferences.setUserLibraryViewMode(mode.key)
            }
        }
    }

    fun setSortOrder(order: LibrarySortOrder) {
        localSortOrderOverride.value = order
        if (preferences != null) {
            viewModelScope.launch {
                preferences.setUserLibrarySortOrder(order.key)
            }
        }
    }

    fun dismissAnnouncement(id: String) {
        localDismissedAnnouncementId.value = id
        if (preferences != null) {
            viewModelScope.launch {
                preferences.setDismissedAnnouncementId(id)
            }
        }
    }

    fun startSelection(documentId: String) {
        selectedIds.update { it + documentId }
    }

    fun toggleDocumentSelection(documentId: String) {
        selectedIds.update { current ->
            if (documentId in current) current - documentId else current + documentId
        }
    }

    fun selectAllVisible() {
        val visible = uiState.value.documents.mapTo(HashSet()) { it.id }
        selectedIds.value = visible
    }

    fun clearSelection() {
        selectedIds.value = emptySet()
    }

    fun moveSelectedToTrash() {
        val ids = uiState.value.selectedDocumentIds.toList()
        if (ids.isEmpty()) return
        selectedIds.value = emptySet()
        viewModelScope.launch {
            ids.forEach { id ->
                repository.moveToTrash(id)
            }
        }
    }

    fun moveSelectedToFolder(folderId: String?) {
        val ids = uiState.value.selectedDocumentIds.toList()
        if (ids.isEmpty()) return
        selectedIds.value = emptySet()
        viewModelScope.launch {
            ids.forEach { id ->
                repository.moveDocumentToFolder(id, folderId)
            }
        }
    }

    fun dismissUpdateBanner() {
        availableUpdateTag.value = null
    }

    fun createFolder(name: String, colorHex: String = "#0D9488") {
        viewModelScope.launch {
            repository.createFolder(name, colorHex)
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            if (selectedFolderId.value == folderId) {
                selectedFolderId.value = null
            }
            repository.deleteFolder(folderId)
        }
    }

    fun renameDocument(documentId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(documentId, newTitle)
        }
    }

    fun moveDocumentToFolder(documentId: String, folderId: String?) {
        viewModelScope.launch {
            repository.moveDocumentToFolder(documentId, folderId)
        }
    }

    fun moveToTrash(documentId: String) {
        viewModelScope.launch {
            repository.moveToTrash(documentId)
        }
    }

    fun restoreFromTrash(documentId: String) {
        viewModelScope.launch {
            repository.restoreFromTrash(documentId)
        }
    }

    fun deletePermanently(documentId: String) {
        viewModelScope.launch {
            repository.deletePermanently(documentId)
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            repository.emptyTrash()
        }
    }

    fun prepareNewCameraBatch() {
        batchStore.startNewBatch(targetDocumentId = null, mode = CaptureMode.DOCUMENT)
    }

    fun shareDocumentPdf(
        context: Context,
        documentId: String,
        quality: PdfQuality = PdfQuality.NORMAL,
    ) {
        val pdfExporter = exporter ?: return
        viewModelScope.launch {
            runCatching {
                val doc = repository.getDocumentDetail(documentId) ?: return@launch
                if (doc.pages.isEmpty()) return@launch
                val uri = withContext(Dispatchers.IO) {
                    pdfExporter.createSharePdfUri(doc, quality)
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, doc.title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Compartir PDF"))
            }
        }
    }

    fun importImagesToEditor(
        contentResolver: ContentResolver,
        uris: List<Uri>,
        onReady: () -> Unit,
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isImporting.value = true
            try {
                val captures = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching {
                            val dest = storage.createStagingFile()
                            contentResolver.openInputStream(uri)?.use { input ->
                                storage.copyStreamAtomic(input, dest)
                            } ?: error("No se pudo leer URI")
                            val bmp = BitmapDecoder.decodeSampledWithExif(
                                dest.absolutePath,
                                ImageFilterEngine.PREVIEW_MAX_EDGE,
                            )
                            val quad = try {
                                detector.detect(bmp) ?: QuadPoints.FULL
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                            StagedCapture(
                                id = UUID.randomUUID().toString(),
                                originalPath = dest.absolutePath,
                                recipe = EditRecipe(quad = quad, filterType = CaptureMode.DOCUMENT.defaultFilter),
                            )
                        }.getOrNull()
                    }
                }
                if (captures.isNotEmpty()) {
                    batchStore.startNewBatch(targetDocumentId = null, mode = CaptureMode.DOCUMENT)
                    batchStore.addCaptures(captures)
                    onReady()
                }
            } finally {
                isImporting.value = false
            }
        }
    }

    private data class FilterParams(
        val query: String,
        val folderId: String?,
        val importing: Boolean,
        val updateTag: String?,
        val selected: Set<String>,
    )

    private data class DisplayPrefs(
        val userSettings: UserSettings,
        val uiConfig: RemoteUiConfig,
        val viewOverride: LibraryViewMode?,
        val sortOverride: LibrarySortOrder?,
        val dismissedLocal: String?,
    )
}
