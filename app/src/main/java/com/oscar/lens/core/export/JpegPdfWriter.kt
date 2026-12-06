package com.oscar.lens.core.export

import com.oscar.lens.domain.model.OcrLine
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale

data class PdfImagePage(
    val jpegBytes: ByteArray,
    val pixelWidth: Int,
    val pixelHeight: Int,
    val ocrLines: List<OcrLine> = emptyList(),
)

/**
 * Pure Kotlin PDF 1.4 writer embedding JPEG streams directly via /DCTDecode
 * plus an invisible searchable OCR text layer (`3 Tr` rendering mode).
 */
object JpegPdfWriter {

    private const val PAGE_WIDTH_PT = 595.28f

    fun writePdf(pages: List<PdfImagePage>, output: OutputStream) {
        writePdfStreaming(pages.size, output) { idx -> pages[idx] }
    }

    fun writePdfStreaming(
        pageCount: Int,
        output: OutputStream,
        pageProvider: (index: Int) -> PdfImagePage,
    ) {
        require(pageCount > 0) { "Se requiere al menos una página para generar el PDF" }

        val counter = CountingStream(output)
        val offsets = mutableListOf<Long>()

        fun writeAscii(text: String) {
            counter.write(text.toByteArray(StandardCharsets.US_ASCII))
        }

        // Header with binary comment line per PDF 1.4 spec
        writeAscii("%PDF-1.4\n")
        counter.write(byteArrayOf('%'.code.toByte(), 0xE2.toByte(), 0xE3.toByte(), 0xCF.toByte(), 0xD3.toByte(), '\n'.code.toByte()))

        val fontObjId = 3
        val firstPageObjStart = 4
        val pageObjIds = (0 until pageCount).map { idx -> firstPageObjStart + idx * 3 + 2 }

        // 1: Catalog
        offsets += counter.bytesWritten
        writeAscii("1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n")

        // 2: Pages root
        offsets += counter.bytesWritten
        val kidsRef = pageObjIds.joinToString(" ") { "$it 0 R" }
        writeAscii("2 0 obj\n<< /Type /Pages /Kids [$kidsRef] /Count $pageCount >>\nendobj\n")

        // 3: Standard Helvetica Font with WinAnsiEncoding
        offsets += counter.bytesWritten
        writeAscii("$fontObjId 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\nendobj\n")

        // Per page: Image XObject, Content Stream, Page Dictionary (streamed one page at a time)
        for (idx in 0 until pageCount) {
            val page = pageProvider(idx)
            val imgObjId = firstPageObjStart + idx * 3
            val contentObjId = imgObjId + 1
            val pageObjId = imgObjId + 2

            val pw = PAGE_WIDTH_PT
            val ratio = page.pixelHeight.toFloat() / page.pixelWidth.coerceAtLeast(1).toFloat()
            val ph = (pw * ratio).coerceAtLeast(1f)

            // Image XObject
            offsets += counter.bytesWritten
            writeAscii(
                "$imgObjId 0 obj\n" +
                    "<< /Type /XObject /Subtype /Image /Width ${page.pixelWidth} /Height ${page.pixelHeight} " +
                    "/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${page.jpegBytes.size} >>\n" +
                    "stream\n",
            )
            counter.write(page.jpegBytes)
            writeAscii("\nendstream\nendobj\n")

            // Content Stream (image + invisible OCR text layer using 3 Tr)
            val contentBytes = buildContentStreamBytes(pw, ph, page.ocrLines)
            offsets += counter.bytesWritten
            writeAscii("$contentObjId 0 obj\n<< /Length ${contentBytes.size} >>\nstream\n")
            counter.write(contentBytes)
            writeAscii("\nendstream\nendobj\n")

            // Page object
            offsets += counter.bytesWritten
            writeAscii(
                "$pageObjId 0 obj\n" +
                    "<< /Type /Page /Parent 2 0 R " +
                    "/MediaBox [0 0 ${fmt(pw)} ${fmt(ph)}] " +
                    "/Resources << /XObject << /Im0 $imgObjId 0 R >> /Font << /F1 $fontObjId 0 R >> >> " +
                    "/Contents $contentObjId 0 R >>\nendobj\n",
            )
        }

        // Cross-reference table
        val xrefOffset = counter.bytesWritten
        val totalObjs = offsets.size + 1
        writeAscii("xref\n0 $totalObjs\n")
        writeAscii("0000000000 65535 f \n")
        offsets.forEach { offset ->
            writeAscii(String.format(Locale.US, "%010d 00000 n \n", offset))
        }

        writeAscii(
            "trailer\n<< /Size $totalObjs /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n",
        )
        counter.flush()
    }

    private fun buildContentStreamBytes(
        pageW: Float,
        pageH: Float,
        ocrLines: List<OcrLine>,
    ): ByteArray {
        val sb = StringBuilder()
        sb.append("q ${fmt(pageW)} 0 0 ${fmt(pageH)} 0 0 cm /Im0 Do Q\n")
        if (ocrLines.isNotEmpty()) {
            sb.append("BT\n3 Tr\n")
            ocrLines.forEach { line ->
                val cleanText = line.text.replace('\r', ' ').replace('\n', ' ').trim()
                if (cleanText.isNotEmpty()) {
                    val x = (line.left * pageW).coerceIn(0f, pageW)
                    val boxW = ((line.right - line.left) * pageW).coerceAtLeast(4f)
                    val boxH = ((line.bottom - line.top) * pageH).coerceAtLeast(6f)
                    val pdfY = (pageH - line.bottom * pageH + boxH * 0.15f).coerceIn(0f, pageH)
                    val fontSize = (boxH * 0.85f).coerceIn(6f, 72f)
                    val estWidth = cleanText.length.coerceAtLeast(1) * fontSize * 0.52f
                    val tzPct = (boxW / estWidth * 100f).coerceIn(40f, 250f)
                    val escaped = escapePdfString(cleanText)
                    sb.append("/F1 ${fmt(fontSize)} Tf ${fmt(tzPct)} Tz 1 0 0 1 ${fmt(x)} ${fmt(pdfY)} Tm ($escaped) Tj\n")
                }
            }
            sb.append("ET")
        }
        return sb.toString().toByteArray(StandardCharsets.ISO_8859_1)
    }

    private fun escapePdfString(text: String): String {
        val out = StringBuilder(text.length + 8)
        for (ch in text) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '(' -> out.append("\\(")
                ')' -> out.append("\\)")
                else -> {
                    val code = ch.code
                    out.append(if (code in 0x20..0xFF) ch else ' ')
                }
            }
        }
        return out.toString()
    }

    private fun fmt(value: Float): String = String.format(Locale.US, "%.2f", value)

    private class CountingStream(private val delegate: OutputStream) {
        var bytesWritten: Long = 0L
            private set

        fun write(bytes: ByteArray) {
            delegate.write(bytes)
            bytesWritten += bytes.size
        }

        fun flush() {
            delegate.flush()
        }
    }
}
