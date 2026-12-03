package com.oscar.lens.core.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.domain.model.DocumentDetail
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

class DocumentExporter(private val context: Context) {

    companion object {
        private const val PDF_TARGET_WIDTH_PX = 1654
        private const val PDF_SOURCE_MAX_EDGE = 3200
        private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\x00-\x1F]""")
        private val WHITESPACE_RUN = Regex("""\s+""")

        fun sanitizeFilename(title: String): String {
            val cleaned = title
                .replace(INVALID_FILENAME_CHARS, "_")
                .replace(WHITESPACE_RUN, " ")
                .trim()
                .trim('.')
            return cleaned.ifEmpty { "Documento_Lens" }.take(80)
        }
    }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun exportPdfToFile(detail: DocumentDetail, outputFile: File) {
        require(detail.pages.isNotEmpty()) { "El documento no tiene páginas para exportar" }
        outputFile.parentFile?.mkdirs()
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")
        val pdf = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }

        try {
            detail.pages.forEachIndexed { index, page ->
                val bmp = BitmapDecoder.decodeSampledWithExif(page.renderedPath, PDF_SOURCE_MAX_EDGE)
                try {
                    val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                    val pageWidth = PDF_TARGET_WIDTH_PX
                    val pageHeight = (pageWidth * ratio).roundToInt().coerceAtLeast(1)

                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, index + 1).create()
                    val pdfPage = pdf.startPage(pageInfo)
                    // Hidden OCR text layer drawn underneath the opaque scan bitmap for Searchable PDFs.
                    page.ocrLines.forEach { line ->
                        if (line.text.isNotBlank()) {
                            val x = line.left * pageWidth
                            val boxW = ((line.right - line.left) * pageWidth).coerceAtLeast(1f)
                            val boxH = ((line.bottom - line.top) * pageHeight).coerceAtLeast(6f)
                            val baselineY = (line.bottom * pageHeight - boxH * 0.15f)
                                .coerceIn(boxH * 0.8f, pageHeight.toFloat())
                            textPaint.textScaleX = 1f
                            textPaint.textSize = (boxH * 0.85f).coerceIn(6f, 72f)
                            val measured = textPaint.measureText(line.text).coerceAtLeast(1f)
                            textPaint.textScaleX = (boxW / measured).coerceIn(0.3f, 3.0f)
                            pdfPage.canvas.drawText(line.text, x, baselineY, textPaint)
                        }
                    }
                    pdfPage.canvas.drawBitmap(
                        bmp,
                        null,
                        Rect(0, 0, pageWidth, pageHeight),
                        paint,
                    )
                    pdf.finishPage(pdfPage)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            FileOutputStream(tempFile).use { out ->
                pdf.writeTo(out)
                out.flush()
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tempFile.renameTo(outputFile)) {
                tempFile.copyTo(outputFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        } finally {
            pdf.close()
        }
    }

    fun savePdfToDownloads(detail: DocumentDetail): Uri {
        val baseName = sanitizeFilename(detail.title)
        val tempPdf = File(exportsDir, "${baseName}_dl.pdf")
        try {
            exportPdfToFile(detail, tempPdf)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, "$baseName.pdf")
                put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Lens")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("No se pudo crear archivo en Descargas")

            resolver.openOutputStream(uri)?.use { out ->
                tempPdf.inputStream().use { input -> input.copyTo(out) }
            } ?: error("No se pudo escribir PDF en Descargas")

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } finally {
            tempPdf.delete()
        }
    }

    fun exportPdfToUri(detail: DocumentDetail, destinationUri: Uri) {
        val baseName = sanitizeFilename(detail.title)
        val tempPdf = File(exportsDir, "${baseName}_saf.pdf")
        try {
            exportPdfToFile(detail, tempPdf)
            context.contentResolver.openOutputStream(destinationUri)?.use { out ->
                tempPdf.inputStream().use { input -> input.copyTo(out) }
                out.flush()
            } ?: error("No se pudo abrir el destino seleccionado para guardar el PDF")
        } finally {
            tempPdf.delete()
        }
    }

    fun savePagesAsJpgToGallery(detail: DocumentDetail): Int {
        val baseName = sanitizeFilename(detail.title)
        val resolver = context.contentResolver
        var savedCount = 0

        detail.pages.forEachIndexed { index, page ->
            val tempJpg = File(exportsDir, "${baseName}_p${index + 1}_clean.jpg")
            try {
                ExifStripper.writeCleanJpeg(page.renderedPath, tempJpg)
                val suffix = if (detail.pages.size > 1) "_p${index + 1}" else ""
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "${baseName}${suffix}.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Lens")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("No se pudo crear imagen en Galería")
                resolver.openOutputStream(uri)?.use { out ->
                    tempJpg.inputStream().use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                savedCount++
            } finally {
                tempJpg.delete()
            }
        }
        return savedCount
    }

    fun createSharePdfUri(detail: DocumentDetail): Uri {
        val baseName = sanitizeFilename(detail.title)
        val outFile = File(exportsDir, "$baseName.pdf")
        exportPdfToFile(detail, outFile)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    fun createShareJpgUris(detail: DocumentDetail): List<Uri> {
        val baseName = sanitizeFilename(detail.title)
        return detail.pages.mapIndexed { index, page ->
            val suffix = if (detail.pages.size > 1) "_p${index + 1}" else ""
            val outFile = File(exportsDir, "${baseName}${suffix}.jpg")
            ExifStripper.writeCleanJpeg(page.renderedPath, outFile)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }
    }
}
