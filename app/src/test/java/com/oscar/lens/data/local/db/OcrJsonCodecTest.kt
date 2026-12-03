package com.oscar.lens.data.local.db

import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.OcrLine
import org.junit.Test

class OcrJsonCodecTest {

    @Test
    fun `encode and decode preserves OCR lines accurately`() {
        val lines = listOf(
            OcrLine(text = "Contrato de Arriendo", left = 0.1f, top = 0.12f, right = 0.78f, bottom = 0.16f),
            OcrLine(text = "Total \$150.000", left = 0.1f, top = 0.42f, right = 0.55f, bottom = 0.46f),
        )

        val encoded = OcrJsonCodec.encodeLines(lines)
        val decoded = OcrJsonCodec.decodeLines(encoded)

        assertThat(decoded).hasSize(2)
        assertThat(decoded[0].text).isEqualTo("Contrato de Arriendo")
        assertThat(decoded[0].left).isWithin(0.001f).of(0.1f)
        assertThat(decoded[1].text).isEqualTo("Total \$150.000")
        assertThat(decoded[1].bottom).isWithin(0.001f).of(0.46f)
    }

    @Test
    fun `decodeLines tolerates null empty and malformed json`() {
        assertThat(OcrJsonCodec.decodeLines(null)).isEmpty()
        assertThat(OcrJsonCodec.decodeLines("   ")).isEmpty()
        assertThat(OcrJsonCodec.decodeLines("{not valid json")).isEmpty()
        assertThat(OcrJsonCodec.decodeLines(OcrJsonCodec.encodeLines(emptyList()))).isEmpty()
    }
}
