package com.oscar.lens.ui.camera

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.core.vision.DocumentDetector
import com.oscar.lens.core.vision.ImageFilterEngine
import com.oscar.lens.core.vision.QuadGeometry
import com.oscar.lens.core.vision.QuadStabilityTracker
import com.oscar.lens.data.local.storage.ScanFileStorage
import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.domain.model.StagedCapture
import com.oscar.lens.ui.ScanBatchStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class FlashModeOption(val label: String) {
    OFF("Apagado"),
    AUTO("Auto"),
    ON("Flash"),
    TORCH("Linterna"),
}

data class CameraUiState(
    val captureMode: CaptureMode = CaptureMode.DOCUMENT,
    val flashMode: FlashModeOption = FlashModeOption.AUTO,
    val showGrid: Boolean = true,
    val autoDetectEnabled: Boolean = true,
    val autoCaptureEnabled: Boolean = false,
    val autoCaptureProgress: Float = 0f,
    val autoCaptureTriggerToken: Long = 0L,
    val liveQuad: QuadPoints? = null,
    val isCapturing: Boolean = false,
    val isImporting: Boolean = false,
    val exposureIndex: Int = 0,
    val exposureRange: IntRange = 0..0,
    val errorMessage: String? = null,
)

class CameraViewModel(
    private val storage: ScanFileStorage,
    private val detector: DocumentDetector,
    private val batchStore: ScanBatchStore,
) : ViewModel() {

    private val stabilityTracker = QuadStabilityTracker()

    private val _uiState = MutableStateFlow(
        CameraUiState(captureMode = batchStore.batch.value.captureMode),
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()
    val batch = batchStore.batch

    fun selectMode(mode: CaptureMode) {
        batchStore.setMode(mode)
        _uiState.update { it.copy(captureMode = mode) }
    }

    fun cycleFlashMode() {
        val values = FlashModeOption.entries
        _uiState.update { state ->
            val next = values[(values.indexOf(state.flashMode) + 1) % values.size]
            state.copy(flashMode = next)
        }
    }

    fun toggleGrid() {
        _uiState.update { it.copy(showGrid = !it.showGrid) }
    }

    fun toggleAutoDetect() {
        stabilityTracker.reset()
        _uiState.update { state ->
            val enabled = !state.autoDetectEnabled
            state.copy(
                autoDetectEnabled = enabled,
                autoCaptureEnabled = if (enabled) state.autoCaptureEnabled else false,
                autoCaptureProgress = 0f,
                liveQuad = if (enabled) state.liveQuad else null,
            )
        }
    }

    fun toggleAutoCapture() {
        stabilityTracker.reset()
        _uiState.update { state ->
            val next = !state.autoCaptureEnabled
            state.copy(
                autoCaptureEnabled = next,
                autoDetectEnabled = if (next) true else state.autoDetectEnabled,
                autoCaptureProgress = 0f,
            )
        }
    }

    fun updateExposureRange(range: IntRange, current: Int) {
        _uiState.update { it.copy(exposureRange = range, exposureIndex = current) }
    }

    fun setExposureIndex(index: Int) {
        _uiState.update { it.copy(exposureIndex = index) }
    }

    fun onLiveFrameAnalyzed(bitmap: Bitmap) {
        val state = _uiState.value
        if (!state.autoDetectEnabled) return
        val detected = runCatching { detector.detect(bitmap) }.getOrNull()
        val smoothed = if (detected != null) {
            QuadGeometry.smoothQuad(state.liveQuad, detected, alpha = 0.38f)
        } else {
            null
        }
        if (state.autoCaptureEnabled && !state.isCapturing) {
            val snap = stabilityTracker.onFrame(smoothed, System.currentTimeMillis())
            _uiState.update { current ->
                current.copy(
                    liveQuad = smoothed,
                    autoCaptureProgress = if (snap.shouldTriggerCapture) 0f else snap.progress,
                    autoCaptureTriggerToken = if (snap.shouldTriggerCapture) {
                        current.autoCaptureTriggerToken + 1L
                    } else {
                        current.autoCaptureTriggerToken
                    },
                )
            }
        } else {
            _uiState.update { it.copy(liveQuad = smoothed, autoCaptureProgress = 0f) }
        }
    }

    fun createCaptureDestination(): File = storage.createStagingFile()

    fun setCapturing(capturing: Boolean) {
        if (capturing) {
            stabilityTracker.notifyCaptureStarted(System.currentTimeMillis())
        }
        _uiState.update { it.copy(isCapturing = capturing, autoCaptureProgress = 0f) }
    }

    fun onPhotoCaptured(file: File) {
        viewModelScope.launch {
            try {
                val detectedQuad = withContext(Dispatchers.Default) {
                    val previewBmp = BitmapDecoder.decodeSampledWithExif(
                        file.absolutePath,
                        ImageFilterEngine.PREVIEW_MAX_EDGE,
                    )
                    try {
                        detector.detect(previewBmp)
                    } finally {
                        if (!previewBmp.isRecycled) previewBmp.recycle()
                    }
                } ?: _uiState.value.liveQuad ?: QuadPoints.FULL

                val mode = _uiState.value.captureMode
                if (mode == CaptureMode.BOOK) {
                    val (leftQuad, rightQuad) = QuadGeometry.splitBookQuad(detectedQuad)
                    val rightFile = withContext(Dispatchers.IO) {
                        storage.createStagingFile().also { dest ->
                            storage.copyFileAtomic(file, dest)
                        }
                    }
                    batchStore.addCaptures(
                        listOf(
                            StagedCapture(
                                id = UUID.randomUUID().toString(),
                                originalPath = file.absolutePath,
                                recipe = EditRecipe(
                                    quad = leftQuad,
                                    filterType = mode.defaultFilter,
                                ),
                            ),
                            StagedCapture(
                                id = UUID.randomUUID().toString(),
                                originalPath = rightFile.absolutePath,
                                recipe = EditRecipe(
                                    quad = rightQuad,
                                    filterType = mode.defaultFilter,
                                ),
                            ),
                        ),
                    )
                } else {
                    batchStore.addCapture(
                        StagedCapture(
                            id = UUID.randomUUID().toString(),
                            originalPath = file.absolutePath,
                            recipe = EditRecipe(
                                quad = detectedQuad,
                                filterType = mode.defaultFilter,
                            ),
                        ),
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(errorMessage = e.message ?: "Error al procesar la captura")
                }
            } finally {
                _uiState.update { it.copy(isCapturing = false) }
            }
        }
    }

    fun onCaptureFailed(message: String) {
        _uiState.update { it.copy(isCapturing = false, errorMessage = message) }
    }

    fun importFromUris(
        contentResolver: ContentResolver,
        uris: List<Uri>,
        onCompleted: (Int) -> Unit = {},
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            var importedCount = 0
            try {
                val mode = _uiState.value.captureMode
                val captures = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching {
                            val stagingFile = storage.createStagingFile()
                            contentResolver.openInputStream(uri)?.use { input ->
                                storage.copyStreamAtomic(input, stagingFile)
                            } ?: error("No se pudo leer la imagen")

                            val bitmap = BitmapDecoder.decodeSampledWithExif(
                                stagingFile.absolutePath,
                                ImageFilterEngine.PREVIEW_MAX_EDGE,
                            )
                            val quad = try {
                                detector.detect(bitmap) ?: QuadPoints.FULL
                            } finally {
                                if (!bitmap.isRecycled) bitmap.recycle()
                            }

                            StagedCapture(
                                id = UUID.randomUUID().toString(),
                                originalPath = stagingFile.absolutePath,
                                recipe = EditRecipe(
                                    quad = quad,
                                    filterType = mode.defaultFilter,
                                ),
                            )
                        }.getOrNull()
                    }
                }
                importedCount = captures.size
                batchStore.addCaptures(captures)
                if (importedCount == 0) {
                    _uiState.update { it.copy(errorMessage = "No se pudo importar ninguna imagen") }
                }
            } finally {
                _uiState.update { it.copy(isImporting = false) }
                onCompleted(importedCount)
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }
}
