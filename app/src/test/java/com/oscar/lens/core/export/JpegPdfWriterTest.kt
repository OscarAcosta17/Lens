package com.oscar.lens.core.export

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.OcrLine
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class JpegPdfWriterTest {

    @Test
    fun `writePdf produces valid PDF 1_4 with DCTDecode image, invisible OCR layer and xref`() {
        val fakeJpeg = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(),
            0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01,
            0xFF.toByte(), 0xD9.toByte(),
        )
        val page = PdfImagePage(
            jpegBytes = fakeJpeg,
            pixelWidth = 1200,
            pixelHeight = 1600,
            ocrLines = listOf(
                OcrLine(
                    text = "Factura N° 123 (Español)",
                    left = 0.1f,
                    top = 0.2f,
                    right = 0.8f,
                    bottom = 0.25f,
                ),
            ),
        )

        val baos = ByteArrayOutputStream()
        JpegPdfWriter.writePdf(listOf(page), baos)
        val pdfText = String(baos.toByteArray(), StandardCharsets.ISO_8859_1)

        assertThat(pdfText).startsWith("%PDF-1.4\n")
        assertThat(pdfText).contains("/Filter /DCTDecode")
        assertThat(pdfText).contains("3 Tr")
        assertThat(pdfText).contains("Factura N° 123 \\(Español\\)")
        assertThat(pdfText).contains("xref\n")
        assertThat(pdfText).contains("trailer\n")
        assertThat(pdfText.trimEnd()).endsWith("%%EOF")
    }

    @Test
    fun `writePdf size scales directly with compressed jpeg payload`() {
        val largeJpeg = ByteArray(40_000) { 0x42 }
        val smallJpeg = ByteArray(8_000) { 0x42 }

        val normalOut = ByteArrayOutputStream()
        JpegPdfWriter.writePdf(listOf(PdfImagePage(largeJpeg, 2200, 3000)), normalOut)

        val compressedOut = ByteArrayOutputStream()
        JpegPdfWriter.writePdf(listOf(PdfImagePage(smallJpeg, 1350, 1840)), compressedOut)

        assertThat(compressedOut.size()).isLessThan(normalOut.size() / 2)
    }

    @Test
    fun `writePdfStreaming produces byte-identical output and invokes provider once per page`() {
        val fakeJpeg1 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x01, 0x02, 0xFF.toByte(), 0xD9.toByte())
        val fakeJpeg2 = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x03, 0x04, 0x05, 0xFF.toByte(), 0xD9.toByte())
        val pages = listOf(
            PdfImagePage(
                jpegBytes = fakeJpeg1,
                pixelWidth = 1000,
                pixelHeight = 1400,
                ocrLines = listOf(OcrLine("Primera página", 0.1f, 0.1f, 0.5f, 0.15f)),
            ),
            PdfImagePage(
                jpegBytes = fakeJpeg2,
                pixelWidth = 1200,
                pixelHeight = 1600,
                ocrLines = listOf(OcrLine("Segunda página", 0.2f, 0.3f, 0.7f, 0.35f)),
            ),
        )

        val expectedOut = ByteArrayOutputStream()
        JpegPdfWriter.writePdf(pages, expectedOut)

        val visitedIndices = mutableListOf<Int>()
        val streamingOut = ByteArrayOutputStream()
        JpegPdfWriter.writePdfStreaming(pages.size, streamingOut) { index ->
            visitedIndices += index
            pages[index]
        }

        assertThat(visitedIndices).containsExactly(0, 1).inOrder()
        assertThat(streamingOut.toByteArray()).isEqualTo(expectedOut.toByteArray())
    }
}
