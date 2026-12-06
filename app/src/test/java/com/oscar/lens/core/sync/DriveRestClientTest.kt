package com.oscar.lens.core.sync

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.nio.charset.StandardCharsets

class DriveRestClientTest {

    @Test
    fun `buildMultipartFraming produces valid CRLF headers and exact UTF-8 content length`() {
        val boundary = "lens_test_boundary"
        val metadata = """{"name":"Evaluación Física.pdf","parents":["folder123"]}"""

        val (headerBytes, footerBytes) = DriveRestClient.buildMultipartFraming(boundary, metadata)
        val headerText = String(headerBytes, StandardCharsets.UTF_8)
        val footerText = String(footerBytes, StandardCharsets.UTF_8)

        assertThat(headerText).isEqualTo(
            "--lens_test_boundary\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                metadata + "\r\n" +
                "--lens_test_boundary\r\n" +
                "Content-Type: application/pdf\r\n\r\n",
        )
        assertThat(footerText).isEqualTo("\r\n--lens_test_boundary--\r\n")

        val fakePdfSize = 123_456L
        val totalLength = DriveRestClient.computeMultipartContentLength(
            headerBytes = headerBytes,
            fileLength = fakePdfSize,
            footerBytes = footerBytes,
        )
        assertThat(totalLength).isEqualTo(headerBytes.size.toLong() + fakePdfSize + footerBytes.size.toLong())
    }
}
