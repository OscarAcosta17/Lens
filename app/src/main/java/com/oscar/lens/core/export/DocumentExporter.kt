package com.oscar.lens.core.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.oscar.lens.core.vision.BitmapDecoder
import com.oscar.lens.domain.model.DocumentDetail
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToLong

class DocumentExporter(private val context: Context) {

    companion object {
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

        fun estimateBytesForPageCount(pageCount: Int, quality: PdfQuality): Long {
            return pageCount.coerceAtLeast(1).toLong() * quality.estimatedBytesPerPage
        }

        fun formatSizeEstimate(bytes: Long): String {
            val kb = (bytes / 1024.0).coerceAtLeast(1.0)
            return if (kb < 1024.0) {
                "~${kb.roundToLong()} KB"
            } else {
                String.format(Locale.US, "~%.1f MB", kb / 1024.0)
            }
        }
    }

    private val exportsDir: File
        get() = File(context.cacheDir, "exports").apply { mkdirs() }

    fun estimatePdfBytes(detail: DocumentDetail, quality: PdfQuality): Long {
        val count = detail.pages.size.coerceAtLeast(1)
        val rawDiskBytes = detail.pages.sumOf { page ->
            runCatching { File(page.renderedPath).length() }.getOrDefault(0L)
        }
        if (rawDiskBytes <= 0L) {
            return estimateBytesForPageCount(count, quality)
        }
        val ratio = when (quality) {
            PdfQuality.NORMAL -> 0.55
            PdfQuality.COMPRESSED -> 0.18
        }
        val minPerPage = when (quality) {
            PdfQuality.NORMAL -> 80_000L
            PdfQuality.COMPRESSED -> 35_000L
        }
        val maxPerPage = when (quality) {
            PdfQuality.NORMAL -> 700_000L
            PdfQuality.COMPRESSED -> 220_000L
        }
        return (rawDiskBytes * ratio).roundToLong().coerceIn(count * minPerPage, count * maxPerPage)
    }

    fun exportPdfToFile(
        detail: DocumentDetail,
        outputFile: File,
        quality: PdfQuality = PdfQuality.NORMAL,
    ) {
        require(detail.pages.isNotEmpty()) { "El documento no tiene páginas para exportar" }
        outputFile.parentFile?.mkdirs()
        val tempFile = File(outputFile.parentFile, "${outputFile.name}.tmp")

        try {
            BufferedOutputStream(FileOutputStream(tempFile), 32 * 1024).use { out ->
                JpegPdfWriter.writePdfStreaming(detail.pages.size, out) { idx ->
                    val page = detail.pages[idx]
                    val bmp = BitmapDecoder.decodeSampledWithExif(page.renderedPath, quality.maxLongEdge)
                    try {
                        val baos = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, quality.jpegQuality, baos)
                        PdfImagePage(
                            jpegBytes = baos.toByteArray(),
                            pixelWidth = bmp.width,
                            pixelHeight = bmp.height,
                            ocrLines = page.ocrLines,
                        )
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tempFile.renameTo(outputFile)) {
                tempFile.copyTo(outputFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    fun savePdfToDownloads(
        detail: DocumentDetail,
        quality: PdfQuality = PdfQuality.NORMAL,
    ): Uri {
        val baseName = sanitizeFilename(detail.title)
        val tempPdf = File(exportsDir, "${baseName}_dl.pdf")
        try {
            exportPdfToFile(detail, tempPdf, quality)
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

    fun exportPdfToUri(
        detail: DocumentDetail,
        destinationUri: Uri,
        quality: PdfQuality = PdfQuality.NORMAL,
    ) {
        val baseName = sanitizeFilename(detail.title)
        val tempPdf = File(exportsDir, "${baseName}_saf.pdf")
        try {
            exportPdfToFile(detail, tempPdf, quality)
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

    fun createSharePdfUri(
        detail: DocumentDetail,
        quality: PdfQuality = PdfQuality.NORMAL,
    ): Uri {
        val baseName = sanitizeFilename(detail.title)
        val outFile = File(exportsDir, "$baseName.pdf")
        exportPdfToFile(detail, outFile, quality)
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
