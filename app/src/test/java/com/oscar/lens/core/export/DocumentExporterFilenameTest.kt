package com.oscar.lens.core.export

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DocumentExporterFilenameTest {

    @Test
    fun `sanitizeFilename replaces illegal path characters and collapses spaces`() {
        val clean = DocumentExporter.sanitizeFilename("  Boleta / Luz: *Abril*? <2026>  ")
        assertThat(clean).isEqualTo("Boleta _ Luz_ _Abril__ _2026_")
    }

    @Test
    fun `sanitizeFilename falls back safely when blank`() {
        assertThat(DocumentExporter.sanitizeFilename("   ...")).isEqualTo("Documento_Lens")
    }
}
