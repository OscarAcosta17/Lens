package com.oscar.lens.ui

import com.oscar.lens.domain.model.CaptureMode
import com.oscar.lens.domain.model.StagedCapture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ActiveBatch(
    val targetDocumentId: String? = null,
    val captureMode: CaptureMode = CaptureMode.DOCUMENT,
    val captures: List<StagedCapture> = emptyList(),
)

class ScanBatchStore {
    private val _batch = MutableStateFlow(ActiveBatch())
    val batch: StateFlow<ActiveBatch> = _batch.asStateFlow()

    fun startNewBatch(
        targetDocumentId: String? = null,
        mode: CaptureMode = CaptureMode.DOCUMENT,
    ) {
        _batch.value = ActiveBatch(
            targetDocumentId = targetDocumentId,
            captureMode = mode,
            captures = emptyList(),
        )
    }

    fun setMode(mode: CaptureMode) {
        _batch.update { it.copy(captureMode = mode) }
    }

    fun addCapture(capture: StagedCapture) {
        _batch.update { it.copy(captures = it.captures + capture) }
    }

    fun addCaptures(newCaptures: List<StagedCapture>) {
        if (newCaptures.isEmpty()) return
        _batch.update { it.copy(captures = it.captures + newCaptures) }
    }

    fun updateCapture(captureId: String, transform: (StagedCapture) -> StagedCapture) {
        _batch.update { current ->
            current.copy(
                captures = current.captures.map { item ->
                    if (item.id == captureId) transform(item) else item
                },
            )
        }
    }

    fun removeCapture(captureId: String) {
        _batch.update { current ->
            current.copy(captures = current.captures.filterNot { it.id == captureId })
        }
    }

    fun clear() {
        _batch.value = ActiveBatch()
    }
}
