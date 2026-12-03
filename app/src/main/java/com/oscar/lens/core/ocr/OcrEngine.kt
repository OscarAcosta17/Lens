package com.oscar.lens.core.ocr

import com.oscar.lens.domain.model.PageOcrData

interface OcrEngine {
    suspend fun recognizeFile(imagePath: String): PageOcrData
}
