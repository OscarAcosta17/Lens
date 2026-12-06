package com.oscar.lens.ui.detail

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oscar.lens.core.export.DocumentExporter
import com.oscar.lens.core.export.PdfQuality
import com.oscar.lens.core.ocr.OcrEngine
import com.oscar.lens.core.sync.DriveSyncScheduler
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.core.vision.DocumentDetector
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.data.local.storage.StagingStorage
import com.oscar.lens.data.preferences.LensPreferences
import com.oscar.lens.data.repository.DocumentRepository
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.DocumentDetail
import com.oscar.lens.domain.model.DriveSyncStatus
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.Folder
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.ui.ScanBatchStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class OcrDialogState(
    val title: String,
    val text: String,
    val pageId: String? = null,
)

class DocumentDetailViewModel(
    private val documentId: String,
    private val repository: DocumentRepository,
    private val storage: StagingStorage,
    private val detector: DocumentDetector,
    private val batchStore: ScanBatchStore,
    private val exporter: DocumentExporter,
    private val preferences: LensPreferences,
    private val syncScheduler: DriveSyncScheduler,
    private val ocrEngine: OcrEngine? = null,
) : ViewModel() {

    val detail: StateFlow<DocumentDetail?> = repository.observeDocumentDetail(documentId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val folders: StateFlow<List<Folder>> = repository.observeFolders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isDriveConnected: StateFlow<Boolean> = preferences.settings
        .map { it.driveConnected }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _isExporting = MutableStateFlow(false)
    val isExporting: StateFlow<Boolean> = _isExporting.asStateFlow()

    private val _isRunningOcr = MutableStateFlow(false)
    val isRunningOcr: StateFlow<Boolean> = _isRunningOcr.asStateFlow()

    private val _ocrDialog = MutableStateFlow<OcrDialogState?>(null)
    val ocrDialog: StateFlow<OcrDialogState?> = _ocrDialog.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun rename(newTitle: String) {
        viewModelScope.launch {
            repository.renameDocument(documentId, newTitle)
        }
    }

    fun moveToFolder(folderId: String?) {
        viewModelScope.launch {
            repository.moveDocumentToFolder(documentId, folderId)
        }
    }

    fun setTags(rawTags: String) {
        val list = rawTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        viewModelScope.launch {
            repository.setDocumentTags(documentId, list)
        }
    }

    fun movePage(pageIndex: Int, delta: Int) {
        val currentPages = detail.value?.pages ?: return
        val targetIndex = pageIndex + delta
        if (pageIndex !in currentPages.indices || targetIndex !in currentPages.indices) return
        val mutable = currentPages.map { it.id }.toMutableList()
        val moved = mutable.removeAt(pageIndex)
        mutable.add(targetIndex, moved)
        viewModelScope.launch {
            repository.reorderPages(documentId, mutable)
        }
    }

    fun deletePage(pageId: String) {
        viewModelScope.launch {
            repository.deletePage(pageId)
        }
    }

    fun moveToTrash(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.moveToTrash(documentId)
            onDone()
        }
    }

    fun prepareAddFromCamera(mode: CaptureMode) {
        batchStore.startNewBatch(targetDocumentId = documentId, mode = mode)
    }

    fun importPagesToEditor(
        contentResolver: ContentResolver,
        uris: List<Uri>,
        mode: CaptureMode,
        onReady: () -> Unit,
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val captures = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val dest = storage.createStagingFile()
                        contentResolver.openInputStream(uri)?.use { input ->
                            storage.copyStreamAtomic(input, dest)
                        } ?: error("Error al leer archivo")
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
                            recipe = EditRecipe(quad = quad, filterType = mode.defaultFilter),
                        )
                    }.getOrNull()
                }
            }
            if (captures.isNotEmpty()) {
                batchStore.startNewBatch(targetDocumentId = documentId, mode = mode)
                batchStore.addCaptures(captures)
                onReady()
            }
        }
    }

    fun estimatePdfSizeLabel(quality: PdfQuality): String {
        val doc = detail.value ?: return DocumentExporter.formatSizeEstimate(
            DocumentExporter.estimateBytesForPageCount(1, quality),
        )
        return DocumentExporter.formatSizeEstimate(exporter.estimatePdfBytes(doc, quality))
    }

    fun savePdfToDownloads(quality: PdfQuality = PdfQuality.NORMAL) {
        val doc = detail.value ?: return
        if (doc.pages.isEmpty() || _isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                withContext(Dispatchers.IO) {
                    exporter.savePdfToDownloads(doc, quality)
                }
                _statusMessage.value = "PDF (${quality.displayName}) guardado en Descargas/Lens"
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al exportar PDF"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun savePdfToUri(uri: Uri, quality: PdfQuality = PdfQuality.NORMAL) {
        val doc = detail.value ?: return
        if (doc.pages.isEmpty() || _isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                withContext(Dispatchers.IO) {
                    exporter.exportPdfToUri(doc, uri, quality)
                }
                _statusMessage.value = "PDF guardado correctamente"
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al guardar el PDF"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun saveJpgsToGallery() {
        val doc = detail.value ?: return
        if (doc.pages.isEmpty() || _isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val count = withContext(Dispatchers.IO) {
                    exporter.savePagesAsJpgToGallery(doc)
                }
                _statusMessage.value = "$count imagen(es) guardadas en Pictures/Lens (sin metadatos EXIF)"
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al guardar en Galería"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun sharePdf(context: Context, quality: PdfQuality = PdfQuality.NORMAL) {
        val doc = detail.value ?: return
        if (doc.pages.isEmpty() || _isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val uri = withContext(Dispatchers.IO) {
                    exporter.createSharePdfUri(doc, quality)
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, doc.title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Compartir PDF"))
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al compartir PDF"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun shareJpgs(context: Context) {
        val doc = detail.value ?: return
        if (doc.pages.isEmpty() || _isExporting.value) return
        viewModelScope.launch {
            _isExporting.value = true
            try {
                val uris = withContext(Dispatchers.IO) {
                    exporter.createShareJpgUris(doc)
                }
                val shareIntent = if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "image/jpeg"
                        putExtra(Intent.EXTRA_STREAM, uris.first())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/jpeg"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                context.startActivity(Intent.createChooser(shareIntent, "Compartir imágenes"))
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al compartir imágenes"
            } finally {
                _isExporting.value = false
            }
        }
    }

    fun uploadToDrive(onRequireDriveSetup: () -> Unit) {
        viewModelScope.launch {
            val settings = preferences.settings.first()
            if (!settings.driveConnected) {
                _statusMessage.value = "Conecta tu cuenta de Google Drive en Configuración"
                onRequireDriveSetup()
                return@launch
            }
            repository.updateDriveSyncStatus(documentId, DriveSyncStatus.PENDING)
            syncScheduler.enqueueDocumentUpload(
                documentId = documentId,
                wifiOnly = false,
                requireBatteryNotLow = false,
            )
            _statusMessage.value = "Subiendo PDF a tu carpeta Lens/ en Google Drive…"
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showStatus(message: String) {
        _statusMessage.value = message
    }

    fun dismissOcrDialog() {
        _ocrDialog.value = null
    }

    fun openOrExtractPageOcr(pageId: String, forceRefresh: Boolean = false) {
        val doc = detail.value ?: return
        val idx = doc.pages.indexOfFirst { it.id == pageId }
        if (idx < 0) return
        val page = doc.pages[idx]
        val existing = page.ocrText?.trim().orEmpty()
        if (!forceRefresh && existing.isNotEmpty()) {
            _ocrDialog.value = OcrDialogState(
                title = "Texto de Página ${idx + 1}",
                text = existing,
                pageId = page.id,
            )
            return
        }
        val engine = ocrEngine ?: return
        if (_isRunningOcr.value) return
        viewModelScope.launch {
            _isRunningOcr.value = true
            try {
                val data = withContext(Dispatchers.Default) {
                    engine.recognizeFile(page.renderedPath)
                }
                withContext(Dispatchers.IO) {
                    repository.updatePageOcr(page.id, data)
                }
                if (data.fullText.isBlank()) {
                    _statusMessage.value = "No se detectó texto legible en la página ${idx + 1}"
                } else {
                    _ocrDialog.value = OcrDialogState(
                        title = "Texto de Página ${idx + 1}",
                        text = data.fullText,
                        pageId = page.id,
                    )
                }
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al extraer texto (OCR)"
            } finally {
                _isRunningOcr.value = false
            }
        }
    }

    fun extractAllPagesOcr() {
        val doc = detail.value ?: return
        if (doc.pages.isEmpty() || _isRunningOcr.value) return
        val engine = ocrEngine ?: return
        viewModelScope.launch {
            _isRunningOcr.value = true
            try {
                val chunks = mutableListOf<String>()
                doc.pages.forEachIndexed { index, page ->
                    val existing = page.ocrText?.trim().orEmpty()
                    val pageText = if (existing.isNotEmpty()) {
                        existing
                    } else {
                        val data = withContext(Dispatchers.Default) {
                            engine.recognizeFile(page.renderedPath)
                        }
                        withContext(Dispatchers.IO) {
                            repository.updatePageOcr(page.id, data)
                        }
                        data.fullText.trim()
                    }
                    if (pageText.isNotEmpty()) {
                        if (doc.pages.size > 1) {
                            chunks += "--- Página ${index + 1} ---\n$pageText"
                        } else {
                            chunks += pageText
                        }
                    }
                }
                val combined = chunks.joinToString("\n\n")
                if (combined.isBlank()) {
                    _statusMessage.value = "No se detectó texto legible en el documento"
                } else {
                    _ocrDialog.value = OcrDialogState(
                        title = "Texto extraído (${doc.title})",
                        text = combined,
                        pageId = null,
                    )
                }
            } catch (e: Exception) {
                _statusMessage.value = e.message ?: "Error al ejecutar OCR del documento"
            } finally {
                _isRunningOcr.value = false
            }
        }
    }
}
