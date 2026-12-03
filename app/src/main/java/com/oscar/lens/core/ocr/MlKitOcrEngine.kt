package com.oscar.lens.core.ocr

import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.domain.model.OcrLine
import com.oscar.lens.domain.model.PageOcrData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class MlKitOcrEngine : OcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeFile(imagePath: String): PageOcrData {
        val bitmap = withContext(Dispatchers.Default) {
            BitmapDecoder.decodeSampledWithExif(imagePath, maxLongEdge = 2000)
        }
        return try {
            val w = bitmap.width.coerceAtLeast(1).toFloat()
            val h = bitmap.height.coerceAtLeast(1).toFloat()
            val image = InputImage.fromBitmap(bitmap, 0)
            val visionText = recognizer.process(image).await()

            val lines = buildList {
                visionText.textBlocks.forEach { block ->
                    block.lines.forEach { line ->
                        val text = line.text.trim()
                        val box = line.boundingBox
                        if (text.isNotEmpty() && box != null) {
                            add(
                                OcrLine(
                                    text = text,
                                    left = (box.left / w).coerceIn(0f, 1f),
                                    top = (box.top / h).coerceIn(0f, 1f),
                                    right = (box.right / w).coerceIn(0f, 1f),
                                    bottom = (box.bottom / h).coerceIn(0f, 1f),
                                ),
                            )
                        }
                    }
                }
            }
            PageOcrData(
                fullText = visionText.text.trim(),
                lines = lines,
            )
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }
}
